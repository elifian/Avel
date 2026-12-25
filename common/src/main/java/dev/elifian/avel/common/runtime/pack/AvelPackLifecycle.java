package dev.elifian.avel.common.runtime.pack;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.pack.AvelPackInfo;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.config.AvelGpuTier;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.compat.AvelPackCompat;
import dev.elifian.avel.common.pack.compat.AvelPackCompatMapping;
import dev.elifian.avel.common.pack.load.AvelPackLoader;
import dev.elifian.avel.common.pack.material.AvelMaterials;
import dev.elifian.avel.common.pack.option.AvelOptionSet;
import dev.elifian.avel.common.pack.properties.AvelPackFeature;
import dev.elifian.avel.common.runtime.AvelGpuCapabilities;
import dev.elifian.avel.common.runtime.AvelGraphRuntime;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.effect.AvelShadowLimits;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.Util;

public final class AvelPackLifecycle {
    private static final int MAX_PROBLEMS = 256;

    private final AvelRuntimeManager manager;
    private final List<String> problems = new CopyOnWriteArrayList<>();
    private final AvelLoadedPackCache loadedPacks = new AvelLoadedPackCache();
    private volatile boolean isReloadRequested;
    private volatile boolean isRebuildRequested;
    /** The requested load follows an option change only, so the running runtime stays when the pack can take it live. */
    private volatile boolean keepsRuntime;
    private CompletableFuture<AvelLoadedPack> pending;
    private AvelLoadedPack loadedAwaitingRuntime;
    private Preparation preparation;
    private AvelLoadedPack activeLoaded;
    private Parked parked;
    private List<AvelPackCompatMapping> compatMappings = List.of();
    private volatile AvelPack pack;
    private AvelGraphRuntime runtime;
    private volatile AvelGbufferLayout gbufferLayout = AvelGbufferLayout.defaults();
    private Map<String, String> forcedOptions;
    private Map<String, String> forcedOriginals = Map.of();
    private boolean isTemporalUpscaleDisabled;

    private record Preparation(AvelLoadedPack loaded, AvelGraphRuntime runtime) {
    }

    private record Parked(Preparation preparation, List<String> problems, List<AvelPackCompatMapping> compatMappings) {
    }

    public AvelPackLifecycle(AvelRuntimeManager manager) {
        this.manager = manager;
    }

    public AvelPack pack() {
        return this.pack;
    }

    public AvelGraphRuntime runtime() {
        return this.runtime;
    }

    public AvelGbufferLayout gbufferLayout() {
        return this.gbufferLayout;
    }

    public Map<String, String> forcedOptions() {
        return this.forcedOptions;
    }

    public Map<String, String> forcedOriginals() {
        return this.forcedOriginals;
    }

    public void tick() {
        if (this.runtime != null && this.pending == null && this.loadedAwaitingRuntime == null && this.preparation == null && !this.runtime.runsOn(ChaosGpu.executor())) {
            this.isReloadRequested = true;
        }
        if (this.isReloadRequested && this.pending == null) {
            this.isReloadRequested = false;
            this.isRebuildRequested = false;
            abandonPreparation();
            startLoad();
        }
        if (this.isRebuildRequested && !this.isReloadRequested && this.pending == null && this.loadedAwaitingRuntime == null) {
            this.isRebuildRequested = false;
            rebuildFromLoadedPack();
        }
        if (this.manager.setting(AvelConfig.SHOW_LOADING_PROGRESS)) advanceLoadingStep();
        else finishLoading();
        if (this.runtime != null && this.manager.setting(AvelConfig.WARMUP_ON_WORLD_LOAD)) {
            prepareProgramsForLevelBeingLoaded(this.runtime);
        }
    }

    private void advanceLoadingStep() {
        if (this.preparation != null) advancePreparation();
        else if (this.loadedAwaitingRuntime != null) prepareLoadedRuntime();
        else if (this.pending != null && this.pending.isDone()) acceptLoaded(this.pending.join());
    }

    private void finishLoading() {
        if (this.pending != null) acceptLoaded(this.pending.join());
        if (this.loadedAwaitingRuntime != null) prepareLoadedRuntime();
        if (this.preparation != null) advancePreparation();
    }

    private void prepareLoadedRuntime() {
        AvelLoadedPack loaded = this.loadedAwaitingRuntime;
        this.loadedAwaitingRuntime = null;
        boolean isOptionChange = this.keepsRuntime;
        this.keepsRuntime = false;
        if (isOptionChange && adoptOptions(loaded)) return;
        prepareRuntime(loaded);
    }

    /** Hands the option values of a pack loaded again to the running runtime; false when they need a new one. */
    private boolean adoptOptions(AvelLoadedPack loaded) {
        if (loaded.pack() == null || loaded.nativeSources() == null || !loaded.nativeSources().equals(this.activeLoaded.nativeSources())) return false;
        AvelOptionSet options = loaded.pack().options();
        if (!Objects.equals(options.profile(), this.pack.options().profile()) || !this.runtime.adoptOptions(options)) return false;
        this.pack = loaded.pack();
        this.activeLoaded = loaded;
        return true;
    }

    private static void prepareProgramsForLevelBeingLoaded(AvelGraphRuntime current) {
        try {
            current.prepareProgramsForLevelBeingLoaded();
        } catch (RuntimeException exception) {
            Avel.LOGGER.warn("Could not prepare shaders while the world is loading", exception);
        }
    }

    public AvelLoadingStatus loadingStatus() {
        if (this.preparation != null) {
            AvelLoadingStatus compiling = this.preparation.runtime().loadingStatus();
            return compiling != null ? compiling : AvelLoadingStatus.COMPILING_SHADERS;
        }
        if (this.loadedAwaitingRuntime != null) return AvelLoadingStatus.CREATING_RESOURCES;
        if (this.pending != null || this.isReloadRequested && this.manager.selectedPackName() != null) {
            return AvelLoadingStatus.LOADING_PACK;
        }
        return this.runtime == null ? null : this.runtime.loadingStatus();
    }

    public List<String> problems() {
        return List.copyOf(this.problems);
    }

    public void problem(String message) {
        if (this.problems.size() < MAX_PROBLEMS && !this.problems.contains(message)) {
            this.problems.add(message);
            Avel.LOGGER.warn("[{}] {}", this.manager.selectedPackName(), message);
        }
    }

    public void runtimeProblem(AvelGraphRuntime reporter, String message) {
        if (isBeingReplaced(reporter)) {
            Avel.LOGGER.debug("[{}] {} (pipeline is being replaced)", this.manager.selectedPackName(), message);
            return;
        }
        problem(message);
    }

    private boolean isBeingReplaced(AvelGraphRuntime pipeline) {
        boolean isNewerLoadComing = this.isReloadRequested || this.pending != null || this.loadedAwaitingRuntime != null;
        boolean isActiveWhileSuccessorPrepares = pipeline == this.runtime && this.preparation != null;
        return isNewerLoadComing || isActiveWhileSuccessorPrepares;
    }

    public void reload() {
        requestReload();
    }

    /** Loads the pack with newly stored option values, keeping the running programs when only live options changed. */
    public void reloadOptions() {
        boolean canKeepRuntime = this.runtime != null && !this.isRebuildRequested && (this.keepsRuntime || isIdle());
        reload();
        this.keepsRuntime = canKeepRuntime;
    }

    private void requestReload() {
        discardParked();
        this.keepsRuntime = false;
        this.isReloadRequested = true;
    }

    public void rebuild() {
        discardParked();
        this.keepsRuntime = false;
        this.isRebuildRequested = true;
    }

    private void rebuildFromLoadedPack() {
        AvelLoadedPack loaded = this.preparation != null ? this.preparation.loaded() : this.activeLoaded;
        if (loaded == null || loaded.pack() == null) return;
        if (this.preparation != null) {
            this.preparation.runtime().close();
            this.preparation = null;
        }
        try {
            this.preparation = new Preparation(loaded, createRuntime(loaded));
        } catch (RuntimeException exception) {
            failPipelineSetup(loaded.name(), exception);
        }
    }

    public void disableTemporalUpscale() {
        if (!this.isTemporalUpscaleDisabled) {
            this.isTemporalUpscaleDisabled = true;
            reload();
        }
    }

    public void packSelected(String name) {
        boolean isIdle = isIdle();
        if (isIdle && name == null && this.runtime != null) {
            park();
        } else if (isIdle && name != null && this.runtime == null && this.parked != null && this.parked.preparation().loaded().name().equals(name)) {
            unpark();
        } else {
            requestReload();
        }
    }

    private boolean isIdle() {
        return !this.isReloadRequested && this.pending == null && this.loadedAwaitingRuntime == null && this.preparation == null;
    }

    public void clientResourcesReloaded() {
        this.loadedPacks.clear();
        discardParked();
        String name = this.manager.selectedPackName();
        boolean hasLoadedOrIsLoading = this.pack != null || this.pending != null || this.loadedAwaitingRuntime != null || this.preparation != null;
        if (name != null && hasLoadedOrIsLoading && !AvelPackCompat.readMappings(name).equals(this.compatMappings)) {
            reload();
        }
    }

    private void park() {
        this.parked = new Parked(new Preparation(this.activeLoaded, this.runtime), List.copyOf(this.problems), this.compatMappings);
        detachRuntime();
        this.pack = null;
        this.problems.clear();
        this.compatMappings = List.of();
        this.gbufferLayout = AvelGbufferLayout.defaults();
        this.manager.materials().install(AvelMaterials.EMPTY);
    }

    private void unpark() {
        Parked restored = this.parked;
        this.parked = null;
        AvelLoadedPack loaded = restored.preparation().loaded();
        this.problems.clear();
        this.problems.addAll(restored.problems());
        this.compatMappings = restored.compatMappings();
        this.gbufferLayout = loaded.gbuffer();
        activate(restored.preparation());
    }

    private void discardParked() {
        if (this.parked != null) {
            this.parked.preparation().runtime().close();
            this.parked = null;
        }
    }

    private void startLoad() {
        String name = this.manager.selectedPackName();
        Path packPath = name == null ? null : this.manager.packPath(name);
        Path settingsFile = name == null ? null : this.manager.packSettingsFile(name);
        this.manager.packWatcher().watch(packPath, settingsFile);
        if (name == null) {
            if (this.manager.setting(AvelConfig.SHADERS_ENABLED) && !this.manager.canRunPacks()) this.manager.showUnsupportedBackend();
            this.compatMappings = List.of();
            prepareRuntime(AvelLoadedPack.none());
            return;
        }
        ChaosGpuExecutor executor = ChaosGpu.executor();
        int glVersion = AvelGpuCapabilities.glVersion(executor);
        Map<String, String> macros = AvelPackLoader.glMacros(executor.vendor(), executor.renderer(), glVersion, AvelGpuCapabilities.maxGlslVersion(executor));
        Set<AvelPackFeature> supportedFeatures = AvelGpuCapabilities.packFeatures(executor);
        List<AvelPackCompatMapping> mappings = AvelPackCompat.readMappings(name);
        this.compatMappings = mappings;
        boolean isUpscaling = !this.isTemporalUpscaleDisabled && (this.manager.config().get(AvelConfig.ADAPTIVE_RENDER_SCALE) || this.manager.config().effectiveRenderScale(this.manager.gpuTier()) < 1.0F);
        this.pending = CompletableFuture.supplyAsync(() -> this.loadedPacks.load(settingsFile, () -> this.manager.openPack(name), packPath, name, macros, supportedFeatures, mappings, isUpscaling), Util.backgroundExecutor());
    }

    private void acceptLoaded(AvelLoadedPack loaded) {
        this.pending = null;
        if (!this.isReloadRequested) this.loadedAwaitingRuntime = loaded;
    }

    private void prepareRuntime(AvelLoadedPack loaded) {
        this.problems.clear();
        this.problems.addAll(loaded.problems());
        this.gbufferLayout = loaded.gbuffer();
        if (loaded.pack() == null) {
            deactivate(loaded.name());
            return;
        }
        try {
            this.preparation = new Preparation(loaded, createRuntime(loaded));
        } catch (RuntimeException exception) {
            failPipelineSetup(loaded.name(), exception);
        }
    }

    private AvelGraphRuntime createRuntime(AvelLoadedPack loaded) {
        AvelConfig current = this.manager.config();
        AvelGpuTier tier = this.manager.gpuTier();
        return new AvelGraphRuntime(this.manager, loaded.name(), loaded.pack(), loaded.elementVariants(), loaded.gbuffer(), loaded.appliesSkyColor(), loaded.textures(), loaded.nativeSources(), current.effectiveRenderScale(tier), current.effectiveShadowCadence(tier), AvelShadowLimits.of(tier, current), loaded.temporalUpscale());
    }

    private void advancePreparation() {
        Preparation prepared = this.preparation;
        try {
            if (!prepared.runtime().prepareProgramsForCurrentLevel() || !prepared.runtime().areMaterialsResolved()) return;
        } catch (RuntimeException exception) {
            this.preparation = null;
            prepared.runtime().close();
            failPipelineSetup(prepared.loaded().name(), exception);
            return;
        }
        this.preparation = null;
        activate(prepared);
    }

    private void activate(Preparation prepared) {
        AvelPackInfo previous = unloadRuntime();
        this.pack = prepared.loaded().pack();
        this.forcedOptions = prepared.loaded().forcedOptions();
        this.forcedOriginals = prepared.loaded().forcedOriginals();
        this.runtime = prepared.runtime();
        this.activeLoaded = prepared.loaded();
        this.manager.materials().install(this.runtime.materials());
        AvelWorld.install(this.runtime);
        Avel.LOGGER.info("Loaded shader pack {} ({} GPU tier)", prepared.loaded().name(), this.manager.gpuTier());
        this.manager.events().packLoaded(this.manager.currentPack(), previous != null && previous.name().equals(this.pack.name()));
    }

    private void failPipelineSetup(String name, RuntimeException exception) {
        Avel.LOGGER.error("Cannot start shader pack {}", name, exception);
        problem("Pipeline setup failed: " + exception);
        deactivate(name);
    }

    private void deactivate(String failedPackName) {
        unloadRuntime();
        this.manager.materials().install(AvelMaterials.EMPTY);
        this.pack = null;
        if (failedPackName != null) this.manager.events().packFailed(failedPackName, List.copyOf(this.problems));
    }

    private AvelPackInfo unloadRuntime() {
        AvelGraphRuntime unloaded = this.runtime;
        AvelPackInfo previous = detachRuntime();
        if (unloaded != null) unloaded.close();
        return previous;
    }

    private AvelPackInfo detachRuntime() {
        if (this.runtime == null) return null;
        AvelPackInfo previous = this.manager.currentPack();
        this.manager.events().packUnloaded(previous);
        AvelWorld.install(null);
        this.runtime = null;
        this.activeLoaded = null;
        return previous;
    }

    private void abandonPreparation() {
        this.loadedAwaitingRuntime = null;
        if (this.preparation != null) {
            this.preparation.runtime().close();
            this.preparation = null;
        }
    }
}

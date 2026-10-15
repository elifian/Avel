package dev.elifian.chaoslumen.common.runtime.pack;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.pack.LumenPackInfo;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.config.LumenConfig;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.compat.LumenPackCompat;
import dev.elifian.chaoslumen.common.pack.compat.LumenPackCompatMapping;
import dev.elifian.chaoslumen.common.pack.load.LumenPackLoader;
import dev.elifian.chaoslumen.common.pack.material.LumenMaterials;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackFeature;
import dev.elifian.chaoslumen.common.runtime.LumenGpuCapabilities;
import dev.elifian.chaoslumen.common.runtime.LumenGpuTier;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.effect.LumenShadowLimits;
import dev.elifian.chaoslumen.common.runtime.pass.LumenPipelineRuntime;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.Util;

public final class LumenPackLifecycle {
    private static final int MAX_PROBLEMS = 256;

    private final LumenRuntimeManager manager;
    private final List<String> problems = new CopyOnWriteArrayList<>();
    private volatile boolean isReloadRequested;
    private volatile boolean isRebuildRequested;
    private CompletableFuture<LumenLoadedPack> pending;
    private LumenLoadedPack loadedAwaitingRuntime;
    private Preparation preparation;
    private LumenLoadedPack activeLoaded;
    private Parked parked;
    private List<LumenPackCompatMapping> compatMappings = List.of();
    private volatile LumenPack pack;
    private LumenPipelineRuntime runtime;
    private volatile LumenGbufferLayout gbufferLayout = LumenGbufferLayout.defaults();
    private Map<String, String> forcedOptions;
    private Map<String, String> forcedOriginals = Map.of();
    private boolean isTemporalUpscaleDisabled;

    private record Preparation(LumenLoadedPack loaded, LumenPipelineRuntime runtime) {
    }

    private record Parked(Preparation preparation, List<String> problems, List<LumenPackCompatMapping> compatMappings) {
    }

    public LumenPackLifecycle(LumenRuntimeManager manager) {
        this.manager = manager;
    }

    public LumenPack pack() {
        return this.pack;
    }

    public LumenPipelineRuntime runtime() {
        return this.runtime;
    }

    public LumenGbufferLayout gbufferLayout() {
        return this.gbufferLayout;
    }

    public Map<String, String> forcedOptions() {
        return this.forcedOptions;
    }

    public Map<String, String> forcedOriginals() {
        return this.forcedOriginals;
    }

    public void tick() {
        if (this.runtime != null && this.pending == null && this.loadedAwaitingRuntime == null
                && this.preparation == null && !this.runtime.runsOn(ChaosGpu.executor())) {
            this.isReloadRequested = true;
        }
        if (this.isReloadRequested && this.pending == null) {
            this.isReloadRequested = false;
            this.isRebuildRequested = false;
            abandonPreparation();
            startLoad();
        }
        if (this.isRebuildRequested && !this.isReloadRequested && this.pending == null
                && this.loadedAwaitingRuntime == null) {
            this.isRebuildRequested = false;
            rebuildFromLoadedPack();
        }
        if (this.manager.setting(LumenConfig.SHOW_LOADING_PROGRESS)) {
            advanceLoadingStep();
        } else {
            finishLoading();
        }
        if (this.runtime != null && this.manager.setting(LumenConfig.WARMUP_ON_WORLD_LOAD)) {
            prepareProgramsForLevelBeingLoaded(this.runtime);
        }
    }

    private void advanceLoadingStep() {
        if (this.preparation != null) {
            advancePreparation();
        } else if (this.loadedAwaitingRuntime != null) {
            prepareLoadedRuntime();
        } else if (this.pending != null && this.pending.isDone()) {
            acceptLoaded(this.pending.join());
        }
    }

    private void finishLoading() {
        if (this.pending != null) {
            acceptLoaded(this.pending.join());
        }
        if (this.loadedAwaitingRuntime != null) {
            prepareLoadedRuntime();
        }
        if (this.preparation != null) {
            advancePreparation();
        }
    }

    private void prepareLoadedRuntime() {
        LumenLoadedPack loaded = this.loadedAwaitingRuntime;
        this.loadedAwaitingRuntime = null;
        prepareRuntime(loaded);
    }

    private static void prepareProgramsForLevelBeingLoaded(LumenPipelineRuntime current) {
        try {
            current.prepareProgramsForLevelBeingLoaded();
        } catch (RuntimeException exception) {
            ChaosLumen.LOGGER.warn("Could not prepare shaders while the world is loading", exception);
        }
    }

    public LumenLoadingStatus loadingStatus() {
        if (this.preparation != null) {
            LumenLoadingStatus compiling = this.preparation.runtime().loadingStatus();
            return compiling != null ? compiling : LumenLoadingStatus.COMPILING_SHADERS;
        }
        if (this.loadedAwaitingRuntime != null) {
            return LumenLoadingStatus.CREATING_RESOURCES;
        }
        if (this.pending != null || this.isReloadRequested && this.manager.selectedPackName() != null) {
            return LumenLoadingStatus.LOADING_PACK;
        }
        return this.runtime == null ? null : this.runtime.loadingStatus();
    }

    public List<String> problems() {
        return List.copyOf(this.problems);
    }

    public void problem(String message) {
        if (this.problems.size() < MAX_PROBLEMS && !this.problems.contains(message)) {
            this.problems.add(message);
            ChaosLumen.LOGGER.warn("[{}] {}", this.manager.selectedPackName(), message);
        }
    }

    public void runtimeProblem(LumenPipelineRuntime reporter, String message) {
        if (isBeingReplaced(reporter)) {
            ChaosLumen.LOGGER.debug("[{}] {} (pipeline is being replaced)", this.manager.selectedPackName(), message);
            return;
        }
        problem(message);
    }

    private boolean isBeingReplaced(LumenPipelineRuntime pipeline) {
        boolean isNewerLoadComing = this.isReloadRequested || this.pending != null || this.loadedAwaitingRuntime != null;
        boolean isActiveWhileSuccessorPrepares = pipeline == this.runtime && this.preparation != null;
        return isNewerLoadComing || isActiveWhileSuccessorPrepares;
    }

    public void reload() {
        discardParked();
        this.isReloadRequested = true;
    }

    public void rebuild() {
        discardParked();
        this.isRebuildRequested = true;
    }

    private void rebuildFromLoadedPack() {
        LumenLoadedPack loaded = this.preparation != null ? this.preparation.loaded() : this.activeLoaded;
        if (loaded == null || loaded.pack() == null) {
            return;
        }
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
        boolean isIdle = !this.isReloadRequested && this.pending == null && this.loadedAwaitingRuntime == null
                && this.preparation == null;
        if (isIdle && name == null && this.runtime != null) {
            park();
        } else if (isIdle && name != null && this.runtime == null && this.parked != null
                && this.parked.preparation().loaded().name().equals(name)) {
            unpark();
        } else {
            reload();
        }
    }

    public void clientResourcesReloaded() {
        discardParked();
        String name = this.manager.selectedPackName();
        boolean hasLoadedOrIsLoading = this.pack != null || this.pending != null
                || this.loadedAwaitingRuntime != null || this.preparation != null;
        if (name != null && hasLoadedOrIsLoading
                && !LumenPackCompat.readMappings(name).equals(this.compatMappings)) {
            reload();
        }
    }

    private void park() {
        this.parked = new Parked(new Preparation(this.activeLoaded, this.runtime), List.copyOf(this.problems),
                this.compatMappings);
        detachRuntime();
        this.pack = null;
        this.problems.clear();
        this.compatMappings = List.of();
        this.gbufferLayout = LumenGbufferLayout.defaults();
        this.manager.materials().install(LumenMaterials.EMPTY);
    }

    private void unpark() {
        Parked restored = this.parked;
        this.parked = null;
        LumenLoadedPack loaded = restored.preparation().loaded();
        this.problems.clear();
        this.problems.addAll(restored.problems());
        this.compatMappings = restored.compatMappings();
        this.gbufferLayout = loaded.gbuffer();
        this.manager.materials().install(loaded.pack().materials());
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
            this.compatMappings = List.of();
            prepareRuntime(LumenLoadedPack.none());
            return;
        }
        ChaosGpuExecutor executor = ChaosGpu.executor();
        int glVersion = LumenGpuCapabilities.glVersion(executor);
        Map<String, String> macros = LumenPackLoader.glMacros(executor.vendor(), executor.renderer(), glVersion,
                LumenGpuCapabilities.maxGlslVersion(executor));
        Set<LumenPackFeature> supportedFeatures = LumenGpuCapabilities.packFeatures(executor);
        List<LumenPackCompatMapping> mappings = LumenPackCompat.readMappings(name);
        this.compatMappings = mappings;
        boolean isUpscaling = !this.isTemporalUpscaleDisabled
                && this.manager.config().effectiveRenderScale(this.manager.gpuTier()) < 1.0F;
        this.pending = CompletableFuture.supplyAsync(
                () -> LumenLoadedPack.load(settingsFile, packPath, name, macros, supportedFeatures, mappings, isUpscaling),
                Util.backgroundExecutor());
    }

    private void acceptLoaded(LumenLoadedPack loaded) {
        this.pending = null;
        if (this.isReloadRequested) {
            loaded.closeSource();
        } else {
            this.loadedAwaitingRuntime = loaded;
        }
    }

    private void prepareRuntime(LumenLoadedPack loaded) {
        this.problems.clear();
        this.problems.addAll(loaded.problems());
        this.gbufferLayout = loaded.gbuffer();
        this.manager.materials().install(loaded.pack() == null ? LumenMaterials.EMPTY : loaded.pack().materials());
        if (loaded.pack() == null) {
            deactivate(loaded.name());
            return;
        }
        try {
            this.preparation = new Preparation(loaded, createRuntime(loaded));
        } catch (RuntimeException exception) {
            failPipelineSetup(loaded.name(), exception);
        } finally {
            loaded.source().close();
        }
    }

    private LumenPipelineRuntime createRuntime(LumenLoadedPack loaded) {
        LumenConfig current = this.manager.config();
        LumenGpuTier tier = this.manager.gpuTier();
        return new LumenPipelineRuntime(this.manager, loaded.pack(), loaded.elementVariants(), loaded.gbuffer(),
                loaded.appliesSkyColor(), loaded.textures(), current.effectiveRenderScale(tier),
                current.effectiveShadowCadence(tier),
                LumenShadowLimits.of(tier, current), loaded.temporalUpscale());
    }

    private void advancePreparation() {
        Preparation prepared = this.preparation;
        try {
            if (!prepared.runtime().prepareProgramsForCurrentLevel()) {
                return;
            }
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
        LumenPackInfo previous = unloadRuntime();
        this.pack = prepared.loaded().pack();
        this.forcedOptions = prepared.loaded().forcedOptions();
        this.forcedOriginals = prepared.loaded().forcedOriginals();
        this.runtime = prepared.runtime();
        this.activeLoaded = prepared.loaded();
        LumenWorld.install(this.runtime);
        ChaosLumen.LOGGER.info("Loaded shader pack {} ({} GPU tier)", prepared.loaded().name(),
                this.manager.gpuTier());
        this.manager.events().packLoaded(this.manager.currentPack(),
                previous != null && previous.name().equals(this.pack.name()));
    }

    private void failPipelineSetup(String name, RuntimeException exception) {
        ChaosLumen.LOGGER.error("Cannot start shader pack {}", name, exception);
        problem("Pipeline setup failed: " + exception);
        deactivate(name);
    }

    private void deactivate(String failedPackName) {
        unloadRuntime();
        this.pack = null;
        if (failedPackName != null) {
            this.manager.events().packFailed(failedPackName, List.copyOf(this.problems));
        }
    }

    private LumenPackInfo unloadRuntime() {
        LumenPipelineRuntime unloaded = this.runtime;
        LumenPackInfo previous = detachRuntime();
        if (unloaded != null) {
            unloaded.close();
        }
        return previous;
    }

    private LumenPackInfo detachRuntime() {
        if (this.runtime == null) {
            return null;
        }
        LumenPackInfo previous = this.manager.currentPack();
        this.manager.events().packUnloaded(previous);
        LumenWorld.install(null);
        this.runtime = null;
        this.activeLoaded = null;
        this.manager.profiler().restart();
        return previous;
    }

    private void abandonPreparation() {
        if (this.loadedAwaitingRuntime != null) {
            this.loadedAwaitingRuntime.closeSource();
            this.loadedAwaitingRuntime = null;
        }
        if (this.preparation != null) {
            this.preparation.runtime().close();
            this.preparation = null;
        }
    }
}

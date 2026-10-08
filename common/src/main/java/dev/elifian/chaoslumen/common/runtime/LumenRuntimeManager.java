package dev.elifian.chaoslumen.common.runtime;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.control.LumenElementControl;
import dev.elifian.chaoslumen.common.api.control.LumenElementMode;
import dev.elifian.chaoslumen.common.api.control.LumenOverrideInfo;
import dev.elifian.chaoslumen.common.api.control.LumenProgramControl;
import dev.elifian.chaoslumen.common.api.control.LumenSceneControl;
import dev.elifian.chaoslumen.common.api.control.LumenSceneValue;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.api.event.LumenListener;
import dev.elifian.chaoslumen.common.api.material.LumenMaterialRegistry;
import dev.elifian.chaoslumen.common.api.pack.LumenPackInfo;
import dev.elifian.chaoslumen.common.api.pack.LumenPackOptions;
import dev.elifian.chaoslumen.common.api.pass.LumenPhase;
import dev.elifian.chaoslumen.common.api.pass.LumenPhaseRenderer;
import dev.elifian.chaoslumen.common.api.pass.LumenStage;
import dev.elifian.chaoslumen.common.api.pass.LumenTargetInfo;
import dev.elifian.chaoslumen.common.api.shader.LumenInjectionProvider;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramProvider;
import dev.elifian.chaoslumen.common.api.shader.LumenUniformProvider;
import dev.elifian.chaoslumen.common.api.shadow.LumenShadowControl;
import dev.elifian.chaoslumen.common.api.surface.LumenGbuffer;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.config.LumenConfig;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.compat.LumenElementVariantPacks;
import dev.elifian.chaoslumen.common.pack.compat.LumenPackCompat;
import dev.elifian.chaoslumen.common.pack.compat.LumenPackCompatMapping;
import dev.elifian.chaoslumen.common.pack.load.LumenPackLoader;
import dev.elifian.chaoslumen.common.pack.material.LumenMaterials;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionStore;
import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.properties.LumenIrisFeature;
import dev.elifian.chaoslumen.common.pack.source.LumenPackSource;
import dev.elifian.chaoslumen.common.profiler.LumenProfiler;
import dev.elifian.chaoslumen.common.runtime.chunk.LumenChunkTransformRegistry;
import dev.elifian.chaoslumen.common.runtime.control.LumenElementControlImpl;
import dev.elifian.chaoslumen.common.runtime.control.LumenEvents;
import dev.elifian.chaoslumen.common.runtime.control.LumenHandControlImpl;
import dev.elifian.chaoslumen.common.runtime.control.LumenLightmapImpl;
import dev.elifian.chaoslumen.common.runtime.control.LumenObjectEffectsImpl;
import dev.elifian.chaoslumen.common.runtime.control.LumenOverrideClock;
import dev.elifian.chaoslumen.common.runtime.control.LumenOverridePolicy;
import dev.elifian.chaoslumen.common.runtime.control.LumenOverrideTarget;
import dev.elifian.chaoslumen.common.runtime.control.LumenPackOptionsImpl;
import dev.elifian.chaoslumen.common.runtime.control.LumenPostEffectsImpl;
import dev.elifian.chaoslumen.common.runtime.control.LumenProgramControlImpl;
import dev.elifian.chaoslumen.common.runtime.control.LumenParticleControlImpl;
import dev.elifian.chaoslumen.common.runtime.control.LumenSceneControlImpl;
import dev.elifian.chaoslumen.common.runtime.control.LumenScopeCamera;
import dev.elifian.chaoslumen.common.runtime.control.LumenShadowControlImpl;
import dev.elifian.chaoslumen.common.runtime.control.LumenWorldStateEvents;
import dev.elifian.chaoslumen.common.runtime.decal.LumenDecalRegistry;
import dev.elifian.chaoslumen.common.runtime.light.LumenLightRegistry;
import dev.elifian.chaoslumen.common.runtime.material.LumenMaterialRegistryImpl;
import dev.elifian.chaoslumen.common.runtime.material.LumenSurfaceEffects;
import dev.elifian.chaoslumen.common.runtime.view.LumenViewsImpl;
import dev.elifian.chaoslumen.common.world.LumenFrameInput;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import dev.elifian.chaoslumen.common.world.LumenWorldControl;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;
import dev.elifian.chaoslumen.common.world.render.LumenParticleShadowCasters;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.ToIntFunction;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

public final class LumenRuntimeManager implements LumenApi {
    private static final LumenRuntimeManager INSTANCE = new LumenRuntimeManager();

    private final List<String> problems = new CopyOnWriteArrayList<>();
    private final LumenOverrideClock clock = new LumenOverrideClock(Util::getMillis);
    private final LumenSceneControlImpl scene = new LumenSceneControlImpl(this.clock);
    private final LumenElementControlImpl elements = new LumenElementControlImpl(this.clock, this.scene, this::problem);
    private final LumenProgramControlImpl programs = new LumenProgramControlImpl(this.clock);
    private final LumenPostEffectsImpl postEffects = new LumenPostEffectsImpl(this.clock);
    private final LumenChunkTransformRegistry chunkTransforms = new LumenChunkTransformRegistry();
    private final LumenEvents events = new LumenEvents(this::problem);
    private final LumenPackOptionsImpl options = new LumenPackOptionsImpl(this);
    private final LumenMaterialRegistryImpl materials = new LumenMaterialRegistryImpl();
    private final List<LumenProgramProvider> programProviders = new CopyOnWriteArrayList<>();
    private final List<LumenInjectionProvider> injectionProviders = new CopyOnWriteArrayList<>();
    private final List<LumenUniformProvider> uniformProviders = new CopyOnWriteArrayList<>();
    private final LumenFramePacer framePacer = new LumenFramePacer(this::config, this::isActive);
    private final LumenProfiler profiler = new LumenProfiler(this::profilerOverlayEnabled,
            this::profilerSpikeLogEnabled, this::profilerLogIntervalSeconds, this.framePacer::pacedFrameNanos);
    private final LumenExampleSwitch examples = new LumenExampleSwitch(this);
    private final LumenWorldStateEvents worldStateEvents = new LumenWorldStateEvents();
    private final LumenShadowControlImpl shadows = new LumenShadowControlImpl();
    private final LumenPhaseRenderers phaseRenderers = new LumenPhaseRenderers(this::problem);
    private final LumenLightRegistry lights = new LumenLightRegistry();
    private final LumenParticleControlImpl particles =
            new LumenParticleControlImpl(this::registerParticleShadowCasters);
    private final LumenHandControlImpl hands = new LumenHandControlImpl(this.clock);
    private final LumenLightmapImpl lightmap = new LumenLightmapImpl(this.clock);
    private final LumenDecalRegistry decals =
            new LumenDecalRegistry(this::registerInjectionProvider, this.clock::liveMillis);
    private final LumenObjectEffectsImpl objects = new LumenObjectEffectsImpl(this.clock);
    private final LumenViewsImpl views = new LumenViewsImpl();
    private final LumenSurfaceEffects surfaceEffects = new LumenSurfaceEffects();
    private LumenConfig config;
    private LumenGpuTier tier;
    private volatile boolean reloadRequested;
    private CompletableFuture<Loaded> pending;
    private Loaded loadedAwaitingRuntime;
    private Preparation preparation;
    private List<LumenPackCompatMapping> compatMappings = List.of();
    private volatile LumenPack pack;
    private LumenPipelineRuntime runtime;
    private LumenPhase phase;
    private LumenScopeCamera scopeCamera;
    private final Map<ResourceLocation, ResourceLocation> packDimensionsByLevelDimension = new HashMap<>();
    private volatile LumenGbufferLayout gbufferLayout = LumenGbufferLayout.defaults();
    private final LumenGbuffer gbuffer = () -> this.gbufferLayout;

    private Map<String, String> forcedOptions;
    private boolean isTemporalUpscaleDisabled;
    private Map<String, String> forcedOriginals = Map.of();

    private record Loaded(String name, LumenPack pack, LumenElementVariantPacks elementVariants,
            LumenGbufferLayout gbuffer, LumenPackSource source, List<String> problems, Map<String, String> forcedOptions,
            Map<String, String> forcedOriginals) {
        boolean temporalUpscale() {
            return this.forcedOptions != null;
        }
    }

    private record Preparation(Loaded loaded, LumenPipelineRuntime runtime) {
    }

    private LumenRuntimeManager() {
        LumenWorld.installControl(new LumenWorldControl() {
            @Override
            public void beginFrame(float partialTick) {
                beginControlFrame(partialTick);
            }

            @Override
            public void endFrame() {
                if (!LumenRuntimeManager.this.events.isEmpty()) {
                    LumenRuntimeManager.this.events.frameEnd();
                }
            }

            @Override
            public void enterPhase(LumenWorldPhase phase) {
                worldPhase(phase);
            }

            @Override
            public void phaseEntered(LumenWorldPhase phase) {
                LumenRuntimeManager.this.phaseRenderers.phaseEntered(apiPhase(phase));
            }

            @Override
            public LumenElementMode mode(LumenSkyElement element) {
                return LumenRuntimeManager.this.elements.currentMode(element);
            }

            @Override
            public void renderModElement(LumenSkyElement element, LumenFrameInput frameInput) {
                LumenRuntimeManager.this.elements.render(element, frameInput, LumenRuntimeManager.this.profiler);
            }

            @Override
            public float[] spriteTint(LumenSkyElement element) {
                return LumenRuntimeManager.this.elements.spriteTint(element);
            }

            @Override
            public float overrideSceneFloat(LumenSceneValue value, float base) {
                return LumenRuntimeManager.this.scene.applyFloat(value, base);
            }

            @Override
            public int overrideSceneInt(LumenSceneValue value, int base) {
                return LumenRuntimeManager.this.scene.applyInt(value, base);
            }

            @Override
            public boolean overrideSceneVec3(LumenSceneValue value, float[] rgb) {
                if (!LumenRuntimeManager.this.scene.isOverridden(value)) {
                    return false;
                }
                LumenRuntimeManager.this.scene.applyVec3(value, rgb);
                return true;
            }

            @Override
            public ResourceLocation overrideSceneTexture(LumenSceneValue value) {
                return LumenRuntimeManager.this.scene.texture(value);
            }

            @Override
            public int materialVersion() {
                return LumenRuntimeManager.this.materials.changeCount();
            }
        });
    }

    public static LumenRuntimeManager get() {
        return INSTANCE;
    }

    public void initialise() {
        this.reloadRequested = true;
    }

    public void renderTick() {
        this.examples.setPackActive(isActive());
        if (this.reloadRequested && this.pending == null) {
            this.reloadRequested = false;
            abandonPreparation();
            startLoad();
        }
        if (this.preparation != null) {
            advancePreparation();
        } else if (this.loadedAwaitingRuntime != null) {
            Loaded loaded = this.loadedAwaitingRuntime;
            this.loadedAwaitingRuntime = null;
            prepareRuntime(loaded);
        } else if (this.pending != null && this.pending.isDone()) {
            acceptLoaded(this.pending.join());
        }
        if (this.runtime != null && warmupOnWorldLoadEnabled()) {
            prepareProgramsForLevelBeingLoaded(this.runtime);
        }
    }

    private void prepareProgramsForLevelBeingLoaded(LumenPipelineRuntime current) {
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
        if (this.pending != null || this.reloadRequested && selectedPackName() != null) {
            return LumenLoadingStatus.LOADING_PACK;
        }
        return this.runtime == null ? null : this.runtime.loadingStatus();
    }

    public Path shaderpacksDirectory() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("shaderpacks");
    }

    public String selectedPackName() {
        return config().shadersEnabled ? configuredPackName() : null;
    }

    public String configuredPackName() {
        String name = config().packName;
        return name == null || name.isEmpty() ? null : name;
    }

    public boolean shadersEnabled() {
        return config().shadersEnabled;
    }

    public float renderScaleSetting() {
        return config().renderScale;
    }

    public int shadowCadenceSetting() {
        return config().shadowCadence;
    }

    public int shadowDistanceSetting() {
        return config().shadowDistance;
    }

    public LumenGpuTier gpuTier() {
        if (this.tier == null) {
            LumenGpuTier forced = LumenGpuTier.parse(config().gpuTier);
            this.tier = forced != null ? forced : LumenGpuTier.detect(ChaosGpu.executor());
        }
        return this.tier;
    }

    public void applyRendererSettings(boolean enabled, String pack, float renderScale, int shadowCadence,
            int shadowDistance) {
        LumenConfig current = config();
        String packName = pack == null || pack.isEmpty() ? null : pack;
        if (current.shadersEnabled == enabled && Objects.equals(current.packName, packName)
                && current.renderScale == renderScale && current.shadowCadence == shadowCadence
                && current.shadowDistance == shadowDistance) {
            return;
        }
        setShadersEnabled(current, enabled);
        current.packName = packName;
        current.renderScale = renderScale;
        current.shadowCadence = shadowCadence;
        current.shadowDistance = shadowDistance;
        current.save(configDirectory());
        reload();
    }

    public LumenPack loadedPack() {
        return this.pack;
    }

    public String readPackFile(String path) {
        String name = selectedPackName();
        if (name == null) {
            return null;
        }
        try (LumenPackSource source = LumenPackLoader.open(shaderpacksDirectory().resolve(name))) {
            String match = source.exists(path) ? path : matchIgnoringCase(source, path);
            return match == null ? null : source.read(match);
        } catch (IOException exception) {
            ChaosLumen.LOGGER.warn("Cannot read {} from {}: {}", path, name, exception.getMessage());
            return null;
        }
    }

    private static String matchIgnoringCase(LumenPackSource source, String path) {
        int slash = path.lastIndexOf('/');
        for (String candidate : source.list(slash < 0 ? "" : path.substring(0, slash))) {
            if (candidate.equalsIgnoreCase(path)) {
                return candidate;
            }
        }
        return null;
    }

    public void applyOptions(Map<String, String> values, String profile) {
        LumenPack current = this.pack;
        Map<String, String> stored = new LinkedHashMap<>(values);
        Map<String, String> changed = new LinkedHashMap<>();
        if (current != null) {
            for (String option : current.options().options().keySet()) {
                String old = current.options().value(option);
                String value = values.getOrDefault(option, current.options().options().get(option).defaultValue());
                if (Objects.equals(old, value)) {
                    continue;
                }
                if (this.events.optionChanging(option, old, value)) {
                    changed.put(option, value);
                } else if (old.equals(current.options().options().get(option).defaultValue())) {
                    stored.remove(option);
                } else {
                    stored.put(option, old);
                }
            }
        }
        storeOptions(stored, profile, changed);
    }

    public void storeOptions(Map<String, String> values, String profile, Map<String, String> changed) {
        String name = selectedPackName();
        if (name == null) {
            return;
        }
        this.options.reset();
        if (this.forcedOptions != null) {
            values = new HashMap<>(values);
            for (Map.Entry<String, String> forced : this.forcedOptions.entrySet()) {
                if (Objects.equals(values.get(forced.getKey()), forced.getValue())) {
                    String original = this.forcedOriginals.get(forced.getKey());
                    if (original == null) {
                        values.remove(forced.getKey());
                    } else {
                        values.put(forced.getKey(), original);
                    }
                }
            }
        }
        try {
            LumenOptionStore.write(shaderpacksDirectory(), name, values, profile);
        } catch (IOException exception) {
            ChaosLumen.LOGGER.error("Cannot store options of {}", name, exception);
        }
        if (!changed.isEmpty()) {
            this.events.optionsChanged(Map.copyOf(changed));
        }
        reload();
    }

    public List<String> lastProblems() {
        return List.copyOf(this.problems);
    }

    void problem(String message) {
        if (this.problems.size() < 256 && !this.problems.contains(message)) {
            this.problems.add(message);
            ChaosLumen.LOGGER.warn("[{}] {}", selectedPackName(), message);
        }
    }

    void runtimeProblem(LumenPipelineRuntime reporter, String message) {
        if (isBeingReplaced(reporter)) {
            ChaosLumen.LOGGER.debug("[{}] {} (pipeline is being replaced)", selectedPackName(), message);
            return;
        }
        problem(message);
    }

    private boolean isBeingReplaced(LumenPipelineRuntime pipeline) {
        boolean isNewerLoadComing = this.reloadRequested || this.pending != null || this.loadedAwaitingRuntime != null;
        boolean isActiveWhileSuccessorPrepares = pipeline == this.runtime && this.preparation != null;
        return isNewerLoadComing || isActiveWhileSuccessorPrepares;
    }

    LumenConfig config() {
        if (this.config == null) {
            this.config = LumenConfig.load(configDirectory());
            this.clock.setOverrideFilter(LumenOverridePolicy.readFrom(this.config).toFilter());
        }
        return this.config;
    }

    void saveConfig() {
        config().save(configDirectory());
    }

    public LumenExampleSwitch examples() {
        return this.examples;
    }

    public LumenOverridePolicy overridePolicy() {
        return LumenOverridePolicy.readFrom(config());
    }

    public Set<String> knownOwners() {
        Set<String> owners = new TreeSet<>(this.clock.owners());
        owners.addAll(config().blockedOwners);
        owners.addAll(config().blockedTargetKeysByOwner.keySet());
        return owners;
    }

    public Set<LumenOverrideTarget> knownTargets(String owner) {
        Set<LumenOverrideTarget> targets = new TreeSet<>(this.clock.targetsOf(owner));
        targets.addAll(overridePolicy().blockedTargetsOf(owner));
        return targets;
    }

    public void applyOverridePolicy(LumenOverridePolicy policy) {
        LumenConfig current = config();
        policy.writeTo(current);
        current.save(configDirectory());
        this.clock.setOverrideFilter(policy.toFilter());
    }

    public boolean profilerOverlayEnabled() {
        return config().profilerOverlay;
    }

    public void setProfilerOverlayEnabled(boolean enabled) {
        LumenConfig current = config();
        if (current.profilerOverlay == enabled) {
            return;
        }
        current.profilerOverlay = enabled;
        current.save(configDirectory());
    }

    public boolean profilerSpikeLogEnabled() {
        return config().profilerSpikeLog;
    }

    public void setProfilerSpikeLogEnabled(boolean enabled) {
        LumenConfig current = config();
        if (current.profilerSpikeLog == enabled) {
            return;
        }
        current.profilerSpikeLog = enabled;
        current.save(configDirectory());
    }

    public int profilerLogIntervalSeconds() {
        return config().profilerLogIntervalSeconds;
    }

    public void setProfilerLogIntervalSeconds(int seconds) {
        LumenConfig current = config();
        if (current.profilerLogIntervalSeconds == seconds) {
            return;
        }
        current.profilerLogIntervalSeconds = seconds;
        current.save(configDirectory());
    }

    public LumenProfiler profiler() {
        return this.profiler;
    }

    public boolean adaptiveFramePacingEnabled() {
        return config().adaptiveFramePacing;
    }

    public void setAdaptiveFramePacingEnabled(boolean enabled) {
        LumenConfig current = config();
        if (current.adaptiveFramePacing == enabled) {
            return;
        }
        current.adaptiveFramePacing = enabled;
        current.save(configDirectory());
    }

    public boolean idleThrottlingEnabled() {
        return config().idleThrottling;
    }

    public void setIdleThrottlingEnabled(boolean enabled) {
        LumenConfig current = config();
        if (current.idleThrottling == enabled) {
            return;
        }
        current.idleThrottling = enabled;
        current.save(configDirectory());
    }

    public boolean showLoadingProgressEnabled() {
        return config().showLoadingProgress;
    }

    public void setShowLoadingProgressEnabled(boolean enabled) {
        LumenConfig current = config();
        if (current.showLoadingProgress == enabled) {
            return;
        }
        current.showLoadingProgress = enabled;
        current.save(configDirectory());
    }

    public boolean warmupOnWorldLoadEnabled() {
        return config().warmupOnWorldLoad;
    }

    public void setWarmupOnWorldLoadEnabled(boolean enabled) {
        LumenConfig current = config();
        if (current.warmupOnWorldLoad == enabled) {
            return;
        }
        current.warmupOnWorldLoad = enabled;
        current.save(configDirectory());
    }

    public boolean shaderCacheEnabled() {
        return config().shaderCache;
    }

    public void setShaderCacheEnabled(boolean enabled) {
        LumenConfig current = config();
        if (current.shaderCache == enabled) {
            return;
        }
        current.shaderCache = enabled;
        current.save(configDirectory());
    }

    public int framePacingTargetFps() {
        return config().effectiveFramePacingTargetFps();
    }

    public void setFramePacingTargetFps(int framesPerSecond) {
        LumenConfig current = config();
        if (current.framePacingTargetFps == framesPerSecond) {
            return;
        }
        current.framePacingTargetFps = framesPerSecond;
        current.save(configDirectory());
    }

    public int menuFps() {
        return config().effectiveMenuFps();
    }

    public void setMenuFps(int framesPerSecond) {
        LumenConfig current = config();
        if (current.menuFps == framesPerSecond) {
            return;
        }
        current.menuFps = framesPerSecond;
        current.save(configDirectory());
    }

    public int backgroundFps() {
        return config().effectiveBackgroundFps();
    }

    public void setBackgroundFps(int framesPerSecond) {
        LumenConfig current = config();
        if (current.backgroundFps == framesPerSecond) {
            return;
        }
        current.backgroundFps = framesPerSecond;
        current.save(configDirectory());
    }

    public LumenFramePacer framePacer() {
        return this.framePacer;
    }

    private void beginControlFrame(float partialTick) {
        config();
        Minecraft minecraft = Minecraft.getInstance();
        this.scopeCamera = LumenScopeCamera.capture(minecraft.level, minecraft.gameRenderer.getMainCamera(),
                this.scopeCamera);
        this.scene.beginFrame(partialTick, this.scopeCamera);
        this.elements.beginFrame(this.events, this.scopeCamera);
        this.programs.beginFrame();
        this.postEffects.beginFrame();
        this.phaseRenderers.beginFrame();
        if (!this.events.isEmpty()) {
            this.events.frameBegin(partialTick);
        }
        this.worldStateEvents.update(Minecraft.getInstance().level, this.events);
        boolean needsSurfaceEffects = this.materials.hasEmissions() || this.objects.hasEverApplied();
        if (needsSurfaceEffects && this.surfaceEffects.activate()) {
            registerInjectionProvider(this.surfaceEffects);
        }
    }

    private void setShadersEnabled(LumenConfig current, boolean enabled) {
        if (current.shadersEnabled != enabled) {
            current.shadersEnabled = enabled;
            this.events.shadersToggled(enabled);
        }
    }

    private void worldPhase(LumenWorldPhase world) {
        LumenPhase next = apiPhase(world);
        LumenPhase previous = this.phase;
        if (next == previous) {
            return;
        }
        this.phase = next;
        this.phaseRenderers.phaseEnding(previous, next);
        if (this.events.isEmpty()) {
            return;
        }
        if (previous != null) {
            this.events.phaseEnd(previous);
        }
        if (next != null) {
            this.events.phaseBegin(next);
        }
    }

    private static LumenPhase apiPhase(LumenWorldPhase world) {
        return switch (world) {
            case FRAME_BEGIN, FRAME_END -> null;
            case SKY -> LumenPhase.SKY;
            case TERRAIN_OPAQUE -> LumenPhase.TERRAIN_OPAQUE;
            case ENTITIES -> LumenPhase.ENTITIES;
            case BLOCK_ENTITIES -> LumenPhase.BLOCK_ENTITIES;
            case DESTROY_OVERLAY -> LumenPhase.DESTROY_OVERLAY;
            case HAND -> LumenPhase.HAND;
            case DEFERRED -> LumenPhase.DEFERRED;
            case TERRAIN_TRANSLUCENT -> LumenPhase.TERRAIN_TRANSLUCENT;
            case TRIPWIRE -> LumenPhase.TRIPWIRE;
            case PARTICLES -> LumenPhase.PARTICLES;
            case CLOUDS -> LumenPhase.CLOUDS;
            case WEATHER -> LumenPhase.WEATHER;
            case WORLD_BORDER -> LumenPhase.WORLD_BORDER;
            case HAND_TRANSLUCENT -> LumenPhase.HAND_TRANSLUCENT;
            case COMPOSITE -> LumenPhase.COMPOSITE;
            case FINAL -> LumenPhase.FINAL;
        };
    }

    LumenSceneControlImpl scene() {
        return this.scene;
    }

    LumenElementControlImpl elements() {
        return this.elements;
    }

    LumenProgramControlImpl programs() {
        return this.programs;
    }

    public LumenEvents events() {
        return this.events;
    }

    List<LumenProgramProvider> programProviders() {
        return this.programProviders;
    }

    List<LumenInjectionProvider> injectionProviders() {
        return this.injectionProviders;
    }

    List<LumenUniformProvider> uniformProviders() {
        return this.uniformProviders;
    }

    @Override
    public boolean isActive() {
        return this.runtime != null;
    }

    @Override
    public LumenPackInfo currentPack() {
        LumenPack current = this.pack;
        if (current == null) {
            return null;
        }
        boolean sky = false;
        boolean shadows = false;
        for (LumenDimension dimension : current.dimensions()) {
            sky |= current.resolve(dimension, LumenProgramKind.GBUFFERS_SKYBASIC) != null
                    || current.resolve(dimension, LumenProgramKind.GBUFFERS_SKYTEXTURED) != null;
            shadows |= current.resolve(dimension, LumenProgramKind.SHADOW) != null;
        }
        boolean compute = false;
        for (Map<?, ?> chains : current.computeChains().values()) {
            compute |= !chains.isEmpty();
        }
        return new LumenPackInfo(current.name(), current.options().profile(), sky, shadows, compute, lastProblems());
    }

    @Override
    public List<String> availablePacks() {
        return LumenPackLoader.discover(shaderpacksDirectory());
    }

    @Override
    public void selectPack(String name) {
        LumenConfig current = config();
        if (name == null || name.isEmpty()) {
            setShadersEnabled(current, false);
        } else {
            current.packName = name;
            setShadersEnabled(current, true);
        }
        current.save(configDirectory());
        reload();
    }

    void disableTemporalUpscale() {
        if (!this.isTemporalUpscaleDisabled) {
            this.isTemporalUpscaleDisabled = true;
            reload();
        }
    }

    @Override
    public void reload() {
        this.reloadRequested = true;
    }

    @Override
    public LumenSceneControl sceneControl() {
        return this.scene;
    }

    @Override
    public LumenElementControl elementControl() {
        return this.elements;
    }

    @Override
    public LumenProgramControl programControl() {
        return this.programs;
    }

    @Override
    public LumenShadowControl shadows() {
        return this.shadows;
    }

    @Override
    public LumenPhaseRenderer.Registration registerPhaseRenderer(LumenPhaseRenderer.Registration registration) {
        this.phaseRenderers.register(registration);
        return registration;
    }

    @Override
    public void unregisterPhaseRenderer(LumenPhaseRenderer.Registration registration) {
        this.phaseRenderers.unregister(registration);
    }

    LumenShadowControlImpl shadowControl() {
        return this.shadows;
    }

    LumenPhaseRenderers phaseRenderers() {
        return this.phaseRenderers;
    }

    @Override
    public void renderDimensionAs(ResourceKey<Level> dimension, ResourceKey<Level> packDimension) {
        this.packDimensionsByLevelDimension.put(dimension.location(), packDimension.location());
    }

    @Override
    public void clearDimensionMapping(ResourceKey<Level> dimension) {
        this.packDimensionsByLevelDimension.remove(dimension.location());
    }

    ResourceLocation dimensionReference(ResourceLocation levelDimension) {
        return this.packDimensionsByLevelDimension.get(levelDimension);
    }

    @Override
    public LumenPackOptions packOptions() {
        return this.options;
    }

    @Override
    public void clearOverrides(String owner) {
        this.scene.clearAll(owner);
        this.elements.clearAll(owner);
        this.programs.clearAll(owner);
        this.postEffects.clearAll(owner);
        this.shadows.clear(owner);
        this.hands.clear(owner);
        this.lightmap.clear(owner);
        this.objects.clear(owner);
        this.decals.clear(owner);
        this.views.clear(owner);
    }

    @Override
    public List<LumenOverrideInfo> activeOverrides() {
        List<LumenOverrideInfo> overrides = new ArrayList<>();
        this.scene.collect(overrides);
        this.elements.collect(overrides);
        this.programs.collect(overrides);
        this.postEffects.collect(overrides);
        this.hands.collect(overrides);
        this.lightmap.collect(overrides);
        this.objects.collect(overrides);
        return overrides;
    }

    @Override
    public void registerOwner(String owner) {
        Objects.requireNonNull(owner, "owner");
        if (owner.isEmpty()) {
            throw new IllegalArgumentException("Override owner must not be empty");
        }
        this.clock.registerOwner(owner);
    }

    @Override
    public Map<String, LumenStage> passes() {
        return this.runtime == null ? Map.of() : this.runtime.passes();
    }

    @Override
    public List<LumenTargetInfo> targets() {
        return this.runtime == null ? List.of() : this.runtime.targetInfo();
    }

    @Override
    public String activeProgram(LumenProgramFamily family) {
        return this.runtime == null ? null : this.runtime.activeProgram(family);
    }

    @Override
    public LumenMaterialRegistryImpl materials() {
        return this.materials;
    }

    @Override
    public LumenGbuffer gbuffer() {
        return this.gbuffer;
    }

    @Override
    public void registerProgramProvider(LumenProgramProvider provider) {
        insert(this.programProviders, provider, LumenProgramProvider::priority);
        reload();
    }

    @Override
    public void registerInjectionProvider(LumenInjectionProvider provider) {
        insert(this.injectionProviders, provider, LumenInjectionProvider::priority);
        reload();
    }

    private static <T> void insert(List<T> list, T element, ToIntFunction<T> priority) {
        int value = priority.applyAsInt(element);
        int index = 0;
        while (index < list.size() && priority.applyAsInt(list.get(index)) >= value) {
            index++;
        }
        list.add(index, element);
    }

    @Override
    public void registerUniformProvider(LumenUniformProvider provider) {
        this.uniformProviders.add(provider);
        reload();
    }

    @Override
    public void unregisterProgramProvider(LumenProgramProvider provider) {
        if (this.programProviders.remove(provider)) {
            reload();
        }
    }

    @Override
    public void unregisterInjectionProvider(LumenInjectionProvider provider) {
        if (this.injectionProviders.remove(provider)) {
            reload();
        }
    }

    @Override
    public void unregisterUniformProvider(LumenUniformProvider provider) {
        if (this.uniformProviders.remove(provider)) {
            reload();
        }
    }

    @Override
    public void registerListener(LumenListener listener) {
        this.events.add(Objects.requireNonNull(listener, "listener"));
    }

    @Override
    public void unregisterListener(LumenListener listener) {
        this.events.remove(listener);
    }

    public void clientResourcesReloaded() {
        String name = selectedPackName();
        boolean hasLoadedOrIsLoading = this.pack != null || this.pending != null
                || this.loadedAwaitingRuntime != null || this.preparation != null;
        if (name != null && hasLoadedOrIsLoading
                && !LumenPackCompat.readMappings(name).equals(this.compatMappings)) {
            reload();
        }
    }

    private void startLoad() {
        String name = selectedPackName();
        if (name == null) {
            this.compatMappings = List.of();
            prepareRuntime(new Loaded(null, null, null, LumenGbufferLayout.defaults(), null, List.of(), null, Map.of()));
            return;
        }
        ChaosGpuExecutor executor = ChaosGpu.executor();
        int glVersion = LumenGpuCapabilities.glVersion(executor);
        Map<String, String> macros = LumenPackLoader.glMacros(executor.vendor(), executor.renderer(), glVersion,
                LumenGpuCapabilities.maxGlslVersion(executor));
        Set<LumenIrisFeature> supportedFeatures = LumenGpuCapabilities.irisFeatures(executor);
        Path directory = shaderpacksDirectory();
        List<LumenPackCompatMapping> mappings = LumenPackCompat.readMappings(name);
        this.compatMappings = mappings;
        boolean isUpscaling = !this.isTemporalUpscaleDisabled && config().effectiveRenderScale(gpuTier()) < 1.0F;
        this.pending = CompletableFuture.supplyAsync(
                () -> load(directory, name, macros, supportedFeatures, mappings, isUpscaling),
                Util.backgroundExecutor());
    }

    private static Loaded load(Path directory, String name, Map<String, String> macros,
            Set<LumenIrisFeature> supportedFeatures, List<LumenPackCompatMapping> mappings, boolean isUpscaling) {
        LumenPackSource source = null;
        try {
            Path packPath = directory.resolve(name);
            source = LumenPackLoader.open(packPath);
            LumenPackSource openSource = source;
            LumenOptionStore.SavedSettings stored = LumenOptionStore.read(directory, name);
            LumenPack loaded = LumenPackLoader.load(source, stored.values(), stored.profile(), macros,
                    supportedFeatures);
            Map<String, String> temporalOptions = isUpscaling
                    ? LumenPackCompat.temporalUpscaleOptions(packPath, loaded, mappings)
                    : null;
            Map<String, String> values = stored.values();
            if (temporalOptions != null && !temporalOptions.isEmpty()) {
                values = withOverrides(values, temporalOptions);
                loaded = LumenPackLoader.load(source, values, stored.profile(), macros, supportedFeatures);
            }
            Map<String, String> baseValues = values;
            LumenElementVariantPacks elementVariants = LumenPackCompat.elementVariants(packPath, loaded, mappings,
                    overrides -> LumenPackLoader.load(openSource, withOverrides(baseValues, overrides),
                            stored.profile(), macros, supportedFeatures),
                    Util.backgroundExecutor());
            LumenGbufferLayout gbuffer = LumenPackCompat.gbufferLayout(packPath, loaded, mappings);
            Map<String, String> originals = new HashMap<>();
            if (temporalOptions != null) {
                for (String option : temporalOptions.keySet()) {
                    String original = stored.values().get(option);
                    if (original != null) {
                        originals.put(option, original);
                    }
                }
            }
            return new Loaded(name, loaded, elementVariants, gbuffer, source, List.of(), temporalOptions, originals);
        } catch (Exception exception) {
            if (source != null) {
                source.close();
            }
            ChaosLumen.LOGGER.error("Cannot load shader pack {}", name, exception);
            String message = exception.getMessage() == null ? exception.toString() : exception.getMessage();
            return new Loaded(name, null, null, LumenGbufferLayout.defaults(), null, List.of(message.split("\n")),
                    null, Map.of());
        }
    }

    private static Map<String, String> withOverrides(Map<String, String> userValues, Map<String, String> overrides) {
        Map<String, String> values = new HashMap<>(userValues);
        values.putAll(overrides);
        return values;
    }

    private void acceptLoaded(Loaded loaded) {
        this.pending = null;
        if (this.reloadRequested) {
            closeSource(loaded);
        } else {
            this.loadedAwaitingRuntime = loaded;
        }
    }

    private void prepareRuntime(Loaded loaded) {
        this.problems.clear();
        this.problems.addAll(loaded.problems());
        this.gbufferLayout = loaded.gbuffer();
        this.materials.install(loaded.pack() == null ? LumenMaterials.EMPTY : loaded.pack().materials());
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

    private LumenPipelineRuntime createRuntime(Loaded loaded) {
        LumenConfig current = config();
        LumenGpuTier tier = gpuTier();
        return new LumenPipelineRuntime(this, loaded.pack(), loaded.elementVariants(), loaded.gbuffer(),
                loaded.source(), current.effectiveRenderScale(tier), current.effectiveShadowCadence(tier),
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
        LumenWorld.install(this.runtime);
        ChaosLumen.LOGGER.info("Loaded shader pack {} ({} GPU tier)", prepared.loaded().name(), this.tier);
        this.events.packLoaded(currentPack(), previous != null && previous.name().equals(this.pack.name()));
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
            this.events.packFailed(failedPackName, List.copyOf(this.problems));
        }
    }

    private LumenPackInfo unloadRuntime() {
        if (this.runtime == null) {
            return null;
        }
        LumenPackInfo previous = currentPack();
        this.events.packUnloaded(previous);
        LumenWorld.install(null);
        this.runtime.close();
        this.runtime = null;
        this.profiler.restart();
        return previous;
    }

    private void abandonPreparation() {
        if (this.loadedAwaitingRuntime != null) {
            closeSource(this.loadedAwaitingRuntime);
            this.loadedAwaitingRuntime = null;
        }
        if (this.preparation != null) {
            this.preparation.runtime().close();
            this.preparation = null;
        }
    }

    private static void closeSource(Loaded loaded) {
        if (loaded.source() != null) {
            loaded.source().close();
        }
    }

    private Path configDirectory() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("chaoslumen");
    }

    public void ensureShaderpacksDirectory() {
        try {
            Files.createDirectories(shaderpacksDirectory());
        } catch (IOException exception) {
            ChaosLumen.LOGGER.warn("Cannot create {}", shaderpacksDirectory(), exception);
        }
    }

    List<String> problemsView() {
        return new ArrayList<>(this.problems);
    }

    @Override
    public LumenPostEffectsImpl postEffects() {
        return this.postEffects;
    }

    @Override
    public LumenChunkTransformRegistry chunkTransforms() {
        return this.chunkTransforms;
    }

    @Override
    public LumenLightRegistry lights() {
        return this.lights;
    }

    @Override
    public LumenParticleControlImpl particles() {
        return this.particles;
    }

    @Override
    public LumenHandControlImpl hands() {
        return this.hands;
    }

    @Override
    public LumenLightmapImpl lightmap() {
        return this.lightmap;
    }

    @Override
    public LumenDecalRegistry decals() {
        return this.decals;
    }

    @Override
    public LumenObjectEffectsImpl objects() {
        return this.objects;
    }

    @Override
    public LumenViewsImpl views() {
        return this.views;
    }

    private void registerParticleShadowCasters() {
        registerPhaseRenderer(LumenPhaseRenderer.Registration.inPhase(ChaosLumen.MOD_ID, LumenPhase.PARTICLES,
                LumenProgramFamily.PARTICLES, new LumenParticleShadowCasters(this.particles)).castingShadow());
    }
}

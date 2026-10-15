package dev.elifian.chaoslumen.common.runtime;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.control.LumenElementControl;
import dev.elifian.chaoslumen.common.api.control.LumenOverrideInfo;
import dev.elifian.chaoslumen.common.api.control.LumenProgramControl;
import dev.elifian.chaoslumen.common.api.control.LumenSceneControl;
import dev.elifian.chaoslumen.common.api.event.LumenListener;
import dev.elifian.chaoslumen.common.api.geometry.LumenGeometry;
import dev.elifian.chaoslumen.common.api.pack.LumenPackInfo;
import dev.elifian.chaoslumen.common.api.pass.LumenPhase;
import dev.elifian.chaoslumen.common.api.pass.LumenPhaseRenderer;
import dev.elifian.chaoslumen.common.api.pass.LumenStage;
import dev.elifian.chaoslumen.common.api.pass.LumenTargetInfo;
import dev.elifian.chaoslumen.common.api.shader.LumenInjectionProvider;
import dev.elifian.chaoslumen.common.api.shader.LumenModProgram;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramProvider;
import dev.elifian.chaoslumen.common.api.shader.LumenUniformProvider;
import dev.elifian.chaoslumen.common.api.shadow.LumenShadowControl;
import dev.elifian.chaoslumen.common.api.surface.LumenGbuffer;
import dev.elifian.chaoslumen.common.config.LumenConfig;
import dev.elifian.chaoslumen.common.config.LumenSetting;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.load.LumenPackLoader;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionStore;
import dev.elifian.chaoslumen.common.pack.program.LumenAddonPrograms;
import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.source.LumenPackSource;
import dev.elifian.chaoslumen.common.profiler.LumenProfiler;
import dev.elifian.chaoslumen.common.runtime.chunk.LumenChunkTransformRegistry;
import dev.elifian.chaoslumen.common.runtime.control.LumenEvents;
import dev.elifian.chaoslumen.common.runtime.control.LumenMenuStylesImpl;
import dev.elifian.chaoslumen.common.runtime.control.LumenPackOptionsImpl;
import dev.elifian.chaoslumen.common.runtime.control.LumenPostEffectsImpl;
import dev.elifian.chaoslumen.common.runtime.control.LumenProgramControlImpl;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideClock;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverridePolicy;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideTarget;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenElementControlImpl;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenHandControlImpl;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenLightmapImpl;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenObjectEffectsImpl;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenParticleControlImpl;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenSceneControlImpl;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenShadowControlImpl;
import dev.elifian.chaoslumen.common.runtime.decal.LumenDecalRegistry;
import dev.elifian.chaoslumen.common.runtime.frame.LumenFrameControl;
import dev.elifian.chaoslumen.common.runtime.frame.LumenFramePacer;
import dev.elifian.chaoslumen.common.runtime.light.LumenLightRegistry;
import dev.elifian.chaoslumen.common.runtime.material.LumenMaterialRegistryImpl;
import dev.elifian.chaoslumen.common.runtime.material.id.LumenVanillaShaderMap;
import dev.elifian.chaoslumen.common.runtime.pack.LumenBuiltinPack;
import dev.elifian.chaoslumen.common.runtime.pack.LumenExampleSwitch;
import dev.elifian.chaoslumen.common.runtime.pack.LumenLoadingStatus;
import dev.elifian.chaoslumen.common.runtime.pack.LumenPackLifecycle;
import dev.elifian.chaoslumen.common.runtime.pack.LumenPackWatcher;
import dev.elifian.chaoslumen.common.runtime.pack.LumenSettingsPreview;
import dev.elifian.chaoslumen.common.runtime.pass.LumenPhaseRenderers;
import dev.elifian.chaoslumen.common.runtime.pass.LumenPipelineRuntime;
import dev.elifian.chaoslumen.common.runtime.view.LumenViewsImpl;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import dev.elifian.chaoslumen.common.world.render.LumenParticleShadowCasters;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.ToIntFunction;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

public final class LumenRuntimeManager implements LumenApi {
    private static final LumenRuntimeManager INSTANCE = new LumenRuntimeManager();

    private final LumenOverrideClock clock = new LumenOverrideClock(Util::getMillis);
    private final LumenSceneControlImpl scene = new LumenSceneControlImpl(this.clock);
    private final LumenElementControlImpl elements = new LumenElementControlImpl(this.clock, this.scene, this::problem);
    private final LumenProgramControlImpl programs = new LumenProgramControlImpl(this.clock);
    private final LumenPostEffectsImpl postEffects = new LumenPostEffectsImpl(this.clock);
    private final LumenMenuStylesImpl menuStyles = new LumenMenuStylesImpl(this.clock);
    private final LumenChunkTransformRegistry chunkTransforms = new LumenChunkTransformRegistry();
    private final LumenEvents events = new LumenEvents(this::problem);
    private final LumenPackOptionsImpl options = new LumenPackOptionsImpl(this);
    private final LumenMaterialRegistryImpl materials = new LumenMaterialRegistryImpl();
    private final List<LumenProgramProvider> programProviders = new CopyOnWriteArrayList<>();
    private final List<LumenInjectionProvider> injectionProviders = new CopyOnWriteArrayList<>();
    private final List<LumenUniformProvider> uniformProviders = new CopyOnWriteArrayList<>();
    private final LumenFramePacer framePacer = new LumenFramePacer(this::config, this::isActive);
    private final LumenProfiler profiler = new LumenProfiler(() -> setting(LumenConfig.PROFILER_OVERLAY),
            this.framePacer::pacedFrameNanos, this::selectedPackName, () -> configDirectory().resolve("profiles"));
    private final LumenExampleSwitch examples = new LumenExampleSwitch(this);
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
    private final LumenGeometryImpl geometry = new LumenGeometryImpl();
    private final LumenSettingsPreview settingsPreview = new LumenSettingsPreview();
    private final LumenPackLifecycle lifecycle = new LumenPackLifecycle(this);
    private final LumenPackWatcher packWatcher = new LumenPackWatcher();
    private final LumenBuiltinPack builtinPack = new LumenBuiltinPack();
    private final Map<ResourceLocation, ResourceLocation> packDimensionsByLevelDimension = new HashMap<>();
    private final LumenGbuffer gbuffer = () -> this.lifecycle.gbufferLayout();
    private LumenConfig config;
    private LumenGpuTier tier;

    private LumenRuntimeManager() {
        LumenWorld.installControl(new LumenFrameControl(this));
    }

    public static LumenRuntimeManager get() {
        return INSTANCE;
    }

    public void initialise() {
        this.lifecycle.reload();
    }

    public void renderTick() {
        this.examples.setPackActive(isActive());
        this.packWatcher.setEnabled(setting(LumenConfig.WATCH_PACK));
        if (this.packWatcher.consumeChange()) {
            ChaosLumen.LOGGER.info("Pack files changed on disk, reloading {}", selectedPackName());
            this.lifecycle.reload();
        }
        this.lifecycle.tick();
    }

    public LumenPackWatcher packWatcher() {
        return this.packWatcher;
    }

    public LumenLoadingStatus loadingStatus() {
        return this.lifecycle.loadingStatus();
    }

    public Path shaderpacksDirectory() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("shaderpacks");
    }

    public Path packPath(String name) {
        if (this.builtinPack.isBuiltin(name)) {
            return this.builtinPack.path(Minecraft.getInstance().gameDirectory.toPath());
        }
        return shaderpacksDirectory().resolve(name);
    }

    public Path packSettingsFile(String name) {
        if (this.builtinPack.isBuiltin(name)) {
            return this.builtinPack.settingsFile(shaderpacksDirectory());
        }
        return LumenOptionStore.settingsFile(shaderpacksDirectory(), name);
    }

    public String selectedPackName() {
        return setting(LumenConfig.SHADERS_ENABLED) ? configuredPackName() : null;
    }

    public String configuredPackName() {
        return this.builtinPack.upgrade(setting(LumenConfig.PACK_NAME), shaderpacksDirectory());
    }

    public <T> T setting(LumenSetting<T> setting) {
        return config().get(setting);
    }

    public <T> void setSetting(LumenSetting<T> setting, T value) {
        if (config().set(setting, value)) {
            saveConfig();
            this.clock.setOverrideFilter(overridePolicy().toFilter());
        }
    }

    public LumenSettingsPreview settingsPreview() {
        return this.settingsPreview;
    }

    public LumenGpuTier gpuTier() {
        if (this.tier == null) {
            LumenGpuTier forced = LumenGpuTier.parse(setting(LumenConfig.GPU_TIER));
            this.tier = forced != null ? forced : LumenGpuTier.detect(ChaosGpu.executor());
        }
        return this.tier;
    }

    public void applyRendererSettings(String pack, float renderScale, int shadowCadence, int shadowDistance) {
        LumenConfig current = config();
        boolean hasChanged = current.set(LumenConfig.PACK_NAME, pack);
        hasChanged |= current.set(LumenConfig.RENDER_SCALE, renderScale);
        hasChanged |= current.set(LumenConfig.SHADOW_CADENCE, shadowCadence);
        hasChanged |= current.set(LumenConfig.SHADOW_DISTANCE, shadowDistance);
        if (!hasChanged) {
            return;
        }
        current.save(configDirectory());
        reload();
    }

    public void applyShadersEnabled(boolean enabled) {
        LumenConfig current = config();
        if (setShadersEnabled(current, enabled)) {
            current.save(configDirectory());
            reload();
        }
    }

    public LumenPack loadedPack() {
        return this.lifecycle.pack();
    }

    public Map<String, String> withoutForcedOptions(Map<String, String> values) {
        Map<String, String> forcedOptions = this.lifecycle.forcedOptions();
        if (forcedOptions == null) {
            return values;
        }
        Map<String, String> restored = new HashMap<>(values);
        for (Map.Entry<String, String> forced : forcedOptions.entrySet()) {
            if (Objects.equals(restored.get(forced.getKey()), forced.getValue())) {
                String original = this.lifecycle.forcedOriginals().get(forced.getKey());
                if (original == null) {
                    restored.remove(forced.getKey());
                } else {
                    restored.put(forced.getKey(), original);
                }
            }
        }
        return restored;
    }

    public String readPackFile(String path) {
        String name = selectedPackName();
        if (name == null) {
            return null;
        }
        try (LumenPackSource source = LumenPackLoader.open(packPath(name))) {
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

    public List<String> lastProblems() {
        return this.lifecycle.problems();
    }

    public void problem(String message) {
        this.lifecycle.problem(message);
    }

    public void runtimeProblem(LumenPipelineRuntime reporter, String message) {
        this.lifecycle.runtimeProblem(reporter, message);
    }

    public LumenConfig config() {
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
        owners.addAll(setting(LumenConfig.BLOCKED_OWNERS));
        owners.addAll(setting(LumenConfig.BLOCKED_TARGET_KEYS_BY_OWNER).keySet());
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

    public LumenProfiler profiler() {
        return this.profiler;
    }

    public LumenFramePacer framePacer() {
        return this.framePacer;
    }

    private boolean setShadersEnabled(LumenConfig current, boolean enabled) {
        if (!current.set(LumenConfig.SHADERS_ENABLED, enabled)) {
            return false;
        }
        this.events.shadersToggled(enabled);
        return true;
    }

    public LumenSceneControlImpl scene() {
        return this.scene;
    }

    public LumenElementControlImpl elements() {
        return this.elements;
    }

    public LumenProgramControlImpl programs() {
        return this.programs;
    }

    public LumenEvents events() {
        return this.events;
    }

    public List<LumenProgramProvider> programProviders() {
        return this.programProviders;
    }

    public List<LumenInjectionProvider> injectionProviders() {
        return this.injectionProviders;
    }

    public List<LumenUniformProvider> uniformProviders() {
        return this.uniformProviders;
    }

    @Override
    public boolean isActive() {
        return this.lifecycle.runtime() != null;
    }

    @Override
    public LumenPackInfo currentPack() {
        LumenPack current = this.lifecycle.pack();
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
        return new LumenPackInfo(current.name(), current.options().profile(), sky, shadows, compute, lastProblems(),
                current.isNative());
    }

    @Override
    public List<String> availablePacks() {
        List<String> packs = LumenPackLoader.discover(shaderpacksDirectory());
        String builtin = this.builtinPack.name();
        if (builtin != null) {
            packs.remove(builtin);
            packs.add(0, builtin);
        }
        return packs;
    }

    @Override
    public void selectPack(String name) {
        LumenConfig current = config();
        if (name == null || name.isEmpty()) {
            setShadersEnabled(current, false);
        } else {
            current.set(LumenConfig.PACK_NAME, name);
            setShadersEnabled(current, true);
        }
        current.save(configDirectory());
        this.lifecycle.packSelected(name);
    }

    public void disableTemporalUpscale() {
        this.lifecycle.disableTemporalUpscale();
    }

    @Override
    public void reload() {
        this.lifecycle.reload();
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

    public LumenShadowControlImpl shadowControl() {
        return this.shadows;
    }

    public LumenPhaseRenderers phaseRenderers() {
        return this.phaseRenderers;
    }

    public LumenGeometryImpl geometrySources() {
        return this.geometry;
    }

    @Override
    public void renderDimensionAs(ResourceKey<Level> dimension, ResourceKey<Level> packDimension) {
        this.packDimensionsByLevelDimension.put(dimension.location(), packDimension.location());
    }

    @Override
    public void clearDimensionMapping(ResourceKey<Level> dimension) {
        this.packDimensionsByLevelDimension.remove(dimension.location());
    }

    public ResourceLocation dimensionReference(ResourceLocation levelDimension) {
        return this.packDimensionsByLevelDimension.get(levelDimension);
    }

    @Override
    public LumenPackOptionsImpl packOptions() {
        return this.options;
    }

    @Override
    public void clearOverrides(String owner) {
        this.scene.clearAll(owner);
        this.elements.clearAll(owner);
        this.programs.clearAll(owner);
        this.postEffects.clearAll(owner);
        this.menuStyles.clearAll(owner);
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
        this.menuStyles.collect(overrides);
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
        LumenPipelineRuntime current = this.lifecycle.runtime();
        return current == null ? Map.of() : current.passes();
    }

    @Override
    public List<LumenTargetInfo> targets() {
        LumenPipelineRuntime current = this.lifecycle.runtime();
        return current == null ? List.of() : current.targetInfo();
    }

    @Override
    public String activeProgram(LumenProgramFamily family) {
        LumenPipelineRuntime current = this.lifecycle.runtime();
        return current == null ? null : current.activeProgram(family);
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
        for (LumenModProgram program : provider.programs()) {
            LumenAddonPrograms.register(program.stem(), LumenVanillaShaderMap.kind(program.family(), null), null);
        }
        insert(this.programProviders, provider, LumenProgramProvider::priority);
        if (provider.programs().isEmpty()) {
            this.lifecycle.rebuild();
        } else {
            reload();
        }
    }

    @Override
    public void registerInjectionProvider(LumenInjectionProvider provider) {
        insert(this.injectionProviders, provider, LumenInjectionProvider::priority);
        this.lifecycle.rebuild();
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
        this.lifecycle.rebuild();
    }

    @Override
    public void unregisterProgramProvider(LumenProgramProvider provider) {
        if (this.programProviders.remove(provider)) {
            this.lifecycle.rebuild();
        }
    }

    @Override
    public void unregisterInjectionProvider(LumenInjectionProvider provider) {
        if (this.injectionProviders.remove(provider)) {
            this.lifecycle.rebuild();
        }
    }

    @Override
    public void unregisterUniformProvider(LumenUniformProvider provider) {
        if (this.uniformProviders.remove(provider)) {
            this.lifecycle.rebuild();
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
        this.materials.loadDefaults(Minecraft.getInstance().getResourceManager());
        this.lifecycle.clientResourcesReloaded();
    }

    private Path configDirectory() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("chaoslumen");
    }

    @Override
    public LumenPostEffectsImpl postEffects() {
        return this.postEffects;
    }

    @Override
    public LumenMenuStylesImpl menuStyles() {
        return this.menuStyles;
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

    @Override
    public LumenGeometry geometry() {
        return this.geometry;
    }

    private void registerParticleShadowCasters() {
        registerPhaseRenderer(LumenPhaseRenderer.Registration.inPhase(ChaosLumen.MOD_ID, LumenPhase.PARTICLES,
                LumenProgramFamily.PARTICLES, new LumenParticleShadowCasters(this.particles)).castingShadow());
    }
}

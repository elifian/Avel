package dev.elifian.avel.common.runtime;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.control.AvelElementControl;
import dev.elifian.avel.common.api.control.AvelOverrideInfo;
import dev.elifian.avel.common.api.control.AvelProgramControl;
import dev.elifian.avel.common.api.control.AvelSceneControl;
import dev.elifian.avel.common.api.event.AvelListener;
import dev.elifian.avel.common.api.geometry.AvelGeometry;
import dev.elifian.avel.common.api.pack.AvelPackInfo;
import dev.elifian.avel.common.api.pass.AvelPhase;
import dev.elifian.avel.common.api.pass.AvelPhaseRenderer;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.api.pass.AvelTargetInfo;
import dev.elifian.avel.common.api.shader.AvelInjectionProvider;
import dev.elifian.avel.common.api.shader.AvelModProgram;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelProgramProvider;
import dev.elifian.avel.common.api.shader.AvelUniformProvider;
import dev.elifian.avel.common.api.shadow.AvelShadowControl;
import dev.elifian.avel.common.api.surface.AvelGbuffer;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.config.AvelSetting;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.load.AvelPackLoader;
import dev.elifian.avel.common.pack.option.AvelOptionStore;
import dev.elifian.avel.common.pack.program.AvelAddonPrograms;
import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.runtime.chunk.AvelChunkTransformRegistry;
import dev.elifian.avel.common.runtime.control.AvelEvents;
import dev.elifian.avel.common.runtime.control.AvelMenuStylesImpl;
import dev.elifian.avel.common.runtime.control.AvelPackOptionsImpl;
import dev.elifian.avel.common.runtime.control.AvelPostEffectsImpl;
import dev.elifian.avel.common.runtime.control.AvelProgramControlImpl;
import dev.elifian.avel.common.runtime.control.AvelSettingsIntegrationsImpl;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideClock;
import dev.elifian.avel.common.runtime.control.override.AvelOverridePolicy;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideTarget;
import dev.elifian.avel.common.runtime.control.scene.AvelElementControlImpl;
import dev.elifian.avel.common.runtime.control.scene.AvelHandControlImpl;
import dev.elifian.avel.common.runtime.control.scene.AvelLightmapImpl;
import dev.elifian.avel.common.runtime.control.scene.AvelObjectEffectsImpl;
import dev.elifian.avel.common.runtime.control.scene.AvelParticleControlImpl;
import dev.elifian.avel.common.runtime.control.scene.AvelSceneControlImpl;
import dev.elifian.avel.common.runtime.control.scene.AvelShadowControlImpl;
import dev.elifian.avel.common.runtime.coreshader.AvelCoreShaderRegistry;
import dev.elifian.avel.common.runtime.decal.AvelDecalRegistry;
import dev.elifian.avel.common.runtime.effect.AvelTemporalImpl;
import dev.elifian.avel.common.runtime.frame.AvelFrameControl;
import dev.elifian.avel.common.runtime.frame.AvelFramePacer;
import dev.elifian.avel.common.runtime.light.AvelLightRegistry;
import dev.elifian.avel.common.runtime.material.AvelMaterialRegistryImpl;
import dev.elifian.avel.common.runtime.material.id.AvelVanillaShaderMap;
import dev.elifian.avel.common.runtime.pack.AvelBuiltinPack;
import dev.elifian.avel.common.runtime.pack.AvelExampleSwitch;
import dev.elifian.avel.common.runtime.pack.AvelLoadingStatus;
import dev.elifian.avel.common.runtime.pack.AvelPackLifecycle;
import dev.elifian.avel.common.runtime.pack.AvelPackWatcher;
import dev.elifian.avel.common.runtime.pack.AvelSettingsPreview;
import dev.elifian.avel.common.runtime.pass.AvelPhaseRenderers;
import dev.elifian.avel.common.runtime.pass.AvelPipelineRuntime;
import dev.elifian.avel.common.runtime.region.AvelRegionsImpl;
import dev.elifian.avel.common.runtime.view.AvelViewsImpl;
import dev.elifian.avel.common.world.AvelWorld;
import dev.elifian.avel.common.world.render.AvelParticleShadowCasters;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import dev.elifian.chaoslib.common.api.tick.ChaosTickSpreading;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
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
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

public final class AvelRuntimeManager implements AvelApi {
    private static final AvelRuntimeManager INSTANCE = new AvelRuntimeManager();

    private final AvelOverrideClock clock = new AvelOverrideClock(ChaosClock::millis);
    private final AvelSceneControlImpl scene = new AvelSceneControlImpl(this.clock);
    private final AvelElementControlImpl elements = new AvelElementControlImpl(this.clock, this.scene, this::problem);
    private final AvelProgramControlImpl programs = new AvelProgramControlImpl(this.clock);
    private final AvelPostEffectsImpl postEffects = new AvelPostEffectsImpl(this.clock);
    private final AvelMenuStylesImpl menuStyles = new AvelMenuStylesImpl(this.clock);
    private final AvelSettingsIntegrationsImpl settingsIntegrations = new AvelSettingsIntegrationsImpl();
    private final AvelChunkTransformRegistry chunkTransforms = new AvelChunkTransformRegistry();
    private final AvelEvents events = new AvelEvents(this::problem);
    private final AvelPackOptionsImpl options = new AvelPackOptionsImpl(this);
    private final AvelMaterialRegistryImpl materials = new AvelMaterialRegistryImpl();
    private final List<AvelProgramProvider> programProviders = new CopyOnWriteArrayList<>();
    private final List<AvelInjectionProvider> injectionProviders = new CopyOnWriteArrayList<>();
    private final List<AvelUniformProvider> uniformProviders = new CopyOnWriteArrayList<>();
    private final AvelFramePacer framePacer = new AvelFramePacer(this::config, this::isActive);
    private final AvelProfiler profiler = new AvelProfiler(() -> isActive() && setting(AvelConfig.PROFILER_OVERLAY) && setting(AvelConfig.PROFILER_OVERLAY_MODE) == AvelConfig.DETAILED_PROFILER_OVERLAY, this.framePacer::pacedFrameNanos, this::selectedPackName, () -> configDirectory().resolve("profiles"));
    private final AvelExampleSwitch examples = new AvelExampleSwitch(this);
    private final AvelShadowControlImpl shadows = new AvelShadowControlImpl();
    private final AvelPhaseRenderers phaseRenderers = new AvelPhaseRenderers(this::problem);
    private final AvelLightRegistry lights = new AvelLightRegistry();
    private final AvelParticleControlImpl particles = new AvelParticleControlImpl(this::registerParticleShadowCasters);
    private final AvelHandControlImpl hands = new AvelHandControlImpl(this.clock);
    private final AvelLightmapImpl lightmap = new AvelLightmapImpl(this.clock);
    private final AvelDecalRegistry decals = new AvelDecalRegistry(this::registerInjectionProvider, this.clock::liveMillis);
    private final AvelObjectEffectsImpl objects = new AvelObjectEffectsImpl(this.clock);
    private final AvelViewsImpl views = new AvelViewsImpl();
    private final AvelRegionsImpl regions = new AvelRegionsImpl();
    private final AvelGeometryImpl geometry = new AvelGeometryImpl();
    private final AvelCoreShaderRegistry coreShaders = new AvelCoreShaderRegistry();
    private final AvelTemporalImpl temporal = new AvelTemporalImpl();
    private final AvelSettingsPreview settingsPreview = new AvelSettingsPreview();
    private final AvelPackLifecycle lifecycle = new AvelPackLifecycle(this);
    private final AvelPackWatcher packWatcher = new AvelPackWatcher();
    private final List<AvelBuiltinPack> builtinPacks = AvelBuiltinPack.bundled();
    private final Map<ResourceLocation, ResourceLocation> packDimensionsByLevelDimension = new HashMap<>();
    private final AvelGbuffer gbuffer = () -> this.lifecycle.gbufferLayout();
    private AvelConfig config;
    private AvelGpuTier tier;

    private AvelRuntimeManager() {
        AvelWorld.installControl(new AvelFrameControl(this));
    }

    public static AvelRuntimeManager get() {
        return INSTANCE;
    }

    public void initialise() {
        this.lifecycle.reload();
    }

    public void renderTick() {
        this.examples.setPackActive(isActive());
        this.packWatcher.setEnabled(setting(AvelConfig.WATCH_PACK));
        if (this.packWatcher.consumeChange()) {
            Avel.LOGGER.info("Pack files changed on disk, reloading {}", selectedPackName());
            this.lifecycle.reload();
        }
        this.lifecycle.tick();
    }

    public AvelPackWatcher packWatcher() {
        return this.packWatcher;
    }

    public AvelLoadingStatus loadingStatus() {
        return this.lifecycle.loadingStatus();
    }

    public Path shaderpacksDirectory() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("shaderpacks");
    }

    public AvelPackSource openPack(String name) throws IOException {
        AvelBuiltinPack builtin = builtinPack(name);
        return builtin != null ? builtin.open() : AvelPackLoader.open(shaderpacksDirectory().resolve(name));
    }

    public Path packPath(String name) {
        return builtinPack(name) != null ? null : shaderpacksDirectory().resolve(name);
    }

    public Path packSettingsFile(String name) {
        AvelBuiltinPack builtin = builtinPack(name);
        if (builtin != null) return builtin.settingsFile(shaderpacksDirectory());
        return AvelOptionStore.settingsFile(shaderpacksDirectory(), name);
    }

    private AvelBuiltinPack builtinPack(String name) {
        for (AvelBuiltinPack pack : this.builtinPacks) {
            if (pack.isBuiltin(name)) return pack;
        }
        return null;
    }

    public String selectedPackName() {
        return setting(AvelConfig.SHADERS_ENABLED) && canRunPacks() ? configuredPackName() : null;
    }

    public boolean canRunPacks() {
        return ChaosGpu.executor().isAvailable();
    }

    public String configuredPackName() {
        String name = setting(AvelConfig.PACK_NAME);
        for (AvelBuiltinPack pack : this.builtinPacks) name = pack.upgrade(name, shaderpacksDirectory());
        return name;
    }

    public <T> T setting(AvelSetting<T> setting) {
        return config().get(setting);
    }

    public <T> void setSetting(AvelSetting<T> setting, T value) {
        if (config().set(setting, value)) {
            saveConfig();
            applyConfig(this.config);
        }
    }

    public AvelSettingsPreview settingsPreview() {
        return this.settingsPreview;
    }

    public AvelGpuTier gpuTier() {
        if (this.tier == null) {
            AvelGpuTier forced = AvelGpuTier.parse(setting(AvelConfig.GPU_TIER));
            this.tier = forced != null ? forced : AvelGpuTier.detect(ChaosGpu.executor());
        }
        return this.tier;
    }

    public void applyRendererSettings(String pack, float renderScale, boolean isAdaptive, int shadowCadence, int shadowDistance) {
        AvelConfig current = config();
        boolean hasChanged = current.set(AvelConfig.PACK_NAME, pack);
        hasChanged |= current.set(AvelConfig.RENDER_SCALE, renderScale);
        hasChanged |= current.set(AvelConfig.ADAPTIVE_RENDER_SCALE, isAdaptive);
        hasChanged |= current.set(AvelConfig.SHADOW_CADENCE, shadowCadence);
        hasChanged |= current.set(AvelConfig.SHADOW_DISTANCE, shadowDistance);
        if (!hasChanged) return;
        current.save(configDirectory());
        reload();
    }

    public void applyShadersEnabled(boolean enabled) {
        AvelConfig current = config();
        if (setShadersEnabled(current, enabled)) {
            current.save(configDirectory());
            reload();
        }
    }

    public AvelPack loadedPack() {
        return this.lifecycle.pack();
    }

    public Map<String, String> withoutForcedOptions(Map<String, String> values) {
        Map<String, String> forcedOptions = this.lifecycle.forcedOptions();
        if (forcedOptions == null) return values;
        Map<String, String> restored = new HashMap<>(values);
        for (Map.Entry<String, String> forced : forcedOptions.entrySet()) {
            if (Objects.equals(restored.get(forced.getKey()), forced.getValue())) {
                String original = this.lifecycle.forcedOriginals().get(forced.getKey());
                if (original == null) restored.remove(forced.getKey());
                else restored.put(forced.getKey(), original);
            }
        }
        return restored;
    }

    public String readPackFile(String path) {
        String name = selectedPackName();
        if (name == null) return null;
        try (AvelPackSource source = openPack(name)) {
            String match = source.exists(path) ? path : matchIgnoringCase(source, path);
            return match == null ? null : source.read(match);
        } catch (IOException exception) {
            Avel.LOGGER.warn("Cannot read {} from {}: {}", path, name, exception.getMessage());
            return null;
        }
    }

    private static String matchIgnoringCase(AvelPackSource source, String path) {
        int slash = path.lastIndexOf('/');
        for (String candidate : source.list(slash < 0 ? "" : path.substring(0, slash))) {
            if (candidate.equalsIgnoreCase(path)) return candidate;
        }
        return null;
    }

    public List<String> lastProblems() {
        return this.lifecycle.problems();
    }

    public void problem(String message) {
        this.lifecycle.problem(message);
    }

    public void runtimeProblem(AvelPipelineRuntime reporter, String message) {
        this.lifecycle.runtimeProblem(reporter, message);
    }

    public AvelConfig config() {
        if (this.config == null) {
            this.config = AvelConfig.load(configDirectory());
            applyConfig(this.config);
        }
        return this.config;
    }

    private void applyConfig(AvelConfig current) {
        this.clock.setOverrideFilter(AvelOverridePolicy.readFrom(current).toFilter());
        ChaosTickSpreading.setSpreadsAllEntities(current.get(AvelConfig.SPREAD_ENTITY_TICKS));
    }

    void saveConfig() {
        config().save(configDirectory());
    }

    public AvelExampleSwitch examples() {
        return this.examples;
    }

    public AvelOverridePolicy overridePolicy() {
        return AvelOverridePolicy.readFrom(config());
    }

    public Set<String> knownOwners() {
        Set<String> owners = new TreeSet<>(this.clock.owners());
        owners.addAll(setting(AvelConfig.BLOCKED_OWNERS));
        owners.addAll(setting(AvelConfig.BLOCKED_TARGET_KEYS_BY_OWNER).keySet());
        return owners;
    }

    public Set<AvelOverrideTarget> knownTargets(String owner) {
        Set<AvelOverrideTarget> targets = new TreeSet<>(this.clock.targetsOf(owner));
        targets.addAll(overridePolicy().blockedTargetsOf(owner));
        return targets;
    }

    public void applyOverridePolicy(AvelOverridePolicy policy) {
        AvelConfig current = config();
        policy.writeTo(current);
        current.save(configDirectory());
        this.clock.setOverrideFilter(policy.toFilter());
    }

    public AvelProfiler profiler() {
        return this.profiler;
    }

    public AvelFramePacer framePacer() {
        return this.framePacer;
    }

    private boolean setShadersEnabled(AvelConfig current, boolean enabled) {
        if (!current.set(AvelConfig.SHADERS_ENABLED, enabled)) return false;
        this.events.shadersToggled(enabled);
        return true;
    }

    public AvelSceneControlImpl scene() {
        return this.scene;
    }

    public AvelElementControlImpl elements() {
        return this.elements;
    }

    public AvelProgramControlImpl programs() {
        return this.programs;
    }

    public AvelEvents events() {
        return this.events;
    }

    public List<AvelProgramProvider> programProviders() {
        return this.programProviders;
    }

    public List<AvelInjectionProvider> injectionProviders() {
        return this.injectionProviders;
    }

    public List<AvelUniformProvider> uniformProviders() {
        return this.uniformProviders;
    }

    @Override
    public boolean isActive() {
        return this.lifecycle.runtime() != null;
    }

    @Override
    public AvelPackInfo currentPack() {
        AvelPack current = this.lifecycle.pack();
        if (current == null) return null;
        boolean sky = false;
        boolean shadows = false;
        for (AvelDimension dimension : current.dimensions()) {
            sky |= current.resolve(dimension, AvelProgramKind.GBUFFERS_SKYBASIC) != null || current.resolve(dimension, AvelProgramKind.GBUFFERS_SKYTEXTURED) != null;
            shadows |= current.resolve(dimension, AvelProgramKind.SHADOW) != null;
        }
        boolean compute = false;
        for (Map<?, ?> chains : current.computeChains().values()) compute |= !chains.isEmpty();
        return new AvelPackInfo(current.name(), current.options().profile(), sky, shadows, compute, lastProblems(), current.isNative());
    }

    @Override
    public List<String> availablePacks() {
        List<String> packs = AvelPackLoader.discover(shaderpacksDirectory());
        for (int i = 0; i < this.builtinPacks.size(); i++) {
            String builtin = this.builtinPacks.get(i).name();
            packs.remove(builtin);
            packs.add(i, builtin);
        }
        return packs;
    }

    @Override
    public void selectPack(String name) {
        AvelConfig current = config();
        if (name == null || name.isEmpty()) {
            setShadersEnabled(current, false);
        } else {
            current.set(AvelConfig.PACK_NAME, name);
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
    public AvelSceneControl sceneControl() {
        return this.scene;
    }

    @Override
    public AvelElementControl elementControl() {
        return this.elements;
    }

    @Override
    public AvelProgramControl programControl() {
        return this.programs;
    }

    @Override
    public AvelShadowControl shadows() {
        return this.shadows;
    }

    @Override
    public AvelPhaseRenderer.Registration registerPhaseRenderer(AvelPhaseRenderer.Registration registration) {
        this.phaseRenderers.register(registration);
        return registration;
    }

    @Override
    public void unregisterPhaseRenderer(AvelPhaseRenderer.Registration registration) {
        this.phaseRenderers.unregister(registration);
    }

    public AvelShadowControlImpl shadowControl() {
        return this.shadows;
    }

    public AvelPhaseRenderers phaseRenderers() {
        return this.phaseRenderers;
    }

    public AvelGeometryImpl geometrySources() {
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
    public AvelPackOptionsImpl packOptions() {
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
        this.regions.unregister(owner);
    }

    @Override
    public List<AvelOverrideInfo> activeOverrides() {
        List<AvelOverrideInfo> overrides = new ArrayList<>();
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
        if (owner.isEmpty()) throw new IllegalArgumentException("Override owner must not be empty");
        this.clock.registerOwner(owner);
    }

    @Override
    public Map<String, AvelStage> passes() {
        AvelPipelineRuntime current = this.lifecycle.runtime();
        return current == null ? Map.of() : current.passes();
    }

    @Override
    public List<AvelTargetInfo> targets() {
        AvelPipelineRuntime current = this.lifecycle.runtime();
        return current == null ? List.of() : current.targetInfo();
    }

    public ChaosGpuTexture targetTexture(String name) {
        AvelPipelineRuntime current = this.lifecycle.runtime();
        return current == null ? null : current.targetTexture(name);
    }

    @Override
    public String activeProgram(AvelProgramFamily family) {
        AvelPipelineRuntime current = this.lifecycle.runtime();
        return current == null ? null : current.activeProgram(family);
    }

    @Override
    public AvelMaterialRegistryImpl materials() {
        return this.materials;
    }

    @Override
    public AvelGbuffer gbuffer() {
        return this.gbuffer;
    }

    @Override
    public void registerProgramProvider(AvelProgramProvider provider) {
        for (AvelModProgram program : provider.programs()) {
            AvelAddonPrograms.register(program.stem(), AvelVanillaShaderMap.kind(program.family(), null), null);
        }
        insert(this.programProviders, provider, AvelProgramProvider::priority);
        if (provider.programs().isEmpty()) this.lifecycle.rebuild();
        else reload();
    }

    @Override
    public void registerInjectionProvider(AvelInjectionProvider provider) {
        insert(this.injectionProviders, provider, AvelInjectionProvider::priority);
        this.lifecycle.rebuild();
    }

    private static <T> void insert(List<T> list, T element, ToIntFunction<T> priority) {
        int value = priority.applyAsInt(element);
        int index = 0;
        while (index < list.size() && priority.applyAsInt(list.get(index)) >= value) index++;
        list.add(index, element);
    }

    @Override
    public void registerUniformProvider(AvelUniformProvider provider) {
        this.uniformProviders.add(provider);
        this.lifecycle.rebuild();
    }

    @Override
    public void unregisterProgramProvider(AvelProgramProvider provider) {
        if (this.programProviders.remove(provider)) this.lifecycle.rebuild();
    }

    @Override
    public void unregisterInjectionProvider(AvelInjectionProvider provider) {
        if (this.injectionProviders.remove(provider)) this.lifecycle.rebuild();
    }

    @Override
    public void unregisterUniformProvider(AvelUniformProvider provider) {
        if (this.uniformProviders.remove(provider)) this.lifecycle.rebuild();
    }

    @Override
    public void registerListener(AvelListener listener) {
        this.events.add(Objects.requireNonNull(listener, "listener"));
    }

    @Override
    public void unregisterListener(AvelListener listener) {
        this.events.remove(listener);
    }

    public void clientResourcesReloaded() {
        this.materials.loadDefaults(Minecraft.getInstance().getResourceManager());
        this.lifecycle.clientResourcesReloaded();
    }

    public Path configDirectory() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("avel");
    }

    @Override
    public AvelPostEffectsImpl postEffects() {
        return this.postEffects;
    }

    @Override
    public AvelMenuStylesImpl menuStyles() {
        return this.menuStyles;
    }

    @Override
    public AvelSettingsIntegrationsImpl settingsIntegrations() {
        return this.settingsIntegrations;
    }

    @Override
    public AvelChunkTransformRegistry chunkTransforms() {
        return this.chunkTransforms;
    }

    @Override
    public AvelLightRegistry lights() {
        return this.lights;
    }

    @Override
    public AvelParticleControlImpl particles() {
        return this.particles;
    }

    @Override
    public AvelHandControlImpl hands() {
        return this.hands;
    }

    @Override
    public AvelLightmapImpl lightmap() {
        return this.lightmap;
    }

    @Override
    public AvelDecalRegistry decals() {
        return this.decals;
    }

    @Override
    public AvelObjectEffectsImpl objects() {
        return this.objects;
    }

    @Override
    public AvelViewsImpl views() {
        return this.views;
    }

    @Override
    public AvelRegionsImpl regions() {
        return this.regions;
    }

    @Override
    public AvelGeometry geometry() {
        return this.geometry;
    }

    @Override
    public AvelCoreShaderRegistry coreShaders() {
        return this.coreShaders;
    }

    @Override
    public AvelTemporalImpl temporal() {
        return this.temporal;
    }

    private void registerParticleShadowCasters() {
        registerPhaseRenderer(AvelPhaseRenderer.Registration.inPhase(Avel.MOD_ID, AvelPhase.PARTICLES, AvelProgramFamily.PARTICLES, new AvelParticleShadowCasters(this.particles)).castingShadow());
    }
}

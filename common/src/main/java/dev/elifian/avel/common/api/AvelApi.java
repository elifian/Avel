package dev.elifian.avel.common.api;

import dev.elifian.avel.common.api.chunk.AvelChunkTransforms;
import dev.elifian.avel.common.api.control.AvelElementControl;
import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.control.AvelOverrideInfo;
import dev.elifian.avel.common.api.control.AvelProgramControl;
import dev.elifian.avel.common.api.control.AvelSceneControl;
import dev.elifian.avel.common.api.decal.AvelDecals;
import dev.elifian.avel.common.api.event.AvelListener;
import dev.elifian.avel.common.api.geometry.AvelGeometry;
import dev.elifian.avel.common.api.hand.AvelHandControl;
import dev.elifian.avel.common.api.light.AvelLights;
import dev.elifian.avel.common.api.lightmap.AvelLightmap;
import dev.elifian.avel.common.api.material.AvelMaterialRegistry;
import dev.elifian.avel.common.api.menu.AvelMenuStyles;
import dev.elifian.avel.common.api.object.AvelObjectEffects;
import dev.elifian.avel.common.api.pack.AvelPackInfo;
import dev.elifian.avel.common.api.pack.AvelPackOptions;
import dev.elifian.avel.common.api.particle.AvelParticleControl;
import dev.elifian.avel.common.api.pass.AvelPhaseRenderer;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.api.pass.AvelTargetInfo;
import dev.elifian.avel.common.api.post.AvelPostEffects;
import dev.elifian.avel.common.api.region.AvelRegions;
import dev.elifian.avel.common.api.settings.AvelSettingsIntegrations;
import dev.elifian.avel.common.api.shader.AvelCoreShaders;
import dev.elifian.avel.common.api.shader.AvelInjectionProvider;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelProgramProvider;
import dev.elifian.avel.common.api.shader.AvelUniformProvider;
import dev.elifian.avel.common.api.shadow.AvelShadowControl;
import dev.elifian.avel.common.api.surface.AvelGbuffer;
import dev.elifian.avel.common.api.temporal.AvelTemporal;
import dev.elifian.avel.common.api.view.AvelViews;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.chaoslib.common.api.ChaosApi;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Client API for shader packs, render controls, and frame events. Calls run on the render thread unless stated
 * otherwise; registrations and overrides survive pack reloads.
 */
@ChaosApi.Since("0.1.0")
public interface AvelApi {
    /** The API instance; always non-null once the mod has initialised on the client. */
    static AvelApi get() {
        return AvelRuntimeManager.get();
    }

    /**
     * API version of the installed Avel, one higher for every release that adds methods or types. Skip features
     * the installed version predates instead of failing with NoSuchMethodError; docs/wiki/en/API.md lists them.
     */
    static int apiVersion() {
        return 1;
    }

    /** Whether a pack is loaded and rendering. */
    boolean isActive();

    /** Loaded pack, or null without one. */
    AvelPackInfo currentPack();

    /** Pack names available in the shaderpacks folder. Thread-safe. */
    List<String> availablePacks();

    /** Loads name (null disables shaders); applies asynchronously before the next frame. */
    void selectPack(String name);

    /** Reloads the current pack (options or sources changed on disk, providers changed). */
    void reload();

    /** Overrides of sky, fog, celestial, weather and exposure values. */
    AvelSceneControl sceneControl();

    /** Chooses who draws the sky, sun, moon, stars, clouds and weather. */
    AvelElementControl elementControl();

    /** Disables or replaces pack programs and inserts mod passes. */
    AvelProgramControl programControl();

    /**
     * Renders dimension with the pack programs of packDimension, e.g. a sky-lit modded dimension as
     * Level.OVERWORLD or a void dimension as Level.END. Without a mapping, a dimension the pack does not
     * list uses the pack's wildcard folder, then the folder of the vanilla dimension whose
     * DimensionSpecialEffects it uses (dimension_type effects), then the overworld. A
     * dimension.properties entry of the pack naming the dimension itself still wins. Takes effect from the next
     * frame.
     */
    void renderDimensionAs(ResourceKey<Level> dimension, ResourceKey<Level> packDimension);

    void clearDimensionMapping(ResourceKey<Level> dimension);

    /** Which entities, block entities and render types cast shadows in the pack's shadow map. */
    AvelShadowControl shadows();

    /**
     * Draws mod geometry inside a gbuffers phase or translucent layer of the pack, shaded by a pack program family
     * (and optionally into the shadow map). Returns registration for {@link #unregisterPhaseRenderer}.
     * Registering the same registration twice has no effect.
     */
    AvelPhaseRenderer.Registration registerPhaseRenderer(AvelPhaseRenderer.Registration registration);

    void unregisterPhaseRenderer(AvelPhaseRenderer.Registration registration);

    /** Options and profile of the loaded pack. */
    AvelPackOptions packOptions();

    /** Block, item and entity ids that the pack sees. */
    AvelMaterialRegistry materials();

    /** Removes every override of owner: scene values, elements, programs and inserted passes. */
    void clearOverrides(String owner);

    /** Live overrides of all owners, in precedence order per target. */
    List<AvelOverrideInfo> activeOverrides();

    /**
     * Lists owner (the AvelOverride.owner() the caller uses) in the player's mod override settings
     * for this session, so its overrides can be blocked before it sets the first one. Thread-safe; repeated calls are
     * harmless.
     */
    void registerOwner(String owner);

    /**
     * Passes of the loaded pack for the current dimension in execution order, pass name to stage; empty without pack.
     */
    Map<String, AvelStage> passes();

    /** Render targets of the loaded pack; empty without pack. */
    List<AvelTargetInfo> targets();

    /**
     * Pack program (file stem) that draws family in the current dimension after fallbacks and
     * AvelProgramControl overrides; null = vanilla rendering.
     */
    String activeProgram(AvelProgramFamily family);

    /** G-buffer semantics of the active pack: which target and components hold normals, specular data, emission. */
    AvelGbuffer gbuffer();

    /**
     * Adds a provider that maps a mod's render types and core shaders to pack program families. The pack's programs
     * are rebuilt in the background while the old ones keep drawing; a provider with mod programs reloads the pack.
     */
    void registerProgramProvider(AvelProgramProvider provider);

    /** Unregisters a program provider and rebuilds the pack's programs when it was registered. */
    void unregisterProgramProvider(AvelProgramProvider provider);

    /**
     * Adds a provider of GLSL injected into every pack program of its families. The programs are rebuilt in the
     * background from the already loaded pack while the old ones keep drawing, then swapped in one frame.
     */
    void registerInjectionProvider(AvelInjectionProvider provider);

    /** Unregisters an injection provider and rebuilds the pack's programs when it was registered. */
    void unregisterInjectionProvider(AvelInjectionProvider provider);

    /** Adds a provider of uniforms and samplers visible to every pack program; rebuilds programs like injections. */
    void registerUniformProvider(AvelUniformProvider provider);

    /** Unregisters a uniform provider and rebuilds the pack's programs when it was registered. */
    void unregisterUniformProvider(AvelUniformProvider provider);

    void registerListener(AvelListener listener);

    void unregisterListener(AvelListener listener);

    /** Ordered post-effect stack applied to the finished frame (mod shaders and vanilla post chains). */
    AvelPostEffects postEffects();

    /** Colours and background or overlay layers of the Avel menus, with or without a pack. */
    AvelMenuStyles menuStyles();

    /** Mod pages of the Avel settings screen. */
    AvelSettingsIntegrations settingsIntegrations();

    /**
     * Model transforms of moving geometry (ships, contraptions, moved level sections): position in every pack program
     * plus the previous frame's transform for motion vectors.
     */
    AvelChunkTransforms chunkTransforms();

    /** Dynamic point lights lighting every pack without remeshing. */
    AvelLights lights();

    /** Pack program family and drawing flags (emissive, unlit, sorted, shadow) of particle render types. */
    AvelParticleControl particles();

    /** First-person hands: projection, depth range and scale overrides, hidden hands, mod-drawn held items. */
    AvelHandControl hands();

    /** Custom lightmap colours over vanilla's, with and without a pack. */
    AvelLightmap lightmap();

    /** Decals projected onto the terrain of any pack through the SURFACE hook. */
    AvelDecals decals();

    /** Glow, outline and dissolve on single entities and block entities, in every pack. */
    AvelObjectEffects objects();

    /** Extra cameras rendering the level into textures (portals, security cameras, mirrors). */
    AvelViews views();

    /** Second worlds drawn into windows of the main frame (portal windows) through the one pack pipeline. */
    AvelRegions regions();

    /** Foreign meshes, such as LOD terrain, drawn by pack programs into the pack render targets. */
    AvelGeometry geometry();

    /** Uniform values and render types for AvelSL core shaders shipped by mods, with and without a pack. */
    AvelCoreShaders coreShaders();

    /** History control of temporal upscaling and anti-aliasing: resets and rejected areas for content without motion vectors. */
    AvelTemporal temporal();
}

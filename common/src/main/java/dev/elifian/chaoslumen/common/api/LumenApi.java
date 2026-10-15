package dev.elifian.chaoslumen.common.api;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.chaoslumen.common.api.chunk.LumenChunkTransforms;
import dev.elifian.chaoslumen.common.api.control.LumenElementControl;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.control.LumenOverrideInfo;
import dev.elifian.chaoslumen.common.api.control.LumenProgramControl;
import dev.elifian.chaoslumen.common.api.control.LumenSceneControl;
import dev.elifian.chaoslumen.common.api.decal.LumenDecals;
import dev.elifian.chaoslumen.common.api.geometry.LumenGeometry;
import dev.elifian.chaoslumen.common.api.event.LumenListener;
import dev.elifian.chaoslumen.common.api.hand.LumenHandControl;
import dev.elifian.chaoslumen.common.api.lightmap.LumenLightmap;
import dev.elifian.chaoslumen.common.api.light.LumenLights;
import dev.elifian.chaoslumen.common.api.material.LumenMaterialRegistry;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuStyles;
import dev.elifian.chaoslumen.common.api.object.LumenObjectEffects;
import dev.elifian.chaoslumen.common.api.pack.LumenPackInfo;
import dev.elifian.chaoslumen.common.api.pack.LumenPackOptions;
import dev.elifian.chaoslumen.common.api.particle.LumenParticleControl;
import dev.elifian.chaoslumen.common.api.pass.LumenPhaseRenderer;
import dev.elifian.chaoslumen.common.api.pass.LumenStage;
import dev.elifian.chaoslumen.common.api.pass.LumenTargetInfo;
import dev.elifian.chaoslumen.common.api.post.LumenPostEffects;
import dev.elifian.chaoslumen.common.api.shader.LumenInjectionProvider;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramProvider;
import dev.elifian.chaoslumen.common.api.shader.LumenUniformProvider;
import dev.elifian.chaoslumen.common.api.shadow.LumenShadowControl;
import dev.elifian.chaoslumen.common.api.surface.LumenGbuffer;
import dev.elifian.chaoslumen.common.api.view.LumenViews;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Client API for shader packs, render controls, and frame events. Calls run on the render thread unless stated
 * otherwise; registrations and overrides survive pack reloads.
 */
@ChaosApi.Since("0.1.0")
public interface LumenApi {
    /** Whether a pack is loaded and rendering. */
    boolean isActive();

    /** Loaded pack, or null without one. */
    LumenPackInfo currentPack();

    /** Pack names available in the shaderpacks folder. Thread-safe. */
    List<String> availablePacks();

    /** Loads name (null disables shaders); applies asynchronously before the next frame. */
    void selectPack(String name);

    /** Reloads the current pack (options or sources changed on disk, providers changed). */
    void reload();

    /** Overrides of sky, fog, celestial, weather and exposure values. */
    LumenSceneControl sceneControl();

    /** Chooses who draws the sky, sun, moon, stars, clouds and weather. */
    LumenElementControl elementControl();

    /** Disables or replaces pack programs and inserts mod passes. */
    LumenProgramControl programControl();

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
    LumenShadowControl shadows();

    /**
     * Draws mod geometry inside a gbuffers phase or translucent layer of the pack, shaded by a pack program family
     * (and optionally into the shadow map). Returns registration for {@link #unregisterPhaseRenderer}.
     * Registering the same registration twice has no effect.
     */
    LumenPhaseRenderer.Registration registerPhaseRenderer(LumenPhaseRenderer.Registration registration);

    void unregisterPhaseRenderer(LumenPhaseRenderer.Registration registration);

    /** Options and profile of the loaded pack. */
    LumenPackOptions packOptions();

    /** Block, item and entity ids that the pack sees. */
    LumenMaterialRegistry materials();

    /** Removes every override of owner: scene values, elements, programs and inserted passes. */
    void clearOverrides(String owner);

    /** Live overrides of all owners, in precedence order per target. */
    List<LumenOverrideInfo> activeOverrides();

    /**
     * Lists owner (the LumenOverride.owner() the caller uses) in the player's mod override settings
     * for this session, so its overrides can be blocked before it sets the first one. Thread-safe; repeated calls are
     * harmless.
     */
    void registerOwner(String owner);

    /**
     * Passes of the loaded pack for the current dimension in execution order, pass name to stage; empty without pack.
     */
    Map<String, LumenStage> passes();

    /** Render targets of the loaded pack; empty without pack. */
    List<LumenTargetInfo> targets();

    /**
     * Pack program (file stem) that draws family in the current dimension after fallbacks and
     * LumenProgramControl overrides; null = vanilla rendering.
     */
    String activeProgram(LumenProgramFamily family);

    /** G-buffer semantics of the active pack: which target and components hold normals, specular data, emission. */
    LumenGbuffer gbuffer();

    /**
     * Adds a provider that maps a mod's render types and core shaders to pack program families. The pack's programs
     * are rebuilt in the background while the old ones keep drawing; a provider with mod programs reloads the pack.
     */
    void registerProgramProvider(LumenProgramProvider provider);

    /** Unregisters a program provider and rebuilds the pack's programs when it was registered. */
    void unregisterProgramProvider(LumenProgramProvider provider);

    /**
     * Adds a provider of GLSL injected into every pack program of its families. The programs are rebuilt in the
     * background from the already loaded pack while the old ones keep drawing, then swapped in one frame.
     */
    void registerInjectionProvider(LumenInjectionProvider provider);

    /** Unregisters an injection provider and rebuilds the pack's programs when it was registered. */
    void unregisterInjectionProvider(LumenInjectionProvider provider);

    /** Adds a provider of uniforms and samplers visible to every pack program; rebuilds programs like injections. */
    void registerUniformProvider(LumenUniformProvider provider);

    /** Unregisters a uniform provider and rebuilds the pack's programs when it was registered. */
    void unregisterUniformProvider(LumenUniformProvider provider);

    void registerListener(LumenListener listener);

    void unregisterListener(LumenListener listener);

    /** Ordered post-effect stack applied to the finished frame (mod shaders and vanilla post chains). */
    LumenPostEffects postEffects();

    /** Colours and background or overlay layers of the ChaosLumen menus, with or without a pack. */
    LumenMenuStyles menuStyles();

    /**
     * Model transforms of moving geometry (ships, contraptions, moved level sections): position in every pack program
     * plus the previous frame's transform for motion vectors.
     */
    LumenChunkTransforms chunkTransforms();

    /** Dynamic point lights lighting every pack without remeshing. */
    LumenLights lights();

    /** Pack program family and drawing flags (emissive, unlit, sorted, shadow) of particle render types. */
    LumenParticleControl particles();

    /** First-person hands: projection, depth range and scale overrides, hidden hands, mod-drawn held items. */
    LumenHandControl hands();

    /** Custom lightmap colours over vanilla's, with and without a pack. */
    LumenLightmap lightmap();

    /** Decals projected onto the terrain of any pack through the SURFACE hook. */
    LumenDecals decals();

    /** Glow, outline and dissolve on single entities and block entities, in every pack. */
    LumenObjectEffects objects();

    /** Extra cameras rendering the level into textures (portals, security cameras, mirrors). */
    LumenViews views();

    /** Foreign meshes, such as LOD terrain, drawn by pack programs into the pack render targets. */
    LumenGeometry geometry();
}

//#file-if MC >= 26.3
package dev.elifian.avel.common.runtime.draw.host;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.BlendOp;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class AvelHostPipelines {
    private static final String VANILLA_NAMESPACE = "minecraft";
    private static final String AVEL_NAMESPACE = "avel";
    private static final String PIPELINE_PREFIX = "pipeline/";
    private static final String PARTICLE_SUFFIX = "_particle";
    private static final Map<CompiledRenderPipeline, RenderPipeline> SOURCES = new IdentityHashMap<>();
    private static final Map<RenderPipeline, ChaosGpuRenderState> STATES = new IdentityHashMap<>();
    private static final Map<RenderPipeline, ChaosGpuRenderState> GEOMETRY_STATES = new IdentityHashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> COLOR_ONLY_VARIANTS = new IdentityHashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> DEPTH_WRITING_VARIANTS = new IdentityHashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> ERASING_VARIANTS = new IdentityHashMap<>();
    private static final BlendFunction ERASE = new BlendFunction(BlendFactor.ZERO, BlendFactor.ONE_MINUS_SRC_ALPHA);

    private AvelHostPipelines() {
    }

    public static void remember(CompiledRenderPipeline compiled, RenderPipeline source) {
        if (compiled != null) SOURCES.putIfAbsent(compiled, source);
    }

    public static void forget(Collection<CompiledRenderPipeline> compiledPipelines) {
        for (CompiledRenderPipeline compiled : compiledPipelines) SOURCES.remove(compiled);
        STATES.clear();
        GEOMETRY_STATES.clear();
    }

    public static RenderPipeline source(CompiledRenderPipeline compiled) {
        return SOURCES.get(compiled);
    }

    public static boolean isParticle(String location) {
        int separator = location.indexOf(':');
        return separator >= 0 && isHostNamespace(location, separator) && location.endsWith(PARTICLE_SUFFIX);
    }

    public static ChaosGpuRenderState renderState(RenderPipeline pipeline) {
        if (STATES.containsKey(pipeline)) return STATES.get(pipeline);
        ChaosGpuRenderState state = createRenderState(pipeline);
        STATES.put(pipeline, state);
        return state;
    }

    public static ChaosGpuRenderState geometryState(RenderPipeline pipeline) {
        return GEOMETRY_STATES.computeIfAbsent(pipeline, AvelHostPipelines::createGeometryState);
    }

    public static RenderPipeline colorOnly(RenderPipeline pipeline) {
        return COLOR_ONLY_VARIANTS.computeIfAbsent(pipeline, AvelHostPipelines::createColorOnly);
    }

    public static RenderPipeline depthWriting(RenderPipeline pipeline) {
        return DEPTH_WRITING_VARIANTS.computeIfAbsent(pipeline, AvelHostPipelines::createDepthWriting);
    }

    public static RenderPipeline erasing(RenderPipeline pipeline) {
        return ERASING_VARIANTS.computeIfAbsent(pipeline, AvelHostPipelines::createErasing);
    }

    public static String shaderName(String location) {
        String name = pipelineName(location);
        if (name == null) return location;
        return switch (name) {
            case "solid_block", "solid_terrain", "solid_terrain_multidraw" -> "rendertype_solid";
            case "cutout_block", "cutout_terrain", "cutout_terrain_multidraw" -> "rendertype_cutout_mipped";
            case "translucent_block", "translucent_terrain", "translucent_terrain_multidraw" -> "rendertype_translucent";
            case "armor_cutout_no_cull", "armor_decal_cutout_no_cull" -> "rendertype_armor_cutout_no_cull";
            case "armor_translucent" -> "rendertype_armor_translucent";
            case "entity_solid", "entity_solid_offset_forward" -> "rendertype_entity_solid";
            case "entity_cutout_cull", "item_cutout" -> "rendertype_entity_cutout";
            case "entity_cutout", "entity_cutout_dissolve", "end_crystal_beam" -> "rendertype_entity_cutout_no_cull";
            case "entity_cutout_z_offset" -> "rendertype_entity_cutout_no_cull_z_offset";
            case "entity_translucent" -> "rendertype_entity_translucent";
            case "entity_translucent_emissive" -> "rendertype_entity_translucent_emissive";
            case "entity_translucent_cull" -> "rendertype_entity_translucent_cull";
            case "item_translucent" -> "rendertype_item_entity_translucent_cull";
            case "entity_shadow" -> "rendertype_entity_shadow";
            case "banner_pattern" -> "rendertype_entity_no_outline";
            case "breeze_wind" -> "rendertype_breeze_wind";
            case "energy_swirl" -> "rendertype_energy_swirl";
            case "eyes" -> "rendertype_eyes";
            case "beacon_beam_opaque", "beacon_beam_translucent" -> "rendertype_beacon_beam";
            case "leash" -> "rendertype_leash";
            case "water_mask", "oit_water_mask" -> "rendertype_water_mask";
            case "crumbling" -> "rendertype_crumbling";
            case "text", "text_grayscale", "text_polygon_offset", "text_grayscale_polygon_offset" -> "rendertype_text";
            case "text_see_through", "text_grayscale_see_through" -> "rendertype_text_see_through";
            case "lightning" -> "rendertype_lightning";
            case "end_portal" -> "rendertype_end_portal";
            case "end_gateway" -> "rendertype_end_gateway";
            case "clouds", "flat_clouds" -> "rendertype_clouds";
            case "lines", "lines_translucent", "lines_translucent_no_depth_write", "lines_depth_bias", "secondary_block_outline" -> "rendertype_lines";
            case "outline_cull", "outline_no_cull" -> "rendertype_outline";
            case "opaque_particle", "translucent_particle" -> "particle";
            case "weather", "weather_depth_write" -> "rendertype_weather";
            case "sky", "stars", "sky_horizon" -> "position";
            case "sunrise_sunset" -> "position_color";
            case "end_sky" -> "position_tex_color";
            case "celestial" -> "position_tex";
            case "glint" -> "rendertype_glint";
            case "armor_cutout_no_cull_glint" -> "rendertype_armor_entity_glint";
            case "entity_solid_glint" -> "rendertype_entity_glint";
            default -> name.endsWith("_glint") ? "rendertype_glint" : name;
        };
    }

    private static String pipelineName(String location) {
        int separator = location.indexOf(':');
        if (separator < 0 || !isHostNamespace(location, separator)) return null;
        String path = location.substring(separator + 1);
        return path.startsWith(PIPELINE_PREFIX) ? path.substring(PIPELINE_PREFIX.length()) : path;
    }

    private static boolean isHostNamespace(String location, int separator) {
        return separator == VANILLA_NAMESPACE.length() && location.startsWith(VANILLA_NAMESPACE) || separator == AVEL_NAMESPACE.length() && location.startsWith(AVEL_NAMESPACE);
    }

    private static RenderPipeline createColorOnly(RenderPipeline pipeline) {
        List<ColorTargetState> targets = pipeline.getColorTargetStates();
        ColorTargetState[] colorOnly = new ColorTargetState[targets.size()];
        for (int i = 0; i < colorOnly.length; i++) {
            ColorTargetState target = targets.get(i);
            colorOnly[i] = target == null ? null : new ColorTargetState(target.blendFunction(), target.format(), target.writeMask() & ColorTargetState.WRITE_COLOR);
        }
        return variant(pipeline, "_color_only", colorOnly, pipeline.getDepthStencilState());
    }

    private static RenderPipeline createDepthWriting(RenderPipeline pipeline) {
        DepthStencilState depth = pipeline.getDepthStencilState();
        DepthStencilState writing = depth == null ? null : new DepthStencilState(depth.depthTest(), true, depth.depthBiasScaleFactor(), depth.depthBiasConstant());
        return variant(pipeline, "_depth_write", pipeline.getColorTargetStates().toArray(ColorTargetState[]::new), writing);
    }

    private static RenderPipeline createErasing(RenderPipeline pipeline) {
        List<ColorTargetState> targets = pipeline.getColorTargetStates();
        ColorTargetState[] erasing = new ColorTargetState[targets.size()];
        for (int i = 0; i < erasing.length; i++) {
            ColorTargetState target = targets.get(i);
            erasing[i] = target == null ? null : new ColorTargetState(Optional.of(ERASE), target.format(), target.writeMask());
        }
        return variant(pipeline, "_erase", erasing, null);
    }

    private static RenderPipeline variant(RenderPipeline pipeline, String suffix, ColorTargetState[] targets, DepthStencilState depth) {
        RenderPipeline.Snippet snippet = new RenderPipeline.Snippet(pipeline.getShaders(), Optional.of(pipeline.getShaderDefines()), Optional.of(List.copyOf(pipeline.getBindGroupLayouts())), targets, targets.length, Optional.ofNullable(depth), Optional.of(pipeline.getPolygonMode()), Optional.of(pipeline.isCull()), pipeline.getVertexFormatBindings().toArray(VertexFormat[]::new), Optional.of(pipeline.getPrimitiveTopology()), pipeline.pushConstantSize());
        return RenderPipeline.builder(snippet).withLocation(pipeline.getLocation().withSuffix(suffix)).build();
    }

    private static ChaosGpuRenderState createGeometryState(RenderPipeline pipeline) {
        ChaosGpuRenderState state = ChaosGpuRenderState.create().cullMode(pipeline.isCull() ? ChaosGpuRenderState.CullMode.BACK : ChaosGpuRenderState.CullMode.NONE);
        DepthStencilState depth = pipeline.getDepthStencilState();
        if (depth == null) {
            state.depthTest(ChaosGpuCompare.ALWAYS).depthWrite(false);
        } else {
            state.depthTest(compare(depth.depthTest())).depthWrite(depth.writeDepth());
            if (depth.depthBiasScaleFactor() != 0.0F || depth.depthBiasConstant() != 0.0F) {
                state.polygonOffset(-depth.depthBiasScaleFactor(), -depth.depthBiasConstant());
            }
        }
        return state;
    }

    private static ChaosGpuRenderState createRenderState(RenderPipeline pipeline) {
        ChaosGpuRenderState state = createGeometryState(pipeline);
        ColorTargetState target = pipeline.getColorTargetStates().get(0);
        if (target == null) return state;
        Optional<BlendFunction> blend = target.blendFunction();
        if (blend.isEmpty()) return state.blend(ChaosGpuBlend.OFF);
        ChaosGpuBlend converted = blend(blend.get());
        return converted == null ? null : state.blend(converted);
    }

    private static ChaosGpuBlend blend(BlendFunction function) {
        if (function.color().op() != BlendOp.ADD || function.alpha().op() != BlendOp.ADD) return null;
        ChaosGpuBlend.Factor[] factors = {factor(function.color().sourceFactor().name()), factor(function.color().destFactor().name()), factor(function.alpha().sourceFactor().name()), factor(function.alpha().destFactor().name())};
        for (ChaosGpuBlend.Factor factor : factors) {
            if (factor == null) return null;
        }
        return new ChaosGpuBlend(factors[0], factors[1], factors[2], factors[3]);
    }

    private static ChaosGpuBlend.Factor factor(String name) {
        return name.startsWith("CONSTANT") || name.contains("_CONSTANT_") ? null : ChaosGpuBlend.Factor.valueOf(name);
    }

    private static ChaosGpuCompare compare(CompareOp op) {
        return switch (op) {
            case ALWAYS_PASS -> ChaosGpuCompare.ALWAYS;
            case NEVER_PASS -> ChaosGpuCompare.NEVER;
            case EQUAL -> ChaosGpuCompare.EQUAL;
            case NOT_EQUAL -> ChaosGpuCompare.NOT_EQUAL;
            case LESS_THAN -> ChaosGpuCompare.GREATER;
            case LESS_THAN_OR_EQUAL -> ChaosGpuCompare.GREATER_EQUAL;
            case GREATER_THAN_OR_EQUAL -> ChaosGpuCompare.LESS_EQUAL;
            case GREATER_THAN -> ChaosGpuCompare.LESS;
        };
    }
}

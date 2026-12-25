package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.glsl.program.AvelProgramId;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.glsl.text.AvelTextLines;
import dev.elifian.avel.common.glsl.transform.AvelTransformedProgram;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelGraphSampler;
import dev.elifian.avel.common.graph.AvelGraphSize;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.graph.AvelHostGraphIds;
import dev.elifian.avel.common.pack.graph.AvelIrisGraphImporter;
import dev.elifian.avel.common.pack.graph.AvelIrisRuntimeFacts;
import dev.elifian.avel.common.runtime.graph.AvelFrameResources;
import dev.elifian.avel.common.runtime.graph.AvelSlotTable;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.ColorBuffer;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.ColorImage;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.CustomTexture;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.DepthBuffer;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.Fixed;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.SampledImage;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.SceneDepth;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.ShaderTexture;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.ShadowColor;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.ShadowColorImage;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.ShadowDepth;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.ShadowHardwareDepth;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.WritableImage;
import dev.elifian.avel.common.runtime.texture.AvelCustomTextureSlots;
import dev.elifian.avel.common.runtime.texture.AvelImageDeclaration;
import dev.elifian.avel.common.runtime.texture.target.AvelTargetSettings;
import dev.elifian.avel.common.runtime.uniform.AvelCustomUniforms;
import dev.elifian.avel.common.shader.host.AvelHostTexture;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import org.jetbrains.annotations.Nullable;

/**
 * {@link AvelIrisRuntimeFacts} of a classic pack, answered by three tables:
 * {@link AvelTargetSettings} for the targets and images, {@link AvelIrisSamplers} for the samplers, and the
 * {@link AvelTransformCompiler} transform of each program for its outputs and sampler declarations.
 *
 * <p>Sampler activity is decided from the transformed text, before any driver links the program: a sampler is active
 * when one stage names it at least twice, its declaration and a use. Sources outside the plan get the names
 * {@link AvelFrameResources} registers them under.
 */
public final class AvelIrisFacts implements AvelIrisRuntimeFacts {
    /** Fixed name of the texture unknown samplers read; it is black. */
    public static final String BLACK = "avel:black";
    /** Live resource of the opaque part of the depth geometry sources drew. */
    public static final String GEOMETRY_OPAQUE_DEPTH = "avel_geometryOpaqueDepth";
    /** Live resource of the map of chunk columns vanilla has meshed. */
    public static final String VANILLA_COLUMNS = "avel_vanillaColumns";
    /** Per-frame resource of the depth near geometry draws into, which far geometry samples while drawing into its own. */
    public static final String MAIN_DEPTH = "avel_mainDepth0";
    private static final String DEPTH_TEXTURE_PREFIX = "depthtex";
    private static final String SHADOW_MAP_SIZE = "shadow";
    private static final String SHADOW_DEPTH_FORMAT = "DEPTH32F";
    private static final String ENTITY_LAYOUT = "vanilla:Position_Color_UV0_UV1_UV2_Normal";
    private static final String TERRAIN_LAYOUT = "sodium:0.8";
    private static final int ACTIVE_SAMPLER_MENTIONS = 2;

    private final AvelPack pack;
    private final AvelTargetSettings settings;
    private final AvelIrisSamplers samplers;
    private final AvelTransformCompiler compiler;
    private final Map<AvelProgramSource, Program> programs = new IdentityHashMap<>();
    /** Transforms {@link #prepare} started that no fact has asked for yet; a program the import skips stays here. */
    private final Map<AvelProgramSource, CompletableFuture<Program>> pending = new IdentityHashMap<>();
    private final Map<Program, Map<Integer, Bindings>> bindingsByWritten = new IdentityHashMap<>();
    private final List<String> failures = new ArrayList<>();

    public AvelIrisFacts(AvelPack pack, AvelTargetSettings settings, AvelCustomTextureSlots customTextures, AvelCustomUniforms customUniforms, AvelTransformCompiler compiler) {
        this.pack = pack;
        this.settings = settings;
        this.samplers = new AvelIrisSamplers(customTextures, settings.images(), customUniforms);
        this.compiler = compiler;
    }

    /**
     * Starts the transform of every program a dimension may draw with on the background executor, so the import asks for
     * facts the transforms made side by side instead of running the transformer for one program after another on the
     * render thread.
     *
     * @return completes, also exceptionally, once every transform the import asks for is made
     */
    public CompletableFuture<Void> prepare(AvelDimension dimension) {
        Map<AvelProgramId, AvelProgramSource> sources = new HashMap<>(this.pack.programs().getOrDefault(AvelDimension.ROOT, Map.of()));
        sources.putAll(this.pack.programs().getOrDefault(dimension, Map.of()));
        for (AvelProgramSource source : sources.values()) {
            if (!this.programs.containsKey(source)) this.pending.computeIfAbsent(source, this::transform);
        }
        return CompletableFuture.allOf(this.pending.values().toArray(CompletableFuture[]::new));
    }

    /** Programs the transformer rejected, with its message; their facts are the declared directives only. */
    public List<String> failures() {
        return this.failures;
    }

    @Override
    public int[] drawBuffers(AvelProgramSource program) {
        Program transformed = this.program(program);
        int highestOutputLocation = transformed == null ? -1 : AvelTransformCompiler.highestOutputLocation(transformed.program());
        return AvelTransformCompiler.drawBuffers(program.directives().drawBuffers(), highestOutputLocation);
    }

    @Override
    public List<AvelGraphAccess> reads(AvelProgramSource program, int writtenColorBuffers) {
        Program transformed = this.program(program);
        if (transformed == null) return List.of();
        return this.bindings(transformed, writtenColorBuffers).reads();
    }

    @Override
    public Map<String, String> samplers(AvelProgramSource program, int writtenColorBuffers) {
        Program transformed = this.program(program);
        if (transformed == null) return Map.of();
        return this.bindings(transformed, writtenColorBuffers).samplers();
    }

    @Override
    public AvelIrisTarget colorTarget(int index) {
        AvelGraphSampler sampler = this.settings.isColorNearest(index) ? AvelGraphSampler.NEAREST_CLAMP : AvelGraphSampler.LINEAR_CLAMP;
        return new AvelIrisTarget(this.settings.colorFormat(index).name(), this.settings.colorSize(index), this.settings.colorClears(index), clearColor(this.settings.colorClearColor(index)), this.settings.hasExplicitColorClearColor(index), false, sampler);
    }

    @Override
    public AvelIrisTarget shadowColor(int index) {
        AvelGraphSampler sampler = this.settings.isShadowColorNearest(index) ? AvelGraphSampler.NEAREST_CLAMP : AvelGraphSampler.LINEAR_CLAMP;
        return new AvelIrisTarget(this.settings.shadowColorFormat(index).name(), new AvelGraphSize.ShadowMap(SHADOW_MAP_SIZE), this.settings.shadowColorClears(index), clearColor(this.settings.shadowColorClearColor(index)), true, this.settings.isShadowColorMipmapped(index), sampler);
    }

    @Override
    public AvelIrisTarget shadowDepth(int index) {
        AvelGraphSampler sampler = this.settings.isShadowDepthNearest(index) ? AvelGraphSampler.NEAREST_CLAMP : AvelGraphSampler.LINEAR_CLAMP;
        return new AvelIrisTarget(SHADOW_DEPTH_FORMAT, new AvelGraphSize.ShadowMap(SHADOW_MAP_SIZE), true, AvelGraphClear.TRANSPARENT, true, this.settings.isShadowDepthMipmapped(index), sampler);
    }

    @Override
    public List<AvelGraphResource.Texture> images() {
        List<AvelGraphResource.Texture> images = new ArrayList<>();
        for (AvelImageDeclaration declaration : this.settings.images()) images.add(image(declaration));
        return images;
    }

    private static AvelGraphResource.Texture image(AvelImageDeclaration declaration) {
        AvelGraphSize size = declaration.followsRenderSize() ? new AvelGraphSize.Scaled(declaration.widthScale(), declaration.heightScale(), AvelGraphSize.Rounding.DOWN) : new AvelGraphSize.Fixed(declaration.width(), declaration.height(), declaration.is3D() ? declaration.depth() : 1);
        AvelGraphClear clear = declaration.shouldClear() ? AvelGraphClear.TRANSPARENT : AvelGraphClear.KEEP;
        AvelGraphResource.Texture image = AvelGraphResource.Texture.of(AvelIrisGraphImporter.image(declaration.name()), declaration.format().name(), size).withClear(clear);
        if (!declaration.is3D()) return image;
        return new AvelGraphResource.Texture(image.id(), image.origin(), AvelGraphResource.Shape.TEXTURE_3D, image.format(), image.size(), image.layers(), image.mipLevels(), image.history(), image.clear(), image.sampler());
    }

    private @Nullable Program program(AvelProgramSource source) {
        if (this.programs.containsKey(source)) return this.programs.get(source);
        CompletableFuture<Program> transform = this.pending.remove(source);
        Program program = null;
        try {
            program = (transform != null ? transform : this.transform(source)).join();
        } catch (CompletionException exception) {
            this.failures.add(source.name() + ": " + exception.getCause().getMessage());
        }
        this.programs.put(source, program);
        return program;
    }

    private CompletableFuture<Program> transform(AvelProgramSource source) {
        return this.compiler.transformLater(source, layout(source)).thenApply(transformed -> new Program(source, transformed, activeSamplers(transformed)));
    }

    /** The layout the program's commonest geometry draws with; outputs and samplers don't depend on the choice. */
    private static @Nullable AvelVertexLayout layout(AvelProgramSource source) {
        if (source.isCompute()) return null;
        AvelProgramKind kind = source.id().kind();
        if (kind.group().isFullscreen()) return AvelVertexLayouts.fullscreen();
        return AvelVertexLayouts.byName(isTerrain(kind) ? TERRAIN_LAYOUT : ENTITY_LAYOUT);
    }

    private static boolean isTerrain(AvelProgramKind kind) {
        return switch (kind) {
            case GBUFFERS_TERRAIN, GBUFFERS_TERRAIN_SOLID, GBUFFERS_TERRAIN_CUTOUT_MIP, GBUFFERS_TERRAIN_CUTOUT, GBUFFERS_WATER, SHADOW, SHADOW_SOLID, SHADOW_CUTOUT, SHADOW_WATER -> true;
            default -> false;
        };
    }

    private static Set<String> activeSamplers(AvelTransformedProgram program) {
        Set<String> active = new LinkedHashSet<>();
        for (String sampler : program.samplerTypes().keySet()) {
            for (String stage : program.stages().values()) {
                if (AvelTextLines.countWord(stage, sampler, ACTIVE_SAMPLER_MENTIONS) == ACTIVE_SAMPLER_MENTIONS) {
                    active.add(sampler);
                    break;
                }
            }
        }
        return active;
    }

    /** Bindings per mask of color buffers already written in the program's pass group. */
    private Bindings bindings(Program program, int writtenColorBuffers) {
        return this.bindingsByWritten.computeIfAbsent(program, key -> new HashMap<>()).computeIfAbsent(writtenColorBuffers, written -> this.bind(program, written));
    }

    private Bindings bind(Program program, int writtenColorBuffers) {
        AvelProgramKind.Group group = program.source().id().kind().group();
        Map<String, String> declared = program.program().samplerTypes();
        AvelIrisSamplers.Scope scope = AvelIrisSamplers.scope(group, AvelIrisSamplers.hiddenOverrides(group, writtenColorBuffers), declared.containsKey(AvelIrisSamplers.WATER_SHADOW_SAMPLER));
        Set<AvelGraphAccess> reads = new LinkedHashSet<>();
        Map<String, String> samplers = new LinkedHashMap<>();
        for (String sampler : program.activeSamplers()) {
            AvelSamplerSource source = this.samplers.source(scope, sampler, declared.get(sampler));
            AvelGraphAccess access = access(sampler, source);
            if (access != null) reads.add(access);
            samplers.put(sampler, access != null ? access.binding() : hostTexture(sampler, source));
        }
        reads.addAll(AvelIrisGraphImporter.bufferObjectAccesses(program.program().stages().values(), this.pack.passes().bufferObjects().keySet()));
        return new Bindings(List.copyOf(reads), samplers);
    }

    private static @Nullable AvelGraphAccess access(String sampler, AvelSamplerSource source) {
        if (source instanceof ColorBuffer color) return AvelGraphAccess.sampled(AvelIrisGraphImporter.colorTarget(color.index()));
        if (source instanceof DepthBuffer depth) return AvelGraphAccess.sampled(DEPTH_TEXTURE_PREFIX + depth.index());
        if (source instanceof SceneDepth depth) return AvelGraphAccess.sampled(DEPTH_TEXTURE_PREFIX + depth.index());
        if (source instanceof ShadowDepth depth) return AvelGraphAccess.sampled(AvelIrisGraphImporter.shadowDepth(depth.index()));
        if (source instanceof ShadowHardwareDepth depth) return AvelGraphAccess.sampled(AvelIrisGraphImporter.shadowDepth(depth.index()));
        if (source instanceof ShadowColor color) return AvelGraphAccess.sampled(AvelIrisGraphImporter.shadowColor(color.index()));
        // A program may sample a buffer and store to it, so the image binds under its own name.
        if (source instanceof ColorImage color) return new AvelGraphAccess(AvelIrisGraphImporter.colorTarget(color.index()), AvelGraphUsage.STORAGE_READ_WRITE, 0, sampler);
        if (source instanceof ShadowColorImage color) return new AvelGraphAccess(AvelIrisGraphImporter.shadowColor(color.index()), AvelGraphUsage.STORAGE_READ_WRITE, 0, sampler);
        if (source instanceof WritableImage image) return AvelGraphAccess.of(AvelIrisGraphImporter.image(image.image().name()), AvelGraphUsage.STORAGE_READ_WRITE);
        if (source instanceof SampledImage image) return AvelGraphAccess.sampled(AvelIrisGraphImporter.image(image.image().name()));
        return null;
    }

    /** Name of a source outside the plan: a host texture, a custom texture key, or the sampler a provider fills. */
    private static String hostTexture(String sampler, AvelSamplerSource source) {
        if (source instanceof CustomTexture custom) return custom.key();
        if (source instanceof ShaderTexture shader) return AvelSlotTable.SHADER_TEXTURE_PREFIX + shader.index();
        return source instanceof Fixed fixed ? hostTexture(fixed) : sampler;
    }

    /**
     * Returns the host texture of a sampler the transformer declares only for some layouts, such as the depth far geometry
     * hides behind, or null for a sampler of the pack; the program's bindings come from one layout and miss those.
     */
    static @Nullable String generatedSampler(String sampler) {
        Fixed source = AvelIrisSamplers.generatedSource(sampler);
        return source == null ? null : hostTexture(source);
    }

    /**
     * Returns the resource a scene draw of {@code layout} reads for {@code resource}: far geometry draws into a depth of its
     * own, so its programs read the opaque copy of that depth as {@code depthtex1} and {@code depthtex2}.
     */
    static String drawResource(AvelVertexLayout layout, String resource) {
        boolean isDepthCopy = resource.equals(AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS) || resource.equals(AvelHostGraphIds.DEPTH_WITHOUT_HAND);
        return isDepthCopy && AvelVertexLayouts.isAddon(layout) ? GEOMETRY_OPAQUE_DEPTH : resource;
    }

    private static String hostTexture(Fixed fixed) {
        return switch (fixed) {
            case BLACK -> BLACK;
            case ALBEDO -> AvelHostTexture.GTEXTURE.slName();
            case LIGHTMAP -> AvelHostTexture.LIGHTMAP.slName();
            case NORMALS -> AvelHostTexture.NORMALS.slName();
            case SPECULAR -> AvelHostTexture.SPECULAR.slName();
            case NOISE -> AvelHostTexture.NOISETEX.slName();
            case MOVED_BLOCKS -> AvelHostTexture.MOVED_BLOCKS.slName();
            case SKY_OVERRIDE -> "avel_skyOverride";
            case SCREEN -> "avel_screen";
            case GEOMETRY_DEPTH -> "avel_geometryDepth";
            case GEOMETRY_OPAQUE_DEPTH -> GEOMETRY_OPAQUE_DEPTH;
            case MAIN_DEPTH -> MAIN_DEPTH;
            case VANILLA_COLUMNS -> VANILLA_COLUMNS;
        };
    }

    private static AvelGraphClear.Color clearColor(float[] color) {
        return new AvelGraphClear.Color(color[0], color[1], color[2], color[3]);
    }

    private record Program(AvelProgramSource source, AvelTransformedProgram program, Set<String> activeSamplers) {
    }

    private record Bindings(List<AvelGraphAccess> reads, Map<String, String> samplers) {
    }
}

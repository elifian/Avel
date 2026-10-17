//#if MC < 1.21.1
//$$ package dev.elifian.avel.common.compat.sodium.vertex;
//$$
//$$ import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.COLOR_OFFSET;
//$$ import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.COMPACT_ATTRIBUTE_COUNT;
//$$ import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.LIGHT_OFFSET;
//$$ import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.POSITION_OFFSET;
//$$ import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.STRIDE;
//$$ import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.TERRAIN_ATTRIBUTES;
//$$ import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.TEXTURE_OFFSET;
//$$
//$$ import dev.elifian.avel.common.compat.sodium.AvelSodiumCompat;
//$$ import dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.ComponentType;
//$$ import dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.Interpretation;
//$$ import dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.TerrainAttribute;
//$$ import dev.elifian.avel.common.world.AvelWorld;
//$$ import java.util.ArrayList;
//$$ import java.util.List;
//$$ import me.jellysquid.mods.sodium.client.gl.attribute.GlVertexAttribute;
//$$ import me.jellysquid.mods.sodium.client.gl.attribute.GlVertexAttributeBinding;
//$$ import me.jellysquid.mods.sodium.client.gl.attribute.GlVertexAttributeFormat;
//$$ import me.jellysquid.mods.sodium.client.gl.attribute.GlVertexFormat;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.vertex.format.ChunkMeshAttribute;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
//$$
//$$ public final class AvelSodium05ChunkVertex implements ChunkVertexType {
    //$$ public static final AvelSodium05ChunkVertex INSTANCE = new AvelSodium05ChunkVertex();
//$$
    //$$ private static final int EMBEDDIUM_FIRST_COMPACT_LOCATION = 0;
    //$$ private static final int SODIUM_FIRST_COMPACT_LOCATION = 1;
    //$$ private static final List<CompactElement> COMPACT_ELEMENTS = List.of(
            //$$ new CompactElement(ChunkMeshAttribute.POSITION_MATERIAL_MESH, POSITION_OFFSET,
                    //$$ ComponentType.UNSIGNED_SHORT,
                    //$$ 4, Interpretation.INTEGER),
            //$$ new CompactElement(ChunkMeshAttribute.COLOR_SHADE, COLOR_OFFSET, ComponentType.UNSIGNED_BYTE, 4,
                    //$$ Interpretation.NORMALIZED_FLOAT),
            //$$ new CompactElement(ChunkMeshAttribute.BLOCK_TEXTURE, TEXTURE_OFFSET, ComponentType.UNSIGNED_SHORT, 2,
                    //$$ Interpretation.FLOAT),
            //$$ new CompactElement(ChunkMeshAttribute.LIGHT_TEXTURE, LIGHT_OFFSET, ComponentType.UNSIGNED_SHORT, 2,
                    //$$ Interpretation.INTEGER));
    //$$ private static final GlVertexFormat<ChunkMeshAttribute> VERTEX_FORMAT = createVertexFormat();
    //$$ private static final GlVertexAttribute[] ATTRIBUTES = createAttributes();
    //$$ private static final GlVertexAttributeBinding[] EMBEDDIUM_BINDINGS =
            //$$ createBindings(EMBEDDIUM_FIRST_COMPACT_LOCATION);
    //$$ private static final GlVertexAttributeBinding[] SODIUM_BINDINGS =
            //$$ createBindings(SODIUM_FIRST_COMPACT_LOCATION);
//$$
    //$$ private AvelSodium05ChunkVertex() {
    //$$ }
//$$
    //$$ public static ChunkVertexType chooseForNewSectionManager(ChunkVertexType sodiumVertexType) {
        //$$ boolean isPackInstalled = AvelWorld.isInstalled();
        //$$ AvelSodiumCompat.setUsesExtendedVertexFormat(isPackInstalled);
        //$$ return isPackInstalled ? INSTANCE : sodiumVertexType;
    //$$ }
//$$
    //$$ public static ChunkVertexType currentVertexType(ChunkVertexType sodiumVertexType) {
        //$$ return AvelSodiumCompat.usesExtendedVertexFormat() ? INSTANCE : sodiumVertexType;
    //$$ }
//$$
    //$$ public static int currentVertexStride(int sodiumVertexStride) {
        //$$ return AvelSodiumCompat.usesExtendedVertexFormat() ? STRIDE : sodiumVertexStride;
    //$$ }
//$$
    //$$ public static GlVertexAttributeBinding[] embeddiumAttributeBindings() {
        //$$ return EMBEDDIUM_BINDINGS;
    //$$ }
//$$
    //$$ public static GlVertexAttributeBinding[] withTerrainAttributeBindings(
            //$$ GlVertexAttributeBinding[] sodiumBindings) {
        //$$ if (sodiumBindings == null) {
            //$$ return EMBEDDIUM_BINDINGS;
        //$$ }
        //$$ if (sodiumBindings.length > COMPACT_ATTRIBUTE_COUNT) {
            //$$ return sodiumBindings;
        //$$ }
        //$$ return attributeBindings(sodiumBindings[0].getIndex());
    //$$ }
//$$
    //$$ @Override
    //$$ public float getPositionScale() {
        //$$ return ChunkMeshFormats.COMPACT.getPositionScale();
    //$$ }
//$$
    //$$ @Override
    //$$ public float getPositionOffset() {
        //$$ return ChunkMeshFormats.COMPACT.getPositionOffset();
    //$$ }
//$$
    //$$ @Override
    //$$ public float getTextureScale() {
        //$$ return ChunkMeshFormats.COMPACT.getTextureScale();
    //$$ }
//$$
    //$$ @Override
    //$$ public GlVertexFormat<ChunkMeshAttribute> getVertexFormat() {
        //$$ return VERTEX_FORMAT;
    //$$ }
//$$
    //$$ @Override
    //$$ public ChunkVertexEncoder getEncoder() {
        //$$ return new AvelSodium05ChunkVertexEncoder();
    //$$ }
//$$
    //$$ private static GlVertexAttributeBinding[] attributeBindings(int firstCompactLocation) {
        //$$ return switch (firstCompactLocation) {
            //$$ case EMBEDDIUM_FIRST_COMPACT_LOCATION -> EMBEDDIUM_BINDINGS;
            //$$ case SODIUM_FIRST_COMPACT_LOCATION -> SODIUM_BINDINGS;
            //$$ default -> createBindings(firstCompactLocation);
        //$$ };
    //$$ }
//$$
    //$$ private static GlVertexFormat<ChunkMeshAttribute> createVertexFormat() {
        //$$ GlVertexFormat.Builder<ChunkMeshAttribute> builder =
                //$$ GlVertexFormat.builder(ChunkMeshAttribute.class, STRIDE);
        //$$ for (CompactElement element : COMPACT_ELEMENTS) {
            //$$ builder.addElement(element.attribute(), element.offset(), toSodiumFormat(element.componentType()),
                    //$$ element.componentCount(), element.interpretation().isNormalized(),
                    //$$ element.interpretation().isInteger());
        //$$ }
        //$$ return builder.build();
    //$$ }
//$$
    //$$ private static GlVertexAttribute[] createAttributes() {
        //$$ List<GlVertexAttribute> attributes = new ArrayList<>();
        //$$ for (CompactElement element : COMPACT_ELEMENTS) {
            //$$ attributes.add(VERTEX_FORMAT.getAttribute(element.attribute()));
        //$$ }
        //$$ for (TerrainAttribute attribute : TERRAIN_ATTRIBUTES) {
            //$$ attributes.add(toSodiumAttribute(attribute));
        //$$ }
        //$$ return attributes.toArray(GlVertexAttribute[]::new);
    //$$ }
//$$
    //$$ private static GlVertexAttributeBinding[] createBindings(int firstCompactLocation) {
        //$$ GlVertexAttributeBinding[] bindings = new GlVertexAttributeBinding[ATTRIBUTES.length];
        //$$ for (int index = 0; index < bindings.length; index++) {
            //$$ bindings[index] = new GlVertexAttributeBinding(firstCompactLocation + index, ATTRIBUTES[index]);
        //$$ }
        //$$ return bindings;
    //$$ }
//$$
    //$$ private static GlVertexAttribute toSodiumAttribute(TerrainAttribute attribute) {
        //$$ return new GlVertexAttribute(toSodiumFormat(attribute.componentType()), attribute.componentCount(),
                //$$ attribute.interpretation().isNormalized(), attribute.offsetInVertex(), STRIDE,
                //$$ attribute.interpretation().isInteger());
    //$$ }
//$$
    //$$ private static GlVertexAttributeFormat toSodiumFormat(ComponentType componentType) {
        //$$ return new GlVertexAttributeFormat(componentType.glType(), componentType.sizeBytes());
    //$$ }
//$$
    //$$ private record CompactElement(ChunkMeshAttribute attribute, int offset, ComponentType componentType,
            //$$ int componentCount, Interpretation interpretation) {
    //$$ }
//$$ }
//#endif

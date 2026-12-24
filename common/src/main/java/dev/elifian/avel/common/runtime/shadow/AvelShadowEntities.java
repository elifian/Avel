package dev.elifian.avel.common.runtime.shadow;

//#if MC >= 26.3
//$$ import com.mojang.blaze3d.ProjectionType;
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import com.mojang.blaze3d.vertex.VertexConsumer;
//$$ import dev.elifian.avel.common.AvelChaosLib;
//$$ import dev.elifian.avel.common.api.shadow.AvelShadowControl;
//$$ import dev.elifian.avel.common.mixin.access.EntityRendererInvoker;
//$$ import dev.elifian.avel.common.runtime.draw.AvelFeatureFrame;
//$$ import dev.elifian.avel.common.runtime.host.AvelTerrainBackend;
//$$ import dev.elifian.avel.common.runtime.host.AvelWorld;
//$$ import dev.elifian.avel.common.runtime.texture.target.AvelShadowDirtyRegion;
//$$ import dev.elifian.chaoslib.common.engine.ChaosEngine;
//$$ import dev.elifian.chaoslib.common.engine.entity.ChaosRetainedEntityDispatcher;
//$$ import java.util.function.BiConsumer;
//$$ import java.util.function.Consumer;
//$$ import net.minecraft.client.Camera;
//$$ import net.minecraft.client.DeltaTracker;
//$$ import net.minecraft.client.Minecraft;
//$$ import net.minecraft.client.multiplayer.ClientLevel;
//$$ import net.minecraft.client.renderer.RenderType;
//$$ import net.minecraft.client.renderer.SubmitNodeStorage;
//$$ import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
//$$ import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
//$$ import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
//$$ import net.minecraft.client.renderer.culling.Frustum;
//$$ import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
//$$ import net.minecraft.client.renderer.entity.state.EntityRenderState;
//$$ import net.minecraft.client.renderer.state.level.CameraRenderState;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.core.SectionPos;
//$$ import net.minecraft.core.registries.BuiltInRegistries;
//$$ import net.minecraft.resources.ResourceLocation;
//$$ import net.minecraft.util.Mth;
//$$ import net.minecraft.world.TickRateManager;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.Leashable;
//$$ import net.minecraft.world.entity.LightningBolt;
//$$ import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
//$$ import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
//$$ import net.minecraft.world.entity.monster.Guardian;
//$$ import net.minecraft.world.entity.projectile.FishingHook;
//$$ import net.minecraft.world.level.block.entity.BlockEntity;
//$$ import net.minecraft.world.phys.AABB;
//$$ import net.minecraft.world.phys.Vec3;
//$$ import org.joml.Matrix4f;
//$$ import org.joml.Matrix4fc;
//$$
//$$ public final class AvelShadowEntities {
    //$$ private static final int CHUNK_SIZE = 16;
    //$$ private static final double BLOCK_ENTITY_CULL_MARGIN = 1.0;
    //$$ private static final double CASTER_MOTION_MARGIN = 2.0;
    //$$ private static final String VANILLA_NAMESPACE = "minecraft";
    //$$ private static final double CULLING_BOX_MARGIN = 64.0;
    //$$ private static final double MIN_SHADOW_ANGULAR_SIZE = 0.004;
    //$$ private static final int STAGED_BUFFER_BYTES = 1048576;
    //$$ private static final PoseStack SHADOW_POSE = new PoseStack();
    //$$ private static final Matrix4f SHADOW_MODEL_VIEW = new Matrix4f();
    //$$ private static final Matrix4f SHADOW_PROJECTION = new Matrix4f();
    //$$ private static final AvelFeatureFrame FRAME = new AvelFeatureFrame("Avel shadow casters", STAGED_BUFFER_BYTES);
//$$
    //$$ private static AvelShadowControl preparingCasters;
//$$
    //$$ private AvelShadowEntities() {
    //$$ }
//$$
    //$$ public static boolean discards(RenderType renderType) {
        //$$ return preparingCasters != null && !preparingCasters.castsShadow(renderType);
    //$$ }
//$$
    //$$ public static void renderEntities(Camera camera, Matrix4fc modelView, Matrix4fc projection, PackCasters packCasters, EntityGroup group, double distance, AvelShadowControl casters, AvelShadowDirtyRegion dirtyRegion) {
        //$$ Minecraft minecraft = Minecraft.getInstance();
        //$$ ClientLevel level = minecraft.level;
        //$$ if (level == null) return;
        //$$ ShadowView view = ShadowView.of(camera, modelView, projection, distance);
        //$$ EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
        //$$ CameraRenderState cameraState = minecraft.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
        //$$ TickRateManager tickRates = level.tickRateManager();
        //$$ DeltaTracker deltaTracker = minecraft.getTimer();
        //$$ boolean drawsRetainedEntities = drawsRetainedCasters(packCasters);
        //$$ Vec3 cameraPosition = view.cameraPosition();
        //$$ float movingPartialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
        //$$ SubmitNodeStorage submits = beginSubmits(modelView);
        //$$ for (Entity entity : level.entitiesForRendering()) {
            //$$ if (!group.includes(entity, minecraft.player)) continue;
            //$$ if (drawsRetainedEntities && view.isNear(entity)) addRetainedBounds(dirtyRegion, dispatcher, entity, movingPartialTick);
            //$$ if (entity.isSpectator() || !view.isNear(entity) || drawsRetainedEntities && drawsOwnShadow(dispatcher, entity)) {
                //$$ continue;
            //$$ }
            //$$ boolean isPackCaster = packCasters.includes(entity, minecraft.player);
            //$$ float partialTick = deltaTracker.getGameTimeDeltaPartialTick(!tickRates.isEntityFrozen(entity));
            //$$ if (casters.castsShadow(entity, isPackCaster) && view.contains(entity, dispatcher, partialTick)) {
                //$$ addEntityBounds(dirtyRegion, dispatcher, entity, partialTick);
                //$$ if (entity.tickCount == 0) snapPreviousPositionToCurrent(entity);
                //$$ EntityRenderState state = dispatcher.extractEntity(entity, partialTick);
                //$$ dispatcher.submit(state, cameraState, state.x - cameraPosition.x, state.y - cameraPosition.y, state.z - cameraPosition.z, SHADOW_POSE, submits);
            //$$ }
        //$$ }
        //$$ drawSubmits(casters);
    //$$ }
//$$
    //$$ public static boolean drawsRetainedCasters(PackCasters packCasters) {
        //$$ return packCasters == PackCasters.ALL && AvelChaosLib.isPresent();
    //$$ }
//$$
    //$$ public static void renderRetainedEntities(Camera camera, Matrix4fc modelView, Matrix4fc projection, double distance) {
        //$$ ChaosEngine.renderEntityShadow(camera, SHADOW_PROJECTION.set(projection), SHADOW_MODEL_VIEW.set(modelView), Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true), (float) distance);
    //$$ }
//$$
    //$$ public static void renderRetainedBlockEntities(Camera camera, Matrix4fc modelView, Matrix4fc projection, double distance) {
        //$$ ChaosEngine.renderBlockShadow(camera, SHADOW_PROJECTION.set(projection), SHADOW_MODEL_VIEW.set(modelView), Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false), (float) distance);
    //$$ }
//$$
    //$$ public static void renderBlockEntities(Camera camera, Matrix4fc modelView, Matrix4fc projection, PackCasters packCasters, double distance, AvelShadowControl casters, AvelShadowDirtyRegion dirtyRegion) {
        //$$ Minecraft minecraft = Minecraft.getInstance();
        //$$ ClientLevel level = minecraft.level;
        //$$ if (level == null) return;
        //$$ ShadowView view = ShadowView.of(camera, modelView, projection, distance);
        //$$ int chunkRadius = chunkRadius(minecraft, distance);
        //$$ int centerChunkX = SectionPos.blockToSectionCoord(Mth.floor(view.cameraPosition().x));
        //$$ int centerChunkZ = SectionPos.blockToSectionCoord(Mth.floor(view.cameraPosition().z));
        //$$ BlockEntityPass pass = new BlockEntityPass(level, view, minecraft.getBlockEntityRenderDispatcher(), packCasters, casters, dirtyRegion, minecraft.getTimer().getGameTimeDeltaPartialTick(false), minecraft.gameRenderer.gameRenderState().levelRenderState.cameraRenderState, beginSubmits(modelView));
        //$$ Consumer<BlockEntity> caster = pass::cast;
        //$$ AvelTerrainBackend terrain = AvelWorld.terrainBackend();
        //$$ // Section lists hold only block entities their renderers draw: ChaosLib keeps the ones it draws whole out.
        //$$ for (int chunkX = centerChunkX - chunkRadius; chunkX <= centerChunkX + chunkRadius; chunkX++) {
            //$$ for (int chunkZ = centerChunkZ - chunkRadius; chunkZ <= centerChunkZ + chunkRadius; chunkZ++) {
                //$$ if (!pass.isColumnVisible(chunkX, chunkZ)) continue;
                //$$ for (int sectionY = level.getMinSection(); sectionY <= level.getMaxSectionY(); sectionY++) castSection(level, terrain, chunkX, sectionY, chunkZ, caster);
            //$$ }
        //$$ }
        //$$ drawSubmits(casters);
    //$$ }
//$$
    //$$ /** A section the camera never compiled has no renderer list, so its block entities come from the chunk. */
    //$$ private static void castSection(ClientLevel level, AvelTerrainBackend terrain, int x, int y, int z, Consumer<BlockEntity> caster) {
        //$$ if (terrain.forEachBlockEntity(x, y, z, caster)) AvelUnmeshedBlockEntities.forget(x, y, z);
        //$$ else AvelUnmeshedBlockEntities.forEach(level, x, y, z, caster);
    //$$ }
//$$
    //$$ public static void renderCustomCasters(Matrix4fc modelView, Matrix4fc projection, RenderType renderType, BiConsumer<PoseStack.Pose, VertexConsumer> geometry) {
        //$$ beginSubmits(modelView).submitCustomGeometry(SHADOW_POSE, renderType, geometry::accept);
        //$$ FRAME.drawToMainTarget(() -> "Avel shadow custom casters", ProjectionType.ORTHOGRAPHIC);
    //$$ }
//$$
    //$$ public static void endShadowPass() {
        //$$ FRAME.endFrame();
    //$$ }
//$$
    //$$ private static boolean drawsOwnShadow(EntityRenderDispatcher dispatcher, Entity entity) {
        //$$ return dispatcher.getRenderer(entity) instanceof ChaosRetainedEntityDispatcher<?> retained && retained.drawsOwnShadow(entity);
    //$$ }
//$$
    //$$ private static boolean isPlayerOrRidingWithPlayer(Entity entity, Entity player) {
        //$$ return player != null && entity.getRootVehicle() == player.getRootVehicle();
    //$$ }
//$$
    //$$ private static void snapPreviousPositionToCurrent(Entity entity) {
        //$$ entity.xOld = entity.getX();
        //$$ entity.yOld = entity.getY();
        //$$ entity.zOld = entity.getZ();
    //$$ }
//$$
    //$$ private static int chunkRadius(Minecraft minecraft, double distance) {
        //$$ int renderDistance = minecraft.options.getEffectiveRenderDistance();
        //$$ if (distance < renderDistance * (double) CHUNK_SIZE) return Mth.ceil(distance / CHUNK_SIZE);
        //$$ return renderDistance;
    //$$ }
//$$
    //$$ private static SubmitNodeStorage beginSubmits(Matrix4fc modelView) {
        //$$ SHADOW_POSE.last().pose().set(modelView);
        //$$ SHADOW_POSE.last().normal().set(modelView);
        //$$ return FRAME.submits();
    //$$ }
//$$
    //$$ private static void drawSubmits(AvelShadowControl casters) {
        //$$ preparingCasters = casters;
        //$$ try {
            //$$ FRAME.drawToMainTarget(() -> "Avel shadow casters", ProjectionType.ORTHOGRAPHIC);
        //$$ } finally {
            //$$ preparingCasters = null;
        //$$ }
    //$$ }
//$$
    //$$ private static boolean isVanilla(ResourceLocation key) {
        //$$ return VANILLA_NAMESPACE.equals(key.getNamespace());
    //$$ }
//$$
    //$$ private static boolean hasContainedGeometry(Entity entity) {
        //$$ if (entity instanceof Leashable leashable && leashable.isLeashed() || entity instanceof EndCrystal || entity instanceof EnderDragon || entity instanceof Guardian || entity instanceof FishingHook || entity instanceof LightningBolt) return false;
        //$$ return isVanilla(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
    //$$ }
//$$
    //$$ private static void addRetainedBounds(AvelShadowDirtyRegion dirtyRegion, EntityRenderDispatcher dispatcher, Entity entity, float partialTick) {
        //$$ if (dispatcher.getRenderer(entity) instanceof ChaosRetainedEntityDispatcher<?> retained) addMovingBounds(dirtyRegion, entity, retained.renderBounds(entity, partialTick));
    //$$ }
//$$
    //$$ private static void addEntityBounds(AvelShadowDirtyRegion dirtyRegion, EntityRenderDispatcher dispatcher, Entity entity, float partialTick) {
        //$$ if (AvelChaosLib.isPresent() && dispatcher.getRenderer(entity) instanceof ChaosRetainedEntityDispatcher<?> retained) addMovingBounds(dirtyRegion, entity, retained.renderBounds(entity, partialTick));
        //$$ else if (hasContainedGeometry(entity)) addMovingBounds(dirtyRegion, entity, ((EntityRendererInvoker) dispatcher.getRenderer(entity)).avel$getBoundingBoxForCulling(entity, partialTick));
        //$$ else dirtyRegion.markUnbounded();
    //$$ }
//$$
    //$$ private static void addMovingBounds(AvelShadowDirtyRegion dirtyRegion, Entity entity, AABB box) {
        //$$ dirtyRegion.addBox(box, CASTER_MOTION_MARGIN);
        //$$ dirtyRegion.addBox(box.move(entity.xOld - entity.getX(), entity.yOld - entity.getY(), entity.zOld - entity.getZ()), CASTER_MOTION_MARGIN);
    //$$ }
//$$
    //$$ private record ShadowView(Frustum frustum, Vec3 cameraPosition, double maxDistance) {
        //$$ static ShadowView of(Camera camera, Matrix4fc modelView, Matrix4fc projection, double maxDistance) {
            //$$ Vec3 cameraPosition = camera.getPosition();
            //$$ Frustum frustum = new Frustum(SHADOW_MODEL_VIEW.set(modelView), SHADOW_PROJECTION.set(projection));
            //$$ frustum.prepare(cameraPosition.x, cameraPosition.y, cameraPosition.z);
            //$$ return new ShadowView(frustum, cameraPosition, maxDistance);
        //$$ }
//$$
        //$$ boolean isNear(Entity entity) {
            //$$ double reach = this.maxDistance + CULLING_BOX_MARGIN;
            //$$ return Math.abs(entity.getX() - this.cameraPosition.x) <= reach && Math.abs(entity.getY() - this.cameraPosition.y) <= reach && Math.abs(entity.getZ() - this.cameraPosition.z) <= reach;
        //$$ }
//$$
        //$$ boolean contains(Entity entity, EntityRenderDispatcher dispatcher, float partialTick) {
            //$$ AABB cullingBox = ((EntityRendererInvoker) dispatcher.getRenderer(entity)).avel$getBoundingBoxForCulling(entity, partialTick);
            //$$ return isWithinDistance(cullingBox) && dispatcher.shouldRender(entity, this.frustum, this.cameraPosition.x, this.cameraPosition.y, this.cameraPosition.z, partialTick);
        //$$ }
//$$
        //$$ boolean contains(AABB box) {
            //$$ return isWithinDistance(box) && this.frustum.isVisible(box);
        //$$ }
//$$
        //$$ boolean isWithinDistance(AABB box) {
            //$$ Vec3 center = this.cameraPosition;
            //$$ double reach = this.maxDistance;
            //$$ return box.maxX >= center.x - reach && box.minX <= center.x + reach && box.maxY >= center.y - reach && box.minY <= center.y + reach && box.maxZ >= center.z - reach && box.minZ <= center.z + reach && isLargeEnough(box);
        //$$ }
//$$
        //$$ boolean isLargeEnough(AABB box) {
            //$$ double size = Math.max(box.getXsize(), Math.max(box.getYsize(), box.getZsize()));
            //$$ double dx = (box.minX + box.maxX) * 0.5 - this.cameraPosition.x;
            //$$ double dy = (box.minY + box.maxY) * 0.5 - this.cameraPosition.y;
            //$$ double dz = (box.minZ + box.maxZ) * 0.5 - this.cameraPosition.z;
            //$$ return size * size >= (dx * dx + dy * dy + dz * dz) * MIN_SHADOW_ANGULAR_SIZE * MIN_SHADOW_ANGULAR_SIZE;
        //$$ }
    //$$ }
//$$
    //$$ private record BlockEntityPass(ClientLevel level, ShadowView view, BlockEntityRenderDispatcher dispatcher, PackCasters packCasters, AvelShadowControl casters, AvelShadowDirtyRegion dirtyRegion, float partialTick, CameraRenderState cameraState, SubmitNodeStorage submits) {
        //$$ boolean isColumnVisible(int chunkX, int chunkZ) {
            //$$ int minX = SectionPos.sectionToBlockCoord(chunkX);
            //$$ int minZ = SectionPos.sectionToBlockCoord(chunkZ);
            //$$ return this.view.frustum().isVisible(new AABB(minX, this.level.getMinBuildHeight(), minZ, minX + CHUNK_SIZE, this.level.getMaxY() + 1, minZ + CHUNK_SIZE));
        //$$ }
//$$
        //$$ void cast(BlockEntity blockEntity) {
            //$$ BlockEntityRenderer<BlockEntity, BlockEntityRenderState> renderer = this.dispatcher.getRenderer(blockEntity);
            //$$ if (renderer != null && isSelected(blockEntity) && isInView(blockEntity, renderer)) {
                //$$ addBounds(blockEntity, renderer);
                //$$ submit(blockEntity, renderer.shouldRenderOffScreen());
            //$$ }
        //$$ }
//$$
        //$$ private boolean isSelected(BlockEntity blockEntity) {
            //$$ boolean isPackCaster = this.packCasters == PackCasters.ALL || this.packCasters == PackCasters.LIGHTS_OR_PLAYER && blockEntity.getBlockState().getLightEmission() != 0;
            //$$ return this.casters.castsShadow(blockEntity, isPackCaster);
        //$$ }
//$$
        //$$ private boolean isInView(BlockEntity blockEntity, BlockEntityRenderer<BlockEntity, BlockEntityRenderState> renderer) {
            //$$ return renderer.shouldRenderOffScreen() || this.view.contains(new AABB(blockEntity.getBlockPos()).inflate(BLOCK_ENTITY_CULL_MARGIN));
        //$$ }
//$$
        //$$ private void submit(BlockEntity blockEntity, boolean isGloballyRendered) {
            //$$ BlockEntityRenderState state = this.dispatcher.tryExtractRenderState(blockEntity, this.partialTick, null, isGloballyRendered);
            //$$ if (state == null) return;
            //$$ BlockPos pos = blockEntity.getBlockPos();
            //$$ Vec3 cameraPosition = this.view.cameraPosition();
            //$$ SHADOW_POSE.pushPose();
            //$$ SHADOW_POSE.translate(pos.getX() - cameraPosition.x, pos.getY() - cameraPosition.y, pos.getZ() - cameraPosition.z);
            //$$ this.dispatcher.submit(state, SHADOW_POSE, this.submits, this.cameraState);
            //$$ SHADOW_POSE.popPose();
        //$$ }
//$$
        //$$ private void addBounds(BlockEntity blockEntity, BlockEntityRenderer<BlockEntity, BlockEntityRenderState> renderer) {
            //$$ if (renderer.shouldRenderOffScreen() || !isVanilla(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(blockEntity.getType()))) {
                //$$ this.dirtyRegion.markUnbounded();
                //$$ return;
            //$$ }
            //$$ BlockPos pos = blockEntity.getBlockPos();
            //$$ double margin = BLOCK_ENTITY_CULL_MARGIN + CASTER_MOTION_MARGIN;
            //$$ this.dirtyRegion.addBox(pos.getX() - margin, pos.getY() - margin, pos.getZ() - margin, pos.getX() + 1 + margin, pos.getY() + 1 + margin, pos.getZ() + 1 + margin);
        //$$ }
    //$$ }
//$$
    //$$ public enum PackCasters {
        //$$ ALL,
        //$$ LIGHTS_OR_PLAYER,
        //$$ NONE;
//$$
        //$$ boolean includes(Entity entity, Entity player) {
            //$$ return this == ALL || this == LIGHTS_OR_PLAYER && isPlayerOrRidingWithPlayer(entity, player);
        //$$ }
    //$$ }
//$$
    //$$ public enum EntityGroup {
        //$$ ALL,
        //$$ PLAYER,
        //$$ OTHERS;
//$$
        //$$ boolean includes(Entity entity, Entity player) {
            //$$ return this == ALL || isPlayerOrRidingWithPlayer(entity, player) == (this == PLAYER);
        //$$ }
    //$$ }
//$$ }
//#else
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.elifian.avel.common.AvelChaosLib;
import dev.elifian.avel.common.api.shadow.AvelShadowControl;
import dev.elifian.avel.common.mixin.access.LevelRendererInvoker;
import dev.elifian.avel.common.runtime.host.AvelTerrainBackend;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.host.AvelWorldFrame;
import dev.elifian.avel.common.runtime.texture.target.AvelShadowDirtyRegion;
import dev.elifian.chaoslib.common.engine.ChaosEngine;
import dev.elifian.chaoslib.common.engine.entity.ChaosRetainedEntityDispatcher;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
//#if MC >= 1.21.1
import net.minecraft.world.entity.Leashable;
import org.joml.Matrix4fStack;
//#else
//$$ import net.minecraft.world.entity.Mob;
//#endif
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class AvelShadowEntities {
    private static final int CHUNK_SIZE = 16;
    private static final double BLOCK_ENTITY_CULL_MARGIN = 1.0;
    private static final double CASTER_MOTION_MARGIN = 2.0;
    private static final String VANILLA_NAMESPACE = "minecraft";
    private static final double CULLING_BOX_MARGIN = 64.0;
    private static final double MIN_SHADOW_ANGULAR_SIZE = 0.004;
    private static final PoseStack SHADOW_POSE = new PoseStack();
    private static final AvelShadowBufferSource SHADOW_BUFFERS = new AvelShadowBufferSource();
    private static final Matrix4f SHADOW_MODEL_VIEW = new Matrix4f();
    private static final Matrix4f SHADOW_PROJECTION = new Matrix4f();

    private static MultiBufferSource.BufferSource drawingBuffers;
    private static Matrix4f savedProjection;
    private static VertexSorting savedSorting;

    private AvelShadowEntities() {
    }

    public static void renderEntities(Camera camera, Matrix4fc modelView, Matrix4fc projection, PackCasters packCasters, EntityGroup group, double distance, AvelShadowControl casters, AvelShadowDirtyRegion dirtyRegion) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = AvelWorldFrame.frameInput().level;
        if (level == null) return;
        ShadowView view = ShadowView.of(camera, modelView, projection, distance);
        EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
        dispatcher.prepare(level, camera, minecraft.crosshairPickEntity);
        MultiBufferSource.BufferSource buffers = beginShadowDraw(modelView);
        MultiBufferSource castingBuffers = castingBuffers(buffers, casters);
        boolean drawsRetainedEntities = drawsRetainedCasters(packCasters);
        try {
            for (Entity entity : level.entitiesForRendering()) {
                if (!group.includes(entity, minecraft.player)) continue;
                if (drawsRetainedEntities && view.isNear(entity)) addRetainedBounds(dirtyRegion, dispatcher, entity);
                if (entity.isSpectator() || !view.isNear(entity) || drawsRetainedEntities && drawsOwnShadow(dispatcher, entity)) {
                    continue;
                }
                boolean isPackCaster = packCasters.includes(entity, minecraft.player);
                if (casters.castsShadow(entity, isPackCaster) && view.contains(entity, dispatcher)) {
                    addEntityBounds(dirtyRegion, dispatcher, entity);
                    renderEntity(minecraft, level, entity, view.cameraPosition(), castingBuffers);
                }
            }
        } finally {
            endShadowDraw(buffers);
        }
    }

    public static MultiBufferSource.BufferSource drawingBuffers() {
        return drawingBuffers;
    }

    public static boolean drawsRetainedCasters(PackCasters packCasters) {
        return packCasters == PackCasters.ALL && AvelChaosLib.isPresent();
    }

    public static void renderRetainedEntities(Camera camera, Matrix4fc modelView, Matrix4fc projection, double distance) {
        ChaosEngine.renderEntityShadow(camera, SHADOW_PROJECTION.set(projection), SHADOW_MODEL_VIEW.set(modelView), movingEntityPartialTick(Minecraft.getInstance()), (float) distance);
    }

    public static void renderRetainedBlockEntities(Camera camera, Matrix4fc modelView, Matrix4fc projection, double distance) {
        ChaosEngine.renderBlockShadow(camera, SHADOW_PROJECTION.set(projection), SHADOW_MODEL_VIEW.set(modelView), blockEntityPartialTick(Minecraft.getInstance()), (float) distance);
    }

    public static void renderBlockEntities(Camera camera, Matrix4fc modelView, Matrix4fc projection, PackCasters packCasters, double distance, AvelShadowControl casters, AvelShadowDirtyRegion dirtyRegion) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = AvelWorldFrame.frameInput().level;
        if (level == null) return;
        ShadowView view = ShadowView.of(camera, modelView, projection, distance);
        BlockEntityRenderDispatcher dispatcher = minecraft.getBlockEntityRenderDispatcher();
        dispatcher.prepare(level, camera, minecraft.hitResult);
        int chunkRadius = chunkRadius(minecraft, distance);
        int centerChunkX = SectionPos.blockToSectionCoord(Mth.floor(view.cameraPosition().x));
        int centerChunkZ = SectionPos.blockToSectionCoord(Mth.floor(view.cameraPosition().z));
        float partialTick = blockEntityPartialTick(minecraft);
        MultiBufferSource.BufferSource buffers = beginShadowDraw(modelView);
        BlockEntityPass pass = new BlockEntityPass(level, view, dispatcher, packCasters, casters, dirtyRegion, partialTick, buffers, castingBuffers(buffers, casters));
        Consumer<BlockEntity> caster = pass::cast;
        AvelTerrainBackend terrain = AvelWorld.terrainBackend();
        try {
            // Section lists hold only block entities their renderers draw: ChaosLib keeps the ones it draws whole out.
            for (int chunkX = centerChunkX - chunkRadius; chunkX <= centerChunkX + chunkRadius; chunkX++) {
                for (int chunkZ = centerChunkZ - chunkRadius; chunkZ <= centerChunkZ + chunkRadius; chunkZ++) {
                    if (!pass.isColumnVisible(chunkX, chunkZ)) continue;
                    for (int sectionY = level.getMinSection(); sectionY < level.getMaxSection(); sectionY++) castSection(level, terrain, chunkX, sectionY, chunkZ, caster);
                }
            }
            AvelVanillaTerrain.forEachGlobalBlockEntity(pass::castGlobal);
        } finally {
            endShadowDraw(pass.buffers());
        }
    }

    /** A section the camera never compiled has no renderer list, so its block entities come from the chunk. */
    private static void castSection(ClientLevel level, AvelTerrainBackend terrain, int x, int y, int z, Consumer<BlockEntity> caster) {
        if (terrain.forEachBlockEntity(x, y, z, caster)) AvelUnmeshedBlockEntities.forget(x, y, z);
        else AvelUnmeshedBlockEntities.forEach(level, x, y, z, caster);
    }

    public static void renderCustomCasters(Matrix4fc modelView, Matrix4fc projection, RenderType renderType, BiConsumer<PoseStack.Pose, VertexConsumer> geometry) {
        SHADOW_PROJECTION.set(projection);
        MultiBufferSource.BufferSource buffers = beginShadowDraw(modelView);
        try {
            geometry.accept(SHADOW_POSE.last(), buffers.getBuffer(renderType));
        } finally {
            endShadowDraw(buffers);
        }
    }

    private static MultiBufferSource castingBuffers(MultiBufferSource.BufferSource buffers, AvelShadowControl casters) {
        return renderType -> casters.castsShadow(renderType) ? buffers.getBuffer(renderType) : AvelDiscardingVertexConsumer.INSTANCE;
    }

    private static boolean drawsOwnShadow(EntityRenderDispatcher dispatcher, Entity entity) {
        EntityRenderer<?> renderer = dispatcher.getRenderer(entity);
        return renderer instanceof ChaosRetainedEntityDispatcher<?> retained && retained.drawsOwnShadow(entity);
    }

    private static boolean isPlayerOrRidingWithPlayer(Entity entity, Entity player) {
        return player != null && entity.getRootVehicle() == player.getRootVehicle();
    }

    private static void renderEntity(Minecraft minecraft, ClientLevel level, Entity entity, Vec3 cameraPosition, MultiBufferSource buffers) {
        if (entity.tickCount == 0) snapPreviousPositionToCurrent(entity);
        LevelRendererInvoker levelRenderer = (LevelRendererInvoker) AvelWorldFrame.frameInput().levelRenderer;
        float partialTick = entityPartialTick(minecraft, level, entity);
        levelRenderer.avel$renderEntity(entity, cameraPosition.x, cameraPosition.y, cameraPosition.z, partialTick, SHADOW_POSE, buffers);
    }

    private static void snapPreviousPositionToCurrent(Entity entity) {
        entity.xOld = entity.getX();
        entity.yOld = entity.getY();
        entity.zOld = entity.getZ();
    }

    private static float movingEntityPartialTick(Minecraft minecraft) {
//#if MC >= 1.21.1
        return minecraft.getTimer().getGameTimeDeltaPartialTick(true);
//#else
        //$$ return minecraft.getFrameTime();
//#endif
    }

    private static float blockEntityPartialTick(Minecraft minecraft) {
//#if MC >= 1.21.1
        return minecraft.getTimer().getGameTimeDeltaPartialTick(false);
//#else
        //$$ return minecraft.getFrameTime();
//#endif
    }

    private static int chunkRadius(Minecraft minecraft, double distance) {
        int renderDistance = minecraft.options.getEffectiveRenderDistance();
        if (distance < renderDistance * (double) CHUNK_SIZE) return Mth.ceil(distance / CHUNK_SIZE);
        return renderDistance;
    }

    private static MultiBufferSource.BufferSource beginShadowDraw(Matrix4fc modelView) {
        SHADOW_POSE.last().pose().set(modelView);
        SHADOW_POSE.last().normal().set(modelView);
        pushIdentityModelView();
        RenderSystem.applyModelViewMatrix();
        savedProjection = RenderSystem.getProjectionMatrix();
        savedSorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(SHADOW_PROJECTION, VertexSorting.ORTHOGRAPHIC_Z);
        drawingBuffers = SHADOW_BUFFERS;
        return SHADOW_BUFFERS;
    }

    private static void endShadowDraw(MultiBufferSource.BufferSource buffers) {
        try {
            buffers.endBatch();
        } finally {
            drawingBuffers = null;
            RenderSystem.setProjectionMatrix(savedProjection, savedSorting);
            savedProjection = null;
            savedSorting = null;
            popModelView();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static boolean isVanilla(ResourceLocation key) {
        return VANILLA_NAMESPACE.equals(key.getNamespace());
    }

    private static boolean isLeashed(Entity entity) {
//#if MC >= 1.21.1
        return entity instanceof Leashable leashable && leashable.isLeashed();
//#else
        //$$ return entity instanceof Mob mob && mob.isLeashed();
//#endif
    }

    private static boolean hasContainedGeometry(Entity entity) {
        if (isLeashed(entity) || entity instanceof EndCrystal || entity instanceof EnderDragon || entity instanceof Guardian || entity instanceof FishingHook || entity instanceof LightningBolt) {
            return false;
        }
        return isVanilla(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
    }

    private static void addRetainedBounds(AvelShadowDirtyRegion dirtyRegion, EntityRenderDispatcher dispatcher, Entity entity) {
        if (dispatcher.getRenderer(entity) instanceof ChaosRetainedEntityDispatcher<?> retained) {
            addMovingBounds(dirtyRegion, entity, retained.renderBounds(entity));
        }
    }

    private static void addEntityBounds(AvelShadowDirtyRegion dirtyRegion, EntityRenderDispatcher dispatcher, Entity entity) {
        if (AvelChaosLib.isPresent() && dispatcher.getRenderer(entity) instanceof ChaosRetainedEntityDispatcher<?> retained) {
            addMovingBounds(dirtyRegion, entity, retained.renderBounds(entity));
        } else if (hasContainedGeometry(entity)) {
            addMovingBounds(dirtyRegion, entity, entity.getBoundingBoxForCulling());
        } else {
            dirtyRegion.markUnbounded();
        }
    }

    private static void addMovingBounds(AvelShadowDirtyRegion dirtyRegion, Entity entity, AABB box) {
        dirtyRegion.addBox(box, CASTER_MOTION_MARGIN);
        dirtyRegion.addBox(box.move(entity.xOld - entity.getX(), entity.yOld - entity.getY(), entity.zOld - entity.getZ()), CASTER_MOTION_MARGIN);
    }

    private record ShadowView(Frustum frustum, Vec3 cameraPosition, double maxDistance) {
        static ShadowView of(Camera camera, Matrix4fc modelView, Matrix4fc projection, double maxDistance) {
            Vec3 cameraPosition = camera.getPosition();
            Frustum frustum = new Frustum(SHADOW_MODEL_VIEW.set(modelView), SHADOW_PROJECTION.set(projection));
            frustum.prepare(cameraPosition.x, cameraPosition.y, cameraPosition.z);
            return new ShadowView(frustum, cameraPosition, maxDistance);
        }

        boolean isNear(Entity entity) {
            return isNear(entity.getX(), entity.getY(), entity.getZ());
        }

        boolean isNear(double x, double y, double z) {
            double reach = this.maxDistance + CULLING_BOX_MARGIN;
            return Math.abs(x - this.cameraPosition.x) <= reach && Math.abs(y - this.cameraPosition.y) <= reach && Math.abs(z - this.cameraPosition.z) <= reach;
        }

        boolean contains(Entity entity, EntityRenderDispatcher dispatcher) {
            return isWithinDistance(entity.getBoundingBoxForCulling()) && dispatcher.shouldRender(entity, this.frustum, this.cameraPosition.x, this.cameraPosition.y, this.cameraPosition.z);
        }

        boolean contains(AABB box) {
            return isWithinDistance(box) && this.frustum.isVisible(box);
        }

        boolean isWithinDistance(AABB box) {
            Vec3 center = this.cameraPosition;
            double reach = this.maxDistance;
            return box.maxX >= center.x - reach && box.minX <= center.x + reach && box.maxY >= center.y - reach && box.minY <= center.y + reach && box.maxZ >= center.z - reach && box.minZ <= center.z + reach && isLargeEnough(box);
        }

        boolean isLargeEnough(AABB box) {
            double size = Math.max(box.getXsize(), Math.max(box.getYsize(), box.getZsize()));
            double dx = (box.minX + box.maxX) * 0.5 - this.cameraPosition.x;
            double dy = (box.minY + box.maxY) * 0.5 - this.cameraPosition.y;
            double dz = (box.minZ + box.maxZ) * 0.5 - this.cameraPosition.z;
            return size * size >= (dx * dx + dy * dy + dz * dz) * MIN_SHADOW_ANGULAR_SIZE * MIN_SHADOW_ANGULAR_SIZE;
        }
    }

    private record BlockEntityPass(ClientLevel level, ShadowView view, BlockEntityRenderDispatcher dispatcher, PackCasters packCasters, AvelShadowControl casters, AvelShadowDirtyRegion dirtyRegion, float partialTick, MultiBufferSource.BufferSource buffers, MultiBufferSource castingBuffers) {
        boolean isColumnVisible(int chunkX, int chunkZ) {
            int minX = SectionPos.sectionToBlockCoord(chunkX);
            int minZ = SectionPos.sectionToBlockCoord(chunkZ);
            return this.view.frustum().isVisible(new AABB(minX, this.level.getMinBuildHeight(), minZ, minX + CHUNK_SIZE, this.level.getMaxBuildHeight(), minZ + CHUNK_SIZE));
        }

        void castGlobal(BlockEntity blockEntity) {
            BlockPos pos = blockEntity.getBlockPos();
            if (this.view.isNear(pos.getX(), pos.getY(), pos.getZ())) cast(blockEntity);
        }

        void cast(BlockEntity blockEntity) {
            BlockEntityRenderer<BlockEntity> renderer = this.dispatcher.getRenderer(blockEntity);
            if (renderer != null && isSelected(blockEntity) && isInView(blockEntity, renderer)) {
                addBounds(blockEntity, renderer);
                render(blockEntity);
            }
        }

        private boolean isSelected(BlockEntity blockEntity) {
            boolean isPackCaster = this.packCasters == PackCasters.ALL || this.packCasters == PackCasters.LIGHTS_OR_PLAYER && blockEntity.getBlockState().getLightEmission() != 0;
            return this.casters.castsShadow(blockEntity, isPackCaster);
        }

        private boolean isInView(BlockEntity blockEntity, BlockEntityRenderer<BlockEntity> renderer) {
            return renderer.shouldRenderOffScreen(blockEntity) || this.view.contains(new AABB(blockEntity.getBlockPos()).inflate(BLOCK_ENTITY_CULL_MARGIN));
        }

        private void render(BlockEntity blockEntity) {
            BlockPos pos = blockEntity.getBlockPos();
            Vec3 cameraPosition = this.view.cameraPosition();
            SHADOW_POSE.pushPose();
            SHADOW_POSE.translate(pos.getX() - cameraPosition.x, pos.getY() - cameraPosition.y, pos.getZ() - cameraPosition.z);
            this.dispatcher.render(blockEntity, this.partialTick, SHADOW_POSE, this.castingBuffers);
            SHADOW_POSE.popPose();
        }

        private void addBounds(BlockEntity blockEntity, BlockEntityRenderer<BlockEntity> renderer) {
            if (renderer.shouldRenderOffScreen(blockEntity) || !isVanilla(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(blockEntity.getType()))) {
                this.dirtyRegion.markUnbounded();
                return;
            }
            BlockPos pos = blockEntity.getBlockPos();
            double margin = BLOCK_ENTITY_CULL_MARGIN + CASTER_MOTION_MARGIN;
            this.dirtyRegion.addBox(pos.getX() - margin, pos.getY() - margin, pos.getZ() - margin, pos.getX() + 1 + margin, pos.getY() + 1 + margin, pos.getZ() + 1 + margin);
        }
    }

    public enum PackCasters {
        ALL,
        LIGHTS_OR_PLAYER,
        NONE;

        boolean includes(Entity entity, Entity player) {
            return this == ALL || this == LIGHTS_OR_PLAYER && isPlayerOrRidingWithPlayer(entity, player);
        }
    }

    public enum EntityGroup {
        ALL,
        PLAYER,
        OTHERS;

        boolean includes(Entity entity, Entity player) {
            return this == ALL || isPlayerOrRidingWithPlayer(entity, player) == (this == PLAYER);
        }
    }

//#if MC >= 1.21.1
    private static void pushIdentityModelView() {
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushMatrix();
        modelViewStack.identity();
    }

    private static void popModelView() {
        RenderSystem.getModelViewStack().popMatrix();
    }

    private static float entityPartialTick(Minecraft minecraft, ClientLevel level, Entity entity) {
        boolean isEntityTicking = !level.tickRateManager().isEntityFrozen(entity);
        return minecraft.getTimer().getGameTimeDeltaPartialTick(isEntityTicking);
    }
//#else
    //$$ private static void pushIdentityModelView() {
        //$$ PoseStack modelViewStack = RenderSystem.getModelViewStack();
        //$$ modelViewStack.pushPose();
        //$$ modelViewStack.setIdentity();
    //$$ }
//$$
    //$$ private static void popModelView() {
        //$$ RenderSystem.getModelViewStack().popPose();
    //$$ }
//$$
    //$$ private static float entityPartialTick(Minecraft minecraft, ClientLevel level, Entity entity) {
        //$$ return minecraft.getFrameTime();
    //$$ }
//#endif
}
//#endif

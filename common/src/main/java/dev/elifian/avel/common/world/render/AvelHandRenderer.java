package dev.elifian.avel.common.world.render;

//#if MC >= 26.3
//$$ import com.mojang.blaze3d.ProjectionType;
//$$ import com.mojang.blaze3d.systems.RenderSystem;
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
//$$ import com.mojang.renderpearl.api.commands.RenderPass;
//$$ import dev.elifian.avel.common.api.hand.AvelHandValue;
//$$ import dev.elifian.avel.common.mixin.render.client.pipeline.GameRendererAccessor;
//$$ import dev.elifian.avel.common.runtime.AvelRuntimeManager;
//$$ import dev.elifian.avel.common.runtime.control.scene.AvelHandControlImpl;
//$$ import net.minecraft.client.Minecraft;
//$$ import net.minecraft.client.player.LocalPlayer;
//$$ import net.minecraft.client.renderer.GameRenderer;
//$$ import net.minecraft.client.renderer.Projection;
//$$ import net.minecraft.client.renderer.ProjectionMatrixBuffer;
//$$ import net.minecraft.client.renderer.block.model.BakedQuad;
//$$ import net.minecraft.client.renderer.state.GameRenderState;
//$$ import net.minecraft.client.renderer.state.level.CameraRenderState;
//$$ import net.minecraft.client.renderer.state.level.PlayerRenderState;
//$$ import net.minecraft.util.Mth;
//$$ import net.minecraft.world.item.BlockItem;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.level.GameType;
//$$ import org.joml.Matrix4f;
//$$ import org.joml.Matrix4fStack;
//$$
//$$ public final class AvelHandRenderer {
    //$$ private static final float HAND_DEPTH_RANGE = 0.125f;
    //$$ private static final float MIN_DEPTH_RANGE = 0.001f;
    //$$ private static final float MIN_SCALE = 0.01f;
    //$$ private static final float HAND_NEAR_PLANE = 0.05f;
    //$$ private static final int STAGED_BUFFER_BYTES = 262144;
    //$$ private static final PoseStack ARM_POSE = new PoseStack();
    //$$ private static final Matrix4f INVERSE_VIEW_ROTATION = new Matrix4f();
    //$$ private static final Matrix4f HAND_PROJECTION = new Matrix4f();
    //$$ private static final Projection PROJECTION = new Projection();
    //$$ private static final AvelFeatureFrame SOLID_FRAME = new AvelFeatureFrame("Avel hands", STAGED_BUFFER_BYTES);
    //$$ private static final AvelFeatureFrame TRANSLUCENT_FRAME = new AvelFeatureFrame("Avel translucent hands", STAGED_BUFFER_BYTES);
//$$
    //$$ private static ProjectionMatrixBuffer projectionBuffer;
    //$$ private static boolean isPrepared;
    //$$ private static boolean isSubmitting;
    //$$ private static boolean isSubmittingTranslucent;
    //$$ private static GpuBufferSlice handProjection;
//$$
    //$$ private AvelHandRenderer() {
    //$$ }
//$$
    //$$ public static boolean isVisible() {
        //$$ Minecraft minecraft = Minecraft.getInstance();
        //$$ GameRenderState state = minecraft.gameRenderer.gameRenderState();
        //$$ CameraRenderState camera = state.levelRenderState.cameraRenderState;
        //$$ return minecraft.gameMode != null && state.levelRenderState.playerRenderState.hasPlayer && !camera.isPanoramicMode && state.optionsRenderState.cameraType.isFirstPerson() && !camera.entityRenderState.isSleeping && !state.guiRenderState.isHudHidden && minecraft.gameMode.getPlayerMode() != GameType.SPECTATOR;
    //$$ }
//$$
    //$$ public static void prepare() {
        //$$ Minecraft minecraft = Minecraft.getInstance();
        //$$ GameRenderer gameRenderer = minecraft.gameRenderer;
        //$$ GameRenderState state = gameRenderer.gameRenderState();
        //$$ CameraRenderState camera = state.levelRenderState.cameraRenderState;
        //$$ PlayerRenderState player = state.levelRenderState.playerRenderState;
        //$$ if (player.firstPersonHandsAndItems == null) return;
        //$$ if (projectionBuffer == null) projectionBuffer = new ProjectionMatrixBuffer("avel hand");
        //$$ AvelHandControlImpl hands = AvelRuntimeManager.get().hands();
        //$$ PoseStack armPose = createArmPose(gameRenderer, state, camera, hands);
        //$$ Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        //$$ modelViewStack.pushMatrix().set(camera.viewRotationMatrix);
        //$$ try {
            //$$ submit(SOLID_FRAME, false, armPose, gameRenderer, camera, player);
            //$$ if (holdsTranslucentBlock(minecraft.player)) {
                //$$ submit(TRANSLUCENT_FRAME, true, armPose, gameRenderer, camera, player);
            //$$ }
            //$$ isPrepared = true;
        //$$ } finally {
            //$$ modelViewStack.popMatrix();
        //$$ }
        //$$ handProjection = projectionBuffer.getBuffer(handProjection(state, camera, hands));
    //$$ }
//$$
    //$$ public static boolean shouldSkipArm(ItemStack heldItem) {
        //$$ return isSubmitting && isTranslucentBlockItem(heldItem) != isSubmittingTranslucent;
    //$$ }
//$$
    //$$ public static void draw(boolean translucent, RenderPass renderPass) {
        //$$ if (!isPrepared) return;
        //$$ RenderSystem.backupProjectionMatrix();
        //$$ RenderSystem.setProjectionMatrix(handProjection, ProjectionType.PERSPECTIVE);
        //$$ RenderSystem.bindDefaultUniforms(renderPass);
        //$$ try {
            //$$ (translucent ? TRANSLUCENT_FRAME : SOLID_FRAME).execute(renderPass);
        //$$ } finally {
            //$$ RenderSystem.restoreProjectionMatrix();
            //$$ RenderSystem.bindDefaultUniforms(renderPass);
        //$$ }
    //$$ }
//$$
    //$$ public static void finish() {
        //$$ if (isPrepared) {
            //$$ SOLID_FRAME.close();
            //$$ TRANSLUCENT_FRAME.close();
            //$$ SOLID_FRAME.endFrame();
            //$$ TRANSLUCENT_FRAME.endFrame();
            //$$ isPrepared = false;
        //$$ }
    //$$ }
//$$
    //$$ private static void submit(AvelFeatureFrame frame, boolean translucent, PoseStack armPose, GameRenderer gameRenderer, CameraRenderState camera, PlayerRenderState player) {
        //$$ isSubmitting = true;
        //$$ isSubmittingTranslucent = translucent;
        //$$ try {
            //$$ gameRenderer.firstPersonHandsAndItemsRenderer.submitHandsWithItems(camera.cameraEntityPartialTicks, armPose, frame.submits(), player, player.firstPersonHandsAndItems);
            //$$ frame.prepare();
        //$$ } finally {
            //$$ isSubmitting = false;
        //$$ }
    //$$ }
//$$
    //$$ private static boolean holdsTranslucentBlock(LocalPlayer player) {
        //$$ return player != null && (isTranslucentBlockItem(player.getMainHandItem()) || isTranslucentBlockItem(player.getOffhandItem()));
    //$$ }
//$$
    //$$ private static boolean isTranslucentBlockItem(ItemStack stack) {
        //$$ return stack.getItem() instanceof BlockItem item && Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(item.getBlock().defaultBlockState()).hasMaterialFlag(BakedQuad.FLAG_TRANSLUCENT);
    //$$ }
//$$
    //$$ private static PoseStack createArmPose(GameRenderer gameRenderer, GameRenderState state, CameraRenderState camera, AvelHandControlImpl hands) {
        //$$ PoseStack armPose = ARM_POSE;
        //$$ armPose.setIdentity();
        //$$ armPose.mulPose(INVERSE_VIEW_ROTATION.set(camera.viewRotationMatrix).invert());
        //$$ GameRendererAccessor accessor = (GameRendererAccessor) gameRenderer;
        //$$ accessor.avel$bobHurt(camera, armPose);
        //$$ if (state.optionsRenderState.bobView) accessor.avel$bobView(camera, armPose);
        //$$ float handScale = Math.max(hands.current(AvelHandValue.SCALE, 1.0f), MIN_SCALE);
        //$$ armPose.scale(handScale, handScale, handScale);
        //$$ return armPose;
    //$$ }
//$$
    //$$ private static Matrix4f handProjection(GameRenderState state, CameraRenderState camera, AvelHandControlImpl hands) {
        //$$ float fov = hands.current(AvelHandValue.FOV, camera.hudFov);
        //$$ float depthRange = Mth.clamp(hands.current(AvelHandValue.DEPTH_RANGE, HAND_DEPTH_RANGE), MIN_DEPTH_RANGE, 1.0f);
        //$$ PROJECTION.setupPerspective(HAND_NEAR_PLANE, camera.depthFar, fov, state.windowRenderState.width, state.windowRenderState.height);
        //$$ Matrix4f projection = PROJECTION.getMatrix(HAND_PROJECTION);
        //$$ float towardMiddle = (1.0f - depthRange) * 0.5f;
        //$$ return projection.m02(depthRange * projection.m02() + towardMiddle * projection.m03())
                //$$ .m12(depthRange * projection.m12() + towardMiddle * projection.m13())
                //$$ .m22(depthRange * projection.m22() + towardMiddle * projection.m23())
                //$$ .m32(depthRange * projection.m32() + towardMiddle * projection.m33());
    //$$ }
//$$ }
//#else
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.elifian.avel.common.api.hand.AvelHandValue;
import dev.elifian.avel.common.mixin.render.client.pipeline.GameRendererAccessor;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.control.scene.AvelHandControlImpl;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import org.joml.Matrix4f;
//#if MC >= 1.21.1
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import org.joml.Matrix4fStack;
//#else
//$$ import com.mojang.blaze3d.vertex.BufferBuilder;
//#endif

public final class AvelHandRenderer {
    private static final float HAND_DEPTH_RANGE = 0.125f;
    private static final float MIN_DEPTH_RANGE = 0.001f;
    private static final float MIN_SCALE = 0.01f;
//#if MC >= 1.21.1
    private static final int HAND_BUFFER_BYTES = 1536;
    private static final MultiBufferSource.BufferSource HAND_BUFFERS = MultiBufferSource.immediateWithBuffers(glintBuffers(RenderType.armorEntityGlint(), RenderType.glint(), RenderType.glintTranslucent(), RenderType.entityGlint(), RenderType.entityGlintDirect()), new ByteBufferBuilder(HAND_BUFFER_BYTES));
//#else
    //$$ private static final int HAND_BUFFER_BYTES = 256;
    //$$ private static final MultiBufferSource.BufferSource HAND_BUFFERS = MultiBufferSource.immediateWithBuffers(glintBuffers(RenderType.armorGlint(), RenderType.armorEntityGlint(), RenderType.glint(), RenderType.glintDirect(), RenderType.glintTranslucent(), RenderType.entityGlint(), RenderType.entityGlintDirect()), new BufferBuilder(HAND_BUFFER_BYTES));
//#endif
    private static final PoseStack VIEW_BOBBING = new PoseStack();
    private static final PoseStack ARM_POSE = new PoseStack();

    private static boolean isDrawingHands;
    private static boolean isDrawingTranslucentPass;

    private AvelHandRenderer() {
    }

    public static boolean isVisible() {
        Minecraft minecraft = Minecraft.getInstance();
        return isPlayerInGame(minecraft) && isHandRenderingEnabled(minecraft.gameRenderer) && isFirstPersonWithGui(minecraft) && !isCameraEntitySleeping(minecraft) && minecraft.gameMode.getPlayerMode() != GameType.SPECTATOR;
    }

    public static void render(boolean translucent, Camera camera, float partialTick) {
        Matrix4f savedProjection = RenderSystem.getProjectionMatrix();
        VertexSorting savedSorting = RenderSystem.getVertexSorting();
        applyHandProjection(camera, partialTick);
        PoseStack viewBobbing = createViewBobbing(partialTick);
        PoseStack armPose = pushViewBobbing(viewBobbing);
        isDrawingHands = true;
        isDrawingTranslucentPass = translucent;
        try {
            drawHandsWithItems(armPose, partialTick);
        } finally {
            HAND_BUFFERS.endBatch();
            isDrawingHands = false;
            RenderSystem.setProjectionMatrix(savedProjection, savedSorting);
            popViewBobbing();
        }
    }

    public static boolean shouldSkipArm(ItemStack heldItem) {
        return isDrawingHands && isTranslucentBlockItem(heldItem) != isDrawingTranslucentPass;
    }

    public static boolean drawsOpaqueGeometry() {
        return !isDrawingHands || !isDrawingTranslucentPass;
    }

    public static boolean drawsTranslucentGeometry() {
        return !isDrawingHands || isDrawingTranslucentPass;
    }

    private static boolean isPlayerInGame(Minecraft minecraft) {
        return minecraft.player != null && minecraft.gameMode != null;
    }

    private static boolean isHandRenderingEnabled(GameRenderer gameRenderer) {
        return ((GameRendererAccessor) gameRenderer).avel$renderHand() && !gameRenderer.isPanoramicMode();
    }

    private static boolean isFirstPersonWithGui(Minecraft minecraft) {
        return minecraft.options.getCameraType().isFirstPerson() && !minecraft.options.hideGui;
    }

    private static boolean isCameraEntitySleeping(Minecraft minecraft) {
        return minecraft.getCameraEntity() instanceof LivingEntity living && living.isSleeping();
    }

    private static void applyHandProjection(Camera camera, float partialTick) {
        GameRenderer gameRenderer = Minecraft.getInstance().gameRenderer;
        AvelHandControlImpl hands = AvelRuntimeManager.get().hands();
        double vanillaFov = ((GameRendererAccessor) gameRenderer).avel$getFov(camera, partialTick, false);
        double fov = hands.current(AvelHandValue.FOV, (float) vanillaFov);
        float depthRange = Mth.clamp(hands.current(AvelHandValue.DEPTH_RANGE, HAND_DEPTH_RANGE), MIN_DEPTH_RANGE, 1.0f);
        Matrix4f handProjection = gameRenderer.getProjectionMatrix(fov).scaleLocal(1.0f, 1.0f, depthRange);
        gameRenderer.resetProjectionMatrix(handProjection);
    }

    private static PoseStack createViewBobbing(float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        GameRendererAccessor gameRenderer = (GameRendererAccessor) minecraft.gameRenderer;
        PoseStack viewBobbing = reset(VIEW_BOBBING);
        gameRenderer.avel$bobHurt(viewBobbing, partialTick);
        if (minecraft.options.bobView().get()) gameRenderer.avel$bobView(viewBobbing, partialTick);
        float handScale = Math.max(AvelRuntimeManager.get().hands().current(AvelHandValue.SCALE, 1.0f), MIN_SCALE);
        viewBobbing.scale(handScale, handScale, handScale);
        return viewBobbing;
    }

    private static PoseStack reset(PoseStack stack) {
        stack.last().pose().identity();
        stack.last().normal().identity();
        return stack;
    }

    private static void drawHandsWithItems(PoseStack armPose, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        int packedLight = minecraft.getEntityRenderDispatcher().getPackedLightCoords(player, partialTick);
        minecraft.gameRenderer.itemInHandRenderer.renderHandsWithItems(partialTick, armPose, HAND_BUFFERS, player, packedLight);
    }

    @SuppressWarnings("deprecation")
    private static boolean isTranslucentBlockItem(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && ItemBlockRenderTypes.getChunkRenderType(item.getBlock().defaultBlockState()) == RenderType.translucent();
    }

//#if MC >= 1.21.1
    private static PoseStack pushViewBobbing(PoseStack viewBobbing) {
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushMatrix();
        modelViewStack.set(viewBobbing.last().pose());
        RenderSystem.applyModelViewMatrix();
        return reset(ARM_POSE);
    }

    private static void popViewBobbing() {
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static Object2ObjectLinkedOpenHashMap<RenderType, ByteBufferBuilder> glintBuffers(RenderType... types) {
        Object2ObjectLinkedOpenHashMap<RenderType, ByteBufferBuilder> buffers = new Object2ObjectLinkedOpenHashMap<>();
        for (RenderType type : types) buffers.put(type, new ByteBufferBuilder(type.bufferSize()));
        return buffers;
    }
//#else
    //$$ private static PoseStack pushViewBobbing(PoseStack viewBobbing) {
        //$$ return viewBobbing;
    //$$ }
//$$
    //$$ private static void popViewBobbing() {
    //$$ }
//$$
    //$$ private static Object2ObjectLinkedOpenHashMap<RenderType, BufferBuilder> glintBuffers(RenderType... types) {
        //$$ Object2ObjectLinkedOpenHashMap<RenderType, BufferBuilder> buffers = new Object2ObjectLinkedOpenHashMap<>();
        //$$ for (RenderType type : types) buffers.put(type, new BufferBuilder(type.bufferSize()));
        //$$ return buffers;
    //$$ }
//#endif
}
//#endif

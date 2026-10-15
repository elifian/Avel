package dev.elifian.chaoslumen.common.world.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.elifian.chaoslumen.common.api.hand.LumenHandValue;
import dev.elifian.chaoslumen.common.mixin.render.client.pipeline.GameRendererAccessor;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenHandControlImpl;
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

public final class LumenHandRenderer {
    private static final float HAND_DEPTH_RANGE = 0.125f;
    private static final float MIN_DEPTH_RANGE = 0.001f;
    private static final float MIN_SCALE = 0.01f;
//#if MC >= 1.21.1
    private static final int HAND_BUFFER_BYTES = 1536;
    private static final MultiBufferSource.BufferSource HAND_BUFFERS = MultiBufferSource.immediateWithBuffers(
            glintBuffers(RenderType.armorEntityGlint(), RenderType.glint(), RenderType.glintTranslucent(),
                    RenderType.entityGlint(), RenderType.entityGlintDirect()),
            new ByteBufferBuilder(HAND_BUFFER_BYTES));
//#else
    //$$ private static final int HAND_BUFFER_BYTES = 256;
    //$$ private static final MultiBufferSource.BufferSource HAND_BUFFERS = MultiBufferSource.immediateWithBuffers(
            //$$ glintBuffers(RenderType.armorGlint(), RenderType.armorEntityGlint(), RenderType.glint(),
                    //$$ RenderType.glintDirect(), RenderType.glintTranslucent(), RenderType.entityGlint(),
                    //$$ RenderType.entityGlintDirect()),
            //$$ new BufferBuilder(HAND_BUFFER_BYTES));
//#endif
    private static final PoseStack VIEW_BOBBING = new PoseStack();
    private static final PoseStack ARM_POSE = new PoseStack();

    private static boolean isDrawingHands;
    private static boolean isDrawingTranslucentPass;

    private LumenHandRenderer() {
    }

    public static boolean isVisible() {
        Minecraft minecraft = Minecraft.getInstance();
        return isPlayerInGame(minecraft) && isHandRenderingEnabled(minecraft.gameRenderer)
                && isFirstPersonWithGui(minecraft) && !isCameraEntitySleeping(minecraft)
                && minecraft.gameMode.getPlayerMode() != GameType.SPECTATOR;
    }

    public static void render(boolean translucent, Camera camera, float partialTick) {
        Matrix4f savedProjection = RenderSystem.getProjectionMatrix();
        VertexSorting savedSorting = RenderSystem.getVertexSorting();
        applyHandProjection(camera, partialTick);
        PoseStack viewBobbing = createViewBobbing(partialTick);
//#if MC >= 1.21.1
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushMatrix();
        modelViewStack.set(viewBobbing.last().pose());
        RenderSystem.applyModelViewMatrix();
        PoseStack armPose = reset(ARM_POSE);
//#else
        //$$ PoseStack armPose = viewBobbing;
//#endif
        isDrawingHands = true;
        isDrawingTranslucentPass = translucent;
        try {
            drawHandsWithItems(armPose, partialTick);
        } finally {
            HAND_BUFFERS.endBatch();
            isDrawingHands = false;
            RenderSystem.setProjectionMatrix(savedProjection, savedSorting);
//#if MC >= 1.21.1
            modelViewStack.popMatrix();
            RenderSystem.applyModelViewMatrix();
//#endif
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
        return ((GameRendererAccessor) gameRenderer).chaoslumen$renderHand() && !gameRenderer.isPanoramicMode();
    }

    private static boolean isFirstPersonWithGui(Minecraft minecraft) {
        return minecraft.options.getCameraType().isFirstPerson() && !minecraft.options.hideGui;
    }

    private static boolean isCameraEntitySleeping(Minecraft minecraft) {
        return minecraft.getCameraEntity() instanceof LivingEntity living && living.isSleeping();
    }

    private static void applyHandProjection(Camera camera, float partialTick) {
        GameRenderer gameRenderer = Minecraft.getInstance().gameRenderer;
        LumenHandControlImpl hands = LumenRuntimeManager.get().hands();
        double vanillaFov = ((GameRendererAccessor) gameRenderer).chaoslumen$getFov(camera, partialTick, false);
        double fov = hands.current(LumenHandValue.FOV, (float) vanillaFov);
        float depthRange = Mth.clamp(hands.current(LumenHandValue.DEPTH_RANGE, HAND_DEPTH_RANGE), MIN_DEPTH_RANGE,
                1.0f);
        Matrix4f handProjection = gameRenderer.getProjectionMatrix(fov).scaleLocal(1.0f, 1.0f, depthRange);
        gameRenderer.resetProjectionMatrix(handProjection);
    }

    private static PoseStack createViewBobbing(float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        GameRendererAccessor gameRenderer = (GameRendererAccessor) minecraft.gameRenderer;
        PoseStack viewBobbing = reset(VIEW_BOBBING);
        gameRenderer.chaoslumen$bobHurt(viewBobbing, partialTick);
        if (minecraft.options.bobView().get()) {
            gameRenderer.chaoslumen$bobView(viewBobbing, partialTick);
        }
        float handScale = Math.max(LumenRuntimeManager.get().hands().current(LumenHandValue.SCALE, 1.0f), MIN_SCALE);
        viewBobbing.scale(handScale, handScale, handScale);
        return viewBobbing;
    }

    private static PoseStack reset(PoseStack stack) {
        stack.last().pose().identity();
        stack.last().normal().identity();
        return stack;
    }

//#if MC >= 1.21.1
    private static Object2ObjectLinkedOpenHashMap<RenderType, ByteBufferBuilder> glintBuffers(RenderType... types) {
        Object2ObjectLinkedOpenHashMap<RenderType, ByteBufferBuilder> buffers = new Object2ObjectLinkedOpenHashMap<>();
        for (RenderType type : types) {
            buffers.put(type, new ByteBufferBuilder(type.bufferSize()));
        }
        return buffers;
    }
//#else
    //$$ private static Object2ObjectLinkedOpenHashMap<RenderType, BufferBuilder> glintBuffers(RenderType... types) {
        //$$ Object2ObjectLinkedOpenHashMap<RenderType, BufferBuilder> buffers = new Object2ObjectLinkedOpenHashMap<>();
        //$$ for (RenderType type : types) {
            //$$ buffers.put(type, new BufferBuilder(type.bufferSize()));
        //$$ }
        //$$ return buffers;
    //$$ }
//#endif

    private static void drawHandsWithItems(PoseStack armPose, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        int packedLight = minecraft.getEntityRenderDispatcher().getPackedLightCoords(player, partialTick);
        minecraft.gameRenderer.itemInHandRenderer.renderHandsWithItems(partialTick, armPose, HAND_BUFFERS, player,
                packedLight);
    }

    @SuppressWarnings("deprecation")
    private static boolean isTranslucentBlockItem(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item
                && ItemBlockRenderTypes.getChunkRenderType(item.getBlock().defaultBlockState())
                == RenderType.translucent();
    }
}

package dev.elifian.chaoslumen.common.runtime.material.id;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.chaoslumen.common.api.material.LumenEmission;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenObjectEffectsImpl;
import dev.elifian.chaoslumen.common.runtime.material.LumenEntityMotion;
import dev.elifian.chaoslumen.common.runtime.material.LumenFrameMaterialUniforms;
import dev.elifian.chaoslumen.common.runtime.material.LumenMaterialRegistryImpl;
import dev.elifian.chaoslumen.common.runtime.material.LumenObjectDrawEffects;
import dev.elifian.chaoslumen.common.runtime.material.LumenTranslucentEntityDraws;
import dev.elifian.chaoslumen.common.runtime.pass.LumenPipelineRuntime;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameWriter;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.item.armortrim.TrimMaterial;
import net.minecraft.world.level.block.entity.BlockEntity;

import static dev.elifian.chaoslumen.common.runtime.material.id.LumenDrawIds.NO_ID;
import static dev.elifian.chaoslumen.common.runtime.material.id.LumenPackOnlyMaterialIds.isAssigned;

public final class LumenMaterialIds {
    private static final int BLOCK_ITEM_BLOCK_ENTITY_ID = 1;
    private static final String TRIM_ITEM_NAME_PREFIX = "minecraft:trim_";

    private static final LumenDrawIds NO_DRAW_IDS = new LumenDrawIds();
    private static final LumenDrawIds EMITTING_IDS = new LumenDrawIds();
    private static final LumenDrawIds QUEUED_IDS = new LumenDrawIds();
    private static final LumenDrawIds UPLOADED_IDS = new LumenDrawIds();
    private static final LumenDrawIds BOUND_IDS = new LumenDrawIds();
    private static final LumenDrawIds IDS_BEFORE_REPLAY = new LumenDrawIds();
    private static final LumenItemIdStack SAVED_ITEM_IDS = new LumenItemIdStack();
    private static final LumenEntityMotion ENTITY_MOTION = new LumenEntityMotion();
    private static final Reference2IntOpenHashMap<TrimMaterial> TRIM_ITEM_IDS = new Reference2IntOpenHashMap<>();

    private static MultiBufferSource.BufferSource queuedSource;
    private static int queuedDrawDepth;
    private static boolean isFlushingQueuedGeometry;
    private static int entityIdBeforeSpecialPart;
    private static LumenPackOnlyMaterialIds packOnlyIds = LumenPackOnlyMaterialIds.UNRESOLVED;
    private static int lastLevelIdentityHash;
    private static LumenEmission renderTypeEmission = LumenEmission.NONE;

    private LumenMaterialIds() {
    }

    public static void beginFrame(LumenFrameWriter frame, LumenMaterialRegistryImpl materials,
            boolean mainHandCarriesBrighterLight) {
        invalidateMaterialsOnLevelChange(materials);
        ENTITY_MOTION.beginFrame();
        packOnlyIds = LumenPackOnlyMaterialIds.resolve(materials);
        LumenRuntimeManager.get().objects().beginFrame();
        renderTypeEmission = LumenEmission.NONE;
        TRIM_ITEM_IDS.clear();
        resetDrawIdTracking();
        LumenTranslucentEntityDraws.beginFrame();
        LumenFrameMaterialUniforms.writeClearedDrawIds(frame);
        LumenFrameMaterialUniforms.writeEmissionPalette(frame, materials.blockEmissionPalette());
        LumenFrameMaterialUniforms.writeHeldItems(frame, materials, mainHandCarriesBrighterLight);
        LumenFrameMaterialUniforms.writeSelectedBlock(frame, materials);
    }

    public static void emit(MultiBufferSource.BufferSource source) {
        if (isFlushingQueuedGeometry) {
            return;
        }
        if (EMITTING_IDS.matches(QUEUED_IDS)) {
            queuedSource = source;
            return;
        }
        if (!RenderSystem.isOnRenderThread()) {
            return;
        }
        LumenPipelineRuntime pipeline = activePipeline();
        if (pipeline != null) {
            drawGeometryQueuedUnderPreviousIds(source);
        }
        QUEUED_IDS.copyFrom(EMITTING_IDS);
        queuedSource = source;
    }

    public static void beginBatch() {
        queuedDrawDepth++;
    }

    public static void endBatch() {
        if (queuedDrawDepth > 0) {
            queuedDrawDepth--;
        }
    }

    public static LumenDrawIds batchIds() {
        return queuedDrawDepth > 0 ? QUEUED_IDS : NO_DRAW_IDS;
    }

    public static void drawUnder(LumenDrawIds ids, Runnable draw) {
        IDS_BEFORE_REPLAY.copyFrom(QUEUED_IDS);
        QUEUED_IDS.copyFrom(ids);
        queuedDrawDepth++;
        try {
            draw.run();
        } finally {
            queuedDrawDepth--;
            QUEUED_IDS.copyFrom(IDS_BEFORE_REPLAY);
        }
    }

    public static void bind(LumenPipelineRuntime pipeline) {
        boolean isDrawingQueuedGeometry = queuedDrawDepth > 0;
        BOUND_IDS.copyFrom(isDrawingQueuedGeometry ? QUEUED_IDS : NO_DRAW_IDS);
        if (renderTypeEmission.isEmissive()) {
            BOUND_IDS.emission = renderTypeEmission;
        }
        uploadIfChanged(pipeline, BOUND_IDS);
    }

    public static void beginRenderType(RenderType renderType) {
        LumenMaterialRegistryImpl materials = materials();
        if (materials.hasRenderTypeEmissions() && LumenWorld.isActive()) {
            renderTypeEmission = materials.emission(renderType);
        }
    }

    public static void endRenderType() {
        renderTypeEmission = LumenEmission.NONE;
    }

    public static void resetAtPhaseBoundary() {
        EMITTING_IDS.clear();
        SAVED_ITEM_IDS.clear();
        entityIdBeforeSpecialPart = NO_ID;
        queuedDrawDepth = 0;
        LumenPipelineRuntime pipeline = activePipeline();
        if (pipeline != null) {
            uploadIfChanged(pipeline, NO_DRAW_IDS);
        }
    }

    public static void beginEntity(Entity rendered, float partialTick) {
        if (LumenWorld.isActive()) {
            ENTITY_MOTION.writeMotion(rendered, partialTick, EMITTING_IDS);
            EMITTING_IDS.entityId = entityId(rendered);
            EMITTING_IDS.emission = materials().emission(rendered.getType());
            EMITTING_IDS.objectEffects = objects().entityEffects(rendered.getUUID());
        }
    }

    public static void endEntity() {
        EMITTING_IDS.entityId = NO_ID;
        EMITTING_IDS.emission = LumenEmission.NONE;
        EMITTING_IDS.objectEffects = LumenObjectDrawEffects.NONE;
        EMITTING_IDS.clearMotion();
    }

    public static void beginShadow() {
        beginSpecialEntityPart(packOnlyIds.entityShadow());
    }

    public static void beginFlame() {
        beginSpecialEntityPart(packOnlyIds.entityFlame());
    }

    public static void beginNameTag() {
        beginSpecialEntityPart(packOnlyIds.nameTag());
    }

    public static void beginCrystalBeam() {
        beginSpecialEntityPart(packOnlyIds.endCrystalBeam());
    }

    public static void endSpecialEntity() {
        EMITTING_IDS.entityId = entityIdBeforeSpecialPart;
        entityIdBeforeSpecialPart = NO_ID;
    }

    public static void beginBlockEntity(BlockEntity rendered) {
        if (LumenWorld.isActive()) {
            EMITTING_IDS.blockEntityId = materials().blockStateId(rendered.getBlockState());
            EMITTING_IDS.emission = materials().emission(rendered.getBlockState().getBlock());
            EMITTING_IDS.objectEffects = rendered.getLevel() == null ? LumenObjectDrawEffects.NONE
                    : objects().blockEntityEffects(rendered.getLevel().dimension(), rendered.getBlockPos());
        }
    }

    public static void endBlockEntity() {
        EMITTING_IDS.blockEntityId = NO_ID;
        EMITTING_IDS.emission = LumenEmission.NONE;
        EMITTING_IDS.objectEffects = LumenObjectDrawEffects.NONE;
    }

    public static void beginItem(ItemStack stack) {
        SAVED_ITEM_IDS.push(EMITTING_IDS);
        if (!LumenWorld.isActive() || stack.isEmpty()) {
            return;
        }
        Item rendered = stack.getItem();
        EMITTING_IDS.emission = materials().emission(rendered);
        boolean isPlacedBlock = rendered instanceof BlockItem && !(rendered instanceof SolidBucketItem);
        if (isPlacedBlock) {
            EMITTING_IDS.blockEntityId = BLOCK_ITEM_BLOCK_ENTITY_ID;
            EMITTING_IDS.itemId = blockIdOrNone((BlockItem) rendered);
        } else {
            EMITTING_IDS.itemId = materials().itemId(rendered);
        }
    }

    public static void beginArmor(LivingEntity wearer, EquipmentSlot slot) {
        SAVED_ITEM_IDS.push(EMITTING_IDS);
        if (!LumenWorld.isActive()) {
            return;
        }
        if (wearer.getItemBySlot(slot).getItem() instanceof ArmorItem armor && armor.getEquipmentSlot() == slot) {
            EMITTING_IDS.itemId = materials().itemId(armor);
            EMITTING_IDS.emission = materials().emission(armor);
        }
    }

    public static void beginHorseArmor(ItemStack armor) {
        SAVED_ITEM_IDS.push(EMITTING_IDS);
        if (LumenWorld.isActive() && !armor.isEmpty()) {
            EMITTING_IDS.itemId = materials().itemId(armor.getItem());
            EMITTING_IDS.emission = materials().emission(armor.getItem());
        }
    }

    public static void beginElytra(LivingEntity wearer) {
        SAVED_ITEM_IDS.push(EMITTING_IDS);
        if (!LumenWorld.isActive()) {
            return;
        }
        boolean isWornWithCape = wearer instanceof AbstractClientPlayer player && showsCape(player);
        EMITTING_IDS.itemId = isWornWithCape ? packOnlyIds.elytraWithCape() : materials().itemId(Items.ELYTRA);
    }

    public static void beginCape() {
        SAVED_ITEM_IDS.push(EMITTING_IDS);
        if (LumenWorld.isActive()) {
            EMITTING_IDS.itemId = packOnlyIds.playerCape();
        }
    }

    public static void beginTrim(ArmorTrim trim) {
        SAVED_ITEM_IDS.push(EMITTING_IDS);
        if (LumenWorld.isActive()) {
            EMITTING_IDS.itemId = trimItemId(trim.material().value());
        }
    }

    public static void endItem() {
        SAVED_ITEM_IDS.popInto(EMITTING_IDS);
    }

    private static void invalidateMaterialsOnLevelChange(LumenMaterialRegistryImpl materials) {
        int levelIdentityHash = System.identityHashCode(Minecraft.getInstance().level);
        if (levelIdentityHash != lastLevelIdentityHash) {
            lastLevelIdentityHash = levelIdentityHash;
            materials.invalidate();
            ENTITY_MOTION.clear();
        }
    }

    private static void resetDrawIdTracking() {
        EMITTING_IDS.clear();
        QUEUED_IDS.clear();
        UPLOADED_IDS.clear();
        BOUND_IDS.clear();
        queuedSource = null;
        SAVED_ITEM_IDS.clear();
        queuedDrawDepth = 0;
    }

    private static LumenPipelineRuntime activePipeline() {
        if (LumenWorld.runtime() instanceof LumenPipelineRuntime pipeline && pipeline.isActive()) {
            return pipeline;
        }
        return null;
    }

    private static void drawGeometryQueuedUnderPreviousIds(MultiBufferSource.BufferSource source) {
        isFlushingQueuedGeometry = true;
        try {
            if (queuedSource != null && queuedSource != source) {
                queuedSource.endBatch();
            }
            source.endBatch();
        } finally {
            isFlushingQueuedGeometry = false;
        }
    }

    private static void uploadIfChanged(LumenPipelineRuntime pipeline, LumenDrawIds ids) {
        if (UPLOADED_IDS.matches(ids)) {
            return;
        }
        UPLOADED_IDS.copyFrom(ids);
        pipeline.writeMaterialIds(ids.entityId, ids.blockEntityId, ids.itemId);
        pipeline.writeDrawEmission(ids.emission);
        pipeline.writeObjectEffects(ids.objectEffects);
        pipeline.writeEntityMotion(ids.motionX, ids.motionY, ids.motionZ);
    }

    private static int entityId(Entity rendered) {
        if (isAssigned(packOnlyIds.convertingVillager()) && isConvertingZombieVillager(rendered)) {
            return packOnlyIds.convertingVillager();
        }
        if (isAssigned(packOnlyIds.currentPlayer()) && isCameraPlayer(rendered)) {
            return packOnlyIds.currentPlayer();
        }
        return materials().entityId(rendered.getType());
    }

    private static boolean isConvertingZombieVillager(Entity entity) {
        return entity instanceof ZombieVillager zombieVillager && zombieVillager.isConverting();
    }

    private static boolean isCameraPlayer(Entity entity) {
        return entity instanceof Player && entity == Minecraft.getInstance().getCameraEntity();
    }

    private static void beginSpecialEntityPart(int packId) {
        entityIdBeforeSpecialPart = EMITTING_IDS.entityId;
        if (LumenWorld.isActive() && isAssigned(packId)) {
            EMITTING_IDS.entityId = packId;
        }
    }

    private static LumenMaterialRegistryImpl materials() {
        return LumenRuntimeManager.get().materials();
    }

    private static LumenObjectEffectsImpl objects() {
        return LumenRuntimeManager.get().objects();
    }

    private static int blockIdOrNone(BlockItem blockItem) {
        return Math.max(NO_ID, materials().blockStateId(blockItem.getBlock().defaultBlockState()));
    }

    private static boolean showsCape(AbstractClientPlayer player) {
//#if MC >= 1.21.1
        return player.getSkin().capeTexture() != null && player.isModelPartShown(PlayerModelPart.CAPE);
//#else
        //$$ return player.isCapeLoaded() && player.getCloakTextureLocation() != null
                //$$ && player.isModelPartShown(PlayerModelPart.CAPE);
//#endif
    }

    private static int trimItemId(TrimMaterial material) {
        if (!TRIM_ITEM_IDS.containsKey(material)) {
            ResourceLocation trimItemName = ResourceLocation.tryParse(TRIM_ITEM_NAME_PREFIX + material.assetName());
            TRIM_ITEM_IDS.put(material, materials().specialItemId(trimItemName));
        }
        return TRIM_ITEM_IDS.getInt(material);
    }
}

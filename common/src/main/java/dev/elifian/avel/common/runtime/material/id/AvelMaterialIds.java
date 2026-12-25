package dev.elifian.avel.common.runtime.material.id;

import static dev.elifian.avel.common.runtime.material.id.AvelDrawIds.NO_ID;
import static dev.elifian.avel.common.runtime.material.id.AvelPackOnlyMaterialIds.isAssigned;

import dev.elifian.avel.common.api.material.AvelEmission;
import dev.elifian.avel.common.runtime.AvelGraphRuntime;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.control.scene.AvelObjectEffectsImpl;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.material.AvelEntityMotion;
import dev.elifian.avel.common.runtime.material.AvelFrameMaterialUniforms;
import dev.elifian.avel.common.runtime.material.AvelMaterialRegistryImpl;
import dev.elifian.avel.common.runtime.material.AvelObjectDrawEffects;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
//#if MC < 26.3
import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.avel.common.runtime.material.AvelTranslucentEntityDraws;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ArmorItem;
//#endif
//#if MC >= 26.3
//$$ import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
//$$ import java.util.ArrayList;
//$$ import java.util.List;
//$$ import net.minecraft.client.renderer.feature.submit.SubmitNode;
//$$ import net.minecraft.world.entity.monster.zombie.ZombieVillager;
//$$ import net.minecraft.world.item.equipment.trim.ArmorTrim;
//$$ import net.minecraft.world.item.equipment.trim.TrimMaterial;
//#else
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.item.armortrim.TrimMaterial;
//#endif

public final class AvelMaterialIds {
    private static final int BLOCK_ITEM_BLOCK_ENTITY_ID = 1;
    private static final String TRIM_ITEM_NAME_PREFIX = "minecraft:trim_";

    private static final AvelDrawIds NO_DRAW_IDS = new AvelDrawIds();
    private static final AvelDrawIds EMITTING_IDS = new AvelDrawIds();
    private static final AvelDrawIds QUEUED_IDS = new AvelDrawIds();
    private static final AvelDrawIds UPLOADED_IDS = new AvelDrawIds();
    private static final AvelDrawIds BOUND_IDS = new AvelDrawIds();
    private static final AvelDrawIds IDS_BEFORE_REPLAY = new AvelDrawIds();
    private static final AvelDrawIds RETAINED_IDS = new AvelDrawIds();
    private static final AvelItemIdStack SAVED_ITEM_IDS = new AvelItemIdStack();
    private static final AvelEntityMotion ENTITY_MOTION = new AvelEntityMotion();
    private static final Reference2IntOpenHashMap<TrimMaterial> TRIM_ITEM_IDS = new Reference2IntOpenHashMap<>();

    private static int queuedDrawDepth;
    private static BlockEntityDraw blockEntityDraw = BlockEntityDraw.NONE;
    private static int entityIdBeforeSpecialPart;
    private static AvelPackOnlyMaterialIds packOnlyIds = AvelPackOnlyMaterialIds.UNRESOLVED;
    private static int lastLevelIdentityHash;
    private static AvelEmission renderTypeEmission = AvelEmission.NONE;

    private AvelMaterialIds() {
    }

    public static void beginFrame(AvelFrameWriter frame, AvelMaterialRegistryImpl materials, boolean mainHandCarriesBrighterLight) {
        invalidateMaterialsOnLevelChange(materials);
        ENTITY_MOTION.beginFrame();
        packOnlyIds = AvelPackOnlyMaterialIds.resolve(materials);
        AvelRuntimeManager.get().objects().beginFrame();
        renderTypeEmission = AvelEmission.NONE;
        TRIM_ITEM_IDS.clear();
        resetDrawIdTracking();
        //#if MC < 26.3
        AvelTranslucentEntityDraws.beginFrame();
        //#endif
        AvelFrameMaterialUniforms.writeClearedDrawIds(frame);
        AvelFrameMaterialUniforms.writeEmissionPalette(frame, materials.blockEmissionPalette());
        AvelFrameMaterialUniforms.writeHeldItems(frame, materials, mainHandCarriesBrighterLight);
        AvelFrameMaterialUniforms.writeSelectedBlock(frame, materials);
    }

    public static void beginBatch() {
        queuedDrawDepth++;
    }

    public static void endBatch() {
        if (queuedDrawDepth > 0) queuedDrawDepth--;
    }

    public static AvelDrawIds batchIds() {
        return queuedDrawDepth > 0 ? QUEUED_IDS : NO_DRAW_IDS;
    }

    public static void drawUnder(AvelDrawIds ids, Runnable draw) {
        enterIds(ids);
        try {
            draw.run();
        } finally {
            exitIds();
        }
    }

    /**
     * Binds ChaosLib retained geometry showing block entities of the block under the ids the block's vanilla block entity
     * renderer draws with. One bind covers every instance, so the default state stands for all of them.
     */
    public static <T> T bindRetained(@Nullable Block blockEntityBlock, Supplier<T> bind) {
        if (blockEntityBlock == null) return bind.get();
        RETAINED_IDS.clear();
        RETAINED_IDS.blockEntityId = materials().blockStateId(blockEntityBlock.defaultBlockState());
        RETAINED_IDS.emission = materials().emission(blockEntityBlock);
        enterIds(RETAINED_IDS);
        try {
            return bind.get();
        } finally {
            exitIds();
        }
    }

    private static void enterIds(AvelDrawIds ids) {
        IDS_BEFORE_REPLAY.copyFrom(QUEUED_IDS);
        QUEUED_IDS.copyFrom(ids);
        queuedDrawDepth++;
    }

    private static void exitIds() {
        queuedDrawDepth--;
        QUEUED_IDS.copyFrom(IDS_BEFORE_REPLAY);
    }

    public static void bind(AvelGraphRuntime pipeline) {
        boolean isDrawingQueuedGeometry = queuedDrawDepth > 0;
        BOUND_IDS.copyFrom(isDrawingQueuedGeometry ? QUEUED_IDS : NO_DRAW_IDS);
        if (renderTypeEmission.isEmissive()) BOUND_IDS.emission = renderTypeEmission;
        uploadIfChanged(pipeline, BOUND_IDS);
    }

    public static void beginRenderType(RenderType renderType) {
        AvelMaterialRegistryImpl materials = materials();
        if (materials.hasRenderTypeEmissions() && AvelWorld.isActive()) {
            renderTypeEmission = materials.emission(renderType);
        }
    }

    public static void endRenderType() {
        renderTypeEmission = AvelEmission.NONE;
    }

    public static void resetAtPhaseBoundary() {
        EMITTING_IDS.clear();
        SAVED_ITEM_IDS.clear();
        entityIdBeforeSpecialPart = NO_ID;
        queuedDrawDepth = 0;
        blockEntityDraw = BlockEntityDraw.NONE;
        AvelGraphRuntime pipeline = activePipeline();
        if (pipeline != null) uploadIfChanged(pipeline, NO_DRAW_IDS);
    }

    private static void writeEntity(Entity rendered, float partialTick, AvelDrawIds ids) {
        if (AvelWorld.isActive()) {
            AvelGraphRuntime pipeline = activePipeline();
            if (pipeline != null && pipeline.isRenderingShadow()) ids.clearMotion();
            else ENTITY_MOTION.writeMotion(rendered, partialTick, ids);
            ids.entityId = entityId(rendered);
            ids.emission = materials().emission(rendered.getType());
            ids.objectEffects = objects().entityEffects(rendered.getUUID());
        }
    }

    public static void endEntity() {
        EMITTING_IDS.entityId = NO_ID;
        EMITTING_IDS.emission = AvelEmission.NONE;
        EMITTING_IDS.objectEffects = AvelObjectDrawEffects.NONE;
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

    private static void writeBlockEntity(BlockEntity rendered, AvelDrawIds ids) {
        if (AvelWorld.isActive()) {
            ids.blockEntityId = materials().blockStateId(rendered.getBlockState());
            ids.emission = materials().emission(rendered.getBlockState().getBlock());
            ids.objectEffects = rendered.getLevel() == null ? AvelObjectDrawEffects.NONE : objects().blockEntityEffects(rendered.getLevel().dimension(), rendered.getBlockPos());
        }
    }

    public static void endBlockEntity() {
        blockEntityDraw = BlockEntityDraw.NONE;
        EMITTING_IDS.blockEntityId = NO_ID;
        EMITTING_IDS.emission = AvelEmission.NONE;
        EMITTING_IDS.objectEffects = AvelObjectDrawEffects.NONE;
    }

    public static void beginItem(ItemStack stack) {
        beginItem(stack.isEmpty() ? null : stack.getItem());
    }

    public static void beginItem(Item rendered) {
        SAVED_ITEM_IDS.push(EMITTING_IDS);
        if (!AvelWorld.isActive() || rendered == null) return;
        EMITTING_IDS.emission = materials().emission(rendered);
        boolean isPlacedBlock = rendered instanceof BlockItem && !(rendered instanceof SolidBucketItem);
        if (isPlacedBlock) {
            EMITTING_IDS.blockEntityId = BLOCK_ITEM_BLOCK_ENTITY_ID;
            EMITTING_IDS.itemId = blockIdOrNone((BlockItem) rendered);
        } else {
            EMITTING_IDS.itemId = materials().itemId(rendered);
        }
    }

    public static void beginEquipment(ItemStack equipment) {
        SAVED_ITEM_IDS.push(EMITTING_IDS);
        if (AvelWorld.isActive() && !equipment.isEmpty()) {
            EMITTING_IDS.itemId = materials().itemId(equipment.getItem());
            EMITTING_IDS.emission = materials().emission(equipment.getItem());
        }
    }

    public static void beginElytra(boolean isWornWithCape) {
        SAVED_ITEM_IDS.push(EMITTING_IDS);
        if (AvelWorld.isActive()) {
            EMITTING_IDS.itemId = isWornWithCape ? packOnlyIds.elytraWithCape() : materials().itemId(Items.ELYTRA);
        }
    }

    public static void beginCape() {
        SAVED_ITEM_IDS.push(EMITTING_IDS);
        if (AvelWorld.isActive()) EMITTING_IDS.itemId = packOnlyIds.playerCape();
    }

    public static void beginTrim(ArmorTrim trim) {
        SAVED_ITEM_IDS.push(EMITTING_IDS);
        if (AvelWorld.isActive()) EMITTING_IDS.itemId = trimItemId(trim.material().value());
    }

    public static void endItem() {
        SAVED_ITEM_IDS.popInto(EMITTING_IDS);
    }

    private static void invalidateMaterialsOnLevelChange(AvelMaterialRegistryImpl materials) {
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
        resetSubmitTracking();
        SAVED_ITEM_IDS.clear();
        queuedDrawDepth = 0;
        blockEntityDraw = BlockEntityDraw.NONE;
    }

    private static AvelGraphRuntime activePipeline() {
        if (AvelWorld.runtime() instanceof AvelGraphRuntime pipeline && pipeline.isActive()) return pipeline;
        return null;
    }

    private static void uploadIfChanged(AvelGraphRuntime pipeline, AvelDrawIds ids) {
        if (UPLOADED_IDS.matches(ids)) return;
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
        if (isAssigned(packOnlyIds.currentPlayer()) && isCameraPlayer(rendered)) return packOnlyIds.currentPlayer();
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
        if (AvelWorld.isActive() && isAssigned(packId)) EMITTING_IDS.entityId = packId;
    }

    private static AvelMaterialRegistryImpl materials() {
        return AvelRuntimeManager.get().materials();
    }

    private static AvelObjectEffectsImpl objects() {
        return AvelRuntimeManager.get().objects();
    }

    private static int blockIdOrNone(BlockItem blockItem) {
        return Math.max(NO_ID, materials().blockStateId(blockItem.getBlock().defaultBlockState()));
    }

    private static int trimItemId(TrimMaterial material) {
        if (!TRIM_ITEM_IDS.containsKey(material)) {
            ResourceLocation trimItemName = ResourceLocation.tryParse(TRIM_ITEM_NAME_PREFIX + trimPaletteName(material));
            TRIM_ITEM_IDS.put(material, materials().specialItemId(trimItemName));
        }
        return TRIM_ITEM_IDS.getInt(material);
    }

    private enum BlockEntityDraw {
        NONE,
        STARTED,
        QUEUED
    }

    //#if MC >= 26.3
    //$$ private static final Reference2ObjectOpenHashMap<SubmitNode, AvelDrawIds> SUBMIT_IDS = new Reference2ObjectOpenHashMap<>();
    //$$ private static final List<AvelDrawIds> SUBMIT_ID_POOL = new ArrayList<>();
    //$$ private static int usedSubmitIds;
    //$$ private static AvelDrawIds lastSubmitIds = NO_DRAW_IDS;
    //$$ private static AvelDrawIds preparingIds = NO_DRAW_IDS;
//$$
    //$$ public static void extractEntity(Entity rendered, float partialTick, AvelDrawIds extracted) {
        //$$ extracted.clear();
        //$$ writeEntity(rendered, partialTick, extracted);
    //$$ }
//$$
    //$$ public static void beginEntity(AvelDrawIds extracted) {
        //$$ EMITTING_IDS.entityId = extracted.entityId;
        //$$ EMITTING_IDS.emission = extracted.emission;
        //$$ EMITTING_IDS.objectEffects = extracted.objectEffects;
        //$$ EMITTING_IDS.motionX = extracted.motionX;
        //$$ EMITTING_IDS.motionY = extracted.motionY;
        //$$ EMITTING_IDS.motionZ = extracted.motionZ;
    //$$ }
//$$
    //$$ public static void extractBlockEntity(BlockEntity rendered, AvelDrawIds extracted) {
        //$$ extracted.clear();
        //$$ writeBlockEntity(rendered, extracted);
    //$$ }
//$$
    //$$ public static void beginBlockEntity(AvelDrawIds extracted) {
        //$$ EMITTING_IDS.blockEntityId = extracted.blockEntityId;
        //$$ EMITTING_IDS.emission = extracted.emission;
        //$$ EMITTING_IDS.objectEffects = extracted.objectEffects;
    //$$ }
//$$
    //$$ private static AvelDrawIds nextSubmitIds() {
        //$$ if (usedSubmitIds == SUBMIT_ID_POOL.size()) SUBMIT_ID_POOL.add(new AvelDrawIds());
        //$$ AvelDrawIds ids = SUBMIT_ID_POOL.get(usedSubmitIds++);
        //$$ ids.copyFrom(EMITTING_IDS);
        //$$ return ids;
    //$$ }
//$$
    //$$ private static void resetSubmitTracking() {
        //$$ SUBMIT_IDS.clear();
        //$$ usedSubmitIds = 0;
        //$$ lastSubmitIds = NO_DRAW_IDS;
        //$$ preparingIds = NO_DRAW_IDS;
    //$$ }
//$$
    //$$ private static String trimPaletteName(TrimMaterial material) {
        //$$ String paletteName = material.paletteId().getPath();
        //$$ return paletteName.substring(paletteName.lastIndexOf('/') + 1);
    //$$ }
    //#else
    private static MultiBufferSource.BufferSource queuedSource;
    private static boolean isFlushingQueuedGeometry;

    public static void beginEntity(Entity rendered, float partialTick) {
        writeEntity(rendered, partialTick, EMITTING_IDS);
    }

    public static void beginBlockEntity(BlockEntity rendered) {
        blockEntityDraw = BlockEntityDraw.STARTED;
        writeBlockEntity(rendered, EMITTING_IDS);
    }

    private static void drawGeometryQueuedUnderPreviousIds(MultiBufferSource.BufferSource source) {
        isFlushingQueuedGeometry = true;
        try {
            if (queuedSource != null && queuedSource != source) queuedSource.endBatch();
            source.endBatch();
        } finally {
            isFlushingQueuedGeometry = false;
        }
    }

    private static void resetSubmitTracking() {
        queuedSource = null;
    }

    private static String trimPaletteName(TrimMaterial material) {
        return material.assetName();
    }
    //#endif

//#if MC < 26.3 && MC >= 1.21.1
    private static boolean showsCape(AbstractClientPlayer player) {
        return player.getSkin().capeTexture() != null && player.isModelPartShown(PlayerModelPart.CAPE);
    }
//#elseif MC < 26.3
    //$$ private static boolean showsCape(AbstractClientPlayer player) {
        //$$ return player.isCapeLoaded() && player.getCloakTextureLocation() != null && player.isModelPartShown(PlayerModelPart.CAPE);
    //$$ }
//#endif

    //#if MC < 26.3
    public static void emit(MultiBufferSource.BufferSource source) {
        if (isFlushingQueuedGeometry || source == Minecraft.getInstance().renderBuffers().crumblingBufferSource()) {
            return;
        }
        if (blockEntityDraw == BlockEntityDraw.QUEUED && source == queuedSource) return;
        if (EMITTING_IDS.matches(QUEUED_IDS)) {
            queueUnder(source);
            return;
        }
        if (!RenderSystem.isOnRenderThread()) return;
        AvelGraphRuntime pipeline = activePipeline();
        if (pipeline != null) drawGeometryQueuedUnderPreviousIds(source);
        QUEUED_IDS.copyFrom(EMITTING_IDS);
        queueUnder(source);
    }

    private static void queueUnder(MultiBufferSource.BufferSource source) {
        queuedSource = source;
        if (blockEntityDraw == BlockEntityDraw.STARTED) blockEntityDraw = BlockEntityDraw.QUEUED;
    }

    public static void beginArmor(LivingEntity wearer, EquipmentSlot slot) {
        SAVED_ITEM_IDS.push(EMITTING_IDS);
        if (!AvelWorld.isActive()) return;
        if (wearer.getItemBySlot(slot).getItem() instanceof ArmorItem armor && armor.getEquipmentSlot() == slot) {
            EMITTING_IDS.itemId = materials().itemId(armor);
            EMITTING_IDS.emission = materials().emission(armor);
        }
    }

    public static void beginElytra(LivingEntity wearer) {
        beginElytra(wearer instanceof AbstractClientPlayer player && showsCape(player));
    }
    //#else
    //$$ public static void recordSubmit(SubmitNode submit) {
        //$$ if (EMITTING_IDS.matches(NO_DRAW_IDS)) return;
        //$$ if (!lastSubmitIds.matches(EMITTING_IDS)) lastSubmitIds = nextSubmitIds();
        //$$ SUBMIT_IDS.put(submit, lastSubmitIds);
    //$$ }
//$$
    //$$ public static void prepareSubmit(SubmitNode submit) {
        //$$ preparingIds = SUBMIT_IDS.isEmpty() ? NO_DRAW_IDS : SUBMIT_IDS.getOrDefault(submit, NO_DRAW_IDS);
    //$$ }
//$$
    //$$ public static void endPrepare() {
        //$$ preparingIds = NO_DRAW_IDS;
    //$$ }
//$$
    //$$ public static AvelDrawIds preparingIds() {
        //$$ return preparingIds;
    //$$ }
//$$
    //$$ public static void beginQueuedDraw(AvelDrawIds ids, RenderType renderType) {
        //$$ QUEUED_IDS.copyFrom(ids);
        //$$ queuedDrawDepth++;
        //$$ beginRenderType(renderType);
    //$$ }
//$$
    //$$ public static void endQueuedDraw() {
        //$$ queuedDrawDepth--;
        //$$ endRenderType();
    //$$ }
    //#endif
}

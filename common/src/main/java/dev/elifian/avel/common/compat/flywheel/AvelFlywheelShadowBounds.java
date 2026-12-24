//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.compat.flywheel;

import dev.elifian.avel.common.api.pass.AvelPhaseRenderer;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.engine_room.flywheel.api.visualization.VisualManager;
import dev.engine_room.flywheel.api.visualization.VisualizationManager;
import dev.engine_room.flywheel.impl.visualization.VisualManagerImpl;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class AvelFlywheelShadowBounds {
    private static final double INSTANCE_REACH = 2.0;
    private static final double MOTION_MARGIN = 2.0;

    private AvelFlywheelShadowBounds() {
    }

    static void collect(AvelPhaseRenderer.ShadowBoxes boxes) {
        int cullRange = AvelRuntimeManager.get().setting(AvelConfig.SHADOW_BLOCK_ENTITY_DISTANCE);
        if (cullRange == 0) return;
        ClientLevel level = Minecraft.getInstance().level;
        VisualizationManager manager = level == null ? null : VisualizationManager.get(level);
        if (manager == null || manager.effects().visualCount() != 0) {
            boxes.markUnbounded();
            return;
        }
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        collectOwners(manager.blockEntities(), boxes, camera, cullRange);
        collectOwners(manager.entities(), boxes, camera, cullRange);
    }

    private static void collectOwners(VisualManager<?> visuals, AvelPhaseRenderer.ShadowBoxes boxes, Vec3 camera, int cullRange) {
        if (!(visuals instanceof VisualManagerImpl<?, ?> manager) || !(manager.getStorage() instanceof AvelFlywheelVisualOwners storage)) {
            boxes.markUnbounded();
            return;
        }
        if (storage.avel$consumeRemoval() || storage.avel$owners().size() != visuals.visualCount()) {
            boxes.markUnbounded();
            return;
        }
        for (Object owner : storage.avel$owners()) {
            if (owner instanceof BlockEntity blockEntity) collectBlockEntity(blockEntity, boxes, camera, cullRange);
            else if (owner instanceof Entity entity) collectEntity(entity, boxes);
            else boxes.markUnbounded();
        }
    }

    private static void collectBlockEntity(BlockEntity blockEntity, AvelPhaseRenderer.ShadowBoxes boxes, Vec3 camera, int cullRange) {
        BlockPos pos = blockEntity.getBlockPos();
        double reach = cullRange + INSTANCE_REACH;
        if (Math.abs(pos.getX() + 0.5 - camera.x) > reach || Math.abs(pos.getY() + 0.5 - camera.y) > reach || Math.abs(pos.getZ() + 0.5 - camera.z) > reach) {
            return;
        }
        double margin = INSTANCE_REACH + MOTION_MARGIN;
        boxes.addBox(pos.getX() - margin, pos.getY() - margin, pos.getZ() - margin, pos.getX() + 1 + margin, pos.getY() + 1 + margin, pos.getZ() + 1 + margin);
    }

    private static void collectEntity(Entity entity, AvelPhaseRenderer.ShadowBoxes boxes) {
        AABB box = entity.getBoundingBoxForCulling();
        boxes.addBox(box, MOTION_MARGIN);
        boxes.addBox(box.move(entity.xOld - entity.getX(), entity.yOld - entity.getY(), entity.zOld - entity.getZ()), MOTION_MARGIN);
    }
}

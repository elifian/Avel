package dev.elifian.avel.common.runtime.uniform.view;

import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.chunk.AvelChunkDrawTransform;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public final class AvelShadowReuse {
    private static final long BLOCK_CHANGE_SETTLE_NANOS = 500_000_000L;

    private static long lastBlockChangeNanos;
    private static boolean hasBlockChange;

    private final boolean isAllowed;
    private int reusedFrames;

    public AvelShadowReuse(boolean isAllowed) {
        this.isAllowed = isAllowed;
    }

    public static void onBlockChanged() {
        lastBlockChangeNanos = System.nanoTime();
        hasBlockChange = true;
    }

    boolean keeps(ClientLevel level, boolean isSameView) {
        boolean keeps = isSameView && this.isAllowed && isEnabled() && !areBlocksSettling()
                && !AvelChunkDrawTransform.hasMovingGeometry() && !hasMovingEntity(level);
        this.reusedFrames = keeps ? this.reusedFrames + 1 : 0;
        return keeps;
    }

    private boolean isEnabled() {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        return manager.setting(AvelConfig.SHADOW_REUSE)
                && this.reusedFrames < manager.setting(AvelConfig.SHADOW_REUSE_FRAMES);
    }

    private static boolean areBlocksSettling() {
        if (hasBlockChange && System.nanoTime() - lastBlockChangeNanos > BLOCK_CHANGE_SETTLE_NANOS) {
            hasBlockChange = false;
        }
        return hasBlockChange;
    }

    private static boolean hasMovingEntity(ClientLevel level) {
        if (level == null) {
            return false;
        }
        for (Entity entity : level.entitiesForRendering()) {
            if (isMoving(entity)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isMoving(Entity entity) {
        if (entity.getX() != entity.xOld || entity.getY() != entity.yOld || entity.getZ() != entity.zOld
                || entity.getYRot() != entity.yRotO || entity.getXRot() != entity.xRotO) {
            return true;
        }
        return entity instanceof LivingEntity living && (living.yBodyRot != living.yBodyRotO
                || living.yHeadRot != living.yHeadRotO || living.walkAnimation.isMoving() || living.swinging
                || living.hurtTime > 0 || living.deathTime > 0);
    }
}

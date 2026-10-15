package dev.elifian.chaoslumen.common.runtime.uniform.view;

import dev.elifian.chaoslumen.common.config.LumenConfig;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.chunk.LumenChunkDrawTransform;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public final class LumenShadowReuse {
    private static final long BLOCK_CHANGE_SETTLE_NANOS = 500_000_000L;

    private static long lastBlockChangeNanos;
    private static boolean hasBlockChange;

    private final boolean isAllowed;
    private int reusedFrames;

    public LumenShadowReuse(boolean isAllowed) {
        this.isAllowed = isAllowed;
    }

    public static void onBlockChanged() {
        lastBlockChangeNanos = System.nanoTime();
        hasBlockChange = true;
    }

    boolean keeps(ClientLevel level, boolean isSameView) {
        boolean keeps = isSameView && this.isAllowed && isEnabled() && !areBlocksSettling()
                && !LumenChunkDrawTransform.hasMovingGeometry() && !hasMovingEntity(level);
        this.reusedFrames = keeps ? this.reusedFrames + 1 : 0;
        return keeps;
    }

    private boolean isEnabled() {
        LumenRuntimeManager manager = LumenRuntimeManager.get();
        return manager.setting(LumenConfig.SHADOW_REUSE)
                && this.reusedFrames < manager.setting(LumenConfig.SHADOW_REUSE_FRAMES);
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

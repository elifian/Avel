//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.compat.sodium;

import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class AvelFarLeaves {
    private static final int HYSTERESIS = 8;
    private static final int RENDER_DISTANCE_MARGIN = 2;
    private static final int MAX_REBUILDS_PER_UPDATE = 48;
    private static final double RECHECK_DISTANCE = 4.0;
    private static final Map<Long, Boolean> SECTIONS = new ConcurrentHashMap<>();
    private static volatile boolean enabled;
    private static volatile int limit;
    private static volatile double cameraX;
    private static volatile double cameraY;
    private static volatile double cameraZ;
    private static volatile int epoch;
    private static ClientLevel trackedLevel;
    private static boolean appliedEnabled;
    private static int appliedLimit;
    private static boolean hasPendingRebuilds;
    private static double checkedX = Double.NaN;
    private static double checkedY;
    private static double checkedZ;

    private AvelFarLeaves() {
    }

    public static final class Section {
        private long key = Long.MIN_VALUE;
        private int epoch = -1;
        private boolean far;
        private final BlockPos.MutableBlockPos neighbour = new BlockPos.MutableBlockPos();
    }

    public static RenderType renderType(Section section, BlockState state, BlockPos pos, RenderType original) {
        if (!enabled || !(state.getBlock() instanceof LeavesBlock)) return original;
        if (original != RenderType.cutoutMipped() && original != RenderType.cutout()) return original;
        return isFar(section, pos) ? RenderType.solid() : original;
    }

    public static boolean hidesFace(Section section, BlockState state, BlockAndTintGetter level, BlockPos pos, Direction face) {
        if (!enabled || !(state.getBlock() instanceof LeavesBlock) || !isFar(section, pos)) return false;
        return level.getBlockState(section.neighbour.setWithOffset(pos, face)).getBlock() instanceof LeavesBlock;
    }

    public static void forgetLevel() {
        track(null);
    }

    private static void track(ClientLevel level) {
        trackedLevel = level;
        SECTIONS.clear();
        epoch++;
    }

    public static void update(Vec3 camera) {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        boolean wanted = manager.setting(AvelConfig.FAR_OPAQUE_LEAVES);
        int distance = manager.setting(AvelConfig.FAR_LEAVES_DISTANCE);
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level != trackedLevel) track(level);
        if (level == null || (!wanted && SECTIONS.isEmpty())) {
            enabled = false;
            appliedEnabled = false;
            return;
        }
        cameraX = camera.x;
        cameraY = camera.y;
        cameraZ = camera.z;
        double dx = camera.x - checkedX;
        double dy = camera.y - checkedY;
        double dz = camera.z - checkedZ;
        boolean configChanged = wanted != appliedEnabled || distance != appliedLimit;
        if (!configChanged && !hasPendingRebuilds && !(dx * dx + dy * dy + dz * dz >= RECHECK_DISTANCE * RECHECK_DISTANCE)) {
            return;
        }
        checkedX = camera.x;
        checkedY = camera.y;
        checkedZ = camera.z;
        appliedEnabled = wanted;
        appliedLimit = distance;
        limit = distance;
        enabled = wanted;
        epoch++;
        rebuildCrossedSections(minecraft, wanted, distance, configChanged);
    }

    private static void rebuildCrossedSections(Minecraft minecraft, boolean wanted, int distance, boolean strict) {
        SodiumWorldRenderer renderer = SodiumWorldRenderer.instanceNullable();
        double keep = (minecraft.options.getEffectiveRenderDistance() + RENDER_DISTANCE_MARGIN) * 16.0;
        int rebuilds = 0;
        hasPendingRebuilds = false;
        Iterator<Map.Entry<Long, Boolean>> iterator = SECTIONS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Long, Boolean> entry = iterator.next();
            long key = entry.getKey();
            int x = SectionPos.x(key);
            int y = SectionPos.y(key);
            int z = SectionPos.z(key);
            double sectionDistance = Math.sqrt(distanceSquared(x, y, z));
            boolean isFar = entry.getValue();
            if (sectionDistance > keep || (!wanted && !isFar)) {
                iterator.remove();
                continue;
            }
            boolean wantsFar = wanted && wantsFar(isFar, sectionDistance, distance, strict);
            if (wantsFar == isFar || renderer == null) continue;
            if (rebuilds >= MAX_REBUILDS_PER_UPDATE) {
                hasPendingRebuilds = true;
                continue;
            }
            entry.setValue(wantsFar);
            renderer.scheduleRebuildForChunk(x, y, z, false);
            rebuilds++;
        }
    }

    private static boolean wantsFar(boolean isFar, double sectionDistance, int distance, boolean strict) {
        if (strict) return sectionDistance > distance;
        return isFar ? sectionDistance >= distance - HYSTERESIS : sectionDistance > distance + HYSTERESIS;
    }

    private static boolean isFar(Section section, BlockPos pos) {
        int x = pos.getX() >> 4;
        int y = pos.getY() >> 4;
        int z = pos.getZ() >> 4;
        long key = SectionPos.asLong(x, y, z);
        int currentEpoch = epoch;
        if (key == section.key && currentEpoch == section.epoch) return section.far;
        Boolean known = SECTIONS.get(key);
        double sectionDistance = Math.sqrt(distanceSquared(x, y, z));
        section.far = known == null ? sectionDistance > limit : wantsFar(known, sectionDistance, limit, false);
        section.key = key;
        section.epoch = currentEpoch;
        SECTIONS.put(key, section.far);
        return section.far;
    }

    private static double distanceSquared(int sectionX, int sectionY, int sectionZ) {
        double dx = (sectionX << 4) + 8 - cameraX;
        double dy = (sectionY << 4) + 8 - cameraY;
        double dz = (sectionZ << 4) + 8 - cameraZ;
        return dx * dx + dy * dy + dz * dz;
    }
}

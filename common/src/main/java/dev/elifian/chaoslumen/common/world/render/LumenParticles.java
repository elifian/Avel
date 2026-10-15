package dev.elifian.chaoslumen.common.world.render;

import dev.elifian.chaoslumen.common.api.particle.LumenParticleFlags;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenParticleOrdering;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class LumenParticles {
    private static final List<Particle> SORTED_PARTICLES = new ArrayList<>();
    private static final ArrayDeque<Particle> SORTED_QUEUE = new ArrayDeque<>();
    private static final Comparator<Particle> FARTHEST_FIRST =
            Comparator.comparingDouble(LumenParticles::cameraDistanceSquared).reversed();
    private static final double HALF = 0.5;
    private static Selection selection = Selection.CALLERS_CHOICE;
    private static boolean didLoaderDrawSolidParticles;
    private static ParticleRenderType drawingRenderType;
    private static Vec3 sortingCamera = Vec3.ZERO;

    private LumenParticles() {
    }

    public static void beginFrame() {
        selection = Selection.CALLERS_CHOICE;
        didLoaderDrawSolidParticles = false;
        drawingRenderType = null;
    }

    public static void onLoaderSolidParticlesSection() {
        LumenParticleOrdering ordering = LumenWorld.runtime().particleOrdering();
        if (ordering == null) {
            return;
        }
        didLoaderDrawSolidParticles = true;
        selection = switch (ordering) {
            case BEFORE -> Selection.ALL;
            case MIXED -> Selection.CALLERS_CHOICE;
            case AFTER -> Selection.NONE;
        };
    }

    public static boolean selectParticlesBeforeDeferred() {
        LumenParticleOrdering ordering = LumenWorld.runtime().particleOrdering();
        if (ordering == null || ordering == LumenParticleOrdering.AFTER || didLoaderDrawSolidParticles) {
            return false;
        }
        selection = ordering == LumenParticleOrdering.BEFORE ? Selection.ALL : Selection.OPAQUE;
        return true;
    }

    public static void onParticlesSection() {
        LumenParticleOrdering ordering = LumenWorld.runtime().particleOrdering();
        boolean didLoaderDrawSolid = didLoaderDrawSolidParticles;
        didLoaderDrawSolidParticles = false;
        if (ordering == null) {
            return;
        }
        selection = switch (ordering) {
            case BEFORE -> Selection.NONE;
            case MIXED -> didLoaderDrawSolid ? Selection.CALLERS_CHOICE : Selection.TRANSLUCENT;
            case AFTER -> didLoaderDrawSolid ? Selection.ALL : Selection.CALLERS_CHOICE;
        };
    }

    public static boolean shouldDrawQueue(Object queueKey) {
        return !(queueKey instanceof ParticleRenderType type) || shouldDraw(type, true);
    }

    public static boolean shouldDrawType(Object type, boolean callersChoice) {
        return type instanceof ParticleRenderType renderType ? shouldDraw(renderType, callersChoice) : callersChoice;
    }

    public static Object beginQueue(Object queueKey, Object queue) {
        if (!(queueKey instanceof ParticleRenderType renderType)) {
            return queue;
        }
        drawingRenderType = renderType;
        if (queue instanceof Iterable<?> particles && flagsOf(renderType).isTranslucentSorted()) {
            return sortedBackToFront(particles);
        }
        return queue;
    }

    public static ParticleRenderType drawingRenderType() {
        return drawingRenderType;
    }

    public static LumenParticleFlags drawingFlags() {
        return drawingRenderType == null ? LumenParticleFlags.NONE : flagsOf(drawingRenderType);
    }

    public static void endRenderCall() {
        selection = Selection.CALLERS_CHOICE;
        drawingRenderType = null;
        SORTED_QUEUE.clear();
    }

    private static LumenParticleFlags flagsOf(ParticleRenderType renderType) {
        return LumenRuntimeManager.get().particles().flags(renderType);
    }

    private static ArrayDeque<Particle> sortedBackToFront(Iterable<?> queue) {
        List<Particle> particles = SORTED_PARTICLES;
        particles.clear();
        for (Object particle : queue) {
            particles.add((Particle) particle);
        }
        sortingCamera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        particles.sort(FARTHEST_FIRST);
        SORTED_QUEUE.clear();
        SORTED_QUEUE.addAll(particles);
        particles.clear();
        return SORTED_QUEUE;
    }

    private static double cameraDistanceSquared(Particle particle) {
        AABB bounds = particle.getBoundingBox();
        double x = (bounds.minX + bounds.maxX) * HALF - sortingCamera.x;
        double y = (bounds.minY + bounds.maxY) * HALF - sortingCamera.y;
        double z = (bounds.minZ + bounds.maxZ) * HALF - sortingCamera.z;
        return x * x + y * y + z * z;
    }

    private static boolean shouldDraw(ParticleRenderType type, boolean callersChoice) {
        return switch (selection) {
            case CALLERS_CHOICE -> callersChoice;
            case ALL -> true;
            case NONE -> false;
            case OPAQUE -> isOpaque(type);
            case TRANSLUCENT -> !isOpaque(type);
        };
    }

    private static boolean isOpaque(ParticleRenderType type) {
        if (flagsOf(type).isTranslucentSorted()) {
            return false;
        }
        return type == ParticleRenderType.PARTICLE_SHEET_OPAQUE || type == ParticleRenderType.PARTICLE_SHEET_LIT
                || type == ParticleRenderType.CUSTOM || type == ParticleRenderType.NO_RENDER;
    }

    private enum Selection {
        CALLERS_CHOICE,
        ALL,
        OPAQUE,
        TRANSLUCENT,
        NONE
    }
}

package dev.elifian.avel.common.world;

import dev.elifian.avel.common.runtime.host.AvelWorld;
import org.joml.Matrix4f;
//#if MC < 1.21.1
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import org.joml.Matrix3f;
//#endif

public final class AvelViewEffects {
    private static final Matrix4f PURE_PROJECTION = new Matrix4f();
    private static final Matrix4f VIEW_EFFECTS = new Matrix4f();

    private static boolean isMovingViewEffectsIntoModelView;

    private AvelViewEffects() {
    }

    public static Matrix4f composeViewEffectsOnIdentity(Matrix4f projection) {
        isMovingViewEffectsIntoModelView = AvelWorld.isInstalled();
        if (!isMovingViewEffectsIntoModelView) return projection;
        PURE_PROJECTION.set(projection);
        return projection.identity();
    }

    public static void restorePureProjection(Matrix4f projectionHoldingViewEffects) {
        if (isMovingViewEffectsIntoModelView) {
            VIEW_EFFECTS.set(projectionHoldingViewEffects);
            projectionHoldingViewEffects.set(PURE_PROJECTION);
        }
    }

//#if MC >= 1.21.1
    public static Matrix4f prependViewEffects(Matrix4f cameraRotation) {
        if (isMovingViewEffectsIntoModelView) {
            isMovingViewEffectsIntoModelView = false;
            cameraRotation.mulLocal(VIEW_EFFECTS);
        }
        return cameraRotation;
    }
//#else
    //$$ public static void prependViewEffects(PoseStack levelPoseStack) {
        //$$ if (isMovingViewEffectsIntoModelView) {
            //$$ isMovingViewEffectsIntoModelView = false;
            //$$ PoseStack.Pose pose = levelPoseStack.last();
            //$$ pose.pose().mul(VIEW_EFFECTS);
            //$$ pose.normal().mul(VIEW_EFFECTS.normal(new Matrix3f()));
        //$$ }
    //$$ }
//#endif
}

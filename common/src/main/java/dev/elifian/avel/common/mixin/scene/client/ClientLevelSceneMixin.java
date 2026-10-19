//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.scene.client;

import dev.elifian.avel.common.world.hook.AvelSceneHooks;
import dev.elifian.chaoslib.common.api.tick.ChaosTicks;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.LevelTimeAccess;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientLevel.class)
public abstract class ClientLevelSceneMixin implements LevelTimeAccess {
    @Unique
    private Vec3 avel$skyColor;
    @Unique
    private double avel$skyColorX;
    @Unique
    private double avel$skyColorY;
    @Unique
    private double avel$skyColorZ;
    @Unique
    private float avel$skyColorPartialTick;
    @Unique
    private long avel$skyColorGameTime;

    @Override
    public float getTimeOfDay(float partialTick) {
        return AvelSceneHooks.celestialAngle(this.dimensionType(), this.dayTime());
    }

    @Override
    public int getMoonPhase() {
        return AvelSceneHooks.moonPhase(this.dimensionType(), this.dayTime());
    }

    @Inject(method = "getSkyColor", at = @At("HEAD"), cancellable = true)
    private void avel$reuseSkyColorOfSameState(Vec3 position, float partialTick, CallbackInfoReturnable<Vec3> cir) {
        if (this.avel$skyColor != null && this.avel$isSameSkyColorState(position, partialTick)) {
            cir.setReturnValue(AvelSceneHooks.skyColor(this.avel$skyColor));
        }
    }

    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void avel$overrideSkyColor(Vec3 position, float partialTick, CallbackInfoReturnable<Vec3> cir) {
        this.avel$rememberSkyColorState(position, partialTick, cir.getReturnValue());
        cir.setReturnValue(AvelSceneHooks.skyColor(cir.getReturnValue()));
    }

    @Unique
    private boolean avel$isSameSkyColorState(Vec3 position, float partialTick) {
        return position.x == this.avel$skyColorX && position.y == this.avel$skyColorY
                && position.z == this.avel$skyColorZ && partialTick == this.avel$skyColorPartialTick
                && this.avel$gameTime() == this.avel$skyColorGameTime;
    }

    @Unique
    private void avel$rememberSkyColorState(Vec3 position, float partialTick, Vec3 skyColor) {
        this.avel$skyColorX = position.x;
        this.avel$skyColorY = position.y;
        this.avel$skyColorZ = position.z;
        this.avel$skyColorPartialTick = partialTick;
        this.avel$skyColorGameTime = this.avel$gameTime();
        this.avel$skyColor = skyColor;
    }

    @Unique
    private long avel$gameTime() {
        return ChaosTicks.client();
    }

    @Inject(method = "getCloudColor", at = @At("RETURN"), cancellable = true)
    private void avel$overrideCloudColor(float partialTick, CallbackInfoReturnable<Vec3> cir) {
        cir.setReturnValue(AvelSceneHooks.cloudColor(cir.getReturnValue()));
    }

    @Inject(method = "getStarBrightness", at = @At("RETURN"), cancellable = true)
    private void avel$overrideStarBrightness(float partialTick, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(AvelSceneHooks.starBrightness(cir.getReturnValueF()));
    }
}

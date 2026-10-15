package dev.elifian.chaoslumen.common.mixin.scene.client;

import dev.elifian.chaoslib.common.api.tick.ChaosTicks;
import dev.elifian.chaoslumen.common.world.hook.LumenSceneHooks;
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
    private Vec3 chaoslumen$skyColor;
    @Unique
    private double chaoslumen$skyColorX;
    @Unique
    private double chaoslumen$skyColorY;
    @Unique
    private double chaoslumen$skyColorZ;
    @Unique
    private float chaoslumen$skyColorPartialTick;
    @Unique
    private long chaoslumen$skyColorGameTime;

    @Override
    public float getTimeOfDay(float partialTick) {
        return LumenSceneHooks.celestialAngle(this.dimensionType(), this.dayTime());
    }

    @Override
    public int getMoonPhase() {
        return LumenSceneHooks.moonPhase(this.dimensionType(), this.dayTime());
    }

    @Inject(method = "getSkyColor", at = @At("HEAD"), cancellable = true)
    private void chaoslumen$reuseSkyColorOfSameState(Vec3 position, float partialTick,
            CallbackInfoReturnable<Vec3> cir) {
        if (this.chaoslumen$skyColor != null && this.chaoslumen$isSameSkyColorState(position, partialTick)) {
            cir.setReturnValue(LumenSceneHooks.skyColor(this.chaoslumen$skyColor));
        }
    }

    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void chaoslumen$overrideSkyColor(Vec3 position, float partialTick, CallbackInfoReturnable<Vec3> cir) {
        this.chaoslumen$rememberSkyColorState(position, partialTick, cir.getReturnValue());
        cir.setReturnValue(LumenSceneHooks.skyColor(cir.getReturnValue()));
    }

    @Unique
    private boolean chaoslumen$isSameSkyColorState(Vec3 position, float partialTick) {
        return position.x == this.chaoslumen$skyColorX && position.y == this.chaoslumen$skyColorY
                && position.z == this.chaoslumen$skyColorZ && partialTick == this.chaoslumen$skyColorPartialTick
                && this.chaoslumen$gameTime() == this.chaoslumen$skyColorGameTime;
    }

    @Unique
    private void chaoslumen$rememberSkyColorState(Vec3 position, float partialTick, Vec3 skyColor) {
        this.chaoslumen$skyColorX = position.x;
        this.chaoslumen$skyColorY = position.y;
        this.chaoslumen$skyColorZ = position.z;
        this.chaoslumen$skyColorPartialTick = partialTick;
        this.chaoslumen$skyColorGameTime = this.chaoslumen$gameTime();
        this.chaoslumen$skyColor = skyColor;
    }

    @Unique
    private long chaoslumen$gameTime() {
        return ChaosTicks.client();
    }

    @Inject(method = "getCloudColor", at = @At("RETURN"), cancellable = true)
    private void chaoslumen$overrideCloudColor(float partialTick, CallbackInfoReturnable<Vec3> cir) {
        cir.setReturnValue(LumenSceneHooks.cloudColor(cir.getReturnValue()));
    }

    @Inject(method = "getStarBrightness", at = @At("RETURN"), cancellable = true)
    private void chaoslumen$overrideStarBrightness(float partialTick, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(LumenSceneHooks.starBrightness(cir.getReturnValueF()));
    }
}

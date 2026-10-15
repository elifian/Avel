package dev.elifian.chaoslumen.common.mixin.render.client.pipeline;

import com.llamalad7.mixinextras.injector.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.world.hook.LumenSkyHooks;
import dev.elifian.chaoslumen.common.world.render.LumenWeatherColumns;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class LevelRendererWeatherMixin {
    private static final String RENDER_SNOW_AND_RAIN = "renderSnowAndRain";

    @Shadow
    private int ticks;

    @Inject(method = RENDER_SNOW_AND_RAIN, at = @At("HEAD"))
    private void chaoslumen$beginWeatherColumns(LightTexture lightTexture, float partialTick, double cameraX,
            double cameraY, double cameraZ, CallbackInfo ci) {
        LumenWeatherColumns.beginFrame(Minecraft.getInstance().level, this.ticks, cameraX, cameraZ);
    }

    @Inject(method = "blockChanged", at = @At("HEAD"))
    private void chaoslumen$forgetWeatherColumnsAtBlock(BlockGetter level, BlockPos position, BlockState oldState,
            BlockState newState, int flags, CallbackInfo ci) {
        LumenWeatherColumns.onBlockChanged(position);
    }

    @Inject(method = "setSectionDirty(III)V", at = @At("HEAD"))
    private void chaoslumen$forgetWeatherColumnsAroundSection(int sectionX, int sectionY, int sectionZ,
            CallbackInfo ci) {
        LumenWeatherColumns.onSectionOrNeighborsChanged(sectionX, sectionZ);
    }

    @Inject(method = "setSectionDirtyWithNeighbors", at = @At("HEAD"))
    private void chaoslumen$forgetWeatherColumnsAroundSections(int sectionX, int sectionY, int sectionZ,
            CallbackInfo ci) {
        LumenWeatherColumns.onSectionOrNeighborsChanged(sectionX, sectionZ);
    }

    @WrapOperation(method = RENDER_SNOW_AND_RAIN, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getBiome(Lnet/minecraft/core/BlockPos;"
            + ")Lnet/minecraft/core/Holder;"))
    private Holder<Biome> chaoslumen$cachedColumnBiome(Level level, BlockPos position,
            Operation<Holder<Biome>> original) {
        Holder<Biome> cached = LumenWeatherColumns.cachedBiome(position);
        return cached != null ? cached : LumenWeatherColumns.rememberBiome(position, original.call(level, position));
    }

    @WrapOperation(method = RENDER_SNOW_AND_RAIN, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;"
            + "II)I"))
    private int chaoslumen$cachedColumnHeight(Level level, Heightmap.Types type, int x, int z,
            Operation<Integer> original) {
        if (type != Heightmap.Types.MOTION_BLOCKING) {
            return original.call(level, type, x, z);
        }
        if (LumenWeatherColumns.hasMotionBlockingHeight(x, z)) {
            return LumenWeatherColumns.motionBlockingHeight(x, z);
        }
        return LumenWeatherColumns.rememberMotionBlockingHeight(x, z, original.call(level, type, x, z));
    }

    @WrapOperation(method = RENDER_SNOW_AND_RAIN, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;"
            + ")Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
    private Biome.Precipitation chaoslumen$cachedColumnPrecipitation(Biome biome, BlockPos position,
            Operation<Biome.Precipitation> original) {
        Biome.Precipitation cached = LumenWeatherColumns.cachedPrecipitation(biome, position);
        if (cached != null) {
            return cached;
        }
        return LumenWeatherColumns.rememberPrecipitation(biome, position, original.call(biome, position));
    }

    @WrapOperation(method = RENDER_SNOW_AND_RAIN, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;"
            + "getLightColor(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;)I"))
    private int chaoslumen$cachedColumnLightColor(BlockAndTintGetter level, BlockPos position,
            Operation<Integer> original) {
        if (LumenWeatherColumns.hasLightColor(position)) {
            return LumenWeatherColumns.lightColor(position);
        }
        return LumenWeatherColumns.rememberLightColor(position, original.call(level, position));
    }

    @WrapOperation(method = RENDER_SNOW_AND_RAIN, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/RandomSource;create(J)Lnet/minecraft/util/RandomSource;"))
    private RandomSource chaoslumen$reuseColumnRandom(long seed, Operation<RandomSource> original) {
        return LumenWeatherColumns.columnRandom(seed);
    }

    @WrapWithCondition(method = "tickRain", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;"
            + "addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private boolean chaoslumen$askRainSplash(ClientLevel level, ParticleOptions particle, double x, double y,
            double z, double xSpeed, double ySpeed, double zSpeed) {
        return LumenSkyHooks.shouldSpawnWeatherParticles()
                && LumenRuntimeManager.get().events().rainSplash(level, particle, x, y, z);
    }
}

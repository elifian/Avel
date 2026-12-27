//#file-if MC >= 26.3
package dev.elifian.avel.fabric.mixin.compat.indigo;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.elifian.avel.common.runtime.draw.AvelVanillaBlockVertex;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.impl.client.indigo.renderer.mesh.MutableQuadViewImpl;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.AltModelBlockRendererImpl;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Does for blocks drawn by Indigo what ModelBlockRendererMixin does for vanilla's renderer, which Fabric API bypasses. */
@Mixin(AltModelBlockRendererImpl.class)
abstract class AltModelBlockRendererImplMixin {
    private static final int CORNERS = 4;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int CHANNEL_MAX = 255;

    @Unique
    private final int[] avel$unshadedColors = new int[CORNERS];

    @Shadow
    @Final
    private boolean cull;

    @Inject(method = "tesselateBlock", at = @At("HEAD"))
    private void avel$beginBlockContext(QuadEmitter output, float x, float y, float z, BlockAndTintGetter level, BlockPos pos, BlockState state, BlockStateModel model, long seed, CallbackInfo ci) {
        AvelVanillaBlockVertex.beginBlockContext(state, pos);
    }

    @WrapMethod(method = "shadeQuad")
    private void avel$keepBrightnessInAlpha(MutableQuadViewImpl quad, boolean ambientOcclusion, boolean emissive, boolean vanillaShade, Operation<Void> original) {
        if (!this.cull || !AvelWorld.hasSeparateAo()) {
            original.call(quad, ambientOcclusion, emissive, vanillaShade);
            return;
        }
        for (int corner = 0; corner < CORNERS; corner++) {
            this.avel$unshadedColors[corner] = quad.color(corner);
            quad.color(corner, WHITE);
        }
        original.call(quad, ambientOcclusion, emissive, vanillaShade);
        for (int corner = 0; corner < CORNERS; corner++) {
            int color = this.avel$unshadedColors[corner];
            int brightness = ARGB.blue(quad.color(corner));
            quad.color(corner, ARGB.color(ARGB.alpha(color) * brightness / CHANNEL_MAX, color));
        }
    }
}

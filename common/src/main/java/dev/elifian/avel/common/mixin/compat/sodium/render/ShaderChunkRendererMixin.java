package dev.elifian.avel.common.mixin.compat.sodium.render;

//#if MC >= 26.3
//$$ import com.mojang.blaze3d.vertex.VertexFormat;
//$$ import java.util.Map;
//$$ import net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer;
//$$ import org.spongepowered.asm.mixin.Final;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.Unique;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ @Mixin(value = ShaderChunkRenderer.class, remap = false)
//$$ abstract class ShaderChunkRendererMixin {
    //$$ @Unique
    //$$ private static VertexFormat avel$cachedProgramFormat;
//$$
    //$$ @Shadow
    //$$ @Final
    //$$ private static Map<?, ?> programs;
//$$
    //$$ @Shadow
    //$$ @Final
    //$$ private static Map<?, ?> oitPrograms;
//$$
    //$$ @Shadow
    //$$ @Final
    //$$ protected VertexFormat vertexFormat;
//$$
    //$$ @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    //$$ private void avel$forgetProgramsOfOtherVertexFormat(CallbackInfo ci) {
        //$$ if (this.vertexFormat != avel$cachedProgramFormat) {
            //$$ programs.clear();
            //$$ oitPrograms.clear();
            //$$ avel$cachedProgramFormat = this.vertexFormat;
        //$$ }
    //$$ }
//$$ }
//#else
import dev.elifian.avel.common.compat.sodium.AvelSodiumProgramTakeover;
//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
//#else
//$$ import me.jellysquid.mods.sodium.client.render.chunk.ShaderChunkRenderer;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
//#endif
import java.util.HashMap;
import java.util.Map;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ShaderChunkRenderer.class, remap = false)
abstract class ShaderChunkRendererMixin {
    /**
     * Linked chunk programs by shader options, which hold the vertex type, for the session. Sodium links them again for
     * each renderer, and a pack switch that changes how terrain is meshed rebuilds the renderer: 190 ms on NVIDIA.
     */
    @Unique
    private static final Map<Object, Object> avel$linkedPrograms = new HashMap<>();

    @Shadow
    @Final
    @Mutable
    private Map<Object, Object> programs;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    private void avel$shareLinkedPrograms(CallbackInfo ci) {
        this.programs = avel$linkedPrograms;
    }

    @Inject(method = "delete", at = @At("HEAD"), cancellable = true, remap = false)
    private void avel$keepLinkedPrograms(CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "begin", at = @At("RETURN"), remap = false)
    private void avel$bindPackProgram(TerrainRenderPass pass, CallbackInfo ci) {
        AvelSodiumProgramTakeover.bindPackProgram(pass);
    }

    @Inject(method = "end", at = @At("HEAD"), remap = false)
    private void avel$unbindPackProgram(TerrainRenderPass pass, CallbackInfo ci) {
        AvelSodiumProgramTakeover.unbindPackProgram();
    }
}
//#endif

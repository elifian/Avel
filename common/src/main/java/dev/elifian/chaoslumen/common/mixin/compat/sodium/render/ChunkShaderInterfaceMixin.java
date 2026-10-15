//#if MC < 1.21.1
//$$ package dev.elifian.chaoslumen.common.mixin.compat.sodium.render;
//$$
//$$ import dev.elifian.chaoslumen.common.compat.sodium.LumenSodiumProgramTakeover;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkShaderInterface;
//$$ import org.joml.Matrix4fc;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ @Mixin(value = ChunkShaderInterface.class, remap = false)
//$$ abstract class ChunkShaderInterfaceMixin {
    //$$ @Inject(method = "setProjectionMatrix", at = @At("HEAD"), cancellable = true, remap = false)
    //$$ private void chaosLumen$sendProjectionToPackProgram(Matrix4fc matrix, CallbackInfo ci) {
        //$$ if (LumenSodiumProgramTakeover.forwardProjectionMatrix(matrix)) {
            //$$ ci.cancel();
        //$$ }
    //$$ }
//$$
    //$$ @Inject(method = "setModelViewMatrix", at = @At("HEAD"), cancellable = true, remap = false)
    //$$ private void chaosLumen$sendModelViewToPackProgram(Matrix4fc matrix, CallbackInfo ci) {
        //$$ if (LumenSodiumProgramTakeover.forwardModelViewMatrix(matrix)) {
            //$$ ci.cancel();
        //$$ }
    //$$ }
//$$
    //$$ @Inject(method = "setRegionOffset", at = @At("HEAD"), cancellable = true, remap = false)
    //$$ private void chaosLumen$sendRegionOffsetToPackProgram(float x, float y, float z, CallbackInfo ci) {
        //$$ if (LumenSodiumProgramTakeover.forwardRegionOffset(x, y, z)) {
            //$$ ci.cancel();
        //$$ }
    //$$ }
//$$ }
//#endif

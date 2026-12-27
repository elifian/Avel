//#file-if MC < 26.3
package dev.elifian.avel.fabric.mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.Window;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Window.class)
abstract class WindowMixin {
    @Unique
    private static final int[][] avel$CONTEXT_VERSIONS = {{4, 6}, {4, 5}, {4, 4}, {4, 3}, {4, 2}, {4, 1}, {4, 0}, {3, 3}};
    @Unique
    private static final int avel$VANILLA_MAJOR = 3;
    @Unique
    private static final int avel$VANILLA_MINOR = 2;

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J", remap = false))
    private long avel$createNewestContext(int width, int height, CharSequence title, long monitor, long share, Operation<Long> createWindow) {
        GLFWErrorCallback bootCallback = GLFW.glfwSetErrorCallback(null);
        try {
            for (int[] version : avel$CONTEXT_VERSIONS) {
                GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, version[0]);
                GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, version[1]);
                long window = createWindow.call(width, height, title, monitor, share);
                if (window != MemoryUtil.NULL) return window;
            }
        } finally {
            GLFW.glfwSetErrorCallback(bootCallback);
        }
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, avel$VANILLA_MAJOR);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, avel$VANILLA_MINOR);
        return createWindow.call(width, height, title, monitor, share);
    }
}

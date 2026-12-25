//#file-if MC < 26.3
package dev.elifian.chaoslib.common.engine.gpu.gl;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.file.Path;
import java.util.function.Consumer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

/** Opens ChaosLib's GL executor on a test context, where no vanilla program exists to forget. */
public final class AvelGlTestExecutors {
    private static final int WINDOW_SIZE = 16;

    private AvelGlTestExecutors() {
    }

    public static ChaosGlExecutor create(Path programCache) {
        ChaosGlInterop.forgetHostProgram = () -> {
        };
        return new ChaosGlExecutor(() -> programCache, () -> false);
    }

    /** Runs test on an executor over a hidden GL 4.6 core window; skips the test where no display or context exists. */
    public static void run(Path programCache, Consumer<ChaosGlExecutor> test) {
        assumeTrue(System.getenv("DISPLAY") != null || System.getenv("WAYLAND_DISPLAY") != null, "no display");
        assumeTrue(GLFW.glfwInit(), "GLFW could not initialize");
        GLFW.glfwDefaultWindowHints();
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 4);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 6);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_FORWARD_COMPAT, GLFW.GLFW_TRUE);
        long window = GLFW.glfwCreateWindow(WINDOW_SIZE, WINDOW_SIZE, "Avel GL test", 0L, 0L);
        assumeTrue(window != 0L, "no GL 4.6 core context");
        try {
            GLFW.glfwMakeContextCurrent(window);
            GL.createCapabilities();
            if (!RenderSystem.isOnRenderThread()) RenderSystem.initRenderThread();
            trackDefaultState();
            ChaosGlExecutor executor = create(programCache);
            test.accept(executor);
            executor.flushDeletions();
        } finally {
            GLFW.glfwMakeContextCurrent(0L);
            GLFW.glfwDestroyWindow(window);
            GL.setCapabilities(null);
        }
    }

    /** Vanilla's state cache and the tracker are static and outlive the previous test's context; a new context starts at GL defaults, which a stale cache would skip setting. */
    private static void trackDefaultState() {
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(true);
        GlStateManager._depthFunc(GL11.GL_LESS);
        GlStateManager._disableCull();
        GlStateManager._disableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager._disableScissorTest();
        GlStateManager._disablePolygonOffset();
        GlStateManager._colorMask(true, true, true, true);
        for (int unit = GlStateManager.TEXTURE_COUNT - 1; unit >= 0; unit--) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
            GlStateManager._bindTexture(0);
        }
        ChaosGlStateTracker.depthTest(false);
        ChaosGlStateTracker.depthMask(true);
        ChaosGlStateTracker.depthFunc(GL11.GL_LESS);
        ChaosGlStateTracker.cull(false);
        ChaosGlStateTracker.blend(false);
        ChaosGlStateTracker.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE, GL11.GL_ZERO);
        ChaosGlStateTracker.scissor(false);
        ChaosGlStateTracker.viewport(0, 0, WINDOW_SIZE, WINDOW_SIZE);
    }
}

//#file-if MC >= 1.21.1
package dev.elifian.chaoslumen.common.compat.distanthorizons;

import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiFramebuffer;
import org.lwjgl.opengl.GL30;

final class LumenDhFramebuffer implements IDhApiFramebuffer {
    private final LumenDhIntegration integration;

    LumenDhFramebuffer(LumenDhIntegration integration) {
        this.integration = integration;
    }

    @Override
    public boolean overrideThisFrame() {
        return this.integration.shouldOverride();
    }

    @Override
    public void bind() {
        // LumenDhShaderProgram binds the program-specific MRT immediately after DH selects this framebuffer.
    }

    @Override
    public void addDepthAttachment(int textureId, boolean isCombinedStencil) {
    }

    @Override
    public int getId() {
        return 0;
    }

    @Override
    public int getStatus() {
        return GL30.GL_FRAMEBUFFER_COMPLETE;
    }

    @Override
    public void addColorAttachment(int attachmentIndex, int textureId) {
    }

    @Override
    public void destroy() {
    }
}

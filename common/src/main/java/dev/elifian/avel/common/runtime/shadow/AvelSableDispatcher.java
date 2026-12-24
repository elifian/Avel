//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.runtime.shadow;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;

public interface AvelSableDispatcher {
    void avel$renderSectionLayer(Iterable<?> subLevels, RenderType layer, ShaderInstance shader, double cameraX, double cameraY, double cameraZ, Matrix4f modelView, Matrix4f projection, float partialTick);
}

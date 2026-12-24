//#file-if MC < 26.3
package dev.elifian.avel.common.runtime.shadow;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
//#if MC >= 1.21.1
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import java.util.LinkedHashMap;
//#else
//$$ import com.mojang.blaze3d.vertex.BufferBuilder;
//$$ import java.util.HashMap;
//#endif

final class AvelShadowBufferSource extends MultiBufferSource.BufferSource {
    private static final int SHARED_BUFFER_SIZE = 256;

    AvelShadowBufferSource() {
//#if MC >= 1.21.1
        super(new ByteBufferBuilder(SHARED_BUFFER_SIZE), new LinkedHashMap<>());
//#else
        //$$ super(new BufferBuilder(SHARED_BUFFER_SIZE), new HashMap<>());
//#endif
    }

    @Override
    public VertexConsumer getBuffer(RenderType renderType) {
        if (!this.fixedBuffers.containsKey(renderType)) {
//#if MC >= 1.21.1
            this.fixedBuffers.put(renderType, new ByteBufferBuilder(renderType.bufferSize()));
//#else
            //$$ this.fixedBuffers.put(renderType, new BufferBuilder(renderType.bufferSize()));
//#endif
        }
        return super.getBuffer(renderType);
    }
}

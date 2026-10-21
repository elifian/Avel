//#file-if MC >= 26.3
package dev.elifian.avel.common.runtime.draw.host;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.api.vertex.VertexFormatElement;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuAttributeType;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuVertexInput;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuVertexInputDescriptor;

public final class AvelHostVertexInputs {
    private AvelHostVertexInputs() {
    }

    public static ChaosGpuVertexInput create(ChaosGpuExecutor executor, String label, VertexFormat format, ChaosGpuBuffer vertices, long vertexOffset, VertexFormat instanceFormat, ChaosGpuBuffer instances, long instanceOffset, ChaosGpuBuffer indices) {
        ChaosGpuVertexInputDescriptor descriptor = ChaosGpuVertexInputDescriptor.create(label).indices(indices);
        int location = 0;
        for (VertexFormatElement element : format.getElements()) {
            if (!addAttribute(descriptor, location++, vertices, element, format.getVertexSize(), vertexOffset)) {
                return null;
            }
        }
        if (instanceFormat != null) {
            for (VertexFormatElement element : instanceFormat.getElements()) {
                if (!addAttribute(descriptor, location++, instances, element, instanceFormat.getVertexSize(), instanceOffset)) {
                    return null;
                }
                descriptor.instanced(1);
            }
        }
        return executor.createVertexInput(descriptor);
    }

    private static boolean addAttribute(ChaosGpuVertexInputDescriptor descriptor, int location, ChaosGpuBuffer vertices, VertexFormatElement element, int stride, long vertexOffset) {
        GpuFormat format = element.format();
        int components = format.componentCount();
        long offset = vertexOffset + element.offset();
        if (element.name().equals(AvelVertexLayouts.ATTR_MID_BLOCK)) {
            descriptor.floats(location, vertices, components, ChaosGpuAttributeType.BYTE, stride, offset);
            return true;
        }
        switch (format.componentType()) {
            case FLOAT_32 -> descriptor.floats(location, vertices, components, ChaosGpuAttributeType.FLOAT, stride, offset);
            case UNORM_8 -> descriptor.normalized(location, vertices, components, ChaosGpuAttributeType.UNSIGNED_BYTE, stride, offset);
            case SNORM_8 -> descriptor.normalized(location, vertices, components, ChaosGpuAttributeType.BYTE, stride, offset);
            case UNORM_16 -> descriptor.normalized(location, vertices, components, ChaosGpuAttributeType.UNSIGNED_SHORT, stride, offset);
            case SNORM_16 -> descriptor.normalized(location, vertices, components, ChaosGpuAttributeType.SHORT, stride, offset);
            case UINT_8 -> descriptor.integers(location, vertices, components, ChaosGpuAttributeType.UNSIGNED_BYTE, stride, offset);
            case SINT_8 -> descriptor.integers(location, vertices, components, ChaosGpuAttributeType.BYTE, stride, offset);
            case UINT_16 -> descriptor.integers(location, vertices, components, ChaosGpuAttributeType.UNSIGNED_SHORT, stride, offset);
            case SINT_16 -> descriptor.integers(location, vertices, components, ChaosGpuAttributeType.SHORT, stride, offset);
            case SINT_32 -> descriptor.integers(location, vertices, components, ChaosGpuAttributeType.SIGNED_INT, stride, offset);
            case UINT_32 -> descriptor.integers(location, vertices, components, ChaosGpuAttributeType.UNSIGNED_INT, stride, offset);
            default -> {
                return false;
            }
        }
        return true;
    }
}

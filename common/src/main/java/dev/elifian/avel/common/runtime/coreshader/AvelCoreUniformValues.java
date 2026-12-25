package dev.elifian.avel.common.runtime.coreshader;

import dev.elifian.avel.common.api.shader.AvelCoreUniform;
import dev.elifian.avel.common.api.shader.AvelCoreUniforms;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
//#endif

public final class AvelCoreUniformValues implements AvelCoreUniforms {
    private static final int EMPTY_BLOCK_SIZE = 16;

    private final ResourceLocation shader;
    private final Map<String, float[]> floatValues = new HashMap<>();
    private final Map<String, int[]> intValues = new HashMap<>();
    private AvelCoreProgram program;
    private boolean isLoaded;
    private long version;

    AvelCoreUniformValues(ResourceLocation shader) {
        this.shader = shader;
    }

    @Override
    public ResourceLocation shader() {
        return this.shader;
    }

    @Override
    public List<AvelCoreUniform> layout() {
        AvelCoreProgram current = this.program();
        if (current == null) return List.of();
        return current.uniforms().stream().map(uniform -> new AvelCoreUniform(uniform.name(), uniform.type().toString(), uniform.offset())).toList();
    }

    @Override
    public int size() {
        AvelCoreProgram current = this.program();
        return current == null ? EMPTY_BLOCK_SIZE : current.blockSize();
    }

    @Override
    public void set(String name, float... values) {
        check(name, values.length, false);
        this.intValues.remove(name);
        this.floatValues.put(name, values.clone());
        this.version++;
    }

    @Override
    public void setInt(String name, int... values) {
        check(name, values.length, true);
        this.floatValues.remove(name);
        this.intValues.put(name, values.clone());
        this.version++;
    }

    @Override
    public void write(ByteBuffer buffer) {
        AvelCoreProgram current = this.program();
        if (current == null) return;
        ByteBuffer target = buffer.duplicate().order(ByteOrder.nativeOrder());
        int start = buffer.position();
        for (AvelCoreProgram.Uniform uniform : current.uniforms()) {
            int offset = start + uniform.offset();
            float[] floats = this.floatValues.get(uniform.name());
            int[] ints = this.intValues.get(uniform.name());
            boolean isInteger = isInteger(uniform);
            for (int i = 0; i < uniform.defaults().length; i++) {
                float value = floats != null ? floats[i] : ints != null ? ints[i] : uniform.defaults()[i];
                if (isInteger) target.putInt(offset + i * Integer.BYTES, (int) value);
                else target.putFloat(offset + i * Float.BYTES, value);
            }
        }
    }

    public Map<String, float[]> floatValues() {
        return this.floatValues;
    }

    public Map<String, int[]> intValues() {
        return this.intValues;
    }

    public long version() {
        return this.version;
    }

    void reload() {
        this.isLoaded = false;
        this.version++;
    }

    private void check(String name, int count, boolean isInteger) {
        AvelCoreProgram current = this.program();
        if (current == null) return;
        for (AvelCoreProgram.Uniform uniform : current.uniforms()) {
            if (!uniform.name().equals(name)) continue;
            if (uniform.defaults().length != count || isInteger(uniform) != isInteger) {
                throw new IllegalArgumentException("Core shader " + this.shader + " declares " + name + " as " + uniform.type() + ", got " + count + (isInteger ? " ints" : " floats"));
            }
            return;
        }
        throw new IllegalArgumentException("Core shader " + this.shader + " has no uniform " + name);
    }

    /* Null when the namespace has no valid AvelSL file for the shader; values set for it are kept and have no layout. */
    private AvelCoreProgram program() {
        if (!this.isLoaded) {
            this.program = AvelCorePrograms.program(this.shader.toString(), AvelCorePrograms.files(Minecraft.getInstance().getResourceManager(), this.shader));
            this.isLoaded = true;
        }
        return this.program;
    }

    private static boolean isInteger(AvelCoreProgram.Uniform uniform) {
        return uniform.type().scalar() == Scalar.INT;
    }

    //#if MC >= 26.3
    //$$ @Override
    //$$ public GpuBufferSlice slice() {
        //$$ return AvelCoreUniformBuffers.slice(this);
    //$$ }
    //#endif
}

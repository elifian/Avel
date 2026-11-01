package dev.elifian.avel.common.api.shader;

import dev.elifian.avel.common.api.shader.AvelShaderInjection.FloatSupplier;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import org.joml.Matrix4fc;
import org.joml.Vector2fc;
import org.joml.Vector3fc;
import org.joml.Vector4fc;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//#endif

final class AvelInjectionUniforms implements AvelUniformProvider {
    private final String modId;
    private final Runnable beforeUpdate;
    private final List<Uniform> uniforms;

    AvelInjectionUniforms(String modId, Runnable beforeUpdate, List<Uniform> uniforms) {
        this.modId = modId;
        this.beforeUpdate = beforeUpdate;
        this.uniforms = uniforms;
    }

    @Override
    public String id() {
        return this.modId;
    }

    @Override
    public void declare(Declarations declarations) {
        for (Uniform uniform : this.uniforms) uniform.declare(declarations);
    }

    @Override
    public void update(Writer writer, float partialTick) {
        this.beforeUpdate.run();
        for (Uniform uniform : this.uniforms) uniform.write(writer);
    }

    String samplerDeclarations() {
        StringBuilder declarations = new StringBuilder();
        for (Uniform uniform : this.uniforms) {
            if (uniform instanceof Sampler sampler) {
                String glslName = this.modId + "_" + sampler.name();
                declarations.append("uniform ")
                        .append(sampler.glslType())
                        .append(' ')
                        .append(glslName)
                        .append(";\n");
            }
        }
        return declarations.toString();
    }

    interface Uniform {
        String name();

        void declare(Declarations declarations);

        void write(Writer writer);
    }

    interface Sampler extends Uniform {
        String glslType();
    }

    record FloatUniform(String name, FloatSupplier value) implements Uniform {
        @Override
        public void declare(Declarations declarations) {
            declarations.floatValue(this.name);
        }

        @Override
        public void write(Writer writer) {
            writer.floatValue(this.name, this.value.getAsFloat());
        }
    }

    record IntUniform(String name, IntSupplier value) implements Uniform {
        @Override
        public void declare(Declarations declarations) {
            declarations.intValue(this.name);
        }

        @Override
        public void write(Writer writer) {
            writer.intValue(this.name, this.value.getAsInt());
        }
    }

    record Vec2Uniform(String name, Supplier<? extends Vector2fc> value) implements Uniform {
        @Override
        public void declare(Declarations declarations) {
            declarations.vec2(this.name);
        }

        @Override
        public void write(Writer writer) {
            writer.vec2(this.name, this.value.get());
        }
    }

    record Vec3Uniform(String name, Supplier<? extends Vector3fc> value) implements Uniform {
        @Override
        public void declare(Declarations declarations) {
            declarations.vec3(this.name);
        }

        @Override
        public void write(Writer writer) {
            writer.vec3(this.name, this.value.get());
        }
    }

    record Vec4Uniform(String name, Supplier<? extends Vector4fc> value) implements Uniform {
        @Override
        public void declare(Declarations declarations) {
            declarations.vec4(this.name);
        }

        @Override
        public void write(Writer writer) {
            writer.vec4(this.name, this.value.get());
        }
    }

    record Mat4Uniform(String name, Supplier<? extends Matrix4fc> value) implements Uniform {
        @Override
        public void declare(Declarations declarations) {
            declarations.mat4(this.name);
        }

        @Override
        public void write(Writer writer) {
            writer.mat4(this.name, this.value.get());
        }
    }

//#if MC >= 26.3
    //$$ record Sampler2DUniform(String name, Supplier<ChaosGpuTexture> texture) implements Sampler {
//#else
    record Sampler2DUniform(String name, IntSupplier textureId) implements Sampler {
//#endif
        @Override
        public String glslType() {
            return "sampler2D";
        }

        @Override
        public void declare(Declarations declarations) {
            declarations.sampler2D(this.name);
        }

        @Override
        public void write(Writer writer) {
//#if MC >= 26.3
            //$$ writer.sampler(this.name, this.texture.get());
//#else
            writer.sampler(this.name, this.textureId.getAsInt());
//#endif
        }
    }

//#if MC >= 26.3
    //$$ record SamplerBufferUniform(String name, Supplier<ChaosGpuTexture> texture) implements Sampler {
//#else
    record SamplerBufferUniform(String name, IntSupplier textureId) implements Sampler {
//#endif
        @Override
        public String glslType() {
            return "samplerBuffer";
        }

        @Override
        public void declare(Declarations declarations) {
            declarations.samplerBuffer(this.name);
        }

        @Override
        public void write(Writer writer) {
//#if MC >= 26.3
            //$$ writer.sampler(this.name, this.texture.get());
//#else
            writer.sampler(this.name, this.textureId.getAsInt());
//#endif
        }
    }
}

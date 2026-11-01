package dev.elifian.avel.common.api.shader;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.avel.common.glsl.resource.AvelShaderResources;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4fc;
import org.joml.Vector2fc;
import org.joml.Vector3fc;
import org.joml.Vector4fc;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//#endif

/**
 * Mod GLSL inserted at selected pack hook points. Runtime values belong in uniforms; identical GLSL shares compiled
 * variants.
 */
@ChaosApi.Since("0.1.0")
public final class AvelShaderInjection {
    private static final BooleanSupplier ALWAYS_ACTIVE = () -> true;
    private static final AvelShaderInjection NONE = builder("none").build();

    private final Map<AvelShaderHook, String> hookSources;
    private final String declarationSource;
    private final Map<String, AvelVaryingType> varyings;
    private final boolean replacesAlbedo;
    private final AvelInjectionUniforms uniformProvider;
    private final BooleanSupplier activeCondition;

    private AvelShaderInjection(Builder builder) {
        this.uniformProvider = new AvelInjectionUniforms(builder.modId, builder.beforeUniformUpdate, List.copyOf(builder.uniforms));
        this.hookSources = Collections.unmodifiableMap(loadHookSources(builder.hookSources));
        this.declarationSource = AvelShaderResources.withDefines(this.uniformProvider.samplerDeclarations() + joinDeclarations(builder.declarationSources), builder.defines);
        this.varyings = Collections.unmodifiableMap(new LinkedHashMap<>(builder.varyings));
        this.replacesAlbedo = builder.replacesAlbedo;
        this.activeCondition = builder.activeCondition;
    }

    /** Starts an injection whose GLSL names use the <modId>_<name> prefix. */
    public static Builder builder(String modId) {
        return new Builder(modId);
    }

    public static AvelShaderInjection none() {
        return NONE;
    }

    /** Whether the injection changes nothing; such injections do not create program variants. */
    public boolean isEmpty() {
        return !this.replacesAlbedo && this.declarationSource.isBlank() && this.varyings.isEmpty() && this.hookSources.isEmpty();
    }

    /**
     * Uniform provider backing the values declared by this injection. Register it beside the provider that returns
     * the injection.
     */
    public AvelUniformProvider uniformProvider() {
        return this.uniformProvider;
    }

    public boolean hasHook(AvelShaderHook hook) {
        return this.hookSources.containsKey(hook);
    }

    /** GLSL statements Avel runs at hook, or an empty string when the injection has none there. */
    public String hookSource(AvelShaderHook hook) {
        return this.hookSources.getOrDefault(hook, "");
    }

    /**
     * Top-level GLSL inserted before each stage's hooks: defines, sampler uniforms, then declaration files in
     * registration order.
     */
    public String declarationSource() {
        return this.declarationSource;
    }

    /** Values passed from the vertex hooks to the fragment hooks, by GLSL name. */
    public Map<String, AvelVaryingType> varyings() {
        return this.varyings;
    }

    /** Whether the pack's main-texture lookups read avel_albedo instead. */
    public boolean replacesAlbedo() {
        return this.replacesAlbedo;
    }

    /** True when the injection should be used for the current frame. */
    public boolean isActive() {
        return this.activeCondition.getAsBoolean();
    }

    /** True when activeWhile controls whether draws use this injection. */
    public boolean isConditional() {
        return this.activeCondition != ALWAYS_ACTIVE;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof AvelShaderInjection injection && this.replacesAlbedo == injection.replacesAlbedo && this.hookSources.equals(injection.hookSources) && this.declarationSource.equals(injection.declarationSource) && this.varyings.equals(injection.varyings);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.hookSources, this.declarationSource, this.varyings, this.replacesAlbedo);
    }

    private static Map<AvelShaderHook, String> loadHookSources(Map<AvelShaderHook, Supplier<String>> hookSources) {
        Map<AvelShaderHook, String> sources = new EnumMap<>(AvelShaderHook.class);
        hookSources.forEach((hook, hookSource) -> {
            String source = hookSource.get();
            if (!source.isBlank()) sources.put(hook, source);
        });
        return sources;
    }

    private static String joinDeclarations(List<Supplier<String>> declarationSources) {
        StringBuilder declarations = new StringBuilder();
        for (Supplier<String> source : declarationSources) {
            if (!isAtLineStart(declarations)) declarations.append('\n');
            declarations.append(source.get());
        }
        return declarations.toString();
    }

    private static boolean isAtLineStart(StringBuilder text) {
        return text.isEmpty() || text.charAt(text.length() - 1) == '\n';
    }

    @FunctionalInterface
    public interface FloatSupplier {
        float getAsFloat();
    }

    /**
     * Collects an injection's shader files, defines, uniforms, samplers, and varyings. build() reads shader files from
     * assets/<namespace>/<path> on the classpath.
     */
    public static final class Builder {
        private final String modId;
        private final Map<AvelShaderHook, Supplier<String>> hookSources = new EnumMap<>(AvelShaderHook.class);
        private final List<Supplier<String>> declarationSources = new ArrayList<>();
        private final Map<String, String> defines = new LinkedHashMap<>();
        private final Map<String, AvelVaryingType> varyings = new LinkedHashMap<>();
        private final List<AvelInjectionUniforms.Uniform> uniforms = new ArrayList<>();
        private Runnable beforeUniformUpdate = () -> {
        };
        private boolean replacesAlbedo;
        private BooleanSupplier activeCondition = ALWAYS_ACTIVE;

        private Builder(String modId) {
            if (modId == null || modId.isBlank()) throw new IllegalArgumentException("modId must not be blank");
            this.modId = modId;
        }

        /**
         * Runs one shader file at a hook. Registering another file or source for the same hook replaces the first.
         */
        public Builder hook(AvelShaderHook hook, ResourceLocation glslFile) {
            Objects.requireNonNull(glslFile, "glslFile");
            this.hookSources.put(Objects.requireNonNull(hook, "hook"), () -> AvelShaderResources.load(glslFile));
            return this;
        }

        /** Runs GLSL statements at a hook, placed like a hook file. */
        public Builder hookSource(AvelShaderHook hook, String glsl) {
            Objects.requireNonNull(glsl, "glsl");
            this.hookSources.put(Objects.requireNonNull(hook, "hook"), () -> glsl);
            return this;
        }

        /**
         * Adds top-level GLSL shared by every stage that uses this injection. The file must compile in each stage. A
         * declared uniform sampler2D avel_shaderTextureN samples RenderSystem shader texture N of the draw.
         */
        public Builder declarations(ResourceLocation glslFile) {
            Objects.requireNonNull(glslFile, "glslFile");
            this.declarationSources.add(() -> AvelShaderResources.load(glslFile));
            return this;
        }

        /** Adds top-level GLSL text, placed like a declaration file. */
        public Builder declarationSource(String glsl) {
            Objects.requireNonNull(glsl, "glsl");
            this.declarationSources.add(() -> glsl);
            return this;
        }

        public Builder define(String name) {
            return define(name, "");
        }

        public Builder define(String name, int value) {
            return define(name, Integer.toString(value));
        }

        /** Adds #define name value before the declarations; value is GLSL, for example 0.5. */
        public Builder define(String name, String value) {
            this.defines.put(Objects.requireNonNull(name, "name"), Objects.requireNonNull(value, "value"));
            return this;
        }

        /**
         * Passes a value from vertex hooks to fragment hooks. Programs with a geometry stage skip injections that use
         * varyings because Avel cannot carry them through that stage.
         */
        public Builder varying(String glslName, AvelVaryingType type) {
            this.varyings.put(Objects.requireNonNull(glslName, "glslName"), Objects.requireNonNull(type, "type"));
            return this;
        }

        /**
         * Redirects main-texture reads through avel_albedo so FRAGMENT_BEFORE hooks can replace the sampled colour.
         */
        public Builder replaceAlbedo() {
            this.replacesAlbedo = true;
            return this;
        }

        /** Runs refresh once per frame before the uniform values are read, for values computed together. */
        public Builder beforeUniformUpdate(Runnable refresh) {
            this.beforeUniformUpdate = Objects.requireNonNull(refresh, "refresh");
            return this;
        }

        /**
         * Omits the injection while the condition is false. Avel compiles both variants up front and evaluates
         * the condition once per frame after uniform updates.
         */
        public Builder activeWhile(BooleanSupplier isChangingImage) {
            this.activeCondition = Objects.requireNonNull(isChangingImage, "isChangingImage");
            return this;
        }

        /** Declares uniform float <modId>_<name>, read from value every frame. */
        public Builder uniformFloat(String name, FloatSupplier value) {
            return uniform(new AvelInjectionUniforms.FloatUniform(name, value));
        }

        /** Declares uniform int <modId>_<name>, read from value every frame. */
        public Builder uniformInt(String name, IntSupplier value) {
            return uniform(new AvelInjectionUniforms.IntUniform(name, value));
        }

        /** Declares uniform vec2 <modId>_<name>, read from value every frame. */
        public Builder uniformVec2(String name, Supplier<? extends Vector2fc> value) {
            return uniform(new AvelInjectionUniforms.Vec2Uniform(name, value));
        }

        /** Declares uniform vec3 <modId>_<name>, read from value every frame. */
        public Builder uniformVec3(String name, Supplier<? extends Vector3fc> value) {
            return uniform(new AvelInjectionUniforms.Vec3Uniform(name, value));
        }

        /** Declares uniform vec4 <modId>_<name>, read from value every frame. */
        public Builder uniformVec4(String name, Supplier<? extends Vector4fc> value) {
            return uniform(new AvelInjectionUniforms.Vec4Uniform(name, value));
        }

        /** Declares uniform mat4 <modId>_<name>, read from value every frame. */
        public Builder uniformMat4(String name, Supplier<? extends Matrix4fc> value) {
            return uniform(new AvelInjectionUniforms.Mat4Uniform(name, value));
        }

        /**
         * Reads the shader files and creates the injection.
         *
         * @throws IllegalStateException when a shader file is missing
         */
        public AvelShaderInjection build() {
            return new AvelShaderInjection(this);
        }

        private Builder uniform(AvelInjectionUniforms.Uniform uniform) {
            Objects.requireNonNull(uniform.name(), "name");
            this.uniforms.add(uniform);
            return this;
        }

//#if MC >= 26.3
        //$$ /**
         //$$ * Declares uniform sampler2D <modId>_<name>, bound every frame to the texture from texture; null binds
         //$$ * nothing.
         //$$ */
        //$$ public Builder sampler(String name, Supplier<ChaosGpuTexture> texture) {
            //$$ return uniform(new AvelInjectionUniforms.Sampler2DUniform(name, texture));
        //$$ }
//$$
        //$$ /**
         //$$ * Declares uniform samplerBuffer <modId>_<name>, bound every frame to the texture-buffer from texture;
         //$$ * null binds nothing.
         //$$ */
        //$$ public Builder samplerBuffer(String name, Supplier<ChaosGpuTexture> texture) {
            //$$ return uniform(new AvelInjectionUniforms.SamplerBufferUniform(name, texture));
        //$$ }
//#else
        /**
         * Declares uniform sampler2D <modId>_<name>, bound every frame to the GL texture id from
         * textureId; 0 binds nothing.
         */
        public Builder sampler(String name, IntSupplier textureId) {
            return uniform(new AvelInjectionUniforms.Sampler2DUniform(name, textureId));
        }

        /**
         * Declares uniform samplerBuffer <modId>_<name>, bound every frame to the GL texture-buffer id from
         * textureId; 0 binds nothing.
         */
        public Builder samplerBuffer(String name, IntSupplier textureId) {
            return uniform(new AvelInjectionUniforms.SamplerBufferUniform(name, textureId));
        }
//#endif
    }
}

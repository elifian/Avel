package dev.elifian.chaoslumen.common.api.shader;

import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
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

/**
 * GLSL a mod adds to pack programs, written in shader files of its own resources and run at {@link LumenShaderHook
 * hook points} around the pack's code. Build one with {@link #builder(String)} and return it from a
 * {@link LumenInjectionProvider} (every program of some families) or a {@link LumenProgramProvider} (the program
 * replacing one shader):
 *
 * <pre>{@code
 * LumenShaderInjection glow = LumenShaderInjection.builder("examplemod")
 *         .uniformFloat("GlowStrength", config::glowStrength)
 *         .define("EXAMPLEMOD_GLOW_STEPS", 4)
 *         .declarations(ResourceLocation.fromNamespaceAndPath("examplemod", "shaders/glow/functions.glsl"))
 *         .hook(LumenShaderHook.FRAGMENT_AFTER,
 *                 ResourceLocation.fromNamespaceAndPath("examplemod", "shaders/glow/fragment_after.glsl"))
 *         .build();
 * api.registerUniformProvider(glow.uniformProvider());
 * }</pre>
 *
 * <p>Uniforms and samplers declared on the builder are visible to the shader files as {@code <modId>_<name>}
 * ({@code examplemod_GlowStrength} above) and must not be declared again in GLSL. Values that change at runtime belong
 * in uniforms, so no program has to be recompiled. Two injections with the same GLSL share their compiled
 * programs.</p>
 */
public final class LumenShaderInjection {
    private static final BooleanSupplier ALWAYS_ACTIVE = () -> true;
    private static final LumenShaderInjection NONE = builder("none").build();

    private final Map<LumenShaderHook, String> hookSources;
    private final String declarationSource;
    private final Map<String, LumenVaryingType> varyings;
    private final boolean replacesAlbedo;
    private final LumenInjectionUniforms uniformProvider;
    private final BooleanSupplier activeCondition;

    private LumenShaderInjection(Builder builder) {
        this.uniformProvider = new LumenInjectionUniforms(builder.modId, builder.beforeUniformUpdate,
                List.copyOf(builder.uniforms));
        this.hookSources = Collections.unmodifiableMap(loadHookSources(builder.hookFiles));
        this.declarationSource = LumenShaderResources.withDefines(
                this.uniformProvider.samplerDeclarations() + loadDeclarations(builder.declarationFiles), builder.defines);
        this.varyings = Collections.unmodifiableMap(new LinkedHashMap<>(builder.varyings));
        this.replacesAlbedo = builder.replacesAlbedo;
        this.activeCondition = builder.activeCondition;
    }

    /** Starts an injection whose uniforms and samplers are named {@code <modId>_<name>} in GLSL. */
    public static Builder builder(String modId) {
        return new Builder(modId);
    }

    /** The injection that changes nothing. */
    public static LumenShaderInjection none() {
        return NONE;
    }

    /** Whether the injection changes nothing; such injections do not create program variants. */
    public boolean isEmpty() {
        return !this.replacesAlbedo && this.declarationSource.isBlank() && this.varyings.isEmpty()
                && this.hookSources.isEmpty();
    }

    /**
     * The provider of the uniforms and samplers declared on the builder. Register it once through
     * {@link LumenApi#registerUniformProvider}, next to the provider that returns this injection.
     */
    public LumenUniformProvider uniformProvider() {
        return this.uniformProvider;
    }

    /** Whether the injection has GLSL for {@code hook}. */
    public boolean hasHook(LumenShaderHook hook) {
        return this.hookSources.containsKey(hook);
    }

    /** GLSL statements ChaosLumen runs at {@code hook}, or an empty string when the injection has none there. */
    public String hookSource(LumenShaderHook hook) {
        return this.hookSources.getOrDefault(hook, "");
    }

    /**
     * Top-level GLSL ChaosLumen inserts once before the hooks of every stage the injection has hooks in: the defines,
     * the sampler uniforms, then the declaration files in the order they were added.
     */
    public String declarationSource() {
        return this.declarationSource;
    }

    /** Values passed from the vertex hooks to the fragment hooks, by GLSL name. */
    public Map<String, LumenVaryingType> varyings() {
        return this.varyings;
    }

    /** Whether the pack's main-texture lookups read {@code lumen_albedo} instead. */
    public boolean replacesAlbedo() {
        return this.replacesAlbedo;
    }

    /**
     * Whether draws use the injection now; false only while the condition given to {@link Builder#activeWhile} says
     * the injection would not change the image.
     */
    public boolean isActive() {
        return this.activeCondition.getAsBoolean();
    }

    /** Whether draws may leave the injection out, decided by {@link #isActive()} once per frame. */
    public boolean isConditional() {
        return this.activeCondition != ALWAYS_ACTIVE;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof LumenShaderInjection injection && this.replacesAlbedo == injection.replacesAlbedo
                && this.hookSources.equals(injection.hookSources)
                && this.declarationSource.equals(injection.declarationSource)
                && this.varyings.equals(injection.varyings);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.hookSources, this.declarationSource, this.varyings, this.replacesAlbedo);
    }

    private static Map<LumenShaderHook, String> loadHookSources(Map<LumenShaderHook, ResourceLocation> hookFiles) {
        Map<LumenShaderHook, String> sources = new EnumMap<>(LumenShaderHook.class);
        hookFiles.forEach((hook, file) -> {
            String source = LumenShaderResources.load(file);
            if (!source.isBlank()) {
                sources.put(hook, source);
            }
        });
        return sources;
    }

    private static String loadDeclarations(List<ResourceLocation> declarationFiles) {
        StringBuilder declarations = new StringBuilder();
        for (ResourceLocation file : declarationFiles) {
            if (!isAtLineStart(declarations)) {
                declarations.append('\n');
            }
            declarations.append(LumenShaderResources.load(file));
        }
        return declarations.toString();
    }

    private static boolean isAtLineStart(StringBuilder text) {
        return text.isEmpty() || text.charAt(text.length() - 1) == '\n';
    }

    /** A float value read every frame, without boxing. */
    @FunctionalInterface
    public interface FloatSupplier {
        float getAsFloat();
    }

    /**
     * Collects the shader files, defines, uniforms and varyings of an injection. Shader files are read from the
     * classpath ({@code assets/<namespace>/<path>}, so {@code examplemod:shaders/glow.glsl} is
     * {@code assets/examplemod/shaders/glow.glsl} in the mod jar) when {@link #build()} is called.
     */
    public static final class Builder {
        private final String modId;
        private final Map<LumenShaderHook, ResourceLocation> hookFiles = new EnumMap<>(LumenShaderHook.class);
        private final List<ResourceLocation> declarationFiles = new ArrayList<>();
        private final Map<String, String> defines = new LinkedHashMap<>();
        private final Map<String, LumenVaryingType> varyings = new LinkedHashMap<>();
        private final List<LumenInjectionUniforms.Uniform> uniforms = new ArrayList<>();
        private Runnable beforeUniformUpdate = () -> {
        };
        private boolean replacesAlbedo;
        private BooleanSupplier activeCondition = ALWAYS_ACTIVE;

        private Builder(String modId) {
            if (modId == null || modId.isBlank()) {
                throw new IllegalArgumentException("modId must not be blank");
            }
            this.modId = modId;
        }

        /**
         * Runs the GLSL statements of {@code glslFile} at {@code hook}; see {@link LumenShaderHook} for the variables
         * in scope. A second file for the same hook replaces the first.
         */
        public Builder hook(LumenShaderHook hook, ResourceLocation glslFile) {
            this.hookFiles.put(Objects.requireNonNull(hook, "hook"), Objects.requireNonNull(glslFile, "glslFile"));
            return this;
        }

        /**
         * Adds top-level GLSL (functions, constants, {@code uniform sampler2D lumen_lightmap} for the vanilla
         * lightmap) shared by all hooks. It is inserted into every stage the injection has hooks in, so it must
         * compile in each of them.
         */
        public Builder declarations(ResourceLocation glslFile) {
            this.declarationFiles.add(Objects.requireNonNull(glslFile, "glslFile"));
            return this;
        }

        /**
         * Adds {@code #define name} before the declarations. Defines stay visible to the code of later injections, so
         * prefix their names with the mod id.
         */
        public Builder define(String name) {
            return define(name, "");
        }

        /** Adds {@code #define name value} before the declarations. */
        public Builder define(String name, int value) {
            return define(name, Integer.toString(value));
        }

        /** Adds {@code #define name value} before the declarations; {@code value} is GLSL, for example {@code 0.5}. */
        public Builder define(String name, String value) {
            this.defines.put(Objects.requireNonNull(name, "name"), Objects.requireNonNull(value, "value"));
            return this;
        }

        /**
         * Passes a value from the vertex hooks to the fragment hooks. Injections with varyings are skipped, with a
         * warning, for programs that have a geometry stage.
         */
        public Builder varying(String glslName, LumenVaryingType type) {
            this.varyings.put(Objects.requireNonNull(glslName, "glslName"), Objects.requireNonNull(type, "type"));
            return this;
        }

        /**
         * Redirects the pack's {@code gtexture}/{@code texture} lookups at the main texture coordinate to
         * {@code lumen_albedo}, which {@link LumenShaderHook#FRAGMENT_BEFORE} may change.
         */
        public Builder replaceAlbedo() {
            this.replacesAlbedo = true;
            return this;
        }

        /** Runs {@code refresh} once per frame before the uniform values are read, for values computed together. */
        public Builder beforeUniformUpdate(Runnable refresh) {
            this.beforeUniformUpdate = Objects.requireNonNull(refresh, "refresh");
            return this;
        }

        /**
         * Lets draws leave the injection out while {@code isChangingImage} returns false, so an injection that only
         * matters under some conditions (a light source nearby, an effect switched on) costs nothing otherwise.
         * ChaosLumen compiles the programs with and without the injection up front and asks once per frame, after
         * the uniforms were updated.
         */
        public Builder activeWhile(BooleanSupplier isChangingImage) {
            this.activeCondition = Objects.requireNonNull(isChangingImage, "isChangingImage");
            return this;
        }

        /** Declares {@code uniform float <modId>_<name>}, read from {@code value} every frame. */
        public Builder uniformFloat(String name, FloatSupplier value) {
            return uniform(new LumenInjectionUniforms.FloatUniform(name, value));
        }

        /** Declares {@code uniform int <modId>_<name>}, read from {@code value} every frame. */
        public Builder uniformInt(String name, IntSupplier value) {
            return uniform(new LumenInjectionUniforms.IntUniform(name, value));
        }

        /** Declares {@code uniform vec2 <modId>_<name>}, read from {@code value} every frame. */
        public Builder uniformVec2(String name, Supplier<? extends Vector2fc> value) {
            return uniform(new LumenInjectionUniforms.Vec2Uniform(name, value));
        }

        /** Declares {@code uniform vec3 <modId>_<name>}, read from {@code value} every frame. */
        public Builder uniformVec3(String name, Supplier<? extends Vector3fc> value) {
            return uniform(new LumenInjectionUniforms.Vec3Uniform(name, value));
        }

        /** Declares {@code uniform vec4 <modId>_<name>}, read from {@code value} every frame. */
        public Builder uniformVec4(String name, Supplier<? extends Vector4fc> value) {
            return uniform(new LumenInjectionUniforms.Vec4Uniform(name, value));
        }

        /** Declares {@code uniform mat4 <modId>_<name>}, read from {@code value} every frame. */
        public Builder uniformMat4(String name, Supplier<? extends Matrix4fc> value) {
            return uniform(new LumenInjectionUniforms.Mat4Uniform(name, value));
        }

        /**
         * Declares {@code uniform sampler2D <modId>_<name>}, bound every frame to the GL texture id from
         * {@code textureId}; {@code 0} binds nothing.
         */
        public Builder sampler(String name, IntSupplier textureId) {
            return uniform(new LumenInjectionUniforms.Sampler2DUniform(name, textureId));
        }

        /**
         * Declares {@code uniform samplerBuffer <modId>_<name>}, bound every frame to the GL texture-buffer id from
         * {@code textureId}; {@code 0} binds nothing.
         */
        public Builder samplerBuffer(String name, IntSupplier textureId) {
            return uniform(new LumenInjectionUniforms.SamplerBufferUniform(name, textureId));
        }

        /**
         * Reads the shader files and creates the injection.
         *
         * @throws IllegalStateException when a shader file is missing
         */
        public LumenShaderInjection build() {
            return new LumenShaderInjection(this);
        }

        private Builder uniform(LumenInjectionUniforms.Uniform uniform) {
            Objects.requireNonNull(uniform.name(), "name");
            this.uniforms.add(uniform);
            return this;
        }
    }
}

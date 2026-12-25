package dev.elifian.avel.common.runtime.uniform;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.shader.AvelUniformProvider;
import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.pack.properties.AvelPackProperties;
import dev.elifian.avel.common.pack.properties.AvelPackProperties.AvelExpressionBinding;
import dev.elifian.avel.common.profiler.AvelProfileKind;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.shader.host.AvelHostUniform;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.joml.Matrix4fc;
import org.joml.Vector2fc;
import org.joml.Vector3fc;
import org.joml.Vector4fc;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//#endif

public final class AvelCustomUniforms {
    private static final int MINIMUM_BLOCK_SIZE_BYTES = 16;
    private static final int BYTES_PER_COMPONENT = 4;
    private static final int NO_SLOT = -1;
    //#if MC < 26.3
    private static final int UNBOUND_TEXTURE = 0;
    //#endif

    private final Map<String, Binding> bindings = new HashMap<>();
    private final List<Binding> evaluationOrder = new ArrayList<>();
    private final List<Binding> blockUniforms = new ArrayList<>();
    private final List<ProviderSlots> providers = new ArrayList<>();
    private final Map<String, float[]> providerValues = new HashMap<>();
    private final Map<String, String> declarations = new LinkedHashMap<>();
    private final Set<String> bufferSamplers = new HashSet<>();
    private final List<String> problems = new ArrayList<>();
    private final SlotWriter writer = new SlotWriter();
    private final int blockSize;

    public AvelCustomUniforms(AvelPackProperties properties, List<AvelUniformProvider> providers) {
        List<Binding> declared = new ArrayList<>();
        for (AvelExpressionBinding source : properties.variables()) {
            this.declareBinding(BindingKind.VARIABLE, source, declared);
        }
        for (AvelExpressionBinding source : properties.customUniforms()) {
            this.declareBinding(BindingKind.UNIFORM, source, declared);
        }
        this.orderByDependencies(declared);
        int blockEnd = this.layOutPackUniforms(declared);
        for (AvelUniformProvider provider : providers) blockEnd = this.declareProvider(provider, blockEnd);
        this.linkBindingReferences();
        this.blockSize = Math.max(MINIMUM_BLOCK_SIZE_BYTES, align(blockEnd, Type.VEC4));
    }

    public Map<String, String> declarations() {
        return Collections.unmodifiableMap(this.declarations);
    }

    /** Uniforms and samplers the providers declared, under their final names, for the AvelSL host prelude. */
    public List<AvelHostUniform> providerUniforms() {
        List<AvelHostUniform> uniforms = new ArrayList<>();
        for (Map.Entry<String, String> declaration : this.declarations.entrySet()) {
            if (this.providerValues.containsKey(declaration.getKey())) uniforms.add(new AvelHostUniform(declaration.getKey(), AvelHostUniform.Type.of(declaration.getValue())));
        }
        for (String sampler : this.samplers.keySet()) uniforms.add(new AvelHostUniform(sampler, this.bufferSamplers.contains(sampler) ? AvelHostUniform.Type.SAMPLER_BUFFER : AvelHostUniform.Type.SAMPLER_2D));
        return uniforms;
    }

    public int blockSize() {
        return this.blockSize;
    }

    public List<String> problems() {
        return Collections.unmodifiableList(this.problems);
    }

    //#if MC >= 26.3
    //$$ public Map<String, ChaosGpuTexture> samplers() {
    //#else
    public Map<String, Integer> samplers() {
    //#endif
        return Collections.unmodifiableMap(this.samplers);
    }

    public boolean declaresSampler(String glslName) {
        return this.samplers.containsKey(glslName);
    }

    public boolean isBufferSampler(String glslName) {
        return this.bufferSamplers.contains(glslName);
    }

    public float[] value(String name) {
        Binding binding = this.bindings.get(name);
        return binding == null ? null : binding.value.clone();
    }

    public void evaluateExpressions(ByteBuffer block, AvelExpression.Scope standard, float frameTimeSeconds) {
        if (block.capacity() < this.blockSize) {
            throw new IllegalArgumentException("AvelCustom block needs " + this.blockSize + " bytes, got " + block.capacity());
        }
        block.order(ByteOrder.nativeOrder());
        for (Binding binding : this.evaluationOrder) evaluateBinding(binding, standard, frameTimeSeconds);
        for (Binding binding : this.blockUniforms) writeBlockUniform(block, binding);
    }

    private void declareBinding(BindingKind kind, AvelExpressionBinding source, List<Binding> declared) {
        String key = kind.propertyPrefix + "." + source.type() + "." + source.name();
        Type type = Type.forExpressionDeclaration(source.type());
        if (type == null) {
            this.problems.add(key + ": unsupported type '" + source.type() + "'");
            return;
        }
        if (this.bindings.containsKey(source.name())) {
            this.problems.add(key + ": duplicate name");
            return;
        }
        Binding binding = new Binding(key, source.name(), type, kind);
        try {
            binding.expression = AvelExpression.parse(source.expression());
        } catch (IllegalArgumentException exception) {
            this.problems.add(key + ": " + exception.getMessage());
        }
        this.bindings.put(binding.name, binding);
        declared.add(binding);
    }

    private void orderByDependencies(List<Binding> declared) {
        List<Binding> pending = new ArrayList<>();
        for (Binding binding : declared) {
            if (binding.expression != null) pending.add(binding);
        }
        while (!pending.isEmpty()) {
            Binding next = this.firstWithEvaluatedDependencies(pending);
            if (next == null) {
                this.rejectCircularReferences(pending);
                break;
            }
            pending.remove(next);
            next.isOrdered = true;
            this.evaluationOrder.add(next);
        }
    }

    private Binding firstWithEvaluatedDependencies(List<Binding> pending) {
        for (Binding candidate : pending) {
            if (this.areDependenciesOrdered(candidate)) return candidate;
        }
        return null;
    }

    private boolean areDependenciesOrdered(Binding candidate) {
        for (String name : candidate.expression.referencedNames()) {
            Binding dependency = this.bindings.get(name);
            boolean isPendingDependency = dependency != null && dependency != candidate && dependency.expression != null && !dependency.isOrdered;
            if (isPendingDependency) return false;
        }
        return true;
    }

    private void rejectCircularReferences(List<Binding> unresolved) {
        for (Binding binding : unresolved) {
            this.problems.add(binding.key + ": circular reference");
            binding.expression = null;
        }
    }

    private void linkBindingReferences() {
        for (Binding binding : this.evaluationOrder) {
            binding.expression.linkIdentifiers(name -> {
                Binding target = this.bindings.get(name);
                if (target != null && target != binding) return target.value;
                return target == null ? this.providerValues.get(name) : null;
            });
        }
    }

    private int layOutPackUniforms(List<Binding> declared) {
        int blockEnd = 0;
        for (Binding binding : declared) {
            boolean isBlockMember = binding.kind == BindingKind.UNIFORM && !AvelFrameLayout.contains(binding.name);
            if (isBlockMember) {
                binding.offset = align(blockEnd, binding.type);
                blockEnd = binding.offset + binding.type.sizeBytes;
                this.declarations.put(binding.name, binding.type.glsl);
                this.blockUniforms.add(binding);
            }
        }
        return blockEnd;
    }

    private static void evaluateBinding(Binding binding, AvelExpression.Scope standard, float frameTimeSeconds) {
        if (binding.isDisabledAfterFailure) return;
        float[] value = binding.value;
        try {
            binding.expression.evaluateInto(standard, frameTimeSeconds, value);
        } catch (RuntimeException exception) {
            Arrays.fill(value, 0.0F);
            binding.isDisabledAfterFailure = true;
            Avel.LOGGER.warn("Custom uniform {} = {} failed, using 0: {}", binding.key, binding.expression, exception.getMessage());
            return;
        }
        if (binding.type == Type.INT) value[0] = truncateToInt(value[0]);
        else if (binding.type == Type.BOOL) value[0] = value[0] != 0.0F ? 1.0F : 0.0F;
    }

    private static int truncateToInt(float value) {
        return (int) value;
    }

    private static void writeBlockUniform(ByteBuffer block, Binding binding) {
        float[] value = binding.value;
        if (binding.type.isStoredAsInt()) {
            block.putInt(binding.offset, (int) value[0]);
            return;
        }
        putFloats(block, binding.offset, value);
    }

    private static void putFloats(ByteBuffer block, int offset, float... components) {
        for (int i = 0; i < components.length; i++) block.putFloat(offset + i * BYTES_PER_COMPONENT, components[i]);
    }

    public void updateProviders(ByteBuffer block, float partialTick, AvelProfiler profiler) {
        block.order(ByteOrder.nativeOrder());
        SlotWriter writer = this.writer;
        writer.block = block;
        for (ProviderSlots provider : this.providers) {
            writer.provider = provider;
            int providerScope = profiler.begin(AvelProfileKind.UNIFORM_PROVIDER, provider.providerId);
            try {
                provider.provider.update(writer, partialTick);
            } catch (RuntimeException exception) {
                provider.reportOnce("update failed: " + exception);
            }
            profiler.end(providerScope);
        }
        writer.block = null;
        writer.provider = null;
    }

    private int declareProvider(AvelUniformProvider provider, int blockEnd) {
        String providerId = provider.id();
        ProviderDeclarations declared = new ProviderDeclarations();
        try {
            provider.declare(declared);
        } catch (RuntimeException exception) {
            this.problems.add("provider " + providerId + ": declare failed: " + exception);
            return blockEnd;
        }
        ProviderSlots slots = new ProviderSlots(provider, providerId);
        int newBlockEnd = this.layOutProviderValues(slots, declared, blockEnd);
        this.registerProviderSamplers(slots, declared);
        this.providers.add(slots);
        return newBlockEnd;
    }

    private int layOutProviderValues(ProviderSlots slots, ProviderDeclarations declared, int blockEnd) {
        for (Map.Entry<String, Type> entry : declared.valueTypes.entrySet()) {
            String name = entry.getKey();
            Type type = entry.getValue();
            String glslName = slots.glslName(name);
            if (AvelFrameLayout.contains(glslName) || this.declarations.containsKey(glslName)) {
                this.problems.add("provider " + slots.providerId + ": uniform " + glslName + " is already declared");
                continue;
            }
            blockEnd = align(blockEnd, type);
            Slot slot = new Slot(type, blockEnd, new float[type.componentCount]);
            slots.valueSlots.put(name, slot);
            this.declarations.put(glslName, type.glsl);
            this.providerValues.put(glslName, slot.value());
            blockEnd += type.sizeBytes;
        }
        return blockEnd;
    }

    private void registerProviderSamplers(ProviderSlots slots, ProviderDeclarations declared) {
        for (String name : declared.samplerNames) {
            String glslName = slots.glslName(name);
            boolean isTaken = AvelFrameLayout.contains(glslName) || this.declarations.containsKey(glslName) || this.samplers.containsKey(glslName);
            if (isTaken) {
                this.problems.add("provider " + slots.providerId + ": sampler " + glslName + " is already declared");
                continue;
            }
            slots.samplerGlslNames.put(name, glslName);
            //#if MC >= 26.3
            //$$ this.samplers.put(glslName, null);
            //#else
            this.samplers.put(glslName, UNBOUND_TEXTURE);
            //#endif
            if (declared.bufferSamplerNames.contains(name)) this.bufferSamplers.add(glslName);
        }
    }

    private static int align(int offset, Type type) {
        return (offset + type.alignmentBytes - 1) / type.alignmentBytes * type.alignmentBytes;
    }

    private enum BindingKind {
        VARIABLE("variable"),
        UNIFORM("uniform");

        final String propertyPrefix;

        BindingKind(String propertyPrefix) {
            this.propertyPrefix = propertyPrefix;
        }
    }

    private enum Type {
        FLOAT("float", 1, 4, 4),
        INT("int", 1, 4, 4),
        BOOL("bool", 1, 4, 4),
        VEC2("vec2", 2, 8, 8),
        VEC3("vec3", 3, 12, 16),
        VEC4("vec4", 4, 16, 16),
        MAT4("mat4", 16, 64, 16);

        final String glsl;
        final int componentCount;
        final int sizeBytes;
        final int alignmentBytes;

        Type(String glsl, int componentCount, int sizeBytes, int alignmentBytes) {
            this.glsl = glsl;
            this.componentCount = componentCount;
            this.sizeBytes = sizeBytes;
            this.alignmentBytes = alignmentBytes;
        }

        static Type forExpressionDeclaration(String glsl) {
            for (Type type : values()) {
                if (type != MAT4 && type.glsl.equals(glsl)) return type;
            }
            return null;
        }

        boolean isStoredAsInt() {
            return this == INT || this == BOOL;
        }
    }

    private static final class Binding {
        final String key;
        final String name;
        final Type type;
        final BindingKind kind;
        final float[] value;
        AvelExpression expression;
        int offset = NO_SLOT;
        boolean isOrdered;
        boolean isDisabledAfterFailure;

        Binding(String key, String name, Type type, BindingKind kind) {
            this.key = key;
            this.name = name;
            this.type = type;
            this.kind = kind;
            this.value = new float[type.componentCount];
        }
    }

    private record Slot(Type type, int offset, float[] value) {
    }

    private static final class ProviderDeclarations implements AvelUniformProvider.Declarations {
        final Map<String, Type> valueTypes = new LinkedHashMap<>();
        final List<String> samplerNames = new ArrayList<>();
        final Set<String> bufferSamplerNames = new HashSet<>();

        @Override
        public void floatValue(String name) {
            this.valueTypes.put(name, Type.FLOAT);
        }

        @Override
        public void intValue(String name) {
            this.valueTypes.put(name, Type.INT);
        }

        @Override
        public void vec2(String name) {
            this.valueTypes.put(name, Type.VEC2);
        }

        @Override
        public void vec3(String name) {
            this.valueTypes.put(name, Type.VEC3);
        }

        @Override
        public void vec4(String name) {
            this.valueTypes.put(name, Type.VEC4);
        }

        @Override
        public void mat4(String name) {
            this.valueTypes.put(name, Type.MAT4);
        }

        @Override
        public void sampler2D(String name) {
            this.samplerNames.add(name);
        }

        @Override
        public void samplerBuffer(String name) {
            this.samplerNames.add(name);
            this.bufferSamplerNames.add(name);
        }
    }

    private static final class ProviderSlots {
        final AvelUniformProvider provider;
        final String providerId;
        final String glslPrefix;
        final Map<String, Slot> valueSlots = new HashMap<>();
        final Map<String, String> samplerGlslNames = new HashMap<>();
        boolean hasReportedProblem;

        ProviderSlots(AvelUniformProvider provider, String providerId) {
            this.provider = provider;
            this.providerId = providerId;
            this.glslPrefix = provider.prefix();
        }

        String glslName(String declaredName) {
            return declaredName.startsWith(this.glslPrefix) ? declaredName : this.glslPrefix + declaredName;
        }

        void reportOnce(String message) {
            if (!this.hasReportedProblem) {
                this.hasReportedProblem = true;
                Avel.LOGGER.warn("Uniform provider {}: {}", this.providerId, message);
            }
        }
    }

    private final class SlotWriter implements AvelUniformProvider.Writer {
        ByteBuffer block;
        ProviderSlots provider;

        @Override
        public void floatValue(String name, float value) {
            Slot slot = this.slot(name, Type.FLOAT);
            if (slot != null) {
                slot.value()[0] = value;
                this.block.putFloat(slot.offset(), value);
            }
        }

        @Override
        public void intValue(String name, int value) {
            Slot slot = this.slot(name, Type.INT);
            if (slot != null) {
                slot.value()[0] = value;
                this.block.putInt(slot.offset(), value);
            }
        }

        @Override
        public void vec2(String name, Vector2fc value) {
            Slot slot = this.slot(name, Type.VEC2);
            if (slot != null) this.store(slot, value.x(), value.y());
        }

        @Override
        public void vec3(String name, Vector3fc value) {
            Slot slot = this.slot(name, Type.VEC3);
            if (slot != null) this.store(slot, value.x(), value.y(), value.z());
        }

        @Override
        public void vec4(String name, Vector4fc value) {
            Slot slot = this.slot(name, Type.VEC4);
            if (slot != null) this.store(slot, value.x(), value.y(), value.z(), value.w());
        }

        @Override
        public void mat4(String name, Matrix4fc value) {
            Slot slot = this.slot(name, Type.MAT4);
            if (slot != null) {
                value.get(slot.value());
                value.get(slot.offset(), this.block);
            }
        }

        @Override
        //#if MC >= 26.3
        //$$ public void sampler(String name, ChaosGpuTexture texture) {
        //#else
        public void sampler(String name, int textureId) {
        //#endif
            String glslName = this.provider.samplerGlslNames.get(name);
            if (glslName == null) {
                this.provider.reportOnce("write to undeclared sampler '" + name + "'");
                return;
            }
            //#if MC >= 26.3
            //$$ AvelCustomUniforms.this.samplers.put(glslName, texture);
            //#else
            AvelCustomUniforms.this.samplers.put(glslName, textureId);
            //#endif
        }

        private void store(Slot slot, float... components) {
            System.arraycopy(components, 0, slot.value(), 0, components.length);
            putFloats(this.block, slot.offset(), components);
        }

        private Slot slot(String name, Type type) {
            Slot slot = this.provider.valueSlots.get(name);
            if (slot == null || slot.type() != type) {
                this.provider.reportOnce("write to undeclared " + type.glsl + " uniform '" + name + "'");
                return null;
            }
            return slot;
        }
    }

    //#if MC >= 26.3
    //$$ private final Map<String, ChaosGpuTexture> samplers = new LinkedHashMap<>();
//$$
    //$$ public ChaosGpuTexture samplerTexture(String glslName) {
        //$$ return this.samplers.get(glslName);
    //$$ }
    //#else
    private final Map<String, Integer> samplers = new LinkedHashMap<>();

    public int samplerTexture(String glslName) {
        Integer textureId = this.samplers.get(glslName);
        return textureId == null ? UNBOUND_TEXTURE : textureId;
    }
    //#endif
}

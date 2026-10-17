package dev.elifian.avel.common.runtime.control.scene;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.control.AvelOverrideInfo;
import dev.elifian.avel.common.api.control.AvelSceneControl;
import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.api.control.AvelScope;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideClock;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideStack;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideTarget;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public final class AvelSceneControlImpl implements AvelSceneControl {
    private static final int SCENE_VALUE_COUNT = AvelSceneValue.values().length;
    private static final int VEC3_COMPONENTS = 3;
    private static final float NEUTRAL_FLOAT_BASE = 0.0f;
    private static final int NEUTRAL_INT_BASE = 0;
    private static final float UNUSED_COMPONENT = 0.0f;
    private static final float HALF_TURN = 0.5f;
    private static final String DYNAMIC_DESCRIPTION_KEY = "avel.overrides.value.dynamic";
    private static final String SCALAR_DESCRIPTION_FORMAT = "%.3f";
    private static final String VEC3_DESCRIPTION_FORMAT = "(%.2f, %.2f, %.2f)";
    private static final String SCOPE_DESCRIPTION_PREFIX = " (";

    private final AvelOverrideClock clock;
    private final Map<AvelSceneValue, AvelOverrideStack<OverrideSource>> stacks =
            new EnumMap<>(AvelSceneValue.class);
    private final boolean[] isOverriddenThisFrame = new boolean[SCENE_VALUE_COUNT];
    private final float[][] lastAppliedValues = new float[SCENE_VALUE_COUNT][VEC3_COMPONENTS];
    private final boolean[] isAppliedThisFrame = new boolean[SCENE_VALUE_COUNT];

    public AvelSceneControlImpl(AvelOverrideClock clock) {
        this.clock = clock;
    }

    @Override
    public void setFloat(AvelOverride override, AvelSceneValue value, float data) {
        setFloat(override, AvelScope.EVERYWHERE, value, data);
    }

    @Override
    public void setInt(AvelOverride override, AvelSceneValue value, int data) {
        setInt(override, AvelScope.EVERYWHERE, value, data);
    }

    @Override
    public void setVec3(AvelOverride override, AvelSceneValue value, Vector3fc data) {
        setVec3(override, AvelScope.EVERYWHERE, value, data);
    }

    @Override
    public void setTexture(AvelOverride override, AvelSceneValue value, ResourceLocation texture) {
        setTexture(override, AvelScope.EVERYWHERE, value, texture);
    }

    @Override
    public void setDynamic(AvelOverride override, AvelSceneValue value, AvelSceneSupplier supplier) {
        addOverride(override, AvelScope.EVERYWHERE, value, value.type(), null, supplier);
    }

    @Override
    public void clear(String owner, AvelSceneValue value) {
        AvelOverrideStack<OverrideSource> stack = this.stacks.get(value);
        if (stack != null) {
            stack.release(owner, this.clock.liveMillis());
        }
    }

    @Override
    public AvelSceneControl within(AvelScope scope) {
        return new ScopedView(scope);
    }

    public void clearAll(String owner) {
        long nowMillis = this.clock.liveMillis();
        for (AvelOverrideStack<OverrideSource> stack : this.stacks.values()) {
            stack.release(owner, nowMillis);
        }
    }

    @Override
    public boolean isOverridden(AvelSceneValue value) {
        return this.isOverriddenThisFrame[value.ordinal()];
    }

    @Override
    public float currentFloat(AvelSceneValue value) {
        if (!this.isAppliedThisFrame[value.ordinal()]) {
            return applyFloat(value, NEUTRAL_FLOAT_BASE);
        }
        return this.lastAppliedValues[value.ordinal()][0];
    }

    @Override
    public int currentInt(AvelSceneValue value) {
        if (!this.isAppliedThisFrame[value.ordinal()]) {
            return applyInt(value, NEUTRAL_INT_BASE);
        }
        return Math.round(this.lastAppliedValues[value.ordinal()][0]);
    }

    @Override
    public Vector3f currentVec3(AvelSceneValue value, Vector3f target) {
        float[] lastApplied = this.lastAppliedValues[value.ordinal()];
        if (!this.isAppliedThisFrame[value.ordinal()]) {
            Arrays.fill(lastApplied, 0.0f);
            applyVec3(value, lastApplied);
        }
        return target.set(lastApplied[0], lastApplied[1], lastApplied[2]);
    }

    @Override
    public ResourceLocation currentTexture(AvelSceneValue value) {
        return texture(value);
    }

    public void beginFrame(float partialTick, AvelScope.Camera camera) {
        long nowMillis = this.clock.snapFrameMillis();
        long frameDeltaMillis = this.clock.frameDeltaMillis();
        for (Map.Entry<AvelSceneValue, AvelOverrideStack<OverrideSource>> valueStack : this.stacks.entrySet()) {
            AvelSceneValue value = valueStack.getKey();
            AvelOverrideStack<OverrideSource> stack = valueStack.getValue();
            stack.pruneExpired(nowMillis);
            stack.updateScopeWeights(camera, frameDeltaMillis);
            sampleDynamicSuppliers(value, stack, partialTick);
            this.isOverriddenThisFrame[value.ordinal()] = hasVisibleSampledOverride(stack, nowMillis);
        }
        Arrays.fill(this.isAppliedThisFrame, false);
    }

    public float applyFloat(AvelSceneValue value, float base) {
        float result = base;
        if (this.isOverriddenThisFrame[value.ordinal()]) {
            result = blendFloatOverrides(value, base);
        }
        rememberAppliedValue(value, result, UNUSED_COMPONENT, UNUSED_COMPONENT);
        return result;
    }

    public int applyInt(AvelSceneValue value, int base) {
        int result = base;
        if (findWinningSampledValue(value) instanceof float[] winningValue) {
            result = Math.round(winningValue[0]);
        }
        rememberAppliedValue(value, result, UNUSED_COMPONENT, UNUSED_COMPONENT);
        return result;
    }

    public float[] applyVec3(AvelSceneValue value, float[] color) {
        if (this.isOverriddenThisFrame[value.ordinal()]) {
            blendVec3OverridesInto(value, color);
        }
        rememberAppliedValue(value, color[0], color[1], color[2]);
        return color;
    }

    public ResourceLocation texture(AvelSceneValue value) {
        if (findWinningSampledValue(value) instanceof ResourceLocation texture) {
            return texture;
        }
        return null;
    }

    public void collect(List<AvelOverrideInfo> into) {
        long nowMillis = this.clock.frameMillis();
        this.stacks.forEach((value, stack) -> collectOverrideInfos(value, stack, nowMillis, into));
    }

    private void setFloat(AvelOverride override, AvelScope scope, AvelSceneValue value, float data) {
        addOverride(override, scope, value, AvelSceneValue.Type.FLOAT, new float[] {data}, null);
    }

    private void setInt(AvelOverride override, AvelScope scope, AvelSceneValue value, int data) {
        addOverride(override, scope, value, AvelSceneValue.Type.INT, new float[] {data}, null);
    }

    private void setVec3(AvelOverride override, AvelScope scope, AvelSceneValue value, Vector3fc data) {
        addOverride(override, scope, value, AvelSceneValue.Type.VEC3, toComponents(data), null);
    }

    private void setTexture(AvelOverride override, AvelScope scope, AvelSceneValue value,
            ResourceLocation texture) {
        if (texture == null) {
            throw new IllegalArgumentException("texture must not be null; use clear()");
        }
        addOverride(override, scope, value, AvelSceneValue.Type.TEXTURE, texture, null);
    }

    private void clear(String owner, AvelScope scope, AvelSceneValue value) {
        AvelOverrideStack<OverrideSource> stack = this.stacks.get(value);
        if (stack != null) {
            stack.release(owner, scope, this.clock.liveMillis());
        }
    }

    private void addOverride(AvelOverride override, AvelScope scope, AvelSceneValue value,
            AvelSceneValue.Type type, Object constantValue, AvelSceneSupplier supplier) {
        if (value.type() != type) {
            throw new IllegalArgumentException(value + " expects " + value.type() + ", got " + type);
        }
        AvelOverrideStack<OverrideSource> stack = this.stacks.computeIfAbsent(value,
                key -> new AvelOverrideStack<>(new AvelOverrideTarget(AvelOverrideInfo.Kind.SCENE, key.name())));
        long sequence = this.clock.nextSequenceForNewOverride(override.owner(), stack.target());
        stack.put(override, scope, new OverrideSource(constantValue, supplier), this.clock.liveMillis(), sequence);
        boolean isUnscopedConstantOfAcceptedOwner = constantValue != null && scope == AvelScope.EVERYWHERE
                && this.clock.isAccepted(override.owner(), stack.target());
        if (isUnscopedConstantOfAcceptedOwner) {
            markOverriddenBeforeNextFrame(value);
        }
    }

    private void markOverriddenBeforeNextFrame(AvelSceneValue value) {
        this.isOverriddenThisFrame[value.ordinal()] = true;
    }

    private void sampleDynamicSuppliers(AvelSceneValue value, AvelOverrideStack<OverrideSource> stack,
            float partialTick) {
        for (AvelOverrideStack.Entry<OverrideSource> entry : stack.entriesInBlendOrder()) {
            OverrideSource source = entry.value;
            if (source.isDynamic()) {
                source.sampledValue = sampleSupplier(value, entry.owner(), source.supplier, partialTick);
            }
        }
    }

    private boolean hasVisibleSampledOverride(AvelOverrideStack<OverrideSource> stack, long nowMillis) {
        for (AvelOverrideStack.Entry<OverrideSource> entry : stack.entriesInBlendOrder()) {
            if (isVisibleSampledOverride(stack, entry, nowMillis)) {
                return true;
            }
        }
        return false;
    }

    private boolean isVisibleSampledOverride(AvelOverrideStack<OverrideSource> stack,
            AvelOverrideStack.Entry<OverrideSource> entry, long nowMillis) {
        return entry.value.sampledValue != null && this.clock.isAccepted(entry.owner(), stack.target())
                && entry.isVisible(nowMillis);
    }

    private float blendFloatOverrides(AvelSceneValue value, float base) {
        long nowMillis = this.clock.frameMillis();
        boolean isAngle = value == AvelSceneValue.CELESTIAL_ANGLE;
        float result = base;
        AvelOverrideStack<OverrideSource> stack = this.stacks.get(value);
        for (AvelOverrideStack.Entry<OverrideSource> entry : stack.entriesInBlendOrder()) {
            if (!(entry.value.sampledValue instanceof float[] overrideValue)
                    || !this.clock.isAccepted(entry.owner(), stack.target())) {
                continue;
            }
            float weight = entry.weight(nowMillis);
            if (isAngle) {
                result = mixAngleAlongShortestArc(result, overrideValue[0], weight);
            } else {
                result = mixLinear(result, overrideValue[0], weight);
            }
        }
        return result;
    }

    private void blendVec3OverridesInto(AvelSceneValue value, float[] color) {
        long nowMillis = this.clock.frameMillis();
        AvelOverrideStack<OverrideSource> stack = this.stacks.get(value);
        for (AvelOverrideStack.Entry<OverrideSource> entry : stack.entriesInBlendOrder()) {
            if (!(entry.value.sampledValue instanceof float[] overrideColor) || overrideColor.length < VEC3_COMPONENTS
                    || !this.clock.isAccepted(entry.owner(), stack.target())) {
                continue;
            }
            float weight = entry.weight(nowMillis);
            for (int i = 0; i < VEC3_COMPONENTS; i++) {
                color[i] = mixLinear(color[i], overrideColor[i], weight);
            }
        }
    }

    private Object findWinningSampledValue(AvelSceneValue value) {
        if (!this.isOverriddenThisFrame[value.ordinal()]) {
            return null;
        }
        long nowMillis = this.clock.frameMillis();
        AvelOverrideStack<OverrideSource> stack = this.stacks.get(value);
        List<AvelOverrideStack.Entry<OverrideSource>> entries = stack.entriesInBlendOrder();
        for (int i = entries.size() - 1; i >= 0; i--) {
            AvelOverrideStack.Entry<OverrideSource> entry = entries.get(i);
            if (isVisibleSampledOverride(stack, entry, nowMillis)) {
                return entry.value.sampledValue;
            }
        }
        return null;
    }

    private void rememberAppliedValue(AvelSceneValue value, float x, float y, float z) {
        float[] lastApplied = this.lastAppliedValues[value.ordinal()];
        this.isAppliedThisFrame[value.ordinal()] = true;
        lastApplied[0] = x;
        lastApplied[1] = y;
        lastApplied[2] = z;
    }

    private void collectOverrideInfos(AvelSceneValue value, AvelOverrideStack<OverrideSource> stack, long nowMillis,
            List<AvelOverrideInfo> into) {
        AvelOverrideStack.Entry<OverrideSource> winner = stack.findWinner(nowMillis, this.clock.overrideFilter());
        boolean isBlended = isBlendedType(value.type());
        stack.forEachFromHighestPrecedence(entry -> into.add(new AvelOverrideInfo(entry.owner(),
                AvelOverrideInfo.Kind.SCENE, value.name(), describeScoped(entry), entry.priority(),
                entry.weight(nowMillis),
                entry.remainingMillis(nowMillis), isEffective(stack, entry, winner, isBlended, nowMillis))));
    }

    private boolean isEffective(AvelOverrideStack<OverrideSource> stack,
            AvelOverrideStack.Entry<OverrideSource> entry,
            AvelOverrideStack.Entry<OverrideSource> winner, boolean isBlended, long nowMillis) {
        if (!this.clock.isAccepted(entry.owner(), stack.target())) {
            return false;
        }
        if (isBlended) {
            return entry.isVisible(nowMillis);
        }
        return entry == winner;
    }

    private static boolean isBlendedType(AvelSceneValue.Type type) {
        return type == AvelSceneValue.Type.FLOAT || type == AvelSceneValue.Type.VEC3;
    }

    private static float mixLinear(float from, float to, float weight) {
        return from + (to - from) * weight;
    }

    private static float mixAngleAlongShortestArc(float fromTurns, float toTurns, float weight) {
        float shortestDelta = wrapToHalfTurn(toTurns - fromTurns);
        return fractionalTurn(fromTurns + shortestDelta * weight);
    }

    private static float wrapToHalfTurn(float deltaTurns) {
        return deltaTurns - (float) Math.floor(deltaTurns + HALF_TURN);
    }

    private static float fractionalTurn(float turns) {
        return turns - (float) Math.floor(turns);
    }

    private static Object sampleSupplier(AvelSceneValue value, String owner, AvelSceneSupplier supplier,
            float partialTick) {
        Object supplied;
        try {
            supplied = supplier.get(value, partialTick);
        } catch (RuntimeException exception) {
            Avel.LOGGER.error("Scene supplier of {} for {} failed", owner, value, exception);
            return null;
        }
        if (supplied == null) {
            return null;
        }
        Object sampled = convertSuppliedValue(value.type(), supplied);
        if (sampled == null) {
            Avel.LOGGER.error("Scene supplier of {} for {} returned unsupported {}", owner, value,
                    supplied.getClass().getSimpleName());
        }
        return sampled;
    }

    private static Object convertSuppliedValue(AvelSceneValue.Type type, Object supplied) {
        return switch (type) {
            case FLOAT, INT -> supplied instanceof Number number ? new float[] {number.floatValue()} : null;
            case VEC3 -> supplied instanceof Vector3fc vector ? toComponents(vector) : null;
            case TEXTURE -> supplied instanceof ResourceLocation ? supplied : null;
        };
    }

    private static float[] toComponents(Vector3fc vector) {
        return new float[] {vector.x(), vector.y(), vector.z()};
    }

    private static Component describeOverride(OverrideSource source) {
        if (source.isDynamic()) {
            return Component.translatable(DYNAMIC_DESCRIPTION_KEY);
        }
        if (!(source.constantValue instanceof float[] components)) {
            return Component.literal(String.valueOf(source.constantValue));
        }
        if (components.length == 1) {
            return Component.literal(String.format(Locale.ROOT, SCALAR_DESCRIPTION_FORMAT, components[0]));
        }
        return Component.literal(String.format(Locale.ROOT, VEC3_DESCRIPTION_FORMAT, components[0], components[1],
                components[2]));
    }

    private static Component describeScoped(AvelOverrideStack.Entry<OverrideSource> entry) {
        Component description = describeOverride(entry.value);
        if (entry.scope == AvelScope.EVERYWHERE) {
            return description;
        }
        return Component.empty().append(description).append(SCOPE_DESCRIPTION_PREFIX + entry.scope.describe() + ")");
    }

    private static final class OverrideSource {
        private final Object constantValue;
        private final AvelSceneSupplier supplier;
        private Object sampledValue;

        OverrideSource(Object constantValue, AvelSceneSupplier supplier) {
            this.constantValue = constantValue;
            this.supplier = supplier;
            this.sampledValue = constantValue;
        }

        boolean isDynamic() {
            return this.supplier != null;
        }
    }

    private final class ScopedView implements AvelSceneControl {
        private final AvelScope scope;

        ScopedView(AvelScope scope) {
            this.scope = Objects.requireNonNull(scope, "scope");
        }

        @Override
        public void setFloat(AvelOverride override, AvelSceneValue value, float data) {
            AvelSceneControlImpl.this.setFloat(override, this.scope, value, data);
        }

        @Override
        public void setInt(AvelOverride override, AvelSceneValue value, int data) {
            AvelSceneControlImpl.this.setInt(override, this.scope, value, data);
        }

        @Override
        public void setVec3(AvelOverride override, AvelSceneValue value, Vector3fc data) {
            AvelSceneControlImpl.this.setVec3(override, this.scope, value, data);
        }

        @Override
        public void setTexture(AvelOverride override, AvelSceneValue value, ResourceLocation texture) {
            AvelSceneControlImpl.this.setTexture(override, this.scope, value, texture);
        }

        @Override
        public void setDynamic(AvelOverride override, AvelSceneValue value, AvelSceneSupplier supplier) {
            addOverride(override, this.scope, value, value.type(), null, supplier);
        }

        @Override
        public void clear(String owner, AvelSceneValue value) {
            AvelSceneControlImpl.this.clear(owner, this.scope, value);
        }

        @Override
        public AvelSceneControl within(AvelScope innerScope) {
            return new ScopedView(this.scope.and(innerScope));
        }

        @Override
        public boolean isOverridden(AvelSceneValue value) {
            return AvelSceneControlImpl.this.isOverridden(value);
        }

        @Override
        public float currentFloat(AvelSceneValue value) {
            return AvelSceneControlImpl.this.currentFloat(value);
        }

        @Override
        public int currentInt(AvelSceneValue value) {
            return AvelSceneControlImpl.this.currentInt(value);
        }

        @Override
        public Vector3f currentVec3(AvelSceneValue value, Vector3f target) {
            return AvelSceneControlImpl.this.currentVec3(value, target);
        }

        @Override
        public ResourceLocation currentTexture(AvelSceneValue value) {
            return AvelSceneControlImpl.this.currentTexture(value);
        }
    }
}

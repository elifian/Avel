package dev.elifian.chaoslumen.common.runtime.control.scene;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.control.LumenOverrideInfo;
import dev.elifian.chaoslumen.common.api.control.LumenSceneControl;
import dev.elifian.chaoslumen.common.api.control.LumenSceneValue;
import dev.elifian.chaoslumen.common.api.control.LumenScope;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideClock;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideStack;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideTarget;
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

public final class LumenSceneControlImpl implements LumenSceneControl {
    private static final int SCENE_VALUE_COUNT = LumenSceneValue.values().length;
    private static final int VEC3_COMPONENTS = 3;
    private static final float NEUTRAL_FLOAT_BASE = 0.0f;
    private static final int NEUTRAL_INT_BASE = 0;
    private static final float UNUSED_COMPONENT = 0.0f;
    private static final float HALF_TURN = 0.5f;
    private static final String DYNAMIC_DESCRIPTION_KEY = "chaoslumen.overrides.value.dynamic";
    private static final String SCALAR_DESCRIPTION_FORMAT = "%.3f";
    private static final String VEC3_DESCRIPTION_FORMAT = "(%.2f, %.2f, %.2f)";
    private static final String SCOPE_DESCRIPTION_PREFIX = " (";

    private final LumenOverrideClock clock;
    private final Map<LumenSceneValue, LumenOverrideStack<OverrideSource>> stacks =
            new EnumMap<>(LumenSceneValue.class);
    private final boolean[] isOverriddenThisFrame = new boolean[SCENE_VALUE_COUNT];
    private final float[][] lastAppliedValues = new float[SCENE_VALUE_COUNT][VEC3_COMPONENTS];
    private final boolean[] isAppliedThisFrame = new boolean[SCENE_VALUE_COUNT];

    public LumenSceneControlImpl(LumenOverrideClock clock) {
        this.clock = clock;
    }

    @Override
    public void setFloat(LumenOverride override, LumenSceneValue value, float data) {
        setFloat(override, LumenScope.EVERYWHERE, value, data);
    }

    @Override
    public void setInt(LumenOverride override, LumenSceneValue value, int data) {
        setInt(override, LumenScope.EVERYWHERE, value, data);
    }

    @Override
    public void setVec3(LumenOverride override, LumenSceneValue value, Vector3fc data) {
        setVec3(override, LumenScope.EVERYWHERE, value, data);
    }

    @Override
    public void setTexture(LumenOverride override, LumenSceneValue value, ResourceLocation texture) {
        setTexture(override, LumenScope.EVERYWHERE, value, texture);
    }

    @Override
    public void setDynamic(LumenOverride override, LumenSceneValue value, LumenSceneSupplier supplier) {
        addOverride(override, LumenScope.EVERYWHERE, value, value.type(), null, supplier);
    }

    @Override
    public void clear(String owner, LumenSceneValue value) {
        LumenOverrideStack<OverrideSource> stack = this.stacks.get(value);
        if (stack != null) {
            stack.release(owner, this.clock.liveMillis());
        }
    }

    @Override
    public LumenSceneControl within(LumenScope scope) {
        return new ScopedView(scope);
    }

    public void clearAll(String owner) {
        long nowMillis = this.clock.liveMillis();
        for (LumenOverrideStack<OverrideSource> stack : this.stacks.values()) {
            stack.release(owner, nowMillis);
        }
    }

    @Override
    public boolean isOverridden(LumenSceneValue value) {
        return this.isOverriddenThisFrame[value.ordinal()];
    }

    @Override
    public float currentFloat(LumenSceneValue value) {
        if (!this.isAppliedThisFrame[value.ordinal()]) {
            return applyFloat(value, NEUTRAL_FLOAT_BASE);
        }
        return this.lastAppliedValues[value.ordinal()][0];
    }

    @Override
    public int currentInt(LumenSceneValue value) {
        if (!this.isAppliedThisFrame[value.ordinal()]) {
            return applyInt(value, NEUTRAL_INT_BASE);
        }
        return Math.round(this.lastAppliedValues[value.ordinal()][0]);
    }

    @Override
    public Vector3f currentVec3(LumenSceneValue value, Vector3f target) {
        float[] lastApplied = this.lastAppliedValues[value.ordinal()];
        if (!this.isAppliedThisFrame[value.ordinal()]) {
            Arrays.fill(lastApplied, 0.0f);
            applyVec3(value, lastApplied);
        }
        return target.set(lastApplied[0], lastApplied[1], lastApplied[2]);
    }

    @Override
    public ResourceLocation currentTexture(LumenSceneValue value) {
        return texture(value);
    }

    public void beginFrame(float partialTick, LumenScope.Camera camera) {
        long nowMillis = this.clock.snapFrameMillis();
        long frameDeltaMillis = this.clock.frameDeltaMillis();
        for (Map.Entry<LumenSceneValue, LumenOverrideStack<OverrideSource>> valueStack : this.stacks.entrySet()) {
            LumenSceneValue value = valueStack.getKey();
            LumenOverrideStack<OverrideSource> stack = valueStack.getValue();
            stack.pruneExpired(nowMillis);
            stack.updateScopeWeights(camera, frameDeltaMillis);
            sampleDynamicSuppliers(value, stack, partialTick);
            this.isOverriddenThisFrame[value.ordinal()] = hasVisibleSampledOverride(stack, nowMillis);
        }
        Arrays.fill(this.isAppliedThisFrame, false);
    }

    public float applyFloat(LumenSceneValue value, float base) {
        float result = base;
        if (this.isOverriddenThisFrame[value.ordinal()]) {
            result = blendFloatOverrides(value, base);
        }
        rememberAppliedValue(value, result, UNUSED_COMPONENT, UNUSED_COMPONENT);
        return result;
    }

    public int applyInt(LumenSceneValue value, int base) {
        int result = base;
        if (findWinningSampledValue(value) instanceof float[] winningValue) {
            result = Math.round(winningValue[0]);
        }
        rememberAppliedValue(value, result, UNUSED_COMPONENT, UNUSED_COMPONENT);
        return result;
    }

    public float[] applyVec3(LumenSceneValue value, float[] color) {
        if (this.isOverriddenThisFrame[value.ordinal()]) {
            blendVec3OverridesInto(value, color);
        }
        rememberAppliedValue(value, color[0], color[1], color[2]);
        return color;
    }

    public ResourceLocation texture(LumenSceneValue value) {
        if (findWinningSampledValue(value) instanceof ResourceLocation texture) {
            return texture;
        }
        return null;
    }

    public void collect(List<LumenOverrideInfo> into) {
        long nowMillis = this.clock.frameMillis();
        this.stacks.forEach((value, stack) -> collectOverrideInfos(value, stack, nowMillis, into));
    }

    private void setFloat(LumenOverride override, LumenScope scope, LumenSceneValue value, float data) {
        addOverride(override, scope, value, LumenSceneValue.Type.FLOAT, new float[] {data}, null);
    }

    private void setInt(LumenOverride override, LumenScope scope, LumenSceneValue value, int data) {
        addOverride(override, scope, value, LumenSceneValue.Type.INT, new float[] {data}, null);
    }

    private void setVec3(LumenOverride override, LumenScope scope, LumenSceneValue value, Vector3fc data) {
        addOverride(override, scope, value, LumenSceneValue.Type.VEC3, toComponents(data), null);
    }

    private void setTexture(LumenOverride override, LumenScope scope, LumenSceneValue value,
            ResourceLocation texture) {
        if (texture == null) {
            throw new IllegalArgumentException("texture must not be null; use clear()");
        }
        addOverride(override, scope, value, LumenSceneValue.Type.TEXTURE, texture, null);
    }

    private void clear(String owner, LumenScope scope, LumenSceneValue value) {
        LumenOverrideStack<OverrideSource> stack = this.stacks.get(value);
        if (stack != null) {
            stack.release(owner, scope, this.clock.liveMillis());
        }
    }

    private void addOverride(LumenOverride override, LumenScope scope, LumenSceneValue value,
            LumenSceneValue.Type type, Object constantValue, LumenSceneSupplier supplier) {
        if (value.type() != type) {
            throw new IllegalArgumentException(value + " expects " + value.type() + ", got " + type);
        }
        LumenOverrideStack<OverrideSource> stack = this.stacks.computeIfAbsent(value,
                key -> new LumenOverrideStack<>(new LumenOverrideTarget(LumenOverrideInfo.Kind.SCENE, key.name())));
        long sequence = this.clock.nextSequenceForNewOverride(override.owner(), stack.target());
        stack.put(override, scope, new OverrideSource(constantValue, supplier), this.clock.liveMillis(), sequence);
        boolean isUnscopedConstantOfAcceptedOwner = constantValue != null && scope == LumenScope.EVERYWHERE
                && this.clock.isAccepted(override.owner(), stack.target());
        if (isUnscopedConstantOfAcceptedOwner) {
            markOverriddenBeforeNextFrame(value);
        }
    }

    private void markOverriddenBeforeNextFrame(LumenSceneValue value) {
        this.isOverriddenThisFrame[value.ordinal()] = true;
    }

    private void sampleDynamicSuppliers(LumenSceneValue value, LumenOverrideStack<OverrideSource> stack,
            float partialTick) {
        for (LumenOverrideStack.Entry<OverrideSource> entry : stack.entriesInBlendOrder()) {
            OverrideSource source = entry.value;
            if (source.isDynamic()) {
                source.sampledValue = sampleSupplier(value, entry.owner(), source.supplier, partialTick);
            }
        }
    }

    private boolean hasVisibleSampledOverride(LumenOverrideStack<OverrideSource> stack, long nowMillis) {
        for (LumenOverrideStack.Entry<OverrideSource> entry : stack.entriesInBlendOrder()) {
            if (isVisibleSampledOverride(stack, entry, nowMillis)) {
                return true;
            }
        }
        return false;
    }

    private boolean isVisibleSampledOverride(LumenOverrideStack<OverrideSource> stack,
            LumenOverrideStack.Entry<OverrideSource> entry, long nowMillis) {
        return entry.value.sampledValue != null && this.clock.isAccepted(entry.owner(), stack.target())
                && entry.isVisible(nowMillis);
    }

    private float blendFloatOverrides(LumenSceneValue value, float base) {
        long nowMillis = this.clock.frameMillis();
        boolean isAngle = value == LumenSceneValue.CELESTIAL_ANGLE;
        float result = base;
        LumenOverrideStack<OverrideSource> stack = this.stacks.get(value);
        for (LumenOverrideStack.Entry<OverrideSource> entry : stack.entriesInBlendOrder()) {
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

    private void blendVec3OverridesInto(LumenSceneValue value, float[] color) {
        long nowMillis = this.clock.frameMillis();
        LumenOverrideStack<OverrideSource> stack = this.stacks.get(value);
        for (LumenOverrideStack.Entry<OverrideSource> entry : stack.entriesInBlendOrder()) {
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

    private Object findWinningSampledValue(LumenSceneValue value) {
        if (!this.isOverriddenThisFrame[value.ordinal()]) {
            return null;
        }
        long nowMillis = this.clock.frameMillis();
        LumenOverrideStack<OverrideSource> stack = this.stacks.get(value);
        List<LumenOverrideStack.Entry<OverrideSource>> entries = stack.entriesInBlendOrder();
        for (int i = entries.size() - 1; i >= 0; i--) {
            LumenOverrideStack.Entry<OverrideSource> entry = entries.get(i);
            if (isVisibleSampledOverride(stack, entry, nowMillis)) {
                return entry.value.sampledValue;
            }
        }
        return null;
    }

    private void rememberAppliedValue(LumenSceneValue value, float x, float y, float z) {
        float[] lastApplied = this.lastAppliedValues[value.ordinal()];
        this.isAppliedThisFrame[value.ordinal()] = true;
        lastApplied[0] = x;
        lastApplied[1] = y;
        lastApplied[2] = z;
    }

    private void collectOverrideInfos(LumenSceneValue value, LumenOverrideStack<OverrideSource> stack, long nowMillis,
            List<LumenOverrideInfo> into) {
        LumenOverrideStack.Entry<OverrideSource> winner = stack.findWinner(nowMillis, this.clock.overrideFilter());
        boolean isBlended = isBlendedType(value.type());
        stack.forEachFromHighestPrecedence(entry -> into.add(new LumenOverrideInfo(entry.owner(),
                LumenOverrideInfo.Kind.SCENE, value.name(), describeScoped(entry), entry.priority(),
                entry.weight(nowMillis),
                entry.remainingMillis(nowMillis), isEffective(stack, entry, winner, isBlended, nowMillis))));
    }

    private boolean isEffective(LumenOverrideStack<OverrideSource> stack,
            LumenOverrideStack.Entry<OverrideSource> entry,
            LumenOverrideStack.Entry<OverrideSource> winner, boolean isBlended, long nowMillis) {
        if (!this.clock.isAccepted(entry.owner(), stack.target())) {
            return false;
        }
        if (isBlended) {
            return entry.isVisible(nowMillis);
        }
        return entry == winner;
    }

    private static boolean isBlendedType(LumenSceneValue.Type type) {
        return type == LumenSceneValue.Type.FLOAT || type == LumenSceneValue.Type.VEC3;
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

    private static Object sampleSupplier(LumenSceneValue value, String owner, LumenSceneSupplier supplier,
            float partialTick) {
        Object supplied;
        try {
            supplied = supplier.get(value, partialTick);
        } catch (RuntimeException exception) {
            ChaosLumen.LOGGER.error("Scene supplier of {} for {} failed", owner, value, exception);
            return null;
        }
        if (supplied == null) {
            return null;
        }
        Object sampled = convertSuppliedValue(value.type(), supplied);
        if (sampled == null) {
            ChaosLumen.LOGGER.error("Scene supplier of {} for {} returned unsupported {}", owner, value,
                    supplied.getClass().getSimpleName());
        }
        return sampled;
    }

    private static Object convertSuppliedValue(LumenSceneValue.Type type, Object supplied) {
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

    private static Component describeScoped(LumenOverrideStack.Entry<OverrideSource> entry) {
        Component description = describeOverride(entry.value);
        if (entry.scope == LumenScope.EVERYWHERE) {
            return description;
        }
        return Component.empty().append(description).append(SCOPE_DESCRIPTION_PREFIX + entry.scope.describe() + ")");
    }

    private static final class OverrideSource {
        private final Object constantValue;
        private final LumenSceneSupplier supplier;
        private Object sampledValue;

        OverrideSource(Object constantValue, LumenSceneSupplier supplier) {
            this.constantValue = constantValue;
            this.supplier = supplier;
            this.sampledValue = constantValue;
        }

        boolean isDynamic() {
            return this.supplier != null;
        }
    }

    private final class ScopedView implements LumenSceneControl {
        private final LumenScope scope;

        ScopedView(LumenScope scope) {
            this.scope = Objects.requireNonNull(scope, "scope");
        }

        @Override
        public void setFloat(LumenOverride override, LumenSceneValue value, float data) {
            LumenSceneControlImpl.this.setFloat(override, this.scope, value, data);
        }

        @Override
        public void setInt(LumenOverride override, LumenSceneValue value, int data) {
            LumenSceneControlImpl.this.setInt(override, this.scope, value, data);
        }

        @Override
        public void setVec3(LumenOverride override, LumenSceneValue value, Vector3fc data) {
            LumenSceneControlImpl.this.setVec3(override, this.scope, value, data);
        }

        @Override
        public void setTexture(LumenOverride override, LumenSceneValue value, ResourceLocation texture) {
            LumenSceneControlImpl.this.setTexture(override, this.scope, value, texture);
        }

        @Override
        public void setDynamic(LumenOverride override, LumenSceneValue value, LumenSceneSupplier supplier) {
            addOverride(override, this.scope, value, value.type(), null, supplier);
        }

        @Override
        public void clear(String owner, LumenSceneValue value) {
            LumenSceneControlImpl.this.clear(owner, this.scope, value);
        }

        @Override
        public LumenSceneControl within(LumenScope innerScope) {
            return new ScopedView(this.scope.and(innerScope));
        }

        @Override
        public boolean isOverridden(LumenSceneValue value) {
            return LumenSceneControlImpl.this.isOverridden(value);
        }

        @Override
        public float currentFloat(LumenSceneValue value) {
            return LumenSceneControlImpl.this.currentFloat(value);
        }

        @Override
        public int currentInt(LumenSceneValue value) {
            return LumenSceneControlImpl.this.currentInt(value);
        }

        @Override
        public Vector3f currentVec3(LumenSceneValue value, Vector3f target) {
            return LumenSceneControlImpl.this.currentVec3(value, target);
        }

        @Override
        public ResourceLocation currentTexture(LumenSceneValue value) {
            return LumenSceneControlImpl.this.currentTexture(value);
        }
    }
}

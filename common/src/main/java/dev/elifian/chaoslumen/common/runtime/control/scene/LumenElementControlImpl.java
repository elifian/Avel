package dev.elifian.chaoslumen.common.runtime.control.scene;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.control.LumenElementControl;
import dev.elifian.chaoslumen.common.api.control.LumenElementMode;
import dev.elifian.chaoslumen.common.api.control.LumenElementRenderer;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.control.LumenOverrideInfo;
import dev.elifian.chaoslumen.common.api.control.LumenSceneValue;
import dev.elifian.chaoslumen.common.api.control.LumenScope;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.profiler.LumenProfileKind;
import dev.elifian.chaoslumen.common.profiler.LumenProfiler;
import dev.elifian.chaoslumen.common.runtime.control.LumenEvents;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideClock;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideStack;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideTarget;
import dev.elifian.chaoslumen.common.world.LumenFrameInput;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.client.Camera;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4fc;

public final class LumenElementControlImpl implements LumenElementControl {
    private static final LumenSkyElement[] ELEMENTS = LumenSkyElement.values();
    private static final float NEUTRAL_TINT = 1.0f;
    private static final String MODE_KEY_PREFIX = "chaoslumen.overrides.value.mode.";
    private static final String PACK_SHADED_SUFFIX = "_pack_shaded";
    private static final String UNSHADED_SUFFIX = "_unshaded";
    private static final String SCOPE_DESCRIPTION_PREFIX = " (";

    private final LumenOverrideClock clock;
    private final LumenSceneControlImpl scene;
    private final Consumer<String> problemReporter;
    private final Map<LumenSkyElement, ElementOverrides> overridesByElement = new EnumMap<>(LumenSkyElement.class);
    private final RenderContext renderContext = new RenderContext();

    public LumenElementControlImpl(LumenOverrideClock clock, LumenSceneControlImpl scene,
            Consumer<String> problemReporter) {
        this.clock = clock;
        this.scene = scene;
        this.problemReporter = problemReporter;
        for (LumenSkyElement element : ELEMENTS) {
            this.overridesByElement.put(element, new ElementOverrides(element));
        }
    }

    @Override
    public void setMode(LumenOverride override, LumenSkyElement element, LumenElementMode mode) {
        setMode(override, LumenScope.EVERYWHERE, element, mode);
    }

    @Override
    public void setRenderer(LumenOverride override, LumenSkyElement element, LumenElementRenderer renderer,
            boolean packShaded) {
        setRenderer(override, LumenScope.EVERYWHERE, element, renderer, packShaded);
    }

    @Override
    public void clear(String owner, LumenSkyElement element) {
        this.overridesByElement.get(element).stack.release(owner, this.clock.liveMillis());
    }

    @Override
    public LumenElementControl within(LumenScope scope) {
        return new ScopedView(scope);
    }

    public void clearAll(String owner) {
        long nowMillis = this.clock.liveMillis();
        for (ElementOverrides overrides : this.overridesByElement.values()) {
            overrides.stack.release(owner, nowMillis);
        }
    }

    @Override
    public LumenElementMode currentMode(LumenSkyElement element) {
        return this.overridesByElement.get(element).mode;
    }

    public void beginFrame(LumenEvents events, LumenScope.Camera camera) {
        long nowMillis = this.clock.frameMillis();
        long frameDeltaMillis = this.clock.frameDeltaMillis();
        for (LumenSkyElement element : ELEMENTS) {
            ElementOverrides overrides = this.overridesByElement.get(element);
            LumenElementMode previousMode = overrides.mode;
            overrides.stack.pruneExpired(nowMillis);
            overrides.stack.updateScopeWeights(camera, frameDeltaMillis);
            resolveWinner(overrides, nowMillis);
            if (overrides.mode != previousMode) {
                events.skyElementModeChanged(element, previousMode, overrides.mode);
            }
        }
    }

    public boolean isUnshaded(LumenSkyElement element) {
        LumenElementMode mode = currentMode(element);
        if (mode == LumenElementMode.VANILLA || isDrawnByUnshadedModRenderer(element)) {
            return true;
        }
        return wouldBeCoveredByOverriddenSky(element);
    }

    public boolean isDrawnByUnshadedModRenderer(LumenSkyElement element) {
        LumenOverrideStack.Entry<ElementOverride> winner = this.overridesByElement.get(element).winner;
        return currentMode(element) == LumenElementMode.MOD && winner != null && !winner.value.isPackShaded();
    }

    public int unshadedMask() {
        int mask = 0;
        for (LumenSkyElement element : ELEMENTS) {
            if (isUnshaded(element)) {
                mask |= maskBit(element);
            }
        }
        return mask;
    }

    public int packMask() {
        int mask = 0;
        for (LumenSkyElement element : ELEMENTS) {
            if (currentMode(element) == LumenElementMode.PACK) {
                mask |= maskBit(element);
            }
        }
        return mask;
    }

    public int hiddenMask() {
        int mask = 0;
        for (LumenSkyElement element : ELEMENTS) {
            if (currentMode(element) == LumenElementMode.HIDDEN) {
                mask |= maskBit(element);
            }
        }
        return mask;
    }

    public void render(LumenSkyElement element, LumenFrameInput input, LumenProfiler profiler) {
        LumenOverrideStack.Entry<ElementOverride> winner = this.overridesByElement.get(element).winner;
        if (winner == null || winner.value.renderer() == null) {
            return;
        }
        boolean isPackShadedNow = winner.value.isPackShaded() && LumenWorld.isActive();
        this.renderContext.prepare(element, winner.weight(this.clock.frameMillis()), input, isPackShadedNow);
        int rendererScope = profiler.begin(LumenProfileKind.EXTERNAL, winner.owner());
        try {
            winner.value.renderer().render(this.renderContext);
        } catch (RuntimeException exception) {
            reportRendererFailure(winner.owner(), element, exception);
        } finally {
            profiler.end(rendererScope);
        }
    }

    public float[] spriteTint(LumenSkyElement element) {
        LumenSceneValue tintValue = spriteTintValue(element);
        if (tintValue == null || !this.scene.isOverridden(tintValue)) {
            return null;
        }
        boolean isTintedByPackUniform = LumenWorld.isActive() && !isUnshaded(element);
        if (isTintedByPackUniform) {
            return null;
        }
        return this.scene.applyVec3(tintValue, new float[] {NEUTRAL_TINT, NEUTRAL_TINT, NEUTRAL_TINT});
    }

    public void collect(List<LumenOverrideInfo> into) {
        long nowMillis = this.clock.frameMillis();
        this.overridesByElement.forEach((element, overrides) -> overrides.stack.forEachFromHighestPrecedence(
                entry -> into.add(new LumenOverrideInfo(entry.owner(), LumenOverrideInfo.Kind.ELEMENT, element.name(),
                        describeOverride(entry), entry.priority(), entry.weight(nowMillis),
                        entry.remainingMillis(nowMillis), entry == overrides.winner))));
    }

    private void setMode(LumenOverride override, LumenScope scope, LumenSkyElement element, LumenElementMode mode) {
        if (mode == LumenElementMode.MOD) {
            throw new IllegalArgumentException("MOD mode needs a renderer: use setRenderer");
        }
        addOverride(override, scope, element, new ElementOverride(mode, null, false));
    }

    private void setRenderer(LumenOverride override, LumenScope scope, LumenSkyElement element,
            LumenElementRenderer renderer, boolean packShaded) {
        if (renderer == null) {
            throw new IllegalArgumentException("renderer must not be null; use clear()");
        }
        addOverride(override, scope, element, new ElementOverride(LumenElementMode.MOD, renderer, packShaded));
    }

    private void addOverride(LumenOverride override, LumenScope scope, LumenSkyElement element,
            ElementOverride elementOverride) {
        ElementOverrides overrides = this.overridesByElement.get(element);
        long nowMillis = this.clock.liveMillis();
        long sequence = this.clock.nextSequenceForNewOverride(override.owner(), overrides.stack.target());
        overrides.stack.put(override, scope, elementOverride, nowMillis, sequence);
        applyWithinCurrentFrame(overrides);
    }

    private void applyWithinCurrentFrame(ElementOverrides overrides) {
        resolveWinner(overrides, this.clock.frameMillis());
    }

    private void resolveWinner(ElementOverrides overrides, long nowMillis) {
        overrides.winner = overrides.stack.findWinner(nowMillis, this.clock.overrideFilter());
        overrides.mode = overrides.winner == null ? LumenElementMode.PACK : overrides.winner.value.mode();
    }

    private boolean wouldBeCoveredByOverriddenSky(LumenSkyElement element) {
        return currentMode(element) == LumenElementMode.PACK && element.isInSky() && element != LumenSkyElement.SKY
                && isUnshaded(LumenSkyElement.SKY);
    }

    private void reportRendererFailure(String owner, LumenSkyElement element, RuntimeException exception) {
        ChaosLumen.LOGGER.error("Renderer of {} for {} failed", owner, element, exception);
        this.problemReporter.accept("Renderer of " + owner + " for " + element + " failed: " + exception);
    }

    private static int maskBit(LumenSkyElement element) {
        return 1 << element.ordinal();
    }

    private static LumenSceneValue spriteTintValue(LumenSkyElement element) {
        return switch (element) {
            case SUN -> LumenSceneValue.SUN_COLOR;
            case MOON -> LumenSceneValue.MOON_COLOR;
            default -> null;
        };
    }

    private static Component describeOverride(LumenOverrideStack.Entry<ElementOverride> entry) {
        Component description = describeMode(entry.value);
        if (entry.scope == LumenScope.EVERYWHERE) {
            return description;
        }
        return Component.empty().append(description).append(SCOPE_DESCRIPTION_PREFIX + entry.scope.describe() + ")");
    }

    private static Component describeMode(ElementOverride override) {
        String modeKey = MODE_KEY_PREFIX + override.mode().name().toLowerCase(Locale.ROOT);
        if (override.mode() != LumenElementMode.MOD) {
            return Component.translatable(modeKey);
        }
        return Component.translatable(modeKey + (override.isPackShaded() ? PACK_SHADED_SUFFIX : UNSHADED_SUFFIX));
    }

    private record ElementOverride(LumenElementMode mode, LumenElementRenderer renderer, boolean isPackShaded) {
    }

    private static final class ElementOverrides {
        private final LumenOverrideStack<ElementOverride> stack;
        private LumenOverrideStack.Entry<ElementOverride> winner;
        private LumenElementMode mode = LumenElementMode.PACK;

        ElementOverrides(LumenSkyElement element) {
            this.stack = new LumenOverrideStack<>(new LumenOverrideTarget(LumenOverrideInfo.Kind.ELEMENT,
                    element.name()));
        }
    }

    private final class ScopedView implements LumenElementControl {
        private final LumenScope scope;

        ScopedView(LumenScope scope) {
            this.scope = Objects.requireNonNull(scope, "scope");
        }

        @Override
        public void setMode(LumenOverride override, LumenSkyElement element, LumenElementMode mode) {
            LumenElementControlImpl.this.setMode(override, this.scope, element, mode);
        }

        @Override
        public void setRenderer(LumenOverride override, LumenSkyElement element, LumenElementRenderer renderer,
                boolean packShaded) {
            LumenElementControlImpl.this.setRenderer(override, this.scope, element, renderer, packShaded);
        }

        @Override
        public void clear(String owner, LumenSkyElement element) {
            overridesByElement.get(element).stack.release(owner, this.scope, clock.liveMillis());
        }

        @Override
        public LumenElementControl within(LumenScope innerScope) {
            return new ScopedView(this.scope.and(innerScope));
        }

        @Override
        public LumenElementMode currentMode(LumenSkyElement element) {
            return LumenElementControlImpl.this.currentMode(element);
        }
    }

    private static final class RenderContext implements LumenElementRenderer.Context {
        private LumenSkyElement element;
        private float weight;
        private LumenFrameInput input;
        private boolean isPackShaded;

        void prepare(LumenSkyElement element, float weight, LumenFrameInput input, boolean isPackShaded) {
            this.element = element;
            this.weight = weight;
            this.input = input;
            this.isPackShaded = isPackShaded;
        }

        @Override
        public LumenSkyElement element() {
            return this.element;
        }

        @Override
        public float weight() {
            return this.weight;
        }

        @Override
        public float partialTick() {
            return this.input.partialTick;
        }

        @Override
        public Camera camera() {
            return this.input.camera;
        }

        @Override
        public Matrix4fc modelView() {
            return this.input.modelView;
        }

        @Override
        public Matrix4fc projection() {
            return this.input.projection;
        }

        @Override
        public float sunPathRotation() {
            return LumenWorld.runtime().sunPathRotation();
        }

        @Override
        public boolean isPackShaded() {
            return this.isPackShaded;
        }
    }
}

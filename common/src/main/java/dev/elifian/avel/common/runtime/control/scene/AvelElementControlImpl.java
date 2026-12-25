package dev.elifian.avel.common.runtime.control.scene;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.control.AvelElementControl;
import dev.elifian.avel.common.api.control.AvelElementMode;
import dev.elifian.avel.common.api.control.AvelElementRenderer;
import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.control.AvelOverrideInfo;
import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.api.control.AvelScope;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.profiler.AvelProfileKind;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.runtime.control.AvelEvents;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideClock;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideStack;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideTarget;
import dev.elifian.avel.common.runtime.host.AvelFrameInput;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.client.Camera;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4fc;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.commands.RenderPass;
//#endif

public final class AvelElementControlImpl implements AvelElementControl {
    private static final AvelSkyElement[] ELEMENTS = AvelSkyElement.values();
    private static final float NEUTRAL_TINT = 1.0f;
    private static final String MODE_KEY_PREFIX = "avel.overrides.value.mode.";
    private static final String PACK_SHADED_SUFFIX = "_pack_shaded";
    private static final String UNSHADED_SUFFIX = "_unshaded";
    private static final String SCOPE_DESCRIPTION_PREFIX = " (";

    private final AvelOverrideClock clock;
    private final AvelSceneControlImpl scene;
    private final Consumer<String> problemReporter;
    private final Map<AvelSkyElement, ElementOverrides> overridesByElement = new EnumMap<>(AvelSkyElement.class);
    private final RenderContext renderContext = new RenderContext();

    public AvelElementControlImpl(AvelOverrideClock clock, AvelSceneControlImpl scene, Consumer<String> problemReporter) {
        this.clock = clock;
        this.scene = scene;
        this.problemReporter = problemReporter;
        for (AvelSkyElement element : ELEMENTS) this.overridesByElement.put(element, new ElementOverrides(element));
    }

    @Override
    public void setMode(AvelOverride override, AvelSkyElement element, AvelElementMode mode) {
        setMode(override, AvelScope.EVERYWHERE, element, mode);
    }

    @Override
    public void setRenderer(AvelOverride override, AvelSkyElement element, AvelElementRenderer renderer, boolean packShaded) {
        setRenderer(override, AvelScope.EVERYWHERE, element, renderer, packShaded);
    }

    @Override
    public void clear(String owner, AvelSkyElement element) {
        this.overridesByElement.get(element).stack.release(owner, this.clock.liveMillis());
    }

    @Override
    public AvelElementControl within(AvelScope scope) {
        return new ScopedView(scope);
    }

    public void clearAll(String owner) {
        long nowMillis = this.clock.liveMillis();
        for (ElementOverrides overrides : this.overridesByElement.values()) overrides.stack.release(owner, nowMillis);
    }

    @Override
    public AvelElementMode currentMode(AvelSkyElement element) {
        return this.overridesByElement.get(element).mode;
    }

    public void beginFrame(AvelEvents events, AvelScope.Camera camera) {
        long nowMillis = this.clock.frameMillis();
        long frameDeltaMillis = this.clock.frameDeltaMillis();
        for (AvelSkyElement element : ELEMENTS) {
            ElementOverrides overrides = this.overridesByElement.get(element);
            AvelElementMode previousMode = overrides.mode;
            overrides.stack.pruneExpired(nowMillis);
            overrides.stack.updateScopeWeights(camera, frameDeltaMillis);
            resolveWinner(overrides, nowMillis);
            if (overrides.mode != previousMode) events.skyElementModeChanged(element, previousMode, overrides.mode);
        }
    }

    public boolean isUnshaded(AvelSkyElement element) {
        AvelElementMode mode = currentMode(element);
        if (mode == AvelElementMode.VANILLA || isDrawnByUnshadedModRenderer(element)) return true;
        return wouldBeCoveredByOverriddenSky(element);
    }

    public boolean isDrawnByUnshadedModRenderer(AvelSkyElement element) {
        AvelOverrideStack.Entry<ElementOverride> winner = this.overridesByElement.get(element).winner;
        return currentMode(element) == AvelElementMode.MOD && winner != null && !winner.value.isPackShaded();
    }

    public int unshadedMask() {
        int mask = 0;
        for (AvelSkyElement element : ELEMENTS) {
            if (isUnshaded(element)) mask |= maskBit(element);
        }
        return mask;
    }

    public int packMask() {
        int mask = 0;
        for (AvelSkyElement element : ELEMENTS) {
            if (currentMode(element) == AvelElementMode.PACK) mask |= maskBit(element);
        }
        return mask;
    }

    public int hiddenMask() {
        int mask = 0;
        for (AvelSkyElement element : ELEMENTS) {
            if (currentMode(element) == AvelElementMode.HIDDEN) mask |= maskBit(element);
        }
        return mask;
    }

    private void run(AvelSkyElement element, AvelFrameInput input, AvelProfiler profiler) {
        AvelOverrideStack.Entry<ElementOverride> winner = this.overridesByElement.get(element).winner;
        if (winner == null || winner.value.renderer() == null) return;
        boolean isPackShadedNow = winner.value.isPackShaded() && AvelWorld.isActive();
        this.renderContext.prepare(element, winner.weight(this.clock.frameMillis()), input, isPackShadedNow);
        int rendererScope = profiler.begin(AvelProfileKind.EXTERNAL, winner.owner());
        try {
            invokeRenderer(winner.value.renderer());
        } catch (RuntimeException exception) {
            reportRendererFailure(winner.owner(), element, exception);
        } finally {
            profiler.end(rendererScope);
        }
    }

    public float[] spriteTint(AvelSkyElement element) {
        AvelSceneValue tintValue = spriteTintValue(element);
        if (tintValue == null || !this.scene.isOverridden(tintValue)) return null;
        boolean isTintedByPackUniform = AvelWorld.isActive() && !isUnshaded(element);
        if (isTintedByPackUniform) return null;
        return this.scene.applyVec3(tintValue, new float[] {NEUTRAL_TINT, NEUTRAL_TINT, NEUTRAL_TINT});
    }

    public void collect(List<AvelOverrideInfo> into) {
        long nowMillis = this.clock.frameMillis();
        this.overridesByElement.forEach((element, overrides) -> overrides.stack.forEachFromHighestPrecedence(entry -> into.add(new AvelOverrideInfo(entry.owner(), AvelOverrideInfo.Kind.ELEMENT, element.name(), describeOverride(entry), entry.priority(), entry.weight(nowMillis), entry.remainingMillis(nowMillis), entry == overrides.winner))));
    }

    private void setMode(AvelOverride override, AvelScope scope, AvelSkyElement element, AvelElementMode mode) {
        if (mode == AvelElementMode.MOD) {
            throw new IllegalArgumentException("MOD mode needs a renderer: use setRenderer");
        }
        addOverride(override, scope, element, new ElementOverride(mode, null, false));
    }

    private void setRenderer(AvelOverride override, AvelScope scope, AvelSkyElement element, AvelElementRenderer renderer, boolean packShaded) {
        if (renderer == null) throw new IllegalArgumentException("renderer must not be null; use clear()");
        addOverride(override, scope, element, new ElementOverride(AvelElementMode.MOD, renderer, packShaded));
    }

    private void addOverride(AvelOverride override, AvelScope scope, AvelSkyElement element, ElementOverride elementOverride) {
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
        overrides.mode = overrides.winner == null ? AvelElementMode.PACK : overrides.winner.value.mode();
    }

    private boolean wouldBeCoveredByOverriddenSky(AvelSkyElement element) {
        return currentMode(element) == AvelElementMode.PACK && element.isInSky() && element != AvelSkyElement.SKY && isUnshaded(AvelSkyElement.SKY);
    }

    private void reportRendererFailure(String owner, AvelSkyElement element, RuntimeException exception) {
        Avel.LOGGER.error("Renderer of {} for {} failed", owner, element, exception);
        this.problemReporter.accept("Renderer of " + owner + " for " + element + " failed: " + exception);
    }

    private static int maskBit(AvelSkyElement element) {
        return 1 << element.ordinal();
    }

    private static AvelSceneValue spriteTintValue(AvelSkyElement element) {
        return switch (element) {
            case SUN -> AvelSceneValue.SUN_COLOR;
            case MOON -> AvelSceneValue.MOON_COLOR;
            default -> null;
        };
    }

    private static Component describeOverride(AvelOverrideStack.Entry<ElementOverride> entry) {
        Component description = describeMode(entry.value);
        if (entry.scope == AvelScope.EVERYWHERE) return description;
        return Component.empty().append(description).append(SCOPE_DESCRIPTION_PREFIX + entry.scope.describe() + ")");
    }

    private static Component describeMode(ElementOverride override) {
        String modeKey = MODE_KEY_PREFIX + override.mode().name().toLowerCase(Locale.ROOT);
        if (override.mode() != AvelElementMode.MOD) return Component.translatable(modeKey);
        return Component.translatable(modeKey + (override.isPackShaded() ? PACK_SHADED_SUFFIX : UNSHADED_SUFFIX));
    }

    private record ElementOverride(AvelElementMode mode, AvelElementRenderer renderer, boolean isPackShaded) {
    }

    private static final class ElementOverrides {
        private final AvelOverrideStack<ElementOverride> stack;
        private AvelOverrideStack.Entry<ElementOverride> winner;
        private AvelElementMode mode = AvelElementMode.PACK;

        ElementOverrides(AvelSkyElement element) {
            this.stack = new AvelOverrideStack<>(new AvelOverrideTarget(AvelOverrideInfo.Kind.ELEMENT, element.name()));
        }
    }

    private final class ScopedView implements AvelElementControl {
        private final AvelScope scope;

        ScopedView(AvelScope scope) {
            this.scope = Objects.requireNonNull(scope, "scope");
        }

        @Override
        public void setMode(AvelOverride override, AvelSkyElement element, AvelElementMode mode) {
            AvelElementControlImpl.this.setMode(override, this.scope, element, mode);
        }

        @Override
        public void setRenderer(AvelOverride override, AvelSkyElement element, AvelElementRenderer renderer, boolean packShaded) {
            AvelElementControlImpl.this.setRenderer(override, this.scope, element, renderer, packShaded);
        }

        @Override
        public void clear(String owner, AvelSkyElement element) {
            overridesByElement.get(element).stack.release(owner, this.scope, clock.liveMillis());
        }

        @Override
        public AvelElementControl within(AvelScope innerScope) {
            return new ScopedView(this.scope.and(innerScope));
        }

        @Override
        public AvelElementMode currentMode(AvelSkyElement element) {
            return AvelElementControlImpl.this.currentMode(element);
        }
    }

    private static final class RenderContext implements AvelElementRenderer.Context {
        private AvelSkyElement element;
        private float weight;
        private AvelFrameInput input;
        private boolean isPackShaded;

        void prepare(AvelSkyElement element, float weight, AvelFrameInput input, boolean isPackShaded) {
            this.element = element;
            this.weight = weight;
            this.input = input;
            this.isPackShaded = isPackShaded;
        }

        @Override
        public AvelSkyElement element() {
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
            return AvelWorld.runtime().sunPathRotation();
        }

        @Override
        public int width() {
            return this.input.width;
        }

        @Override
        public int height() {
            return this.input.height;
        }

        @Override
        public boolean isPackShaded() {
            return this.isPackShaded;
        }

        //#if MC >= 26.3
        //$$ private RenderPass renderPass;
//$$
        //$$ @Override
        //$$ public RenderPass renderPass() {
            //$$ return this.renderPass;
        //$$ }
        //#endif
    }

//#if MC >= 26.3
    //$$ public void prepare(AvelFrameInput input, AvelProfiler profiler) {
        //$$ for (AvelSkyElement element : ELEMENTS) {
            //$$ this.renderContext.renderPass = null;
            //$$ run(element, input, profiler);
        //$$ }
    //$$ }
//$$
    //$$ public void render(AvelSkyElement element, AvelFrameInput input, RenderPass renderPass, AvelProfiler profiler) {
        //$$ this.renderContext.renderPass = renderPass;
        //$$ run(element, input, profiler);
    //$$ }
//$$
    //$$ private void invokeRenderer(AvelElementRenderer renderer) {
        //$$ if (this.renderContext.renderPass == null) {
            //$$ renderer.prepare(this.renderContext);
        //$$ } else {
            //$$ renderer.render(this.renderContext);
        //$$ }
    //$$ }
//#else
    public void render(AvelSkyElement element, AvelFrameInput input, AvelProfiler profiler) {
        run(element, input, profiler);
    }

    private void invokeRenderer(AvelElementRenderer renderer) {
        renderer.render(this.renderContext);
    }
//#endif
}

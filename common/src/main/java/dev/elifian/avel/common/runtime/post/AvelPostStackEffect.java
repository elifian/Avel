package dev.elifian.avel.common.runtime.post;

import dev.elifian.avel.common.api.post.AvelPostEffect;
import dev.elifian.avel.common.api.post.AvelPostEffectInfo;
import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.runtime.control.AvelPostEffectsImpl.AppliedPostEffect;
import dev.elifian.avel.common.runtime.control.AvelPostEffectsImpl;
import dev.elifian.avel.common.runtime.graph.AvelEffectContext;
import dev.elifian.avel.common.runtime.graph.AvelGraphEffect;
import dev.elifian.avel.common.runtime.graph.AvelGraphEffects;
import dev.elifian.avel.common.runtime.graph.AvelPlanInstance;
import dev.elifian.avel.common.runtime.program.AvelUniformBlocks;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
//#if MC >= 26.3
//$$ import java.util.HashSet;
//$$ import java.util.Set;
//#else
import dev.elifian.avel.common.api.post.AvelPostEffects;
import dev.elifian.avel.common.mixin.access.GameRendererPostEffectAccessor;
import dev.elifian.avel.common.runtime.post.AvelPostHooks;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
//#endif

/**
 * The post stack of the graph frame: the {@code avel:post_stack} node and the effect nodes {@link AvelModPassEdits}
 * places before it, one group per stack entry. Each frame takes the stack once; its entries are the plan's structure,
 * their weights are plan flags and the {@code avelPostWeight} uniform.
 */
public final class AvelPostStackEffect implements AvelGraphEffect {
    public static final float FULL_WEIGHT = 1.0f;
    private static final String NODE_PREFIX = "post:";
    private static final String WEIGHT_SUFFIX = ":weight";
    private static final String PARTIAL_FLAG_SUFFIX = ":partial";
    private static final int POST_WEIGHT = AvelFrameLayout.offset("avelPostWeight");
    private static final long VANILLA_SEQUENCE = Long.MIN_VALUE;

    private final AvelPostEffectsImpl postEffects;
    private final AvelUniformBlocks uniformBlocks;
    private final List<AppliedPostEffect> stack = new ArrayList<>();
    private final List<String> partialFlags = new ArrayList<>();
    private final List<AvelGraphEffect> weightEffects = new ArrayList<>();
    private final List<AvelGraphEffect> chainEffects = new ArrayList<>();
    private final List<AvelPostEffectInfo> executed = new ArrayList<>();
    private long[] translatedSequences = new long[0];
    private boolean[] rendered = new boolean[0];

    //#if MC >= 26.3
    //$$ public AvelPostStackEffect(AvelPostEffectsImpl postEffects, AvelUniformBlocks uniformBlocks, Consumer<String> problemReporter) {
    //#else
    public AvelPostStackEffect(AvelPostEffectsImpl postEffects, AvelUniformBlocks uniformBlocks, AvelPostChains postChains) {
    //#endif
        this.postEffects = postEffects;
        this.uniformBlocks = uniformBlocks;
        //#if MC >= 26.3
        //$$ this.problemReporter = problemReporter;
        //#else
        this.postChains = postChains;
        //#endif
    }

    /** Node of the effect at a stack index: its shader or post chain. */
    public static String node(int index) {
        return NODE_PREFIX + index;
    }

    /** Node that sets {@code avelPostWeight} to the weight of the effect at a stack index for its blend draws. */
    public static String weightNode(int index) {
        return node(index) + WEIGHT_SUFFIX;
    }

    /** Flag of the frames the effect at a stack index is drawn below full weight. */
    public static String partialFlag(int index) {
        return node(index) + PARTIAL_FLAG_SUFFIX;
    }

    /**
     * Takes this frame's stack, with the vanilla entity effect at its priority on 1.x.
     *
     * @return whether the stack holds other effects than the one {@link #stack()} gave the last translation; the caller
     * translates the stack again and registers its effects through {@link #register}
     */
    public boolean beginFrame() {
        this.stack.clear();
        this.stack.addAll(this.postEffects.applied());
        //#if MC < 26.3
        insertVanillaEffect();
        //#endif
        if (this.stack.size() != this.translatedSequences.length) return true;
        for (int i = 0; i < this.translatedSequences.length; i++) {
            if (this.stack.get(i).sequence() != this.translatedSequences[i]) return true;
        }
        return false;
    }

    /** This frame's stack in drawing order; valid until the next {@link #beginFrame}. */
    public List<AppliedPostEffect> stack() {
        return this.stack;
    }

    /** Registers the weight and post chain nodes of the stack {@link #stack()} holds, which the plan was translated from. */
    public void register(AvelGraphEffects effects) {
        this.translatedSequences = new long[this.stack.size()];
        this.rendered = new boolean[this.stack.size()];
        for (int index = 0; index < this.stack.size(); index++) {
            this.translatedSequences[index] = this.stack.get(index).sequence();
            if (index == this.weightEffects.size()) {
                int weightIndex = index;
                this.partialFlags.add(partialFlag(index));
                this.weightEffects.add(new IndexEffect(context -> writePostWeight(this.stack.get(weightIndex).weight())));
                this.chainEffects.add(new IndexEffect(context -> this.rendered[weightIndex] = renderPostChain(context.executor(), this.stack.get(weightIndex))));
            }
            effects.register(weightNode(index), this.weightEffects.get(index));
            if (this.stack.get(index).effect().kind() == AvelPostEffect.Kind.POST_CHAIN) effects.register(node(index), this.chainEffects.get(index));
        }
    }

    /** Sets the partial weight flags of this frame's stack; a shader effect counts as rendered, a post chain once run. */
    public void writeFlags(AvelPlanInstance plan) {
        for (int index = 0; index < this.stack.size(); index++) {
            AppliedPostEffect applied = this.stack.get(index);
            plan.setFlag(this.partialFlags.get(index), applied.weight() < FULL_WEIGHT);
            this.rendered[index] = applied.effect().kind() == AvelPostEffect.Kind.SHADER;
        }
    }

    /** Runs after every effect node: the frame uniform returns to full weight and the executed stack is recorded. */
    @Override
    public void run(AvelEffectContext context) {
        this.executed.clear();
        if (!this.stack.isEmpty()) writePostWeight(FULL_WEIGHT);
        for (int index = 0; index < this.stack.size(); index++) {
            if (!this.rendered[index]) continue;
            AppliedPostEffect applied = this.stack.get(index);
            AvelPostEffect effect = applied.effect();
            this.executed.add(new AvelPostEffectInfo(applied.owner(), effect.id(), effect.kind(), effect.blend(), applied.priority(), applied.weight()));
        }
        this.postEffects.recordExecutedStack(this.executed);
    }

    @Override
    public void close() {
        //#if MC < 26.3
        this.postChains.close();
        //#endif
    }

    private void writePostWeight(float weight) {
        this.uniformBlocks.frame().scalarAt(POST_WEIGHT, weight);
        this.uniformBlocks.uploadFrameChanges();
    }

    /** A node effect of one stack index; the post stack effect owns what it draws with. */
    private record IndexEffect(Consumer<AvelEffectContext> action) implements AvelGraphEffect {
        @Override
        public void run(AvelEffectContext context) {
            this.action.accept(context);
        }

        @Override
        public void close() {
        }
    }

    //#if MC >= 26.3
    //$$ private final Set<String> reportedPostChains = new HashSet<>();
    //$$ private final Consumer<String> problemReporter;
//$$
    //$$ private boolean renderPostChain(ChaosGpuExecutor executor, AppliedPostEffect applied) {
        //$$ String id = applied.effect().id();
        //$$ if (this.reportedPostChains.add(id)) {
            //$$ this.problemReporter.accept("Post effect " + id + " is a vanilla post chain, which this renderer cannot run");
        //$$ }
        //$$ return false;
    //$$ }
    //#else
    private final AvelPostChains postChains;
    private final ChaosGpuHostState hostStateBeforeChain = new ChaosGpuHostState();
    private AppliedPostEffect vanillaEffect;

    private boolean renderPostChain(ChaosGpuExecutor executor, AppliedPostEffect applied) {
        executor.captureHostState(this.hostStateBeforeChain, ChaosGpuHostState.WITHOUT_FRAMEBUFFER);
        try {
            return processChain(applied, this.postChains);
        } finally {
            executor.restoreHostState(this.hostStateBeforeChain);
        }
    }

    /** Runs a post chain entry of the stack on the main render target; the vanilla entity effect runs as its own chain. */
    static boolean processChain(AppliedPostEffect applied, AvelPostChains postChains) {
        if (applied.sequence() == VANILLA_SEQUENCE) {
            Minecraft.getInstance().gameRenderer.currentEffect().process(AvelPostChains.frameTime());
            AvelPostHooks.markEntityEffectAppliedByStack();
            return true;
        }
        return postChains.process(applied.effect().postChain());
    }

    /** The vanilla entity effect (creeper, spider, enderman view) joins the stack before the first effect of a higher priority. */
    private void insertVanillaEffect() {
        ResourceLocation vanillaChain = activeVanillaEntityEffect();
        if (vanillaChain == null) return;
        if (this.vanillaEffect == null || !Objects.equals(this.vanillaEffect.effect().postChain(), vanillaChain)) {
            this.vanillaEffect = vanillaEffect(vanillaChain);
        }
        int insertAt = 0;
        while (insertAt < this.stack.size() && this.stack.get(insertAt).priority() < AvelPostEffects.VANILLA_ENTITY_EFFECT_PRIORITY) insertAt++;
        this.stack.add(insertAt, this.vanillaEffect);
    }

    static AppliedPostEffect vanillaEffect(ResourceLocation chain) {
        return new AppliedPostEffect(AvelPostEffects.VANILLA_OWNER, AvelPostEffect.postChain(AvelPostEffects.VANILLA_ENTITY_EFFECT, chain), AvelPostEffects.VANILLA_ENTITY_EFFECT_PRIORITY, VANILLA_SEQUENCE, FULL_WEIGHT);
    }

    static ResourceLocation activeVanillaEntityEffect() {
        GameRenderer gameRenderer = Minecraft.getInstance().gameRenderer;
        PostChain effect = gameRenderer.currentEffect();
        if (effect == null || !((GameRendererPostEffectAccessor) gameRenderer).avel$isEffectActive()) return null;
        return ResourceLocation.tryParse(effect.getName());
    }
    //#endif
}

package dev.elifian.chaoslumen.common.runtime.control;

import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.control.LumenOverrideInfo;
import dev.elifian.chaoslumen.common.api.post.LumenPostEffect;
import dev.elifian.chaoslumen.common.api.post.LumenPostEffectInfo;
import dev.elifian.chaoslumen.common.api.post.LumenPostEffects;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideClock;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideStack;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideTarget;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenModTargets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import net.minecraft.network.chat.Component;

public final class LumenPostEffectsImpl implements LumenPostEffects {
    private static final float NO_WEIGHT = 0.0f;
    private static final Comparator<AppliedPostEffect> STACK_ORDER =
            Comparator.comparingInt(AppliedPostEffect::priority).thenComparingLong(AppliedPostEffect::sequence);

    private final LumenOverrideClock clock;
    private final Map<EffectKey, LumenOverrideStack<LumenPostEffect>> effectsByKey = new LinkedHashMap<>();
    private List<AppliedPostEffect> applied = List.of();
    private List<LumenPostEffectInfo> lastStack = List.of();

    public LumenPostEffectsImpl(LumenOverrideClock clock) {
        this.clock = clock;
    }

    @Override
    public void add(LumenOverride override, LumenPostEffect effect) {
        Objects.requireNonNull(override, "override");
        Objects.requireNonNull(effect, "effect");
        effect.passesBefore().forEach(LumenModTargets::declare);
        LumenOverrideTarget target = new LumenOverrideTarget(LumenOverrideInfo.Kind.POST, effect.id());
        LumenOverrideStack<LumenPostEffect> stack = new LumenOverrideStack<>(target);
        long nowMillis = this.clock.liveMillis();
        stack.put(override, effect, nowMillis, this.clock.nextSequenceForNewOverride(override.owner(), target));
        this.effectsByKey.put(new EffectKey(override.owner(), effect.id()), stack);
    }

    @Override
    public void remove(String owner, String effectId) {
        LumenOverrideStack<LumenPostEffect> stack = this.effectsByKey.get(new EffectKey(owner, effectId));
        if (stack != null) {
            stack.release(owner, this.clock.liveMillis());
        }
    }

    @Override
    public boolean isApplied(String owner, String effectId) {
        for (AppliedPostEffect effect : this.applied) {
            if (effect.owner().equals(owner) && effect.effect().id().equals(effectId)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public List<LumenPostEffectInfo> stack() {
        return this.lastStack;
    }

    public void clearAll(String owner) {
        long nowMillis = this.clock.liveMillis();
        this.effectsByKey.values().forEach(stack -> stack.release(owner, nowMillis));
    }

    public void beginFrame() {
        long nowMillis = this.clock.frameMillis();
        pruneExpired(nowMillis);
        List<AppliedPostEffect> next = new ArrayList<>(this.effectsByKey.size());
        for (LumenOverrideStack<LumenPostEffect> stack : this.effectsByKey.values()) {
            LumenOverrideStack.Entry<LumenPostEffect> winner = stack.findWinner(nowMillis, this.clock.overrideFilter());
            if (winner == null) {
                continue;
            }
            float weight = winner.weight(nowMillis) * winner.value.strength();
            if (weight > NO_WEIGHT) {
                next.add(new AppliedPostEffect(winner.owner(), winner.value, winner.priority(),
                        winner.registrationSequence, weight));
            }
        }
        next.sort(STACK_ORDER);
        this.applied = List.copyOf(next);
    }

    public List<AppliedPostEffect> applied() {
        return this.applied;
    }

    public void recordExecutedStack(List<LumenPostEffectInfo> executed) {
        this.lastStack = List.copyOf(executed);
    }

    public void collect(List<LumenOverrideInfo> into) {
        long nowMillis = this.clock.frameMillis();
        for (LumenOverrideStack<LumenPostEffect> stack : this.effectsByKey.values()) {
            for (LumenOverrideStack.Entry<LumenPostEffect> entry : stack.entriesInBlendOrder()) {
                boolean isEffective = this.clock.isAccepted(entry.owner(), stack.target())
                        && entry.isVisible(nowMillis);
                into.add(new LumenOverrideInfo(entry.owner(), LumenOverrideInfo.Kind.POST, entry.value.id(),
                        describe(entry.value), entry.priority(), entry.weight(nowMillis),
                        entry.remainingMillis(nowMillis), isEffective));
            }
        }
    }

    private void pruneExpired(long nowMillis) {
        Iterator<LumenOverrideStack<LumenPostEffect>> stacks = this.effectsByKey.values().iterator();
        while (stacks.hasNext()) {
            LumenOverrideStack<LumenPostEffect> stack = stacks.next();
            stack.pruneExpired(nowMillis);
            if (stack.isEmpty()) {
                stacks.remove();
            }
        }
    }

    private static Component describe(LumenPostEffect effect) {
        String blendKey = "chaoslumen.overrides.value.post_blend." + effect.blend().name().toLowerCase(Locale.ROOT);
        return Component.translatable("chaoslumen.overrides.value.post_effect", Component.translatable(blendKey),
                Math.round(effect.strength() * 100.0f));
    }

    private record EffectKey(String owner, String effectId) {
    }

    public record AppliedPostEffect(String owner, LumenPostEffect effect, int priority, long sequence, float weight) {
    }
}

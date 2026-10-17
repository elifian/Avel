package dev.elifian.avel.common.runtime.control;

import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.control.AvelOverrideInfo;
import dev.elifian.avel.common.api.post.AvelPostEffect;
import dev.elifian.avel.common.api.post.AvelPostEffectInfo;
import dev.elifian.avel.common.api.post.AvelPostEffects;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideClock;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideStack;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideTarget;
import dev.elifian.avel.common.runtime.texture.target.AvelModTargets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import net.minecraft.network.chat.Component;

public final class AvelPostEffectsImpl implements AvelPostEffects {
    private static final float NO_WEIGHT = 0.0f;
    private static final Comparator<AppliedPostEffect> STACK_ORDER =
            Comparator.comparingInt(AppliedPostEffect::priority).thenComparingLong(AppliedPostEffect::sequence);

    private final AvelOverrideClock clock;
    private final Map<EffectKey, AvelOverrideStack<AvelPostEffect>> effectsByKey = new LinkedHashMap<>();
    private List<AppliedPostEffect> applied = List.of();
    private List<AvelPostEffectInfo> lastStack = List.of();

    public AvelPostEffectsImpl(AvelOverrideClock clock) {
        this.clock = clock;
    }

    @Override
    public void add(AvelOverride override, AvelPostEffect effect) {
        Objects.requireNonNull(override, "override");
        Objects.requireNonNull(effect, "effect");
        effect.passesBefore().forEach(AvelModTargets::declare);
        AvelOverrideTarget target = new AvelOverrideTarget(AvelOverrideInfo.Kind.POST, effect.id());
        AvelOverrideStack<AvelPostEffect> stack = new AvelOverrideStack<>(target);
        long nowMillis = this.clock.liveMillis();
        stack.put(override, effect, nowMillis, this.clock.nextSequenceForNewOverride(override.owner(), target));
        this.effectsByKey.put(new EffectKey(override.owner(), effect.id()), stack);
    }

    @Override
    public void remove(String owner, String effectId) {
        AvelOverrideStack<AvelPostEffect> stack = this.effectsByKey.get(new EffectKey(owner, effectId));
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
    public List<AvelPostEffectInfo> stack() {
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
        for (AvelOverrideStack<AvelPostEffect> stack : this.effectsByKey.values()) {
            AvelOverrideStack.Entry<AvelPostEffect> winner = stack.findWinner(nowMillis, this.clock.overrideFilter());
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

    public void recordExecutedStack(List<AvelPostEffectInfo> executed) {
        this.lastStack = List.copyOf(executed);
    }

    public void collect(List<AvelOverrideInfo> into) {
        long nowMillis = this.clock.frameMillis();
        for (AvelOverrideStack<AvelPostEffect> stack : this.effectsByKey.values()) {
            for (AvelOverrideStack.Entry<AvelPostEffect> entry : stack.entriesInBlendOrder()) {
                boolean isEffective = this.clock.isAccepted(entry.owner(), stack.target())
                        && entry.isVisible(nowMillis);
                into.add(new AvelOverrideInfo(entry.owner(), AvelOverrideInfo.Kind.POST, entry.value.id(),
                        describe(entry.value), entry.priority(), entry.weight(nowMillis),
                        entry.remainingMillis(nowMillis), isEffective));
            }
        }
    }

    private void pruneExpired(long nowMillis) {
        Iterator<AvelOverrideStack<AvelPostEffect>> stacks = this.effectsByKey.values().iterator();
        while (stacks.hasNext()) {
            AvelOverrideStack<AvelPostEffect> stack = stacks.next();
            stack.pruneExpired(nowMillis);
            if (stack.isEmpty()) {
                stacks.remove();
            }
        }
    }

    private static Component describe(AvelPostEffect effect) {
        String blendKey = "avel.overrides.value.post_blend." + effect.blend().name().toLowerCase(Locale.ROOT);
        return Component.translatable("avel.overrides.value.post_effect", Component.translatable(blendKey),
                Math.round(effect.strength() * 100.0f));
    }

    private record EffectKey(String owner, String effectId) {
    }

    public record AppliedPostEffect(String owner, AvelPostEffect effect, int priority, long sequence, float weight) {
    }
}

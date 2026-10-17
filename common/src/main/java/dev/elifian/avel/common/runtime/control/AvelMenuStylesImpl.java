package dev.elifian.avel.common.runtime.control;

import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.control.AvelOverrideInfo;
import dev.elifian.avel.common.api.menu.AvelMenuScreen;
import dev.elifian.avel.common.api.menu.AvelMenuStyle;
import dev.elifian.avel.common.api.menu.AvelMenuStyles;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideClock;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideStack;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideTarget;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.network.chat.Component;

public final class AvelMenuStylesImpl implements AvelMenuStyles {
    private static final float NO_WEIGHT = 0.0f;
    private static final Comparator<AppliedMenuStyle> STACK_ORDER =
            Comparator.comparingInt(AppliedMenuStyle::priority).thenComparingLong(AppliedMenuStyle::sequence);

    private final AvelOverrideClock clock;
    private final Map<StyleKey, AvelOverrideStack<AvelMenuStyle>> stylesByKey = new LinkedHashMap<>();

    public AvelMenuStylesImpl(AvelOverrideClock clock) {
        this.clock = clock;
    }

    @Override
    public void add(AvelOverride override, AvelMenuStyle style) {
        Objects.requireNonNull(override, "override");
        Objects.requireNonNull(style, "style");
        AvelOverrideTarget target = new AvelOverrideTarget(AvelOverrideInfo.Kind.MENU, style.id());
        AvelOverrideStack<AvelMenuStyle> stack = new AvelOverrideStack<>(target);
        stack.put(override, style, this.clock.liveMillis(),
                this.clock.nextSequenceForNewOverride(override.owner(), target));
        this.stylesByKey.put(new StyleKey(override.owner(), style.id()), stack);
    }

    @Override
    public void remove(String owner, String styleId) {
        AvelOverrideStack<AvelMenuStyle> stack = this.stylesByKey.get(new StyleKey(owner, styleId));
        if (stack != null) {
            stack.release(owner, this.clock.liveMillis());
        }
    }

    @Override
    public boolean isApplied(String owner, String styleId) {
        AvelOverrideStack<AvelMenuStyle> stack = this.stylesByKey.get(new StyleKey(owner, styleId));
        return stack != null && stack.findWinner(this.clock.liveMillis(), this.clock.overrideFilter()) != null;
    }

    public void clearAll(String owner) {
        long nowMillis = this.clock.liveMillis();
        this.stylesByKey.values().forEach(stack -> stack.release(owner, nowMillis));
    }

    public List<AppliedMenuStyle> applied(AvelMenuScreen screen) {
        long nowMillis = this.clock.liveMillis();
        List<AppliedMenuStyle> applied = new ArrayList<>();
        Iterator<AvelOverrideStack<AvelMenuStyle>> stacks = this.stylesByKey.values().iterator();
        while (stacks.hasNext()) {
            AvelOverrideStack<AvelMenuStyle> stack = stacks.next();
            stack.pruneExpired(nowMillis);
            if (stack.isEmpty()) {
                stacks.remove();
                continue;
            }
            AvelOverrideStack.Entry<AvelMenuStyle> winner = stack.findWinner(nowMillis, this.clock.overrideFilter());
            if (winner == null || !winner.value.screens().contains(screen)) {
                continue;
            }
            float weight = winner.weight(nowMillis);
            if (weight > NO_WEIGHT) {
                applied.add(new AppliedMenuStyle(winner.value, weight, winner.priority(),
                        winner.registrationSequence));
            }
        }
        applied.sort(STACK_ORDER);
        return applied;
    }

    public void collect(List<AvelOverrideInfo> into) {
        long nowMillis = this.clock.liveMillis();
        for (AvelOverrideStack<AvelMenuStyle> stack : this.stylesByKey.values()) {
            for (AvelOverrideStack.Entry<AvelMenuStyle> entry : stack.entriesInBlendOrder()) {
                boolean isEffective = this.clock.isAccepted(entry.owner(), stack.target())
                        && entry.isVisible(nowMillis);
                Component value = Component.translatable("avel.overrides.value.menu_style",
                        entry.value.layers().size(), entry.value.colors().size());
                into.add(new AvelOverrideInfo(entry.owner(), AvelOverrideInfo.Kind.MENU, entry.value.id(), value,
                        entry.priority(), entry.weight(nowMillis), entry.remainingMillis(nowMillis), isEffective));
            }
        }
    }

    private record StyleKey(String owner, String styleId) {
    }

    public record AppliedMenuStyle(AvelMenuStyle style, float weight, int priority, long sequence) {
    }
}

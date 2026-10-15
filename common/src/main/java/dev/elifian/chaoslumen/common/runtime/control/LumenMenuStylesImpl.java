package dev.elifian.chaoslumen.common.runtime.control;

import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.control.LumenOverrideInfo;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuScreen;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuStyle;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuStyles;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideClock;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideStack;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideTarget;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.network.chat.Component;

public final class LumenMenuStylesImpl implements LumenMenuStyles {
    private static final float NO_WEIGHT = 0.0f;
    private static final Comparator<AppliedMenuStyle> STACK_ORDER =
            Comparator.comparingInt(AppliedMenuStyle::priority).thenComparingLong(AppliedMenuStyle::sequence);

    private final LumenOverrideClock clock;
    private final Map<StyleKey, LumenOverrideStack<LumenMenuStyle>> stylesByKey = new LinkedHashMap<>();

    public LumenMenuStylesImpl(LumenOverrideClock clock) {
        this.clock = clock;
    }

    @Override
    public void add(LumenOverride override, LumenMenuStyle style) {
        Objects.requireNonNull(override, "override");
        Objects.requireNonNull(style, "style");
        LumenOverrideTarget target = new LumenOverrideTarget(LumenOverrideInfo.Kind.MENU, style.id());
        LumenOverrideStack<LumenMenuStyle> stack = new LumenOverrideStack<>(target);
        stack.put(override, style, this.clock.liveMillis(),
                this.clock.nextSequenceForNewOverride(override.owner(), target));
        this.stylesByKey.put(new StyleKey(override.owner(), style.id()), stack);
    }

    @Override
    public void remove(String owner, String styleId) {
        LumenOverrideStack<LumenMenuStyle> stack = this.stylesByKey.get(new StyleKey(owner, styleId));
        if (stack != null) {
            stack.release(owner, this.clock.liveMillis());
        }
    }

    @Override
    public boolean isApplied(String owner, String styleId) {
        LumenOverrideStack<LumenMenuStyle> stack = this.stylesByKey.get(new StyleKey(owner, styleId));
        return stack != null && stack.findWinner(this.clock.liveMillis(), this.clock.overrideFilter()) != null;
    }

    public void clearAll(String owner) {
        long nowMillis = this.clock.liveMillis();
        this.stylesByKey.values().forEach(stack -> stack.release(owner, nowMillis));
    }

    public List<AppliedMenuStyle> applied(LumenMenuScreen screen) {
        long nowMillis = this.clock.liveMillis();
        List<AppliedMenuStyle> applied = new ArrayList<>();
        Iterator<LumenOverrideStack<LumenMenuStyle>> stacks = this.stylesByKey.values().iterator();
        while (stacks.hasNext()) {
            LumenOverrideStack<LumenMenuStyle> stack = stacks.next();
            stack.pruneExpired(nowMillis);
            if (stack.isEmpty()) {
                stacks.remove();
                continue;
            }
            LumenOverrideStack.Entry<LumenMenuStyle> winner = stack.findWinner(nowMillis, this.clock.overrideFilter());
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

    public void collect(List<LumenOverrideInfo> into) {
        long nowMillis = this.clock.liveMillis();
        for (LumenOverrideStack<LumenMenuStyle> stack : this.stylesByKey.values()) {
            for (LumenOverrideStack.Entry<LumenMenuStyle> entry : stack.entriesInBlendOrder()) {
                boolean isEffective = this.clock.isAccepted(entry.owner(), stack.target())
                        && entry.isVisible(nowMillis);
                Component value = Component.translatable("chaoslumen.overrides.value.menu_style",
                        entry.value.layers().size(), entry.value.colors().size());
                into.add(new LumenOverrideInfo(entry.owner(), LumenOverrideInfo.Kind.MENU, entry.value.id(), value,
                        entry.priority(), entry.weight(nowMillis), entry.remainingMillis(nowMillis), isEffective));
            }
        }
    }

    private record StyleKey(String owner, String styleId) {
    }

    public record AppliedMenuStyle(LumenMenuStyle style, float weight, int priority, long sequence) {
    }
}

package dev.elifian.chaoslumen.common.runtime.control.scene;

import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.control.LumenOverrideInfo;
import dev.elifian.chaoslumen.common.api.hand.LumenHandControl;
import dev.elifian.chaoslumen.common.api.hand.LumenHandItemRenderer;
import dev.elifian.chaoslumen.common.api.hand.LumenHandValue;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideClock;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideStack;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideTarget;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;

public final class LumenHandControlImpl implements LumenHandControl {
    private final LumenOverrideClock clock;
    private final Map<LumenHandValue, LumenOverrideStack<Float>> stacks = new EnumMap<>(LumenHandValue.class);
    private final Map<InteractionHand, Set<String>> hidingOwnersByHand = new EnumMap<>(InteractionHand.class);
    private final Map<Item, List<OwnedItemRenderer>> itemRenderersByItem = new HashMap<>();

    public LumenHandControlImpl(LumenOverrideClock clock) {
        this.clock = clock;
        for (LumenHandValue value : LumenHandValue.values()) {
            this.stacks.put(value, new LumenOverrideStack<>(new LumenOverrideTarget(LumenOverrideInfo.Kind.HAND,
                    value.name())));
        }
        for (InteractionHand hand : InteractionHand.values()) {
            this.hidingOwnersByHand.put(hand, new HashSet<>());
        }
    }

    @Override
    public void set(LumenOverride override, LumenHandValue value, float amount) {
        Objects.requireNonNull(override, "override");
        LumenOverrideStack<Float> stack = this.stacks.get(Objects.requireNonNull(value, "value"));
        stack.put(override, amount, this.clock.liveMillis(),
                this.clock.nextSequenceForNewOverride(override.owner(), stack.target()));
    }

    @Override
    public void clear(String owner, LumenHandValue value) {
        this.stacks.get(value).release(owner, this.clock.liveMillis());
    }

    @Override
    public void setHidden(String owner, InteractionHand hand, boolean isHidden) {
        Set<String> hidingOwners = this.hidingOwnersByHand.get(Objects.requireNonNull(hand, "hand"));
        if (isHidden) {
            hidingOwners.add(Objects.requireNonNull(owner, "owner"));
        } else {
            hidingOwners.remove(owner);
        }
    }

    @Override
    public boolean isHidden(InteractionHand hand) {
        return !this.hidingOwnersByHand.get(hand).isEmpty();
    }

    @Override
    public void setItemRenderer(String owner, Item item, LumenHandItemRenderer renderer) {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(renderer, "renderer");
        List<OwnedItemRenderer> renderers = this.itemRenderersByItem.computeIfAbsent(
                Objects.requireNonNull(item, "item"), key -> new ArrayList<>(1));
        renderers.removeIf(existing -> existing.owner().equals(owner));
        renderers.add(new OwnedItemRenderer(owner, renderer));
    }

    @Override
    public void removeItemRenderer(String owner, Item item) {
        List<OwnedItemRenderer> renderers = this.itemRenderersByItem.get(item);
        if (renderers == null) {
            return;
        }
        renderers.removeIf(existing -> existing.owner().equals(owner));
        if (renderers.isEmpty()) {
            this.itemRenderersByItem.remove(item);
        }
    }

    @Override
    public void clear(String owner) {
        long nowMillis = this.clock.liveMillis();
        this.stacks.values().forEach(stack -> stack.release(owner, nowMillis));
        this.hidingOwnersByHand.values().forEach(hidingOwners -> hidingOwners.remove(owner));
        this.itemRenderersByItem.values()
                .forEach(renderers -> renderers.removeIf(entry -> entry.owner().equals(owner)));
        this.itemRenderersByItem.values().removeIf(List::isEmpty);
    }

    @Override
    public float current(LumenHandValue value, float base) {
        long nowMillis = this.clock.frameMillis();
        LumenOverrideStack<Float> stack = this.stacks.get(value);
        stack.pruneExpired(nowMillis);
        float result = base;
        for (LumenOverrideStack.Entry<Float> entry : stack.entriesInBlendOrder()) {
            if (this.clock.isAccepted(entry.owner(), stack.target())) {
                result += (entry.value - result) * entry.weight(nowMillis);
            }
        }
        return result;
    }

    public LumenHandItemRenderer itemRenderer(Item item) {
        List<OwnedItemRenderer> renderers = this.itemRenderersByItem.get(item);
        return renderers == null ? null : renderers.get(renderers.size() - 1).renderer();
    }

    public boolean hasItemRenderers() {
        return !this.itemRenderersByItem.isEmpty();
    }

    public void collect(List<LumenOverrideInfo> into) {
        long nowMillis = this.clock.frameMillis();
        for (LumenOverrideStack<Float> stack : this.stacks.values()) {
            for (LumenOverrideStack.Entry<Float> entry : stack.entriesInBlendOrder()) {
                boolean isEffective = this.clock.isAccepted(entry.owner(), stack.target())
                        && entry.isVisible(nowMillis);
                into.add(new LumenOverrideInfo(entry.owner(), LumenOverrideInfo.Kind.HAND, stack.target().name(),
                        Component.literal(String.valueOf(entry.value)), entry.priority(), entry.weight(nowMillis),
                        entry.remainingMillis(nowMillis), isEffective));
            }
        }
    }

    private record OwnedItemRenderer(String owner, LumenHandItemRenderer renderer) {
    }
}

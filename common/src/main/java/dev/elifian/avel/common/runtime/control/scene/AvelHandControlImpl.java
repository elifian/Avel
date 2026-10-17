package dev.elifian.avel.common.runtime.control.scene;

import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.control.AvelOverrideInfo;
import dev.elifian.avel.common.api.hand.AvelHandControl;
import dev.elifian.avel.common.api.hand.AvelHandItemRenderer;
import dev.elifian.avel.common.api.hand.AvelHandValue;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideClock;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideStack;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideTarget;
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

public final class AvelHandControlImpl implements AvelHandControl {
    private final AvelOverrideClock clock;
    private final Map<AvelHandValue, AvelOverrideStack<Float>> stacks = new EnumMap<>(AvelHandValue.class);
    private final Map<InteractionHand, Set<String>> hidingOwnersByHand = new EnumMap<>(InteractionHand.class);
    private final Map<Item, List<OwnedItemRenderer>> itemRenderersByItem = new HashMap<>();

    public AvelHandControlImpl(AvelOverrideClock clock) {
        this.clock = clock;
        for (AvelHandValue value : AvelHandValue.values()) {
            this.stacks.put(value, new AvelOverrideStack<>(new AvelOverrideTarget(AvelOverrideInfo.Kind.HAND,
                    value.name())));
        }
        for (InteractionHand hand : InteractionHand.values()) {
            this.hidingOwnersByHand.put(hand, new HashSet<>());
        }
    }

    @Override
    public void set(AvelOverride override, AvelHandValue value, float amount) {
        Objects.requireNonNull(override, "override");
        AvelOverrideStack<Float> stack = this.stacks.get(Objects.requireNonNull(value, "value"));
        stack.put(override, amount, this.clock.liveMillis(),
                this.clock.nextSequenceForNewOverride(override.owner(), stack.target()));
    }

    @Override
    public void clear(String owner, AvelHandValue value) {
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
    public void setItemRenderer(String owner, Item item, AvelHandItemRenderer renderer) {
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
    public float current(AvelHandValue value, float base) {
        long nowMillis = this.clock.frameMillis();
        AvelOverrideStack<Float> stack = this.stacks.get(value);
        stack.pruneExpired(nowMillis);
        float result = base;
        for (AvelOverrideStack.Entry<Float> entry : stack.entriesInBlendOrder()) {
            if (this.clock.isAccepted(entry.owner(), stack.target())) {
                result += (entry.value - result) * entry.weight(nowMillis);
            }
        }
        return result;
    }

    public AvelHandItemRenderer itemRenderer(Item item) {
        List<OwnedItemRenderer> renderers = this.itemRenderersByItem.get(item);
        return renderers == null ? null : renderers.get(renderers.size() - 1).renderer();
    }

    public boolean hasItemRenderers() {
        return !this.itemRenderersByItem.isEmpty();
    }

    public void collect(List<AvelOverrideInfo> into) {
        long nowMillis = this.clock.frameMillis();
        for (AvelOverrideStack<Float> stack : this.stacks.values()) {
            for (AvelOverrideStack.Entry<Float> entry : stack.entriesInBlendOrder()) {
                boolean isEffective = this.clock.isAccepted(entry.owner(), stack.target())
                        && entry.isVisible(nowMillis);
                into.add(new AvelOverrideInfo(entry.owner(), AvelOverrideInfo.Kind.HAND, stack.target().name(),
                        Component.literal(String.valueOf(entry.value)), entry.priority(), entry.weight(nowMillis),
                        entry.remainingMillis(nowMillis), isEffective));
            }
        }
    }

    private record OwnedItemRenderer(String owner, AvelHandItemRenderer renderer) {
    }
}

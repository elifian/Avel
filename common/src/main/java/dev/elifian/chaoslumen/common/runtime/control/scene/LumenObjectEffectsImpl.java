package dev.elifian.chaoslumen.common.runtime.control.scene;

import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.control.LumenOverrideInfo;
import dev.elifian.chaoslumen.common.api.object.LumenObjectEffect;
import dev.elifian.chaoslumen.common.api.object.LumenObjectEffects;
import dev.elifian.chaoslumen.common.api.object.LumenObjectTarget;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideClock;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideStack;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideTarget;
import dev.elifian.chaoslumen.common.runtime.material.LumenObjectDrawEffects;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public final class LumenObjectEffectsImpl implements LumenObjectEffects {
    private static final Map<LumenObjectEffect.Kind, LumenOverrideTarget> TARGETS_BY_KIND = targetsByKind();

    private final LumenOverrideClock clock;
    private final Map<LumenObjectTarget, Map<LumenObjectEffect.Kind, LumenOverrideStack<LumenObjectEffect>>> stacks =
            new HashMap<>();
    private final Map<UUID, LumenObjectDrawEffects> entityEffects = new HashMap<>();
    private final Map<ResourceKey<Level>, Long2ObjectOpenHashMap<LumenObjectDrawEffects>> blockEntityEffects =
            new HashMap<>();
    private boolean hasEverApplied;

    public LumenObjectEffectsImpl(LumenOverrideClock clock) {
        this.clock = clock;
    }

    @Override
    public void apply(LumenOverride override, LumenObjectTarget target, LumenObjectEffect effect) {
        Objects.requireNonNull(override, "override");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(effect, "effect");
        LumenOverrideStack<LumenObjectEffect> stack = this.stacks
                .computeIfAbsent(target, ignored -> new EnumMap<>(LumenObjectEffect.Kind.class))
                .computeIfAbsent(effect.kind(), kind -> new LumenOverrideStack<>(TARGETS_BY_KIND.get(kind)));
        stack.put(override, effect, this.clock.liveMillis(),
                this.clock.nextSequenceForNewOverride(override.owner(), stack.target()));
        this.hasEverApplied = true;
    }

    @Override
    public void remove(String owner, LumenObjectTarget target, LumenObjectEffect.Kind kind) {
        Objects.requireNonNull(owner, "owner");
        LumenOverrideStack<LumenObjectEffect> stack = stackOf(target, kind);
        if (stack != null) {
            stack.release(owner, this.clock.liveMillis());
        }
    }

    @Override
    public boolean isApplied(LumenObjectTarget target, LumenObjectEffect.Kind kind) {
        LumenOverrideStack<LumenObjectEffect> stack = stackOf(target, kind);
        return stack != null && stack.findWinner(this.clock.liveMillis(), this.clock.overrideFilter()) != null;
    }

    public boolean hasEverApplied() {
        return this.hasEverApplied;
    }

    public void clear(String owner) {
        long nowMillis = this.clock.liveMillis();
        for (Map<LumenObjectEffect.Kind, LumenOverrideStack<LumenObjectEffect>> byKind : this.stacks.values()) {
            for (LumenOverrideStack<LumenObjectEffect> stack : byKind.values()) {
                stack.release(owner, nowMillis);
            }
        }
    }

    public void beginFrame() {
        if (!this.entityEffects.isEmpty()) {
            this.entityEffects.clear();
        }
        if (!this.blockEntityEffects.isEmpty()) {
            this.blockEntityEffects.values().forEach(Long2ObjectOpenHashMap::clear);
        }
        if (this.stacks.isEmpty()) {
            return;
        }
        long nowMillis = this.clock.liveMillis();
        Iterator<Map.Entry<LumenObjectTarget, Map<LumenObjectEffect.Kind, LumenOverrideStack<LumenObjectEffect>>>>
                targets = this.stacks.entrySet().iterator();
        while (targets.hasNext()) {
            Map.Entry<LumenObjectTarget, Map<LumenObjectEffect.Kind, LumenOverrideStack<LumenObjectEffect>>> entry =
                    targets.next();
            LumenObjectDrawEffects resolved = resolve(entry.getValue(), nowMillis);
            if (entry.getValue().isEmpty()) {
                targets.remove();
            } else if (resolved != LumenObjectDrawEffects.NONE) {
                publish(entry.getKey(), resolved);
            }
        }
    }

    public LumenObjectDrawEffects entityEffects(UUID entity) {
        if (this.entityEffects.isEmpty()) {
            return LumenObjectDrawEffects.NONE;
        }
        return this.entityEffects.getOrDefault(entity, LumenObjectDrawEffects.NONE);
    }

    public LumenObjectDrawEffects blockEntityEffects(ResourceKey<Level> dimension, BlockPos pos) {
        Long2ObjectOpenHashMap<LumenObjectDrawEffects> byPosition = this.blockEntityEffects.get(dimension);
        if (byPosition == null || byPosition.isEmpty()) {
            return LumenObjectDrawEffects.NONE;
        }
        LumenObjectDrawEffects effects = byPosition.get(pos.asLong());
        return effects == null ? LumenObjectDrawEffects.NONE : effects;
    }

    public void collect(List<LumenOverrideInfo> into) {
        long nowMillis = this.clock.frameMillis();
        this.stacks.forEach((target, byKind) -> byKind.values().forEach(stack -> {
            for (LumenOverrideStack.Entry<LumenObjectEffect> entry : stack.entriesInBlendOrder()) {
                boolean isEffective = this.clock.isAccepted(entry.owner(), stack.target())
                        && entry.isVisible(nowMillis);
                into.add(new LumenOverrideInfo(entry.owner(), LumenOverrideInfo.Kind.OBJECT, stack.target().name(),
                        Component.literal(describe(target)), entry.priority(), entry.weight(nowMillis),
                        entry.remainingMillis(nowMillis), isEffective));
            }
        }));
    }

    private LumenObjectDrawEffects resolve(Map<LumenObjectEffect.Kind, LumenOverrideStack<LumenObjectEffect>> byKind,
            long nowMillis) {
        LumenObjectDrawEffects resolved = LumenObjectDrawEffects.NONE;
        Iterator<LumenOverrideStack<LumenObjectEffect>> stacksOfTarget = byKind.values().iterator();
        while (stacksOfTarget.hasNext()) {
            LumenOverrideStack<LumenObjectEffect> stack = stacksOfTarget.next();
            stack.pruneExpired(nowMillis);
            if (stack.isEmpty()) {
                stacksOfTarget.remove();
                continue;
            }
            LumenOverrideStack.Entry<LumenObjectEffect> winner = stack.findWinner(nowMillis,
                    this.clock.overrideFilter());
            if (winner != null) {
                resolved = resolved.withWeighted(winner.value, winner.weight(nowMillis));
            }
        }
        return resolved;
    }

    private void publish(LumenObjectTarget target, LumenObjectDrawEffects resolved) {
        if (target instanceof LumenObjectTarget.EntityTarget entity) {
            this.entityEffects.put(entity.entity(), resolved);
        } else if (target instanceof LumenObjectTarget.BlockEntityTarget blockEntity) {
            this.blockEntityEffects.computeIfAbsent(blockEntity.dimension(),
                    dimension -> new Long2ObjectOpenHashMap<>())
                    .put(blockEntity.pos().asLong(), resolved);
        }
    }

    private LumenOverrideStack<LumenObjectEffect> stackOf(LumenObjectTarget target, LumenObjectEffect.Kind kind) {
        Map<LumenObjectEffect.Kind, LumenOverrideStack<LumenObjectEffect>> byKind =
                this.stacks.get(Objects.requireNonNull(target, "target"));
        return byKind == null ? null : byKind.get(Objects.requireNonNull(kind, "kind"));
    }

    private static String describe(LumenObjectTarget target) {
        if (target instanceof LumenObjectTarget.BlockEntityTarget blockEntity) {
            return blockEntity.dimension().location() + " " + blockEntity.pos().toShortString();
        }
        return ((LumenObjectTarget.EntityTarget) target).entity().toString();
    }

    private static Map<LumenObjectEffect.Kind, LumenOverrideTarget> targetsByKind() {
        Map<LumenObjectEffect.Kind, LumenOverrideTarget> targets = new EnumMap<>(LumenObjectEffect.Kind.class);
        for (LumenObjectEffect.Kind kind : LumenObjectEffect.Kind.values()) {
            targets.put(kind, new LumenOverrideTarget(LumenOverrideInfo.Kind.OBJECT, kind.name()));
        }
        return targets;
    }
}

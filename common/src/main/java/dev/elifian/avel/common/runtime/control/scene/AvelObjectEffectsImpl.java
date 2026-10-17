package dev.elifian.avel.common.runtime.control.scene;

import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.control.AvelOverrideInfo;
import dev.elifian.avel.common.api.object.AvelObjectEffect;
import dev.elifian.avel.common.api.object.AvelObjectEffects;
import dev.elifian.avel.common.api.object.AvelObjectTarget;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideClock;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideStack;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideTarget;
import dev.elifian.avel.common.runtime.material.AvelObjectDrawEffects;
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

public final class AvelObjectEffectsImpl implements AvelObjectEffects {
    private static final Map<AvelObjectEffect.Kind, AvelOverrideTarget> TARGETS_BY_KIND = targetsByKind();

    private final AvelOverrideClock clock;
    private final Map<AvelObjectTarget, Map<AvelObjectEffect.Kind, AvelOverrideStack<AvelObjectEffect>>> stacks =
            new HashMap<>();
    private final Map<UUID, AvelObjectDrawEffects> entityEffects = new HashMap<>();
    private final Map<ResourceKey<Level>, Long2ObjectOpenHashMap<AvelObjectDrawEffects>> blockEntityEffects =
            new HashMap<>();
    private boolean hasEverApplied;

    public AvelObjectEffectsImpl(AvelOverrideClock clock) {
        this.clock = clock;
    }

    @Override
    public void apply(AvelOverride override, AvelObjectTarget target, AvelObjectEffect effect) {
        Objects.requireNonNull(override, "override");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(effect, "effect");
        AvelOverrideStack<AvelObjectEffect> stack = this.stacks
                .computeIfAbsent(target, ignored -> new EnumMap<>(AvelObjectEffect.Kind.class))
                .computeIfAbsent(effect.kind(), kind -> new AvelOverrideStack<>(TARGETS_BY_KIND.get(kind)));
        stack.put(override, effect, this.clock.liveMillis(),
                this.clock.nextSequenceForNewOverride(override.owner(), stack.target()));
        this.hasEverApplied = true;
    }

    @Override
    public void remove(String owner, AvelObjectTarget target, AvelObjectEffect.Kind kind) {
        Objects.requireNonNull(owner, "owner");
        AvelOverrideStack<AvelObjectEffect> stack = stackOf(target, kind);
        if (stack != null) {
            stack.release(owner, this.clock.liveMillis());
        }
    }

    @Override
    public boolean isApplied(AvelObjectTarget target, AvelObjectEffect.Kind kind) {
        AvelOverrideStack<AvelObjectEffect> stack = stackOf(target, kind);
        return stack != null && stack.findWinner(this.clock.liveMillis(), this.clock.overrideFilter()) != null;
    }

    public boolean hasEverApplied() {
        return this.hasEverApplied;
    }

    public void clear(String owner) {
        long nowMillis = this.clock.liveMillis();
        for (Map<AvelObjectEffect.Kind, AvelOverrideStack<AvelObjectEffect>> byKind : this.stacks.values()) {
            for (AvelOverrideStack<AvelObjectEffect> stack : byKind.values()) {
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
        Iterator<Map.Entry<AvelObjectTarget, Map<AvelObjectEffect.Kind, AvelOverrideStack<AvelObjectEffect>>>>
                targets = this.stacks.entrySet().iterator();
        while (targets.hasNext()) {
            Map.Entry<AvelObjectTarget, Map<AvelObjectEffect.Kind, AvelOverrideStack<AvelObjectEffect>>> entry =
                    targets.next();
            AvelObjectDrawEffects resolved = resolve(entry.getValue(), nowMillis);
            if (entry.getValue().isEmpty()) {
                targets.remove();
            } else if (resolved != AvelObjectDrawEffects.NONE) {
                publish(entry.getKey(), resolved);
            }
        }
    }

    public AvelObjectDrawEffects entityEffects(UUID entity) {
        if (this.entityEffects.isEmpty()) {
            return AvelObjectDrawEffects.NONE;
        }
        return this.entityEffects.getOrDefault(entity, AvelObjectDrawEffects.NONE);
    }

    public AvelObjectDrawEffects blockEntityEffects(ResourceKey<Level> dimension, BlockPos pos) {
        Long2ObjectOpenHashMap<AvelObjectDrawEffects> byPosition = this.blockEntityEffects.get(dimension);
        if (byPosition == null || byPosition.isEmpty()) {
            return AvelObjectDrawEffects.NONE;
        }
        AvelObjectDrawEffects effects = byPosition.get(pos.asLong());
        return effects == null ? AvelObjectDrawEffects.NONE : effects;
    }

    public void collect(List<AvelOverrideInfo> into) {
        long nowMillis = this.clock.frameMillis();
        this.stacks.forEach((target, byKind) -> byKind.values().forEach(stack -> {
            for (AvelOverrideStack.Entry<AvelObjectEffect> entry : stack.entriesInBlendOrder()) {
                boolean isEffective = this.clock.isAccepted(entry.owner(), stack.target())
                        && entry.isVisible(nowMillis);
                into.add(new AvelOverrideInfo(entry.owner(), AvelOverrideInfo.Kind.OBJECT, stack.target().name(),
                        Component.literal(describe(target)), entry.priority(), entry.weight(nowMillis),
                        entry.remainingMillis(nowMillis), isEffective));
            }
        }));
    }

    private AvelObjectDrawEffects resolve(Map<AvelObjectEffect.Kind, AvelOverrideStack<AvelObjectEffect>> byKind,
            long nowMillis) {
        AvelObjectDrawEffects resolved = AvelObjectDrawEffects.NONE;
        Iterator<AvelOverrideStack<AvelObjectEffect>> stacksOfTarget = byKind.values().iterator();
        while (stacksOfTarget.hasNext()) {
            AvelOverrideStack<AvelObjectEffect> stack = stacksOfTarget.next();
            stack.pruneExpired(nowMillis);
            if (stack.isEmpty()) {
                stacksOfTarget.remove();
                continue;
            }
            AvelOverrideStack.Entry<AvelObjectEffect> winner = stack.findWinner(nowMillis,
                    this.clock.overrideFilter());
            if (winner != null) {
                resolved = resolved.withWeighted(winner.value, winner.weight(nowMillis));
            }
        }
        return resolved;
    }

    private void publish(AvelObjectTarget target, AvelObjectDrawEffects resolved) {
        if (target instanceof AvelObjectTarget.EntityTarget entity) {
            this.entityEffects.put(entity.entity(), resolved);
        } else if (target instanceof AvelObjectTarget.BlockEntityTarget blockEntity) {
            this.blockEntityEffects.computeIfAbsent(blockEntity.dimension(),
                    dimension -> new Long2ObjectOpenHashMap<>())
                    .put(blockEntity.pos().asLong(), resolved);
        }
    }

    private AvelOverrideStack<AvelObjectEffect> stackOf(AvelObjectTarget target, AvelObjectEffect.Kind kind) {
        Map<AvelObjectEffect.Kind, AvelOverrideStack<AvelObjectEffect>> byKind =
                this.stacks.get(Objects.requireNonNull(target, "target"));
        return byKind == null ? null : byKind.get(Objects.requireNonNull(kind, "kind"));
    }

    private static String describe(AvelObjectTarget target) {
        if (target instanceof AvelObjectTarget.BlockEntityTarget blockEntity) {
            return blockEntity.dimension().location() + " " + blockEntity.pos().toShortString();
        }
        return ((AvelObjectTarget.EntityTarget) target).entity().toString();
    }

    private static Map<AvelObjectEffect.Kind, AvelOverrideTarget> targetsByKind() {
        Map<AvelObjectEffect.Kind, AvelOverrideTarget> targets = new EnumMap<>(AvelObjectEffect.Kind.class);
        for (AvelObjectEffect.Kind kind : AvelObjectEffect.Kind.values()) {
            targets.put(kind, new AvelOverrideTarget(AvelOverrideInfo.Kind.OBJECT, kind.name()));
        }
        return targets;
    }
}

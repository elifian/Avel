package dev.elifian.avel.common.runtime.control.override;

import dev.elifian.avel.common.config.AvelConfig;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

public record AvelOverridePolicy(boolean areModOverridesEnabled, Set<String> blockedOwners,
        Map<String, Set<AvelOverrideTarget>> blockedTargetsByOwner) {
    public AvelOverridePolicy {
        blockedOwners = Set.copyOf(blockedOwners);
        Map<String, Set<AvelOverrideTarget>> nonEmptyTargets = new TreeMap<>();
        blockedTargetsByOwner.forEach((owner, targets) -> {
            if (!targets.isEmpty()) {
                nonEmptyTargets.put(owner, Set.copyOf(targets));
            }
        });
        blockedTargetsByOwner = Map.copyOf(nonEmptyTargets);
    }

    public static AvelOverridePolicy readFrom(AvelConfig config) {
        Map<String, Set<AvelOverrideTarget>> blockedTargets = new TreeMap<>();
        config.get(AvelConfig.BLOCKED_TARGET_KEYS_BY_OWNER).forEach((owner, targetKeys) -> {
            Set<AvelOverrideTarget> targets = new TreeSet<>();
            for (String targetKey : targetKeys) {
                AvelOverrideTarget target = AvelOverrideTarget.parseKey(targetKey);
                if (target != null) {
                    targets.add(target);
                }
            }
            blockedTargets.put(owner, targets);
        });
        return new AvelOverridePolicy(config.get(AvelConfig.MOD_OVERRIDES_ENABLED),
                config.get(AvelConfig.BLOCKED_OWNERS),
                blockedTargets);
    }

    public void writeTo(AvelConfig config) {
        Map<String, Set<String>> blockedTargetKeys = new TreeMap<>();
        this.blockedTargetsByOwner.forEach((owner, targets) -> {
            Set<String> targetKeys = new TreeSet<>();
            targets.forEach(target -> targetKeys.add(target.key()));
            blockedTargetKeys.put(owner, targetKeys);
        });
        config.set(AvelConfig.MOD_OVERRIDES_ENABLED, this.areModOverridesEnabled);
        config.set(AvelConfig.BLOCKED_OWNERS, this.blockedOwners);
        config.set(AvelConfig.BLOCKED_TARGET_KEYS_BY_OWNER, blockedTargetKeys);
    }

    public Set<AvelOverrideTarget> blockedTargetsOf(String owner) {
        return this.blockedTargetsByOwner.getOrDefault(owner, Set.of());
    }

    public AvelOverrideFilter toFilter() {
        boolean isEverythingAccepted = this.areModOverridesEnabled && this.blockedOwners.isEmpty()
                && this.blockedTargetsByOwner.isEmpty();
        if (isEverythingAccepted) {
            return AvelOverrideFilter.ACCEPT_ALL;
        }
        return this::accepts;
    }

    private boolean accepts(String owner, AvelOverrideTarget target) {
        return this.areModOverridesEnabled && !this.blockedOwners.contains(owner)
                && !blockedTargetsOf(owner).contains(target);
    }
}

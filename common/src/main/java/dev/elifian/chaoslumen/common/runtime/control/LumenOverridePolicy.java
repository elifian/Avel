package dev.elifian.chaoslumen.common.runtime.control;

import dev.elifian.chaoslumen.common.config.LumenConfig;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

public record LumenOverridePolicy(boolean areModOverridesEnabled, Set<String> blockedOwners,
        Map<String, Set<LumenOverrideTarget>> blockedTargetsByOwner) {
    public LumenOverridePolicy {
        blockedOwners = Set.copyOf(blockedOwners);
        Map<String, Set<LumenOverrideTarget>> nonEmptyTargets = new TreeMap<>();
        blockedTargetsByOwner.forEach((owner, targets) -> {
            if (!targets.isEmpty()) {
                nonEmptyTargets.put(owner, Set.copyOf(targets));
            }
        });
        blockedTargetsByOwner = Map.copyOf(nonEmptyTargets);
    }

    public static LumenOverridePolicy readFrom(LumenConfig config) {
        Map<String, Set<LumenOverrideTarget>> blockedTargets = new TreeMap<>();
        config.blockedTargetKeysByOwner.forEach((owner, targetKeys) -> {
            Set<LumenOverrideTarget> targets = new TreeSet<>();
            for (String targetKey : targetKeys) {
                LumenOverrideTarget target = LumenOverrideTarget.parseKey(targetKey);
                if (target != null) {
                    targets.add(target);
                }
            }
            blockedTargets.put(owner, targets);
        });
        return new LumenOverridePolicy(config.modOverridesEnabled, config.blockedOwners, blockedTargets);
    }

    public void writeTo(LumenConfig config) {
        config.modOverridesEnabled = this.areModOverridesEnabled;
        config.blockedOwners = new TreeSet<>(this.blockedOwners);
        config.blockedTargetKeysByOwner = new TreeMap<>();
        this.blockedTargetsByOwner.forEach((owner, targets) -> {
            Set<String> targetKeys = new TreeSet<>();
            targets.forEach(target -> targetKeys.add(target.key()));
            config.blockedTargetKeysByOwner.put(owner, targetKeys);
        });
    }

    public Set<LumenOverrideTarget> blockedTargetsOf(String owner) {
        return this.blockedTargetsByOwner.getOrDefault(owner, Set.of());
    }

    public LumenOverrideFilter toFilter() {
        boolean isEverythingAccepted = this.areModOverridesEnabled && this.blockedOwners.isEmpty()
                && this.blockedTargetsByOwner.isEmpty();
        if (isEverythingAccepted) {
            return LumenOverrideFilter.ACCEPT_ALL;
        }
        return this::accepts;
    }

    private boolean accepts(String owner, LumenOverrideTarget target) {
        return this.areModOverridesEnabled && !this.blockedOwners.contains(owner)
                && !blockedTargetsOf(owner).contains(target);
    }
}

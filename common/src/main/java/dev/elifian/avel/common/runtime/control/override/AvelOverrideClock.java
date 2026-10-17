package dev.elifian.avel.common.runtime.control.override;

import java.util.Set;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.function.LongSupplier;

public final class AvelOverrideClock {
    private final LongSupplier millisSource;
    private final ConcurrentMap<String, Set<AvelOverrideTarget>> knownTargetsByOwnerSorted =
            new ConcurrentSkipListMap<>();
    private long frameMillis;
    private long frameDeltaMillis;
    private long nextRegistrationSequence;
    private AvelOverrideFilter overrideFilter = AvelOverrideFilter.ACCEPT_ALL;

    public AvelOverrideClock(LongSupplier millisSource) {
        this.millisSource = millisSource;
        this.frameMillis = millisSource.getAsLong();
    }

    public void registerOwner(String owner) {
        knownTargetsOf(owner);
    }

    public Set<String> owners() {
        return this.knownTargetsByOwnerSorted.keySet();
    }

    public Set<AvelOverrideTarget> targetsOf(String owner) {
        return Set.copyOf(this.knownTargetsByOwnerSorted.getOrDefault(owner, Set.of()));
    }

    public void setOverrideFilter(AvelOverrideFilter overrideFilter) {
        this.overrideFilter = overrideFilter;
    }

    public long liveMillis() {
        return this.millisSource.getAsLong();
    }

    public long snapFrameMillis() {
        long nowMillis = this.millisSource.getAsLong();
        this.frameDeltaMillis = Math.max(0L, nowMillis - this.frameMillis);
        this.frameMillis = nowMillis;
        return nowMillis;
    }

    public long frameMillis() {
        return this.frameMillis;
    }

    public long frameDeltaMillis() {
        return this.frameDeltaMillis;
    }

    public long nextSequenceForNewOverride(String owner, AvelOverrideTarget target) {
        knownTargetsOf(owner).add(target);
        return this.nextRegistrationSequence++;
    }

    public boolean isAccepted(String owner, AvelOverrideTarget target) {
        return this.overrideFilter.accepts(owner, target);
    }

    public AvelOverrideFilter overrideFilter() {
        return this.overrideFilter;
    }

    private Set<AvelOverrideTarget> knownTargetsOf(String owner) {
        return this.knownTargetsByOwnerSorted.computeIfAbsent(owner, key -> new ConcurrentSkipListSet<>());
    }
}

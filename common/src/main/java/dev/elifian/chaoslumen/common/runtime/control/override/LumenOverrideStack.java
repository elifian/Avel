package dev.elifian.chaoslumen.common.runtime.control.override;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.control.LumenScope;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

public final class LumenOverrideStack<V> {
    private static final int TYPICAL_OVERRIDES_PER_TARGET = 2;

    private final LumenOverrideTarget target;
    private final List<Entry<V>> entriesInAscendingPrecedence = new ArrayList<>(TYPICAL_OVERRIDES_PER_TARGET);

    public LumenOverrideStack(LumenOverrideTarget target) {
        this.target = target;
    }

    public LumenOverrideTarget target() {
        return this.target;
    }

    public void put(LumenOverride override, V value, long nowMillis, long registrationSequence) {
        put(override, LumenScope.EVERYWHERE, value, nowMillis, registrationSequence);
    }

    public void put(LumenOverride override, LumenScope scope, V value, long nowMillis, long registrationSequence) {
        remove(override.owner(), scope);
        Entry<V> added = new Entry<>(override, scope, value, nowMillis, registrationSequence);
        this.entriesInAscendingPrecedence.add(insertionIndexFor(added), added);
    }

    public void release(String owner, long nowMillis) {
        for (Entry<V> entry : List.copyOf(this.entriesInAscendingPrecedence)) {
            if (entry.owner().equals(owner)) {
                releaseEntry(entry, nowMillis);
            }
        }
    }

    public void release(String owner, LumenScope scope, long nowMillis) {
        Entry<V> entry = findByOwnerAndScope(owner, scope);
        if (entry != null) {
            releaseEntry(entry, nowMillis);
        }
    }

    void remove(String owner) {
        this.entriesInAscendingPrecedence.removeIf(entry -> entry.owner().equals(owner));
    }

    public void updateScopeWeights(LumenScope.Camera camera, long elapsedMillis) {
        for (Entry<V> entry : this.entriesInAscendingPrecedence) {
            entry.updateScopeWeight(camera, elapsedMillis);
        }
    }

    public void pruneExpired(long nowMillis) {
        this.entriesInAscendingPrecedence.removeIf(entry -> entry.hasExpired(nowMillis));
    }

    public boolean isEmpty() {
        return this.entriesInAscendingPrecedence.isEmpty();
    }

    public Entry<V> findWinner(long nowMillis, LumenOverrideFilter filter) {
        for (int i = this.entriesInAscendingPrecedence.size() - 1; i >= 0; i--) {
            Entry<V> entry = this.entriesInAscendingPrecedence.get(i);
            if (filter.accepts(entry.owner(), this.target) && entry.isVisible(nowMillis)) {
                return entry;
            }
        }
        return null;
    }

    public List<Entry<V>> entriesInBlendOrder() {
        return Collections.unmodifiableList(this.entriesInAscendingPrecedence);
    }

    public void forEachFromHighestPrecedence(Consumer<Entry<V>> action) {
        for (int i = this.entriesInAscendingPrecedence.size() - 1; i >= 0; i--) {
            action.accept(this.entriesInAscendingPrecedence.get(i));
        }
    }

    private int insertionIndexFor(Entry<V> added) {
        int index = 0;
        while (index < this.entriesInAscendingPrecedence.size()
                && hasLowerPrecedence(this.entriesInAscendingPrecedence.get(index), added)) {
            index++;
        }
        return index;
    }

    private static boolean hasLowerPrecedence(Entry<?> existing, Entry<?> added) {
        int existingPriority = existing.priority();
        int addedPriority = added.priority();
        if (existingPriority != addedPriority) {
            return existingPriority < addedPriority;
        }
        return existing.registrationSequence < added.registrationSequence;
    }

    private void releaseEntry(Entry<V> entry, long nowMillis) {
        if (entry.shouldDisappearOnRelease(nowMillis)) {
            this.entriesInAscendingPrecedence.remove(entry);
            return;
        }
        if (!entry.isReleased()) {
            entry.startFadeOutFromCurrentWeight(nowMillis);
        }
    }

    private void remove(String owner, LumenScope scope) {
        this.entriesInAscendingPrecedence.removeIf(entry -> entry.owner().equals(owner) && entry.scope.equals(scope));
    }

    private Entry<V> findByOwnerAndScope(String owner, LumenScope scope) {
        for (Entry<V> entry : this.entriesInAscendingPrecedence) {
            if (entry.owner().equals(owner) && entry.scope.equals(scope)) {
                return entry;
            }
        }
        return null;
    }

    public static final class Entry<V> {
        private static final long NEVER = Long.MAX_VALUE;
        private static final long PERMANENT_REMAINING_MILLIS = -1L;
        private static final float FULL_WEIGHT = 1.0f;
        private static final float NO_WEIGHT = 0.0f;

        final LumenOverride override;
        public final LumenScope scope;
        public final V value;
        final long startMillis;
        public final long registrationSequence;
        private long fadeOutStartMillis = NEVER;
        private float scopeWeight;
        private boolean hasJudgedScope;

        Entry(LumenOverride override, LumenScope scope, V value, long startMillis, long registrationSequence) {
            this.override = override;
            this.scope = scope;
            this.value = value;
            this.startMillis = startMillis;
            this.registrationSequence = registrationSequence;
            this.scopeWeight = scope == LumenScope.EVERYWHERE ? FULL_WEIGHT : NO_WEIGHT;
        }

        public String owner() {
            return this.override.owner();
        }

        public int priority() {
            return this.override.priority();
        }

        public float weight(long nowMillis) {
            return timeWeight(nowMillis) * this.scopeWeight;
        }

        float scopeWeight() {
            return this.scopeWeight;
        }

        public boolean isVisible(long nowMillis) {
            return weight(nowMillis) > NO_WEIGHT;
        }

        public long remainingMillis(long nowMillis) {
            long endMillis = endMillis();
            if (endMillis == NEVER) {
                return PERMANENT_REMAINING_MILLIS;
            }
            return Math.max(0L, endMillis - nowMillis);
        }

        private boolean hasExpired(long nowMillis) {
            return nowMillis >= endMillis();
        }

        private boolean isReleased() {
            return this.fadeOutStartMillis != NEVER;
        }

        private boolean shouldDisappearOnRelease(long nowMillis) {
            boolean hasFadeOut = this.override.fadeOutMillis() != 0;
            boolean hasFinishedFadingOut = isReleased() && hasExpired(nowMillis);
            return !hasFadeOut || hasFinishedFadingOut;
        }

        private void startFadeOutFromCurrentWeight(long nowMillis) {
            float alreadyFadedFraction = FULL_WEIGHT - timeWeight(nowMillis);
            long alreadyFadedMillis = (long) (alreadyFadedFraction * this.override.fadeOutMillis());
            this.fadeOutStartMillis = nowMillis - alreadyFadedMillis;
        }

        private void updateScopeWeight(LumenScope.Camera camera, long elapsedMillis) {
            if (this.scope == LumenScope.EVERYWHERE) {
                return;
            }
            float targetWeight = matchesSafely(camera) ? FULL_WEIGHT : NO_WEIGHT;
            long transitionMillis = this.scope.transitionMillis();
            if (!this.hasJudgedScope || transitionMillis <= 0) {
                this.scopeWeight = targetWeight;
                this.hasJudgedScope = true;
                return;
            }
            float step = elapsedMillis / (float) transitionMillis;
            this.scopeWeight = targetWeight > this.scopeWeight ? Math.min(targetWeight, this.scopeWeight + step)
                    : Math.max(targetWeight, this.scopeWeight - step);
        }

        private boolean matchesSafely(LumenScope.Camera camera) {
            if (camera == null) {
                return false;
            }
            try {
                return this.scope.matches(camera);
            } catch (RuntimeException exception) {
                ChaosLumen.LOGGER.error("Scope {} of {} failed", this.scope.describe(), owner(), exception);
                return false;
            }
        }

        private float timeWeight(long nowMillis) {
            if (nowMillis < this.startMillis) {
                return weightBeforeStart();
            }
            long endMillis = endMillis();
            if (nowMillis >= endMillis) {
                return NO_WEIGHT;
            }
            return Math.min(fadeInWeight(nowMillis), fadeOutWeight(nowMillis, endMillis));
        }

        private long endMillis() {
            long durationEndMillis = this.override.isPermanent() ? NEVER
                    : this.startMillis + this.override.durationMillis();
            if (!isReleased()) {
                return durationEndMillis;
            }
            return Math.min(durationEndMillis, this.fadeOutStartMillis + this.override.fadeOutMillis());
        }

        private float weightBeforeStart() {
            boolean hasFadeIn = this.override.fadeInMillis() != 0;
            return hasFadeIn ? NO_WEIGHT : FULL_WEIGHT;
        }

        private float fadeInWeight(long nowMillis) {
            long fadeInMillis = this.override.fadeInMillis();
            long elapsedMillis = nowMillis - this.startMillis;
            if (fadeInMillis <= 0 || elapsedMillis >= fadeInMillis) {
                return FULL_WEIGHT;
            }
            return elapsedMillis / (float) fadeInMillis;
        }

        private float fadeOutWeight(long nowMillis, long endMillis) {
            long fadeOutMillis = this.override.fadeOutMillis();
            long untilEndMillis = endMillis - nowMillis;
            if (fadeOutMillis <= 0 || endMillis == NEVER || untilEndMillis >= fadeOutMillis) {
                return FULL_WEIGHT;
            }
            return untilEndMillis / (float) fadeOutMillis;
        }
    }
}

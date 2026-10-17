package dev.elifian.avel.common.runtime.control;

import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.control.AvelOverrideInfo;
import dev.elifian.avel.common.api.control.AvelProgramControl;
import dev.elifian.avel.common.api.pass.AvelModPass;
import dev.elifian.avel.common.api.pass.AvelPassPoint;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideClock;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideStack;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideTarget;
import dev.elifian.avel.common.runtime.texture.target.AvelModTargets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.network.chat.Component;

public final class AvelProgramControlImpl implements AvelProgramControl {
    private static final Comparator<AvelOverrideStack.Entry<PassInsertion>> INSERTION_EXECUTION_ORDER =
            Comparator.comparingInt((AvelOverrideStack.Entry<PassInsertion> entry) -> entry.priority()).reversed()
                    .thenComparingLong(entry -> entry.registrationSequence);

    private final AvelOverrideClock clock;
    private final Map<String, AvelOverrideStack<Boolean>> enabledOverridesByProgram = new HashMap<>();
    private final Map<String, AvelOverrideStack<AvelModPass>> replacementsByProgram = new HashMap<>();
    private final Map<InsertionKey, AvelOverrideStack<PassInsertion>> insertionsByKey = new LinkedHashMap<>();
    private Set<String> disabledPrograms = new HashSet<>();
    private Map<String, ActiveModPass> activeReplacements = new HashMap<>();
    private Map<AvelPassPoint, List<ActiveModPass>> activeInsertionsByPoint = new HashMap<>();
    private long stateGeneration;

    public AvelProgramControlImpl(AvelOverrideClock clock) {
        this.clock = clock;
    }

    @Override
    public void setEnabled(AvelOverride override, String program, boolean enabled) {
        String programName = requireProgramName(program);
        AvelOverrideStack<Boolean> stack =
                this.enabledOverridesByProgram.computeIfAbsent(programName, AvelProgramControlImpl::programStack);
        putOverride(stack, override, enabled);
    }

    @Override
    public void replace(AvelOverride override, String program, AvelModPass replacement) {
        Objects.requireNonNull(replacement, "replacement");
        AvelModTargets.declare(replacement);
        String programName = requireProgramName(program);
        AvelOverrideStack<AvelModPass> stack =
                this.replacementsByProgram.computeIfAbsent(programName, AvelProgramControlImpl::programStack);
        putOverride(stack, override, replacement);
    }

    @Override
    public void insert(AvelOverride override, AvelPassPoint point, AvelModPass pass) {
        Objects.requireNonNull(point, "point");
        Objects.requireNonNull(pass, "pass");
        AvelModTargets.declare(pass);
        AvelOverrideStack<PassInsertion> stack =
                new AvelOverrideStack<>(new AvelOverrideTarget(AvelOverrideInfo.Kind.PASS, pass.id()));
        putOverride(stack, override, new PassInsertion(point, pass));
        this.insertionsByKey.put(new InsertionKey(override.owner(), pass.id()), stack);
    }

    @Override
    public void clearProgram(String owner, String program) {
        long nowMillis = this.clock.liveMillis();
        AvelOverrideStack<Boolean> enabledOverrides = this.enabledOverridesByProgram.get(program);
        if (enabledOverrides != null) {
            enabledOverrides.release(owner, nowMillis);
        }
        AvelOverrideStack<AvelModPass> replacements = this.replacementsByProgram.get(program);
        if (replacements != null) {
            replacements.release(owner, nowMillis);
        }
    }

    @Override
    public void removePass(String owner, String passId) {
        AvelOverrideStack<PassInsertion> stack = this.insertionsByKey.get(new InsertionKey(owner, passId));
        if (stack != null) {
            stack.release(owner, this.clock.liveMillis());
        }
    }

    public void clearAll(String owner) {
        long nowMillis = this.clock.liveMillis();
        this.enabledOverridesByProgram.values().forEach(stack -> stack.release(owner, nowMillis));
        this.replacementsByProgram.values().forEach(stack -> stack.release(owner, nowMillis));
        this.insertionsByKey.values().forEach(stack -> stack.release(owner, nowMillis));
    }

    @Override
    public boolean isEnabled(String program) {
        return !this.disabledPrograms.contains(program);
    }

    @Override
    public List<String> insertedPasses(AvelPassPoint point) {
        List<ActiveModPass> passes = this.activeInsertionsByPoint.get(point);
        if (passes == null) {
            return List.of();
        }
        List<String> passIds = new ArrayList<>(passes.size());
        for (ActiveModPass active : passes) {
            passIds.add(active.pass.id());
        }
        return passIds;
    }

    public ActiveModPass replacement(String program) {
        return this.activeReplacements.get(program);
    }

    public List<ActiveModPass> passes(AvelPassPoint point) {
        return this.activeInsertionsByPoint.getOrDefault(point, List.of());
    }

    public boolean hasInsertedPasses() {
        return !this.activeInsertionsByPoint.isEmpty();
    }

    public long generation() {
        return this.stateGeneration;
    }

    public void beginFrame() {
        long nowMillis = this.clock.frameMillis();
        pruneExpiredOverrides(this.enabledOverridesByProgram, nowMillis);
        pruneExpiredOverrides(this.replacementsByProgram, nowMillis);
        pruneExpiredOverrides(this.insertionsByKey, nowMillis);
        boolean hasNoOverrides = this.enabledOverridesByProgram.isEmpty() && this.replacementsByProgram.isEmpty()
                && this.insertionsByKey.isEmpty();
        boolean wasEmpty = this.disabledPrograms.isEmpty() && this.activeReplacements.isEmpty()
                && this.activeInsertionsByPoint.isEmpty();
        if (hasNoOverrides && wasEmpty) {
            return;
        }
        Set<String> nextDisabledPrograms = resolveDisabledPrograms(nowMillis);
        Map<String, ActiveModPass> nextReplacements = resolveReplacements(nowMillis);
        Map<AvelPassPoint, List<ActiveModPass>> nextInsertions = resolveInsertions(nowMillis);
        if (hasEffectiveStateChanged(nextDisabledPrograms, nextReplacements, nextInsertions)) {
            this.stateGeneration++;
        }
        this.disabledPrograms = nextDisabledPrograms;
        this.activeReplacements = nextReplacements;
        this.activeInsertionsByPoint = nextInsertions;
    }

    public void collect(List<AvelOverrideInfo> into) {
        long nowMillis = this.clock.frameMillis();
        this.enabledOverridesByProgram.forEach(
                (program, stack) -> collectEnabledInfos(program, stack, nowMillis, into));
        this.replacementsByProgram.forEach(
                (program, stack) -> collectReplacementInfos(program, stack, nowMillis, into));
        for (AvelOverrideStack<PassInsertion> stack : this.insertionsByKey.values()) {
            collectInsertionInfos(stack, nowMillis, into);
        }
    }

    private static String requireProgramName(String program) {
        Objects.requireNonNull(program, "program");
        if (program.isEmpty()) {
            throw new IllegalArgumentException("Program name must not be empty");
        }
        return program;
    }

    private <V> void putOverride(AvelOverrideStack<V> stack, AvelOverride override, V value) {
        long nowMillis = this.clock.liveMillis();
        long sequence = this.clock.nextSequenceForNewOverride(override.owner(), stack.target());
        stack.put(override, value, nowMillis, sequence);
    }

    private static <V> AvelOverrideStack<V> programStack(String programName) {
        return new AvelOverrideStack<>(new AvelOverrideTarget(AvelOverrideInfo.Kind.PROGRAM, programName));
    }

    private static <K, V> void pruneExpiredOverrides(Map<K, AvelOverrideStack<V>> stacksByKey, long nowMillis) {
        Iterator<AvelOverrideStack<V>> stacks = stacksByKey.values().iterator();
        while (stacks.hasNext()) {
            AvelOverrideStack<V> stack = stacks.next();
            stack.pruneExpired(nowMillis);
            if (stack.isEmpty()) {
                stacks.remove();
            }
        }
    }

    private Set<String> resolveDisabledPrograms(long nowMillis) {
        Set<String> disabled = new HashSet<>();
        for (Map.Entry<String, AvelOverrideStack<Boolean>> programStack : this.enabledOverridesByProgram.entrySet()) {
            AvelOverrideStack.Entry<Boolean> winner =
                    programStack.getValue().findWinner(nowMillis, this.clock.overrideFilter());
            boolean isDisabledByWinner = winner != null && !winner.value;
            if (isDisabledByWinner) {
                disabled.add(programStack.getKey());
            }
        }
        return disabled;
    }

    private Map<String, ActiveModPass> resolveReplacements(long nowMillis) {
        Map<String, ActiveModPass> replacements = new HashMap<>();
        for (Map.Entry<String, AvelOverrideStack<AvelModPass>> programStack : this.replacementsByProgram.entrySet()) {
            AvelOverrideStack.Entry<AvelModPass> winner =
                    programStack.getValue().findWinner(nowMillis, this.clock.overrideFilter());
            if (winner != null) {
                replacements.put(programStack.getKey(), new ActiveModPass(winner.value, winner, this.clock));
            }
        }
        return replacements;
    }

    private Map<AvelPassPoint, List<ActiveModPass>> resolveInsertions(long nowMillis) {
        List<AvelOverrideStack.Entry<PassInsertion>> winners = new ArrayList<>();
        for (AvelOverrideStack<PassInsertion> stack : this.insertionsByKey.values()) {
            AvelOverrideStack.Entry<PassInsertion> winner = stack.findWinner(nowMillis, this.clock.overrideFilter());
            if (winner != null) {
                winners.add(winner);
            }
        }
        winners.sort(INSERTION_EXECUTION_ORDER);
        Map<AvelPassPoint, List<ActiveModPass>> insertionsByPoint = new HashMap<>();
        for (AvelOverrideStack.Entry<PassInsertion> winner : winners) {
            insertionsByPoint.computeIfAbsent(winner.value.point(), key -> new ArrayList<>())
                    .add(new ActiveModPass(winner.value.pass(), winner, this.clock));
        }
        return insertionsByPoint;
    }

    private boolean hasEffectiveStateChanged(Set<String> nextDisabledPrograms,
            Map<String, ActiveModPass> nextReplacements, Map<AvelPassPoint, List<ActiveModPass>> nextInsertions) {
        return !nextDisabledPrograms.equals(this.disabledPrograms)
                || !haveSameReplacementPasses(nextReplacements, this.activeReplacements)
                || !haveSameInsertedPasses(nextInsertions, this.activeInsertionsByPoint);
    }

    private static boolean haveSameReplacementPasses(Map<String, ActiveModPass> first,
            Map<String, ActiveModPass> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (Map.Entry<String, ActiveModPass> programReplacement : first.entrySet()) {
            ActiveModPass other = second.get(programReplacement.getKey());
            if (other == null || other.pass != programReplacement.getValue().pass) {
                return false;
            }
        }
        return true;
    }

    private static boolean haveSameInsertedPasses(Map<AvelPassPoint, List<ActiveModPass>> first,
            Map<AvelPassPoint, List<ActiveModPass>> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (Map.Entry<AvelPassPoint, List<ActiveModPass>> pointPasses : first.entrySet()) {
            List<ActiveModPass> other = second.get(pointPasses.getKey());
            if (other == null || !haveSamePassesInOrder(pointPasses.getValue(), other)) {
                return false;
            }
        }
        return true;
    }

    private static boolean haveSamePassesInOrder(List<ActiveModPass> first, List<ActiveModPass> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (int i = 0; i < first.size(); i++) {
            if (first.get(i).pass != second.get(i).pass) {
                return false;
            }
        }
        return true;
    }

    private void collectEnabledInfos(String program, AvelOverrideStack<Boolean> stack, long nowMillis,
            List<AvelOverrideInfo> into) {
        AvelOverrideStack.Entry<Boolean> winner = stack.findWinner(nowMillis, this.clock.overrideFilter());
        stack.forEachFromHighestPrecedence(entry -> into.add(new AvelOverrideInfo(entry.owner(),
                AvelOverrideInfo.Kind.PROGRAM, program, describeEnabled(entry.value), entry.priority(),
                entry.weight(nowMillis), entry.remainingMillis(nowMillis), entry == winner)));
    }

    private void collectReplacementInfos(String program, AvelOverrideStack<AvelModPass> stack, long nowMillis,
            List<AvelOverrideInfo> into) {
        AvelOverrideStack.Entry<AvelModPass> winner = stack.findWinner(nowMillis, this.clock.overrideFilter());
        stack.forEachFromHighestPrecedence(entry -> into.add(new AvelOverrideInfo(entry.owner(),
                AvelOverrideInfo.Kind.PROGRAM, program, describeReplacement(entry.value), entry.priority(),
                entry.weight(nowMillis), entry.remainingMillis(nowMillis), entry == winner)));
    }

    private void collectInsertionInfos(AvelOverrideStack<PassInsertion> stack, long nowMillis,
            List<AvelOverrideInfo> into) {
        for (AvelOverrideStack.Entry<PassInsertion> entry : stack.entriesInBlendOrder()) {
            boolean isEffective = this.clock.isAccepted(entry.owner(), stack.target()) && entry.isVisible(nowMillis);
            into.add(new AvelOverrideInfo(entry.owner(), AvelOverrideInfo.Kind.PASS, entry.value.pass().id(),
                    describePassPoint(entry.value.point()), entry.priority(), entry.weight(nowMillis),
                    entry.remainingMillis(nowMillis), isEffective));
        }
    }

    private static Component describeEnabled(boolean isEnabled) {
        return Component.translatable(isEnabled ? "avel.overrides.value.enabled"
                : "avel.overrides.value.disabled");
    }

    private static Component describeReplacement(AvelModPass replacement) {
        return Component.translatable("avel.overrides.value.replaced_by", replacement.id());
    }

    private static Component describePassPoint(AvelPassPoint point) {
        String side = point.isAfter() ? "avel.overrides.value.after" : "avel.overrides.value.before";
        String anchor = point.pass() != null ? point.pass() : point.stage().name().toLowerCase(Locale.ROOT);
        return Component.translatable(side, anchor);
    }

    private record PassInsertion(AvelPassPoint point, AvelModPass pass) {
    }

    private record InsertionKey(String owner, String passId) {
    }

    public static final class ActiveModPass {
        private final AvelModPass pass;
        private final AvelOverrideStack.Entry<?> override;
        private final AvelOverrideClock clock;

        ActiveModPass(AvelModPass pass, AvelOverrideStack.Entry<?> override, AvelOverrideClock clock) {
            this.pass = pass;
            this.override = override;
            this.clock = clock;
        }

        public AvelModPass pass() {
            return this.pass;
        }

        public String owner() {
            return this.override.owner();
        }

        public float weight() {
            return this.override.weight(this.clock.frameMillis());
        }
    }
}

package dev.elifian.chaoslumen.common.runtime.control;

import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.control.LumenOverrideInfo;
import dev.elifian.chaoslumen.common.api.control.LumenProgramControl;
import dev.elifian.chaoslumen.common.api.pass.LumenModPass;
import dev.elifian.chaoslumen.common.api.pass.LumenPassPoint;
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

public final class LumenProgramControlImpl implements LumenProgramControl {
    private static final Comparator<LumenOverrideStack.Entry<PassInsertion>> INSERTION_EXECUTION_ORDER =
            Comparator.comparingInt((LumenOverrideStack.Entry<PassInsertion> entry) -> entry.priority()).reversed()
                    .thenComparingLong(entry -> entry.registrationSequence);

    private final LumenOverrideClock clock;
    private final Map<String, LumenOverrideStack<Boolean>> enabledOverridesByProgram = new HashMap<>();
    private final Map<String, LumenOverrideStack<LumenModPass>> replacementsByProgram = new HashMap<>();
    private final Map<InsertionKey, LumenOverrideStack<PassInsertion>> insertionsByKey = new LinkedHashMap<>();
    private Set<String> disabledPrograms = new HashSet<>();
    private Map<String, ActiveModPass> activeReplacements = new HashMap<>();
    private Map<LumenPassPoint, List<ActiveModPass>> activeInsertionsByPoint = new HashMap<>();
    private long stateGeneration;

    public LumenProgramControlImpl(LumenOverrideClock clock) {
        this.clock = clock;
    }

    @Override
    public void setEnabled(LumenOverride override, String program, boolean enabled) {
        String programName = requireProgramName(program);
        LumenOverrideStack<Boolean> stack =
                this.enabledOverridesByProgram.computeIfAbsent(programName, LumenProgramControlImpl::programStack);
        putOverride(stack, override, enabled);
    }

    @Override
    public void replace(LumenOverride override, String program, LumenModPass replacement) {
        Objects.requireNonNull(replacement, "replacement");
        String programName = requireProgramName(program);
        LumenOverrideStack<LumenModPass> stack =
                this.replacementsByProgram.computeIfAbsent(programName, LumenProgramControlImpl::programStack);
        putOverride(stack, override, replacement);
    }

    @Override
    public void insert(LumenOverride override, LumenPassPoint point, LumenModPass pass) {
        Objects.requireNonNull(point, "point");
        Objects.requireNonNull(pass, "pass");
        LumenOverrideStack<PassInsertion> stack =
                new LumenOverrideStack<>(new LumenOverrideTarget(LumenOverrideInfo.Kind.PASS, pass.id()));
        putOverride(stack, override, new PassInsertion(point, pass));
        this.insertionsByKey.put(new InsertionKey(override.owner(), pass.id()), stack);
    }

    @Override
    public void clearProgram(String owner, String program) {
        long nowMillis = this.clock.liveMillis();
        LumenOverrideStack<Boolean> enabledOverrides = this.enabledOverridesByProgram.get(program);
        if (enabledOverrides != null) {
            enabledOverrides.release(owner, nowMillis);
        }
        LumenOverrideStack<LumenModPass> replacements = this.replacementsByProgram.get(program);
        if (replacements != null) {
            replacements.release(owner, nowMillis);
        }
    }

    @Override
    public void removePass(String owner, String passId) {
        LumenOverrideStack<PassInsertion> stack = this.insertionsByKey.get(new InsertionKey(owner, passId));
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
    public List<String> insertedPasses(LumenPassPoint point) {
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

    public List<ActiveModPass> passes(LumenPassPoint point) {
        return this.activeInsertionsByPoint.getOrDefault(point, List.of());
    }

    public boolean hasInsertedPasses() {
        return !this.activeInsertionsByPoint.isEmpty();
    }

    public long generation() {
        return this.stateGeneration;
    }

    public Set<LumenModPass> activePasses() {
        Set<LumenModPass> passes = new HashSet<>();
        for (ActiveModPass active : this.activeReplacements.values()) {
            passes.add(active.pass);
        }
        for (List<ActiveModPass> passesAtPoint : this.activeInsertionsByPoint.values()) {
            for (ActiveModPass active : passesAtPoint) {
                passes.add(active.pass);
            }
        }
        return passes;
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
        Map<LumenPassPoint, List<ActiveModPass>> nextInsertions = resolveInsertions(nowMillis);
        if (hasEffectiveStateChanged(nextDisabledPrograms, nextReplacements, nextInsertions)) {
            this.stateGeneration++;
        }
        this.disabledPrograms = nextDisabledPrograms;
        this.activeReplacements = nextReplacements;
        this.activeInsertionsByPoint = nextInsertions;
    }

    public void collect(List<LumenOverrideInfo> into) {
        long nowMillis = this.clock.frameMillis();
        this.enabledOverridesByProgram.forEach(
                (program, stack) -> collectEnabledInfos(program, stack, nowMillis, into));
        this.replacementsByProgram.forEach(
                (program, stack) -> collectReplacementInfos(program, stack, nowMillis, into));
        for (LumenOverrideStack<PassInsertion> stack : this.insertionsByKey.values()) {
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

    private <V> void putOverride(LumenOverrideStack<V> stack, LumenOverride override, V value) {
        long nowMillis = this.clock.liveMillis();
        long sequence = this.clock.nextSequenceForNewOverride(override.owner(), stack.target());
        stack.put(override, value, nowMillis, sequence);
    }

    private static <V> LumenOverrideStack<V> programStack(String programName) {
        return new LumenOverrideStack<>(new LumenOverrideTarget(LumenOverrideInfo.Kind.PROGRAM, programName));
    }

    private static <K, V> void pruneExpiredOverrides(Map<K, LumenOverrideStack<V>> stacksByKey, long nowMillis) {
        Iterator<LumenOverrideStack<V>> stacks = stacksByKey.values().iterator();
        while (stacks.hasNext()) {
            LumenOverrideStack<V> stack = stacks.next();
            stack.pruneExpired(nowMillis);
            if (stack.isEmpty()) {
                stacks.remove();
            }
        }
    }

    private Set<String> resolveDisabledPrograms(long nowMillis) {
        Set<String> disabled = new HashSet<>();
        for (Map.Entry<String, LumenOverrideStack<Boolean>> programStack : this.enabledOverridesByProgram.entrySet()) {
            LumenOverrideStack.Entry<Boolean> winner =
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
        for (Map.Entry<String, LumenOverrideStack<LumenModPass>> programStack : this.replacementsByProgram.entrySet()) {
            LumenOverrideStack.Entry<LumenModPass> winner =
                    programStack.getValue().findWinner(nowMillis, this.clock.overrideFilter());
            if (winner != null) {
                replacements.put(programStack.getKey(), new ActiveModPass(winner.value, winner, this.clock));
            }
        }
        return replacements;
    }

    private Map<LumenPassPoint, List<ActiveModPass>> resolveInsertions(long nowMillis) {
        List<LumenOverrideStack.Entry<PassInsertion>> winners = new ArrayList<>();
        for (LumenOverrideStack<PassInsertion> stack : this.insertionsByKey.values()) {
            LumenOverrideStack.Entry<PassInsertion> winner = stack.findWinner(nowMillis, this.clock.overrideFilter());
            if (winner != null) {
                winners.add(winner);
            }
        }
        winners.sort(INSERTION_EXECUTION_ORDER);
        Map<LumenPassPoint, List<ActiveModPass>> insertionsByPoint = new HashMap<>();
        for (LumenOverrideStack.Entry<PassInsertion> winner : winners) {
            insertionsByPoint.computeIfAbsent(winner.value.point(), key -> new ArrayList<>())
                    .add(new ActiveModPass(winner.value.pass(), winner, this.clock));
        }
        return insertionsByPoint;
    }

    private boolean hasEffectiveStateChanged(Set<String> nextDisabledPrograms,
            Map<String, ActiveModPass> nextReplacements, Map<LumenPassPoint, List<ActiveModPass>> nextInsertions) {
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

    private static boolean haveSameInsertedPasses(Map<LumenPassPoint, List<ActiveModPass>> first,
            Map<LumenPassPoint, List<ActiveModPass>> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (Map.Entry<LumenPassPoint, List<ActiveModPass>> pointPasses : first.entrySet()) {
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

    private void collectEnabledInfos(String program, LumenOverrideStack<Boolean> stack, long nowMillis,
            List<LumenOverrideInfo> into) {
        LumenOverrideStack.Entry<Boolean> winner = stack.findWinner(nowMillis, this.clock.overrideFilter());
        stack.forEachFromHighestPrecedence(entry -> into.add(new LumenOverrideInfo(entry.owner(),
                LumenOverrideInfo.Kind.PROGRAM, program, describeEnabled(entry.value), entry.priority(),
                entry.weight(nowMillis), entry.remainingMillis(nowMillis), entry == winner)));
    }

    private void collectReplacementInfos(String program, LumenOverrideStack<LumenModPass> stack, long nowMillis,
            List<LumenOverrideInfo> into) {
        LumenOverrideStack.Entry<LumenModPass> winner = stack.findWinner(nowMillis, this.clock.overrideFilter());
        stack.forEachFromHighestPrecedence(entry -> into.add(new LumenOverrideInfo(entry.owner(),
                LumenOverrideInfo.Kind.PROGRAM, program, describeReplacement(entry.value), entry.priority(),
                entry.weight(nowMillis), entry.remainingMillis(nowMillis), entry == winner)));
    }

    private void collectInsertionInfos(LumenOverrideStack<PassInsertion> stack, long nowMillis,
            List<LumenOverrideInfo> into) {
        for (LumenOverrideStack.Entry<PassInsertion> entry : stack.entriesInBlendOrder()) {
            boolean isEffective = this.clock.isAccepted(entry.owner(), stack.target()) && entry.isVisible(nowMillis);
            into.add(new LumenOverrideInfo(entry.owner(), LumenOverrideInfo.Kind.PASS, entry.value.pass().id(),
                    describePassPoint(entry.value.point()), entry.priority(), entry.weight(nowMillis),
                    entry.remainingMillis(nowMillis), isEffective));
        }
    }

    private static Component describeEnabled(boolean isEnabled) {
        return Component.translatable(isEnabled ? "chaoslumen.overrides.value.enabled"
                : "chaoslumen.overrides.value.disabled");
    }

    private static Component describeReplacement(LumenModPass replacement) {
        return Component.translatable("chaoslumen.overrides.value.replaced_by", replacement.id());
    }

    private static Component describePassPoint(LumenPassPoint point) {
        String side = point.isAfter() ? "chaoslumen.overrides.value.after" : "chaoslumen.overrides.value.before";
        String anchor = point.pass() != null ? point.pass() : point.stage().name().toLowerCase(Locale.ROOT);
        return Component.translatable(side, anchor);
    }

    private record PassInsertion(LumenPassPoint point, LumenModPass pass) {
    }

    private record InsertionKey(String owner, String passId) {
    }

    public static final class ActiveModPass {
        private final LumenModPass pass;
        private final LumenOverrideStack.Entry<?> override;
        private final LumenOverrideClock clock;

        ActiveModPass(LumenModPass pass, LumenOverrideStack.Entry<?> override, LumenOverrideClock clock) {
            this.pass = pass;
            this.override = override;
            this.clock = clock;
        }

        public LumenModPass pass() {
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

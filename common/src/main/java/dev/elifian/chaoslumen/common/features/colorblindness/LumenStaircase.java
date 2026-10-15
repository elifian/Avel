package dev.elifian.chaoslumen.common.features.colorblindness;

import java.util.ArrayList;
import java.util.List;

public final class LumenStaircase {
    private static final double FIRST_STEP_FACTOR = 2.0;
    private static final double MIN_STEP_FACTOR = 1.25;
    private static final int REVERSALS_TO_FINISH = 5;
    private static final int TRANSIENT_REVERSALS = 1;
    private static final int MISSES_AT_CEILING_TO_FINISH = 3;
    private static final int HITS_AT_FLOOR_TO_FINISH = 3;

    private final double ceiling;
    private final double floor;
    private int maxTrials;
    private int reversalsToFinish = REVERSALS_TO_FINISH;
    private final List<Double> reversals = new ArrayList<>();
    private double level;
    private double stepFactor = FIRST_STEP_FACTOR;
    private int trials;
    private int missesAtCeiling;
    private int hitsAtFloor;
    private Boolean lastWasCorrect;

    public LumenStaircase(double start, double floor, double ceiling, int maxTrials) {
        this.floor = floor;
        this.ceiling = ceiling;
        this.maxTrials = maxTrials;
        this.level = clamp(start);
    }

    public double level() {
        return this.level;
    }

    public double ceiling() {
        return this.ceiling;
    }

    public int trials() {
        return this.trials;
    }

    public void extend(int extraReversals, int extraTrials) {
        this.reversalsToFinish = this.reversals.size() + extraReversals;
        this.maxTrials = this.trials + extraTrials;
    }

    public void record(boolean isCorrect) {
        this.trials++;
        if (!isCorrect && this.level >= this.ceiling) {
            this.missesAtCeiling++;
        }
        if (isCorrect && this.level <= this.floor) {
            this.hitsAtFloor++;
        }
        if (this.lastWasCorrect != null && this.lastWasCorrect != isCorrect) {
            this.reversals.add(this.level);
            this.stepFactor = Math.max(MIN_STEP_FACTOR, Math.sqrt(this.stepFactor));
        }
        this.lastWasCorrect = isCorrect;
        this.level = clamp(isCorrect ? this.level / this.stepFactor : this.level * this.stepFactor);
    }

    public boolean isFinished() {
        return this.reversals.size() >= this.reversalsToFinish || this.trials >= this.maxTrials
                || this.isAtCeiling() || this.isAtFloor();
    }

    public boolean isAtCeiling() {
        return this.missesAtCeiling >= MISSES_AT_CEILING_TO_FINISH;
    }

    public boolean isAtFloor() {
        return this.hitsAtFloor >= HITS_AT_FLOOR_TO_FINISH;
    }

    public double threshold() {
        if (this.isAtCeiling()) {
            return this.ceiling;
        }
        if (this.isAtFloor()) {
            return this.floor;
        }
        int skipped = this.reversals.size() > TRANSIENT_REVERSALS + 1 ? TRANSIENT_REVERSALS : 0;
        if (this.reversals.size() - skipped < 2) {
            return this.level;
        }
        double logSum = 0.0;
        for (int index = skipped; index < this.reversals.size(); index++) {
            logSum += Math.log(this.reversals.get(index));
        }
        return Math.exp(logSum / (this.reversals.size() - skipped));
    }

    private double clamp(double value) {
        return Math.max(this.floor, Math.min(this.ceiling, value));
    }
}

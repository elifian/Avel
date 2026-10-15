package dev.elifian.chaoslumen.common.runtime.uniform;

public final class LumenSmoothedFloat {
    private static final double SECONDS_PER_HALF_LIFE_UNIT = 0.1;

    private float value;
    private boolean hasSample;

    public static float decayRateForHalfLife(float halfLifeInTenthsOfSecond) {
        if (halfLifeInTenthsOfSecond <= 0.0f) {
            return Float.POSITIVE_INFINITY;
        }
        return (float) (Math.log(2.0) / (halfLifeInTenthsOfSecond * SECONDS_PER_HALF_LIFE_UNIT));
    }

    public float update(float target, float decayRate, float elapsedSeconds) {
        return update(target, decayRate, decayRate, elapsedSeconds);
    }

    public float update(float target, float risingDecayRate, float fallingDecayRate, float elapsedSeconds) {
        float decayRate = target > this.value ? risingDecayRate : fallingDecayRate;
        if (!this.hasSample || Float.isInfinite(decayRate)) {
            this.value = target;
            this.hasSample = true;
            return target;
        }
        float approachFraction = 1.0f - (float) Math.exp(-decayRate * elapsedSeconds);
        this.value += (target - this.value) * approachFraction;
        return this.value;
    }

    public void reset() {
        this.hasSample = false;
    }
}

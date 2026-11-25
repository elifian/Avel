package dev.elifian.avel.common.config;

import java.util.Locale;
import net.minecraft.util.Mth;

public record AvelColorProfile(RedGreen redGreenType, float redGreen, float blueYellow, float strength, boolean isEnabled) {
    public static final float DEFAULT_STRENGTH = 1.0f;
    public static final float MAX_STRENGTH = 2.0f;
    public static final AvelColorProfile NONE = new AvelColorProfile(RedGreen.DEUTAN, 0.0f, 0.0f, DEFAULT_STRENGTH, false);

    public AvelColorProfile {
        redGreen = Mth.clamp(redGreen, 0.0f, 1.0f);
        blueYellow = Mth.clamp(blueYellow, 0.0f, 1.0f);
        strength = Mth.clamp(strength, 0.0f, MAX_STRENGTH);
    }

    public static AvelColorProfile recommended(RedGreen redGreenType, float redGreen, float blueYellow, float strength) {
        boolean hasLoss = redGreen > 0.0f || blueYellow > 0.0f;
        return new AvelColorProfile(redGreenType, redGreen, blueYellow, strength, hasLoss);
    }

    public static AvelColorProfile fromConfig(String redGreenType, float severity, float blueYellow, float strength, boolean isEnabled) {
        boolean isLegacyTritan = Deficiency.TRITAN.configName().equals(redGreenType);
        float redGreen = redGreenType == null || isLegacyTritan ? 0.0f : severity;
        return new AvelColorProfile(RedGreen.ofConfigName(redGreenType), redGreen, isLegacyTritan ? Math.max(severity, blueYellow) : blueYellow, strength, isEnabled);
    }

    public boolean hasLoss() {
        return this.redGreen > 0.0f || this.blueYellow > 0.0f;
    }

    public boolean corrects() {
        return this.isEnabled && this.hasLoss() && this.strength > 0.0f;
    }

    public Deficiency dominant() {
        if (!this.hasLoss()) return Deficiency.NONE;
        if (this.blueYellow > this.redGreen) return Deficiency.TRITAN;
        return this.redGreenType == RedGreen.PROTAN ? Deficiency.PROTAN : Deficiency.DEUTAN;
    }

    public float dominantSeverity() {
        return Math.max(this.redGreen, this.blueYellow);
    }

    public AvelColorProfile withRedGreenType(RedGreen redGreenType) {
        return new AvelColorProfile(redGreenType, this.redGreen, this.blueYellow, this.strength, this.isEnabled);
    }

    public AvelColorProfile withRedGreen(float redGreen) {
        return new AvelColorProfile(this.redGreenType, redGreen, this.blueYellow, this.strength, this.isEnabled);
    }

    public AvelColorProfile withBlueYellow(float blueYellow) {
        return new AvelColorProfile(this.redGreenType, this.redGreen, blueYellow, this.strength, this.isEnabled);
    }

    public AvelColorProfile withStrength(float strength) {
        return new AvelColorProfile(this.redGreenType, this.redGreen, this.blueYellow, strength, this.isEnabled);
    }

    public AvelColorProfile withEnabled(boolean isEnabled) {
        return new AvelColorProfile(this.redGreenType, this.redGreen, this.blueYellow, this.strength, isEnabled);
    }

    public enum RedGreen {
        PROTAN,
        DEUTAN;

        public String configName() {
            return this.name().toLowerCase(Locale.ROOT);
        }

        public RedGreen other() {
            return this == PROTAN ? DEUTAN : PROTAN;
        }

        public static RedGreen ofConfigName(String name) {
            return PROTAN.configName().equals(name) ? PROTAN : DEUTAN;
        }
    }

    public enum Deficiency {
        NONE,
        PROTAN,
        DEUTAN,
        TRITAN;

        public String configName() {
            return this.name().toLowerCase(Locale.ROOT);
        }
    }
}

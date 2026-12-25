package dev.elifian.avel.common.runtime.feature.colorblindness;

import dev.elifian.avel.common.config.AvelColorProfile;
import net.minecraft.util.Mth;

public record AvelColorDiagnosis(AvelColorProfile.RedGreen redGreenType, float redGreen, float blueYellow, float lSeverity, float mSeverity, float sSeverity) {
    public static final double NORMAL_L_THRESHOLD = 0.02;
    public static final double NORMAL_M_THRESHOLD = 0.02;
    public static final double NORMAL_S_THRESHOLD = 0.05;

    private static final float RED_GREEN_MIN_SEVERITY = 0.3f;
    private static final float CLEAR_RED_GREEN_SEVERITY = 0.6f;
    private static final float BLUE_YELLOW_MIN_SEVERITY = 0.4f;
    private static final float CLEAR_CONE_ASYMMETRY = 0.3f;
    private static final int MIN_EXPRESS_VOTES = 3;
    private static final float BORDERLINE_SEVERITY = 0.12f;
    private static final float BORDERLINE_TYPE_SCORE = 0.25f;

    public static AvelColorDiagnosis of(Measurement l, Measurement m, Measurement s, ExpressVotes votes) {
        float lSeverity = l.severity(NORMAL_L_THRESHOLD);
        float mSeverity = m.severity(NORMAL_M_THRESHOLD);
        float sSeverity = s.severity(NORMAL_S_THRESHOLD);
        float coneRedGreen = Math.max(lSeverity, mSeverity);
        float blueYellow = sSeverity >= BLUE_YELLOW_MIN_SEVERITY ? sSeverity : 0.0f;
        float protanScore = protanScore(lSeverity, mSeverity, votes);
        AvelColorProfile.RedGreen type = protanScore > 0.0f ? AvelColorProfile.RedGreen.PROTAN : AvelColorProfile.RedGreen.DEUTAN;
        boolean isRedGreenVetoed = coneRedGreen < CLEAR_RED_GREEN_SEVERITY && votes.seesOriginalAsOdd();
        float redGreen = coneRedGreen < RED_GREEN_MIN_SEVERITY || isRedGreenVetoed ? 0.0f : coneRedGreen;
        return new AvelColorDiagnosis(type, redGreen, blueYellow, lSeverity, mSeverity, sSeverity);
    }

    public boolean hasLoss() {
        return this.redGreen > 0.0f || this.blueYellow > 0.0f;
    }

    public AvelColorProfile profile() {
        return AvelColorProfile.recommended(this.redGreenType, this.redGreen, this.blueYellow, AvelColorProfile.DEFAULT_STRENGTH);
    }

    public boolean isRedGreenBorderline() {
        return Math.abs(Math.max(this.lSeverity, this.mSeverity) - RED_GREEN_MIN_SEVERITY) < BORDERLINE_SEVERITY;
    }

    public boolean isBlueYellowBorderline() {
        return Math.abs(this.sSeverity - BLUE_YELLOW_MIN_SEVERITY) < BORDERLINE_SEVERITY;
    }

    public boolean isExpressBorderline(ExpressVotes votes) {
        float coneRedGreen = Math.max(this.lSeverity, this.mSeverity);
        int simulationVotes = votes.pickedDeutanSimulation() + votes.pickedProtanSimulation();
        boolean isVetoUnclear = coneRedGreen >= RED_GREEN_MIN_SEVERITY && coneRedGreen < CLEAR_RED_GREEN_SEVERITY && Math.abs(votes.pickedOriginal() - simulationVotes) <= 1;
        boolean isTypeUnclear = this.redGreen > 0.0f && Math.abs(protanScore(this.lSeverity, this.mSeverity, votes)) < BORDERLINE_TYPE_SCORE;
        return isVetoUnclear || isTypeUnclear;
    }

    private static float protanScore(float lSeverity, float mSeverity, ExpressVotes votes) {
        float coneVote = Mth.clamp((lSeverity - mSeverity) / CLEAR_CONE_ASYMMETRY, -1.0f, 1.0f);
        return coneVote + votes.protanVote();
    }

    public record Measurement(double threshold, double ceiling) {
        float severity(double normalThreshold) {
            if (this.ceiling <= normalThreshold || this.threshold <= normalThreshold) return 0.0f;
            double severity = Math.log(this.threshold / normalThreshold) / Math.log(this.ceiling / normalThreshold);
            return (float) Math.min(1.0, severity);
        }
    }

    public record ExpressVotes(int pickedDeutanSimulation, int pickedProtanSimulation, int pickedOriginal) {
        public static final ExpressVotes NONE = new ExpressVotes(0, 0, 0);

        float protanVote() {
            int redGreenVotes = this.pickedDeutanSimulation + this.pickedProtanSimulation;
            if (redGreenVotes < MIN_EXPRESS_VOTES) return 0.0f;
            return (float) (this.pickedDeutanSimulation - this.pickedProtanSimulation) / redGreenVotes;
        }

        boolean seesOriginalAsOdd() {
            return this.pickedOriginal >= MIN_EXPRESS_VOTES && this.pickedOriginal > this.pickedDeutanSimulation + this.pickedProtanSimulation;
        }
    }
}

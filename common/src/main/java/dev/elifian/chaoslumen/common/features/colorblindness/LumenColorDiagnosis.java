package dev.elifian.chaoslumen.common.features.colorblindness;

public record LumenColorDiagnosis(LumenColorProfile.Deficiency deficiency, float severity, float lSeverity,
        float mSeverity, float sSeverity) {
    public static final double NORMAL_L_THRESHOLD = 0.02;
    public static final double NORMAL_M_THRESHOLD = 0.02;
    public static final double NORMAL_S_THRESHOLD = 0.05;

    private static final float RED_GREEN_MIN_SEVERITY = 0.3f;
    private static final float CLEAR_RED_GREEN_SEVERITY = 0.6f;
    private static final float TRITAN_MIN_SEVERITY = 0.4f;
    private static final float TRITAN_MARGIN = 0.2f;
    private static final float CLEAR_CONE_ASYMMETRY = 0.3f;
    private static final int MIN_EXPRESS_VOTES = 3;
    private static final float BORDERLINE_SEVERITY = 0.12f;
    private static final float BORDERLINE_TYPE_SCORE = 0.25f;

    public static LumenColorDiagnosis of(Measurement l, Measurement m, Measurement s, ExpressVotes votes) {
        float lSeverity = l.severity(NORMAL_L_THRESHOLD);
        float mSeverity = m.severity(NORMAL_M_THRESHOLD);
        float sSeverity = s.severity(NORMAL_S_THRESHOLD);
        float redGreen = Math.max(lSeverity, mSeverity);
        if (sSeverity >= TRITAN_MIN_SEVERITY && sSeverity >= redGreen + TRITAN_MARGIN) {
            return new LumenColorDiagnosis(LumenColorProfile.Deficiency.TRITAN, sSeverity, lSeverity, mSeverity,
                    sSeverity);
        }
        if (redGreen < RED_GREEN_MIN_SEVERITY || redGreen < CLEAR_RED_GREEN_SEVERITY && votes.seesOriginalAsOdd()) {
            return new LumenColorDiagnosis(LumenColorProfile.Deficiency.NONE, 0.0f, lSeverity, mSeverity, sSeverity);
        }
        float protanScore = protanScore(lSeverity, mSeverity, votes);
        LumenColorProfile.Deficiency deficiency = protanScore > 0.0f ? LumenColorProfile.Deficiency.PROTAN
                : LumenColorProfile.Deficiency.DEUTAN;
        return new LumenColorDiagnosis(deficiency, redGreen, lSeverity, mSeverity, sSeverity);
    }

    public boolean isRedGreenBorderline() {
        return Math.abs(Math.max(this.lSeverity, this.mSeverity) - RED_GREEN_MIN_SEVERITY) < BORDERLINE_SEVERITY;
    }

    public boolean isTritanBorderline() {
        float redGreen = Math.max(this.lSeverity, this.mSeverity);
        return Math.abs(this.sSeverity - TRITAN_MIN_SEVERITY) < BORDERLINE_SEVERITY
                && this.sSeverity > redGreen + TRITAN_MARGIN - BORDERLINE_SEVERITY;
    }

    public boolean isExpressBorderline(ExpressVotes votes) {
        float redGreen = Math.max(this.lSeverity, this.mSeverity);
        int simulationVotes = votes.pickedDeutanSimulation() + votes.pickedProtanSimulation();
        boolean isVetoUnclear = redGreen >= RED_GREEN_MIN_SEVERITY && redGreen < CLEAR_RED_GREEN_SEVERITY
                && Math.abs(votes.pickedOriginal() - simulationVotes) <= 1;
        boolean isRedGreen = this.deficiency == LumenColorProfile.Deficiency.PROTAN
                || this.deficiency == LumenColorProfile.Deficiency.DEUTAN;
        boolean isTypeUnclear = isRedGreen
                && Math.abs(protanScore(this.lSeverity, this.mSeverity, votes)) < BORDERLINE_TYPE_SCORE;
        return isVetoUnclear || isTypeUnclear;
    }

    private static float protanScore(float lSeverity, float mSeverity, ExpressVotes votes) {
        float coneVote = Math.max(-1.0f, Math.min(1.0f, (lSeverity - mSeverity) / CLEAR_CONE_ASYMMETRY));
        return coneVote + votes.protanVote();
    }

    public record Measurement(double threshold, double ceiling) {
        float severity(double normalThreshold) {
            if (this.ceiling <= normalThreshold || this.threshold <= normalThreshold) {
                return 0.0f;
            }
            double severity = Math.log(this.threshold / normalThreshold) / Math.log(this.ceiling / normalThreshold);
            return (float) Math.min(1.0, severity);
        }
    }

    public record ExpressVotes(int pickedDeutanSimulation, int pickedProtanSimulation, int pickedOriginal) {
        public static final ExpressVotes NONE = new ExpressVotes(0, 0, 0);

        float protanVote() {
            int redGreenVotes = this.pickedDeutanSimulation + this.pickedProtanSimulation;
            if (redGreenVotes < MIN_EXPRESS_VOTES) {
                return 0.0f;
            }
            return (float) (this.pickedDeutanSimulation - this.pickedProtanSimulation) / redGreenVotes;
        }

        boolean seesOriginalAsOdd() {
            return this.pickedOriginal >= MIN_EXPRESS_VOTES
                    && this.pickedOriginal > this.pickedDeutanSimulation + this.pickedProtanSimulation;
        }
    }
}

package dev.elifian.avel.common.pack.program;

public record AvelProgramId(AvelProgramKind kind, int index, String addonName) {
    public static final int MAX_INDEX = 99;
    private static final int MAX_INDEX_DIGITS = 2;
    private static final int UNNUMBERED = 0;

    public AvelProgramId {
        boolean isIndexInRange = index >= UNNUMBERED && index <= MAX_INDEX;
        if (!isIndexInRange || index != UNNUMBERED && !kind.group().isNumbered()) {
            throw new IllegalArgumentException("Invalid program index " + index + " for " + kind);
        }
    }

    public AvelProgramId(AvelProgramKind kind, int index) {
        this(kind, index, null);
    }

    public static AvelProgramId of(AvelProgramKind kind) {
        return new AvelProgramId(kind, UNNUMBERED);
    }

    public static AvelProgramId addon(String name) {
        AvelProgramKind base = AvelAddonPrograms.baseKind(name);
        return base == null ? null : new AvelProgramId(base, UNNUMBERED, name);
    }

    public static AvelProgramId parse(String fileStem) {
        AvelProgramId addon = addon(fileStem);
        if (addon != null) {
            return addon;
        }
        int indexStart = trailingDigitsStart(fileStem);
        AvelProgramKind kind = AvelProgramKind.byFileName(fileStem.substring(0, indexStart));
        if (kind == null) {
            return null;
        }
        if (indexStart == fileStem.length()) {
            return of(kind);
        }
        String indexDigits = fileStem.substring(indexStart);
        if (!kind.group().isNumbered() || !isPassIndex(indexDigits)) {
            return null;
        }
        return new AvelProgramId(kind, Integer.parseInt(indexDigits));
    }

    public String fileStem() {
        if (this.addonName != null) {
            return this.addonName;
        }
        return this.index == UNNUMBERED ? this.kind.fileName() : this.kind.fileName() + this.index;
    }

    @Override
    public String toString() {
        return fileStem();
    }

    private static int trailingDigitsStart(String text) {
        int start = text.length();
        while (start > 0 && Character.isDigit(text.charAt(start - 1))) {
            start--;
        }
        return start;
    }

    private static boolean isPassIndex(String digits) {
        boolean hasLeadingZero = digits.charAt(0) == '0';
        return digits.length() <= MAX_INDEX_DIGITS && !hasLeadingZero;
    }
}

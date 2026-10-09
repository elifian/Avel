package dev.elifian.chaoslumen.common.pack.program;

public record LumenProgramId(LumenProgramKind kind, int index, String addonName) {
    public static final int MAX_INDEX = 99;
    private static final int MAX_INDEX_DIGITS = 2;
    private static final int UNNUMBERED = 0;

    public LumenProgramId {
        boolean isIndexInRange = index >= UNNUMBERED && index <= MAX_INDEX;
        if (!isIndexInRange || index != UNNUMBERED && !kind.group().isNumbered()) {
            throw new IllegalArgumentException("Invalid program index " + index + " for " + kind);
        }
    }

    public LumenProgramId(LumenProgramKind kind, int index) {
        this(kind, index, null);
    }

    public static LumenProgramId of(LumenProgramKind kind) {
        return new LumenProgramId(kind, UNNUMBERED);
    }

    public static LumenProgramId addon(String name) {
        LumenProgramKind base = LumenAddonPrograms.baseKind(name);
        return base == null ? null : new LumenProgramId(base, UNNUMBERED, name);
    }

    public static LumenProgramId parse(String fileStem) {
        LumenProgramId addon = addon(fileStem);
        if (addon != null) {
            return addon;
        }
        int indexStart = trailingDigitsStart(fileStem);
        LumenProgramKind kind = LumenProgramKind.byFileName(fileStem.substring(0, indexStart));
        if (kind == null) {
            return null;
        }
        if (indexStart == fileStem.length()) {
            return of(kind);
        }
        String indexDigits = fileStem.substring(indexStart);
        if (!kind.group().isNumbered() || !isIrisPassIndex(indexDigits)) {
            return null;
        }
        return new LumenProgramId(kind, Integer.parseInt(indexDigits));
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

    private static boolean isIrisPassIndex(String digits) {
        boolean hasLeadingZero = digits.charAt(0) == '0';
        return digits.length() <= MAX_INDEX_DIGITS && !hasLeadingZero;
    }
}

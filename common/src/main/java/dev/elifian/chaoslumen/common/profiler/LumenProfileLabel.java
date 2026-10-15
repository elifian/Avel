package dev.elifian.chaoslumen.common.profiler;

import java.util.Locale;

public record LumenProfileLabel(String translationKey, String englishTemplate, String argument, String technicalId,
        String scopeId, String helpTranslationKey, String englishHelp) {
    private static final String TECHNICAL_ID_FORMAT = "%s [%s]";

    public String englishText() {
        String readable = readable(this.englishTemplate);
        return this.technicalId == null ? readable
                : String.format(Locale.ROOT, TECHNICAL_ID_FORMAT, readable, this.technicalId);
    }

    public String readable(String template) {
        return this.argument == null ? template : String.format(Locale.ROOT, template, this.argument);
    }
}

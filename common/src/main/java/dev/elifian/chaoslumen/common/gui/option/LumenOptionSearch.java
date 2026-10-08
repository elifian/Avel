package dev.elifian.chaoslumen.common.gui.option;

import dev.elifian.chaoslumen.common.gui.lang.LumenPackLang;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class LumenOptionSearch {
    private static final String WHITESPACE_RUN = "\\s+";
    private static final char PART_SEPARATOR_UNMATCHABLE_BY_WORDS = '\n';
    private static final char FORMATTING_CODE_MARKER = '§';

    private LumenOptionSearch() {
    }

    public static List<String> splitIntoWords(String query) {
        List<String> words = new ArrayList<>();
        for (String word : toPlainLowerCase(query).split(WHITESPACE_RUN)) {
            if (!word.isEmpty()) {
                words.add(word);
            }
        }
        return words;
    }

    public static boolean containsAllWords(String searchText, List<String> words) {
        for (String word : words) {
            if (!searchText.contains(word)) {
                return false;
            }
        }
        return true;
    }

    public static String buildSearchText(LumenPackLang lang, LumenOptionSet.LumenOption option) {
        String name = option.name();
        StringBuilder searchText = new StringBuilder(name);
        appendClientAndEnglishText(searchText, lang, LumenOptionsState.optionKey(name));
        appendClientAndEnglishText(searchText, lang, LumenOptionsState.commentKey(LumenOptionsState.optionKey(name)));
        for (String value : option.allowed()) {
            appendPart(searchText, value);
            appendClientAndEnglishText(searchText, lang, LumenOptionsState.valueKey(name, value));
        }
        return toPlainLowerCase(searchText.toString());
    }

    private static void appendClientAndEnglishText(StringBuilder searchText, LumenPackLang lang, String key) {
        String translated = lang.text(key);
        if (translated != null) {
            appendPart(searchText, translated);
        }
        String english = lang.english(key);
        if (english != null && !english.equals(translated)) {
            appendPart(searchText, english);
        }
    }

    private static void appendPart(StringBuilder searchText, String part) {
        searchText.append(PART_SEPARATOR_UNMATCHABLE_BY_WORDS).append(part);
    }

    static String toPlainLowerCase(String text) {
        String lowerCase = text.toLowerCase(Locale.ROOT);
        if (lowerCase.indexOf(FORMATTING_CODE_MARKER) < 0) {
            return lowerCase;
        }
        return stripFormattingCodes(lowerCase);
    }

    private static String stripFormattingCodes(String text) {
        StringBuilder plain = new StringBuilder(text.length());
        boolean isFormattingCodeNext = false;
        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            if (isFormattingCodeNext) {
                isFormattingCodeNext = false;
            } else if (character == FORMATTING_CODE_MARKER) {
                isFormattingCodeNext = true;
            } else {
                plain.append(character);
            }
        }
        return plain.toString();
    }
}

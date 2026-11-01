package dev.elifian.avel.common.pack.compat;

import java.util.regex.Pattern;

public record AvelSourcePatch(String files, Pattern filePattern, Pattern find, String replacement) {
    public boolean appliesTo(String path) {
        return this.filePattern.matcher(path).matches();
    }

    static Pattern glob(String glob) {
        StringBuilder regex = new StringBuilder();
        int braceDepth = 0;
        for (int i = 0; i < glob.length(); i++) {
            char c = glob.charAt(i);
            switch (c) {
                case '*' -> {
                    if (!glob.startsWith("**", i)) {
                        regex.append("[^/]*");
                    } else if (glob.startsWith("**/", i)) {
                        regex.append("(?:.*/)?");
                        i += 2;
                    } else {
                        regex.append(".*");
                        i++;
                    }
                }
                case '?' -> regex.append("[^/]");
                case '{' -> {
                    regex.append("(?:");
                    braceDepth++;
                }
                case '}' -> {
                    if (braceDepth == 0) throw new IllegalArgumentException("unbalanced '}' in file pattern '" + glob + "'");
                    regex.append(')');
                    braceDepth--;
                }
                case ',' -> regex.append(braceDepth > 0 ? "|" : ",");
                default -> regex.append(Pattern.quote(String.valueOf(c)));
            }
        }
        if (braceDepth != 0) throw new IllegalArgumentException("unbalanced '{' in file pattern '" + glob + "'");
        return Pattern.compile(regex.toString());
    }
}

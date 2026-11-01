package dev.elifian.avel.common.avsl.compile;

import dev.elifian.avel.common.avsl.parse.AvslModule;
import dev.elifian.avel.common.avsl.parse.AvslTokens;
import dev.elifian.avel.common.avsl.parse.AvslTokens.Token;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class AvslMacros {
    private static final Pattern DEFINE = Pattern.compile("^\\s*#\\s*define\\s+(\\w+)(\\([^)]*\\))?(.*)$", Pattern.MULTILINE);

    private final Map<String, List<List<Token>>> bodies = new HashMap<>();
    private final Set<String> testedDimensions = new LinkedHashSet<>();

    AvslMacros(AvslModule module) {
        for (String directive : module.directives) {
            Matcher define = DEFINE.matcher(directive);
            while (define.find()) {
                this.bodies.computeIfAbsent(define.group(1), name -> new ArrayList<>()).add(AvslTokens.tokenize(define.group(3)));
            }
            for (Token token : AvslTokens.tokenize(directive.replace('#', ' '))) {
                if (token.isIdentifier() && isDimension(module, token.text())) this.testedDimensions.add(token.text());
            }
        }
    }

    List<List<Token>> bodies(String name) {
        return this.bodies.getOrDefault(name, List.of());
    }

    Set<String> testedDimensions() {
        return this.testedDimensions;
    }

    private static boolean isDimension(AvslModule module, String name) {
        for (AvslModule.Dimension dimension : module.dimensions) {
            if (dimension.name().equals(name)) return true;
        }
        return false;
    }
}

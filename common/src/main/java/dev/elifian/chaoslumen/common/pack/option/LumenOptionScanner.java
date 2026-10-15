package dev.elifian.chaoslumen.common.pack.option;

import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenTextCursor;
import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenTextLines;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet.Kind;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet.LumenOption;
import dev.elifian.chaoslumen.common.pack.source.LumenPackSource;
import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class LumenOptionScanner {
    private static final char DIRECTIVE_MARKER = '#';
    private static final Set<String> MACRO_TESTING_DIRECTIVES = Set.of("ifdef", "ifndef");
    private static final Set<String> CONDITION_DIRECTIVES = Set.of("if", "elif");
    private static final String DEFINED_OPERATOR = "defined";
    private static final char OPERAND_PARENTHESIS = '(';
    private static final int NOT_FOUND = -1;
    private static final String NO_SOURCE_PATH = null;

    private LumenOptionScanner() {
    }

    public static Map<String, LumenOption> scan(LumenPackSource source, List<String> files) throws IOException {
        Map<String, LumenOption> options = new LinkedHashMap<>();
        Set<String> testedMacros = new HashSet<>();
        for (String file : files) {
            String text = source.read(file);
            if (text != null) {
                scanFile(text, file, options, testedMacros);
            }
        }
        options.values().removeIf(option -> isUntestedToggle(option, testedMacros));
        return Collections.unmodifiableMap(options);
    }

    public static String apply(String line, Map<String, LumenOption> options, Map<String, String> values) {
        if (values.isEmpty() || !LumenOptionDeclarationParser.mayDeclareOption(line)) {
            return line;
        }
        LumenOptionDeclaration declaration = LumenOptionDeclarationParser.parse(line, NO_SOURCE_PATH);
        if (declaration == null) {
            return line;
        }
        LumenOption declared = declaration.option();
        String value = values.get(declared.name());
        if (value == null || !isKnownOption(declared, options)) {
            return line;
        }
        if (declared.kind() == Kind.TOGGLE) {
            return applyToggle(line, declaration, LumenOptionDeclarationParser.TRUE_LITERAL.equals(value));
        }
        return applyValue(line, declaration, value);
    }

    private static void scanFile(String text, String file, Map<String, LumenOption> options,
            Set<String> testedMacros) {
        for (String line : LumenTextLines.split(text)) {
            LumenOptionDeclaration declaration = LumenOptionDeclarationParser.parse(line, file);
            if (declaration != null) {
                options.putIfAbsent(declaration.option().name(), declaration.option());
            } else {
                collectTestedMacros(line, testedMacros);
            }
        }
    }

    private static void collectTestedMacros(String text, Set<String> testedMacros) {
        LumenTextCursor line = new LumenTextCursor(text);
        line.skipSpaces();
        if (!line.consume(DIRECTIVE_MARKER)) {
            return;
        }
        line.skipSpaces();
        String directive = line.readIdentifier();
        if (MACRO_TESTING_DIRECTIVES.contains(directive)) {
            collectTestedMacro(line, testedMacros);
        } else if (CONDITION_DIRECTIVES.contains(directive)) {
            collectDefinedOperands(line, testedMacros);
        }
    }

    private static void collectTestedMacro(LumenTextCursor line, Set<String> testedMacros) {
        line.skipSpaces();
        String name = line.readIdentifier();
        if (!name.isEmpty()) {
            testedMacros.add(name);
        }
    }

    private static void collectDefinedOperands(LumenTextCursor line, Set<String> testedMacros) {
        String text = line.text();
        int operatorStart = text.indexOf(DEFINED_OPERATOR, line.position());
        while (operatorStart != NOT_FOUND) {
            int operatorEnd = operatorStart + DEFINED_OPERATOR.length();
            if (isStandaloneWord(text, operatorStart, operatorEnd)) {
                line.moveTo(operatorEnd);
                collectDefinedOperand(line, testedMacros);
            }
            operatorStart = text.indexOf(DEFINED_OPERATOR, operatorEnd);
        }
    }

    private static boolean isStandaloneWord(String text, int start, int end) {
        boolean isPrecededByIdentifier = start > 0 && LumenTextLines.isIdentifierPart(text.charAt(start - 1));
        boolean isFollowedByIdentifier = end < text.length() && LumenTextLines.isIdentifierPart(text.charAt(end));
        return !isPrecededByIdentifier && !isFollowedByIdentifier;
    }

    private static void collectDefinedOperand(LumenTextCursor line, Set<String> testedMacros) {
        line.skipSpaces();
        if (line.consume(OPERAND_PARENTHESIS)) {
            line.skipSpaces();
        }
        collectTestedMacro(line, testedMacros);
    }

    private static boolean isUntestedToggle(LumenOption option, Set<String> testedMacros) {
        return option.kind() == Kind.TOGGLE && !testedMacros.contains(option.name());
    }

    private static boolean isKnownOption(LumenOption declared, Map<String, LumenOption> options) {
        LumenOption known = options.get(declared.name());
        return known != null && known.kind() == declared.kind();
    }

    private static String applyToggle(String line, LumenOptionDeclaration declaration, boolean shouldBeDefined) {
        boolean isDefined = !declaration.isCommentedOut();
        if (shouldBeDefined == isDefined) {
            return line;
        }
        int declarationStart = declaration.declarationStart();
        if (shouldBeDefined) {
            return uncommentDeclaration(line, declarationStart);
        }
        return commentOutDeclaration(line, declarationStart);
    }

    private static String uncommentDeclaration(String line, int declarationStart) {
        int commentEnd = declarationStart + LumenOptionDeclarationParser.COMMENT_MARKER.length();
        int directiveStart = LumenTextLines.skipSpaces(line, commentEnd);
        return line.substring(0, declarationStart) + line.substring(directiveStart);
    }

    private static String commentOutDeclaration(String line, int declarationStart) {
        return line.substring(0, declarationStart) + LumenOptionDeclarationParser.COMMENT_MARKER
                + line.substring(declarationStart);
    }

    private static String applyValue(String line, LumenOptionDeclaration declaration, String value) {
        if (value.equals(declaration.option().defaultValue())) {
            return line;
        }
        return line.substring(0, declaration.valueStart()) + value + line.substring(declaration.valueEnd());
    }
}

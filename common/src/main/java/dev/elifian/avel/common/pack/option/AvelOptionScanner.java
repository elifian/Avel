package dev.elifian.avel.common.pack.option;

import dev.elifian.avel.common.pack.load.preprocess.AvelTextCursor;
import dev.elifian.avel.common.pack.load.preprocess.AvelTextLines;
import dev.elifian.avel.common.pack.option.AvelOptionSet.AvelOption;
import dev.elifian.avel.common.pack.option.AvelOptionSet.Kind;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AvelOptionScanner {
    private static final char DIRECTIVE_MARKER = '#';
    private static final Set<String> MACRO_TESTING_DIRECTIVES = Set.of("ifdef", "ifndef");
    private static final Set<String> CONDITION_DIRECTIVES = Set.of("if", "elif");
    private static final String DEFINED_OPERATOR = "defined";
    private static final char OPERAND_PARENTHESIS = '(';
    private static final int NOT_FOUND = -1;
    private static final String NO_SOURCE_PATH = null;

    private AvelOptionScanner() {
    }

    public static Map<String, AvelOption> scan(AvelPackSource source, List<String> files) throws IOException {
        Map<String, AvelOption> options = new LinkedHashMap<>();
        Set<String> testedMacros = new HashSet<>();
        for (String file : files) {
            String text = source.read(file);
            if (text != null) scanFile(text, file, options, testedMacros);
        }
        options.values().removeIf(option -> isUntestedToggle(option, testedMacros));
        return Collections.unmodifiableMap(options);
    }

    public static String apply(String line, Map<String, AvelOption> options, Map<String, String> values) {
        if (values.isEmpty() || !AvelOptionDeclarationParser.mayDeclareOption(line)) return line;
        AvelOptionDeclaration declaration = AvelOptionDeclarationParser.parse(line, NO_SOURCE_PATH);
        if (declaration == null) return line;
        AvelOption declared = declaration.option();
        String value = values.get(declared.name());
        if (value == null || !isKnownOption(declared, options)) return line;
        if (declared.kind() == Kind.TOGGLE) {
            return applyToggle(line, declaration, AvelOptionDeclarationParser.TRUE_LITERAL.equals(value));
        }
        return applyValue(line, declaration, value);
    }

    public static String changedMacroOption(String before, String after) {
        AvelOptionDeclaration previous = AvelOptionDeclarationParser.parse(before, NO_SOURCE_PATH);
        AvelOptionDeclaration current = AvelOptionDeclarationParser.parse(after, NO_SOURCE_PATH);
        if (previous == null || current == null) return null;
        AvelOption previousOption = previous.option();
        AvelOption currentOption = current.option();
        boolean isMacro = previousOption.kind() != Kind.CONSTANT;
        boolean isSameOption = previousOption.name().equals(currentOption.name()) && previousOption.kind() == currentOption.kind();
        return isMacro && isSameOption ? previousOption.name() : null;
    }

    private static void scanFile(String text, String file, Map<String, AvelOption> options, Set<String> testedMacros) {
        for (String line : AvelTextLines.split(text)) {
            AvelOptionDeclaration declaration = AvelOptionDeclarationParser.parse(line, file);
            if (declaration != null) options.putIfAbsent(declaration.option().name(), declaration.option());
            else collectTestedMacros(line, testedMacros);
        }
    }

    private static void collectTestedMacros(String text, Set<String> testedMacros) {
        AvelTextCursor line = new AvelTextCursor(text);
        line.skipSpaces();
        if (!line.consume(DIRECTIVE_MARKER)) {
            return;
        }
        line.skipSpaces();
        String directive = line.readResourceLocation();
        if (MACRO_TESTING_DIRECTIVES.contains(directive)) collectTestedMacro(line, testedMacros);
        else if (CONDITION_DIRECTIVES.contains(directive)) collectDefinedOperands(line, testedMacros);
    }

    private static void collectTestedMacro(AvelTextCursor line, Set<String> testedMacros) {
        line.skipSpaces();
        String name = line.readResourceLocation();
        if (!name.isEmpty()) testedMacros.add(name);
    }

    private static void collectDefinedOperands(AvelTextCursor line, Set<String> testedMacros) {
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
        boolean isPrecededByIdentifier = start > 0 && AvelTextLines.isIdentifierPart(text.charAt(start - 1));
        boolean isFollowedByIdentifier = end < text.length() && AvelTextLines.isIdentifierPart(text.charAt(end));
        return !isPrecededByIdentifier && !isFollowedByIdentifier;
    }

    private static void collectDefinedOperand(AvelTextCursor line, Set<String> testedMacros) {
        line.skipSpaces();
        if (line.consume(OPERAND_PARENTHESIS)) line.skipSpaces();
        collectTestedMacro(line, testedMacros);
    }

    private static boolean isUntestedToggle(AvelOption option, Set<String> testedMacros) {
        return option.kind() == Kind.TOGGLE && !testedMacros.contains(option.name());
    }

    private static boolean isKnownOption(AvelOption declared, Map<String, AvelOption> options) {
        AvelOption known = options.get(declared.name());
        return known != null && known.kind() == declared.kind();
    }

    private static String applyToggle(String line, AvelOptionDeclaration declaration, boolean shouldBeDefined) {
        boolean isDefined = !declaration.isCommentedOut();
        if (shouldBeDefined == isDefined) return line;
        int declarationStart = declaration.declarationStart();
        if (shouldBeDefined) return uncommentDeclaration(line, declarationStart);
        return commentOutDeclaration(line, declarationStart);
    }

    private static String uncommentDeclaration(String line, int declarationStart) {
        int commentEnd = declarationStart + AvelOptionDeclarationParser.COMMENT_MARKER.length();
        int directiveStart = AvelTextLines.skipSpaces(line, commentEnd);
        return line.substring(0, declarationStart) + line.substring(directiveStart);
    }

    private static String commentOutDeclaration(String line, int declarationStart) {
        return line.substring(0, declarationStart) + AvelOptionDeclarationParser.COMMENT_MARKER + line.substring(declarationStart);
    }

    private static String applyValue(String line, AvelOptionDeclaration declaration, String value) {
        if (value.equals(declaration.option().defaultValue())) return line;
        return line.substring(0, declaration.valueStart()) + value + line.substring(declaration.valueEnd());
    }
}

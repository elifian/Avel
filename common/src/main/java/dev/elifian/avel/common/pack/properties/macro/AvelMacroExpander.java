package dev.elifian.avel.common.pack.properties.macro;

import dev.elifian.avel.common.pack.properties.macro.AvelMacroTable.Token;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class AvelMacroExpander {
    private static final String OPEN_PARENTHESIS = "(";
    private static final String CLOSE_PARENTHESIS = ")";
    private static final String ARGUMENT_SEPARATOR = ",";
    private static final String TOKEN_PASTE = "##";
    private static final int NO_CLOSING_PARENTHESIS = -1;
    private static final int TYPICAL_HIDE_SET_CAPACITY = 4;
    private static final int MAX_EXPANSION_WORK = 100_000;

    private final AvelMacroDefinitions definitions;
    private final AvelMacroProblems problems;
    private int remainingWork;

    AvelMacroExpander(AvelMacroDefinitions definitions, AvelMacroProblems problems) {
        this.definitions = definitions;
        this.problems = problems;
    }

    List<Token> expand(List<Token> tokens) {
        this.remainingWork = MAX_EXPANSION_WORK;
        return expandWithinBudget(tokens);
    }

    private List<Token> expandWithinBudget(List<Token> tokens) {
        ArrayDeque<Token> pending = new ArrayDeque<>(tokens);
        List<Token> expanded = new ArrayList<>(tokens.size());
        while (!pending.isEmpty()) {
            if (--this.remainingWork < 0) {
                reportWorkExceeded();
                expanded.addAll(pending);
                break;
            }
            Token token = pending.pollFirst();
            AvelMacroDefinition definition = expandableDefinition(token);
            boolean wasReplaced = definition != null && replaceInvocation(token, definition, pending);
            if (!wasReplaced) expanded.add(token);
        }
        return expanded;
    }

    boolean endsInsideInvocation(List<Token> tokens) {
        int index = 0;
        while (index + 1 < tokens.size()) {
            if (!isFunctionLikeInvocationAt(tokens, index)) {
                index++;
                continue;
            }
            int closingIndex = closingParenthesisIndex(tokens, index + 1);
            if (closingIndex == NO_CLOSING_PARENTHESIS) {
                return true;
            }
            index = closingIndex + 1;
        }
        return false;
    }

    private AvelMacroDefinition expandableDefinition(Token token) {
        if (!token.isIdentifier() || token.isHiddenFrom(token.text)) {
            return null;
        }
        return this.definitions.find(token.text);
    }

    private boolean replaceInvocation(Token name, AvelMacroDefinition definition, ArrayDeque<Token> pending) {
        if (definition.isFunctionLike()) {
            return replaceFunctionLikeInvocation(name, definition, pending);
        }
        Set<String> hideSet = withMacro(name.hideSet, definition.name());
        prepend(pending, generatedCopies(definition.body(), hideSet));
        return true;
    }

    private boolean replaceFunctionLikeInvocation(Token name, AvelMacroDefinition definition, ArrayDeque<Token> pending) {
        if (pending.isEmpty() || !pending.peekFirst().isPunctuator(OPEN_PARENTHESIS)) {
            return false;
        }
        List<List<Token>> arguments = takeArgumentsBeforeClosingParenthesis(pending);
        if (arguments == null) {
            return false;
        }
        Token closingParenthesis = pending.pollFirst();
        if (isEmptyCallOfParameterlessMacro(arguments, definition)) {
            arguments = List.of();
        }
        if (arguments.size() != definition.parameterCount()) {
            reportArgumentCountMismatch(definition, arguments.size());
            return false;
        }
        Set<String> sharedHideSet = intersection(name.hideSet, closingParenthesis.hideSet);
        Set<String> hideSet = withMacro(sharedHideSet, definition.name());
        prepend(pending, substituteArguments(definition, arguments, hideSet));
        return true;
    }

    private static List<List<Token>> takeArgumentsBeforeClosingParenthesis(ArrayDeque<Token> pending) {
        InvocationArguments arguments = new InvocationArguments();
        int scannedCount = 0;
        for (Token token : pending) {
            scannedCount++;
            arguments.add(token);
            if (arguments.isClosed()) {
                discardFirst(pending, scannedCount - 1);
                return arguments.collected();
            }
        }
        return null;
    }

    private static boolean isEmptyCallOfParameterlessMacro(List<List<Token>> arguments, AvelMacroDefinition definition) {
        return arguments.size() == 1 && arguments.get(0).isEmpty() && definition.parameterCount() == 0;
    }

    private void reportWorkExceeded() {
        if (this.remainingWork == -1) {
            this.problems.report("macro expansion exceeds " + MAX_EXPANSION_WORK + " tokens, rest left unexpanded");
        }
    }

    private void reportArgumentCountMismatch(AvelMacroDefinition definition, int argumentCount) {
        this.problems.report("macro " + definition.name() + " expects " + definition.parameterCount() + " arguments, got " + argumentCount);
    }

    private List<Token> substituteArguments(AvelMacroDefinition definition, List<List<Token>> arguments, Set<String> hideSet) {
        List<Token> substituted = new ArrayList<>();
        List<Token> body = definition.body();
        for (int i = 0; i < body.size(); i++) {
            Token bodyToken = body.get(i);
            int parameterIndex = definition.parameterIndexOf(bodyToken);
            if (parameterIndex == AvelMacroDefinition.NOT_A_PARAMETER) {
                substituted.add(bodyToken.generatedWithHideSet(hideSet));
                continue;
            }
            List<Token> argument = arguments.get(parameterIndex);
            List<Token> replacement = isPasteOperand(body, i) ? argument : expandWithinBudget(argument);
            for (Token argumentToken : replacement) {
                substituted.add(argumentToken.generatedWithHideSet(union(argumentToken.hideSet, hideSet)));
            }
        }
        return pasteTokens(substituted);
    }

    private static boolean isPasteOperand(List<Token> body, int index) {
        boolean followsPaste = index > 0 && body.get(index - 1).isPunctuator(TOKEN_PASTE);
        boolean precedesPaste = index + 1 < body.size() && body.get(index + 1).isPunctuator(TOKEN_PASTE);
        return followsPaste || precedesPaste;
    }

    private static List<Token> pasteTokens(List<Token> tokens) {
        if (!containsPaste(tokens)) {
            return tokens;
        }
        List<Token> pasted = new ArrayList<>(tokens.size());
        int index = 0;
        while (index < tokens.size()) {
            Token token = tokens.get(index);
            boolean canPaste = token.isPunctuator(TOKEN_PASTE) && !pasted.isEmpty() && index + 1 < tokens.size();
            if (!canPaste) {
                pasted.add(token);
                index++;
                continue;
            }
            Token left = pasted.remove(pasted.size() - 1);
            Token right = tokens.get(index + 1);
            appendPasted(pasted, left, right);
            index += 2;
        }
        return pasted;
    }

    private static boolean containsPaste(List<Token> tokens) {
        for (Token token : tokens) {
            if (token.isPunctuator(TOKEN_PASTE)) {
                return true;
            }
        }
        return false;
    }

    private static void appendPasted(List<Token> pasted, Token left, Token right) {
        for (Token part : AvelMacroLexer.tokenize(left.text + right.text)) {
            pasted.add(part.generatedWithHideSet(left.hideSet));
        }
    }

    private boolean isFunctionLikeInvocationAt(List<Token> tokens, int index) {
        Token token = tokens.get(index);
        if (!token.isIdentifier() || !tokens.get(index + 1).isPunctuator(OPEN_PARENTHESIS)) {
            return false;
        }
        AvelMacroDefinition definition = this.definitions.find(token.text);
        return definition != null && definition.isFunctionLike();
    }

    private static int closingParenthesisIndex(List<Token> tokens, int openIndex) {
        int depth = 0;
        for (int index = openIndex; index < tokens.size(); index++) {
            Token token = tokens.get(index);
            if (token.isPunctuator(OPEN_PARENTHESIS)) {
                depth++;
            } else if (token.isPunctuator(CLOSE_PARENTHESIS)) {
                depth--;
                if (depth == 0) {
                    return index;
                }
            }
        }
        return NO_CLOSING_PARENTHESIS;
    }

    private static void prepend(ArrayDeque<Token> pending, List<Token> tokens) {
        for (int i = tokens.size() - 1; i >= 0; i--) {
            pending.addFirst(tokens.get(i));
        }
    }

    private static void discardFirst(ArrayDeque<Token> pending, int count) {
        for (int i = 0; i < count; i++) {
            pending.pollFirst();
        }
    }

    private static List<Token> generatedCopies(List<Token> tokens, Set<String> hideSet) {
        List<Token> copies = new ArrayList<>(tokens.size());
        for (Token token : tokens) {
            copies.add(token.generatedWithHideSet(hideSet));
        }
        return copies;
    }

    private static Set<String> withMacro(Set<String> hideSet, String macroName) {
        if (hideSet.contains(macroName)) {
            return hideSet;
        }
        Set<String> extended = hideSet.isEmpty() ? new HashSet<>(TYPICAL_HIDE_SET_CAPACITY) : new HashSet<>(hideSet);
        extended.add(macroName);
        return extended;
    }

    private static Set<String> union(Set<String> first, Set<String> second) {
        if (first.isEmpty()) {
            return second;
        }
        if (second.isEmpty()) {
            return first;
        }
        Set<String> union = new HashSet<>(first);
        union.addAll(second);
        return union;
    }

    private static Set<String> intersection(Set<String> first, Set<String> second) {
        if (first.isEmpty() || second.isEmpty()) {
            return Set.of();
        }
        Set<String> intersection = new HashSet<>(first);
        intersection.retainAll(second);
        return intersection;
    }

    private static final class InvocationArguments {
        private static final int INVOCATION_PARENTHESIS_DEPTH = 1;

        private final List<List<Token>> arguments = new ArrayList<>();
        private List<Token> currentArgument = new ArrayList<>();
        private int parenthesisDepth;
        private boolean isClosed;

        void add(Token token) {
            if (token.isPunctuator(OPEN_PARENTHESIS)) {
                openParenthesis(token);
            } else if (token.isPunctuator(CLOSE_PARENTHESIS)) {
                closeParenthesis(token);
            } else if (token.isPunctuator(ARGUMENT_SEPARATOR) && isAtInvocationDepth()) {
                startNextArgument();
            } else {
                this.currentArgument.add(token);
            }
        }

        boolean isClosed() {
            return this.isClosed;
        }

        List<List<Token>> collected() {
            return this.arguments;
        }

        private void openParenthesis(Token token) {
            this.parenthesisDepth++;
            if (!isAtInvocationDepth()) {
                this.currentArgument.add(token);
            }
        }

        private void closeParenthesis(Token token) {
            if (isAtInvocationDepth()) {
                this.arguments.add(this.currentArgument);
                this.isClosed = true;
            } else {
                this.currentArgument.add(token);
            }
            this.parenthesisDepth--;
        }

        private boolean isAtInvocationDepth() {
            return this.parenthesisDepth == INVOCATION_PARENTHESIS_DEPTH;
        }

        private void startNextArgument() {
            this.arguments.add(this.currentArgument);
            this.currentArgument = new ArrayList<>();
        }
    }
}

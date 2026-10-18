package dev.elifian.avel.common.glsl.transform.sanitize;

import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Kind;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class AvelInterfaceBlocks {
    private static final Set<String> BLOCK_QUALIFIERS = Set.of("flat", "smooth", "noperspective", "centroid", "sample", "patch", "invariant");
    private static final String PER_VERTEX = "gl_PerVertex";
    private static final int NONE = -1;

    private record Block(int first, int open, int close, int instance, int semicolon, String name, String storage, String suffix) {
    }

    private AvelInterfaceBlocks() {
    }

    public static void flatten(List<Token> tokens, String inputSuffix, String outputSuffix) {
        List<Block> blocks = findBlocks(tokens, inputSuffix, outputSuffix);
        for (Block block : blocks) {
            if (block.instance() != NONE) renameInstanceUses(tokens, block, blocks);
        }
        for (int i = blocks.size() - 1; i >= 0; i--) unwrap(tokens, blocks.get(i));
    }

    private static List<Block> findBlocks(List<Token> tokens, String inputSuffix, String outputSuffix) {
        List<Block> blocks = new ArrayList<>();
        int endOfSource = tokens.size() - 1;
        for (int i = 0; i < endOfSource; i++) {
            Token token = tokens.get(i);
            if (!token.isIdentifier("in") && !token.isIdentifier("out")) continue;
            int name = AvelGlslLexer.nextSignificant(tokens, i + 1);
            int open = AvelGlslLexer.nextSignificant(tokens, name + 1);
            boolean isInterfaceBlock = tokens.get(name).kind() == Kind.IDENTIFIER && !tokens.get(name).text().equals(PER_VERTEX) && tokens.get(open).isPunctuation("{");
            if (!isInterfaceBlock) continue;
            int close = AvelGlslLexer.matchingClose(tokens, open);
            int afterClose = AvelGlslLexer.nextSignificant(tokens, close + 1);
            int semicolon = afterClose;
            while (semicolon < endOfSource && !tokens.get(semicolon).isPunctuation(";")) semicolon++;
            int instance = tokens.get(afterClose).kind() == Kind.IDENTIFIER ? afterClose : NONE;
            String suffix = token.isIdentifier("in") ? inputSuffix : outputSuffix;
            blocks.add(new Block(statementStart(tokens, i), open, close, instance, semicolon, tokens.get(name).text(), token.text(), suffix));
            i = semicolon;
        }
        return blocks;
    }

    private static int statementStart(List<Token> tokens, int storage) {
        int start = storage;
        while (true) {
            int previous = previousSignificant(tokens, start - 1);
            if (previous < 0) return start;
            Token token = tokens.get(previous);
            if (token.kind() == Kind.IDENTIFIER && BLOCK_QUALIFIERS.contains(token.text())) {
                start = previous;
            } else if (token.isPunctuation(")")) {
                int layout = previousSignificant(tokens, matchingOpen(tokens, previous) - 1);
                if (layout < 0 || !tokens.get(layout).isIdentifier("layout")) return start;
                start = layout;
            } else {
                return start;
            }
        }
    }

    private static int previousSignificant(List<Token> tokens, int from) {
        int index = from;
        while (index >= 0 && tokens.get(index).isTrivia()) index--;
        return index;
    }

    private static int matchingOpen(List<Token> tokens, int closeIndex) {
        int depth = 0;
        for (int i = closeIndex; i >= 0; i--) {
            Token token = tokens.get(i);
            if (token.isPunctuation(")")) {
                depth++;
            } else if (token.isPunctuation("(") && --depth == 0) {
                return i;
            }
        }
        return 0;
    }

    private static void renameInstanceUses(List<Token> tokens, Block block, List<Block> blocks) {
        String instance = tokens.get(block.instance()).text();
        int endOfSource = tokens.size() - 1;
        for (int i = 0; i < endOfSource; i++) {
            if (!tokens.get(i).isIdentifier(instance) || isInsideDeclaration(blocks, i)) continue;
            int dot = AvelGlslLexer.nextSignificant(tokens, i + 1);
            if (tokens.get(dot).isPunctuation("[")) {
                dot = AvelGlslLexer.nextSignificant(tokens, AvelGlslLexer.matchingClose(tokens, dot) + 1);
            }
            int member = AvelGlslLexer.nextSignificant(tokens, dot + 1);
            if (!tokens.get(dot).isPunctuation(".") || tokens.get(member).kind() != Kind.IDENTIFIER) continue;
            tokens.set(i, new Token(Kind.IDENTIFIER, memberName(block, tokens.get(member).text())));
            AvelPreprocessorLines.blank(tokens, dot, member);
        }
    }

    private static boolean isInsideDeclaration(List<Block> blocks, int index) {
        for (Block block : blocks) {
            if (index >= block.first() && index <= block.semicolon()) return true;
        }
        return false;
    }

    private static String memberName(Block block, String member) {
        return block.name() + "_" + member + "_" + block.suffix();
    }

    private static void unwrap(List<Token> tokens, Block block) {
        List<Token> instanceArray = block.instance() == NONE ? List.of() : new ArrayList<>(tokens.subList(block.instance() + 1, block.semicolon()));
        Set<String> blockQualifiers = qualifiersIn(tokens, block.first(), block.open());
        List<int[]> members = memberStatements(tokens, block);
        AvelPreprocessorLines.blank(tokens, block.close(), block.semicolon());
        AvelPreprocessorLines.blank(tokens, block.first(), block.open());
        for (int i = members.size() - 1; i >= 0; i--) {
            int[] member = members.get(i);
            rewriteMember(tokens, block, member[0], member[1], instanceArray, blockQualifiers);
        }
    }

    private static Set<String> qualifiersIn(List<Token> tokens, int from, int to) {
        Set<String> qualifiers = new HashSet<>();
        for (int i = from; i < to; i++) {
            Token token = tokens.get(i);
            if (token.kind() == Kind.IDENTIFIER && BLOCK_QUALIFIERS.contains(token.text())) {
                qualifiers.add(token.text());
            }
        }
        return qualifiers;
    }

    private static List<int[]> memberStatements(List<Token> tokens, Block block) {
        List<int[]> members = new ArrayList<>();
        int start = AvelGlslLexer.nextSignificant(tokens, block.open() + 1);
        for (int i = start; i < block.close(); i++) {
            if (tokens.get(i).isPunctuation(";")) {
                members.add(new int[] {start, i});
                start = AvelGlslLexer.nextSignificant(tokens, i + 1);
                i = start - 1;
            }
        }
        return members;
    }

    private static void rewriteMember(List<Token> tokens, Block block, int start, int semicolon, List<Token> instanceArray, Set<String> blockQualifiers) {
        List<Integer> names = declaratorNames(tokens, start, semicolon);
        Set<String> memberQualifiers = qualifiersIn(tokens, start, names.get(0));
        for (int i = names.size() - 1; i >= 0; i--) {
            int name = names.get(i);
            tokens.addAll(name + 1, instanceArray);
            if (block.instance() != NONE) {
                tokens.set(name, new Token(Kind.IDENTIFIER, memberName(block, tokens.get(name).text())));
            }
        }
        blankLayouts(tokens, start, names.get(0));
        List<Token> prefix = new ArrayList<>();
        addWord(prefix, block.storage());
        for (String qualifier : blockQualifiers) {
            if (!memberQualifiers.contains(qualifier)) addWord(prefix, qualifier);
        }
        tokens.addAll(start, prefix);
    }

    private static void addWord(List<Token> words, String word) {
        words.add(new Token(Kind.IDENTIFIER, word));
        words.add(new Token(Kind.WHITESPACE, " "));
    }

    private static List<Integer> declaratorNames(List<Token> tokens, int start, int semicolon) {
        List<Integer> names = new ArrayList<>();
        int depth = 0;
        for (int i = start; i < semicolon; i++) {
            Token token = tokens.get(i);
            if (token.isPunctuation("(") || token.isPunctuation("[")) {
                depth++;
            } else if (token.isPunctuation(")") || token.isPunctuation("]")) {
                depth--;
            } else if (depth == 0 && token.kind() == Kind.IDENTIFIER && endsDeclarator(tokens, i, semicolon)) {
                names.add(i);
            }
        }
        return names;
    }

    private static boolean endsDeclarator(List<Token> tokens, int identifier, int semicolon) {
        int next = AvelGlslLexer.nextSignificant(tokens, identifier + 1);
        while (next < semicolon && tokens.get(next).isPunctuation("[")) {
            next = AvelGlslLexer.nextSignificant(tokens, AvelGlslLexer.matchingClose(tokens, next) + 1);
        }
        return next >= semicolon || tokens.get(next).isPunctuation(",");
    }

    private static void blankLayouts(List<Token> tokens, int from, int to) {
        for (int i = from; i < to; i++) {
            if (tokens.get(i).isIdentifier("layout")) {
                int open = AvelGlslLexer.nextSignificant(tokens, i + 1);
                int close = AvelGlslLexer.matchingClose(tokens, open);
                AvelPreprocessorLines.blank(tokens, i, close);
                i = close;
            }
        }
    }
}

package dev.elifian.chaoslumen.common.glsl.transform.rewrite;

import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer.Token;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenTokenEdits;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;

public record LumenLegacyVaryings(boolean fragmentUsesColor, boolean fragmentUsesFog,
        SortedSet<Integer> fragmentTexCoords, boolean vertexUsesFrontColor, boolean vertexUsesFog,
        SortedSet<Integer> vertexTexCoords) {

    public static LumenLegacyVaryings find(Map<LumenShaderStage, List<Token>> tokensByStage) {
        List<Token> fragment = tokensByStage.getOrDefault(LumenShaderStage.FRAGMENT, List.of());
        List<Token> vertex = tokensByStage.getOrDefault(LumenShaderStage.VERTEX, List.of());
        return new LumenLegacyVaryings(uses(fragment, "gl_Color"), uses(fragment, "gl_FogFragCoord"),
                texCoordIndices(fragment), uses(vertex, "gl_FrontColor"), uses(vertex, "gl_FogFragCoord"),
                texCoordIndices(vertex));
    }

    public boolean hasFrontColor() {
        return this.fragmentUsesColor || this.vertexUsesFrontColor;
    }

    public boolean hasFogCoordinate() {
        return this.fragmentUsesFog || this.vertexUsesFog;
    }

    public boolean isReadByFragmentStage() {
        return this.fragmentUsesColor || this.fragmentUsesFog || !this.fragmentTexCoords.isEmpty();
    }

    public Set<Integer> allTexCoords() {
        SortedSet<Integer> indices = new TreeSet<>(this.vertexTexCoords);
        indices.addAll(this.fragmentTexCoords);
        return indices;
    }

    private static boolean uses(List<Token> tokens, String identifier) {
        for (Token token : tokens) {
            if (token.isIdentifier(identifier)) {
                return true;
            }
        }
        return false;
    }

    private static SortedSet<Integer> texCoordIndices(List<Token> tokens) {
        SortedSet<Integer> indices = new TreeSet<>();
        for (int i = 0; i < tokens.size(); i++) {
            if (!tokens.get(i).isIdentifier("gl_TexCoord")) {
                continue;
            }
            int index = LumenTokenEdits.constantSubscript(tokens, i);
            if (index != LumenTokenEdits.NO_CONSTANT_SUBSCRIPT) {
                indices.add(index);
            }
        }
        return indices;
    }
}

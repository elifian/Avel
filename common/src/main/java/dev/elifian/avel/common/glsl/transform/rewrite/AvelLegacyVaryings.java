package dev.elifian.avel.common.glsl.transform.rewrite;

import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import dev.elifian.avel.common.glsl.transform.parse.AvelTokenEdits;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;

public record AvelLegacyVaryings(boolean fragmentUsesColor, boolean fragmentUsesFog,
        SortedSet<Integer> fragmentTexCoords, boolean vertexUsesFrontColor, boolean vertexUsesFog,
        SortedSet<Integer> vertexTexCoords) {

    public static AvelLegacyVaryings find(Map<AvelShaderStage, List<Token>> tokensByStage) {
        List<Token> fragment = tokensByStage.getOrDefault(AvelShaderStage.FRAGMENT, List.of());
        List<Token> vertex = tokensByStage.getOrDefault(AvelShaderStage.VERTEX, List.of());
        return new AvelLegacyVaryings(uses(fragment, "gl_Color"), uses(fragment, "gl_FogFragCoord"),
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
            int index = AvelTokenEdits.constantSubscript(tokens, i);
            if (index != AvelTokenEdits.NO_CONSTANT_SUBSCRIPT) {
                indices.add(index);
            }
        }
        return indices;
    }
}

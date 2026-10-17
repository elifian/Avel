package dev.elifian.avel.common.glsl.layout;

import java.util.List;

public record AvelVertexLayout(String name, List<String> attributes, String prelude, boolean isSodiumTerrain) {
}

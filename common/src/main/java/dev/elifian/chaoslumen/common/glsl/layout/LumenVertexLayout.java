package dev.elifian.chaoslumen.common.glsl.layout;

import java.util.List;

public record LumenVertexLayout(String name, List<String> attributes, String prelude, boolean isSodiumTerrain) {
}

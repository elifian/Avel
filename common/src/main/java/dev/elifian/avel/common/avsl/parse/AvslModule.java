package dev.elifian.avel.common.avsl.parse;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AvslModule {
    public final List<Option> options = new ArrayList<>();
    public final List<Target> targets = new ArrayList<>();
    public final List<Image> images = new ArrayList<>();
    public final List<Buffer> buffers = new ArrayList<>();
    public final List<Texture> textures = new ArrayList<>();
    public final List<Dimension> dimensions = new ArrayList<>();
    public final List<Expression> expressions = new ArrayList<>();
    public final Map<String, Setting> world = new LinkedHashMap<>();
    public final Map<String, Setting> shadow = new LinkedHashMap<>();
    public final List<String> directives = new ArrayList<>();
    public final List<String> rawBlocks = new ArrayList<>();
    public final List<Declaration> declarations = new ArrayList<>();
    public final List<Pass> passes = new ArrayList<>();
    public final Map<String, Setting> menu = new LinkedHashMap<>();
    public final List<Layer> layers = new ArrayList<>();
    public final List<Condition> conditions = new ArrayList<>();
    public final List<Shader> shaders = new ArrayList<>();
    public final List<Sampler> samplers = new ArrayList<>();

    public record Location(String file, int line) {
        @Override
        public String toString() {
            return this.file + ":" + this.line;
        }
    }

    public enum OptionType { BOOL, INT, FLOAT }

    public record Option(Location location, OptionType type, String name, String value, List<String> values, boolean isRange, boolean isSlider, String role) {
    }

    public record Target(Location location, String name, String format, boolean isShadow, List<String> clear, List<Scale> scales, List<String> size) {
    }

    public record Scale(List<String> size, String when) {
    }

    public record Image(Location location, String name, String format, List<String> size, List<String> scale, boolean keep) {
    }

    public record Buffer(Location location, String name, String size, List<String> scale, List<AvslTokens.Token> members, Set<String> memberNames) {
    }

    public record Texture(Location location, String name, String path, String format, List<String> size, String pixelFormat, String pixelType) {
    }

    public record Sampler(Location location, String name, int unit) {
    }

    public record Dimension(Location location, String name, List<String> ids) {
    }

    public record Expression(Location location, boolean isUniform, String type, String name, String value) {
    }

    public record Setting(Location location, String value, boolean isName) {
    }

    public record Declaration(Location location, Set<String> names, List<AvslTokens.Token> tokens, Set<String> references, boolean isFunction, Guard guard) {
        @Override
        public boolean equals(Object other) {
            return this == other;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(this);
        }
    }

    public record Guard(String open, int depth) {
        public boolean isNone() {
            return this.depth == 0;
        }

        public String wrap(String text) {
            return isNone() ? text : this.open + text + "\n#endif".repeat(this.depth);
        }
    }

    public record Condition(Location location, String text) {
    }

    public record Body(Location location, List<AvslTokens.Token> tokens, List<String> layout) {
    }

    public record Pass(Location location, String type, String name, String when, String blend, Map<String, String> targetBlend, List<String> mipmaps, List<String> groups, List<String> scale, Body vertex, Body tessControl, Body tessEvaluation, Body geometry, Body fragment, Body compute) {
        public boolean isGeometry() {
            return this.type.startsWith("gbuffers/");
        }

        public boolean isShadow() {
            return this.type.equals("shadow") || this.type.startsWith("shadow/");
        }

        public boolean isFinal() {
            return this.type.equals("final");
        }

        public boolean isMenuLayer() {
            return this.type.equals("menu");
        }
    }

    public record Shader(Location location, String lighting, String family, Body vertex, Body fragment) {
    }

    public record Layer(Location location, String name, List<String> color, String texture, Body body, String place, String blend, String fit, String opacity, List<String> pages) {
    }
}

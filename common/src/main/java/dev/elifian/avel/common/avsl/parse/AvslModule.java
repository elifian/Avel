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
    /** Every {@code #if}, {@code #ifdef}, {@code #ifndef} and {@code #elif} line, to check the names it tests. */
    public final List<Condition> conditions = new ArrayList<>();

    public record Location(String file, int line) {
        @Override
        public String toString() {
            return this.file + ":" + this.line;
        }
    }

    public enum OptionType { BOOL, INT, FLOAT }

    /** {@code values} holds the allowed list, or min, max and step when {@code isRange}. */
    public record Option(Location location, OptionType type, String name, String value, List<String> values, boolean isRange, boolean isSlider, String role) {
    }

    /**
     * {@code clear} is null for the default clear, empty to keep last frame, or the clear color. A shadow target is
     * shadow-map-sized; shadow and shadowcomp passes write it. The first of {@code scales} whose {@code when} holds (or
     * that has none) sizes the target; with none it has the render size.
     */
    public record Target(Location location, String name, String format, boolean isShadow, List<String> clear, List<Scale> scales) {
    }

    public record Scale(List<String> size, String when) {
    }

    public record Image(Location location, String name, String format, List<String> size, List<String> scale, boolean keep) {
    }

    /** {@code members} is the braced member block. */
    public record Buffer(Location location, String name, String size, List<String> scale, List<AvslTokens.Token> members, Set<String> memberNames) {
    }

    /** {@code size} is empty for an image file, otherwise the raw texture layout with format and pixel words. */
    public record Texture(Location location, String name, String path, String format, List<String> size, String pixelFormat, String pixelType) {
    }

    /** {@code ids} are dimension ids like {@code minecraft:the_nether}, or {@code *} for every dimension no other names. */
    public record Dimension(Location location, String name, List<String> ids) {
    }

    public record Expression(Location location, boolean isUniform, String type, String name, String value) {
    }

    /** {@code isName} marks a bare word: an option name, or a word value like {@code fancy}. */
    public record Setting(Location location, String value, boolean isName) {
    }

    /** A top-level GLSL struct, constant or function; {@code references} are the identifiers it uses. */
    public record Declaration(Location location, Set<String> names, List<AvslTokens.Token> tokens, Set<String> references, boolean isFunction, Guard guard) {
    }

    /** The top-level {@code #if} branches around a declaration: {@code open} holds their lines, {@code depth} the blocks. */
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

    /** {@code layout} holds the block's arguments: the compute local size, the geometry or tessellation layout. */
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

        /** A menu layer's fragment shader, compiled like a pass but with live option values. */
        public boolean isMenuLayer() {
            return this.type.equals("menu");
        }
    }

    /** {@code color} holds one colour or top and bottom; a layer has a colour, a {@code texture} or a {@code body}. */
    public record Layer(Location location, String name, List<String> color, String texture, Body body, String place, String blend, String fit, String opacity, List<String> pages) {
    }
}

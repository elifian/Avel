package dev.elifian.avel.common.avsl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class AvslModule {
    final List<Option> options = new ArrayList<>();
    final List<Target> targets = new ArrayList<>();
    final List<Image> images = new ArrayList<>();
    final List<Buffer> buffers = new ArrayList<>();
    final List<Texture> textures = new ArrayList<>();
    final List<Dimension> dimensions = new ArrayList<>();
    final List<Expression> expressions = new ArrayList<>();
    final Map<String, Setting> world = new LinkedHashMap<>();
    final Map<String, Setting> shadow = new LinkedHashMap<>();
    final List<String> directives = new ArrayList<>();
    final List<String> rawBlocks = new ArrayList<>();
    final List<Declaration> declarations = new ArrayList<>();
    final List<Pass> passes = new ArrayList<>();
    final Map<String, Setting> menu = new LinkedHashMap<>();
    final List<Layer> layers = new ArrayList<>();
    /** Every {@code #if}, {@code #ifdef}, {@code #ifndef} and {@code #elif} line, to check the names it tests. */
    final List<Condition> conditions = new ArrayList<>();

    record Location(String file, int line) {
        @Override
        public String toString() {
            return this.file + ":" + this.line;
        }
    }

    enum OptionType { BOOL, INT, FLOAT }

    /** {@code values} holds the allowed list, or min, max and step when {@code isRange}. */
    record Option(Location location, OptionType type, String name, String value, List<String> values, boolean isRange, boolean isSlider, String role) {
    }

    /** {@code clear} is null for the default clear, empty to keep last frame, or the clear color. */
    /** A shadow target is shadow-map-sized; shadow and shadowcomp passes write it. */
    record Target(Location location, String name, String format, boolean isShadow, List<String> clear) {
    }

    record Image(Location location, String name, String format, List<String> size, List<String> scale, boolean keep) {
    }

    /** {@code members} is the braced member block. */
    record Buffer(Location location, String name, String size, List<String> scale, List<AvslTokens.Token> members, Set<String> memberNames) {
    }

    /** {@code size} is empty for an image file, otherwise the raw texture layout with format and pixel words. */
    record Texture(Location location, String name, String path, String format, List<String> size, String pixelFormat, String pixelType) {
    }

    /** {@code ids} are dimension ids like {@code minecraft:the_nether}, or {@code *} for every dimension no other names. */
    record Dimension(Location location, String name, List<String> ids) {
    }

    record Expression(Location location, boolean isUniform, String type, String name, String value) {
    }

    /** {@code isName} marks a bare word: an option name, or a word value like {@code fancy}. */
    record Setting(Location location, String value, boolean isName) {
    }

    /** A top-level GLSL struct, constant or function; {@code references} are the identifiers it uses. */
    record Declaration(Location location, Set<String> names, List<AvslTokens.Token> tokens, Set<String> references, boolean isFunction, Guard guard) {
    }

    /** The top-level {@code #if} branches around a declaration: {@code open} holds their lines, {@code depth} the blocks. */
    record Guard(String open, int depth) {
        boolean isNone() {
            return this.depth == 0;
        }

        String wrap(String text) {
            return isNone() ? text : this.open + text + "\n#endif".repeat(this.depth);
        }
    }

    record Condition(Location location, String text) {
    }

    /** {@code layout} holds the block's arguments: the compute local size, the geometry or tessellation layout. */
    record Body(Location location, List<AvslTokens.Token> tokens, List<String> layout) {
    }

    record Pass(Location location, String type, String name, String when, String blend, Map<String, String> targetBlend, List<String> mipmaps, List<String> groups, List<String> scale, Body vertex, Body tessControl, Body tessEvaluation, Body geometry, Body fragment, Body compute) {
        boolean isGeometry() {
            return this.type.startsWith("gbuffers/");
        }

        boolean isShadow() {
            return this.type.equals("shadow") || this.type.startsWith("shadow/");
        }

        boolean isFinal() {
            return this.type.equals("final");
        }

        /** A menu layer's fragment shader, compiled like a pass but with live option values. */
        boolean isMenuLayer() {
            return this.type.equals("menu");
        }
    }

    /** {@code color} holds one colour or top and bottom; a layer has a colour, a {@code texture} or a {@code body}. */
    record Layer(Location location, String name, List<String> color, String texture, Body body, String place, String blend, String fit, String opacity, List<String> pages) {
    }
}

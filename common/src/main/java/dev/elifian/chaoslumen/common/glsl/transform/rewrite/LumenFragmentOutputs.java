package dev.elifian.chaoslumen.common.glsl.transform.rewrite;

import dev.elifian.chaoslumen.common.glsl.transform.LumenGlslTransformer;
import dev.elifian.chaoslumen.common.glsl.transform.LumenStageContext;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer.Kind;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer.Token;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer;
import java.util.LinkedHashMap;
import java.util.Map;

public final class LumenFragmentOutputs {
    private static final int NO_LOCATION = -1;
    private static final int GCOLOR_BUFFER = 0;
    private static final String FRAG_DATA_TYPE = "vec4";

    private final LumenStageContext stage;

    LumenFragmentOutputs(LumenStageContext stage) {
        this.stage = stage;
    }

    public static String outputName(int location) {
        return LumenGlslTransformer.OUTPUT_PREFIX + location;
    }

    String gcolorOutput() {
        Output output = outputFor(GCOLOR_BUFFER);
        return output == null ? null : output.name();
    }

    public Output outputFor(int colorTarget) {
        int location = locationOf(colorTarget);
        if (location == NO_LOCATION) {
            return null;
        }
        if (this.stage.writtenFragData().contains(location)) {
            return new Output(outputName(location), FRAG_DATA_TYPE);
        }
        for (String name : this.stage.declaredOutputs()) {
            Integer declaredLocation = this.stage.program().outputs().get(name);
            if (declaredLocation != null && declaredLocation == location) {
                return new Output(this.stage.renames().getOrDefault(name, name),
                        this.stage.declaredOutputTypes().get(name));
            }
        }
        return null;
    }

    Map<String, String> declaredOutputAliases() {
        Map<String, String> aliases = new LinkedHashMap<>();
        for (String name : this.stage.declaredOutputs()) {
            Integer location = this.stage.program().outputs().get(name);
            if (location == null || this.stage.writtenFragData().contains(location)) {
                continue;
            }
            String alias = outputName(location);
            String target = this.stage.renames().getOrDefault(name, name);
            if (!alias.equals(target)) {
                aliases.put(alias, target);
            }
        }
        return aliases;
    }

    String firstMissingOutput(String hookSource) {
        for (Token token : LumenGlslLexer.tokenize(hookSource)) {
            if (token.kind() == Kind.IDENTIFIER && isMissingOutput(token.text())) {
                return token.text();
            }
        }
        return null;
    }

    private boolean isMissingOutput(String identifier) {
        if (identifier.equals(LumenGlslTransformer.COLOR_ALIAS)) {
            return gcolorOutput() == null;
        }
        int location = outputLocationOf(identifier);
        return location != NO_LOCATION && !this.stage.writtenFragData().contains(location)
                && !this.stage.program().outputs().containsValue(location);
    }

    private static int outputLocationOf(String identifier) {
        if (!identifier.startsWith(LumenGlslTransformer.OUTPUT_PREFIX)) {
            return NO_LOCATION;
        }
        try {
            return Integer.parseInt(identifier.substring(LumenGlslTransformer.OUTPUT_PREFIX.length()));
        } catch (NumberFormatException notAnOutputName) {
            return NO_LOCATION;
        }
    }

    private int locationOf(int colorTarget) {
        int[] drawBuffers = this.stage.program().context().drawBuffers();
        if (drawBuffers == null) {
            return colorTarget;
        }
        for (int location = 0; location < drawBuffers.length; location++) {
            if (drawBuffers[location] == colorTarget) {
                return location;
            }
        }
        return NO_LOCATION;
    }

    public record Output(String name, String type) {
    }
}

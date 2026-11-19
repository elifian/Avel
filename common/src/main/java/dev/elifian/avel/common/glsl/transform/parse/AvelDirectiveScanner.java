package dev.elifian.avel.common.glsl.transform.parse;

import dev.elifian.avel.common.glsl.transform.AvelStageContext;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Kind;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import java.util.Set;

public final class AvelDirectiveScanner {
    private static final String VERSION_DIRECTIVE = "version";
    private static final String EXTENSION_DIRECTIVE = "extension";
    private static final String WORD_SEPARATOR = "\\s+";
    private static final int FIRST_VERSION_WITH_PROFILES = 150;
    private static final int NO_VERSION = 0;
    private static final Set<String> CORE_PROFILES = Set.of("core", "es");
    private static final String COMPATIBILITY_PROFILE = "compatibility";
    private static final Set<String> UNNEEDED_EXTENSIONS = Set.of("GL_ARB_shader_texture_lod", "GL_EXT_gpu_shader4", "GL_AMD_gpu_shader_half_float", "GL_AMD_gpu_shader_int16", "GL_EXT_shader_explicit_arithmetic_types_float16", "GL_EXT_shader_explicit_arithmetic_types_int16");

    private AvelDirectiveScanner() {
    }

    public static void moveDirectivesToHeader(AvelStageContext stage) {
        AvelTokenEdits edits = stage.edits();
        for (int i = 0; i < edits.size(); i++) {
            Token token = edits.token(i);
            if (token.kind() != Kind.PREPROCESSOR) continue;
            String directive = token.text().substring(1).trim();
            if (directive.startsWith(VERSION_DIRECTIVE)) {
                recordVersion(stage, directive.substring(VERSION_DIRECTIVE.length()).trim());
                edits.dropToken(i);
            } else if (directive.startsWith(EXTENSION_DIRECTIVE)) {
                keepExtension(stage, directive.substring(EXTENSION_DIRECTIVE.length()).trim());
                edits.dropToken(i);
            }
        }
    }

    private static void recordVersion(AvelStageContext stage, String arguments) {
        stage.recordPackVersion(leadingNumber(arguments.split(WORD_SEPARATOR)[0]), isCompatibilityProfile(arguments));
    }

    /** Whether a shader with these {@code #version} arguments, or none, runs in the compatibility profile, where fixed-function alpha testing exists. */
    public static boolean isCompatibilityProfile(String versionArguments) {
        String[] words = versionArguments.trim().split(WORD_SEPARATOR);
        String profile = words.length > 1 ? words[1] : "";
        return profile.equals(COMPATIBILITY_PROFILE) || !CORE_PROFILES.contains(profile) && leadingNumber(words[0]) < FIRST_VERSION_WITH_PROFILES;
    }

    private static void keepExtension(AvelStageContext stage, String arguments) {
        int colon = arguments.indexOf(':');
        String name = (colon < 0 ? arguments : arguments.substring(0, colon)).trim();
        if (UNNEEDED_EXTENSIONS.contains(name)) return;
        String line = "#extension " + arguments;
        if (!stage.extensions().contains(line)) stage.extensions().add(line);
    }

    public static int leadingNumber(String text) {
        int end = 0;
        while (end < text.length() && Character.isDigit(text.charAt(end))) end++;
        return end == 0 ? NO_VERSION : Integer.parseInt(text.substring(0, end));
    }
}

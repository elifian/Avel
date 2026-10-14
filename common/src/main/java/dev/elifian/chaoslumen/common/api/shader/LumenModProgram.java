package dev.elifian.chaoslumen.common.api.shader;

import dev.elifian.chaoslib.common.api.ChaosApi;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * A pack program named after a mod's own geometry, e.g. gbuffers_mymod_hologram. A pack that ships
 * <stem>.vsh/.fsh (or lists it in lumen.json5 passes) draws that geometry with it; every other pack draws it with
 * family's program, so the mod works everywhere and packs can opt in to special treatment. Outside the shadow pass
 * only; shadows always use the family's shadow program.
 *
 * @param stem   program file name without extension; lowercase letters, digits and underscores
 * @param family program family it is compiled like and falls back to
 */
@ChaosApi.Since("0.1.0")
public record LumenModProgram(String stem, LumenProgramFamily family) {
    private static final Pattern STEM = Pattern.compile("[a-z0-9_]+");

    public LumenModProgram {
        Objects.requireNonNull(family, "family");
        if (stem == null || !STEM.matcher(stem).matches()) {
            throw new IllegalArgumentException("Program stem must be lowercase letters, digits and _: " + stem);
        }
    }
}

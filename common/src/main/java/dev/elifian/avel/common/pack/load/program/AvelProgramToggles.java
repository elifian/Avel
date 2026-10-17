package dev.elifian.avel.common.pack.load.program;

import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.properties.AvelPackProperties;
import java.util.Map;

public final class AvelProgramToggles {
    private static final String ENABLED = "true";

    private final Map<String, String> togglesByProgramPath;

    public AvelProgramToggles(AvelPackProperties properties) {
        this.togglesByProgramPath = properties.programToggles();
    }

    boolean isEnabled(AvelDimension dimension, String stem) {
        String toggle = dimensionSpecificToggle(dimension, stem);
        if (toggle == null) {
            toggle = this.togglesByProgramPath.get(stem);
        }
        return toggle == null || toggle.equals(ENABLED);
    }

    private String dimensionSpecificToggle(AvelDimension dimension, String stem) {
        if (dimension.folder().isEmpty()) {
            return null;
        }
        return this.togglesByProgramPath.get(dimension.folder() + "/" + stem);
    }
}

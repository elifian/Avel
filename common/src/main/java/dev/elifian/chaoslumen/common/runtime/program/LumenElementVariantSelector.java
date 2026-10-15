package dev.elifian.chaoslumen.common.runtime.program;

import dev.elifian.chaoslumen.common.api.control.LumenElementMode;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.pack.compat.LumenElementVariantPacks;
import dev.elifian.chaoslumen.common.pack.compat.LumenElementVariantPlan;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import java.util.Map;
import java.util.function.Function;

public final class LumenElementVariantSelector {
    private final LumenElementVariantPacks variants;
    private final Function<LumenSkyElement, LumenElementMode> currentMode;
    private int currentSet = LumenElementVariantPlan.BASE_SET;

    public LumenElementVariantSelector(LumenElementVariantPacks variants,
            Function<LumenSkyElement, LumenElementMode> currentMode) {
        this.variants = variants;
        this.currentMode = currentMode;
    }

    LumenProgramSource[] sourcesBySet(LumenProgramSource baseSource) {
        LumenProgramSource[] sourcesBySet = this.variants == null ? null : this.variants.sourcesBySet(baseSource);
        return sourcesBySet != null ? sourcesBySet : new LumenProgramSource[] {baseSource};
    }

    boolean selectForFrame() {
        if (this.variants == null) {
            return false;
        }
        int previousSet = this.currentSet;
        this.currentSet = this.variants.plan().variantSet(this.currentMode);
        return this.currentSet != previousSet;
    }

    Map<String, String> optionsOf(int set) {
        return this.variants == null ? Map.of() : this.variants.plan().overridesBySet().get(set);
    }

    public String elementFlag(Map<String, String> baseFlags, String key) {
        Map<String, String> flags = this.variants == null ? baseFlags : this.variants.elementFlags(this.currentSet);
        return flags.get(key);
    }

    int currentSet() {
        return this.currentSet;
    }
}

package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.api.control.AvelElementMode;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.pack.compat.AvelElementVariantPacks;
import dev.elifian.avel.common.pack.compat.AvelElementVariantPlan;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public final class AvelElementVariantSelector {
    private final AvelElementVariantPacks variants;
    private final Function<AvelSkyElement, AvelElementMode> currentMode;
    private int currentSet = AvelElementVariantPlan.BASE_SET;

    public AvelElementVariantSelector(AvelElementVariantPacks variants, Function<AvelSkyElement, AvelElementMode> currentMode) {
        this.variants = variants;
        this.currentMode = currentMode;
    }

    AvelProgramSource[] sourcesBySet(AvelProgramSource baseSource) {
        AvelProgramSource[] sourcesBySet = this.variants == null ? null : this.variants.sourcesBySet(baseSource);
        return sourcesBySet != null ? sourcesBySet : new AvelProgramSource[] {baseSource};
    }

    public boolean selectForFrame() {
        if (this.variants == null) return false;
        int previousSet = this.currentSet;
        this.currentSet = this.variants.plan().variantSet(this.currentMode);
        return this.currentSet != previousSet;
    }

    /** Option values each set replaces, by set index; one empty map when the pack declares no element variants. */
    public List<Map<String, String>> overridesBySet() {
        return this.variants == null ? List.of(Map.of()) : this.variants.plan().overridesBySet();
    }

    public Map<String, String> optionsOf(int set) {
        return this.variants == null ? Map.of() : this.variants.plan().overridesBySet().get(set);
    }

    public String elementFlag(Map<String, String> baseFlags, String key) {
        Map<String, String> flags = this.variants == null ? baseFlags : this.variants.elementFlags(this.currentSet);
        return flags.get(key);
    }

    public int currentSet() {
        return this.currentSet;
    }
}

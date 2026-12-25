package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.runtime.control.override.AvelFamilyInjections;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import dev.elifian.avel.common.runtime.graph.AvelRecentDraws;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * The draw variants of one program by element set, shadow view and key slot, so that a draw finds its variant without
 * hashing the key. Emptied whenever the frame switches to other family injections.
 */
final class AvelDrawSlots {
    private final AvelWarmableProgram program;
    private final AvelFamilyInjections familyInjections;
    private final AvelPendingVariant[][] variantsByRow;
    private int injectionVersion;

    AvelDrawSlots(AvelWarmableProgram program, AvelFamilyInjections familyInjections, int setCount) {
        this.program = program;
        this.familyInjections = familyInjections;
        this.variantsByRow = new AvelPendingVariant[setCount * 2][0];
        this.injectionVersion = familyInjections.selectionVersion();
    }

    @Nullable AvelProgramVariant draw(AvelDrawKey key, int elementSet, boolean isShadow) {
        AvelRecentDraws.drawn(key, isShadow);
        if (this.injectionVersion != this.familyInjections.selectionVersion()) {
            this.injectionVersion = this.familyInjections.selectionVersion();
            for (AvelPendingVariant[] variants : this.variantsByRow) Arrays.fill(variants, null);
        }
        int row = elementSet * 2 + (isShadow ? 1 : 0);
        AvelPendingVariant[] variants = this.variantsByRow[row];
        if (variants.length <= key.slot()) {
            variants = Arrays.copyOf(variants, AvelDrawKey.count());
            this.variantsByRow[row] = variants;
        }
        AvelPendingVariant variant = variants[key.slot()];
        if (variant == null) {
            variant = this.program.drawVariant(key, elementSet, isShadow, this.familyInjections.get(key.family(), isShadow));
            variants[key.slot()] = variant;
        }
        return variant.poll();
    }

    /** The injections of a draw in the order their hooks run: the family's, then those the caller put into the key. */
    static List<AvelShaderInjection> injections(AvelDrawKey key, List<AvelShaderInjection> familyInjections) {
        List<AvelShaderInjection> keyInjections = key.injections();
        if (keyInjections.isEmpty()) return familyInjections;
        if (familyInjections.isEmpty()) return keyInjections;
        List<AvelShaderInjection> injections = new ArrayList<>(familyInjections.size() + keyInjections.size());
        injections.addAll(familyInjections);
        injections.addAll(keyInjections);
        return List.copyOf(injections);
    }
}

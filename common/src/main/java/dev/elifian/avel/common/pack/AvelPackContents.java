package dev.elifian.avel.common.pack;

import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.glsl.program.AvelProgramId;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.pack.program.AvelComputeChain;
import java.util.List;
import java.util.Map;

/** What a pack renders in any of its dimensions under the options it was loaded with, and how its targets hold the surface. */
public record AvelPackContents(boolean hasSky, boolean hasShadows, boolean hasCompute, AvelGbufferLayout gbuffer) {

    public static AvelPackContents ofPrograms(List<AvelDimension> dimensions, Map<AvelDimension, Map<AvelProgramId, AvelProgramSource>> programs, Map<AvelDimension, Map<AvelProgramId, AvelComputeChain>> computeChains) {
        boolean hasSky = false;
        boolean hasShadows = false;
        for (AvelDimension dimension : dimensions) {
            hasSky |= AvelPack.resolve(programs, dimension, AvelProgramKind.GBUFFERS_SKYBASIC, source -> true) != null || AvelPack.resolve(programs, dimension, AvelProgramKind.GBUFFERS_SKYTEXTURED, source -> true) != null;
            hasShadows |= AvelPack.resolve(programs, dimension, AvelProgramKind.SHADOW, source -> true) != null;
        }
        boolean hasCompute = false;
        for (Map<AvelProgramId, AvelComputeChain> chains : computeChains.values()) hasCompute |= !chains.isEmpty();
        return new AvelPackContents(hasSky, hasShadows, hasCompute, AvelGbufferLayout.defaults());
    }
}

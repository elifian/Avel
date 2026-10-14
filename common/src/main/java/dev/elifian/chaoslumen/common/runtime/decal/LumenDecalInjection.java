package dev.elifian.chaoslumen.common.runtime.decal;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.shader.LumenInjectionProvider;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderHook;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import java.util.EnumSet;
import java.util.Set;

final class LumenDecalInjection implements LumenInjectionProvider {
    private static final String ID = "chaoslumen:decals";
    private static final int MAX_DECALS_PER_CELL = 64;

    private final LumenDecalRegistry registry;
    private LumenShaderInjection injection;

    LumenDecalInjection(LumenDecalRegistry registry) {
        this.registry = registry;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Set<LumenProgramFamily> families() {
        return EnumSet.of(LumenProgramFamily.TERRAIN);
    }

    @Override
    public LumenShaderInjection injection(LumenProgramFamily family, boolean isShadowPass) {
        if (isShadowPass) {
            return LumenShaderInjection.none();
        }
        if (this.injection == null) {
            this.injection = createInjection();
        }
        return this.injection;
    }

    private LumenShaderInjection createInjection() {
        return LumenShaderInjection.builder(ChaosLumen.MOD_ID)
                .define("CHAOSLUMEN_DECAL_CELL_SIZE", LumenDecalGrid.CELL_SIZE)
                .define("CHAOSLUMEN_DECAL_GRID_WIDTH", LumenDecalGrid.GRID_WIDTH)
                .define("CHAOSLUMEN_DECAL_GRID_HEIGHT", LumenDecalGrid.GRID_HEIGHT)
                .define("CHAOSLUMEN_DECAL_BASE_TEXEL", LumenDecalGrid.DECAL_BASE_TEXEL)
                .define("CHAOSLUMEN_DECAL_TEXELS_PER_DECAL", LumenDecalGrid.TEXELS_PER_DECAL)
                .define("CHAOSLUMEN_DECAL_MAX_PER_CELL", MAX_DECALS_PER_CELL)
                .beforeUniformUpdate(this.registry::refreshForFrame)
                .samplerBuffer("decals", this.registry::dataTextureId)
                .sampler("decalImages", this.registry::imageTextureId)
                .uniformVec3("decalGridOrigin", this.registry::gridOriginFromCamera)
                .uniformInt("decalCount", this.registry::visibleDecalCount)
                .declarations(ChaosLumen.id("shaders/decal/decal_functions.glsl"))
                .hook(LumenShaderHook.SURFACE, ChaosLumen.id("shaders/decal/decal_surface.glsl"))
                .build();
    }
}

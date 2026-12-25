package dev.elifian.avel.common.runtime.decal;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.shader.AvelInjectionProvider;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.api.shader.AvelUniformProvider;
import java.util.EnumSet;
import java.util.Set;

final class AvelDecalInjection implements AvelInjectionProvider {
    private static final String ID = "avel:decals";
    private static final int MAX_DECALS_PER_CELL = 64;

    private final AvelDecalRegistry registry;
    private final AvelShaderInjection injection;

    AvelDecalInjection(AvelDecalRegistry registry) {
        this.registry = registry;
        this.injection = createInjection();
    }

    AvelUniformProvider uniformProvider() {
        return this.injection.uniformProvider();
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Set<AvelProgramFamily> families() {
        return EnumSet.of(AvelProgramFamily.TERRAIN);
    }

    @Override
    public AvelShaderInjection injection(AvelProgramFamily family, boolean isShadowPass) {
        if (isShadowPass) return AvelShaderInjection.none();
        return this.injection;
    }

    private AvelShaderInjection createInjection() {
        AvelShaderInjection.Builder builder = AvelShaderInjection.builder(Avel.MOD_ID)
                .define("AVEL_DECAL_CELL_SIZE", AvelDecalGrid.CELL_SIZE)
                .define("AVEL_DECAL_GRID_WIDTH", AvelDecalGrid.GRID_WIDTH)
                .define("AVEL_DECAL_GRID_HEIGHT", AvelDecalGrid.GRID_HEIGHT)
                .define("AVEL_DECAL_BASE_TEXEL", AvelDecalGrid.DECAL_BASE_TEXEL)
                .define("AVEL_DECAL_TEXELS_PER_DECAL", AvelDecalGrid.TEXELS_PER_DECAL)
                .define("AVEL_DECAL_MAX_PER_CELL", MAX_DECALS_PER_CELL)
                .beforeUniformUpdate(this.registry::refreshForFrame);
        addTextureSamplers(builder);
        return builder.uniformVec3("decalGridOrigin", this.registry::gridOriginFromCamera)
                .uniformInt("decalCount", this.registry::visibleDecalCount)
                .declarations(Avel.id("shaders/decal/decal_functions.glsl"))
                .hook(AvelShaderHook.SURFACE, Avel.id("shaders/decal/decal_surface.glsl"))
                .build();
    }

//#if MC >= 26.3
    //$$ private void addTextureSamplers(AvelShaderInjection.Builder builder) {
        //$$ builder.samplerBuffer("decals", this.registry::dataTexture);
        //$$ builder.sampler("decalImages", this.registry::imageTexture);
    //$$ }
//#else
    private void addTextureSamplers(AvelShaderInjection.Builder builder) {
        builder.samplerBuffer("decals", this.registry::dataTextureId);
        builder.sampler("decalImages", this.registry::imageTextureId);
    }
//#endif
}

package dev.elifian.avel.common.runtime.material;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.shader.AvelInjectionProvider;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.api.shader.AvelVaryingType;
import java.util.EnumSet;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

public final class AvelSurfaceEffects implements AvelInjectionProvider {
    private static final String SHADER_FOLDER = "shaders/surface_effects/";
    private static final Set<AvelProgramFamily> SURFACE_FAMILIES = EnumSet.of(AvelProgramFamily.TEXTURED,
            AvelProgramFamily.TEXTURED_LIT, AvelProgramFamily.TERRAIN, AvelProgramFamily.BLOCK,
            AvelProgramFamily.BLOCK_TRANSLUCENT, AvelProgramFamily.ENTITIES, AvelProgramFamily.ENTITIES_TRANSLUCENT,
            AvelProgramFamily.ENTITIES_GLOWING, AvelProgramFamily.ITEM, AvelProgramFamily.HAND,
            AvelProgramFamily.PARTICLES, AvelProgramFamily.WATER);
    private static final Set<AvelProgramFamily> OBJECT_SHADOW_FAMILIES = EnumSet.of(AvelProgramFamily.BLOCK,
            AvelProgramFamily.BLOCK_TRANSLUCENT, AvelProgramFamily.ENTITIES,
            AvelProgramFamily.ENTITIES_TRANSLUCENT, AvelProgramFamily.ITEM);

    private final AvelShaderInjection surface = AvelShaderInjection.builder(Avel.MOD_ID)
            .varying("avel_effectEmissionPaletteIndex", AvelVaryingType.INT)
            .declarations(shaderFile("declarations.glsl"))
            .hook(AvelShaderHook.VERTEX_AFTER, shaderFile("vertex_after.glsl"))
            .hook(AvelShaderHook.SURFACE, shaderFile("surface.glsl"))
            .build();
    private final AvelShaderInjection shadowDissolve = AvelShaderInjection.builder(Avel.MOD_ID)
            .varying("avel_objectUv", AvelVaryingType.VEC2)
            .declarations(shaderFile("declarations.glsl"))
            .hook(AvelShaderHook.VERTEX_AFTER, shaderFile("shadow_vertex_after.glsl"))
            .hook(AvelShaderHook.FRAGMENT_BEFORE, shaderFile("shadow_fragment_before.glsl"))
            .build();
    private boolean isActive;

    public boolean activate() {
        if (this.isActive) {
            return false;
        }
        this.isActive = true;
        return true;
    }

    @Override
    public String id() {
        return Avel.MOD_ID;
    }

    @Override
    public Set<AvelProgramFamily> families() {
        return SURFACE_FAMILIES;
    }

    @Override
    public AvelShaderInjection injection(AvelProgramFamily family, boolean isShadowPass) {
        if (isShadowPass) {
            return OBJECT_SHADOW_FAMILIES.contains(family) ? this.shadowDissolve : AvelShaderInjection.none();
        }
        return this.surface;
    }

    private static ResourceLocation shaderFile(String name) {
        return Avel.id(SHADER_FOLDER + name);
    }
}

package dev.elifian.chaoslumen.common.runtime.material;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.shader.LumenInjectionProvider;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderHook;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import dev.elifian.chaoslumen.common.api.shader.LumenVaryingType;
import java.util.EnumSet;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

public final class LumenSurfaceEffects implements LumenInjectionProvider {
    private static final String SHADER_FOLDER = "shaders/surface_effects/";
    private static final Set<LumenProgramFamily> SURFACE_FAMILIES = EnumSet.of(LumenProgramFamily.TEXTURED,
            LumenProgramFamily.TEXTURED_LIT, LumenProgramFamily.TERRAIN, LumenProgramFamily.BLOCK,
            LumenProgramFamily.BLOCK_TRANSLUCENT, LumenProgramFamily.ENTITIES, LumenProgramFamily.ENTITIES_TRANSLUCENT,
            LumenProgramFamily.ENTITIES_GLOWING, LumenProgramFamily.ITEM, LumenProgramFamily.HAND,
            LumenProgramFamily.PARTICLES, LumenProgramFamily.WATER);
    private static final Set<LumenProgramFamily> OBJECT_SHADOW_FAMILIES = EnumSet.of(LumenProgramFamily.BLOCK,
            LumenProgramFamily.BLOCK_TRANSLUCENT, LumenProgramFamily.ENTITIES,
            LumenProgramFamily.ENTITIES_TRANSLUCENT, LumenProgramFamily.ITEM);

    private final LumenShaderInjection surface = LumenShaderInjection.builder(ChaosLumen.MOD_ID)
            .varying("chaoslumen_emissionPaletteIndex", LumenVaryingType.INT)
            .declarations(shaderFile("declarations.glsl"))
            .hook(LumenShaderHook.VERTEX_AFTER, shaderFile("vertex_after.glsl"))
            .hook(LumenShaderHook.SURFACE, shaderFile("surface.glsl"))
            .build();
    private final LumenShaderInjection shadowDissolve = LumenShaderInjection.builder(ChaosLumen.MOD_ID)
            .varying("chaoslumen_objectUv", LumenVaryingType.VEC2)
            .declarations(shaderFile("declarations.glsl"))
            .hook(LumenShaderHook.VERTEX_AFTER, shaderFile("shadow_vertex_after.glsl"))
            .hook(LumenShaderHook.FRAGMENT_BEFORE, shaderFile("shadow_fragment_before.glsl"))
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
        return ChaosLumen.MOD_ID;
    }

    @Override
    public Set<LumenProgramFamily> families() {
        return SURFACE_FAMILIES;
    }

    @Override
    public LumenShaderInjection injection(LumenProgramFamily family, boolean isShadowPass) {
        if (isShadowPass) {
            return OBJECT_SHADOW_FAMILIES.contains(family) ? this.shadowDissolve : LumenShaderInjection.none();
        }
        return this.surface;
    }

    private static ResourceLocation shaderFile(String name) {
        return ChaosLumen.id(SHADER_FOLDER + name);
    }
}

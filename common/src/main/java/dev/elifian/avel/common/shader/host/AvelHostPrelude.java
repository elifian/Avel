package dev.elifian.avel.common.shader.host;

import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.shader.host.AvelHostUniform.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The AvelSL module every module imports unqualified: the frame and draw uniforms, the built-in textures, the integration
 * tables, the uniforms mods registered, and the environment constants. It is generated from the same declarations the host
 * writes its uniforms from, so a name exists in AvelSL exactly when the host provides it.
 */
public final class AvelHostPrelude {
    public static final String PATH = "@avel/prelude.avsl";

    /** Int members of the frame block that only ever hold 0 or 1; AvelSL sees them as bool. */
    private static final Set<String> FLAGS = Set.of("avelShadowPass", "avelChunkTransformed", "is_invisible", "hideGUI", "avelColorCorrection", "avelFlashProtection", "isSpectator", "isRightHanded", "hasSkylight", "hasCeiling", "firstPersonCamera", "isSleeping", "isHurt", "isInvisible", "isBurning", "isOnGround", "is_burning", "is_hurt", "is_on_ground", "is_sneaking", "is_sprinting", "is_alive");

    /** The non-array members of the frame block in block order. Array members are left out, because an AvelSL uniform has a numeric type. */
    public static final List<AvelHostUniform> FRAME = frame();

    private static final Map<String, AvelHostUniform> FRAME_BY_NAME = byName(FRAME);

    private AvelHostPrelude() {
    }

    /** The frame uniform {@code name} of {@code module}, or null when the module is not the prelude or the name is not a frame uniform. */
    public static AvelHostUniform frameUniform(String module, String name) {
        return PATH.equals(module) ? FRAME_BY_NAME.get(name) : null;
    }

    private static List<AvelHostUniform> frame() {
        List<AvelHostUniform> uniforms = new ArrayList<>();
        for (AvelFrameLayout.Member member : AvelFrameLayout.members()) {
            if (member.isArray()) continue;
            Type storage = Type.of(member.type().glsl());
            Type type = FLAGS.contains(member.name()) ? Type.BOOL : member.name().equals("normalMatrix") ? Type.MAT3 : storage;
            uniforms.add(new AvelHostUniform(member.name(), type, storage));
        }
        return List.copyOf(uniforms);
    }

    private static Map<String, AvelHostUniform> byName(List<AvelHostUniform> uniforms) {
        Map<String, AvelHostUniform> byName = new HashMap<>();
        for (AvelHostUniform uniform : uniforms) byName.put(uniform.name(), uniform);
        return Map.copyOf(byName);
    }

    /**
     * {@code skyElements} lists the pack-controllable sky elements by name; element {@code i} is the bit {@code 1 << i}.
     * {@code biomeConstants} are the {@code BIOME_*} constants of the loaded biome registry by name.
     * {@code providerUniforms} are what the registered providers declare, an installed integration among them; its table
     * is declared either way, so those names are left out here.
     */
    public static String generate(boolean isDistantHorizonsPresent, List<String> skyElements, Map<String, Integer> biomeConstants, List<AvelHostUniform> providerUniforms) {
        StringBuilder text = new StringBuilder("// Host values every module sees unqualified. Generated; never edited by hand.\n\n");
        declare(text, FRAME);
        text.append('\n');
        for (AvelHostTexture texture : AvelHostTexture.values()) text.append("texture ").append(texture.slType()).append(' ').append(texture.slName()).append(";\n");
        text.append('\n');
        Set<String> integrationNames = new HashSet<>();
        for (List<AvelHostUniform> table : AvelIntegrationUniforms.ALL) {
            declare(text, table);
            for (AvelHostUniform uniform : table) integrationNames.add(uniform.name());
        }
        declare(text, providerUniforms.stream().filter(uniform -> !integrationNames.contains(uniform.name())).toList());
        text.append("\nconst bool DISTANT_HORIZONS = ").append(isDistantHorizonsPresent).append(";\n");
        text.append("const float MC_HAND_DEPTH = ").append(AvelRenderStages.HAND_DEPTH).append(";\n");
        for (int stage = 0; stage < AvelRenderStages.NAMES.size(); stage++) {
            text.append("const int MC_RENDER_STAGE_").append(AvelRenderStages.NAMES.get(stage)).append(" = ").append(stage).append(";\n");
        }
        for (int element = 0; element < skyElements.size(); element++) {
            text.append("const int AVEL_ELEMENT_").append(skyElements.get(element)).append(" = ").append(1 << element).append(";\n");
        }
        for (AvelBiomeCategory category : AvelBiomeCategory.values()) text.append("const int CAT_").append(category.name()).append(" = ").append(category.ordinal()).append(";\n");
        for (int precipitation = 0; precipitation < AvelBiomeConstants.PRECIPITATIONS.size(); precipitation++) text.append("const int PPT_").append(AvelBiomeConstants.PRECIPITATIONS.get(precipitation)).append(" = ").append(precipitation).append(";\n");
        for (Map.Entry<String, Integer> biome : biomeConstants.entrySet()) text.append("const int ").append(biome.getKey()).append(" = ").append(biome.getValue()).append(";\n");
        return text.toString();
    }

    private static void declare(StringBuilder text, List<AvelHostUniform> uniforms) {
        for (AvelHostUniform uniform : uniforms) {
            text.append(uniform.type().isSampler() ? "texture " : "uniform ").append(uniform.type().slName()).append(' ').append(uniform.name()).append(";\n");
        }
    }
}

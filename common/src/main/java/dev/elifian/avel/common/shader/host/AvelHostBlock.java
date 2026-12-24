package dev.elifian.avel.common.shader.host;

import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.jetbrains.annotations.Nullable;

/**
 * A std140 uniform block whose buffer the host fills. Every program that reads one of its uniforms declares the whole
 * block, so one buffer serves all programs of a pack.
 *
 * @param instance instance name the members are read through; null when shaders read them by their bare names
 * @param declarations GLSL declarations of the members in buffer order, without the semicolon
 * @param members member name of each uniform the block holds, by the uniform's id ({@code module:name})
 */
public record AvelHostBlock(String name, @Nullable String instance, List<String> declarations, Map<String, String> members) {
    public static final String LIVE_OPTIONS = "AvelOptions";

    /** Has no instance name, because the host code of vertex layouts reads frame uniforms by their bare names; the linker keeps those names free. */
    public static final AvelHostBlock FRAME = frame(name -> null);
    /** The frame block as far geometry of a mod reads it, which is drawn with a projection of its own. */
    public static final AvelHostBlock FRAME_OF_FAR_GEOMETRY = frame(AvelFrameLayout::foreignGeometryOverridable);
    /** The frame block as sky passes read it: the sun where the sky shows it, which a mod may move away from the light. */
    public static final AvelHostBlock FRAME_OF_SKY = frame(AvelFrameLayout::skyProgramOverridable);
    /** The frame block as fullscreen and compute passes read it, whose depth holds far geometry in the scene projection. */
    public static final AvelHostBlock FRAME_OF_SCREEN = frame(AvelHostBlock::screenMember);

    public AvelHostBlock {
        declarations = List.copyOf(declarations);
        members = Map.copyOf(members);
    }

    /**
     * @param types GLSL type of each uniform packs and mods register, by name in block order
     * @param packUniforms the uniforms a pack computes, which live in the pack's own modules; the others are declared by the prelude
     */
    public static AvelHostBlock custom(Map<String, String> types, List<SymbolId> packUniforms) {
        List<String> declarations = new ArrayList<>(types.size());
        Map<String, String> members = new HashMap<>();
        types.forEach((name, type) -> {
            declarations.add(type + " " + name);
            members.put(preludeId(name), name);
        });
        for (SymbolId uniform : packUniforms) members.put(uniform.toString(), uniform.name());
        return new AvelHostBlock(AvelFrameLayout.CUSTOM_BLOCK_NAME, "avel_custom", declarations, members);
    }

    /** Options are scalars, so option {@code i} lies at byte {@code 4 * i}. */
    public static AvelHostBlock liveOptions(List<Option> options) {
        List<String> declarations = new ArrayList<>(options.size());
        Map<String, String> members = new HashMap<>();
        for (Option option : options) {
            declarations.add(option.type() + " " + option.id().name());
            members.put(option.id().toString(), option.id().name());
        }
        return new AvelHostBlock(LIVE_OPTIONS, "avel_options", declarations, members);
    }

    /** GLSL that reads the uniform {@code id} as the host stores it, or null when the block does not hold it. */
    public @Nullable String read(String id) {
        String member = this.members.get(id);
        return member == null || this.instance == null ? member : this.instance + "." + member;
    }

    private static @Nullable String screenMember(String name) {
        String member = AvelFrameLayout.sceneDepthOverridable(name);
        return member != null ? member : AvelFrameLayout.skyProgramOverridable(name);
    }

    /** @param readInstead the member a uniform is read from in place of its own, or null */
    private static AvelHostBlock frame(UnaryOperator<@Nullable String> readInstead) {
        List<String> declarations = new ArrayList<>();
        Map<String, String> members = new HashMap<>();
        for (AvelFrameLayout.Member member : AvelFrameLayout.members()) {
            declarations.add(member.declaration());
            if (member.isArray()) continue;
            String replacement = readInstead.apply(member.name());
            members.put(preludeId(member.name()), replacement != null ? replacement : member.name());
        }
        return new AvelHostBlock(AvelFrameLayout.BLOCK_NAME, null, declarations, members);
    }

    private static String preludeId(String name) {
        return new SymbolId(AvelHostPrelude.PATH, name).toString();
    }
}

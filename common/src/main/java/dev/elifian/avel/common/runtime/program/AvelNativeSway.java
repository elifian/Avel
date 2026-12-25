package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.glsl.transform.rewrite.AvelMainWrapper;
import dev.elifian.avel.common.shader.link.AvelShaderHostCode;
import dev.elifian.avel.common.shader.link.AvelShaderVertexFormat;
import java.util.ArrayList;
import java.util.List;

/**
 * Sway motion of a native scene draw, written by host code around the entry the way {@link AvelMainWrapper} wraps the main
 * of a GLSL pack and from the same templates: the vertex stage reads {@code frameTimeCounter} through the sway time, runs the
 * entry again at the previous frame's time when a vertex read it, and adds the entity, hand or chunk motion; the fragment
 * stage writes {@link AvelTransformCompiler#SWAY_MOTION_OUTPUT} after its own outputs. A draw whose entry never reads the
 * time keeps a single run, because the read flag stays false. GL only: the host text has no Vulkan form.
 */
final class AvelNativeSway {
    private static final String TEMPLATES = "transform/";
    private static final String INDENT = "    ";
    private static final String INIT = "avel_sway_init";
    private static final String FINISH = "avel_sway_finish";

    private AvelNativeSway() {
    }

    static AvelShaderVertexFormat writing(AvelShaderVertexFormat format, boolean drawsVanillaEntities) {
        return format.withHostCode(vertex(format.hostCode(), drawsVanillaEntities), fragment(format.fragmentHostCode()));
    }

    private static AvelShaderHostCode vertex(AvelShaderHostCode host, boolean drawsVanillaEntities) {
        StringBuilder text = new StringBuilder(host.glsl())
                .append(AvelShaderResources.load(AvelMainWrapper.SWAY_TIME_PRELUDE))
                .append(template("sway_vertex_declarations"))
                .append("void ").append(AvelShaderHostCode.ENTRY).append("();\n")
                .append("void ").append(INIT).append("() {\n")
                .append(statement("avel_swayTime = frameTimeCounter"))
                .append(statement("avel_swayTimeRead = false"))
                .append(host.init() == null ? "" : statement(host.init() + "()"))
                .append("}\n")
                .append("void ").append(FINISH).append("() {\n")
                .append(statement("avel_swayPrevious = gl_Position"))
                .append(statement("avel_swayTimeRead = avel_swayTimeRead && gl_Position.w < " + AvelMainWrapper.SWAY_MOTION_DISTANCE))
                .append(template("vertex_main_sway_previous_needed"))
                .append(INDENT).append("if (avel_swayTimeRead) {\n")
                .append(statement("avel_swayTime = avel_previousFrameTimeCounter"))
                .append(template("vertex_main_sway_previous_position"))
                .append(statement(AvelShaderHostCode.ENTRY + "()"))
                .append(statement("avel_swayPrevious = gl_Position"))
                .append(template("vertex_main_sway_current_position"))
                .append(statement("avel_swayTime = frameTimeCounter"))
                .append(statement(AvelShaderHostCode.ENTRY + "()"))
                .append(INDENT).append("}\n")
                .append(host.finish() == null ? "" : statement(host.finish() + "()"))
                .append(statement("avel_swayCurrent = gl_Position"))
                .append(template(drawsVanillaEntities ? "vertex_main_sway_entity_motion" : "vertex_main_sway_object_motion"))
                .append(template("vertex_main_sway_output"))
                .append("}\n")
                .append(AvelMainWrapper.SWAY_TIME_MACRO);
        return new AvelShaderHostCode(text.toString(), null, host.glslVersion(), INIT, FINISH, host.values(), host.attributes(), host.declarations(), host.outputs());
    }

    private static AvelShaderHostCode fragment(AvelShaderHostCode host) {
        StringBuilder text = new StringBuilder(host.glsl())
                .append(template("sway_fragment_declarations"))
                .append("void ").append(FINISH).append("() {\n")
                .append(host.finish() == null ? "" : statement(host.finish() + "()"))
                .append(template("fragment_main_sway_motion"))
                .append("}\n");
        List<String> outputs = new ArrayList<>(host.outputs());
        outputs.add(AvelTransformCompiler.SWAY_MOTION_OUTPUT);
        return new AvelShaderHostCode(text.toString(), null, host.glslVersion(), host.init(), FINISH, host.values(), host.attributes(), host.declarations(), outputs);
    }

    private static String template(String name) {
        return AvelShaderResources.load(TEMPLATES + name + ".glsl");
    }

    private static String statement(String statement) {
        return INDENT + statement + ";\n";
    }
}

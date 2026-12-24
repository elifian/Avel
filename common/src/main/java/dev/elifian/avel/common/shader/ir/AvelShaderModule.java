package dev.elifian.avel.common.shader.ir;

import dev.elifian.avel.common.shader.ir.AvelShaderIr.Attribute;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Constant;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.CoreShader;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Dimension;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Entry;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Function;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interface;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Layer;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Material;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Menu;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Pass;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ResourceKind;
import dev.elifian.avel.common.shader.type.AvelShaderType.Struct;
import java.util.List;

/**
 * One checked AvelSL source file. {@code name} is the module path, {@code hash} a stable content hash of the source and of
 * the exported interfaces of its imports, so equal hashes mean an equal module. {@code imports} lists the module paths in
 * source order; declarations of other modules are reached through {@link AvelShaderIr.SymbolId}s naming them.
 * {@code passes}, {@code layers} and {@code shaders} list the frame passes, menu layers and core shader blocks in source
 * order, {@code settings} the pack settings of {@code world} and {@code shadow} blocks and {@code variable} declarations,
 * named {@code world.<key>}, {@code shadow.<key>} and {@code variable.<name>}, and {@code menu} the option menu parts this
 * module declares; the session joins those of every module into the menu of the pack.
 */
public record AvelShaderModule(String name, String hash, List<String> imports, List<Struct> structs, List<Interface> interfaces, List<Constant> constants, List<Option> options, List<Dimension> dimensions, List<Material> materials, List<Resource> resources, List<Function> functions, List<Entry> entries, List<Pass> passes, List<Layer> layers, List<CoreShader> shaders, List<Attribute> settings, Menu menu) {
    /** Uniforms with a CPU expression. */
    public List<Resource> computedUniforms() {
        return this.resources.stream().filter(resource -> resource.kind() == ResourceKind.UNIFORM && !resource.source().isEmpty()).toList();
    }
}

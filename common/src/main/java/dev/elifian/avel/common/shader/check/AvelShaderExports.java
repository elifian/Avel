package dev.elifian.avel.common.shader.check;

import dev.elifian.avel.common.shader.ir.AvelShaderIr.Construct;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Dimension;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Expression;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interface;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Local;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Material;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Requirement;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Size;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SurfaceChannel;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Struct;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/**
 * What a module offers its importers: every non-private declaration with its checked signature, and nothing of the
 * function bodies but their {@link Footprint}. Importers are checked against this record alone, so a module whose exports
 * keep their {@link #hash()} never forces its importers to be checked again.
 */
public record AvelShaderExports(String module, String hash, List<Struct> structs, List<Interface> interfaces, List<Constant> constants, List<Option> options, List<Dimension> dimensions, List<Material> materials, List<Resource> resources, List<Function> functions) {
    /**
     * An exported constant; {@code value} is its folded value, or null when it is not a constant expression importers can
     * fold, such as one computed from options; {@code definition} is the unfolded initializer.
     */
    public record Constant(SymbolId id, AvelShaderType type, Expression value, Expression definition) {
    }

    /**
     * What a function reaches through every function it calls, for the stage rules at its call sites: stage built-ins it reads
     * and writes, the stage-restricted operations it uses ({@code discard} and built-in functions such as {@code dFdx}), and the
     * targets it writes, which a calling fragment entry turns into outputs. Every list is sorted, so equal footprints are
     * equal records.
     */
    public record Footprint(List<String> builtins, List<String> builtinWrites, List<String> operations, List<Resource> targets) {
        public static final Footprint EMPTY = new Footprint(List.of(), List.of(), List.of(), List.of());
    }

    /** An exported function; struct methods are named {@code Struct.method} and take {@code this} first. */
    public record Function(SymbolId id, List<AvelShaderType.Parameter> typeParameters, List<Local> parameters, AvelShaderType returnType, Footprint footprint) {
    }

    /** Builds the exports of {@code module} with a hash of everything above that an importer can observe; source lines are left out. */
    public static AvelShaderExports of(String module, List<Struct> structs, List<Interface> interfaces, List<Constant> constants, List<Option> options, List<Dimension> dimensions, List<Material> materials, List<Resource> resources, List<Function> functions) {
        StringBuilder text = new StringBuilder(module).append('\n');
        for (Struct struct : structs) describeStruct(text, struct);
        for (Interface declared : interfaces) {
            text.append("interface ").append(declared.id()).append('{');
            for (Requirement requirement : declared.requirements()) text.append(requirement.returnType()).append(' ').append(requirement.name()).append(requirement.parameterTypes()).append(';');
            text.append("}\n");
        }
        for (Constant constant : constants) {
            text.append("const ").append(constant.type()).append(' ').append(constant.id()).append('=');
            describeValue(text, constant.value());
            if (constant.value() == null) text.append(constant.definition());
            text.append('\n');
        }
        for (Option option : options) {
            text.append("option ").append(option.isLive() ? "live " : "").append(option.type()).append(' ').append(option.id()).append('=');
            describeValue(text, option.defaultValue());
            for (Literal value : option.values()) describeValue(text.append(','), value);
            text.append(option.isSlider() ? " slider" : "").append(option.role() == null ? "" : " role " + option.role());
            text.append('\n');
        }
        for (Dimension dimension : dimensions) text.append("dimension ").append(dimension.id()).append('=').append(dimension.ids()).append('\n');
        for (Material material : materials) text.append(material.kind()).append(' ').append(material.id()).append('\n');
        for (Resource resource : resources) {
            text.append(resource.kind()).append(' ').append(resource.id()).append(':').append(resource.format()).append(' ');
            if (resource.type() instanceof Struct struct) describeStruct(text, struct);
            else text.append(resource.type());
            for (Size size : resource.sizes()) text.append(' ').append(size.size()).append(size.condition() == null ? "" : " when");
            text.append(' ').append(resource.clear()).append(resource.hasMipmaps() ? " mipmaps" : "").append(resource.isOutput() ? " output" : "");
            for (SurfaceChannel channel : resource.surface()) text.append(" surface ").append(channel.field()).append(':').append(channel.components());
            text.append(' ').append(resource.stride()).append(' ').append(resource.source()).append(' ').append(resource.pixels()).append('\n');
        }
        for (Function function : functions) {
            text.append(function.returnType()).append(' ').append(function.id());
            for (AvelShaderType.Parameter parameter : function.typeParameters()) text.append('<').append(parameter.name()).append(':').append(parameter.bounds()).append('>');
            for (Local parameter : function.parameters()) text.append('(').append(parameter.qualifier()).append(' ').append(parameter.type()).append(')');
            text.append(function.footprint()).append('\n');
        }
        return new AvelShaderExports(module, sha256(text.toString()), List.copyOf(structs), List.copyOf(interfaces), List.copyOf(constants), List.copyOf(options), List.copyOf(dimensions), List.copyOf(materials), List.copyOf(resources), List.copyOf(functions));
    }

    public static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("every Java runtime provides SHA-256", exception);
        }
    }

    private static void describeStruct(StringBuilder text, Struct struct) {
        text.append("struct ").append(struct.qualifiedName()).append(struct.interfaces()).append('{');
        for (AvelShaderType.Field field : struct.fields()) text.append(field.type()).append(' ').append(field.name()).append(';');
        text.append("}\n");
    }

    private static void describeValue(StringBuilder text, Expression value) {
        if (value instanceof Literal literal) {
            text.append(literal.type()).append('(').append(literal.value()).append(')');
        } else if (value instanceof Construct construct) {
            text.append(construct.type()).append('(');
            for (Expression argument : construct.arguments()) describeValue(text.append(' '), argument);
            text.append(')');
        } else {
            text.append('?');
        }
    }
}

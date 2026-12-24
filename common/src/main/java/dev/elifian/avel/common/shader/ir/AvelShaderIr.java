package dev.elifian.avel.common.shader.ir;

import dev.elifian.avel.common.graph.AvelGraphBlend;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphDepthTest;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelGraphSize;
import dev.elifian.avel.common.graph.AvelGraphViewport;
import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/**
 * Declarations, statements and expressions of the typed AvelSL IR. Everything here is an immutable, fully resolved value:
 * every name is bound, every implicit conversion is an explicit {@link Convert}, every call names one overload.
 */
public final class AvelShaderIr {
    private AvelShaderIr() {
    }

    /**
     * A module-level name; {@code module} is the module path, {@code name} is unique inside it. Functions, struct methods and
     * interface requirements carry their signature, {@code this} left out, structs by qualified name and type parameters by
     * position: {@code mix(vec3,vec3,float)}, {@code Light.shade()}, {@code Shape.area()}, {@code twice(#0)}.
     */
    public record SymbolId(String module, String name) {
        @Override
        public String toString() {
            return this.module + ":" + this.name;
        }
    }

    /**
     * A method an implementing struct must provide. For a struct {@code S} of module {@code m} implementing the interface,
     * the implementation is the function {@code SymbolId(m, "S." + name)}; its first parameter is {@code this} of type
     * {@code S}, followed by {@code parameterTypes}.
     */
    public record Requirement(String name, List<AvelShaderType> parameterTypes, AvelShaderType returnType) {
    }

    public record Interface(SymbolId id, List<Requirement> requirements, AvelShaderLocation location) {
        public Requirement requirement(String name) {
            for (Requirement requirement : this.requirements) {
                if (requirement.name().equals(name)) return requirement;
            }
            return null;
        }
    }

    public record Constant(SymbolId id, AvelShaderType type, Expression value, AvelShaderLocation location) {
    }

    /**
     * A pack option. A specialized option ({@code isLive} false) is a compile-time constant of {@code defaultValue} or the
     * player's choice; a live option stays a uniform and changes without recompiling. {@code values} lists every value the
     * option may take, in menu order; a {@code range(...)} is expanded into its steps, and {@code defaultValue} is one of
     * them. {@code isSlider} shows a number option as a slider; {@code role} is the key of the common setting the option
     * plays for mods ({@code shadows}, {@code bloom}, the keys of {@code AvelOptionRole}), null without one.
     */
    public record Option(SymbolId id, AvelShaderType type, Literal defaultValue, List<Literal> values, boolean isLive, boolean isSlider, String role, AvelShaderLocation location) {
    }

    /**
     * A bool that is true in the dimensions named by {@code ids}, such as {@code minecraft:the_nether}; {@code "*"} stands for
     * every dimension no other dimension declaration of the pack names. The specialization supplies the current dimension, so
     * a use, a {@link GlobalRef} of type bool, folds like a specialized option.
     */
    public record Dimension(SymbolId id, List<String> ids, AvelShaderLocation location) {
    }

    public enum MaterialKind {
        BLOCKS, ITEMS, ENTITIES
    }

    /**
     * A name for a group of blocks, items or entities, such as {@code blocks Water("minecraft:water")}. A use is a
     * {@link GlobalRef} of type int; the linker folds it to the group's id, which the pack's material mapping hands to
     * {@code vertex.entity} and uniforms such as {@code entityId} and {@code heldItemId}. {@code ids} are written as in the source:
     * {@code namespace:path}, {@code #namespace:tag}, and for blocks {@code [property=value,other=a|b]} after the id.
     * {@code number} is the id the source fixes with {@code = N}, null when the loader numbers the group.
     */
    public record Material(SymbolId id, MaterialKind kind, List<String> ids, @Nullable Integer number, AvelShaderLocation location) {
    }

    /**
     * A menu layer or pack setting attribute as written, such as {@code blend(add)} on a layer: {@code arguments} holds the
     * source text of each comma-separated argument, trimmed. The menu layer that owns their meaning interprets them.
     */
    public record Attribute(String name, List<String> arguments, AvelShaderLocation location) {
    }

    /** What a pass runs: scene geometry of a view, one fullscreen triangle, or a compute dispatch. */
    public enum PassKind { SCENE, FULLSCREEN, COMPUTE }

    /** Work group count of a compute pass. */
    public sealed interface Dispatch permits Dispatch.Groups, Dispatch.Texels, Dispatch.Indirect {
        record Groups(int x, int y, int z) implements Dispatch {
        }

        /**
         * One invocation per texel of {@code size}, rounded up to whole work groups of the compute local size: the size of
         * the resource named by {@code groups(resource)}, or the scaled render size of {@code scale(x, y)}.
         */
        record Texels(AvelGraphSize size, int localX, int localY, int localZ) implements Dispatch {
        }

        /** Group counts read from a storage buffer at a byte offset. */
        record Indirect(SymbolId buffer, long offset) implements Dispatch {
        }
    }

    /**
     * A frame pass; passes run in pack order. {@code condition} is the typed {@code when(...)} over specialized options and
     * dimensions, null without one; {@code entries} names its {@link Entry}s in stage order.
     * <p>
     * A {@code SCENE} pass draws {@code geometry} of {@code view}, or with {@code isDefaultGeometry} every class of its view
     * that no other pass draws; its classes may lie in several host segments. {@code geometry} is empty for other kinds and
     * with {@code isDefaultGeometry}; {@code view} is {@code "main"} unless a scene pass names another. {@code dispatch} is
     * set for {@code COMPUTE} passes alone, and {@code runsOnce} marks one that runs on the first frame of each pipeline
     * instance (after a load, resize or option change) instead of every frame; {@code viewport} is {@link AvelGraphViewport#FULL} unless a fullscreen pass
     * scales it. {@code blend} applies to every written target without an entry in {@code targetBlends}; {@code depthTest}
     * is {@link AvelGraphDepthTest#OFF} for passes that draw no scene. {@code mipmaps} lists targets whose mip chain is built
     * right before the pass. {@code writesScreen} marks a pass whose fragment entry writes {@code screen.color}.
     * <p>
     * What a pass reads and writes comes from reflection of the linked variant, which sees folded options and the interface
     * implementations a generic call reaches.
     */
    public record Pass(String name, PassKind kind, Expression condition, List<String> entries, Set<AvelGraphGeometry> geometry, boolean isDefaultGeometry, String view, Dispatch dispatch, boolean runsOnce, AvelGraphViewport viewport, AvelGraphBlend blend, Map<SymbolId, AvelGraphBlend> targetBlends, AvelGraphDepthTest depthTest, List<SymbolId> mipmaps, boolean writesScreen, AvelShaderLocation location) {
        public static final String MAIN_VIEW = "main";
    }

    /** Where a menu layer draws: over the screen background and under the controls, or over everything. */
    public enum LayerPlace { BACKGROUND, OVERLAY }

    /** How a menu layer meets the menu: alpha blending, its colour added by its alpha, or the menu darkened by it. */
    public enum LayerBlend { ALPHA, ADD, MULTIPLY }

    /** How a texture layer covers the screen: stretched, aspect kept and cropped, or one image pixel per GUI pixel. */
    public enum LayerFit { STRETCH, COVER, TILE }

    /** What a menu layer draws. */
    public sealed interface LayerFill permits LayerFill.Code, LayerFill.Gradient, LayerFill.Picture {
        /** The layer's fragment entry, named in {@link Layer#entries()}. */
        record Code() implements LayerFill {
        }

        /** ARGB colours of the top and bottom edge; equal for a single colour. */
        record Gradient(int top, int bottom) implements LayerFill {
        }

        /** A PNG of the pack, by path relative to the pack source root. */
        record Picture(String path, LayerFit fit) implements LayerFill {
        }
    }

    /**
     * A menu layer; {@code entries} holds its fragment entry for a {@link LayerFill.Code} layer and is empty otherwise.
     * {@code opacity} lies in 0 to 1; {@code pages} names the screens the layer shows on, empty for every screen.
     */
    public record Layer(String name, List<String> entries, LayerFill fill, LayerPlace place, LayerBlend blend, float opacity, List<String> pages, AvelShaderLocation location) {
    }

    /**
     * The option menu of a pack: theme colours by name ({@code accent}, {@code accentLight}, ...) as ARGB, the screens, the
     * profiles and the menu texts of every language. A pack with screens has one named {@link #MAIN_SCREEN}, the screen the
     * menu opens on; without screens the menu lists every option.
     */
    public record Menu(Map<String, Integer> colors, List<Screen> screens, List<Profile> profiles, List<Text> texts) {
        public static final String MAIN_SCREEN = "main";
        public static final Menu EMPTY = new Menu(Map.of(), List.of(), List.of(), List.of());

        /** The option values {@code profile} sets: its own over those of the profiles it extends. */
        public Map<SymbolId, Literal> values(Profile profile) {
            Map<SymbolId, Literal> values = new LinkedHashMap<>();
            for (Profile current = profile; current != null; current = this.profile(current.parent())) {
                for (Map.Entry<SymbolId, Literal> value : current.values().entrySet()) values.putIfAbsent(value.getKey(), value.getValue());
            }
            return values;
        }

        /** The profile named {@code name}, null for none. */
        public Profile profile(String name) {
            for (Profile profile : this.profiles) {
                if (profile.name().equals(name)) return profile;
            }
            return null;
        }
    }

    /** A screen of the option menu; {@code columns} is empty where the menu picks the column count. */
    public record Screen(String name, OptionalInt columns, List<ScreenItem> items, AvelShaderLocation location) {
    }

    /** A cell of a screen. */
    public sealed interface ScreenItem permits ScreenItem.OptionRow, ScreenItem.Link, ScreenItem.ProfileSwitch, ScreenItem.Gap, ScreenItem.Others {
        AvelShaderLocation location();

        record OptionRow(SymbolId option, AvelShaderLocation location) implements ScreenItem {
        }

        /** A button that opens another screen. */
        record Link(String screen, AvelShaderLocation location) implements ScreenItem {
        }

        record ProfileSwitch(AvelShaderLocation location) implements ScreenItem {
        }

        /** A blank cell that lines up the next items. */
        record Gap(AvelShaderLocation location) implements ScreenItem {
        }

        /** Every option no screen places. */
        record Others(AvelShaderLocation location) implements ScreenItem {
        }
    }

    /** A named set of option values; {@code parent} is the profile it extends, null for none. */
    public record Profile(String name, String parent, Map<SymbolId, Literal> values, AvelShaderLocation location) {
    }

    /**
     * A menu text of one language, such as {@code ru_ru}: {@code key} is a lang key of the menu ({@code option.SHADOWS},
     * {@code option.SHADOWS.comment}, {@code value.PIXEL_SHADOWS.0}, {@code prefix.X}, {@code suffix.X}, {@code screen.S},
     * {@code screen.S.comment}, {@code profile.P}, {@code profile.P.comment}, {@code profile.comment} for the profile switch) naming an option, value, screen or profile that exists.
     */
    public record Text(String language, String key, String text, AvelShaderLocation location) {
    }

    /** The core shader block of a mod shader, with its vertex and fragment entries. */
    public record CoreShader(List<String> entries, List<Attribute> attributes, AvelShaderLocation location) {
    }

    /**
     * How a resource is reached. A {@code TARGET} is sampled with {@link Resource#type()} and, in a fragment entry that
     * writes it, is also an output value of the type listed in {@link Entry#targets()}; a {@link GlobalRef} to a target
     * carries whichever of the two types the use needs. An {@code IMAGE} has an image type and may also be passed where a
     * sampler of the same dimension is expected ({@code texelFetch(image, ...)}); the {@link GlobalRef} then carries that
     * sampler type. A {@code STORAGE_BUFFER} or {@code UNIFORM_BLOCK} has a struct type whose fields are the members, reached
     * as {@link Field} of a {@link GlobalRef}. A {@code SHARED} variable is the work group memory of a compute stage; nothing
     * binds it, so the linker keeps it out of {@link AvelLinkedShader#resources()}.
     */
    public enum ResourceKind { TARGET, TEXTURE, IMAGE, STORAGE_BUFFER, UNIFORM_BLOCK, UNIFORM, SHARED }

    /** One size of a resource, used while {@code condition} holds; a null condition always holds. */
    public record Size(AvelGraphSize size, Expression condition) {
    }

    /** Layout and component type of a raw texture file, as in {@code pixel(RED, UNSIGNED_BYTE)}. */
    public record Pixels(String layout, String type) {
    }

    /**
     * A resource the host binds. {@code format} is the pixel format of a target, image or raw texture, such as
     * {@code RGBA16F}, and empty otherwise.
     * <p>
     * {@code sizes} are tried in order and the first whose condition holds wins; a target's list always ends with an
     * unconditional size. A buffer's sizes count elements of {@code stride} bytes; {@code stride} is 0 for other kinds.
     * Host textures and uniforms have no sizes. {@code clear} is what a frame starts with: {@link AvelGraphClear#KEEP} for
     * {@code keep}, {@link AvelGraphClear#DONT_CARE} for textures and uniforms. {@code hasMipmaps} and {@code isOutput} are
     * set on targets declared with {@code mipmaps} or {@code output}. {@code source} is a texture's file path or core shader
     * unit, or a uniform's CPU expression, and empty otherwise; {@code pixels} is null except for raw texture files.
     * {@code isExtern} marks an {@code extern uniform} of a host module, which keeps its declared name in GLSL because the
     * host writes it by that name; only such uniforms may be arrays. {@code surface} lists what a target's {@code surface(...)}
     * attribute stores in it and is empty for every other resource.
     */
    public record Resource(SymbolId id, ResourceKind kind, AvelShaderType type, String format, List<Size> sizes, AvelGraphClear clear, boolean hasMipmaps, boolean isOutput, long stride, String source, Pixels pixels, boolean isExtern, List<SurfaceChannel> surface, AvelShaderLocation location) {
    }

    /**
     * A value of the surface a draw writes. {@code keyword} is its name in {@code surface(...)}; a field takes between
     * {@code minimumComponents} and {@code maximumComponents} target components. The colour fields hold the colour of the
     * surface: {@code COLOR} lit and linear, {@code GAMMA_COLOR} lit and display encoded, {@code ALBEDO} unlit.
     */
    public enum SurfaceField {
        COLOR("color", 3, 4),
        GAMMA_COLOR("gamma_color", 3, 4),
        ALBEDO("albedo", 3, 4),
        NORMAL("normal", 3, 3),
        LIGHTMAP("lightmap", 2, 2),
        MATERIAL("material", 1, 1),
        EMISSION("emission", 1, 1),
        SPECULAR("specular", 1, 4);

        private final String keyword;
        private final int minimumComponents;
        private final int maximumComponents;

        SurfaceField(String keyword, int minimumComponents, int maximumComponents) {
            this.keyword = keyword;
            this.minimumComponents = minimumComponents;
            this.maximumComponents = maximumComponents;
        }

        public String keyword() {
            return this.keyword;
        }

        public int minimumComponents() {
            return this.minimumComponents;
        }

        public int maximumComponents() {
            return this.maximumComponents;
        }

        public boolean isColour() {
            return this == COLOR || this == GAMMA_COLOR || this == ALBEDO;
        }

        public static SurfaceField ofKeyword(String keyword) {
            for (SurfaceField field : values()) {
                if (field.keyword.equals(keyword)) return field;
            }
            return null;
        }
    }

    /** One {@code surface(...)} argument: {@code field} stored in {@code components}, distinct letters of {@code rgba}. */
    public record SurfaceChannel(SurfaceField field, String components) {
    }

    public enum Qualifier { NONE, CONST, IN, OUT, INOUT }

    /** A parameter or local variable; {@code slot} is unique within its function, so shadowing names never collide. */
    public record Local(int slot, String name, AvelShaderType type, Qualifier qualifier) {
    }

    /**
     * A function. A generic function lists its {@code typeParameters}; its body uses them as {@link AvelShaderType.Parameter}
     * types and every call names the type arguments, so a backend specializes one copy per distinct argument list.
     * {@code body} is null for an {@code extern} function of a host module, which the host's GLSL defines under {@code name}.
     */
    public record Function(SymbolId id, String name, List<AvelShaderType.Parameter> typeParameters, List<Local> parameters, AvelShaderType returnType, Block body, AvelShaderLocation location) {
    }

    public enum Stage { VERTEX, TESS_CONTROL, TESS_EVALUATION, GEOMETRY, FRAGMENT, COMPUTE }

    public enum Interpolation { SMOOTH, FLAT, NO_PERSPECTIVE }

    /** A value passed between stages; the entry's body reads and writes it through {@link LocalRef}s of {@code local}. */
    public record Interpolant(Local local, Interpolation interpolation, boolean isPatch) {
    }

    /** A target a fragment entry writes, at fragment output {@code location}, in the order of first write. */
    public record Output(SymbolId target, AvelShaderType type, int location) {
    }

    /**
     * One stage of a pass. {@code main} takes no parameters; {@code inputs} are locals bound before {@code main} runs and
     * {@code outputs} are locals {@code main} declares in its body. {@code localSize} holds the compute work group size
     * (three values) and is empty for other stages. {@code layout} holds the stage's primitive layout words in source order:
     * the patch size for tessellation control, the input layout for tessellation evaluation, and input primitive, output
     * primitive and most vertices for geometry.
     */
    public record Entry(String name, Stage stage, List<Interpolant> inputs, List<Interpolant> outputs, List<Output> targets, int[] localSize, Function main, List<String> layout) {
    }

    public sealed interface Expression {
        AvelShaderType type();

        AvelShaderLocation location();

        <R> R accept(Visitor<R> visitor);

        interface Visitor<R> {
            R visitLiteral(Literal expression);

            R visitLocalRef(LocalRef expression);

            R visitGlobalRef(GlobalRef expression);

            R visitBuiltinRef(BuiltinRef expression);

            R visitUnary(Unary expression);

            R visitBinary(Binary expression);

            R visitAssign(Assign expression);

            R visitConditional(Conditional expression);

            R visitCall(Call expression);

            R visitBuiltinCall(BuiltinCall expression);

            R visitConstruct(Construct expression);

            R visitConvert(Convert expression);

            R visitIndex(Index expression);

            R visitField(Field expression);

            R visitSwizzle(Swizzle expression);
        }
    }

    /** A scalar constant; {@code value} holds booleans as 0 or 1 and integers exactly. */
    public record Literal(AvelShaderType.Numeric type, double value, AvelShaderLocation location) implements Expression {
        public boolean booleanValue() {
            return this.value != 0.0;
        }

        public long integerValue() {
            return (long) this.value;
        }

        /** The value as a pack author writes it, which menu text keys such as {@code value.X.<value>} use. */
        public String spelling() {
            return switch (this.type.scalar()) {
                case BOOL -> Boolean.toString(this.booleanValue());
                case FLOAT -> new BigDecimal(Float.toString((float) this.value)).stripTrailingZeros().toPlainString();
                default -> Long.toString((long) this.value);
            };
        }

        @Override
        public <R> R accept(Expression.Visitor<R> visitor) {
            return visitor.visitLiteral(this);
        }
    }

    public record LocalRef(Local local, AvelShaderLocation location) implements Expression {
        @Override
        public AvelShaderType type() {
            return this.local.type();
        }

        @Override
        public <R> R accept(Expression.Visitor<R> visitor) {
            return visitor.visitLocalRef(this);
        }
    }

    /**
     * A constant, option, dimension or resource; {@code type} is the declared type, or for a target the view the use needs.
     * {@code age} counts frames back: 0 for the current contents, 1 for a target read through {@code previous(target)},
     * which binds last frame's contents as a texture of its own and is never written.
     */
    public record GlobalRef(SymbolId id, AvelShaderType type, int age, AvelShaderLocation location) implements Expression {
        @Override
        public <R> R accept(Expression.Visitor<R> visitor) {
            return visitor.visitGlobalRef(this);
        }
    }

    /**
     * A stage built-in in its AvelSL spelling: {@code position}, {@code vertex.uv0}, {@code fragment.coord},
     * {@code screen.uv}, {@code screen.color}, {@code compute.id}, {@code tess.coord}, {@code geometry.primitive} and the
     * rest of the stage tables.
     */
    public record BuiltinRef(String name, AvelShaderType type, AvelShaderLocation location) implements Expression {
        @Override
        public <R> R accept(Expression.Visitor<R> visitor) {
            return visitor.visitBuiltinRef(this);
        }
    }

    public enum UnaryOperator {
        NEGATE("-"), NOT("!"), BIT_NOT("~"), PRE_INCREMENT("++"), PRE_DECREMENT("--"), POST_INCREMENT("++"), POST_DECREMENT("--");

        public final String symbol;

        UnaryOperator(String symbol) {
            this.symbol = symbol;
        }

        public boolean isPostfix() {
            return this == POST_INCREMENT || this == POST_DECREMENT;
        }
    }

    public record Unary(UnaryOperator operator, Expression operand, AvelShaderType type, AvelShaderLocation location) implements Expression {
        @Override
        public <R> R accept(Expression.Visitor<R> visitor) {
            return visitor.visitUnary(this);
        }
    }

    public enum BinaryOperator {
        MULTIPLY("*"), DIVIDE("/"), MODULO("%"), ADD("+"), SUBTRACT("-"), SHIFT_LEFT("<<"), SHIFT_RIGHT(">>"),
        LESS("<"), LESS_EQUAL("<="), GREATER(">"), GREATER_EQUAL(">="), EQUAL("=="), NOT_EQUAL("!="),
        BIT_AND("&"), BIT_XOR("^"), BIT_OR("|"), AND("&&"), XOR("^^"), OR("||"), SEQUENCE(",");

        public final String symbol;

        BinaryOperator(String symbol) {
            this.symbol = symbol;
        }
    }

    /**
     * A binary operation. After checking both operands share a scalar type; a vector or matrix operand may meet a scalar
     * one ({@code vec3 * float}), and {@code MULTIPLY} of a matrix is the linear algebra product.
     */
    public record Binary(BinaryOperator operator, Expression left, Expression right, AvelShaderType type, AvelShaderLocation location) implements Expression {
        @Override
        public <R> R accept(Expression.Visitor<R> visitor) {
            return visitor.visitBinary(this);
        }
    }

    /** An assignment; {@code operator} is null for plain {@code =} and the arithmetic operator for {@code +=} and the rest. */
    public record Assign(BinaryOperator operator, Expression target, Expression value, AvelShaderType type, AvelShaderLocation location) implements Expression {
        @Override
        public <R> R accept(Expression.Visitor<R> visitor) {
            return visitor.visitAssign(this);
        }
    }

    public record Conditional(Expression condition, Expression whenTrue, Expression whenFalse, AvelShaderType type, AvelShaderLocation location) implements Expression {
        @Override
        public <R> R accept(Expression.Visitor<R> visitor) {
            return visitor.visitConditional(this);
        }
    }

    /**
     * A call of a function, or of an interface requirement through a type parameter. In the second case {@code function} is
     * {@code SymbolId(interfaceModule, "Interface.method")}, {@code typeArguments} holds exactly the receiver's type and the
     * first argument is the receiver; specialization replaces it with the implementing struct's function (see
     * {@link Requirement}).
     */
    public record Call(SymbolId function, List<AvelShaderType> typeArguments, List<Expression> arguments, AvelShaderType type, AvelShaderLocation location) implements Expression {
        @Override
        public <R> R accept(Expression.Visitor<R> visitor) {
            return visitor.visitCall(this);
        }
    }

    /** A call of a GLSL 4.5 built-in function by its GLSL name, with arguments already converted to one of its overloads. */
    public record BuiltinCall(String name, List<Expression> arguments, AvelShaderType type, AvelShaderLocation location) implements Expression {
        @Override
        public <R> R accept(Expression.Visitor<R> visitor) {
            return visitor.visitBuiltinCall(this);
        }
    }

    /** A constructor of a numeric, array or struct type with GLSL constructor semantics. */
    public record Construct(AvelShaderType type, List<Expression> arguments, AvelShaderLocation location) implements Expression {
        @Override
        public <R> R accept(Expression.Visitor<R> visitor) {
            return visitor.visitConstruct(this);
        }
    }

    /** An implicit conversion made explicit: {@code int} to {@code float}, {@code ivec3} to {@code vec3} and the like. */
    public record Convert(AvelShaderType type, Expression value, AvelShaderLocation location) implements Expression {
        @Override
        public <R> R accept(Expression.Visitor<R> visitor) {
            return visitor.visitConvert(this);
        }
    }

    public record Index(Expression base, Expression index, AvelShaderType type, AvelShaderLocation location) implements Expression {
        @Override
        public <R> R accept(Expression.Visitor<R> visitor) {
            return visitor.visitIndex(this);
        }
    }

    public record Field(Expression base, String name, AvelShaderType type, AvelShaderLocation location) implements Expression {
        @Override
        public <R> R accept(Expression.Visitor<R> visitor) {
            return visitor.visitField(this);
        }
    }

    /** A vector swizzle; {@code components} is spelled with {@code xyzw} whatever set the source used. */
    public record Swizzle(Expression base, String components, AvelShaderType type, AvelShaderLocation location) implements Expression {
        @Override
        public <R> R accept(Expression.Visitor<R> visitor) {
            return visitor.visitSwizzle(this);
        }
    }

    public sealed interface Statement {
        AvelShaderLocation location();

        <R> R accept(Visitor<R> visitor);

        interface Visitor<R> {
            R visitBlock(Block statement);

            R visitDeclare(Declare statement);

            R visitEvaluate(Evaluate statement);

            R visitIf(If statement);

            R visitFor(For statement);

            R visitWhile(While statement);

            R visitDoWhile(DoWhile statement);

            R visitSwitch(Switch statement);

            R visitReturn(Return statement);

            R visitDiscard(Discard statement);

            R visitBreak(Break statement);

            R visitContinue(Continue statement);
        }
    }

    public record Block(List<Statement> statements, AvelShaderLocation location) implements Statement {
        @Override
        public <R> R accept(Statement.Visitor<R> visitor) {
            return visitor.visitBlock(this);
        }
    }

    /** A local declaration; {@code initializer} is null when the source gives none. */
    public record Declare(Local local, Expression initializer, AvelShaderLocation location) implements Statement {
        @Override
        public <R> R accept(Statement.Visitor<R> visitor) {
            return visitor.visitDeclare(this);
        }
    }

    public record Evaluate(Expression expression, AvelShaderLocation location) implements Statement {
        @Override
        public <R> R accept(Statement.Visitor<R> visitor) {
            return visitor.visitEvaluate(this);
        }
    }

    /** {@code otherwise} is null without an {@code else}. */
    public record If(Expression condition, Statement then, Statement otherwise, AvelShaderLocation location) implements Statement {
        @Override
        public <R> R accept(Statement.Visitor<R> visitor) {
            return visitor.visitIf(this);
        }
    }

    /** {@code init} holds declarations or expression statements; {@code condition} and {@code update} are null when omitted. */
    public record For(List<Statement> init, Expression condition, Expression update, Statement body, AvelShaderLocation location) implements Statement {
        @Override
        public <R> R accept(Statement.Visitor<R> visitor) {
            return visitor.visitFor(this);
        }
    }

    public record While(Expression condition, Statement body, AvelShaderLocation location) implements Statement {
        @Override
        public <R> R accept(Statement.Visitor<R> visitor) {
            return visitor.visitWhile(this);
        }
    }

    public record DoWhile(Statement body, Expression condition, AvelShaderLocation location) implements Statement {
        @Override
        public <R> R accept(Statement.Visitor<R> visitor) {
            return visitor.visitDoWhile(this);
        }
    }

    /** A case group; {@code labels} are the constant {@code case} values, {@code isDefault} marks a {@code default:} among them. */
    public record Case(List<Literal> labels, boolean isDefault, List<Statement> statements) {
    }

    public record Switch(Expression selector, List<Case> cases, AvelShaderLocation location) implements Statement {
        @Override
        public <R> R accept(Statement.Visitor<R> visitor) {
            return visitor.visitSwitch(this);
        }
    }

    /** {@code value} is null in a void function. */
    public record Return(Expression value, AvelShaderLocation location) implements Statement {
        @Override
        public <R> R accept(Statement.Visitor<R> visitor) {
            return visitor.visitReturn(this);
        }
    }

    public record Discard(AvelShaderLocation location) implements Statement {
        @Override
        public <R> R accept(Statement.Visitor<R> visitor) {
            return visitor.visitDiscard(this);
        }
    }

    public record Break(AvelShaderLocation location) implements Statement {
        @Override
        public <R> R accept(Statement.Visitor<R> visitor) {
            return visitor.visitBreak(this);
        }
    }

    public record Continue(AvelShaderLocation location) implements Statement {
        @Override
        public <R> R accept(Statement.Visitor<R> visitor) {
            return visitor.visitContinue(this);
        }
    }
}

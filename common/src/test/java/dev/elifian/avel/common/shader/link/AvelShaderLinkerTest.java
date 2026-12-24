package dev.elifian.avel.common.shader.link;

import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.FLOAT;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.INT;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.VEC3;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.VEC4;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.assign;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.binary;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.block;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.branch;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.builtin;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.call;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.entry;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.evaluate;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.function;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.generic;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.global;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.integer;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.local;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.main;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.module;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.number;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.option;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.ref;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.resource;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.ret;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.shader.ir.AvelShaderIr.Binary;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.BinaryOperator;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Block;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Call;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Construct;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Declare;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Evaluate;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Function;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interface;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Local;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Requirement;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ResourceKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Return;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Stage;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Statement;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Parameter;
import dev.elifian.avel.common.shader.type.AvelShaderType.Struct;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class AvelShaderLinkerTest {
    private static final String ENTRY = "pass/grade/fragment";

    private static AvelLinkedShader link(AvelShaderSpecialization specialization, AvelShaderModule... modules) {
        return AvelShaderLinker.link(List.of(modules), ENTRY, specialization);
    }

    private static AvelShaderModule withMain(Function main, Function... functions) {
        return module("pack").functions(functions).entries(entry(ENTRY, Stage.FRAGMENT, List.of(), List.of(), List.of(), main)).build();
    }

    private static List<String> functionIds(AvelLinkedShader linked) {
        return linked.functions().stream().map(function -> function.id().toString()).toList();
    }

    @Test
    void keepsOnlyReachedFunctionsWithCalleesFirst() {
        Function leaf = function("pack", "leaf", FLOAT, List.of(), ret(number(1)));
        Function middle = function("pack", "middle", FLOAT, List.of(), ret(call(leaf)));
        Function unused = function("pack", "unused", FLOAT, List.of(), ret(number(2)));
        AvelLinkedShader linked = link(AvelShaderSpecialization.DEFAULTS, withMain(main("pack", evaluate(call(middle))), leaf, middle, unused));
        assertEquals(List.of("pack:leaf()", "pack:middle()"), functionIds(linked));
        assertEquals("leaf", linked.name(new SymbolId("pack", "leaf()")));
    }

    @Test
    void instantiatesGenericFunctionOncePerTypeArgument() {
        Parameter type = new Parameter("T", List.of());
        Local value = local(0, "value", type);
        Function twice = generic("pack", "twice", List.of(type), type, List.of(value), ret(binary(BinaryOperator.ADD, ref(value), ref(value), type)));
        Call onFloat = new Call(twice.id(), List.of(FLOAT), List.of(number(1)), FLOAT, AvelShaderTestIr.AT);
        Call onVector = new Call(twice.id(), List.of(VEC3), List.of(new Construct(VEC3, List.of(number(1)), AvelShaderTestIr.AT)), VEC3, AvelShaderTestIr.AT);
        Call again = new Call(twice.id(), List.of(FLOAT), List.of(number(2)), FLOAT, AvelShaderTestIr.AT);
        AvelLinkedShader linked = link(AvelShaderSpecialization.DEFAULTS, withMain(main("pack", evaluate(onFloat), evaluate(onVector), evaluate(again)), twice));
        assertEquals(2, linked.functions().size());
        Function vectorInstance = linked.functions().get(1);
        assertEquals(VEC3, vectorInstance.returnType());
        assertEquals(VEC3, vectorInstance.parameters().get(0).type());
        assertEquals("twice_float", linked.name(linked.functions().get(0).id()));
        assertEquals("twice_vec3", linked.name(vectorInstance.id()));
        Call linkedCall = (Call) ((Evaluate) linked.entry().main().body().statements().get(2)).expression();
        assertEquals(linked.functions().get(0).id(), linkedCall.function());
    }

    @Test
    void resolvesInterfaceCallToTheReceiverImplementation() {
        Struct circle = new Struct("shapes", "Circle", List.of(new AvelShaderType.Field("radius", FLOAT)), List.of("shapes:Shape"));
        Local self = local(0, "this", circle);
        Function area = function("shapes", "Circle.area", FLOAT, List.of(self), ret(binary(BinaryOperator.MULTIPLY, number(3.14), AvelShaderTestIr.field(ref(self), "radius", FLOAT), FLOAT)));
        Interface shape = new Interface(new SymbolId("shapes", "Shape"), List.of(new Requirement("area", List.of(), FLOAT)), AvelShaderTestIr.AT);
        AvelShaderModule shapes = module("shapes").structs(circle).interfaces(shape).functions(area).build();
        Construct receiver = new Construct(circle, List.of(number(2)), AvelShaderTestIr.AT);
        Call viaInterface = new Call(new SymbolId("shapes", "Shape.area()"), List.of(circle), List.of(receiver), FLOAT, AvelShaderTestIr.AT);
        AvelLinkedShader linked = link(AvelShaderSpecialization.DEFAULTS, shapes, withMain(main("pack", evaluate(viaInterface))));
        assertEquals(List.of("shapes:Circle.area()"), functionIds(linked));
        assertEquals(List.of(circle), linked.structs());
        Call resolved = (Call) ((Evaluate) linked.entry().main().body().statements().get(0)).expression();
        assertEquals(new SymbolId("shapes", "Circle.area()"), resolved.function());
        assertTrue(linked.variantKey().modules().contains("shapes@hash-shapes"));
    }

    @Test
    void reportsRecursionWithTheCycle() {
        SymbolId pingId = new SymbolId("pack", "ping()");
        Function pong = function("pack", "pong", FLOAT, List.of(), ret(new Call(pingId, List.of(), List.of(), FLOAT, AvelShaderTestIr.AT)));
        Function ping = function("pack", "ping", FLOAT, List.of(), ret(call(pong)));
        AvelShaderLinkException exception = assertThrows(AvelShaderLinkException.class, () -> link(AvelShaderSpecialization.DEFAULTS, withMain(main("pack", evaluate(call(ping))), ping, pong)));
        assertTrue(exception.problems().get(0).message().contains("pack:ping() -> pack:pong() -> pack:ping()"), exception.problems().toString());
    }

    @Test
    void foldsConstantOptionsAndDropsDeadBranchesWithTheirCalls() {
        Option quality = option("pack", "QUALITY", integer(1), false, integer(1), integer(2), integer(3));
        Option strength = option("pack", "STRENGTH", number(0.5), false);
        Function expensive = function("pack", "expensive", FLOAT, List.of(), ret(global(strength.id(), FLOAT)));
        Function cheap = function("pack", "cheap", FLOAT, List.of(), ret(number(0)));
        Statement choice = branch(binary(BinaryOperator.GREATER, global(quality.id(), INT), integer(2), AvelShaderTestIr.BOOL), block(evaluate(call(expensive))), block(evaluate(call(cheap))));
        AvelShaderModule pack = module("pack").options(quality, strength).functions(expensive, cheap).entries(entry(ENTRY, Stage.FRAGMENT, List.of(), List.of(), List.of(), main("pack", choice))).build();

        AvelLinkedShader low = link(AvelShaderSpecialization.DEFAULTS, pack);
        assertEquals(List.of("pack:cheap()"), functionIds(low));
        assertEquals(List.of("pack:QUALITY=1"), low.variantKey().options());
        Block taken = assertInstanceOf(Block.class, low.entry().main().body().statements().get(0));
        assertInstanceOf(Evaluate.class, taken.statements().get(0));

        AvelLinkedShader high = link(new AvelShaderSpecialization(Map.of(quality.id(), integer(3)), Set.of(), null), pack);
        assertEquals(List.of("pack:expensive()"), functionIds(high));
        assertEquals(List.of("pack:QUALITY=3", "pack:STRENGTH=0.5"), high.variantKey().options());
        Literal folded = (Literal) ((Return) high.functions().get(0).body().statements().get(0)).value();
        assertEquals(0.5, folded.value());
    }

    @Test
    void foldsArithmeticWithGlslIntegerSemantics() {
        Option base = option("pack", "BASE", integer(Integer.MAX_VALUE), false);
        Local sum = local(0, "sum", INT);
        Local quotient = local(1, "quotient", INT);
        Function main = main("pack", AvelShaderTestIr.declare(sum, binary(BinaryOperator.ADD, global(base.id(), INT), integer(1), INT)), AvelShaderTestIr.declare(quotient, binary(BinaryOperator.DIVIDE, integer(7), binary(BinaryOperator.SUBTRACT, integer(1), integer(1), INT), INT)));
        AvelShaderModule pack = module("pack").options(base).entries(entry(ENTRY, Stage.FRAGMENT, List.of(), List.of(), List.of(), main)).build();
        List<Statement> body = link(AvelShaderSpecialization.DEFAULTS, pack).entry().main().body().statements();
        Literal wrapped = (Literal) ((Declare) body.get(0)).initializer();
        assertEquals(Integer.MIN_VALUE, wrapped.integerValue());
        assertInstanceOf(Binary.class, ((Declare) body.get(1)).initializer());
    }

    @Test
    void variantKeyHoldsOnlyFoldedOptionsTheEntryReads() {
        Option used = option("pack", "USED", number(1), false);
        Option unused = option("pack", "UNUSED", number(2), false);
        Option live = option("pack", "LIVE", number(3), true);
        Option special = option("pack", "SPECIAL", integer(4), false);
        Function main = main("pack", evaluate(global(used.id(), FLOAT)), evaluate(global(live.id(), FLOAT)), evaluate(global(special.id(), INT)));
        AvelShaderModule pack = module("pack").options(used, unused, live, special).entries(entry(ENTRY, Stage.FRAGMENT, List.of(), List.of(), List.of(), main)).build();
        AvelLinkedShader linked = link(new AvelShaderSpecialization(Map.of(), Set.of(special.id()), null), pack);
        assertEquals(List.of("pack:SPECIAL=spec", "pack:USED=1.0"), linked.variantKey().options());
        assertEquals(List.of(AvelOptionMode.LIVE, AvelOptionMode.SPECIALIZATION), linked.options().stream().map(AvelLinkedShader.LinkedOption::mode).toList());
        assertEquals(ENTRY + "|pack@hash-pack|pack:SPECIAL=spec,pack:USED=1.0", linked.variantKey().toString());
    }

    @Test
    void layerEntriesReadEveryOptionLive() {
        Option strength = option("pack", "STRENGTH", number(0.5), false);
        String layer = "layer/menu/fragment";
        AvelShaderModule pack = module("pack").options(strength).entries(entry(layer, Stage.FRAGMENT, List.of(), List.of(), List.of(), main("pack", evaluate(global(strength.id(), FLOAT))))).build();
        AvelLinkedShader linked = AvelShaderLinker.link(List.of(pack), layer, AvelShaderSpecialization.DEFAULTS);
        assertEquals(AvelOptionMode.LIVE, linked.options().get(0).mode());
        assertEquals(List.of(), linked.variantKey().options());
    }

    @Test
    void rejectsSpecializationValuesTheOptionDoesNotAllow() {
        Option quality = option("pack", "QUALITY", integer(1), false, integer(1), integer(2));
        AvelShaderModule pack = module("pack").options(quality).entries(entry(ENTRY, Stage.FRAGMENT, List.of(), List.of(), List.of(), main("pack"))).build();
        assertThrows(IllegalArgumentException.class, () -> link(new AvelShaderSpecialization(Map.of(quality.id(), integer(5)), Set.of(), null), pack));
        assertThrows(IllegalArgumentException.class, () -> link(new AvelShaderSpecialization(Map.of(new SymbolId("pack", "MISSING"), integer(1)), Set.of(), null), pack));
    }

    @Test
    void namesAvoidGlslKeywordsAndKeepDistinctSymbolsApart() {
        Function input = function("pack", "input", FLOAT, List.of(), ret(number(1)));
        Function other = function("other", "input", FLOAT, List.of(), ret(number(2)));
        AvelShaderModule pack = module("pack").functions(input).entries(entry(ENTRY, Stage.FRAGMENT, List.of(), List.of(), List.of(), main("pack", evaluate(call(input)), evaluate(call(other))))).build();
        AvelLinkedShader linked = link(AvelShaderSpecialization.DEFAULTS, pack, module("other").functions(other).build());
        String first = linked.name(input.id());
        String second = linked.name(other.id());
        assertTrue(!AvelShaderNames.isReserved(first) && !AvelShaderNames.isReserved(second), first + " " + second);
        assertTrue(!first.equals(second));
    }

    @Test
    void programStagesShareInterfaceNamesAndKeepTheirOwnFunctionNames() {
        Resource otherTime = resource("other", "time", ResourceKind.UNIFORM, FLOAT, "");
        Resource packTime = resource("pack", "time", ResourceKind.UNIFORM, FLOAT, "");
        Function helper = function("other", "time_2", FLOAT, List.of(), ret(number(1)));
        Function vertexMain = main("pack", evaluate(assign(builtin("position", VEC4), AvelShaderTestIr.construct(VEC4, global(otherTime.id(), FLOAT)))));
        Function fragmentMain = main("pack", evaluate(binary(BinaryOperator.ADD, global(packTime.id(), FLOAT), binary(BinaryOperator.ADD, global(otherTime.id(), FLOAT), call(helper), FLOAT), FLOAT)));
        AvelShaderModule other = module("other").resources(otherTime).functions(helper).build();
        AvelShaderModule pack = module("pack").resources(packTime).entries(entry("pass/grade/vertex", Stage.VERTEX, List.of(), List.of(), List.of(), vertexMain), entry(ENTRY, Stage.FRAGMENT, List.of(), List.of(), List.of(), fragmentMain)).build();
        List<AvelLinkedShader> program = AvelShaderLinker.link(List.of(other, pack), List.of("pass/grade/vertex", ENTRY), AvelShaderSpecialization.DEFAULTS);
        assertEquals("time", program.get(0).name(otherTime.id()));
        assertEquals("time", program.get(1).name(otherTime.id()));
        assertEquals("time_2", program.get(1).name(packTime.id()));
        assertEquals("time_2_2", program.get(1).name(helper.id()));
        AvelLinkedShader alone = link(AvelShaderSpecialization.DEFAULTS, other, pack);
        assertEquals("time", alone.name(packTime.id()));
    }
}

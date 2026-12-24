package dev.elifian.avel.common.shader.check;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import dev.elifian.avel.common.shader.ir.AvelShaderIr;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.syntax.AvelShaderProblem;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** In-memory modules for checker tests and a search over checked IR. */
final class AvelShaderTesting {
    final Map<String, String> files = new HashMap<>();
    final AvelShaderSession session = new AvelShaderSession(this.files::get, List.of());

    AvelShaderTesting file(String path, String source) {
        this.files.put(path, source);
        return this;
    }

    AvelShaderSession.Result check(String root) {
        return this.session.check(root);
    }

    /** Checks a single module that must have no problems. */
    static AvelShaderModule clean(String source) {
        AvelShaderSession.Result result = new AvelShaderTesting().file("main.avsl", source).check("main.avsl");
        if (!result.isClean()) fail("unexpected problems: " + describe(result.problems()));
        return result.modules().get("main.avsl");
    }

    /** Checks a single module and returns its problems as {@code line: message}. */
    static List<String> problems(String source) {
        return describe(new AvelShaderTesting().file("main.avsl", source).check("main.avsl").problems());
    }

    static List<String> describe(List<AvelShaderProblem> problems) {
        List<String> lines = new ArrayList<>();
        for (AvelShaderProblem problem : problems) lines.add(problem.location().line() + ": " + problem.message());
        return lines;
    }

    static AvelShaderIr.Function function(AvelShaderModule module, String name) {
        AvelShaderIr.Function found = null;
        for (AvelShaderIr.Function function : module.functions()) {
            if (function.name().equals(name)) found = function;
        }
        if (found == null) fail("no function " + name);
        return found;
    }

    static <T> List<T> all(Object root, Class<T> type) {
        List<T> found = new ArrayList<>();
        collect(root, type, found);
        return found;
    }

    static <T> T only(Object root, Class<T> type) {
        List<T> found = all(root, type);
        assertEquals(1, found.size(), () -> "expected one " + type.getSimpleName() + " in " + root);
        return found.get(0);
    }

    private static <T> void collect(Object node, Class<T> type, List<T> found) {
        if (node == null) return;
        if (type.isInstance(node)) found.add(type.cast(node));
        if (node instanceof List<?> list) {
            for (Object element : list) collect(element, type, found);
            return;
        }
        if (!node.getClass().isRecord() || !node.getClass().getName().contains("AvelShaderIr")) return;
        for (RecordComponent component : node.getClass().getRecordComponents()) {
            try {
                collect(component.getAccessor().invoke(node), type, found);
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException(exception);
            }
        }
    }
}

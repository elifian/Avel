package dev.elifian.avel.common.baseline.graph;

import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.runtime.program.AvelIrisFacts;
import dev.elifian.avel.common.runtime.program.AvelTransformCompiler;
import dev.elifian.avel.common.runtime.texture.AvelCustomTextureSlots;
import dev.elifian.avel.common.runtime.texture.AvelPackTextures;
import dev.elifian.avel.common.runtime.texture.target.AvelTargetSettings;
import dev.elifian.avel.common.runtime.uniform.AvelCustomUniforms;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Executor with no GPU behind it, so the runtime's own constructors can parse settings. Capabilities answer yes, sizes
 * answer the largest value a pack could ask for, every object it hands out is another stub. A value that depends on
 * real hardware (format substitution, sampler activity, texture decoding) is therefore the optimistic one.
 */
public final class AvelStubExecutor implements InvocationHandler {
    static final int MAX_TEXTURE_SIZE = 16384;

    private final Map<Class<?>, Object> stubs = new HashMap<>();
    private final String version;

    private AvelStubExecutor(int maxGlslVersion) {
        this.version = maxGlslVersion / 100 + "." + maxGlslVersion / 10 % 10;
    }

    /** Runtime facts of a pack as a driver of this GLSL version sees them, with no pack texture files decoded. */
    public static AvelIrisFacts irisFacts(AvelPack pack, AvelGbufferLayout gbuffer, int maxGlslVersion) {
        ChaosGpuExecutor executor = (ChaosGpuExecutor) new AvelStubExecutor(maxGlslVersion).stub(ChaosGpuExecutor.class);
        AvelTargetSettings settings = AvelTargetSettings.of(executor, pack, MAX_TEXTURE_SIZE, problem -> {});
        AvelCustomTextureSlots customTextures = new AvelCustomTextureSlots(pack, AvelPackTextures.NONE, problem -> {});
        AvelCustomUniforms customUniforms = new AvelCustomUniforms(pack.properties(), List.of());
        AvelTransformCompiler compiler = new AvelTransformCompiler(executor, Runnable::run, customUniforms.declarations(), settings.constantOverrides(), gbuffer, false, null);
        return new AvelIrisFacts(pack, settings, customTextures, customUniforms, compiler);
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] arguments) {
        Class<?> type = method.getReturnType();
        if (method.getDeclaringClass() == Object.class) {
            return switch (method.getName()) {
                case "equals" -> proxy == arguments[0];
                case "hashCode" -> System.identityHashCode(proxy);
                default -> "stub";
            };
        }
        if (method.getName().equals("maxTextureSize")) return MAX_TEXTURE_SIZE;
        if (method.getName().equals("version")) return this.version;
        if (type == boolean.class) return true;
        if (type == int.class) return 1;
        if (type == long.class) return 1L;
        if (type == float.class) return 1.0f;
        if (type == double.class) return 1.0;
        if (type == String.class) return "stub";
        if (type == void.class || !type.isInterface()) return null;
        return stub(type);
    }

    private Object stub(Class<?> type) {
        return this.stubs.computeIfAbsent(type, key -> Proxy.newProxyInstance(key.getClassLoader(), new Class<?>[] {key}, this));
    }
}

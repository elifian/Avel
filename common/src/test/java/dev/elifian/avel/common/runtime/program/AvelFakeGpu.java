package dev.elifian.avel.common.runtime.program;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPendingPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * An executor that records the pipelines it is asked to compile and links them when a test says so, failing those it
 * names. Every other call returns a default value; nothing touches a GPU.
 */
public final class AvelFakeGpu implements InvocationHandler {
    public final List<Pending> started = new ArrayList<>();
    public final ChaosGpuExecutor executor = (ChaosGpuExecutor) Proxy.newProxyInstance(ChaosGpuExecutor.class.getClassLoader(), new Class<?>[] {ChaosGpuExecutor.class}, this);
    private final ChaosGpuRenderPass renderPass = (ChaosGpuRenderPass) Proxy.newProxyInstance(ChaosGpuRenderPass.class.getClassLoader(), new Class<?>[] {ChaosGpuRenderPass.class}, AvelFakeGpu::defaultValue);
    /** Compile log of the pipelines that fail; null links them. */
    public @Nullable String failure;
    /** Label of the only pipeline that fails, or null for every pipeline started while failure is set. */
    public @Nullable String failingLabel;
    public boolean isReadyAtOnce;

    public List<String> labels() {
        List<String> labels = new ArrayList<>();
        for (Pending pending : this.started) labels.add(pending.descriptor.label());
        return labels;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] arguments) {
        switch (method.getName()) {
            case "name":
                return "opengl";
            case "version":
                return "4.6.0 fake";
            case "beginPipeline":
                ChaosGpuPipelineDescriptor descriptor = (ChaosGpuPipelineDescriptor) arguments[0];
                boolean fails = this.failingLabel == null || this.failingLabel.equals(descriptor.label());
                Pending pending = new Pending(descriptor, fails ? this.failure : null);
                pending.isReady = this.isReadyAtOnce;
                this.started.add(pending);
                return pending;
            case "beginRenderPass":
                return this.renderPass;
            default:
                return defaultValue(proxy, method, arguments);
        }
    }

    public static final class Pending implements ChaosGpuPendingPipeline, InvocationHandler {
        public final ChaosGpuPipelineDescriptor descriptor;
        public boolean isReady;
        private final @Nullable String failure;
        private final ChaosGpuPipeline pipeline = (ChaosGpuPipeline) Proxy.newProxyInstance(ChaosGpuPipeline.class.getClassLoader(), new Class<?>[] {ChaosGpuPipeline.class}, this);
        private boolean isClosed;

        private Pending(ChaosGpuPipelineDescriptor descriptor, @Nullable String failure) {
            this.descriptor = descriptor;
            this.failure = failure;
        }

        public boolean isClosed() {
            return this.isClosed;
        }

        @Override
        public boolean isReady() {
            return this.isReady;
        }

        @Override
        public ChaosGpuPipeline finish() {
            if (this.failure != null) throw new IllegalStateException(this.failure);
            return this.pipeline;
        }

        @Override
        public void cancel() {
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] arguments) {
            switch (method.getName()) {
                case "close":
                    this.isClosed = true;
                    return null;
                case "isCompute":
                    return this.descriptor.compute() != null;
                case "uniform":
                    return 2;
                case "uniformNames":
                    return List.of();
                default:
                    return defaultValue(proxy, method, arguments);
            }
        }
    }

    private static @Nullable Object defaultValue(Object proxy, Method method, Object[] arguments) {
        if (method.getDeclaringClass() == Object.class) {
            return switch (method.getName()) {
                case "equals" -> proxy == arguments[0];
                case "hashCode" -> System.identityHashCode(proxy);
                default -> "fake";
            };
        }
        Class<?> type = method.getReturnType();
        if (type == boolean.class) return true;
        if (type == int.class) return 1;
        if (type == long.class) return 1L;
        if (type == float.class) return 1.0f;
        if (type == String.class) return "fake";
        return null;
    }
}

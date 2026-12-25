package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.Avel;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPendingPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Function;
import org.jetbrains.annotations.Nullable;

/**
 * One pipeline built without blocking the render thread: shader text made on a background executor, then linked
 * through {@code ChaosGpuExecutor.beginPipeline}. Render thread only. A failure is logged, described once with the pack
 * location the driver message points at, and finishes as null.
 *
 * @param <S> shader text of the program before linking
 * @param <T> variant made from the linked pipeline
 */
public final class AvelPipelineCompile<S, T> {
    private static final String TRUNCATION_MARK = " …";

    private final String label;
    private final @Nullable CompletableFuture<S> text;
    private final @Nullable Linker<S, T> linker;
    private @Nullable Link<T> link;
    private @Nullable String failure;

    AvelPipelineCompile(String label, CompletableFuture<S> text, Linker<S, T> linker) {
        this.label = label;
        this.text = text;
        this.linker = linker;
    }

    private AvelPipelineCompile(String label, String failure) {
        this.label = label;
        this.text = null;
        this.linker = null;
        this.failure = failure;
    }

    /** A compile that cannot start; {@code reason} becomes the failure after the label. */
    static <S, T> AvelPipelineCompile<S, T> failed(String label, String reason) {
        return new AvelPipelineCompile<>(label, label + ": " + reason);
    }

    public boolean isReady() {
        if (this.failure == null && this.link == null) {
            if (!this.text.isDone()) return false;
            this.startLink();
        }
        return this.failure != null || this.link.pipeline().isReady();
    }

    /** Blocks until the pipeline links; null when it failed, {@link #failure()} then describes why. */
    public @Nullable T finish() {
        if (this.failure == null && this.link == null) this.startLink();
        if (this.failure != null) return null;
        ChaosGpuPipeline linked;
        try {
            linked = this.link.pipeline().finish();
        } catch (RuntimeException exception) {
            return this.fail(exception, this.linkedText());
        }
        try {
            return this.link.variant().apply(linked);
        } catch (RuntimeException exception) {
            linked.close();
            return this.fail(exception, this.linkedText());
        }
    }

    /** Problem line for the pack, set once {@link #finish()} returned null. */
    public @Nullable String failure() {
        return this.failure;
    }

    public void cancel() {
        if (this.link != null) this.link.pipeline().cancel();
        else if (this.text != null) this.text.cancel(false);
    }

    private void startLink() {
        try {
            this.link = this.linker.begin(this.text.join());
        } catch (CompletionException exception) {
            this.fail(exception.getCause() instanceof RuntimeException cause ? cause : exception, null);
        } catch (RuntimeException exception) {
            this.fail(exception, this.linkedText());
        }
    }

    private @Nullable S linkedText() {
        boolean isMade = this.text.isDone() && !this.text.isCompletedExceptionally();
        return isMade ? this.text.join() : null;
    }

    private @Nullable T fail(RuntimeException exception, @Nullable S madeText) {
        Avel.LOGGER.error("Cannot build {}", this.label, exception);
        String message = firstLine(exception);
        this.failure = this.label + ": " + (madeText == null ? message : this.linker.explain(madeText, message));
        return null;
    }

    private static String firstLine(Throwable throwable) {
        String message = throwable.getMessage() == null ? throwable.toString() : throwable.getMessage();
        int newline = message.indexOf('\n');
        return newline < 0 ? message : message.substring(0, newline) + TRUNCATION_MARK;
    }

    interface Linker<S, T> {
        Link<T> begin(S text);

        /** The driver message with the pack file and line it points at, when the text knows them. */
        String explain(S text, String message);
    }

    record Link<T>(ChaosGpuPendingPipeline pipeline, Function<ChaosGpuPipeline, T> variant) {
    }
}

package dev.elifian.chaoslumen.common.profiler.record;

import dev.elifian.chaoslumen.common.ChaosLumen;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

final class LumenProfileWriter {
    private final ExecutorService io = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "ChaosLumen profile writer");
        thread.setDaemon(true);
        return thread;
    });
    private final Path file;
    private OutputStream output;
    private boolean hasFailed;

    LumenProfileWriter(Path file) {
        this.file = file;
        this.io.execute(this::open);
    }

    void submit(byte[] chunk) {
        this.io.execute(() -> write(chunk));
    }

    void close(Runnable afterWrite) {
        this.io.execute(() -> {
            if (this.output != null) {
                try {
                    this.output.close();
                } catch (IOException exception) {
                    fail(exception);
                }
            }
            if (!this.hasFailed) {
                afterWrite.run();
            }
        });
        this.io.shutdown();
    }

    private void open() {
        try {
            Files.createDirectories(this.file.getParent());
            this.output = new DeflaterOutputStream(new BufferedOutputStream(Files.newOutputStream(this.file)),
                    new Deflater(Deflater.BEST_SPEED), true);
        } catch (IOException exception) {
            fail(exception);
        }
    }

    private void write(byte[] chunk) {
        if (this.output == null) {
            return;
        }
        try {
            this.output.write(chunk);
            this.output.flush();
        } catch (IOException exception) {
            fail(exception);
        }
    }

    private void fail(IOException exception) {
        if (!this.hasFailed) {
            this.hasFailed = true;
            ChaosLumen.LOGGER.error("Cannot write ChaosLumen profile {}", this.file, exception);
        }
        this.output = null;
    }
}

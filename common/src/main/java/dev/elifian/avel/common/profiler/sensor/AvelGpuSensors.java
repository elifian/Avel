package dev.elifian.avel.common.profiler.sensor;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class AvelGpuSensors {
    public static final int UNAVAILABLE = -1;
    private static final long SAMPLE_PERIOD_MILLIS = 1000L;
    private static final AvelGpuSensorSource NO_SENSORS = () -> Reading.NONE;

    private static volatile Reading latest = Reading.NONE;
    private static volatile AvelGpuSensorSource source;
    private static ScheduledExecutorService sampler;

    private AvelGpuSensors() {
    }

    public static synchronized void start(String gpuName) {
        if (sampler != null) return;
        sampler = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "Avel GPU sensors");
            thread.setDaemon(true);
            return thread;
        });
        sampler.scheduleAtFixedRate(() -> latest = source(gpuName).read(), 0L, SAMPLE_PERIOD_MILLIS, TimeUnit.MILLISECONDS);
    }

    public static synchronized void stop() {
        if (sampler != null) {
            sampler.shutdownNow();
            sampler = null;
        }
    }

    public static Reading latest() {
        return latest;
    }

    private static AvelGpuSensorSource source(String gpuName) {
        if (source == null) {
            AvelGpuSensorSource nvidia = AvelNvidiaSensors.open(gpuName);
            AvelGpuSensorSource amd = nvidia == null ? AvelAmdSensors.open() : null;
            source = nvidia != null ? nvidia : amd != null ? amd : NO_SENSORS;
        }
        return source;
    }

    public record Reading(int temperature, int hotspot, int load) {
        static final Reading NONE = new Reading(UNAVAILABLE, UNAVAILABLE, UNAVAILABLE);
    }
}

package dev.elifian.avel.common.profiler.sensor;

import com.sun.jna.Platform;
import dev.elifian.avel.common.profiler.sensor.AvelGpuSensors.Reading;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

final class AvelAmdSensors implements AvelGpuSensorSource {
    private static final Path DRM = Path.of("/sys/class/drm");
    private static final String AMD_VENDOR = "0x1002";
    private static final String CARD_PATTERN = "card\\d+";
    private static final String EDGE_LABEL = "edge";
    private static final String JUNCTION_LABEL = "junction";
    private static final String LABEL_SUFFIX = "_label";
    private static final String INPUT_SUFFIX = "_input";
    private static final int MILLIDEGREES = 1000;

    private final Path busyPercent;
    private final Path edge;
    private final Path junction;

    private AvelAmdSensors(Path busyPercent, Path edge, Path junction) {
        this.busyPercent = busyPercent;
        this.edge = edge;
        this.junction = junction;
    }

    static AvelAmdSensors open() {
        if (!Platform.isLinux()) return null;
        List<Path> devices = list(DRM)
                .stream()
                .filter(card -> card.getFileName().toString().matches(CARD_PATTERN))
                .map(card -> card.resolve("device"))
                .filter(device -> AMD_VENDOR.equals(readLine(device.resolve("vendor"))) && Files.exists(device.resolve("gpu_busy_percent")))
                .toList();
        if (devices.size() != 1) return null;
        Path device = devices.get(0);
        Path edge = null;
        Path junction = null;
        for (Path hwmon : list(device.resolve("hwmon"))) {
            for (Path label : list(hwmon)) {
                String name = label.getFileName().toString();
                if (!name.endsWith(LABEL_SUFFIX)) continue;
                Path input = hwmon.resolve(name.substring(0, name.length() - LABEL_SUFFIX.length()) + INPUT_SUFFIX);
                String sensor = readLine(label);
                if (EDGE_LABEL.equals(sensor)) edge = input;
                else if (JUNCTION_LABEL.equals(sensor)) junction = input;
            }
        }
        return new AvelAmdSensors(device.resolve("gpu_busy_percent"), edge, junction);
    }

    @Override
    public Reading read() {
        return new Reading(celsius(this.edge), celsius(this.junction), readInt(this.busyPercent));
    }

    private static int celsius(Path input) {
        int millidegrees = input == null ? AvelGpuSensors.UNAVAILABLE : readInt(input);
        return millidegrees == AvelGpuSensors.UNAVAILABLE ? AvelGpuSensors.UNAVAILABLE : millidegrees / MILLIDEGREES;
    }

    private static int readInt(Path file) {
        String line = readLine(file);
        return line == null ? AvelGpuSensors.UNAVAILABLE : Integer.parseInt(line);
    }

    private static String readLine(Path file) {
        try {
            return Files.readString(file).trim();
        } catch (IOException unreadable) {
            return null;
        }
    }

    private static List<Path> list(Path directory) {
        try (Stream<Path> entries = Files.list(directory)) {
            return entries.toList();
        } catch (IOException unreadable) {
            return List.of();
        }
    }
}

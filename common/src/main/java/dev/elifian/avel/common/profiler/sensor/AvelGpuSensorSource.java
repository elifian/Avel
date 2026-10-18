package dev.elifian.avel.common.profiler.sensor;

import dev.elifian.avel.common.profiler.sensor.AvelGpuSensors.Reading;

interface AvelGpuSensorSource {
    Reading read();
}

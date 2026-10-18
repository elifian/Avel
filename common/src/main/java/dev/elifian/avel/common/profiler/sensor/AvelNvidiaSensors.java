package dev.elifian.avel.common.profiler.sensor;

import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Platform;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import dev.elifian.avel.common.profiler.sensor.AvelGpuSensors.Reading;
import java.nio.charset.StandardCharsets;

final class AvelNvidiaSensors implements AvelGpuSensorSource {
    private static final int SUCCESS = 0;
    private static final int NVML_TEMPERATURE_GPU = 0;
    private static final int NVML_NAME_SIZE = 96;
    private static final int NVML_PCI_INFO_SIZE = 68;
    private static final int NVML_PCI_BUS_OFFSET = 20;
    private static final int NVML_UTILIZATION_SIZE = 8;
    private static final int NVML_ARCH_BLACKWELL = 10;
    private static final int NVAPI_INITIALIZE = 0x0150e828;
    private static final int NVAPI_ENUM_PHYSICAL_GPUS = 0xe5ac921f;
    private static final int NVAPI_GET_BUS_ID = 0x1be0b8e5;
    private static final int NVAPI_THERMAL_SENSORS = 0x65fe3aad;
    private static final int NVAPI_MAX_PHYSICAL_GPUS = 64;
    private static final int THERMALS_SIZE = 168;
    private static final int THERMALS_VERSION = THERMALS_SIZE | 2 << 16;
    private static final int THERMALS_MASK_OFFSET = 4;
    private static final int THERMALS_VALUES_OFFSET = 40;
    private static final int THERMAL_SENSOR_BITS = 32;
    private static final int HOTSPOT_SENSOR = 1;
    private static final int THERMAL_FIXED_POINT = 256;
    private static final int MAX_PLAUSIBLE_TEMPERATURE = 255;

    private final Function getTemperature;
    private final Function getUtilization;
    private final Pointer device;
    private final Memory value = new Memory(NVML_UTILIZATION_SIZE);
    private final Hotspot hotspot;

    private AvelNvidiaSensors(NativeLibrary nvml, Pointer device, Hotspot hotspot) {
        this.getTemperature = nvml.getFunction("nvmlDeviceGetTemperature");
        this.getUtilization = nvml.getFunction("nvmlDeviceGetUtilizationRates");
        this.device = device;
        this.hotspot = hotspot;
    }

    static AvelNvidiaSensors open(String gpuName) {
        NativeLibrary nvml;
        try {
            nvml = NativeLibrary.getInstance(Platform.isWindows() ? "nvml" : "libnvidia-ml.so.1");
        } catch (UnsatisfiedLinkError absent) {
            return null;
        }
        if (nvml.getFunction("nvmlInit_v2").invokeInt(new Object[0]) != SUCCESS) return null;
        IntByReference count = new IntByReference();
        nvml.getFunction("nvmlDeviceGetCount_v2").invokeInt(new Object[]{count});
        for (int index = 0; index < count.getValue(); index++) {
            PointerByReference handle = new PointerByReference();
            if (nvml.getFunction("nvmlDeviceGetHandleByIndex_v2").invokeInt(new Object[]{index, handle}) != SUCCESS) {
                continue;
            }
            Pointer device = handle.getValue();
            Memory name = new Memory(NVML_NAME_SIZE);
            name.clear();
            if (nvml.getFunction("nvmlDeviceGetName").invokeInt(new Object[]{device, name, NVML_NAME_SIZE}) == SUCCESS && name.getString(0L, StandardCharsets.UTF_8.name()).equals(gpuName)) {
                return new AvelNvidiaSensors(nvml, device, isBlackwell(nvml, device) ? null : Hotspot.open(busOf(nvml, device)));
            }
        }
        return null;
    }

    @Override
    public Reading read() {
        IntByReference temperature = new IntByReference(AvelGpuSensors.UNAVAILABLE);
        if (this.getTemperature.invokeInt(new Object[]{this.device, NVML_TEMPERATURE_GPU, temperature}) != SUCCESS) {
            temperature.setValue(AvelGpuSensors.UNAVAILABLE);
        }
        boolean isLoadKnown = this.getUtilization.invokeInt(new Object[]{this.device, this.value}) == SUCCESS;
        int load = isLoadKnown ? this.value.getInt(0L) : AvelGpuSensors.UNAVAILABLE;
        int hotspot = this.hotspot == null ? AvelGpuSensors.UNAVAILABLE : this.hotspot.read();
        return new Reading(temperature.getValue(), hotspot, load);
    }

    private static boolean isBlackwell(NativeLibrary nvml, Pointer device) {
        IntByReference architecture = new IntByReference();
        return nvml.getFunction("nvmlDeviceGetArchitecture").invokeInt(new Object[]{device, architecture}) != SUCCESS || architecture.getValue() >= NVML_ARCH_BLACKWELL;
    }

    private static int busOf(NativeLibrary nvml, Pointer device) {
        Memory pciInfo = new Memory(NVML_PCI_INFO_SIZE);
        if (nvml.getFunction("nvmlDeviceGetPciInfo_v3").invokeInt(new Object[]{device, pciInfo}) != SUCCESS) {
            return AvelGpuSensors.UNAVAILABLE;
        }
        return pciInfo.getInt(NVML_PCI_BUS_OFFSET);
    }

    private static final class Hotspot {
        private final NativeLibrary nvapi;
        private final Function getThermals;
        private final Pointer gpu;
        private final int mask;
        private final Memory thermals = new Memory(THERMALS_SIZE);

        private Hotspot(NativeLibrary nvapi, Function getThermals, Pointer gpu, int mask) {
            this.nvapi = nvapi;
            this.getThermals = getThermals;
            this.gpu = gpu;
            this.mask = mask;
        }

        static Hotspot open(int bus) {
            NativeLibrary nvapi;
            try {
                nvapi = NativeLibrary.getInstance(Platform.isWindows() ? "nvapi64" : "libnvidia-api.so.1");
            } catch (UnsatisfiedLinkError absent) {
                return null;
            }
            Function query = nvapi.getFunction("nvapi_QueryInterface");
            Function initialize = entry(query, NVAPI_INITIALIZE);
            Function enumGpus = entry(query, NVAPI_ENUM_PHYSICAL_GPUS);
            Function getBusId = entry(query, NVAPI_GET_BUS_ID);
            Function getThermals = entry(query, NVAPI_THERMAL_SENSORS);
            if (initialize == null || enumGpus == null || getBusId == null || getThermals == null || initialize.invokeInt(new Object[0]) != SUCCESS) {
                return null;
            }
            Memory gpus = new Memory((long) NVAPI_MAX_PHYSICAL_GPUS * Native.POINTER_SIZE);
            IntByReference count = new IntByReference();
            if (enumGpus.invokeInt(new Object[]{gpus, count}) != SUCCESS) return null;
            for (int index = 0; index < count.getValue(); index++) {
                Pointer gpu = gpus.getPointer((long) index * Native.POINTER_SIZE);
                IntByReference gpuBus = new IntByReference();
                if (getBusId.invokeInt(new Object[]{gpu, gpuBus}) == SUCCESS && gpuBus.getValue() == bus) {
                    Hotspot hotspot = new Hotspot(nvapi, getThermals, gpu, supportedMask(nvapi, getThermals, gpu));
                    return (hotspot.mask & 1 << HOTSPOT_SENSOR) == 0 ? null : hotspot;
                }
            }
            return null;
        }

        int read() {
            if (this.query(this.mask) != SUCCESS) return AvelGpuSensors.UNAVAILABLE;
            int celsius = this.thermals.getInt(THERMALS_VALUES_OFFSET + HOTSPOT_SENSOR * Integer.BYTES) / THERMAL_FIXED_POINT;
            return celsius > 0 && celsius < MAX_PLAUSIBLE_TEMPERATURE ? celsius : AvelGpuSensors.UNAVAILABLE;
        }

        private int query(int mask) {
            this.thermals.clear();
            this.thermals.setInt(0L, THERMALS_VERSION);
            this.thermals.setInt(THERMALS_MASK_OFFSET, mask);
            return this.getThermals.invokeInt(new Object[]{this.gpu, this.thermals});
        }

        private static int supportedMask(NativeLibrary nvapi, Function getThermals, Pointer gpu) {
            Hotspot probe = new Hotspot(nvapi, getThermals, gpu, 0);
            int mask = 0;
            for (int bit = 0; bit < THERMAL_SENSOR_BITS && probe.query(mask | 1 << bit) == SUCCESS; bit++) {
                mask |= 1 << bit;
            }
            return mask;
        }

        private static Function entry(Function query, int id) {
            Pointer address = (Pointer) query.invoke(Pointer.class, new Object[]{id});
            return address == null ? null : Function.getFunction(address);
        }
    }
}

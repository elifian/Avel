package dev.elifian.chaoslumen.common.runtime.control.scene;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.control.LumenOverrideInfo;
import dev.elifian.chaoslumen.common.api.lightmap.LumenLightmap;
import dev.elifian.chaoslumen.common.api.lightmap.LumenLightmapGenerator;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideClock;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideStack;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideTarget;
import java.util.List;
import java.util.Objects;
import net.minecraft.network.chat.Component;

public final class LumenLightmapImpl implements LumenLightmap {
    private static final String TARGET_NAME = "LIGHTMAP";
    private static final int CHANNEL_MASK = 0xFF;
    private static final int RED_SHIFT = 16;
    private static final int GREEN_SHIFT = 8;

    private final LumenOverrideClock clock;
    private final LumenOverrideStack<LumenLightmapGenerator> stack =
            new LumenOverrideStack<>(new LumenOverrideTarget(LumenOverrideInfo.Kind.LIGHTMAP, TARGET_NAME));

    public LumenLightmapImpl(LumenOverrideClock clock) {
        this.clock = clock;
    }

    @Override
    public void set(LumenOverride override, LumenLightmapGenerator generator) {
        Objects.requireNonNull(override, "override");
        Objects.requireNonNull(generator, "generator");
        this.stack.put(override, generator, this.clock.liveMillis(),
                this.clock.nextSequenceForNewOverride(override.owner(), this.stack.target()));
    }

    @Override
    public void clear(String owner) {
        this.stack.release(owner, this.clock.liveMillis());
    }

    @Override
    public boolean isOverridden() {
        this.stack.pruneExpired(this.clock.liveMillis());
        return !this.stack.isEmpty();
    }

    public int color(int blockLight, int skyLight, int vanillaRgb, LumenLightmapGenerator.Context context) {
        long nowMillis = this.clock.liveMillis();
        int result = vanillaRgb;
        for (LumenOverrideStack.Entry<LumenLightmapGenerator> entry : this.stack.entriesInBlendOrder()) {
            float weight = entry.weight(nowMillis);
            if (weight <= 0.0f || !this.clock.isAccepted(entry.owner(), this.stack.target())) {
                continue;
            }
            result = mixRgb(result, generatedColor(entry, blockLight, skyLight, result, context), weight);
        }
        return result;
    }

    public void collect(List<LumenOverrideInfo> into) {
        long nowMillis = this.clock.frameMillis();
        for (LumenOverrideStack.Entry<LumenLightmapGenerator> entry : this.stack.entriesInBlendOrder()) {
            boolean isEffective = this.clock.isAccepted(entry.owner(), this.stack.target())
                    && entry.isVisible(nowMillis);
            into.add(new LumenOverrideInfo(entry.owner(), LumenOverrideInfo.Kind.LIGHTMAP, TARGET_NAME,
                    Component.literal(entry.owner()), entry.priority(), entry.weight(nowMillis),
                    entry.remainingMillis(nowMillis), isEffective));
        }
    }

    private static int generatedColor(LumenOverrideStack.Entry<LumenLightmapGenerator> entry, int blockLight,
            int skyLight, int colorBelow, LumenLightmapGenerator.Context context) {
        try {
            return entry.value.color(blockLight, skyLight, colorBelow, context);
        } catch (RuntimeException failure) {
            ChaosLumen.LOGGER.error("Lightmap generator of {} failed", entry.owner(), failure);
            return colorBelow;
        }
    }

    private static int mixRgb(int fromRgb, int toRgb, float weight) {
        int red = mixChannel(fromRgb >> RED_SHIFT, toRgb >> RED_SHIFT, weight);
        int green = mixChannel(fromRgb >> GREEN_SHIFT, toRgb >> GREEN_SHIFT, weight);
        int blue = mixChannel(fromRgb, toRgb, weight);
        return red << RED_SHIFT | green << GREEN_SHIFT | blue;
    }

    private static int mixChannel(int from, int to, float weight) {
        int fromChannel = from & CHANNEL_MASK;
        int toChannel = to & CHANNEL_MASK;
        return Math.round(fromChannel + (toChannel - fromChannel) * Math.min(weight, 1.0f));
    }
}

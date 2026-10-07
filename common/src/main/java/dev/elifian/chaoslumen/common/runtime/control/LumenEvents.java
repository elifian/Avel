package dev.elifian.chaoslumen.common.runtime.control;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.control.LumenElementMode;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.api.event.LumenDayPhase;
import dev.elifian.chaoslumen.common.api.event.LumenListener;
import dev.elifian.chaoslumen.common.api.event.LumenPassSkipReason;
import dev.elifian.chaoslumen.common.api.event.LumenWeather;
import dev.elifian.chaoslumen.common.api.pack.LumenPackInfo;
import dev.elifian.chaoslumen.common.api.pass.LumenPhase;
import dev.elifian.chaoslumen.common.api.pass.LumenStage;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4fc;

public final class LumenEvents {
    private final List<LumenListener> listeners = new CopyOnWriteArrayList<>();
    private final Consumer<String> problemReporter;

    public LumenEvents(Consumer<String> problemReporter) {
        this.problemReporter = problemReporter;
    }

    public void add(LumenListener listener) {
        if (!this.listeners.contains(listener)) {
            this.listeners.add(listener);
        }
    }

    public void remove(LumenListener listener) {
        this.listeners.remove(listener);
    }

    public boolean isEmpty() {
        return this.listeners.isEmpty();
    }

    public void frameBegin(float partialTick) {
        if (!isEmpty()) {
            notifyEveryListener("frameBegin", listener -> listener.frameBegin(partialTick));
        }
    }

    public void frameEnd() {
        notifyEveryListener("frameEnd", LumenListener::frameEnd);
    }

    public void phaseBegin(LumenPhase phase) {
        if (!isEmpty()) {
            notifyEveryListener("phaseBegin", listener -> listener.phaseBegin(phase));
        }
    }

    public void phaseEnd(LumenPhase phase) {
        if (!isEmpty()) {
            notifyEveryListener("phaseEnd", listener -> listener.phaseEnd(phase));
        }
    }

    public boolean beforePass(String pass, LumenStage stage) {
        return isEmpty() || askEveryListenerToAllow("beforePass", listener -> listener.beforePass(pass, stage));
    }

    public void afterPass(String pass, LumenStage stage) {
        if (!isEmpty()) {
            notifyEveryListener("afterPass", listener -> listener.afterPass(pass, stage));
        }
    }

    public void packLoaded(LumenPackInfo pack, boolean isReload) {
        notifyEveryListener("packLoaded", listener -> listener.packLoaded(pack, isReload));
    }

    public void packUnloaded(LumenPackInfo pack) {
        notifyEveryListener("packUnloaded", listener -> listener.packUnloaded(pack));
    }

    public boolean optionChanging(String option, String oldValue, String newValue) {
        return askEveryListenerToAllow("optionChanging",
                listener -> listener.optionChanging(option, oldValue, newValue));
    }

    public void optionsChanged(Map<String, String> changedValues) {
        notifyEveryListener("optionsChanged", listener -> listener.optionsChanged(changedValues));
    }

    public void packFailed(String packName, List<String> problems) {
        notifyEveryListener("packFailed", listener -> listener.packFailed(packName, problems));
    }

    public void shadersToggled(boolean enabled) {
        notifyEveryListener("shadersToggled", listener -> listener.shadersToggled(enabled));
    }

    public void dimensionChanged(ResourceLocation dimension, String packFolder) {
        notifyEveryListener("dimensionChanged", listener -> listener.dimensionChanged(dimension, packFolder));
    }

    public void targetsResized(int width, int height) {
        notifyEveryListener("targetsResized", listener -> listener.targetsResized(width, height));
    }

    public void shadowPassBegin(Matrix4fc shadowModelView, Matrix4fc shadowProjection) {
        if (!isEmpty()) {
            notifyEveryListener("shadowPassBegin",
                    listener -> listener.shadowPassBegin(shadowModelView, shadowProjection));
        }
    }

    public void shadowPassEnd() {
        notifyEveryListener("shadowPassEnd", LumenListener::shadowPassEnd);
    }

    public void passSkipped(String pass, LumenStage stage, LumenPassSkipReason reason) {
        if (!isEmpty()) {
            notifyEveryListener("passSkipped", listener -> listener.passSkipped(pass, stage, reason));
        }
    }

    public void skyElementModeChanged(LumenSkyElement element, LumenElementMode previous, LumenElementMode current) {
        notifyEveryListener("skyElementModeChanged",
                listener -> listener.skyElementModeChanged(element, previous, current));
    }

    public void elementVariantSwitched(Map<String, String> previousOptions, Map<String, String> currentOptions) {
        notifyEveryListener("elementVariantSwitched",
                listener -> listener.elementVariantSwitched(previousOptions, currentOptions));
    }

    public void dayPhaseChanged(LumenDayPhase previous, LumenDayPhase current) {
        notifyEveryListener("dayPhaseChanged", listener -> listener.dayPhaseChanged(previous, current));
    }

    public void weatherChanged(LumenWeather previous, LumenWeather current) {
        notifyEveryListener("weatherChanged", listener -> listener.weatherChanged(previous, current));
    }

    public void levelTicked(ClientLevel level) {
        if (!isEmpty()) {
            notifyEveryListener("levelTicked", listener -> listener.levelTicked(level));
        }
    }

    public boolean rainSplash(ClientLevel level, ParticleOptions particle, double x, double y, double z) {
        return isEmpty()
                || askEveryListenerToAllow("rainSplash", listener -> listener.rainSplash(level, particle, x, y, z));
    }

    private void notifyEveryListener(String event, Consumer<LumenListener> notification) {
        for (LumenListener listener : this.listeners) {
            try {
                notification.accept(listener);
            } catch (RuntimeException exception) {
                reportListenerFailure(event, listener, exception);
            }
        }
    }

    private boolean askEveryListenerToAllow(String event, Predicate<LumenListener> question) {
        boolean isAllowedByAll = true;
        for (LumenListener listener : this.listeners) {
            try {
                isAllowedByAll &= question.test(listener);
            } catch (RuntimeException exception) {
                reportListenerFailure(event, listener, exception);
            }
        }
        return isAllowedByAll;
    }

    private void reportListenerFailure(String event, LumenListener listener, RuntimeException exception) {
        String listenerName = listener.getClass().getName();
        ChaosLumen.LOGGER.error("Listener {} failed in {}", listenerName, event, exception);
        this.problemReporter.accept("Listener " + listenerName + " failed in " + event + ": " + exception);
    }
}

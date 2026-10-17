package dev.elifian.avel.common.runtime.pack;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.example.AvelExample;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

public final class AvelExampleSwitch {
    private final AvelRuntimeManager manager;
    private final List<AvelExample> examples = new ArrayList<>();
    private final Set<AvelExample> runningExamples = new HashSet<>();
    private boolean isPackActive;

    public AvelExampleSwitch(AvelRuntimeManager manager) {
        this.manager = manager;
    }

    public void register(AvelExample example) {
        this.examples.add(example);
        if (shouldRun(example)) {
            start(example);
        }
    }

    public List<AvelExample> examples() {
        return Collections.unmodifiableList(this.examples);
    }

    public boolean isEnabled(AvelExample example) {
        return this.manager.setting(AvelConfig.ENABLED_EXAMPLES).contains(example.id());
    }

    public void setEnabled(AvelExample example, boolean enabled) {
        Set<String> examples = new TreeSet<>(this.manager.setting(AvelConfig.ENABLED_EXAMPLES));
        boolean hasChanged = enabled ? examples.add(example.id()) : examples.remove(example.id());
        if (!hasChanged) {
            return;
        }
        this.manager.setSetting(AvelConfig.ENABLED_EXAMPLES, examples);
        applyGate(example);
    }

    public void setPackActive(boolean isPackActive) {
        if (this.isPackActive == isPackActive) {
            return;
        }
        this.isPackActive = isPackActive;
        for (AvelExample example : this.examples) {
            applyGate(example);
        }
    }

    private boolean shouldRun(AvelExample example) {
        return this.isPackActive && isEnabled(example);
    }

    private void applyGate(AvelExample example) {
        if (shouldRun(example)) {
            start(example);
        } else {
            stop(example);
        }
    }

    private void start(AvelExample example) {
        if (!this.runningExamples.add(example)) {
            return;
        }
        try {
            example.enable(this.manager);
            Avel.LOGGER.info("Example {} enabled", example.id());
        } catch (RuntimeException exception) {
            this.manager.problem("Example " + example.id() + " failed to start: " + exception);
        }
    }

    private void stop(AvelExample example) {
        if (!this.runningExamples.remove(example)) {
            return;
        }
        try {
            example.disable(this.manager);
            Avel.LOGGER.info("Example {} disabled", example.id());
        } catch (RuntimeException exception) {
            this.manager.problem("Example " + example.id() + " failed to stop: " + exception);
        }
    }
}

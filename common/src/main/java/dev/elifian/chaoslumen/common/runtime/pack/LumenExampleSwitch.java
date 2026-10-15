package dev.elifian.chaoslumen.common.runtime.pack;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.example.LumenExample;
import dev.elifian.chaoslumen.common.config.LumenConfig;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

public final class LumenExampleSwitch {
    private final LumenRuntimeManager manager;
    private final List<LumenExample> examples = new ArrayList<>();
    private final Set<LumenExample> runningExamples = new HashSet<>();
    private boolean isPackActive;

    public LumenExampleSwitch(LumenRuntimeManager manager) {
        this.manager = manager;
    }

    public void register(LumenExample example) {
        this.examples.add(example);
        if (shouldRun(example)) {
            start(example);
        }
    }

    public List<LumenExample> examples() {
        return Collections.unmodifiableList(this.examples);
    }

    public boolean isEnabled(LumenExample example) {
        return this.manager.setting(LumenConfig.ENABLED_EXAMPLES).contains(example.id());
    }

    public void setEnabled(LumenExample example, boolean enabled) {
        Set<String> examples = new TreeSet<>(this.manager.setting(LumenConfig.ENABLED_EXAMPLES));
        boolean hasChanged = enabled ? examples.add(example.id()) : examples.remove(example.id());
        if (!hasChanged) {
            return;
        }
        this.manager.setSetting(LumenConfig.ENABLED_EXAMPLES, examples);
        applyGate(example);
    }

    public void setPackActive(boolean isPackActive) {
        if (this.isPackActive == isPackActive) {
            return;
        }
        this.isPackActive = isPackActive;
        for (LumenExample example : this.examples) {
            applyGate(example);
        }
    }

    private boolean shouldRun(LumenExample example) {
        return this.isPackActive && isEnabled(example);
    }

    private void applyGate(LumenExample example) {
        if (shouldRun(example)) {
            start(example);
        } else {
            stop(example);
        }
    }

    private void start(LumenExample example) {
        if (!this.runningExamples.add(example)) {
            return;
        }
        try {
            example.enable(this.manager);
            ChaosLumen.LOGGER.info("Example {} enabled", example.id());
        } catch (RuntimeException exception) {
            this.manager.problem("Example " + example.id() + " failed to start: " + exception);
        }
    }

    private void stop(LumenExample example) {
        if (!this.runningExamples.remove(example)) {
            return;
        }
        try {
            example.disable(this.manager);
            ChaosLumen.LOGGER.info("Example {} disabled", example.id());
        } catch (RuntimeException exception) {
            this.manager.problem("Example " + example.id() + " failed to stop: " + exception);
        }
    }
}

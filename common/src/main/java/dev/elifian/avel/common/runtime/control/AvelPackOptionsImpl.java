package dev.elifian.avel.common.runtime.control;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.pack.AvelOptionRole;
import dev.elifian.avel.common.api.pack.AvelPackOptions;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.option.AvelOptionSet;
import dev.elifian.avel.common.pack.option.AvelOptionStore;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class AvelPackOptionsImpl implements AvelPackOptions {
    private static final List<String> TOGGLE_VALUES = List.of("true", "false");
    private static final String ROLE_PREFIX = "role.";

    private final AvelRuntimeManager manager;
    private final Map<String, String> stagedValues = new LinkedHashMap<>();
    private AvelPack stagedForPack;
    private boolean isProfileStaged;
    private String stagedProfile;

    public AvelPackOptionsImpl(AvelRuntimeManager manager) {
        this.manager = manager;
    }

    @Override
    public List<String> names() {
        AvelPack pack = pack();
        if (pack == null) {
            return List.of();
        }
        return List.copyOf(pack.options().options().keySet());
    }

    @Override
    public String value(String option) {
        AvelPack pack = pack();
        if (pack == null) {
            return null;
        }
        String stagedValue = this.stagedValues.get(option);
        return stagedValue != null ? stagedValue : pack.options().value(option);
    }

    @Override
    public String option(AvelOptionRole role) {
        AvelPack pack = pack();
        if (pack == null) {
            return null;
        }
        String declared = pack.properties().raw().get(ROLE_PREFIX + role.key());
        String name = declared != null ? declared : role.standardOption();
        return name != null && pack.options().options().containsKey(name) ? name : null;
    }

    @Override
    public String defaultValue(String option) {
        AvelOptionSet.AvelOption definition = definition(option);
        return definition == null ? null : definition.defaultValue();
    }

    @Override
    public List<String> allowedValues(String option) {
        AvelOptionSet.AvelOption definition = definition(option);
        if (definition == null) {
            return List.of();
        }
        return definition.kind() == AvelOptionSet.Kind.TOGGLE ? TOGGLE_VALUES : definition.allowed();
    }

    @Override
    public String profile() {
        AvelPack pack = pack();
        if (pack == null) {
            return null;
        }
        if (this.isProfileStaged) {
            return this.stagedProfile;
        }
        String storedProfile = pack.options().profile();
        return storedProfile != null ? storedProfile : findFirstMatchingProfile(pack);
    }

    @Override
    public List<String> profiles() {
        AvelPack pack = pack();
        if (pack == null) {
            return List.of();
        }
        return List.copyOf(pack.properties().profiles().keySet());
    }

    @Override
    public boolean set(String option, String value) {
        if (definition(option) == null || value == null || !isAllowedValue(option, value)) {
            return false;
        }
        String oldValue = value(option);
        if (value.equals(oldValue)) {
            return true;
        }
        if (!this.manager.events().optionChanging(option, oldValue, value)) {
            return false;
        }
        String profileBeforeChange = profile();
        this.stagedValues.put(option, value);
        stageProfile(keepProfileWhileStillMatching(profileBeforeChange));
        return true;
    }

    @Override
    public boolean setProfile(String profile) {
        AvelPack pack = pack();
        if (pack == null) {
            return false;
        }
        Map<String, String> profileValues = pack.properties().profiles().get(profile);
        if (profileValues == null || !doListenersAllowProfileValues(profileValues)) {
            return false;
        }
        Map<String, String> knownProfileValues = keepKnownOptions(profileValues);
        replaceStagedValuesWithDefaults(pack);
        this.stagedValues.putAll(knownProfileValues);
        stageProfile(profile);
        return true;
    }

    @Override
    public boolean hasPendingChanges() {
        return pack() != null && (!this.stagedValues.isEmpty() || this.isProfileStaged);
    }

    @Override
    public void apply() {
        AvelPack pack = pack();
        if (pack == null || !hasPendingChanges()) {
            return;
        }
        Map<String, String> nonDefaultValues = new LinkedHashMap<>();
        Map<String, String> changedValues = new LinkedHashMap<>();
        for (AvelOptionSet.AvelOption definition : pack.options().options().values()) {
            String name = definition.name();
            String value = value(name);
            if (value != null && !value.equals(definition.defaultValue())) {
                nonDefaultValues.put(name, value);
            }
            if (!Objects.equals(value, pack.options().value(name))) {
                changedValues.put(name, value);
            }
        }
        String profile = profile();
        reset();
        store(nonDefaultValues, profile, changedValues);
    }

    public void applyChosen(Map<String, String> values, String profile) {
        AvelPack current = this.manager.loadedPack();
        Map<String, String> stored = new LinkedHashMap<>(values);
        Map<String, String> changed = new LinkedHashMap<>();
        if (current != null) {
            for (String option : current.options().options().keySet()) {
                String old = current.options().value(option);
                String value = values.getOrDefault(option, current.options().options().get(option).defaultValue());
                if (Objects.equals(old, value)) {
                    continue;
                }
                if (this.manager.events().optionChanging(option, old, value)) {
                    changed.put(option, value);
                } else if (old.equals(current.options().options().get(option).defaultValue())) {
                    stored.remove(option);
                } else {
                    stored.put(option, old);
                }
            }
        }
        store(stored, profile, changed);
    }

    private void store(Map<String, String> values, String profile, Map<String, String> changed) {
        String name = this.manager.selectedPackName();
        if (name == null) {
            return;
        }
        reset();
        try {
            AvelOptionStore.write(this.manager.packSettingsFile(name), this.manager.withoutForcedOptions(values),
                    profile);
        } catch (IOException exception) {
            Avel.LOGGER.error("Cannot store options of {}", name, exception);
        }
        if (!changed.isEmpty()) {
            this.manager.events().optionsChanged(Map.copyOf(changed));
        }
        this.manager.reload();
    }

    public void reset() {
        this.stagedValues.clear();
        this.isProfileStaged = false;
        this.stagedProfile = null;
    }

    private AvelPack pack() {
        AvelPack loadedPack = this.manager.loadedPack();
        if (loadedPack != this.stagedForPack) {
            reset();
            this.stagedForPack = loadedPack;
        }
        return loadedPack;
    }

    private AvelOptionSet.AvelOption definition(String option) {
        AvelPack pack = pack();
        if (pack == null || option == null) {
            return null;
        }
        return pack.options().options().get(option);
    }

    private boolean isAllowedValue(String option, String value) {
        List<String> allowedValues = allowedValues(option);
        return allowedValues.isEmpty() || allowedValues.contains(value);
    }

    private void stageProfile(String profile) {
        this.isProfileStaged = true;
        this.stagedProfile = profile;
    }

    private String keepProfileWhileStillMatching(String profile) {
        if (profile != null && doesProfileMatchCurrentValues(pack(), profile)) {
            return profile;
        }
        return findFirstMatchingProfile(pack());
    }

    private boolean doListenersAllowProfileValues(Map<String, String> profileValues) {
        for (Map.Entry<String, String> optionValue : profileValues.entrySet()) {
            String option = optionValue.getKey();
            if (definition(option) == null) {
                continue;
            }
            String oldValue = value(option);
            String newValue = optionValue.getValue();
            if (!newValue.equals(oldValue) && !this.manager.events().optionChanging(option, oldValue, newValue)) {
                return false;
            }
        }
        return true;
    }

    private Map<String, String> keepKnownOptions(Map<String, String> profileValues) {
        Map<String, String> knownValues = new LinkedHashMap<>();
        for (Map.Entry<String, String> optionValue : profileValues.entrySet()) {
            if (definition(optionValue.getKey()) != null) {
                knownValues.put(optionValue.getKey(), optionValue.getValue());
            }
        }
        return knownValues;
    }

    private void replaceStagedValuesWithDefaults(AvelPack pack) {
        this.stagedValues.clear();
        for (AvelOptionSet.AvelOption definition : pack.options().options().values()) {
            this.stagedValues.put(definition.name(), definition.defaultValue());
        }
    }

    private String findFirstMatchingProfile(AvelPack pack) {
        for (String profile : pack.properties().profiles().keySet()) {
            if (doesProfileMatchCurrentValues(pack, profile)) {
                return profile;
            }
        }
        return null;
    }

    private boolean doesProfileMatchCurrentValues(AvelPack pack, String profile) {
        Map<String, String> profileValues = pack.properties().profiles().get(profile);
        if (profileValues == null) {
            return false;
        }
        for (Map.Entry<String, String> optionValue : profileValues.entrySet()) {
            String currentValue = value(optionValue.getKey());
            if (currentValue != null && !currentValue.equals(optionValue.getValue())) {
                return false;
            }
        }
        return true;
    }
}

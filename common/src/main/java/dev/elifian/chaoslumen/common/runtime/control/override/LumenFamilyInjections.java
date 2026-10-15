package dev.elifian.chaoslumen.common.runtime.control.override;

import dev.elifian.chaoslumen.common.api.shader.LumenInjectionProvider;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class LumenFamilyInjections {
    private final List<LumenInjectionProvider> providersInApplicationOrder;
    private final Map<LumenProgramFamily, List<LumenShaderInjection>> mainPassInjections =
            new EnumMap<>(LumenProgramFamily.class);
    private final Map<LumenProgramFamily, List<LumenShaderInjection>> shadowPassInjections =
            new EnumMap<>(LumenProgramFamily.class);
    private final Map<LumenProgramFamily, List<LumenShaderInjection>> activeMainPassInjections =
            new EnumMap<>(LumenProgramFamily.class);
    private final Map<LumenProgramFamily, List<LumenShaderInjection>> activeShadowPassInjections =
            new EnumMap<>(LumenProgramFamily.class);
    private final Set<LumenShaderInjection> conditionalInjections = identitySet();
    private final Set<LumenShaderInjection> inactiveInjections = identitySet();
    private int selectionVersion;

    public LumenFamilyInjections(List<LumenInjectionProvider> providersInApplicationOrder) {
        this.providersInApplicationOrder = List.copyOf(providersInApplicationOrder);
    }

    public List<LumenShaderInjection> get(LumenProgramFamily family, boolean isShadowPass) {
        if (family == null) {
            return List.of();
        }
        Map<LumenProgramFamily, List<LumenShaderInjection>> activeCache =
                isShadowPass ? this.activeShadowPassInjections : this.activeMainPassInjections;
        List<LumenShaderInjection> active = activeCache.get(family);
        if (active == null) {
            active = withoutInactive(all(family, isShadowPass));
            activeCache.put(family, active);
        }
        return active;
    }

    public List<List<LumenShaderInjection>> selections(LumenProgramFamily family, boolean isShadowPass) {
        if (family == null) {
            return List.of(List.of());
        }
        List<List<LumenShaderInjection>> selections = new ArrayList<>();
        selections.add(List.of());
        for (LumenShaderInjection injection : all(family, isShadowPass)) {
            int selectionCount = selections.size();
            for (int i = 0; i < selectionCount; i++) {
                List<LumenShaderInjection> withInjection = new ArrayList<>(selections.get(i));
                withInjection.add(injection);
                if (injection.isConditional()) {
                    selections.add(List.copyOf(withInjection));
                } else {
                    selections.set(i, List.copyOf(withInjection));
                }
            }
        }
        return selections;
    }

    public boolean selectForFrame() {
        boolean hasChanged = false;
        for (LumenShaderInjection injection : this.conditionalInjections) {
            boolean wasActive = !this.inactiveInjections.contains(injection);
            if (injection.isActive() != wasActive) {
                markActive(injection, !wasActive);
                hasChanged = true;
            }
        }
        if (hasChanged) {
            this.activeMainPassInjections.clear();
            this.activeShadowPassInjections.clear();
            this.selectionVersion++;
        }
        return hasChanged;
    }

    public int selectionVersion() {
        return this.selectionVersion;
    }

    private List<LumenShaderInjection> all(LumenProgramFamily family, boolean isShadowPass) {
        Map<LumenProgramFamily, List<LumenShaderInjection>> cache =
                isShadowPass ? this.shadowPassInjections : this.mainPassInjections;
        List<LumenShaderInjection> injections = cache.get(family);
        if (injections == null) {
            injections = collectFromProviders(family, isShadowPass);
            cache.put(family, injections);
        }
        return injections;
    }

    private List<LumenShaderInjection> collectFromProviders(LumenProgramFamily family, boolean isShadowPass) {
        List<LumenShaderInjection> injections = new ArrayList<>();
        for (LumenInjectionProvider provider : this.providersInApplicationOrder) {
            if (!provider.families().contains(family)) {
                continue;
            }
            LumenShaderInjection injection = provider.injection(family, isShadowPass);
            if (injection != null && !injection.isEmpty()) {
                injections.add(injection);
                rememberIfConditional(injection);
            }
        }
        return List.copyOf(injections);
    }

    private void rememberIfConditional(LumenShaderInjection injection) {
        if (injection.isConditional() && this.conditionalInjections.add(injection)) {
            markActive(injection, injection.isActive());
        }
    }

    private void markActive(LumenShaderInjection injection, boolean isActive) {
        if (isActive) {
            this.inactiveInjections.remove(injection);
        } else {
            this.inactiveInjections.add(injection);
        }
    }

    private List<LumenShaderInjection> withoutInactive(List<LumenShaderInjection> injections) {
        if (this.inactiveInjections.isEmpty()) {
            return injections;
        }
        List<LumenShaderInjection> active = new ArrayList<>(injections.size());
        for (LumenShaderInjection injection : injections) {
            if (!this.inactiveInjections.contains(injection)) {
                active.add(injection);
            }
        }
        return List.copyOf(active);
    }

    private static Set<LumenShaderInjection> identitySet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }
}

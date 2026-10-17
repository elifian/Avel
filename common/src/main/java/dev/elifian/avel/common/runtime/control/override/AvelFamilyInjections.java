package dev.elifian.avel.common.runtime.control.override;

import dev.elifian.avel.common.api.shader.AvelInjectionProvider;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AvelFamilyInjections {
    private final List<AvelInjectionProvider> providersInApplicationOrder;
    private final Map<AvelProgramFamily, List<AvelShaderInjection>> mainPassInjections =
            new EnumMap<>(AvelProgramFamily.class);
    private final Map<AvelProgramFamily, List<AvelShaderInjection>> shadowPassInjections =
            new EnumMap<>(AvelProgramFamily.class);
    private final Map<AvelProgramFamily, List<AvelShaderInjection>> activeMainPassInjections =
            new EnumMap<>(AvelProgramFamily.class);
    private final Map<AvelProgramFamily, List<AvelShaderInjection>> activeShadowPassInjections =
            new EnumMap<>(AvelProgramFamily.class);
    private final Set<AvelShaderInjection> conditionalInjections = identitySet();
    private final Set<AvelShaderInjection> inactiveInjections = identitySet();
    private int selectionVersion;

    public AvelFamilyInjections(List<AvelInjectionProvider> providersInApplicationOrder) {
        this.providersInApplicationOrder = List.copyOf(providersInApplicationOrder);
    }

    public List<AvelShaderInjection> get(AvelProgramFamily family, boolean isShadowPass) {
        if (family == null) {
            return List.of();
        }
        Map<AvelProgramFamily, List<AvelShaderInjection>> activeCache =
                isShadowPass ? this.activeShadowPassInjections : this.activeMainPassInjections;
        List<AvelShaderInjection> active = activeCache.get(family);
        if (active == null) {
            active = withoutInactive(all(family, isShadowPass));
            activeCache.put(family, active);
        }
        return active;
    }

    public List<List<AvelShaderInjection>> selections(AvelProgramFamily family, boolean isShadowPass) {
        if (family == null) {
            return List.of(List.of());
        }
        List<List<AvelShaderInjection>> selections = new ArrayList<>();
        selections.add(List.of());
        for (AvelShaderInjection injection : all(family, isShadowPass)) {
            int selectionCount = selections.size();
            for (int i = 0; i < selectionCount; i++) {
                List<AvelShaderInjection> withInjection = new ArrayList<>(selections.get(i));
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
        for (AvelShaderInjection injection : this.conditionalInjections) {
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

    private List<AvelShaderInjection> all(AvelProgramFamily family, boolean isShadowPass) {
        Map<AvelProgramFamily, List<AvelShaderInjection>> cache =
                isShadowPass ? this.shadowPassInjections : this.mainPassInjections;
        List<AvelShaderInjection> injections = cache.get(family);
        if (injections == null) {
            injections = collectFromProviders(family, isShadowPass);
            cache.put(family, injections);
        }
        return injections;
    }

    private List<AvelShaderInjection> collectFromProviders(AvelProgramFamily family, boolean isShadowPass) {
        List<AvelShaderInjection> injections = new ArrayList<>();
        for (AvelInjectionProvider provider : this.providersInApplicationOrder) {
            if (!provider.families().contains(family)) {
                continue;
            }
            AvelShaderInjection injection = provider.injection(family, isShadowPass);
            if (injection != null && !injection.isEmpty()) {
                injections.add(injection);
                rememberIfConditional(injection);
            }
        }
        return List.copyOf(injections);
    }

    private void rememberIfConditional(AvelShaderInjection injection) {
        if (injection.isConditional() && this.conditionalInjections.add(injection)) {
            markActive(injection, injection.isActive());
        }
    }

    private void markActive(AvelShaderInjection injection, boolean isActive) {
        if (isActive) {
            this.inactiveInjections.remove(injection);
        } else {
            this.inactiveInjections.add(injection);
        }
    }

    private List<AvelShaderInjection> withoutInactive(List<AvelShaderInjection> injections) {
        if (this.inactiveInjections.isEmpty()) {
            return injections;
        }
        List<AvelShaderInjection> active = new ArrayList<>(injections.size());
        for (AvelShaderInjection injection : injections) {
            if (!this.inactiveInjections.contains(injection)) {
                active.add(injection);
            }
        }
        return List.copyOf(active);
    }

    private static Set<AvelShaderInjection> identitySet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }
}

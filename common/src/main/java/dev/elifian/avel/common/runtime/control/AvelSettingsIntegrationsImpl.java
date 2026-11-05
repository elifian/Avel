package dev.elifian.avel.common.runtime.control;

import dev.elifian.avel.common.api.settings.AvelSettingsIntegrations;
import dev.elifian.avel.common.api.settings.AvelSettingsPage;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class AvelSettingsIntegrationsImpl implements AvelSettingsIntegrations {
    private final Map<String, AvelSettingsPage> pagesById = new LinkedHashMap<>();

    @Override
    public void add(AvelSettingsPage page) {
        this.pagesById.put(Objects.requireNonNull(page, "page").id(), page);
    }

    @Override
    public void remove(String pageId) {
        this.pagesById.remove(pageId);
    }

    @Override
    public List<AvelSettingsPage> pages() {
        return List.copyOf(this.pagesById.values());
    }
}

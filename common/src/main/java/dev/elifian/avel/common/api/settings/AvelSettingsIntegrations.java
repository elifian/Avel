package dev.elifian.avel.common.api.settings;

import dev.elifian.chaoslib.common.api.ChaosApi;
import java.util.List;

/**
 * Mod pages of the Avel settings screen, listed under Integrations in the order they were first added. Settings screens
 * opened later show the change; open ones keep their pages.
 */
@ChaosApi.Since("0.1.0")
public interface AvelSettingsIntegrations {
    /** Adds page; adding an id already in use replaces that page in place. */
    void add(AvelSettingsPage page);

    void remove(String pageId);

    List<AvelSettingsPage> pages();
}

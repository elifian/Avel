package dev.elifian.chaoslumen.common.api.pack;

import dev.elifian.chaoslib.common.api.ChaosApi;

import java.util.List;

/** Reads and stages options of the loaded pack. apply() stores accepted changes and reloads the pack. */
@ChaosApi.Since("0.1.0")
public interface LumenPackOptions {
    /** Option names of the loaded pack in discovery order. */
    List<String> names();

    /** Current value (staged if changed, else applied); "true"/"false" for toggles; null if unknown. */
    String value(String option);

    /**
     * Option of the loaded pack that plays role (see LumenOptionRole), null when the pack has none or no pack is
     * loaded. Use it with allowedValues and set to change a setting of any pack, e.g. pick a smaller shadow resolution.
     */
    String option(LumenOptionRole role);

    /** Value the pack declares for option; null if unknown. */
    String defaultValue(String option);

    /** Values the pack lists for option; [true, false] for toggles; empty = free-form. */
    List<String> allowedValues(String option);

    /** Active profile, null when the values match none. */
    String profile();

    /** Profile names the pack declares. */
    List<String> profiles();

    /**
     * Stages value for option.
     *
     * @return false when the option is unknown, the value is not allowed, or a listener vetoed it
     */
    boolean set(String option, String value);

    /** Stages profile and drops every staged and stored explicit value, so the profile's values apply. */
    boolean setProfile(String profile);

    boolean hasPendingChanges();

    /** Stores the staged changes and reloads the pack; nothing happens when nothing is staged. */
    void apply();
}

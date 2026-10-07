package dev.elifian.chaoslumen.common.api.pack;

import dev.elifian.chaoslumen.common.api.event.LumenListener;
import java.util.List;

/**
 * Reads and changes the options of the loaded pack programmatically, with the same storage as the Pack Settings
 * screen ({@code shaderpacks/<pack>.txt}). Changes are staged by {@link #set}/{@link #setProfile} and take effect with
 * {@link #apply()}, which stores them and reloads the pack (options are compile-time {@code #define}s). Every staged
 * change is offered to {@link LumenListener#optionChanging} first and dropped when a listener vetoes it.
 *
 * <p>Without a loaded pack every list is empty and every setter returns {@code false}. Render thread only.</p>
 */
public interface LumenPackOptions {
    /** Option names of the loaded pack in discovery order. */
    List<String> names();

    /** Current value (staged if changed, else applied); {@code "true"}/{@code "false"} for toggles; {@code null} if unknown. */
    String value(String option);

    /** Value the pack declares for {@code option}; {@code null} if unknown. */
    String defaultValue(String option);

    /** Values the pack lists for {@code option}; {@code [true, false]} for toggles; empty = free-form. */
    List<String> allowedValues(String option);

    /** Active profile, {@code null} when the values match none. */
    String profile();

    /** Profile names the pack declares. */
    List<String> profiles();

    /**
     * Stages {@code value} for {@code option}.
     *
     * @return {@code false} when the option is unknown, the value is not allowed, or a listener vetoed it
     */
    boolean set(String option, String value);

    /** Stages {@code profile} and drops every staged and stored explicit value, so the profile's values apply. */
    boolean setProfile(String profile);

    /** Whether staged changes are waiting for {@link #apply()}. */
    boolean hasPendingChanges();

    /** Stores the staged changes and reloads the pack; nothing happens when nothing is staged. */
    void apply();
}

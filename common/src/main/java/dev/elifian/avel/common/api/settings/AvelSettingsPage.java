package dev.elifian.avel.common.api.settings;

import dev.elifian.chaoslib.common.api.ChaosApi;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import net.minecraft.network.chat.Component;

/** One page of mod settings: a title and groups of entries. Pages are immutable; the withers return copies. */
@ChaosApi.Since("0.1.0")
public final class AvelSettingsPage {
    private final String id;
    private final Component title;
    private final List<List<AvelSettingsEntry>> groups;

    private AvelSettingsPage(String id, Component title, List<List<AvelSettingsEntry>> groups) {
        this.id = id;
        this.title = title;
        this.groups = groups;
    }

    /** Empty page; id is unique among all mods, such as modid:page. */
    public static AvelSettingsPage create(String id, Component title) {
        Objects.requireNonNull(id, "id");
        if (id.isEmpty()) throw new IllegalArgumentException("Settings page id must not be empty");
        return new AvelSettingsPage(id, Objects.requireNonNull(title, "title"), List.of());
    }

    /** Same page with a group of entries after its other groups. */
    public AvelSettingsPage group(AvelSettingsEntry first, AvelSettingsEntry... rest) {
        List<AvelSettingsEntry> group = new ArrayList<>();
        group.add(Objects.requireNonNull(first, "first"));
        for (AvelSettingsEntry entry : rest) group.add(Objects.requireNonNull(entry, "entry"));
        List<List<AvelSettingsEntry>> groups = new ArrayList<>(this.groups);
        groups.add(Collections.unmodifiableList(group));
        return new AvelSettingsPage(this.id, this.title, Collections.unmodifiableList(groups));
    }

    public String id() {
        return this.id;
    }

    public Component title() {
        return this.title;
    }

    public List<List<AvelSettingsEntry>> groups() {
        return this.groups;
    }
}

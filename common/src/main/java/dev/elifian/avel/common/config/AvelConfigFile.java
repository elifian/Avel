package dev.elifian.avel.common.config;

import dev.elifian.avel.common.Avel;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import org.jetbrains.annotations.Nullable;

/** The client JSON5 file, regenerated from the declarations on save and applied again when edited by hand. Values are published as one immutable snapshot; the owner thread parses, writes and saves. */
final class AvelConfigFile {
    private final Path file;
    private final Path legacyFile;
    private final String header;
    private final List<AvelSettingGroup> groups;
    private final Consumer<Map<String, Object>> upgradeLegacy;
    private volatile Map<AvelSetting<?>, Object> values = Map.of();
    /** The text last read from or written to the file; an equal text on disk is our own write or an unchanged touch. */
    private @Nullable String lastText;

    AvelConfigFile(Path file, Path legacyFile, String header, List<AvelSettingGroup> groups, Consumer<Map<String, Object>> upgradeLegacy) {
        this.file = file;
        this.legacyFile = legacyFile;
        this.header = header;
        this.groups = groups;
        this.upgradeLegacy = upgradeLegacy;
    }

    <T> T get(AvelSetting<T> setting) {
        return setting.current(this.values);
    }

    synchronized <T> boolean set(AvelSetting<T> setting, T value) {
        T normalized = setting.normalize(value);
        if (Objects.equals(get(setting), normalized)) return false;
        Map<AvelSetting<?>, Object> next = new HashMap<>(this.values);
        next.put(setting, normalized);
        this.values = Collections.unmodifiableMap(next);
        return true;
    }

    /** Reads the file, or the legacy file and defaults when it is missing, and writes it back when nothing was wrong. */
    void load() {
        String text = readText();
        if (text != null) {
            load(text, null);
            return;
        }
        migrate();
        save();
    }

    /** Applies the file again when its text changed since it was last read or written, and passes the changed settings on. */
    void refresh(Consumer<Set<AvelSetting<?>>> changed) {
        String text = readText();
        if (text != null && !text.equals(this.lastText)) load(text, changed);
    }

    void watch(Executor owner, Consumer<Set<AvelSetting<?>>> changed) {
        AvelConfigWatcher.watch(this.file, () -> owner.execute(() -> refresh(changed)));
    }

    void unwatch() {
        AvelConfigWatcher.unwatch(this.file);
    }

    synchronized void save() {
        String text = render();
        if (text.equals(this.lastText)) return;
        Path temporary = this.file.resolveSibling(this.file.getFileName() + ".tmp");
        try {
            Files.createDirectories(this.file.getParent());
            Files.writeString(temporary, text, StandardCharsets.UTF_8);
            replace(temporary);
            this.lastText = text;
        } catch (IOException exception) {
            Avel.LOGGER.error("Cannot write {}", this.file, exception);
        }
    }

    private void load(String text, @Nullable Consumer<Set<AvelSetting<?>>> changed) {
        this.lastText = text;
        Map<String, Object> root;
        try {
            root = AvelJson5Reader.parse(text);
        } catch (RuntimeException exception) {
            Avel.LOGGER.error("{}: cannot read the file, keeping the settings in use: {}", this.file, exception.getMessage());
            return;
        }
        Map<AvelSetting<?>, Object> previous = this.values;
        List<String> problems = load(root, false);
        report(problems);
        if (changed != null) {
            if (problems.isEmpty()) Avel.LOGGER.info("Applied the edited {}", this.file);
            changed.accept(changedSettings(previous));
        }
        if (problems.isEmpty()) save();
    }

    private List<String> load(Map<String, Object> root, boolean flat) {
        Map<AvelSetting<?>, Object> next = new HashMap<>(this.values);
        List<String> problems = new ArrayList<>();
        for (AvelSettingGroup group : this.groups) {
            Map<?, ?> section = flat ? root : group.section(root);
            for (AvelSetting<?> setting : group.settings()) {
                String problem = setting.load(section, next);
                if (problem != null) problems.add(group.path(setting) + " " + problem);
            }
        }
        if (flat) reportUnknownFlat(root);
        else reportUnknown(root);
        this.values = Collections.unmodifiableMap(next);
        return problems;
    }

    /** Takes the settings of the flat legacy file while this file does not exist yet, then keeps it as a backup. */
    private void migrate() {
        if (!Files.isRegularFile(this.legacyFile)) return;
        Path backup = this.legacyFile.resolveSibling(this.legacyFile.getFileName() + ".bak");
        try {
            Map<String, Object> root = AvelJson5Reader.parse(Files.readString(this.legacyFile, StandardCharsets.UTF_8));
            this.upgradeLegacy.accept(root);
            Avel.LOGGER.info("Moving the settings of {} to {}", this.legacyFile, this.file);
            report(load(root, true));
        } catch (IOException | RuntimeException exception) {
            Avel.LOGGER.error("{}: cannot read the old file, using the defaults and keeping it as {}: {}", this.legacyFile, backup, exception.getMessage());
        }
        try {
            Files.move(this.legacyFile, backup, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            Avel.LOGGER.error("Cannot back up {}", this.legacyFile, exception);
        }
    }

    private Set<AvelSetting<?>> changedSettings(Map<AvelSetting<?>, Object> previous) {
        Set<AvelSetting<?>> changed = new HashSet<>();
        for (AvelSettingGroup group : this.groups) {
            for (AvelSetting<?> setting : group.settings()) {
                if (!Objects.equals(setting.current(previous), setting.current(this.values))) changed.add(setting);
            }
        }
        return changed;
    }

    private void reportUnknown(Map<String, Object> root) {
        for (Map.Entry<String, Object> entry : root.entrySet()) {
            AvelSettingGroup group = group(entry.getKey());
            if (group == null) {
                Avel.LOGGER.info("{}: unknown key {}, dropped on the next save", this.file, entry.getKey());
                continue;
            }
            if (!(entry.getValue() instanceof Map<?, ?> section)) continue;
            for (Object key : section.keySet()) {
                if (!group.knows(key.toString())) Avel.LOGGER.info("{}: unknown key {}.{}, dropped on the next save", this.file, entry.getKey(), key);
            }
        }
    }

    private void reportUnknownFlat(Map<String, Object> root) {
        for (String key : root.keySet()) {
            if (this.groups.stream().noneMatch(group -> group.knows(key))) Avel.LOGGER.info("{}: unknown key {}, dropped", this.legacyFile, key);
        }
    }

    private @Nullable AvelSettingGroup group(String fileKey) {
        for (AvelSettingGroup group : this.groups) {
            if (group.id().equals(fileKey)) return group;
        }
        return null;
    }

    private void report(List<String> problems) {
        for (String problem : problems) Avel.LOGGER.error("{}: {}", this.file, problem);
    }

    private @Nullable String readText() {
        if (!Files.isRegularFile(this.file)) return null;
        try {
            return Files.readString(this.file, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            Avel.LOGGER.warn("Cannot read {}", this.file, exception);
            return null;
        }
    }

    private void replace(Path temporary) throws IOException {
        try {
            Files.move(temporary, this.file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporary, this.file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private String render() {
        AvelJson5Writer writer = new AvelJson5Writer(this.header);
        for (AvelSettingGroup group : this.groups) {
            writer.comment(group.comment()).object(group.id());
            for (AvelSetting<?> setting : group.settings()) {
                writer.comment(setting.fileComment()).value(setting.key(), written(setting));
            }
            writer.close();
        }
        return writer.text();
    }

    private <T> String written(AvelSetting<T> setting) {
        return setting.written(get(setting));
    }
}

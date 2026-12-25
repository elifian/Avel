package dev.elifian.avel.common.baseline.graph;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Value numbered record of one model's frames. A read is recorded with the event that last wrote the physical texture
 * it touched, so the side of a pair, a missing clear and a changed order of dependent passes show up as a different
 * producer, while aliasing and reordering of independent passes do not.
 */
final class AvelTrace {
    static final String INIT = "init";

    record Event(String key, String type, String name, List<String> reads, List<String> attachments, List<String> writes, String detail, int frame) {
    }

    private final Map<String, String> producers = new HashMap<>();
    private final Map<String, Integer> occurrences = new HashMap<>();
    private final List<Event> events = new ArrayList<>();
    private int frame = -1;

    void beginFrame() {
        this.frame++;
        this.occurrences.clear();
        this.events.clear();
    }

    List<Event> events() {
        return List.copyOf(this.events);
    }

    String nextKey(String type, String name) {
        return type + ":" + name + "#" + this.occurrences.getOrDefault(type + ":" + name, 0);
    }

    Builder event(String type, String name) {
        return new Builder(type, name);
    }

    void clear(String resource, String slot, String value) {
        event("CLEAR", resource).detail(value).write(resource, slot, "").end();
    }

    final class Builder {
        private final String type;
        private final String name;
        private final TreeSet<String> reads = new TreeSet<>();
        private final TreeSet<String> writes = new TreeSet<>();
        private final List<String> attachments = new ArrayList<>();
        private final List<String[]> pending = new ArrayList<>();
        private Set<String> producing;
        private String detail = "";

        private Builder(String type, String name) {
            this.type = type;
            this.name = name;
        }

        /** Only these resources become the data this event produced; the rest of its writes are a superset the host never performs. */
        Builder onlyProducing(Set<String> resources) {
            this.producing = resources;
            return this;
        }

        Builder detail(String detail) {
            this.detail = detail;
            return this;
        }

        Builder read(String resource, String slot) {
            this.reads.add(resource + "<-" + AvelTrace.this.producers.getOrDefault(slot, INIT));
            return this;
        }

        Builder write(String resource, String slot, String tag) {
            this.writes.add(tag.isEmpty() ? resource : resource + "[" + tag + "]");
            this.pending.add(new String[] {slot, resource});
            return this;
        }

        /** An attachment in order; it also reads the old contents when something keeps them. */
        Builder attach(String resource, String slot, String tag, boolean readsOld) {
            if (readsOld) read(resource, slot);
            this.attachments.add(resource + "[" + tag + "]");
            return write(resource, slot, tag);
        }

        void end() {
            int occurrence = AvelTrace.this.occurrences.merge(this.type + ":" + this.name, 1, Integer::sum) - 1;
            String key = this.type + ":" + this.name + "#" + occurrence;
            String label = "f" + AvelTrace.this.frame + ":" + key;
            for (String[] slot : this.pending) {
                if (this.producing == null || this.producing.contains(slot[1])) AvelTrace.this.producers.put(slot[0], label);
            }
            AvelTrace.this.events.add(new Event(key, this.type, this.name, List.copyOf(this.reads), List.copyOf(this.attachments), List.copyOf(this.writes), this.detail, AvelTrace.this.frame));
        }
    }
}

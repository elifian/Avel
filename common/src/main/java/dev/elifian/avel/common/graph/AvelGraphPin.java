package dev.elifian.avel.common.graph;

import java.util.List;

/** Whether the compiler may decide a node's order and texture flips, or must reproduce given ones. */
public sealed interface AvelGraphPin permits AvelGraphPin.Free, AvelGraphPin.Classic {
    Free FREE = new Free();

    /**
     * The compiler orders the node by data flow, culls it when nothing reads its writes, and pairs a resource the
     * node both samples and writes, writing the other texture and flipping after the node.
     */
    record Free() implements AvelGraphPin {
    }

    /**
     * Classic ping-pong of imported packs. Pinned nodes keep their declaration order among each other, are never
     * culled and never flip on their own; each listed resource becomes a texture pair. Flips that precede a pass group
     * belong to an {@link AvelGraphWork.Flip} node.
     *
     * @param flipsAfter resources flipped after the node when it runs
     * @param writesAlternate whether writes of paired resources go to the texture not being read
     */
    record Classic(List<String> flipsAfter, boolean writesAlternate) implements AvelGraphPin {
        public Classic {
            flipsAfter = List.copyOf(flipsAfter);
        }
    }
}

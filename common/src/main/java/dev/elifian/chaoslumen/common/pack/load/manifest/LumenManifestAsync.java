package dev.elifian.chaoslumen.common.pack.load.manifest;

import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind.Group;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class LumenManifestAsync {
    private static final List<Group> FRAME_ORDER = List.of(Group.BEGIN, Group.SHADOW, Group.SHADOWCOMP,
            Group.PREPARE, Group.GBUFFERS, Group.DEFERRED, Group.COMPOSITE, Group.FINAL);
    private static final String IMAGE_CLEAR_STEP = "the image clear at frame start";
    private static final String WORLD_STEP = "the world geometry";
    private static final int NEXT_STEP = 1;

    private LumenManifestAsync() {
    }

    static String blocker(List<PassUse> passes, Set<String> imagesClearedEachFrame, PassUse pass) {
        if (!pass.isCompute()) {
            return "only works on compute passes";
        }
        if (pass.readsTargets()) {
            return "needs a pass that reads no targets; targets are drawn by OpenGL";
        }
        if (pass.usesBuffers()) {
            return "needs a pass that uses no buffers; only images are shared with the compute queue";
        }
        if (pass.writtenResources().isEmpty()) {
            return "needs a pass that writes images";
        }
        List<Step> frame = frame(passes, imagesClearedEachFrame);
        int producer = indexOf(frame, pass);
        Step reader = frame.get((producer + NEXT_STEP) % frame.size());
        if (!Collections.disjoint(reader.touchedResources(), pass.writtenResources())) {
            return "has nothing to run next to: " + reader.label() + " uses what it writes right after it";
        }
        return null;
    }

    private static List<Step> frame(List<PassUse> passes, Set<String> imagesClearedEachFrame) {
        List<Step> frame = new ArrayList<>();
        frame.add(new Step(null, IMAGE_CLEAR_STEP, imagesClearedEachFrame));
        for (Group group : FRAME_ORDER) {
            if (group == Group.GBUFFERS) {
                frame.add(new Step(null, WORLD_STEP, Set.of()));
            }
            for (PassUse pass : passes) {
                if (pass.id().kind().group() == group) {
                    frame.add(new Step(pass, pass.name(), pass.touchedResources()));
                }
            }
        }
        return frame;
    }

    private static int indexOf(List<Step> frame, PassUse pass) {
        for (int index = 0; index < frame.size(); index++) {
            if (frame.get(index).pass() == pass) {
                return index;
            }
        }
        throw new IllegalArgumentException(pass.name() + " is not in the frame");
    }

    record PassUse(LumenProgramId id, String name, boolean isCompute, boolean readsTargets, boolean usesBuffers,
            Set<String> readResources, Set<String> writtenResources) {
        Set<String> touchedResources() {
            Set<String> touched = new HashSet<>(this.readResources);
            touched.addAll(this.writtenResources);
            return touched;
        }
    }

    private record Step(PassUse pass, String label, Set<String> touchedResources) {
    }
}

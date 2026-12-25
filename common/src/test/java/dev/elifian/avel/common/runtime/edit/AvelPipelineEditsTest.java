package dev.elifian.avel.common.runtime.edit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.graph.AvelGraphEdit;
import dev.elifian.avel.common.graph.AvelGraphOperation;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AvelPipelineEditsTest {
    @TempDir
    Path directory;

    @Test
    void savedEditsLoadBackPerProfile() throws IOException {
        Path file = AvelPipelineEdits.file(this.directory, "Pack.zip");
        AvelPipelineEdits edits = AvelPipelineEdits.load(file, "high");
        edits.put(new AvelGraphOperation.SetParameter("BLOOM", 0.5), List.of());
        edits.put(new AvelGraphOperation.Disable("composite1"), List.of());
        assertTrue(edits.isDirty());
        edits.save();
        assertFalse(edits.isDirty());

        AvelPipelineEdits loaded = AvelPipelineEdits.load(file, "high");
        assertEquals(edits.edits(), loaded.edits());
        assertTrue(loaded.loadProblems().isEmpty());
        assertTrue(AvelPipelineEdits.load(file, "low").edits().isEmpty());
    }

    @Test
    void undoAndRedoStepThroughChanges() {
        AvelPipelineEdits edits = AvelPipelineEdits.load(this.directory.resolve("none.json"), AvelPipelineEdits.CUSTOM_PROFILE);
        edits.put(new AvelGraphOperation.SetParameter("BLOOM", 0.5), List.of());
        edits.put(new AvelGraphOperation.SetParameter("BLOOM", 0.8), List.of());
        edits.undo();
        assertEquals(0.5, ((AvelGraphOperation.SetParameter) edits.edits().get(0).operation()).value());
        edits.redo();
        assertEquals(0.8, ((AvelGraphOperation.SetParameter) edits.edits().get(0).operation()).value());
        assertFalse(edits.canRedo());
    }

    @Test
    void resetNodeDropsOnlyThatNodesEdits() {
        AvelPipelineEdits edits = AvelPipelineEdits.load(this.directory.resolve("none.json"), AvelPipelineEdits.CUSTOM_PROFILE);
        edits.put(new AvelGraphOperation.Disable("composite1"), List.of());
        edits.put(new AvelGraphOperation.Rebind("composite1", "colortex0", "colortex1"), List.of());
        edits.put(new AvelGraphOperation.Disable("composite10"), List.of());
        edits.resetNode("composite1");
        assertEquals(List.of(new AvelGraphEdit(AvelPipelineEdits.OWNER, 0, new AvelGraphOperation.Disable("composite10"))), edits.edits());
    }

    @Test
    void playerEditOutranksModEditOfSameTarget() {
        AvelPipelineEdits edits = AvelPipelineEdits.load(this.directory.resolve("none.json"), AvelPipelineEdits.CUSTOM_PROFILE);
        List<AvelGraphEdit> others = List.of(new AvelGraphEdit("somemod:bloom", 7, new AvelGraphOperation.SetParameter("BLOOM", 1.0)));
        edits.put(new AvelGraphOperation.SetParameter("BLOOM", 0.0), others);
        assertEquals(8, edits.edits().get(0).priority());
    }

    @Test
    void savingWithoutEditsRemovesTheFile() throws IOException {
        Path file = AvelPipelineEdits.file(this.directory, "Pack");
        AvelPipelineEdits edits = AvelPipelineEdits.load(file, "high");
        edits.put(new AvelGraphOperation.Disable("final"), List.of());
        edits.save();
        edits.resetAll();
        edits.save();
        assertFalse(Files.exists(file));
    }
}

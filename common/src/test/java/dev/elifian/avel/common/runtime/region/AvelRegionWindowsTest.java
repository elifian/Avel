package dev.elifian.avel.common.runtime.region;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

final class AvelRegionWindowsTest {
    private static final String OWNER = "mod";
    private static final String PASS = "composite";
    private static final String UNIFORM = "playerMood";
    private static final float MAIN_VIEW = 0.25f;
    private static final float WINDOW_VIEW = 0.75f;

    private final AvelFrameWriter frame = new AvelFrameWriter();
    private final List<String> events = new ArrayList<>();
    private final FakeHost host = new FakeHost();
    private final AvelRegionWindows windows = new AvelRegionWindows(this.frame, this.host);
    private final AvelRegionWindows.Replay replay = new AvelRegionWindows.Replay() {
        @Override
        public void draw(int x, int y, int width, int height, AvelRegionWindows.Mask mask) {
            AvelRegionWindowsTest.this.events.add("draw " + x + "," + y + " " + width + "x" + height + " " + mask + " " + AvelRegionWindowsTest.this.frame.read(UNIFORM)[0]);
        }

        @Override
        public void carryOver(int x, int y, int width, int height) {
            AvelRegionWindowsTest.this.events.add("carry " + x + "," + y + " " + width + "x" + height);
        }
    };

    @AfterEach
    void closeFrame() {
        this.frame.close();
    }

    @Test
    void replayDrawsTheBandsAroundAWindowThenTheWindowWithItsOwnUniforms() {
        this.drawWindow(1, 1, 2, 2);
        assertEquals(MAIN_VIEW, this.frame.read(UNIFORM)[0], "closing a window puts the main view's uniforms back");
        this.events.clear();
        this.windows.replay(PASS, 4, 4, this.replay);
        assertEquals(List.of(
                "draw 0,0 4x1 NONE 0.25",
                "draw 0,1 1x2 NONE 0.25",
                "draw 3,1 1x2 NONE 0.25",
                "draw 0,3 4x1 NONE 0.25",
                "enter",
                "draw 1,1 2x2 NONE 0.75",
                "exit"), this.events);
        assertEquals(MAIN_VIEW, this.frame.read(UNIFORM)[0]);
    }

    @Test
    void windowWhoseOwnerSkipsThePassKeepsItsPreviousContents() {
        this.host.skipped = PASS;
        this.drawWindow(0, 0, 2, 4);
        this.events.clear();
        this.windows.replay(PASS, 4, 4, this.replay);
        assertEquals(List.of("draw 2,0 2x4 NONE 0.25", "carry 0,0 2x4"), this.events);
    }

    @Test
    void shapedWindowDrawsInsideTheShapeWithItsViewAndAroundItWithTheMainView() {
        this.drawShapedWindow(0, 0, 4, 4);
        this.events.clear();
        this.windows.replay(PASS, 4, 4, this.replay);
        assertEquals(List.of("enter", "draw 0,0 4x4 INSIDE 0.75", "exit", "draw 0,0 4x4 OUTSIDE 0.25"), this.events);
    }

    @Test
    void resetForgetsTheWindowsOfThePreviousFrame() {
        this.drawWindow(1, 1, 2, 2);
        this.windows.reset();
        this.events.clear();
        this.windows.replay(PASS, 4, 4, this.replay);
        assertEquals(List.of("draw 0,0 4x4 NONE 0.25"), this.events);
    }

    private void drawWindow(int x, int y, int width, int height) {
        this.openWindow(x, y, width, height);
        this.windows.close();
    }

    /** The mask depth itself is only handed to the replay's draws, which this test records without reading it. */
    private void drawShapedWindow(int x, int y, int width, int height) {
        this.openWindow(x, y, width, height);
        this.windows.markShaped(null);
        this.windows.close();
    }

    private void openWindow(int x, int y, int width, int height) {
        this.frame.scalar(UNIFORM, MAIN_VIEW);
        this.windows.open(OWNER, x, y, width, height);
        this.frame.scalar(UNIFORM, WINDOW_VIEW);
        this.windows.markUniformsWritten();
    }

    private final class FakeHost implements AvelRegionWindows.Host {
        private String skipped = "";

        @Override
        public boolean skips(String owner, String pass) {
            return pass.equals(this.skipped);
        }

        @Override
        public void enterWindow() {
            AvelRegionWindowsTest.this.events.add("enter");
        }

        @Override
        public void exitWindow() {
            AvelRegionWindowsTest.this.events.add("exit");
        }
    }
}

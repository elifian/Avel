package dev.elifian.avel.common.gui.profiler;

import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.ACCENT;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.HEADER_COLOR;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.MUTED_COLOR;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.PADDING;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.PANEL_COLOR;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.TEXT_COLOR;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.colored;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.fill;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.text;

import dev.elifian.avel.common.api.menu.AvelMenuColor;
import dev.elifian.avel.common.profiler.record.AvelRecordingStatus;
import dev.elifian.avel.common.profiler.record.AvelRecordingStatus.State;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/** The line under the profiler panel, or alone without it: recording time and lags, then whether the profile was saved. */
final class AvelRecordingStrip {
    static final int HEIGHT = 12;
    private static final int TEXT_Y = 2;
    private static final int TEXT_GAP = 12;
    private static final int DOT_SIZE = 5;
    private static final int DOT_Y = 3;
    private static final int TEXT_AFTER_DOT = PADDING + DOT_SIZE + 3;
    private static final int DOT_RGB = 0xFF4B42;
    private static final long DOT_PERIOD_MILLIS = 1_600L;
    private static final float DOT_MIN_ALPHA = 0.35F;
    private static final int LAGS_COLOR = 0xFFFFAA00;
    private static final long OUTCOME_NANOS = 5_000_000_000L;
    private static final long NOT_SHOWN = -1L;
    private static final long NANOS_PER_SECOND = 1_000_000_000L;
    private static final String KEY = "avel.profiler.recording";

    private AvelRecordingStatus status;
    private State textState;
    private long textSeconds;
    private int textLags;
    private FormattedCharSequence message;
    private FormattedCharSequence lags;
    private int messageWidth;
    private int lagsWidth;
    private long outcomeShownNanos;

    /** Takes over the current status and returns whether the strip has something to show. The outcome stays for a few seconds after it is first seen, not after the stop: a settings screen may cover it. */
    boolean update(AvelRecordingStatus current, Font font) {
        if (current == null) return false;
        long nowNanos = ChaosClock.nanos();
        if (current != this.status) {
            this.status = current;
            this.textState = null;
            this.outcomeShownNanos = NOT_SHOWN;
        }
        State state = current.state();
        if (state == State.SAVED || state == State.FAILED) {
            if (this.outcomeShownNanos == NOT_SHOWN) this.outcomeShownNanos = nowNanos;
            if (nowNanos - this.outcomeShownNanos > OUTCOME_NANOS) return false;
        }
        long seconds = state == State.RECORDING ? (nowNanos - current.startNanos()) / NANOS_PER_SECOND : this.textSeconds;
        if (state != this.textState || seconds != this.textSeconds || current.lagCount() != this.textLags) layOut(font, state, seconds, current.lagCount());
        return true;
    }

    int minWidth() {
        return messageX() + this.messageWidth + TEXT_GAP + this.lagsWidth + PADDING;
    }

    void draw(GuiGraphics graphics, Font font, int left, int top, int width) {
        fill(graphics, left, top, left + width, top + HEIGHT, PANEL_COLOR);
        fill(graphics, left, top, left + width, top + HEIGHT, HEADER_COLOR);
        if (this.textState == State.RECORDING) drawDot(graphics, left + PADDING, top + DOT_Y);
        else fill(graphics, left, top, left + 1, top + HEIGHT, edgeColor(this.textState));
        text(graphics, font, this.message, left + messageX(), top + TEXT_Y, this.textState == State.RECORDING ? MUTED_COLOR : TEXT_COLOR);
        text(graphics, font, this.lags, left + width - PADDING - this.lagsWidth, top + TEXT_Y, this.textLags > 0 ? LAGS_COLOR : MUTED_COLOR);
    }

    private void layOut(Font font, State state, long seconds, int lagCount) {
        this.textState = state;
        this.textSeconds = seconds;
        this.textLags = lagCount;
        this.message = message(state, seconds).getVisualOrderText();
        this.messageWidth = font.width(this.message);
        this.lags = Component.translatable(KEY + ".lags", lagCount).getVisualOrderText();
        this.lagsWidth = font.width(this.lags);
    }

    private int messageX() {
        return this.textState == State.RECORDING ? TEXT_AFTER_DOT : PADDING;
    }

    private static MutableComponent message(State state, long seconds) {
        return switch (state) {
            case RECORDING -> Component.translatable(KEY, colored(Component.literal(clock(seconds)), TEXT_COLOR));
            case SAVING -> Component.translatable(KEY + ".saving");
            case SAVED -> Component.translatable(KEY + ".saved");
            case FAILED -> Component.translatable(KEY + ".failed");
        };
    }

    private static int edgeColor(State state) {
        return switch (state) {
            case RECORDING, SAVING -> ACCENT;
            case SAVED -> AvelMenuColor.SUCCESS.defaultArgb();
            case FAILED -> AvelMenuColor.ERROR.defaultArgb();
        };
    }

    private static String clock(long seconds) {
        long minutes = seconds / 60L;
        if (minutes < 60L) return String.format(Locale.ROOT, "%d:%02d", minutes, seconds % 60L);
        return String.format(Locale.ROOT, "%d:%02d:%02d", minutes / 60L, minutes % 60L, seconds % 60L);
    }

    private static void drawDot(GuiGraphics graphics, int left, int top) {
        float phase = ChaosClock.millis() % DOT_PERIOD_MILLIS / (float) DOT_PERIOD_MILLIS;
        float alpha = Mth.lerp(0.5F + 0.5F * Mth.cos(Mth.TWO_PI * phase), DOT_MIN_ALPHA, 1.0F);
        int color = Math.round(255.0F * alpha) << 24 | DOT_RGB;
        int right = left + DOT_SIZE;
        int bottom = top + DOT_SIZE;
        fill(graphics, left + 1, top, right - 1, top + 1, color);
        fill(graphics, left, top + 1, right, bottom - 1, color);
        fill(graphics, left + 1, bottom - 1, right - 1, bottom, color);
    }
}

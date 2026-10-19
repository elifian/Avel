package dev.elifian.avel.common.gui;

//#if MC < 26.3
import com.mojang.blaze3d.vertex.PoseStack;
//#endif
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.pack.AvelLoadingStatus;
import dev.elifian.avel.common.runtime.pack.AvelWorldLoading;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class AvelLoadingBar {
    private static final int SCREEN_MARGIN = 6;
    private static final int BAR_WIDTH = 140;
    private static final int MAX_WIDGET_SCREEN_SHARE = 4;
    private static final int BAR_HEIGHT = 3;
    private static final int BACKING_BORDER = 1;
    private static final int LABEL_GAP = 2;
    private static final int BACKING_COLOR = 0x80000000;
    private static final int TRACK_COLOR = 0x40FFFFFF;
    private static final int FILL_COLOR = 0xFFFFFFFF;
    private static final int LABEL_COLOR = 0xFFFFFFFF;
    private static final String COUNTER_SEPARATOR = "  ";
    private static final String STAGE_TRANSLATION_PREFIX = "avel.loading.stage.";
//#if MC < 26.3
    private static final float ABOVE_SCREENS_Z = 1000.0f;
//#endif
    private static final float FULL_OPACITY = 1.0f;
    private static final long FADE_OUT_MILLIS = 600L;
    private static final long MINIMUM_LABEL_MILLIS = 400L;
    private static final long SWEEP_PERIOD_MILLIS = 1200L;
    private static final float SWEEP_WIDTH_FRACTION = 0.25f;
    private static final Span FINISHED_SPAN = new Span(0.0f, 1.0f);
    private static final int ALPHA_SHIFT = 24;
    private static final int RGB_MASK = 0x00FFFFFF;
    private static final int MAXIMUM_ALPHA = 0xFF;
    private static final int MINIMUM_TEXT_ALPHA = 4;
    private static final long NOT_FADING = -1L;
    private static final Map<AvelLoadingStatus.Stage, LabelHistory> LABEL_HISTORIES = new EnumMap<>(AvelLoadingStatus.Stage.class);

    private static AvelLoadingStatus shownStatus;
    private static AvelLoadingStatus.Stage labelStage;
    private static int labelVariant;
    private static long labelShownSinceMillis;
    private static long fadeStartMillis = NOT_FADING;
    private static Screen placedScreen;
    private static int placedWidth;
    private static int placedHeight;
    private static int placedTop;

    private AvelLoadingBar() {
    }

    public static void draw(GuiGraphics graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.getOverlay() != null || AvelWorldLoading.isLoadingScreenShown()) {
            return;
        }
        AvelLoadingStatus status = AvelRuntimeManager.get().loadingStatus();
        long now = Util.getMillis();
        if (status != null) {
            shownStatus = status;
            fadeStartMillis = NOT_FADING;
            holdLabelStage(status.stage(), now);
            drawStatus(graphics, status, filledSpan(status, now), FULL_OPACITY);
            return;
        }
        if (shownStatus == null) {
            return;
        }
        if (fadeStartMillis == NOT_FADING) {
            fadeStartMillis = now;
        }
        float opacity = FULL_OPACITY - (float) (now - fadeStartMillis) / FADE_OUT_MILLIS;
        if (opacity <= 0.0f) {
            shownStatus = null;
            labelStage = null;
            return;
        }
        drawStatus(graphics, shownStatus.finished(), FINISHED_SPAN, opacity);
    }

    private static void holdLabelStage(AvelLoadingStatus.Stage stage, long now) {
        boolean hasBeenReadable = now - labelShownSinceMillis >= MINIMUM_LABEL_MILLIS;
        if (labelStage == null || stage != labelStage && hasBeenReadable) {
            labelStage = stage;
            labelVariant = pickLabelVariant(stage);
            labelShownSinceMillis = now;
        }
    }

    private static int pickLabelVariant(AvelLoadingStatus.Stage stage) {
        int count = labelVariantCount(stage);
        LabelHistory history = LABEL_HISTORIES.computeIfAbsent(stage, ignored -> new LabelHistory());
        if (history.uses.length != count) {
            history.uses = Arrays.copyOf(history.uses, count);
        }
        double[] weights = new double[count];
        double totalWeight = 0.0;
        for (int i = 0; i < count; i++) {
            boolean isRepeat = count > 1 && i == history.lastVariant;
            double rarity = 1.0 + history.uses[i];
            weights[i] = isRepeat ? 0.0 : 1.0 / (rarity * rarity);
            totalWeight += weights[i];
        }
        double roll = ThreadLocalRandom.current().nextDouble(totalWeight);
        int chosen = count - 1;
        for (int i = 0; i < count; i++) {
            roll -= weights[i];
            if (roll < 0.0) {
                chosen = i;
                break;
            }
        }
        history.uses[chosen]++;
        history.lastVariant = chosen;
        return chosen;
    }

    private static int labelVariantCount(AvelLoadingStatus.Stage stage) {
        Language language = Language.getInstance();
        int count = 0;
        while (language.has(stageTranslationKey(stage, count))) {
            count++;
        }
        return Math.max(1, count);
    }

    private static Span filledSpan(AvelLoadingStatus status, long now) {
        if (status.isCounted()) {
            return new Span(0.0f, status.completedFraction());
        }
        float sweepPhase = (float) (now % SWEEP_PERIOD_MILLIS) / SWEEP_PERIOD_MILLIS;
        float sweepStart = sweepPhase * (1.0f + SWEEP_WIDTH_FRACTION) - SWEEP_WIDTH_FRACTION;
        return new Span(sweepStart, sweepStart + SWEEP_WIDTH_FRACTION);
    }

    private static void drawStatus(GuiGraphics graphics, AvelLoadingStatus status, Span filled, float opacity) {
        int right = graphics.guiWidth() - SCREEN_MARGIN;
        int barTop = barTopClearOfWidgets(graphics, right);
//#if MC >= 26.3
        //$$ graphics.nextStratum();
        //$$ drawBar(graphics, right - BAR_WIDTH, barTop, filled, opacity);
        //$$ drawLabel(graphics, status, right, barTop, opacity);
//#else
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(0.0f, 0.0f, ABOVE_SCREENS_Z);
        drawBar(graphics, right - BAR_WIDTH, barTop, filled, opacity);
        drawLabel(graphics, status, right, barTop, opacity);
        pose.popPose();
//#endif
    }

    private static int barTopClearOfWidgets(GuiGraphics graphics, int right) {
        int bottomTop = graphics.guiHeight() - SCREEN_MARGIN - BAR_HEIGHT;
        Screen screen = Minecraft.getInstance().screen;
        if (screen == null) {
            placedScreen = null;
            return bottomTop;
        }
        if (screen == placedScreen && graphics.guiWidth() == placedWidth && graphics.guiHeight() == placedHeight) {
            return placedTop;
        }
        Font font = Minecraft.getInstance().font;
        int aboveBar = BACKING_BORDER + LABEL_GAP + font.lineHeight;
        int left = right - BAR_WIDTH - BACKING_BORDER;
        List<ScreenRectangle> widgets = new ArrayList<>();
        collectRectangles(screen.children(), graphics.guiHeight() / MAX_WIDGET_SCREEN_SHARE, widgets);
        int topTop = SCREEN_MARGIN + aboveBar;
        placedTop = overlapsAny(widgets, left, right, bottomTop - aboveBar, bottomTop + BAR_HEIGHT + BACKING_BORDER) ? topTop : bottomTop;
        placedScreen = screen;
        placedWidth = graphics.guiWidth();
        placedHeight = graphics.guiHeight();
        return placedTop;
    }

    private static boolean overlapsAny(List<ScreenRectangle> widgets, int left, int right, int top, int bottom) {
        for (ScreenRectangle widget : widgets) {
            if (widget.left() < right + BACKING_BORDER && widget.right() > left && widget.top() < bottom && widget.bottom() > top) {
                return true;
            }
        }
        return false;
    }

    private static void collectRectangles(List<? extends GuiEventListener> children, int maxHeight, List<ScreenRectangle> into) {
        for (GuiEventListener child : children) {
            ScreenRectangle rectangle = child.getRectangle();
            if (child instanceof ContainerEventHandler container) {
                collectRectangles(container.children(), maxHeight, into);
            } else if (rectangle.width() > 0 && rectangle.height() > 0 && rectangle.height() <= maxHeight) {
                into.add(rectangle);
            }
        }
    }

    private static void drawBar(GuiGraphics graphics, int left, int top, Span filled, float opacity) {
        int right = left + BAR_WIDTH;
        int bottom = top + BAR_HEIGHT;
        graphics.fill(left - BACKING_BORDER, top - BACKING_BORDER, right + BACKING_BORDER, bottom + BACKING_BORDER, withOpacity(BACKING_COLOR, opacity));
        graphics.fill(left, top, right, bottom, withOpacity(TRACK_COLOR, opacity));
        int filledLeft = left + Math.max(0, Math.round(filled.start() * BAR_WIDTH));
        int filledRight = left + Math.min(BAR_WIDTH, Math.round(filled.end() * BAR_WIDTH));
        if (filledRight > filledLeft) {
            graphics.fill(filledLeft, top, filledRight, bottom, withOpacity(FILL_COLOR, opacity));
        }
    }

    private static void drawLabel(GuiGraphics graphics, AvelLoadingStatus status, int right, int barTop, float opacity) {
        int color = withOpacity(LABEL_COLOR, opacity);
        if (alphaOf(color) < MINIMUM_TEXT_ALPHA) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        Component label = label(status);
        int top = barTop - BACKING_BORDER - LABEL_GAP - font.lineHeight;
        graphics.drawString(font, label, right - font.width(label), top, color, true);
    }

    private static Component label(AvelLoadingStatus status) {
        MutableComponent label = Component.translatable(stageTranslationKey(labelStage, labelVariant));
        if (status.isCounted()) {
            Component counter = Component.literal(status.completedUnits() + "/" + status.totalUnits()).withStyle(ChatFormatting.GRAY);
            label.append(COUNTER_SEPARATOR).append(counter);
        }
        return label;
    }

    private static String stageTranslationKey(AvelLoadingStatus.Stage stage, int variant) {
        return STAGE_TRANSLATION_PREFIX + stage.name().toLowerCase(Locale.ROOT) + '.' + variant;
    }

    private static int withOpacity(int color, float opacity) {
        int alpha = Math.min(MAXIMUM_ALPHA, Math.round(alphaOf(color) * opacity));
        return alpha << ALPHA_SHIFT | color & RGB_MASK;
    }

    private static int alphaOf(int color) {
        return color >>> ALPHA_SHIFT;
    }

    private record Span(float start, float end) {
    }

    private static final class LabelHistory {
        private int[] uses = new int[0];
        private int lastVariant = -1;
    }
}

package dev.elifian.avel.common.gui.menu;

import com.google.common.primitives.Doubles;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.menu.AvelMenuColor;
import dev.elifian.avel.common.api.menu.AvelMenuContext;
import dev.elifian.avel.common.api.menu.AvelMenuLayer;
import dev.elifian.avel.common.api.menu.AvelMenuScreen;
import dev.elifian.avel.common.api.menu.AvelMenuStyle;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.option.AvelOptionSet;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.control.AvelMenuStylesImpl.AppliedMenuStyle;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.api.gui.ChaosGuiPasses;
//#endif

public final class AvelMenuPainter {
    private static final AvelMenuColor[] COLORS = AvelMenuColor.values();
    private static final AvelMenuPainter INSTANCE = new AvelMenuPainter();
    private static final float FULL_WEIGHT = 1.0f;
    private static final float MILLIS_PER_SECOND = 1000.0f;
    private static final double OPTION_ON = 1.0;
    private static final double OPTION_OFF = 0.0;
    private static final float HOVER_FADE_SECONDS = 0.25f;

    private final long startMillis = ChaosClock.millis();
    private final AvelMenuGpuLayers gpuLayers = new AvelMenuGpuLayers();
    private final int[] colors = new int[COLORS.length];
    private final List<PlacedLayer> layers = new ArrayList<>();
    private final Set<AvelMenuLayer> failedRenderers = Collections.newSetFromMap(new IdentityHashMap<>());
    private final ToDoubleFunction<String> optionNumbers = this::optionNumber;
    private final Map<String, Float> hoverLevels = new HashMap<>();
    private final ToDoubleFunction<String> optionHovers = name -> this.hoverLevels.getOrDefault(name, 0.0f);
    private String hoveredOption;
    private long hoverUpdatedMillis;
    private UnaryOperator<String> screenOptionValues;
    private AvelMenuScreen screen;
    private String page;

    private AvelMenuPainter() {
        this.resetColors();
    }

    public static AvelMenuPainter get() {
        return INSTANCE;
    }

    public void begin(AvelMenuScreen screen, String page, UnaryOperator<String> screenOptionValues) {
        this.screen = screen;
        this.page = page;
        this.screenOptionValues = screenOptionValues;
        this.resetColors();
        this.layers.clear();
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        AvelPack pack = manager.loadedPack();
        if (screen == AvelMenuScreen.OPTIONS && pack != null && pack.menu() != null) {
            this.apply(pack.menu(), FULL_WEIGHT);
        }
        for (AppliedMenuStyle applied : manager.menuStyles().applied(screen)) {
            this.apply(applied.style(), applied.weight());
        }
        this.gpuLayers.releaseUnused(ChaosClock.millis());
    }

    public void hoverOption(String optionName) {
        this.hoveredOption = optionName;
    }

    public int color(AvelMenuColor color) {
        return this.colors[color.ordinal()];
    }

    public void paint(GuiGraphics graphics, AvelMenuLayer.Placement placement, int mouseX, int mouseY) {
        this.paint(graphics, placement, mouseX, mouseY, graphics.guiWidth(), FULL_WEIGHT);
    }

    public void paint(GuiGraphics graphics, AvelMenuLayer.Placement placement, int mouseX, int mouseY, int clipRight, float opacity) {
        if (!AvelRuntimeManager.get().setting(AvelConfig.MENU_FOLLOWS_CURSOR)) {
            mouseX = graphics.guiWidth() / 2;
            mouseY = graphics.guiHeight() / 2;
        }
        AvelMenuFrame frame = null;
        for (PlacedLayer placed : this.layers) {
            if (placed.layer().placement() != placement) continue;
            if (frame == null) frame = this.frame(mouseX, mouseY, clipRight, opacity);
            this.paintLayer(graphics, placed, frame, mouseX, mouseY);
        }
    }

    /** Draws texture as it is into a GUI rectangle, in order with what the screen drew before. */
    public void paintTexture(GuiGraphics graphics, ChaosGpuTexture texture, int left, int top, int width, int height) {
        Minecraft minecraft = Minecraft.getInstance();
        double guiScale = minecraft.getWindow().getGuiScale();
        int targetHeight = minecraft.getMainRenderTarget().height;
        int x = (int) Math.round(left * guiScale);
        int y = targetHeight - (int) Math.round((top + height) * guiScale);
        this.drawInOrder(graphics, () -> this.gpuLayers.drawPreview(texture, x, y, (int) Math.round(width * guiScale), (int) Math.round(height * guiScale)));
    }

    private void drawLayer(GuiGraphics graphics, PlacedLayer placed, AvelMenuFrame frame, int mouseX, int mouseY) {
        if (placed.layer().kind() == AvelMenuLayer.Kind.CUSTOM) {
            this.paintCustom(graphics, placed, frame, mouseX, mouseY);
        } else {
            this.gpuLayers.draw(placed.layer(), placed.opacity() * frame.opacity(), frame);
        }
    }

    private void apply(AvelMenuStyle style, float weight) {
        for (Map.Entry<AvelMenuColor, Integer> color : style.colors().entrySet()) {
            int index = color.getKey().ordinal();
            this.colors[index] = mix(this.colors[index], color.getValue(), weight);
        }
        for (AvelMenuLayer layer : style.layers()) {
            float opacity = layer.opacity() * weight;
            if (opacity > 0.0f && layer.showsOn(this.page)) this.layers.add(new PlacedLayer(layer, opacity));
        }
    }

    private void paintCustom(GuiGraphics graphics, PlacedLayer placed, AvelMenuFrame frame, int mouseX, int mouseY) {
        AvelMenuLayer layer = placed.layer();
        if (this.failedRenderers.contains(layer)) return;
        AvelMenuContext context = new AvelMenuContext(this.screen, this.page, graphics.guiWidth(), graphics.guiHeight(), mouseX, mouseY, frame.seconds(), placed.opacity() * frame.opacity());
        boolean isClipped = frame.clipWidth() < frame.width();
        if (isClipped) {
            graphics.enableScissor(0, 0, Math.round(frame.clipWidth() / frame.guiScale()), graphics.guiHeight());
        }
        try {
            layer.renderer().render(graphics, context);
        } catch (RuntimeException exception) {
            this.failedRenderers.add(layer);
            Avel.LOGGER.error("Menu layer {} failed and is disabled", layer.label(), exception);
        } finally {
            if (isClipped) graphics.disableScissor();
        }
    }

    private AvelMenuFrame frame(int mouseX, int mouseY, int clipRight, float opacity) {
        Minecraft minecraft = Minecraft.getInstance();
        RenderTarget target = minecraft.getMainRenderTarget();
        float guiScale = (float) minecraft.getWindow().getGuiScale();
        long nowMillis = ChaosClock.millis();
        this.updateHoverLevels(nowMillis);
        int clipWidth = Math.min(target.width, Math.round(clipRight * guiScale));
        return new AvelMenuFrame(target.width, target.height, clipWidth, opacity, guiScale, mouseX * guiScale, target.height - mouseY * guiScale, (nowMillis - this.startMillis) / MILLIS_PER_SECOND, this.color(AvelMenuColor.ACCENT), nowMillis, this.optionNumbers, this.optionHovers);
    }

    private void updateHoverLevels(long nowMillis) {
        float step = Math.min((nowMillis - this.hoverUpdatedMillis) / MILLIS_PER_SECOND / HOVER_FADE_SECONDS, FULL_WEIGHT);
        this.hoverUpdatedMillis = nowMillis;
        if (this.hoveredOption != null) this.hoverLevels.putIfAbsent(this.hoveredOption, 0.0f);
        this.hoverLevels.replaceAll((name, level) -> name.equals(this.hoveredOption) ? Math.min(level + step, FULL_WEIGHT) : Math.max(level - step, 0.0f));
        this.hoverLevels.values().removeIf(level -> level <= 0.0f);
    }

    private double optionNumber(String name) {
        AvelPack pack = AvelRuntimeManager.get().loadedPack();
        String value = this.screenOptionValues.apply(name);
        if (value == null && pack != null) value = pack.options().value(name);
        if (value == null || value.equals("false")) return OPTION_OFF;
        if (value.equals("true")) return OPTION_ON;
        Double number = Doubles.tryParse(value);
        if (number != null) return number;
        AvelOptionSet.AvelOption option = pack == null ? null : pack.options().options().get(name);
        return option == null ? OPTION_OFF : Math.max(option.allowed().indexOf(value), 0);
    }

    private void resetColors() {
        for (AvelMenuColor color : COLORS) this.colors[color.ordinal()] = color.defaultArgb();
    }

    private static int mix(int fromArgb, int toArgb, float weight) {
        if (weight >= FULL_WEIGHT) return toArgb;
        int mixed = 0;
        for (int shift = 0; shift < Integer.SIZE; shift += Byte.SIZE) {
            int from = fromArgb >>> shift & 0xFF;
            int to = toArgb >>> shift & 0xFF;
            mixed |= Math.round(from + (to - from) * weight) << shift;
        }
        return mixed;
    }

    private record PlacedLayer(AvelMenuLayer layer, float opacity) {
    }

    private void paintLayer(GuiGraphics graphics, PlacedLayer placed, AvelMenuFrame frame, int mouseX, int mouseY) {
        this.drawInOrder(graphics, () -> this.drawLayer(graphics, placed, frame, mouseX, mouseY));
    }

//#if MC >= 26.3
    //$$ private void drawInOrder(GuiGraphics graphics, Runnable draw) {
        //$$ ChaosGuiPasses.insert(graphics, draw);
    //$$ }
//#else
    private void drawInOrder(GuiGraphics graphics, Runnable draw) {
        graphics.flush();
        draw.run();
    }
//#endif
}

package dev.elifian.chaoslumen.common.gui.menu;

import com.google.common.primitives.Doubles;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuColor;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuContext;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuLayer;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuScreen;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuStyle;
import dev.elifian.chaoslumen.common.config.LumenConfig;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.control.LumenMenuStylesImpl.AppliedMenuStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import java.util.function.UnaryOperator;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

public final class LumenMenuPainter {
    private static final LumenMenuColor[] COLORS = LumenMenuColor.values();
    private static final LumenMenuPainter INSTANCE = new LumenMenuPainter();
    private static final float FULL_WEIGHT = 1.0f;
    private static final float MILLIS_PER_SECOND = 1000.0f;
    private static final double OPTION_ON = 1.0;
    private static final double OPTION_OFF = 0.0;
    private static final float HOVER_FADE_SECONDS = 0.25f;

    private final long startMillis = Util.getMillis();
    private final LumenMenuGpuLayers gpuLayers = new LumenMenuGpuLayers();
    private final int[] colors = new int[COLORS.length];
    private final List<PlacedLayer> layers = new ArrayList<>();
    private final Set<LumenMenuLayer> failedRenderers = Collections.newSetFromMap(new IdentityHashMap<>());
    private final ToDoubleFunction<String> optionNumbers = this::optionNumber;
    private final Map<String, Float> hoverLevels = new HashMap<>();
    private final ToDoubleFunction<String> optionHovers = name -> this.hoverLevels.getOrDefault(name, 0.0f);
    private String hoveredOption;
    private long hoverUpdatedMillis;
    private UnaryOperator<String> screenOptionValues;
    private LumenMenuScreen screen;
    private String page;

    private LumenMenuPainter() {
        this.resetColors();
    }

    public static LumenMenuPainter get() {
        return INSTANCE;
    }

    public void begin(LumenMenuScreen screen, String page, UnaryOperator<String> screenOptionValues) {
        this.screen = screen;
        this.page = page;
        this.screenOptionValues = screenOptionValues;
        this.resetColors();
        this.layers.clear();
        LumenRuntimeManager manager = LumenRuntimeManager.get();
        LumenPack pack = manager.loadedPack();
        if (screen == LumenMenuScreen.OPTIONS && pack != null && pack.menu() != null) {
            this.apply(pack.menu(), FULL_WEIGHT);
        }
        for (AppliedMenuStyle applied : manager.menuStyles().applied(screen)) {
            this.apply(applied.style(), applied.weight());
        }
        this.gpuLayers.releaseUnused(Util.getMillis());
    }

    public void hoverOption(String optionName) {
        this.hoveredOption = optionName;
    }

    public int color(LumenMenuColor color) {
        return this.colors[color.ordinal()];
    }

    public void paint(GuiGraphics graphics, LumenMenuLayer.Placement placement, int mouseX, int mouseY) {
        if (!LumenRuntimeManager.get().setting(LumenConfig.MENU_FOLLOWS_CURSOR)) {
            mouseX = graphics.guiWidth() / 2;
            mouseY = graphics.guiHeight() / 2;
        }
        LumenMenuFrame frame = null;
        for (PlacedLayer placed : this.layers) {
            if (placed.layer().placement() != placement) {
                continue;
            }
            if (frame == null) {
                frame = this.frame(mouseX, mouseY);
            }
            graphics.flush();
            if (placed.layer().kind() == LumenMenuLayer.Kind.CUSTOM) {
                this.paintCustom(graphics, placed, frame, mouseX, mouseY);
            } else {
                this.gpuLayers.draw(placed.layer(), placed.opacity(), frame);
            }
        }
    }

    private void apply(LumenMenuStyle style, float weight) {
        for (Map.Entry<LumenMenuColor, Integer> color : style.colors().entrySet()) {
            int index = color.getKey().ordinal();
            this.colors[index] = mix(this.colors[index], color.getValue(), weight);
        }
        for (LumenMenuLayer layer : style.layers()) {
            float opacity = layer.opacity() * weight;
            if (opacity > 0.0f && layer.showsOn(this.page)) {
                this.layers.add(new PlacedLayer(layer, opacity));
            }
        }
    }

    private void paintCustom(GuiGraphics graphics, PlacedLayer placed, LumenMenuFrame frame, int mouseX,
            int mouseY) {
        LumenMenuLayer layer = placed.layer();
        if (this.failedRenderers.contains(layer)) {
            return;
        }
        LumenMenuContext context = new LumenMenuContext(this.screen, this.page, graphics.guiWidth(),
                graphics.guiHeight(), mouseX, mouseY, frame.seconds(), placed.opacity());
        try {
            layer.renderer().render(graphics, context);
        } catch (RuntimeException exception) {
            this.failedRenderers.add(layer);
            ChaosLumen.LOGGER.error("Menu layer {} failed and is disabled", layer.label(), exception);
        }
    }

    private LumenMenuFrame frame(int mouseX, int mouseY) {
        Minecraft minecraft = Minecraft.getInstance();
        RenderTarget target = minecraft.getMainRenderTarget();
        float guiScale = (float) minecraft.getWindow().getGuiScale();
        long nowMillis = Util.getMillis();
        this.updateHoverLevels(nowMillis);
        return new LumenMenuFrame(target.width, target.height, guiScale, mouseX * guiScale,
                target.height - mouseY * guiScale, (nowMillis - this.startMillis) / MILLIS_PER_SECOND,
                this.color(LumenMenuColor.ACCENT), nowMillis, this.optionNumbers, this.optionHovers);
    }

    private void updateHoverLevels(long nowMillis) {
        float step = Math.min((nowMillis - this.hoverUpdatedMillis) / MILLIS_PER_SECOND / HOVER_FADE_SECONDS,
                FULL_WEIGHT);
        this.hoverUpdatedMillis = nowMillis;
        if (this.hoveredOption != null) {
            this.hoverLevels.putIfAbsent(this.hoveredOption, 0.0f);
        }
        this.hoverLevels.replaceAll((name, level) -> name.equals(this.hoveredOption)
                ? Math.min(level + step, FULL_WEIGHT) : Math.max(level - step, 0.0f));
        this.hoverLevels.values().removeIf(level -> level <= 0.0f);
    }

    private double optionNumber(String name) {
        LumenPack pack = LumenRuntimeManager.get().loadedPack();
        String value = this.screenOptionValues.apply(name);
        if (value == null && pack != null) {
            value = pack.options().value(name);
        }
        if (value == null || value.equals("false")) {
            return OPTION_OFF;
        }
        if (value.equals("true")) {
            return OPTION_ON;
        }
        Double number = Doubles.tryParse(value);
        if (number != null) {
            return number;
        }
        LumenOptionSet.LumenOption option = pack == null ? null : pack.options().options().get(name);
        return option == null ? OPTION_OFF : Math.max(option.allowed().indexOf(value), 0);
    }

    private void resetColors() {
        for (LumenMenuColor color : COLORS) {
            this.colors[color.ordinal()] = color.defaultArgb();
        }
    }

    private static int mix(int fromArgb, int toArgb, float weight) {
        if (weight >= FULL_WEIGHT) {
            return toArgb;
        }
        int mixed = 0;
        for (int shift = 0; shift < Integer.SIZE; shift += Byte.SIZE) {
            int from = fromArgb >>> shift & 0xFF;
            int to = toArgb >>> shift & 0xFF;
            mixed |= Math.round(from + (to - from) * weight) << shift;
        }
        return mixed;
    }

    private record PlacedLayer(LumenMenuLayer layer, float opacity) {
    }
}

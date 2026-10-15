package dev.elifian.chaoslumen.common.profiler.overlay;

//#if MC >= 1.21.1
import java.lang.reflect.Field;
//#endif
import net.minecraft.client.Minecraft;

final class LumenChlorideFpsOverlay {
    private static final int NOT_OCCUPIED = 0;
//#if MC >= 1.21.1
    private static final String CHLORIDE_CONFIG_CLASS = "me.srrapero720.chloride.ChlorideConfig";
    private static final String HIDDEN_MODE = "OFF";
    private static final String TOP_ALIGNMENT = "TOP";
    private static final int SHADOW_BOTTOM_PADDING = 1;
    private static final ChlorideFpsSettings SETTINGS = findChlorideFpsSettings();
//#endif

    private LumenChlorideFpsOverlay() {
    }

    static int occupiedTopHeight(Minecraft minecraft) {
//#if MC >= 1.21.1
        if (SETTINGS == null) {
            return NOT_OCCUPIED;
        }
        try {
            return SETTINGS.occupiedTopHeight(minecraft);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            return NOT_OCCUPIED;
        }
//#else
        //$$ return NOT_OCCUPIED;
//#endif
    }

//#if MC >= 1.21.1
    private static ChlorideFpsSettings findChlorideFpsSettings() {
        try {
            Class<?> config = Class.forName(CHLORIDE_CONFIG_CLASS, false,
                    LumenChlorideFpsOverlay.class.getClassLoader());
            return new ChlorideFpsSettings(config.getField("fpsDisplayMode"), config.getField("fpsDisplaySystemMode"),
                    config.getField("fpsDisplayVAlign"), config.getField("fpsDisplayVMargin"),
                    config.getField("fpsDisplayShadow"));
        } catch (ReflectiveOperationException | LinkageError exception) {
            return null;
        }
    }

    private record ChlorideFpsSettings(Field fpsMode, Field detailsMode, Field verticalAlignment,
            Field verticalMargin, Field hasShadow) {
        int occupiedTopHeight(Minecraft minecraft) throws IllegalAccessException {
            if (!isShown() || !isTopAligned()) {
                return NOT_OCCUPIED;
            }
            float scaledMargin = verticalMargin.getInt(null) / (float) minecraft.getWindow().getGuiScale();
            int shadowPadding = hasShadow.getBoolean(null) ? SHADOW_BOTTOM_PADDING : 0;
            return (int) (scaledMargin + minecraft.font.lineHeight) + shadowPadding;
        }

        private boolean isShown() throws IllegalAccessException {
            return !enumName(fpsMode).equals(HIDDEN_MODE) || !enumName(detailsMode).equals(HIDDEN_MODE);
        }

        private boolean isTopAligned() throws IllegalAccessException {
            return enumName(verticalAlignment).equals(TOP_ALIGNMENT);
        }

        private static String enumName(Field field) throws IllegalAccessException {
            return ((Enum<?>) field.get(null)).name();
        }
    }
//#endif
}

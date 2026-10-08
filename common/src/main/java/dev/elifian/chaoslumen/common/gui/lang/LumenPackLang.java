package dev.elifian.chaoslumen.common.gui.lang;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.LumenPackKey;
import dev.elifian.chaoslumen.common.pack.LumenResourceOverlays;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.util.Properties;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.Resource;

public final class LumenPackLang {
    static final String ENGLISH = "en_us";
    static final String OVERLAY_DIRECTORY = "chaoslumen_packlang";

    private static final String PACK_LANG_DIRECTORY = "shaders/lang/";
    private static final String LANG_EXTENSION = ".lang";

    private static LumenPackLang cachedForLastPackAndLanguage;

    private final LumenPack pack;
    private final String language;
    private final Properties packClientLanguageTable;
    private final Properties overlayTable;
    private final Properties packEnglishTable;

    public LumenPackLang(LumenPack pack, String language, Properties packClientLanguageTable, Properties overlayTable,
            Properties packEnglishTable) {
        this.pack = pack;
        this.language = language;
        this.packClientLanguageTable = packClientLanguageTable;
        this.overlayTable = overlayTable;
        this.packEnglishTable = packEnglishTable;
    }

    public static LumenPackLang of(LumenPack pack) {
        String language = clientLanguage();
        LumenPackLang lang = cachedForLastPackAndLanguage;
        if (lang == null || lang.pack != pack || !lang.language.equals(language)) {
            lang = load(pack, language);
            cachedForLastPackAndLanguage = lang;
        }
        return lang;
    }

    public static void invalidate() {
        cachedForLastPackAndLanguage = null;
    }

    public String text(String key) {
        String text = this.packClientLanguageTable.getProperty(key);
        if (text == null) {
            text = this.overlayTable.getProperty(key);
        }
        return text != null ? text : this.packEnglishTable.getProperty(key);
    }

    public String english(String key) {
        return this.packEnglishTable.getProperty(key);
    }

    private static String clientLanguage() {
        String selected = Minecraft.getInstance().getLanguageManager().getSelected();
        return selected == null ? ENGLISH : selected;
    }

    private static LumenPackLang load(LumenPack pack, String language) {
        Properties english = loadPackTable(ENGLISH);
        Properties clientLanguage = language.equals(ENGLISH) ? english : loadPackTable(language);
        Properties overlay = pack == null ? new Properties()
                : loadOverlaysInResourcePackOrder(LumenPackKey.of(pack.name()), language);
        return new LumenPackLang(pack, language, clientLanguage, overlay, english);
    }

    private static Properties loadPackTable(String languageCode) {
        Properties table = new Properties();
        String text = LumenRuntimeManager.get().readPackFile(PACK_LANG_DIRECTORY + languageCode + LANG_EXTENSION);
        if (text == null) {
            return table;
        }
        try {
            table.load(new StringReader(text));
        } catch (IOException | IllegalArgumentException exception) {
            ChaosLumen.LOGGER.warn("Malformed shader pack lang file {}{}", languageCode, LANG_EXTENSION, exception);
        }
        return table;
    }

    private static Properties loadOverlaysInResourcePackOrder(String overlayDirectoryName, String language) {
        Properties table = new Properties();
        String directory = OVERLAY_DIRECTORY + "/" + overlayDirectoryName;
        String path = directory + "/" + language + LANG_EXTENSION;
        for (Resource overlay : LumenResourceOverlays.inResourcePackOrder(directory, path)) {
            loadOverlay(table, overlay, path);
        }
        return table;
    }

    private static void loadOverlay(Properties table, Resource overlay, String path) {
        try (Reader reader = overlay.openAsReader()) {
            table.load(reader);
        } catch (IOException | IllegalArgumentException exception) {
            ChaosLumen.LOGGER.warn("Malformed shader pack lang overlay {} in {}", path, overlay.sourcePackId(),
                    exception);
        }
    }
}

package dev.elifian.avel.common.gui.lang;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.AvelPackSupport;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.util.Map;
import java.util.Properties;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.Resource;

public final class AvelPackLang {
    static final String ENGLISH = "en_us";

    private static final String PACK_LANG_DIRECTORY = "shaders/lang/";
    private static final String LANG_EXTENSION = ".lang";

    private static AvelPackLang cachedForLastPackAndLanguage;

    private final AvelPack pack;
    private final String language;
    private final Properties packClientLanguageTable;
    private final Properties overlayTable;
    private final Properties packEnglishTable;

    public AvelPackLang(AvelPack pack, String language, Properties packClientLanguageTable, Properties overlayTable, Properties packEnglishTable) {
        this.pack = pack;
        this.language = language;
        this.packClientLanguageTable = packClientLanguageTable;
        this.overlayTable = overlayTable;
        this.packEnglishTable = packEnglishTable;
    }

    public static AvelPackLang of(AvelPack pack) {
        String language = clientLanguage();
        AvelPackLang lang = cachedForLastPackAndLanguage;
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
        if (text == null) text = this.overlayTable.getProperty(key);
        return text != null ? text : this.packEnglishTable.getProperty(key);
    }

    public String english(String key) {
        return this.packEnglishTable.getProperty(key);
    }

    private static String clientLanguage() {
        String selected = Minecraft.getInstance().getLanguageManager().getSelected();
        return selected == null ? ENGLISH : selected;
    }

    private static AvelPackLang load(AvelPack pack, String language) {
        Properties english = loadPackTable(pack, ENGLISH);
        Properties clientLanguage = language.equals(ENGLISH) ? english : loadPackTable(pack, language);
        Properties overlay = pack == null ? new Properties() : loadOverlaysInResourcePackOrder(pack.name(), language);
        return new AvelPackLang(pack, language, clientLanguage, overlay, english);
    }

    private static Properties loadPackTable(AvelPack pack, String languageCode) {
        Properties table = new Properties();
        String text = AvelRuntimeManager.get().readPackFile(PACK_LANG_DIRECTORY + languageCode + LANG_EXTENSION);
        if (text != null) {
            try {
                table.load(new StringReader(text));
            } catch (IOException | IllegalArgumentException exception) {
                Avel.LOGGER.warn("Malformed shader pack lang file {}{}", languageCode, LANG_EXTENSION, exception);
            }
        }
        if (pack != null) table.putAll(pack.texts().getOrDefault(languageCode, Map.of()));
        return table;
    }

    private static Properties loadOverlaysInResourcePackOrder(String packFileName, String language) {
        Properties table = new Properties();
        String relativePath = AvelPackSupport.LANG_DIRECTORY + "/" + language + LANG_EXTENSION;
        String path = AvelPackSupport.folder(packFileName) + "/" + relativePath;
        for (Resource overlay : AvelPackSupport.filesInResourcePackOrder(packFileName, relativePath)) {
            loadOverlay(table, overlay, path);
        }
        return table;
    }

    private static void loadOverlay(Properties table, Resource overlay, String path) {
        try (Reader reader = overlay.openAsReader()) {
            table.load(reader);
        } catch (IOException | IllegalArgumentException exception) {
            Avel.LOGGER.warn("Malformed shader pack lang overlay {} in {}", path, overlay.sourcePackId(), exception);
        }
    }
}

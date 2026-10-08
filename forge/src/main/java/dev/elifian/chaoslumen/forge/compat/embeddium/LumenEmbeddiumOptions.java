package dev.elifian.chaoslumen.forge.compat.embeddium;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.compat.sodium.config.LumenSodiumOptionPages;
import me.jellysquid.mods.sodium.client.gui.options.OptionPage;
import org.embeddedt.embeddium.api.OptionGUIConstructionEvent;
import org.embeddedt.embeddium.client.gui.options.OptionIdentifier;

public final class LumenEmbeddiumOptions {
    private LumenEmbeddiumOptions() {
    }

    public static void register() {
        OptionGUIConstructionEvent.BUS.addListener(LumenEmbeddiumOptions::addLumenPagesOnScreenConstruction);
    }

    private static void addLumenPagesOnScreenConstruction(OptionGUIConstructionEvent event) {
        for (LumenSodiumOptionPages.Page page : LumenSodiumOptionPages.createPages()) {
            event.addPage(new OptionPage(OptionIdentifier.create(ChaosLumen.MOD_ID, page.id()), page.title(),
                    page.groups()));
        }
    }
}

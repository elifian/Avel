package dev.elifian.avel.forge.compat.embeddium;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.compat.sodium.config.AvelSodiumOptionPages;
import me.jellysquid.mods.sodium.client.gui.options.OptionPage;
import org.embeddedt.embeddium.api.OptionGUIConstructionEvent;
import org.embeddedt.embeddium.client.gui.options.OptionIdentifier;

public final class AvelEmbeddiumOptions {
    private AvelEmbeddiumOptions() {
    }

    public static void register() {
        OptionGUIConstructionEvent.BUS.addListener(AvelEmbeddiumOptions::addAvelPagesOnScreenConstruction);
    }

    private static void addAvelPagesOnScreenConstruction(OptionGUIConstructionEvent event) {
        for (AvelSodiumOptionPages.Page page : AvelSodiumOptionPages.createPages()) {
            event.addPage(new OptionPage(OptionIdentifier.create(Avel.MOD_ID, page.id()), page.title(),
                    page.groups()));
        }
    }
}

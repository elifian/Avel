package dev.elifian.avel.common.api.menu;

import dev.elifian.chaoslib.common.api.ChaosApi;

/** Theme colours of the Avel menus, as ARGB. key() is the name in the menu block of an AvelSL pack. */
@ChaosApi.Since("0.1.0")
public enum AvelMenuColor {
    /** Selection markers, checked boxes, section titles, slider fill. */
    ACCENT("accent", 0xFFFFC02E),
    /** Hovered section titles, the screen title. */
    ACCENT_LIGHT("accentLight", 0xFFFFD670),
    /** Option pages that are neither open nor hovered. */
    ACCENT_DARK("accentDark", 0xFFFFA928),
    TEXT("text", 0xFFFFFFFF),
    /** Disabled controls, hints and secondary text. */
    MUTED("muted", 0xFFAAAAAA),
    ERROR("error", 0xFFFF5555),
    /** A shader pack that loaded without problems. */
    SUCCESS("success", 0xFF55FF55),
    ROW("row", 0x40000000),
    HEADER("header", 0x90000000),
    HOVER("hover", 0xE0000000),
    /** Tint of the row the search jumped to. */
    HIGHLIGHT("highlight", 0x08FFFFFF),
    FOCUS("focus", 0xFFFFC02E),
    TITLE("title", 0xB0000000),
    TOOLTIP("tooltip", 0xEA000000),
    SCROLL_TRACK("scrollTrack", 0x40000000),
    SCROLL_THUMB("scrollThumb", 0xFFE6E6E6);

    private final String key;
    private final int defaultArgb;

    AvelMenuColor(String key, int defaultArgb) {
        this.key = key;
        this.defaultArgb = defaultArgb;
    }

    public String key() {
        return this.key;
    }

    public int defaultArgb() {
        return this.defaultArgb;
    }
}

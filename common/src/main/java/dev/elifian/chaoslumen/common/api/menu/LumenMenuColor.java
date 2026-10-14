package dev.elifian.chaoslumen.common.api.menu;

import dev.elifian.chaoslib.common.api.ChaosApi;

/** Theme colours of the ChaosLumen menus, as ARGB. key() is the name in the menu section of lumen.json5. */
@ChaosApi.Since("0.1.0")
public enum LumenMenuColor {
    /** Selection markers, checked boxes, section titles. */
    ACCENT("accent", 0xFF94E4D3),
    /** Hovered section titles, slider tracks, the screen title. */
    ACCENT_LIGHT("accentLight", 0xFFCCFDEE),
    /** Option pages that are neither open nor hovered. */
    ACCENT_DARK("accentDark", 0xFF7A9E9E),
    TEXT("text", 0xFFFFFFFF),
    /** Disabled controls, hints and secondary text. */
    MUTED("muted", 0xFFAAAAAA),
    ERROR("error", 0xFFFF5555),
    ROW("row", 0x40000000),
    HEADER("header", 0x90000000),
    HOVER("hover", 0xE0000000),
    /** Tint of the row the search jumped to. */
    HIGHLIGHT("highlight", 0x08FFFFFF),
    FOCUS("focus", 0x8000FFEE),
    TITLE("title", 0xB0000000),
    TOOLTIP("tooltip", 0xEA000000),
    SCROLL_TRACK("scrollTrack", 0x96323232),
    SCROLL_THUMB("scrollThumb", 0x96646464);

    private final String key;
    private final int defaultArgb;

    LumenMenuColor(String key, int defaultArgb) {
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

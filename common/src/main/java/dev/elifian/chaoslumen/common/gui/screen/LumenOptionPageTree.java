package dev.elifian.chaoslumen.common.gui.screen;

import dev.elifian.chaoslumen.common.gui.option.LumenOptionsState;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.chat.Component;

final class LumenOptionPageTree {
    static final String MAIN_SCREEN_KEY = "";
    static final String GROUP_GAP_ENTRY = "<empty>";
    static final String PROFILE_ENTRY = "<profile>";
    private static final String UNPLACED_OPTIONS_ENTRY = "*";
    private static final String SCREEN_LINK_OPENER = "[";
    private static final String SCREEN_LINK_CLOSER = "]";
    private static final String MAIN_PAGE_TITLE_KEY = "chaoslumen.options.page.main";
    private static final int MAIN_PAGE_DEPTH = 0;

    private final LumenOptionsState state;
    private final List<LumenOptionPage> pages = new ArrayList<>();
    private LumenOptionSearchIndex searchIndex;

    LumenOptionPageTree(LumenOptionsState state) {
        this.state = state;
        this.collectPagesDepthFirst(MAIN_SCREEN_KEY, MAIN_PAGE_DEPTH, null, new HashSet<>());
    }

    List<LumenOptionPage> pages() {
        return this.pages;
    }

    LumenOptionPage findPageOrMainPage(String screenKey) {
        LumenOptionPage page = this.findPage(screenKey);
        return page == null ? this.pages.get(0) : page;
    }

    LumenOptionPage findPage(String screenKey) {
        for (LumenOptionPage page : this.pages) {
            if (page.screenKey().equals(screenKey)) {
                return page;
            }
        }
        return null;
    }

    LumenOptionSearchIndex searchIndex() {
        if (this.searchIndex == null) {
            this.searchIndex = new LumenOptionSearchIndex(this, this.state);
        }
        return this.searchIndex;
    }

    String linkedScreenKey(String entry) {
        if (!isScreenLink(entry)) {
            return null;
        }
        String screenKey = entry.substring(SCREEN_LINK_OPENER.length(), entry.length() - SCREEN_LINK_CLOSER.length());
        return this.screenLayouts().containsKey(screenKey) ? screenKey : null;
    }

    List<String> layoutEntries(String screenKey) {
        List<String> layout = this.screenLayouts().get(screenKey);
        if (layout == null) {
            return this.layoutOfUndefinedScreen(screenKey);
        }
        List<String> entries = new ArrayList<>();
        for (String entry : layout) {
            if (entry.equals(UNPLACED_OPTIONS_ENTRY)) {
                entries.addAll(this.unplacedOptionNames());
            } else {
                entries.add(entry);
            }
        }
        return entries;
    }

    private void collectPagesDepthFirst(String screenKey, int depth, Component parentBreadcrumb,
            Set<String> visitedScreenKeys) {
        if (!visitedScreenKeys.add(screenKey)) {
            return;
        }
        boolean isMainScreen = screenKey.equals(MAIN_SCREEN_KEY);
        Component title = isMainScreen ? Component.translatable(MAIN_PAGE_TITLE_KEY) : this.state.screenName(screenKey);
        Component breadcrumb = parentBreadcrumb == null ? title
                : parentBreadcrumb.copy().append(LumenStyledScreen.PATH_SEPARATOR).append(title);
        this.pages.add(new LumenOptionPage(screenKey, depth, title, breadcrumb));
        Component breadcrumbOmittingMainPage = isMainScreen ? null : breadcrumb;
        for (String entry : this.layoutEntries(screenKey)) {
            String linkedScreenKey = this.linkedScreenKey(entry);
            if (linkedScreenKey != null) {
                this.collectPagesDepthFirst(linkedScreenKey, depth + 1, breadcrumbOmittingMainPage, visitedScreenKeys);
            }
        }
    }

    private static boolean isScreenLink(String entry) {
        int bracketsLength = SCREEN_LINK_OPENER.length() + SCREEN_LINK_CLOSER.length();
        return entry.length() > bracketsLength && entry.startsWith(SCREEN_LINK_OPENER)
                && entry.endsWith(SCREEN_LINK_CLOSER);
    }

    private List<String> layoutOfUndefinedScreen(String screenKey) {
        boolean isMainScreenOfPackWithoutLayout = screenKey.equals(MAIN_SCREEN_KEY);
        return isMainScreenOfPackWithoutLayout ? new ArrayList<>(this.options().keySet()) : List.of();
    }

    private List<String> unplacedOptionNames() {
        Set<String> placedEntries = new HashSet<>();
        for (List<String> layout : this.screenLayouts().values()) {
            placedEntries.addAll(layout);
        }
        List<String> unplacedNames = new ArrayList<>();
        for (String name : this.options().keySet()) {
            if (!placedEntries.contains(name)) {
                unplacedNames.add(name);
            }
        }
        return unplacedNames;
    }

    private Map<String, List<String>> screenLayouts() {
        return this.state.pack.properties().screens();
    }

    private Map<String, LumenOptionSet.LumenOption> options() {
        return this.state.pack.options().options();
    }
}

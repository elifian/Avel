package dev.elifian.chaoslumen.common.gui.screen;

import static dev.elifian.chaoslumen.common.gui.screen.LumenStyledScreen.GROUP_GAP;
import static dev.elifian.chaoslumen.common.gui.screen.LumenStyledScreen.ROW_HEIGHT;
import static dev.elifian.chaoslumen.common.gui.screen.LumenStyledScreen.SECTION_GAP;

import dev.elifian.chaoslumen.common.gui.option.LumenOptionsState;
import dev.elifian.chaoslumen.common.gui.screen.LumenOptionRows.LinkRow;
import dev.elifian.chaoslumen.common.gui.screen.LumenOptionRows.OptionRow;
import dev.elifian.chaoslumen.common.gui.screen.LumenOptionRows.ProfileRow;
import dev.elifian.chaoslumen.common.gui.screen.LumenOptionRows.Row;
import dev.elifian.chaoslumen.common.gui.screen.LumenOptionRows.SectionRow;
import dev.elifian.chaoslumen.common.gui.screen.LumenOptionRows.TitleRow;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;

final class LumenOptionRowList {
    private static final int CONTENT_START = 0;
    private static final int TITLE_ONLY_ROW_COUNT = 1;

    private final LumenOptionsScreen screen;
    private final LumenOptionsState state;
    private final Component packTitle;
    private final List<Row> rows = new ArrayList<>();
    private int contentHeight;

    LumenOptionRowList(LumenOptionsScreen screen, LumenOptionsState state, Component packTitle) {
        this.screen = screen;
        this.state = state;
        this.packTitle = packTitle;
    }

    void showPage(LumenOptionPageTree pageTree, LumenOptionPage page) {
        this.rows.clear();
        this.contentHeight = this.appendPageRows(pageTree, page);
    }

    void showSearchResults(LumenOptionPageTree pageTree, List<String> words) {
        this.rows.clear();
        this.contentHeight = this.appendSearchResultRows(pageTree, words);
    }

    List<Row> rows() {
        return this.rows;
    }

    int contentHeight() {
        return this.contentHeight;
    }

    boolean hasNoSearchResults() {
        return this.rows.size() == TITLE_ONLY_ROW_COUNT;
    }

    Row findRowAt(double contentY) {
        for (Row row : this.rows) {
            if (contentY >= row.contentTop && contentY < row.contentTop + ROW_HEIGHT) {
                return row;
            }
        }
        return null;
    }

    Row findOptionRow(String optionName) {
        for (Row row : this.rows) {
            if (optionName.equals(row.optionName())) {
                return row;
            }
        }
        return null;
    }

    private int appendPageRows(LumenOptionPageTree pageTree, LumenOptionPage page) {
        int contentTop = this.append(new TitleRow(this.screen, this.packTitle), CONTENT_START);
        contentTop = this.appendSection(SectionRow.pageHeader(this.screen, page), contentTop);
        List<String> layout = pageTree.layoutEntries(page.screenKey());
        boolean hasPlacedRow = false;
        boolean isGroupGapPending = false;
        if (this.isProfileMissingFromMainPage(page, layout)) {
            contentTop = this.append(new ProfileRow(this.screen, this.state), contentTop);
            hasPlacedRow = true;
            isGroupGapPending = true;
        }
        for (String entry : layout) {
            if (entry.equals(LumenOptionPageTree.GROUP_GAP_ENTRY)) {
                isGroupGapPending = hasPlacedRow;
                continue;
            }
            Row row = this.createRow(pageTree, entry);
            if (row == null) {
                continue;
            }
            if (isGroupGapPending) {
                contentTop += GROUP_GAP;
                isGroupGapPending = false;
            }
            contentTop = this.append(row, contentTop);
            hasPlacedRow = true;
        }
        return contentTop;
    }

    private int appendSearchResultRows(LumenOptionPageTree pageTree, List<String> words) {
        TitleRow titleRow = new TitleRow(this.screen, this.packTitle);
        int contentTop = this.append(titleRow, CONTENT_START);
        LumenOptionPage currentSectionPage = null;
        int resultCount = 0;
        for (LumenOptionSearchIndex.Entry match : pageTree.searchIndex().findMatches(words)) {
            Row row = this.createRow(pageTree, match.optionName());
            if (row == null) {
                continue;
            }
            if (match.page() != currentSectionPage) {
                currentSectionPage = match.page();
                SectionRow section = SectionRow.searchResultHeader(this.screen, currentSectionPage, match.optionName());
                contentTop = this.appendSection(section, contentTop);
            }
            contentTop = this.append(row, contentTop);
            resultCount++;
        }
        titleRow.showResultCount(resultCount);
        return contentTop;
    }

    private int append(Row row, int contentTop) {
        row.contentTop = contentTop;
        this.rows.add(row);
        return contentTop + ROW_HEIGHT;
    }

    private int appendSection(SectionRow section, int contentTop) {
        return this.append(section, contentTop + SECTION_GAP) + GROUP_GAP;
    }

    private boolean isProfileMissingFromMainPage(LumenOptionPage page, List<String> layout) {
        boolean isMainPage = page.screenKey().equals(LumenOptionPageTree.MAIN_SCREEN_KEY);
        return isMainPage && !layout.contains(LumenOptionPageTree.PROFILE_ENTRY) && this.hasProfiles();
    }

    private Row createRow(LumenOptionPageTree pageTree, String entry) {
        if (entry.equals(LumenOptionPageTree.PROFILE_ENTRY)) {
            return this.hasProfiles() ? new ProfileRow(this.screen, this.state) : null;
        }
        String linkedScreenKey = pageTree.linkedScreenKey(entry);
        if (linkedScreenKey != null) {
            return new LinkRow(this.screen, this.state, linkedScreenKey);
        }
        LumenOptionSet.LumenOption option = this.state.pack.options().options().get(entry);
        return option == null ? null : OptionRow.create(this.screen, this.state, option);
    }

    private boolean hasProfiles() {
        return !this.state.pack.properties().profiles().isEmpty();
    }
}

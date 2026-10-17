package dev.elifian.avel.common.gui.screen;

import static dev.elifian.avel.common.gui.screen.AvelStyledScreen.GROUP_GAP;
import static dev.elifian.avel.common.gui.screen.AvelStyledScreen.ROW_HEIGHT;
import static dev.elifian.avel.common.gui.screen.AvelStyledScreen.SECTION_GAP;

import dev.elifian.avel.common.gui.option.AvelOptionsState;
import dev.elifian.avel.common.gui.screen.AvelOptionRows.LinkRow;
import dev.elifian.avel.common.gui.screen.AvelOptionRows.OptionRow;
import dev.elifian.avel.common.gui.screen.AvelOptionRows.ProfileRow;
import dev.elifian.avel.common.gui.screen.AvelOptionRows.Row;
import dev.elifian.avel.common.gui.screen.AvelOptionRows.SectionRow;
import dev.elifian.avel.common.gui.screen.AvelOptionRows.TitleRow;
import dev.elifian.avel.common.pack.option.AvelOptionSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;

final class AvelOptionRowList {
    private static final int CONTENT_START = 0;
    private static final int TITLE_ONLY_ROW_COUNT = 1;

    private final AvelOptionsScreen screen;
    private final AvelOptionsState state;
    private final Component packTitle;
    private final List<Row> rows = new ArrayList<>();
    private int contentHeight;

    AvelOptionRowList(AvelOptionsScreen screen, AvelOptionsState state, Component packTitle) {
        this.screen = screen;
        this.state = state;
        this.packTitle = packTitle;
    }

    void showPage(AvelOptionPageTree pageTree, AvelOptionPage page) {
        this.rows.clear();
        this.contentHeight = this.appendPageRows(pageTree, page);
    }

    void showSearchResults(AvelOptionPageTree pageTree, List<String> words) {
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

    private int appendPageRows(AvelOptionPageTree pageTree, AvelOptionPage page) {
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
            if (entry.equals(AvelOptionPageTree.GROUP_GAP_ENTRY)) {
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

    private int appendSearchResultRows(AvelOptionPageTree pageTree, List<String> words) {
        TitleRow titleRow = new TitleRow(this.screen, this.packTitle);
        int contentTop = this.append(titleRow, CONTENT_START);
        AvelOptionPage currentSectionPage = null;
        int resultCount = 0;
        for (AvelOptionSearchIndex.Entry match : pageTree.searchIndex().findMatches(words)) {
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

    private boolean isProfileMissingFromMainPage(AvelOptionPage page, List<String> layout) {
        boolean isMainPage = page.screenKey().equals(AvelOptionPageTree.MAIN_SCREEN_KEY);
        return isMainPage && !layout.contains(AvelOptionPageTree.PROFILE_ENTRY) && this.hasProfiles();
    }

    private Row createRow(AvelOptionPageTree pageTree, String entry) {
        if (entry.equals(AvelOptionPageTree.PROFILE_ENTRY)) {
            return this.hasProfiles() ? new ProfileRow(this.screen, this.state) : null;
        }
        String linkedScreenKey = pageTree.linkedScreenKey(entry);
        if (linkedScreenKey != null) {
            return new LinkRow(this.screen, this.state, linkedScreenKey);
        }
        AvelOptionSet.AvelOption option = this.state.pack.options().options().get(entry);
        return option == null ? null : OptionRow.create(this.screen, this.state, option);
    }

    private boolean hasProfiles() {
        return !this.state.pack.properties().profiles().isEmpty();
    }
}

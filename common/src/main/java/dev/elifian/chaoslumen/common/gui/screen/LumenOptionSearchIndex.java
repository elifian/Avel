package dev.elifian.chaoslumen.common.gui.screen;

import dev.elifian.chaoslumen.common.gui.option.LumenOptionSearch;
import dev.elifian.chaoslumen.common.gui.option.LumenOptionsState;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class LumenOptionSearchIndex {
    private final List<Entry> entries = new ArrayList<>();

    LumenOptionSearchIndex(LumenOptionPageTree pageTree, LumenOptionsState state) {
        Map<String, LumenOptionSet.LumenOption> options = state.pack.options().options();
        Set<String> indexedOptionNames = new HashSet<>();
        for (LumenOptionPage page : pageTree.pages()) {
            for (String entry : pageTree.layoutEntries(page.screenKey())) {
                LumenOptionSet.LumenOption option = options.get(entry);
                boolean isFirstPlacementOfOption = option != null && indexedOptionNames.add(entry);
                if (isFirstPlacementOfOption) {
                    this.entries.add(new Entry(entry, page, LumenOptionSearch.buildSearchText(state.lang(), option)));
                }
            }
        }
    }

    List<Entry> findMatches(List<String> words) {
        List<Entry> matches = new ArrayList<>();
        for (Entry entry : this.entries) {
            if (LumenOptionSearch.containsAllWords(entry.searchText(), words)) {
                matches.add(entry);
            }
        }
        return matches;
    }

    record Entry(String optionName, LumenOptionPage page, String searchText) {
    }
}

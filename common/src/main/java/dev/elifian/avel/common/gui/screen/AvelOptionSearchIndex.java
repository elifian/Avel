package dev.elifian.avel.common.gui.screen;

import dev.elifian.avel.common.gui.option.AvelOptionSearch;
import dev.elifian.avel.common.gui.option.AvelOptionsState;
import dev.elifian.avel.common.pack.option.AvelOptionSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class AvelOptionSearchIndex {
    private final List<Entry> entries = new ArrayList<>();

    AvelOptionSearchIndex(AvelOptionPageTree pageTree, AvelOptionsState state) {
        Map<String, AvelOptionSet.AvelOption> options = state.pack.options().options();
        Set<String> indexedOptionNames = new HashSet<>();
        for (AvelOptionPage page : pageTree.pages()) {
            for (String entry : pageTree.layoutEntries(page.screenKey())) {
                AvelOptionSet.AvelOption option = options.get(entry);
                boolean isFirstPlacementOfOption = option != null && indexedOptionNames.add(entry);
                if (isFirstPlacementOfOption) {
                    this.entries.add(new Entry(entry, page, AvelOptionSearch.buildSearchText(state.lang(), option)));
                }
            }
        }
    }

    List<Entry> findMatches(List<String> words) {
        List<Entry> matches = new ArrayList<>();
        for (Entry entry : this.entries) {
            if (AvelOptionSearch.containsAllWords(entry.searchText(), words)) {
                matches.add(entry);
            }
        }
        return matches;
    }

    record Entry(String optionName, AvelOptionPage page, String searchText) {
    }
}

package dev.elifian.avel.common.pack.compat;

import dev.elifian.avel.common.api.control.AvelElementMode;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public final class AvelElementVariantPlan {
    public static final int MAX_VARIANT_SETS = 16;
    public static final int BASE_SET = 0;

    private final ElementChoices[] elements;
    private final List<Map<String, String>> overridesBySet;
    private final int[] setByCombination;
    private final List<AvelSkyElement> droppedElements;

    private AvelElementVariantPlan(List<ElementChoices> elements, List<AvelSkyElement> droppedElements) {
        List<ElementChoices> stridedElements = withCombinationStrides(elements);
        this.elements = stridedElements.toArray(ElementChoices[]::new);
        this.droppedElements = List.copyOf(droppedElements);
        this.setByCombination = new int[combinationCount(stridedElements)];
        this.overridesBySet = List.copyOf(enumerateSets(stridedElements, this.setByCombination).keySet());
    }

    public static AvelElementVariantPlan of(List<AvelPackCompatMapping.ElementMapping> elements) {
        List<ElementChoices> kept = new ArrayList<>();
        List<AvelSkyElement> dropped = new ArrayList<>();
        for (AvelPackCompatMapping.ElementMapping element : elements) {
            kept.add(ElementChoices.of(element));
            int setCount = enumerateSets(withCombinationStrides(kept), new int[combinationCount(kept)]).size();
            if (setCount > MAX_VARIANT_SETS) {
                kept.remove(kept.size() - 1);
                dropped.add(element.element());
            }
        }
        return new AvelElementVariantPlan(kept, dropped);
    }

    public int variantSet(Function<AvelSkyElement, AvelElementMode> currentMode) {
        int combination = 0;
        for (int i = 0; i < this.elements.length; i++) {
            ElementChoices choices = this.elements[i];
            combination += choices.choiceFor(currentMode.apply(choices.element())) * choices.combinationStride();
        }
        return this.setByCombination[combination];
    }

    public List<Map<String, String>> overridesBySet() {
        return this.overridesBySet;
    }

    public int setCount() {
        return this.overridesBySet.size();
    }

    public List<AvelSkyElement> droppedElements() {
        return this.droppedElements;
    }

    private static int combinationCount(List<ElementChoices> elements) {
        int count = 1;
        for (ElementChoices choices : elements) {
            count *= choices.optionsByChoice().size();
        }
        return count;
    }

    private static Map<Map<String, String>, Integer> enumerateSets(List<ElementChoices> stridedElements,
            int[] setByCombination) {
        Map<Map<String, String>, Integer> setByOverrides = new LinkedHashMap<>();
        for (int combination = 0; combination < setByCombination.length; combination++) {
            Map<String, String> overrides = Collections.unmodifiableMap(mergedOverrides(stridedElements,
                    combination));
            Integer set = setByOverrides.putIfAbsent(overrides, setByOverrides.size());
            setByCombination[combination] = set != null ? set : setByOverrides.size() - 1;
        }
        return setByOverrides;
    }

    private static List<ElementChoices> withCombinationStrides(List<ElementChoices> elements) {
        List<ElementChoices> stridedElements = new ArrayList<>(elements.size());
        int stride = 1;
        for (ElementChoices choices : elements) {
            stridedElements.add(choices.withCombinationStride(stride));
            stride *= choices.optionsByChoice().size();
        }
        return stridedElements;
    }

    private static Map<String, String> mergedOverrides(List<ElementChoices> stridedElements, int combination) {
        Map<String, String> overrides = new LinkedHashMap<>();
        for (ElementChoices choices : stridedElements) {
            int choice = combination / choices.combinationStride() % choices.optionsByChoice().size();
            overrides.putAll(choices.optionsByChoice().get(choice));
        }
        return overrides;
    }

    private record ElementChoices(AvelSkyElement element, int[] choiceByMode,
            List<Map<String, String>> optionsByChoice,
            int combinationStride) {
        private static final int PACK_DRAWN_CHOICE = 0;

        static ElementChoices of(AvelPackCompatMapping.ElementMapping mapping) {
            List<Map<String, String>> optionsByChoice = new ArrayList<>();
            optionsByChoice.add(Map.of());
            int[] choiceByMode = new int[AvelElementMode.values().length];
            for (AvelElementMode mode : AvelElementMode.values()) {
                Map<String, String> options = mapping.optionsByMode().get(mode);
                if (options == null) {
                    continue;
                }
                int choice = optionsByChoice.indexOf(options);
                if (choice < 0) {
                    choice = optionsByChoice.size();
                    optionsByChoice.add(options);
                }
                choiceByMode[mode.ordinal()] = choice;
            }
            return new ElementChoices(mapping.element(), choiceByMode, List.copyOf(optionsByChoice), 1);
        }

        ElementChoices withCombinationStride(int stride) {
            return new ElementChoices(this.element, this.choiceByMode, this.optionsByChoice, stride);
        }

        int choiceFor(AvelElementMode mode) {
            return mode == null ? PACK_DRAWN_CHOICE : this.choiceByMode[mode.ordinal()];
        }
    }
}

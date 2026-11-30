package dev.elifian.avel.common.pack.compat;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.AvelPackException;
import dev.elifian.avel.common.pack.AvelPackKey;
import dev.elifian.avel.common.pack.AvelPackSupport;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import net.minecraft.server.packs.resources.Resource;

public final class AvelPackCompat {
    private AvelPackCompat() {
    }

    public static List<AvelPackCompatMapping> readMappings(String packFileName) {
        String packKey = AvelPackKey.of(packFileName);
        String path = AvelPackSupport.folder(packFileName) + "/" + AvelPackSupport.COMPAT_FILE;
        List<AvelPackCompatMapping> mappings = new ArrayList<>();
        for (Resource file : AvelPackSupport.filesInResourcePackOrder(packFileName, AvelPackSupport.COMPAT_FILE)) {
            String origin = file.sourcePackId() + ":" + path;
            try (InputStream input = file.open()) {
                String json = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                mappings.add(AvelPackCompatParser.parse(origin, packKey, json));
            } catch (IOException | IllegalArgumentException exception) {
                Avel.LOGGER.warn("Ignoring shader pack compat mapping {}: {}", origin, exception.getMessage());
            }
        }
        return List.copyOf(mappings);
    }

    public static AvelElementVariantPacks elementVariants(AvelPackFile packFile, AvelPack base, List<AvelPackCompatMapping> mappingsInResourcePackOrder, AvelElementVariantPacks.VariantLoader loader, Executor executor) {
        AvelPackCompatMapping mapping = mergedElements(packFile, base, mappingsInResourcePackOrder);
        if (mapping == null) return null;
        AvelElementVariantPlan plan = AvelElementVariantPlan.of(mapping.section(AvelCompatSections.ELEMENTS));
        if (!plan.droppedElements().isEmpty()) {
            Avel.LOGGER.warn("Shader pack compat mapping {} ignores {}: more than {} variant sets", mapping.origin(), plan.droppedElements(), AvelElementVariantPlan.MAX_VARIANT_SETS);
        }
        if (plan.setCount() == 1) return null;
        return loadVariants(mapping, base, plan, loader, executor);
    }

    static AvelPackCompatMapping mergedElements(AvelPackFile packFile, AvelPack base, List<AvelPackCompatMapping> mappingsInResourcePackOrder) {
        Map<AvelSkyElement, AvelPackCompatMapping.ElementMapping> elements = new LinkedHashMap<>();
        Set<String> origins = new LinkedHashSet<>();
        for (AvelPackCompatMapping accepted : acceptedMappings(packFile, base, mappingsInResourcePackOrder, AvelCompatSections.ELEMENTS)) {
            accepted.section(AvelCompatSections.ELEMENTS).forEach(element -> elements.put(element.element(), element));
            origins.add(accepted.origin());
        }
        if (elements.isEmpty()) return null;
        return new AvelPackCompatMapping(String.join(" + ", origins), mappingsInResourcePackOrder.get(0).packKey(), List.of(), List.of(), Map.of(AvelCompatSections.ELEMENTS, List.copyOf(elements.values())));
    }

    public static List<AvelSourcePatch> patches(AvelPackFile packFile, AvelPack base, List<AvelPackCompatMapping> mappingsInResourcePackOrder) {
        List<AvelSourcePatch> patches = new ArrayList<>();
        for (AvelPackCompatMapping accepted : acceptedMappings(packFile, base, mappingsInResourcePackOrder, AvelCompatSections.PATCHES)) {
            patches.addAll(accepted.section(AvelCompatSections.PATCHES));
        }
        return patches;
    }

    public static <T> T section(AvelPackFile packFile, AvelPack base, List<AvelPackCompatMapping> mappingsInResourcePackOrder, AvelCompatSection<T> section) {
        List<AvelPackCompatMapping> accepted = acceptedMappings(packFile, base, mappingsInResourcePackOrder, section);
        return accepted.isEmpty() ? null : accepted.get(accepted.size() - 1).section(section);
    }

    private static <T> List<AvelPackCompatMapping> acceptedMappings(AvelPackFile packFile, AvelPack base, List<AvelPackCompatMapping> mappingsInResourcePackOrder, AvelCompatSection<T> section) {
        String packFileName = packFile.name();
        List<AvelPackCompatMapping> accepted = new ArrayList<>();
        for (AvelPackCompatMapping mapping : mappingsInResourcePackOrder) {
            T value = mapping.section(section);
            if (value == null) continue;
            String rejectionReason = mapping.rejectionReason(packFileName, packFile::sha256);
            if (rejectionReason == null) rejectionReason = section.validator().problem(value, base.options());
            if (rejectionReason == null) {
                accepted.add(mapping);
            } else {
                Avel.LOGGER.warn("Ignoring '{}' of shader pack compat mapping {}: {}", section.key(), mapping.origin(), rejectionReason);
            }
        }
        return accepted;
    }

    private static AvelElementVariantPacks loadVariants(AvelPackCompatMapping mapping, AvelPack base, AvelElementVariantPlan plan, AvelElementVariantPacks.VariantLoader loader, Executor executor) {
        try {
            AvelElementVariantPacks variants = AvelElementVariantPacks.load(base, plan, loader, executor);
            Avel.LOGGER.info("Shader pack compat mapping {}: {} variant sets, {} extra programs to compile", mapping.origin(), plan.setCount(), variants.extraProgramVariantCount());
            return variants;
        } catch (AvelPackException exception) {
            Avel.LOGGER.warn("Ignoring shader pack compat mapping {}: {}", mapping.origin(), exception.getMessage());
            return null;
        }
    }
}

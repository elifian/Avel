package dev.elifian.avel.common.pack.compat;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.AvelPackException;
import dev.elifian.avel.common.pack.AvelPackKey;
import dev.elifian.avel.common.pack.AvelPackSupport;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import net.minecraft.server.packs.resources.Resource;

public final class AvelPackCompat {
    private static final String NO_FILE_HASH = "";
    private static final String HASH_ALGORITHM = "SHA-256";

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

    public static AvelElementVariantPacks elementVariants(Path packPath, AvelPack base,
            List<AvelPackCompatMapping> mappingsInResourcePackOrder, AvelElementVariantPacks.VariantLoader loader,
            Executor executor) {
        AvelPackCompatMapping mapping = mergedElements(packPath, base, mappingsInResourcePackOrder);
        if (mapping == null) {
            return null;
        }
        AvelElementVariantPlan plan = AvelElementVariantPlan.of(mapping.section(AvelCompatSections.ELEMENTS));
        if (!plan.droppedElements().isEmpty()) {
            Avel.LOGGER.warn("Shader pack compat mapping {} ignores {}: more than {} variant sets",
                    mapping.origin(), plan.droppedElements(), AvelElementVariantPlan.MAX_VARIANT_SETS);
        }
        if (plan.setCount() == 1) {
            return null;
        }
        return loadVariants(mapping, base, plan, loader, executor);
    }

    static AvelPackCompatMapping mergedElements(Path packPath, AvelPack base,
            List<AvelPackCompatMapping> mappingsInResourcePackOrder) {
        Map<AvelSkyElement, AvelPackCompatMapping.ElementMapping> elements = new LinkedHashMap<>();
        Set<String> origins = new LinkedHashSet<>();
        for (AvelPackCompatMapping accepted : acceptedMappings(packPath, base, mappingsInResourcePackOrder,
                AvelCompatSections.ELEMENTS)) {
            accepted.section(AvelCompatSections.ELEMENTS).forEach(element -> elements.put(element.element(), element));
            origins.add(accepted.origin());
        }
        if (elements.isEmpty()) {
            return null;
        }
        return new AvelPackCompatMapping(String.join(" + ", origins), mappingsInResourcePackOrder.get(0).packKey(),
                List.of(), List.of(), Map.of(AvelCompatSections.ELEMENTS, List.copyOf(elements.values())));
    }

    public static <T> T section(Path packPath, AvelPack base,
            List<AvelPackCompatMapping> mappingsInResourcePackOrder, AvelCompatSection<T> section) {
        List<AvelPackCompatMapping> accepted = acceptedMappings(packPath, base, mappingsInResourcePackOrder, section);
        return accepted.isEmpty() ? null : accepted.get(accepted.size() - 1).section(section);
    }

    private static <T> List<AvelPackCompatMapping> acceptedMappings(Path packPath, AvelPack base,
            List<AvelPackCompatMapping> mappingsInResourcePackOrder, AvelCompatSection<T> section) {
        Supplier<String> packFileSha256 = memoized(() -> sha256(packPath));
        String packFileName = packPath.getFileName().toString();
        List<AvelPackCompatMapping> accepted = new ArrayList<>();
        for (AvelPackCompatMapping mapping : mappingsInResourcePackOrder) {
            T value = mapping.section(section);
            if (value == null) {
                continue;
            }
            String rejectionReason = mapping.rejectionReason(packFileName, packFileSha256);
            if (rejectionReason == null) {
                rejectionReason = section.validator().problem(value, base.options());
            }
            if (rejectionReason == null) {
                accepted.add(mapping);
            } else {
                Avel.LOGGER.warn("Ignoring '{}' of shader pack compat mapping {}: {}", section.key(),
                        mapping.origin(), rejectionReason);
            }
        }
        return accepted;
    }

    private static AvelElementVariantPacks loadVariants(AvelPackCompatMapping mapping, AvelPack base,
            AvelElementVariantPlan plan, AvelElementVariantPacks.VariantLoader loader, Executor executor) {
        try {
            AvelElementVariantPacks variants = AvelElementVariantPacks.load(base, plan, loader, executor);
            Avel.LOGGER.info("Shader pack compat mapping {}: {} variant sets, {} extra programs to compile",
                    mapping.origin(), plan.setCount(), variants.extraProgramVariantCount());
            return variants;
        } catch (AvelPackException exception) {
            Avel.LOGGER.warn("Ignoring shader pack compat mapping {}: {}", mapping.origin(),
                    exception.getMessage());
            return null;
        }
    }

    private static Supplier<String> memoized(Supplier<String> compute) {
        String[] value = new String[1];
        return () -> {
            if (value[0] == null) {
                value[0] = compute.get();
            }
            return value[0];
        };
    }

    private static String sha256(Path packPath) {
        if (!Files.isRegularFile(packPath)) {
            return NO_FILE_HASH;
        }
        try (DigestInputStream input = new DigestInputStream(Files.newInputStream(packPath), digest())) {
            input.transferTo(OutputStream.nullOutputStream());
            return HexFormat.of().formatHex(input.getMessageDigest().digest());
        } catch (IOException exception) {
            Avel.LOGGER.warn("Cannot hash shader pack {}", packPath, exception);
            return NO_FILE_HASH;
        }
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance(HASH_ALGORITHM);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(HASH_ALGORITHM + " is required by the Java platform", exception);
        }
    }
}

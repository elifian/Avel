package dev.elifian.chaoslumen.common.pack.compat;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.LumenPackException;
import dev.elifian.chaoslumen.common.pack.LumenPackKey;
import dev.elifian.chaoslumen.common.pack.LumenResourceOverlays;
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
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import net.minecraft.server.packs.resources.Resource;

public final class LumenPackCompat {
    private static final String NO_FILE_HASH = "";
    private static final String HASH_ALGORITHM = "SHA-256";

    private LumenPackCompat() {
    }

    public static List<LumenPackCompatMapping> readMappings(String packFileName) {
        String packKey = LumenPackKey.of(packFileName);
        String path = LumenPackCompatParser.DIRECTORY + "/" + packKey + LumenPackCompatParser.FILE_EXTENSION;
        List<LumenPackCompatMapping> mappings = new ArrayList<>();
        for (Resource file : LumenResourceOverlays.inResourcePackOrder(LumenPackCompatParser.DIRECTORY, path)) {
            String origin = file.sourcePackId() + ":" + path;
            try (InputStream input = file.open()) {
                String json = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                mappings.add(LumenPackCompatParser.parse(origin, packKey, json));
            } catch (IOException | IllegalArgumentException exception) {
                ChaosLumen.LOGGER.warn("Ignoring shader pack compat mapping {}: {}", origin, exception.getMessage());
            }
        }
        return List.copyOf(mappings);
    }

    public static LumenElementVariantPacks elementVariants(Path packPath, LumenPack base,
            List<LumenPackCompatMapping> mappingsInResourcePackOrder, LumenElementVariantPacks.VariantLoader loader,
            Executor executor) {
        LumenPackCompatMapping mapping = highestPriorityAcceptedMapping(packPath, base,
                mappingsInResourcePackOrder);
        if (mapping == null) {
            return null;
        }
        LumenElementVariantPlan plan = LumenElementVariantPlan.of(mapping);
        if (!plan.droppedElements().isEmpty()) {
            ChaosLumen.LOGGER.warn("Shader pack compat mapping {} ignores {}: more than {} variant sets",
                    mapping.origin(), plan.droppedElements(), LumenElementVariantPlan.MAX_VARIANT_SETS);
        }
        if (plan.setCount() == 1) {
            return null;
        }
        return loadVariants(mapping, base, plan, loader, executor);
    }

    public static LumenGbufferLayout gbufferLayout(Path packPath, LumenPack base,
            List<LumenPackCompatMapping> mappingsInResourcePackOrder) {
        List<LumenPackCompatMapping> describingGbuffer = mappingsInResourcePackOrder.stream()
                .filter(mapping -> mapping.gbuffer() != null)
                .toList();
        LumenPackCompatMapping mapping = highestPriorityAcceptedMapping(packPath, base, describingGbuffer);
        return mapping == null ? LumenGbufferLayout.defaults() : mapping.gbuffer();
    }

    public static Map<String, String> temporalUpscaleOptions(Path packPath, LumenPack base,
            List<LumenPackCompatMapping> mappingsInResourcePackOrder) {
        List<LumenPackCompatMapping> describingTemporalUpscale = mappingsInResourcePackOrder.stream()
                .filter(mapping -> mapping.temporalUpscaleOptions() != null)
                .toList();
        LumenPackCompatMapping mapping = highestPriorityAcceptedMapping(packPath, base, describingTemporalUpscale);
        return mapping == null ? null : mapping.temporalUpscaleOptions();
    }

    private static LumenPackCompatMapping highestPriorityAcceptedMapping(Path packPath, LumenPack base,
            List<LumenPackCompatMapping> mappingsInResourcePackOrder) {
        Supplier<String> packFileSha256 = memoized(() -> sha256(packPath));
        String packFileName = packPath.getFileName().toString();
        for (int i = mappingsInResourcePackOrder.size() - 1; i >= 0; i--) {
            LumenPackCompatMapping mapping = mappingsInResourcePackOrder.get(i);
            String rejectionReason = mapping.rejectionReason(packFileName, packFileSha256, base.options());
            if (rejectionReason == null) {
                return mapping;
            }
            ChaosLumen.LOGGER.warn("Ignoring shader pack compat mapping {}: {}", mapping.origin(), rejectionReason);
        }
        return null;
    }

    private static LumenElementVariantPacks loadVariants(LumenPackCompatMapping mapping, LumenPack base,
            LumenElementVariantPlan plan, LumenElementVariantPacks.VariantLoader loader, Executor executor) {
        try {
            LumenElementVariantPacks variants = LumenElementVariantPacks.load(base, plan, loader, executor);
            ChaosLumen.LOGGER.info("Shader pack compat mapping {}: {} variant sets, {} extra programs to compile",
                    mapping.origin(), plan.setCount(), variants.extraProgramVariantCount());
            return variants;
        } catch (LumenPackException exception) {
            ChaosLumen.LOGGER.warn("Ignoring shader pack compat mapping {}: {}", mapping.origin(),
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
            ChaosLumen.LOGGER.warn("Cannot hash shader pack {}", packPath, exception);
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

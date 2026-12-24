package dev.elifian.avel.common.shader.check;

import dev.elifian.avel.common.shader.ir.AvelShaderIr.Material;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.MaterialKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.syntax.AvelShaderProblem;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ids of {@code blocks}, {@code items} and {@code entities} declarations. Every program of a pack links from the same
 * session modules, imports before importers, so numbering them in that order gives every program the same ids.
 */
public final class AvelShaderMaterials {
    private static final Pattern ID = Pattern.compile("(#?)([a-z0-9_.-]+:[a-z0-9_./-]+)(?:\\[([a-z0-9_]+=[a-z0-9_]+(?:\\|[a-z0-9_]+)*(?:,[a-z0-9_]+=[a-z0-9_]+(?:\\|[a-z0-9_]+)*)*)])?");

    /** A parsed id: {@code name} with the tag mark, and the accepted values of each property a block id filters on. */
    public record Entry(boolean isTag, String name, Map<String, Set<String>> properties) {
    }

    private AvelShaderMaterials() {
    }

    /**
     * The id of each material of {@code modules}: the number its declaration fixes, else the next number from 1 per kind in
     * module order, then declaration order, that no declaration of the kind fixes.
     */
    public static Map<SymbolId, Integer> ids(Collection<AvelShaderModule> modules) {
        Map<SymbolId, Integer> ids = new HashMap<>();
        Map<MaterialKind, Set<Integer>> fixed = new EnumMap<>(MaterialKind.class);
        for (AvelShaderModule module : modules) {
            for (Material material : module.materials()) {
                if (material.number() != null) fixed.computeIfAbsent(material.kind(), kind -> new HashSet<>()).add(material.number());
            }
        }
        Map<MaterialKind, Integer> counts = new EnumMap<>(MaterialKind.class);
        for (AvelShaderModule module : modules) {
            for (Material material : module.materials()) {
                if (material.number() != null) {
                    ids.put(material.id(), material.number());
                    continue;
                }
                Set<Integer> taken = fixed.getOrDefault(material.kind(), Set.of());
                int next = counts.merge(material.kind(), 1, Integer::sum);
                while (taken.contains(next)) next = counts.merge(material.kind(), 1, Integer::sum);
                ids.put(material.id(), next);
            }
        }
        return ids;
    }

    /** The number written after {@code =} in a declaration, or null when it does not fit an int. */
    static Integer number(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Parses an id the checker accepted. */
    public static Entry parse(String id) {
        Matcher matcher = ID.matcher(id);
        if (!matcher.matches()) throw new IllegalArgumentException("unchecked material id " + id);
        Map<String, Set<String>> properties = new LinkedHashMap<>();
        if (matcher.group(3) != null) {
            for (String filter : matcher.group(3).split(",")) {
                int equals = filter.indexOf('=');
                properties.put(filter.substring(0, equals), new LinkedHashSet<>(List.of(filter.substring(equals + 1).split("\\|"))));
            }
        }
        return new Entry(!matcher.group(1).isEmpty(), matcher.group(2), Collections.unmodifiableMap(properties));
    }

    /** What is wrong with an id of a {@code kind} declaration, or null when it is well formed. */
    public static String problem(MaterialKind kind, String id) {
        Matcher matcher = ID.matcher(id);
        String noun = noun(kind);
        if (!matcher.matches()) {
            String forms = kind == MaterialKind.BLOCKS ? "namespace:path, #namespace:tag or namespace:path[property=value]" : "namespace:path or #namespace:tag";
            return noun + " id " + id + " is not " + forms + "; write it like " + example(kind);
        }
        if (matcher.group(3) != null && kind != MaterialKind.BLOCKS) return noun + " id " + id + " filters on properties, which only blocks have; drop the [...]";
        return null;
    }

    /**
     * Reports ids that two places of the pack both claim, within one declaration or across two of the same kind: a block, item
     * or entity takes a single id. Block ids overlap unless some property they both filter on has no value in common.
     */
    static void check(Map<String, AvelShaderModule> modules, List<AvelShaderProblem> problems) {
        Map<MaterialKind, Map<String, List<Claim>>> claims = new EnumMap<>(MaterialKind.class);
        Map<MaterialKind, Map<Integer, Material>> numbers = new EnumMap<>(MaterialKind.class);
        for (AvelShaderModule module : modules.values()) {
            for (Material material : module.materials()) {
                Material holder = material.number() == null ? null : numbers.computeIfAbsent(material.kind(), kind -> new HashMap<>()).putIfAbsent(material.number(), material);
                if (holder != null) problems.add(new AvelShaderProblem(material.location(), material.id().name() + " takes number " + material.number() + ", which " + holder.id().name() + " (" + holder.location() + ") already has; a number names one group"));
                Map<String, List<Claim>> byName = claims.computeIfAbsent(material.kind(), kind -> new HashMap<>());
                for (String id : material.ids()) {
                    if (problem(material.kind(), id) != null) continue;
                    Entry entry = parse(id);
                    List<Claim> earlier = byName.computeIfAbsent((entry.isTag() ? "#" : "") + entry.name(), name -> new ArrayList<>());
                    for (Claim claim : earlier) {
                        if (!overlaps(claim.entry(), entry)) continue;
                        String place = claim.material() == material ? "twice in " + material.id().name() : "in " + claim.material().id().name() + " (" + claim.material().location() + ") and in " + material.id().name();
                        problems.add(new AvelShaderProblem(material.location(), noun(material.kind()) + " " + id + " is " + place + "; it takes one id, so drop it from one of them"));
                        break;
                    }
                    earlier.add(new Claim(material, entry));
                }
            }
        }
    }

    private record Claim(Material material, Entry entry) {
    }

    /** Whether some state matches both ids of one name: no property they both filter on keeps them apart. */
    public static boolean overlaps(Entry first, Entry second) {
        for (Map.Entry<String, Set<String>> property : first.properties().entrySet()) {
            Set<String> others = second.properties().get(property.getKey());
            if (others != null && Collections.disjoint(property.getValue(), others)) return false;
        }
        return true;
    }

    private static String noun(MaterialKind kind) {
        return switch (kind) {
            case BLOCKS -> "block";
            case ITEMS -> "item";
            case ENTITIES -> "entity";
        };
    }

    private static String example(MaterialKind kind) {
        return switch (kind) {
            case BLOCKS -> "minecraft:water";
            case ITEMS -> "minecraft:torch";
            case ENTITIES -> "minecraft:zombie";
        };
    }

    /** The material kind a declaration keyword names. */
    static MaterialKind kind(String keyword) {
        return MaterialKind.valueOf(keyword.toUpperCase(Locale.ROOT));
    }
}

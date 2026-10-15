package dev.elifian.chaoslumen.common.runtime.material.id;

import dev.elifian.chaoslumen.common.pack.material.LumenMaterials;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import static dev.elifian.chaoslumen.common.runtime.material.LumenMaterialRegistryImpl.UNASSIGNED;

public record LumenPackMaterialMatchers(Map<ResourceLocation, List<BlockEntry>> blocks, List<TagEntry<Block>> blockTags,
        Map<ResourceLocation, Integer> items, List<TagEntry<Item>> itemTags,
        Map<ResourceLocation, Integer> entities, List<TagEntry<EntityType<?>>> entityTags) {
    public static final LumenPackMaterialMatchers EMPTY =
            new LumenPackMaterialMatchers(Map.of(), List.of(), Map.of(), List.of(), Map.of(), List.of());

    record BlockEntry(List<LumenStateFilter> filters, int packId) {
    }

    record TagEntry<T>(TagKey<T> tag, List<LumenStateFilter> filters, int packId) {
    }

    public static LumenPackMaterialMatchers parse(LumenMaterials materials) {
        Map<ResourceLocation, List<BlockEntry>> blocks = new HashMap<>();
        List<TagEntry<Block>> blockTags = new ArrayList<>();
        parseBlockEntries(materials.blocks(), blocks, blockTags);
        Map<ResourceLocation, Integer> items = new HashMap<>();
        List<TagEntry<Item>> itemTags = new ArrayList<>();
        parseNameEntries(materials.items(), Registries.ITEM, items, itemTags);
        Map<ResourceLocation, Integer> entities = new HashMap<>();
        List<TagEntry<EntityType<?>>> entityTags = new ArrayList<>();
        parseNameEntries(materials.entities(), Registries.ENTITY_TYPE, entities, entityTags);
        return new LumenPackMaterialMatchers(blocks, List.copyOf(blockTags), items, List.copyOf(itemTags), entities,
                List.copyOf(entityTags));
    }

    public int blockStateId(BlockState state) {
        List<BlockEntry> entries = this.blocks.get(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
        if (entries != null) {
            for (BlockEntry entry : entries) {
                if (LumenStateFilter.acceptAll(state, entry.filters())) {
                    return entry.packId();
                }
            }
        }
        for (TagEntry<Block> entry : this.blockTags) {
            if (state.is(entry.tag()) && LumenStateFilter.acceptAll(state, entry.filters())) {
                return entry.packId();
            }
        }
        return UNASSIGNED;
    }

    @SuppressWarnings("deprecation")
    public int itemId(Item item) {
        Integer packId = this.items.get(BuiltInRegistries.ITEM.getKey(item));
        if (packId != null) {
            return packId;
        }
        for (TagEntry<Item> entry : this.itemTags) {
            if (item.builtInRegistryHolder().is(entry.tag())) {
                return entry.packId();
            }
        }
        return UNASSIGNED;
    }

    public int entityId(EntityType<?> type) {
        Integer packId = this.entities.get(BuiltInRegistries.ENTITY_TYPE.getKey(type));
        if (packId != null) {
            return packId;
        }
        for (TagEntry<EntityType<?>> entry : this.entityTags) {
            if (type.is(entry.tag())) {
                return entry.packId();
            }
        }
        return UNASSIGNED;
    }

    public int packOnlyEntityId(ResourceLocation name) {
        return this.entities.getOrDefault(name, UNASSIGNED);
    }

    public int packOnlyItemId(ResourceLocation name) {
        return this.items.getOrDefault(name, UNASSIGNED);
    }

    private static void parseBlockEntries(Map<Integer, List<String>> entriesById,
            Map<ResourceLocation, List<BlockEntry>> blocks, List<TagEntry<Block>> blockTags) {
        for (Map.Entry<Integer, List<String>> line : entriesById.entrySet()) {
            int packId = line.getKey();
            for (LumenMaterialToken token : usableTokens(line.getValue())) {
                if (token.isTag()) {
                    blockTags.add(new TagEntry<>(TagKey.create(Registries.BLOCK, token.id()), token.filters(), packId));
                } else if (BuiltInRegistries.BLOCK.containsKey(token.id())) {
                    blocks.computeIfAbsent(token.id(), key -> new ArrayList<>())
                            .add(new BlockEntry(token.filters(), packId));
                }
            }
        }
    }

    private static <T> void parseNameEntries(Map<Integer, List<String>> entriesById,
            ResourceKey<? extends Registry<T>> registryKey, Map<ResourceLocation, Integer> firstIdByName,
            List<TagEntry<T>> tags) {
        for (Map.Entry<Integer, List<String>> line : entriesById.entrySet()) {
            int packId = line.getKey();
            for (LumenMaterialToken token : usableTokens(line.getValue())) {
                if (token.isTag()) {
                    tags.add(new TagEntry<>(TagKey.create(registryKey, token.id()), List.of(), packId));
                } else {
                    firstIdByName.putIfAbsent(token.id(), packId);
                }
            }
        }
    }

    private static List<LumenMaterialToken> usableTokens(List<String> rawTokens) {
        List<LumenMaterialToken> tokens = new ArrayList<>(rawTokens.size());
        for (String rawToken : rawTokens) {
            LumenMaterialToken token = LumenMaterialToken.parse(rawToken);
            if (token != null) {
                tokens.add(token);
            }
        }
        return tokens;
    }
}

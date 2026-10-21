package dev.elifian.avel.common.runtime.material.id;

import dev.elifian.avel.common.pack.material.AvelMaterials;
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

import static dev.elifian.avel.common.runtime.material.AvelMaterialRegistryImpl.UNASSIGNED;

public record AvelPackMaterialMatchers(Map<ResourceLocation, List<BlockEntry>> blocks, List<TagEntry<Block>> blockTags,
        Map<ResourceLocation, Integer> items, List<TagEntry<Item>> itemTags,
        Map<ResourceLocation, Integer> entities, List<TagEntry<EntityType<?>>> entityTags) {
    public static final AvelPackMaterialMatchers EMPTY = new AvelPackMaterialMatchers(Map.of(), List.of(), Map.of(), List.of(), Map.of(), List.of());

    record BlockEntry(List<AvelStateFilter> filters, int packId) {
    }

    record TagEntry<T>(TagKey<T> tag, List<AvelStateFilter> filters, int packId) {
    }

    public static AvelPackMaterialMatchers parse(AvelMaterials materials) {
        Map<ResourceLocation, List<BlockEntry>> blocks = new HashMap<>();
        List<TagEntry<Block>> blockTags = new ArrayList<>();
        parseBlockEntries(materials.blocks(), blocks, blockTags);
        Map<ResourceLocation, Integer> items = new HashMap<>();
        List<TagEntry<Item>> itemTags = new ArrayList<>();
        parseNameEntries(materials.items(), Registries.ITEM, items, itemTags);
        Map<ResourceLocation, Integer> entities = new HashMap<>();
        List<TagEntry<EntityType<?>>> entityTags = new ArrayList<>();
        parseNameEntries(materials.entities(), Registries.ENTITY_TYPE, entities, entityTags);
        return new AvelPackMaterialMatchers(blocks, List.copyOf(blockTags), items, List.copyOf(itemTags), entities, List.copyOf(entityTags));
    }

    public int blockStateId(BlockState state) {
        List<BlockEntry> entries = this.blocks.get(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
        if (entries != null) {
            for (BlockEntry entry : entries) {
                if (AvelStateFilter.acceptAll(state, entry.filters())) {
                    return entry.packId();
                }
            }
        }
        for (TagEntry<Block> entry : this.blockTags) {
            if (state.is(entry.tag()) && AvelStateFilter.acceptAll(state, entry.filters())) {
                return entry.packId();
            }
        }
        return UNASSIGNED;
    }

    @SuppressWarnings("deprecation")
    public int itemId(Item item) {
        Integer packId = this.items.get(BuiltInRegistries.ITEM.getKey(item));
        if (packId != null) return packId;
        for (TagEntry<Item> entry : this.itemTags) {
            if (item.builtInRegistryHolder().is(entry.tag())) return entry.packId();
        }
        return UNASSIGNED;
    }

    //#if MC >= 26.3
    //$$ @SuppressWarnings("deprecation")
    //#endif
    public int entityId(EntityType<?> type) {
        Integer packId = this.entities.get(BuiltInRegistries.ENTITY_TYPE.getKey(type));
        if (packId != null) return packId;
        for (TagEntry<EntityType<?>> entry : this.entityTags) {
            //#if MC >= 26.3
            //$$ if (type.builtInRegistryHolder().is(entry.tag())) {
            //#else
            if (type.is(entry.tag())) {
            //#endif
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

    private static void parseBlockEntries(Map<Integer, List<String>> entriesById, Map<ResourceLocation, List<BlockEntry>> blocks, List<TagEntry<Block>> blockTags) {
        for (Map.Entry<Integer, List<String>> line : entriesById.entrySet()) {
            int packId = line.getKey();
            for (AvelMaterialToken token : usableTokens(line.getValue())) {
                if (token.isTag()) {
                    blockTags.add(new TagEntry<>(TagKey.create(Registries.BLOCK, token.id()), token.filters(), packId));
                } else if (BuiltInRegistries.BLOCK.containsKey(token.id())) {
                    blocks.computeIfAbsent(token.id(), key -> new ArrayList<>()).add(new BlockEntry(token.filters(), packId));
                }
            }
        }
    }

    private static <T> void parseNameEntries(Map<Integer, List<String>> entriesById,
            ResourceKey<? extends Registry<T>> registryKey, Map<ResourceLocation, Integer> firstIdByName,
            List<TagEntry<T>> tags) {
        for (Map.Entry<Integer, List<String>> line : entriesById.entrySet()) {
            int packId = line.getKey();
            for (AvelMaterialToken token : usableTokens(line.getValue())) {
                if (token.isTag()) {
                    tags.add(new TagEntry<>(TagKey.create(registryKey, token.id()), List.of(), packId));
                } else {
                    firstIdByName.putIfAbsent(token.id(), packId);
                }
            }
        }
    }

    private static List<AvelMaterialToken> usableTokens(List<String> rawTokens) {
        List<AvelMaterialToken> tokens = new ArrayList<>(rawTokens.size());
        for (String rawToken : rawTokens) {
            AvelMaterialToken token = AvelMaterialToken.parse(rawToken);
            if (token != null) {
                tokens.add(token);
            }
        }
        return tokens;
    }
}

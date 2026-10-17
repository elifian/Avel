package dev.elifian.avel.common.runtime.material;

import dev.elifian.avel.common.api.material.AvelEmission;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

final class AvelMaterialEmissions {
    private volatile Map<Block, AvelEmission> codeBlocks = Map.of();
    private volatile Map<Item, AvelEmission> codeItems = Map.of();
    private volatile Map<EntityType<?>, AvelEmission> codeEntities = Map.of();
    private volatile AvelMaterialDefaults defaults = AvelMaterialDefaults.EMPTY;
    private volatile Map<Block, AvelEmission> blocks = Map.of();
    private volatile Map<Item, AvelEmission> items = Map.of();
    private volatile Map<EntityType<?>, AvelEmission> entities = Map.of();
    private volatile Map<RenderType, AvelEmission> renderTypes = Map.of();
    private volatile AvelEmissionPalette blockPalette = AvelEmissionPalette.EMPTY;

    boolean setBlock(Block block, AvelEmission emission) {
        Map<Block, AvelEmission> updated = withEmission(this.codeBlocks, block, emission);
        if (updated == null) {
            return false;
        }
        this.codeBlocks = updated;
        return mergeBlocks();
    }

    void setItem(Item item, AvelEmission emission) {
        Map<Item, AvelEmission> updated = withEmission(this.codeItems, item, emission);
        if (updated != null) {
            this.codeItems = updated;
            this.items = merged(this.defaults.itemEmissions(), updated);
        }
    }

    void setEntity(EntityType<?> type, AvelEmission emission) {
        Map<EntityType<?>, AvelEmission> updated = withEmission(this.codeEntities, type, emission);
        if (updated != null) {
            this.codeEntities = updated;
            this.entities = merged(this.defaults.entityEmissions(), updated);
        }
    }

    void setRenderType(RenderType renderType, AvelEmission emission) {
        Map<RenderType, AvelEmission> updated = withEmission(this.renderTypes, renderType, emission);
        if (updated != null) {
            this.renderTypes = updated;
        }
    }

    boolean setDefaults(AvelMaterialDefaults defaults) {
        this.defaults = defaults;
        this.items = merged(defaults.itemEmissions(), this.codeItems);
        this.entities = merged(defaults.entityEmissions(), this.codeEntities);
        return mergeBlocks();
    }

    boolean hasAny() {
        return !this.blocks.isEmpty() || !this.items.isEmpty() || !this.entities.isEmpty()
                || !this.renderTypes.isEmpty();
    }

    AvelEmission block(Block block) {
        return this.blocks.getOrDefault(block, AvelEmission.NONE);
    }

    AvelEmission item(Item item) {
        return this.items.getOrDefault(item, AvelEmission.NONE);
    }

    AvelEmission entity(EntityType<?> type) {
        return this.entities.getOrDefault(type, AvelEmission.NONE);
    }

    AvelEmission renderType(RenderType renderType) {
        return this.renderTypes.getOrDefault(renderType, AvelEmission.NONE);
    }

    boolean hasRenderTypeEmissions() {
        return !this.renderTypes.isEmpty();
    }

    int blockPaletteIndex(Block block) {
        AvelEmission emission = this.blocks.get(block);
        return emission == null ? AvelEmissionPalette.NOT_EMISSIVE : this.blockPalette.indexOf(emission);
    }

    AvelEmissionPalette blockPalette() {
        return this.blockPalette;
    }

    private boolean mergeBlocks() {
        Map<Block, AvelEmission> updated = merged(this.defaults.blockEmissions(), this.codeBlocks);
        boolean hasChanged = !updated.equals(this.blocks);
        this.blocks = updated;
        this.blockPalette = AvelEmissionPalette.of(updated.values());
        return hasChanged;
    }

    private static <K> Map<K, AvelEmission> merged(Map<K, AvelEmission> defaults, Map<K, AvelEmission> code) {
        if (defaults.isEmpty()) {
            return code;
        }
        Map<K, AvelEmission> merged = new IdentityHashMap<>(defaults);
        merged.putAll(code);
        return merged;
    }

    private static <K> Map<K, AvelEmission> withEmission(Map<K, AvelEmission> current, K key,
            AvelEmission emission) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(emission, "emission");
        AvelEmission previous = current.getOrDefault(key, AvelEmission.NONE);
        if (previous.equals(emission)) {
            return null;
        }
        Map<K, AvelEmission> updated = new IdentityHashMap<>(current);
        if (emission.isEmissive()) {
            updated.put(key, emission);
        } else {
            updated.remove(key);
        }
        return updated;
    }
}

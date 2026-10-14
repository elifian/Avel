package dev.elifian.chaoslumen.common.runtime.material;

import dev.elifian.chaoslumen.common.api.material.LumenEmission;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

final class LumenMaterialEmissions {
    private volatile Map<Block, LumenEmission> codeBlocks = Map.of();
    private volatile Map<Item, LumenEmission> codeItems = Map.of();
    private volatile Map<EntityType<?>, LumenEmission> codeEntities = Map.of();
    private volatile LumenMaterialDefaults defaults = LumenMaterialDefaults.EMPTY;
    private volatile Map<Block, LumenEmission> blocks = Map.of();
    private volatile Map<Item, LumenEmission> items = Map.of();
    private volatile Map<EntityType<?>, LumenEmission> entities = Map.of();
    private volatile Map<RenderType, LumenEmission> renderTypes = Map.of();
    private volatile LumenEmissionPalette blockPalette = LumenEmissionPalette.EMPTY;

    boolean setBlock(Block block, LumenEmission emission) {
        Map<Block, LumenEmission> updated = withEmission(this.codeBlocks, block, emission);
        if (updated == null) {
            return false;
        }
        this.codeBlocks = updated;
        return mergeBlocks();
    }

    void setItem(Item item, LumenEmission emission) {
        Map<Item, LumenEmission> updated = withEmission(this.codeItems, item, emission);
        if (updated != null) {
            this.codeItems = updated;
            this.items = merged(this.defaults.itemEmissions(), updated);
        }
    }

    void setEntity(EntityType<?> type, LumenEmission emission) {
        Map<EntityType<?>, LumenEmission> updated = withEmission(this.codeEntities, type, emission);
        if (updated != null) {
            this.codeEntities = updated;
            this.entities = merged(this.defaults.entityEmissions(), updated);
        }
    }

    void setRenderType(RenderType renderType, LumenEmission emission) {
        Map<RenderType, LumenEmission> updated = withEmission(this.renderTypes, renderType, emission);
        if (updated != null) {
            this.renderTypes = updated;
        }
    }

    boolean setDefaults(LumenMaterialDefaults defaults) {
        this.defaults = defaults;
        this.items = merged(defaults.itemEmissions(), this.codeItems);
        this.entities = merged(defaults.entityEmissions(), this.codeEntities);
        return mergeBlocks();
    }

    boolean hasAny() {
        return !this.blocks.isEmpty() || !this.items.isEmpty() || !this.entities.isEmpty()
                || !this.renderTypes.isEmpty();
    }

    LumenEmission block(Block block) {
        return this.blocks.getOrDefault(block, LumenEmission.NONE);
    }

    LumenEmission item(Item item) {
        return this.items.getOrDefault(item, LumenEmission.NONE);
    }

    LumenEmission entity(EntityType<?> type) {
        return this.entities.getOrDefault(type, LumenEmission.NONE);
    }

    LumenEmission renderType(RenderType renderType) {
        return this.renderTypes.getOrDefault(renderType, LumenEmission.NONE);
    }

    boolean hasRenderTypeEmissions() {
        return !this.renderTypes.isEmpty();
    }

    int blockPaletteIndex(Block block) {
        LumenEmission emission = this.blocks.get(block);
        return emission == null ? LumenEmissionPalette.NOT_EMISSIVE : this.blockPalette.indexOf(emission);
    }

    LumenEmissionPalette blockPalette() {
        return this.blockPalette;
    }

    private boolean mergeBlocks() {
        Map<Block, LumenEmission> updated = merged(this.defaults.blockEmissions(), this.codeBlocks);
        boolean hasChanged = !updated.equals(this.blocks);
        this.blocks = updated;
        this.blockPalette = LumenEmissionPalette.of(updated.values());
        return hasChanged;
    }

    private static <K> Map<K, LumenEmission> merged(Map<K, LumenEmission> defaults, Map<K, LumenEmission> code) {
        if (defaults.isEmpty()) {
            return code;
        }
        Map<K, LumenEmission> merged = new IdentityHashMap<>(defaults);
        merged.putAll(code);
        return merged;
    }

    private static <K> Map<K, LumenEmission> withEmission(Map<K, LumenEmission> current, K key,
            LumenEmission emission) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(emission, "emission");
        LumenEmission previous = current.getOrDefault(key, LumenEmission.NONE);
        if (previous.equals(emission)) {
            return null;
        }
        Map<K, LumenEmission> updated = new IdentityHashMap<>(current);
        if (emission.isEmissive()) {
            updated.put(key, emission);
        } else {
            updated.remove(key);
        }
        return updated;
    }
}

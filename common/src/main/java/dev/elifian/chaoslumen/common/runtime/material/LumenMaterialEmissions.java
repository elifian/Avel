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
    private volatile Map<Block, LumenEmission> blocks = Map.of();
    private volatile Map<Item, LumenEmission> items = Map.of();
    private volatile Map<EntityType<?>, LumenEmission> entities = Map.of();
    private volatile Map<RenderType, LumenEmission> renderTypes = Map.of();
    private volatile LumenEmissionPalette blockPalette = LumenEmissionPalette.EMPTY;

    boolean setBlock(Block block, LumenEmission emission) {
        Map<Block, LumenEmission> updated = withEmission(this.blocks, block, emission);
        if (updated == null) {
            return false;
        }
        this.blocks = updated;
        this.blockPalette = LumenEmissionPalette.of(updated.values());
        return true;
    }

    void setItem(Item item, LumenEmission emission) {
        Map<Item, LumenEmission> updated = withEmission(this.items, item, emission);
        if (updated != null) {
            this.items = updated;
        }
    }

    void setEntity(EntityType<?> type, LumenEmission emission) {
        Map<EntityType<?>, LumenEmission> updated = withEmission(this.entities, type, emission);
        if (updated != null) {
            this.entities = updated;
        }
    }

    void setRenderType(RenderType renderType, LumenEmission emission) {
        Map<RenderType, LumenEmission> updated = withEmission(this.renderTypes, renderType, emission);
        if (updated != null) {
            this.renderTypes = updated;
        }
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

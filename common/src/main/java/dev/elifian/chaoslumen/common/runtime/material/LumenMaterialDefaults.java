package dev.elifian.chaoslumen.common.runtime.material;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.elifian.chaoslib.common.util.IdentifierUtil;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.material.LumenEmission;
import java.io.IOException;
import java.io.Reader;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;

record LumenMaterialDefaults(Map<Block, Block> blockLike, Map<Block, Integer> blockIds, Map<Item, Item> itemLike,
        Map<Item, Integer> itemIds, Map<EntityType<?>, EntityType<?>> entityLike,
        Map<EntityType<?>, Integer> entityIds, Map<Fluid, Fluid> fluidLike, Map<Fluid, Integer> fluidIds,
        Map<Block, LumenEmission> blockEmissions, Map<Item, LumenEmission> itemEmissions,
        Map<EntityType<?>, LumenEmission> entityEmissions) {
    static final LumenMaterialDefaults EMPTY = new LumenMaterialDefaults(Map.of(), Map.of(), Map.of(), Map.of(),
            Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
    static final String PATH = "chaoslumen/materials.json";
    private static final String LIKE = "like";
    private static final String ID = "id";
    private static final String EMISSION = "emission";
    private static final String EMISSION_THRESHOLD = "emission_threshold";

    static LumenMaterialDefaults load(ResourceManager resources) {
        Builder builder = new Builder();
        for (String namespace : resources.getNamespaces()) {
            List<Resource> stack = resources.getResourceStack(IdentifierUtil.id(namespace, PATH));
            for (Resource resource : stack) {
                builder.read(namespace, resource);
            }
        }
        return builder.build();
    }

    boolean isEmpty() {
        return this.equals(EMPTY);
    }

    private static final class Builder {
        private final Map<Block, Block> blockLike = new IdentityHashMap<>();
        private final Map<Block, Integer> blockIds = new IdentityHashMap<>();
        private final Map<Item, Item> itemLike = new IdentityHashMap<>();
        private final Map<Item, Integer> itemIds = new IdentityHashMap<>();
        private final Map<EntityType<?>, EntityType<?>> entityLike = new IdentityHashMap<>();
        private final Map<EntityType<?>, Integer> entityIds = new IdentityHashMap<>();
        private final Map<Fluid, Fluid> fluidLike = new IdentityHashMap<>();
        private final Map<Fluid, Integer> fluidIds = new IdentityHashMap<>();
        private final Map<Block, LumenEmission> blockEmissions = new IdentityHashMap<>();
        private final Map<Item, LumenEmission> itemEmissions = new IdentityHashMap<>();
        private final Map<EntityType<?>, LumenEmission> entityEmissions = new IdentityHashMap<>();

        void read(String namespace, Resource resource) {
            String source = resource.sourcePackId() + ":" + namespace + "/" + PATH;
            try (Reader reader = resource.openAsReader()) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                readSection(root, "blocks", BuiltInRegistries.BLOCK, this.blockLike, this.blockIds,
                        this.blockEmissions, source);
                readSection(root, "items", BuiltInRegistries.ITEM, this.itemLike, this.itemIds, this.itemEmissions,
                        source);
                readSection(root, "entities", BuiltInRegistries.ENTITY_TYPE, this.entityLike, this.entityIds,
                        this.entityEmissions, source);
                readSection(root, "fluids", BuiltInRegistries.FLUID, this.fluidLike, this.fluidIds, null, source);
            } catch (IOException | RuntimeException exception) {
                ChaosLumen.LOGGER.warn("Skipping material file {}: {}", source, exception.getMessage());
            }
        }

        private static <T> void readSection(JsonObject root, String section, Registry<T> registry, Map<T, T> like,
                Map<T, Integer> ids, Map<T, LumenEmission> emissions, String source) {
            if (!root.has(section)) {
                return;
            }
            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject(section).entrySet()) {
                Optional<T> target = lookup(registry, entry.getKey());
                if (target.isEmpty()) {
                    continue;
                }
                JsonObject mapping = entry.getValue().getAsJsonObject();
                if (mapping.has(LIKE)) {
                    Optional<T> reference = lookup(registry, mapping.get(LIKE).getAsString());
                    if (reference.isPresent()) {
                        like.put(target.get(), reference.get());
                    } else {
                        ChaosLumen.LOGGER.debug("{}: {} is not registered", source, mapping.get(LIKE).getAsString());
                    }
                }
                if (mapping.has(ID)) {
                    ids.put(target.get(), mapping.get(ID).getAsInt());
                }
                if (mapping.has(EMISSION)) {
                    if (emissions == null) {
                        throw new IllegalArgumentException(section + " do not take an emission");
                    }
                    float threshold = mapping.has(EMISSION_THRESHOLD)
                            ? mapping.get(EMISSION_THRESHOLD).getAsFloat() : 0.0f;
                    emissions.put(target.get(), new LumenEmission(mapping.get(EMISSION).getAsFloat(), threshold));
                }
            }
        }

        private static <T> Optional<T> lookup(Registry<T> registry, String name) {
            ResourceLocation location = ResourceLocation.tryParse(name);
            return location == null || !registry.containsKey(location) ? Optional.empty()
                    : Optional.ofNullable(registry.get(location));
        }

        LumenMaterialDefaults build() {
            return new LumenMaterialDefaults(Map.copyOf(this.blockLike), Map.copyOf(this.blockIds),
                    Map.copyOf(this.itemLike), Map.copyOf(this.itemIds), Map.copyOf(this.entityLike),
                    Map.copyOf(this.entityIds), Map.copyOf(this.fluidLike), Map.copyOf(this.fluidIds),
                    Map.copyOf(this.blockEmissions), Map.copyOf(this.itemEmissions),
                    Map.copyOf(this.entityEmissions));
        }
    }
}

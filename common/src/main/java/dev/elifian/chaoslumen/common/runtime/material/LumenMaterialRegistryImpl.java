package dev.elifian.chaoslumen.common.runtime.material;

import dev.elifian.chaoslumen.common.api.material.LumenEmission;
import dev.elifian.chaoslumen.common.api.material.LumenMaterialRegistry;
import dev.elifian.chaoslumen.common.pack.material.LumenMaterials;
import dev.elifian.chaoslumen.common.runtime.material.id.LumenBlockStates;
import dev.elifian.chaoslumen.common.runtime.material.id.LumenPackMaterialMatchers;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

public final class LumenMaterialRegistryImpl implements LumenMaterialRegistry {
    public static final int UNASSIGNED = -1;
    private static final int MAX_LIKE_CHAIN_LENGTH = 8;
    private static final int LIKE_CHAIN_START = 0;

    private final Map<BlockState, Integer> stateIdOverrides = new IdentityHashMap<>();
    private final Map<Block, Integer> blockIdOverrides = new IdentityHashMap<>();
    private final Map<Block, Block> blockLikeReferences = new IdentityHashMap<>();
    private final Map<Item, Integer> itemIdOverrides = new IdentityHashMap<>();
    private final Map<Item, Item> itemLikeReferences = new IdentityHashMap<>();
    private final Map<EntityType<?>, Integer> entityIdOverrides = new IdentityHashMap<>();
    private final Map<EntityType<?>, EntityType<?>> entityLikeReferences = new IdentityHashMap<>();
    private final LumenMaterialEmissions emissions = new LumenMaterialEmissions();
    private volatile Map<Fluid, Fluid> fluidLikeReferences = Map.of();
    private volatile Map<Fluid, Integer> fluidIdOverrides = Map.of();
    private LumenPackMaterialMatchers packMatchers = LumenPackMaterialMatchers.EMPTY;
    private volatile LumenMaterialDefaults defaults = LumenMaterialDefaults.EMPTY;
    private volatile ResolvedIds resolvedIds;
    private volatile int changeCount;

    private record ResolvedIds(Reference2IntOpenHashMap<BlockState> blockStates, Reference2IntOpenHashMap<Item> items,
            Reference2IntOpenHashMap<EntityType<?>> entities) {
    }

    public synchronized void install(LumenMaterials materials) {
        this.packMatchers = LumenPackMaterialMatchers.parse(materials);
        markChanged();
    }

    public void loadDefaults(ResourceManager resources) {
        installDefaults(LumenMaterialDefaults.load(resources));
    }

    synchronized void installDefaults(LumenMaterialDefaults defaults) {
        if (defaults.equals(this.defaults)) {
            return;
        }
        this.defaults = defaults;
        this.emissions.setDefaults(defaults);
        markChanged();
    }

    public synchronized void invalidate() {
        this.resolvedIds = null;
    }

    public int changeCount() {
        return this.changeCount;
    }

    public synchronized int specialEntityId(ResourceLocation name) {
        return this.packMatchers.packOnlyEntityId(name);
    }

    public synchronized int specialItemId(ResourceLocation name) {
        return this.packMatchers.packOnlyItemId(name);
    }

    @Override
    public synchronized void treatBlockLike(Block block, Block reference) {
        putAndMarkIfChanged(this.blockLikeReferences, block, reference);
    }

    @Override
    public synchronized void assignBlockId(Block block, int packId) {
        putAndMarkIfChanged(this.blockIdOverrides, block, packId);
    }

    @Override
    public synchronized void assignBlockStateId(BlockState state, int packId) {
        putAndMarkIfChanged(this.stateIdOverrides, state, packId);
    }

    @Override
    public synchronized void treatItemLike(Item item, Item reference) {
        putAndMarkIfChanged(this.itemLikeReferences, item, reference);
    }

    @Override
    public synchronized void assignItemId(Item item, int packId) {
        putAndMarkIfChanged(this.itemIdOverrides, item, packId);
    }

    @Override
    public synchronized void treatEntityLike(EntityType<?> type, EntityType<?> reference) {
        putAndMarkIfChanged(this.entityLikeReferences, type, reference);
    }

    @Override
    public synchronized void assignEntityId(EntityType<?> type, int packId) {
        putAndMarkIfChanged(this.entityIdOverrides, type, packId);
    }

    @Override
    public synchronized void forgetBlock(Block block) {
        boolean hadReference = this.blockLikeReferences.remove(block) != null;
        boolean hadBlockId = this.blockIdOverrides.remove(block) != null;
        boolean hadStateIds = this.stateIdOverrides.keySet().removeIf(state -> state.getBlock() == block);
        if (hadReference || hadBlockId || hadStateIds) {
            markChanged();
        }
    }

    @Override
    public synchronized void treatFluidLike(Fluid fluid, Fluid reference) {
        Objects.requireNonNull(reference, "reference");
        this.fluidLikeReferences = withEntry(this.fluidLikeReferences, Objects.requireNonNull(fluid, "fluid"),
                reference);
    }

    @Override
    public synchronized void assignFluidId(Fluid fluid, int packId) {
        this.fluidIdOverrides = withEntry(this.fluidIdOverrides, Objects.requireNonNull(fluid, "fluid"), packId);
    }

    @Override
    public synchronized void forgetFluid(Fluid fluid) {
        boolean hadReference = this.fluidLikeReferences.containsKey(fluid);
        boolean hadId = this.fluidIdOverrides.containsKey(fluid);
        if (hadReference || hadId) {
            this.fluidLikeReferences = withoutEntry(this.fluidLikeReferences, fluid);
            this.fluidIdOverrides = withoutEntry(this.fluidIdOverrides, fluid);
            markChanged();
        }
    }

    @Override
    public int fluidId(FluidState state) {
        FluidState current = state;
        for (int hop = LIKE_CHAIN_START; hop < MAX_LIKE_CHAIN_LENGTH; hop++) {
            Integer pinned = fluidPin(current.getType());
            if (pinned != null) {
                return pinned;
            }
            Fluid reference = fluidReference(current.getType());
            if (reference == null) {
                break;
            }
            current = equivalentState(current, reference);
        }
        return blockStateId(current.createLegacyBlock());
    }

    public Fluid fluidFamily(Fluid fluid) {
        Fluid current = fluid;
        for (int hop = LIKE_CHAIN_START; hop < MAX_LIKE_CHAIN_LENGTH; hop++) {
            Fluid reference = fluidReference(current);
            if (reference == null) {
                return current;
            }
            current = reference;
        }
        return current;
    }

    public boolean hasFluidReferences() {
        return !this.fluidLikeReferences.isEmpty() || !this.defaults.fluidLike().isEmpty();
    }

    private Integer fluidPin(Fluid fluid) {
        Integer pinned = this.fluidIdOverrides.get(fluid);
        return pinned != null || this.fluidLikeReferences.containsKey(fluid) ? pinned
                : this.defaults.fluidIds().get(fluid);
    }

    private Fluid fluidReference(Fluid fluid) {
        Fluid reference = this.fluidLikeReferences.get(fluid);
        return reference != null || this.fluidIdOverrides.containsKey(fluid) ? reference
                : this.defaults.fluidLike().get(fluid);
    }

    @Override
    public int blockId(Block block) {
        return blockStateId(block.defaultBlockState());
    }

    @Override
    public int blockStateId(BlockState state) {
        Reference2IntOpenHashMap<BlockState> blockStates = resolvedIds().blockStates();
        if (blockStates.containsKey(state)) {
            return blockStates.getInt(state);
        }
        return resolveStateOutsideRegistry(state);
    }

    @Override
    public int itemId(Item item) {
        Reference2IntOpenHashMap<Item> items = resolvedIds().items();
        if (items.containsKey(item)) {
            return items.getInt(item);
        }
        return resolveUncachedItem(item);
    }

    @Override
    public int entityId(EntityType<?> type) {
        Reference2IntOpenHashMap<EntityType<?>> entities = resolvedIds().entities();
        if (entities.containsKey(type)) {
            return entities.getInt(type);
        }
        return resolveUncachedEntity(type);
    }

    @Override
    public synchronized void setEmission(Block block, LumenEmission emission) {
        if (this.emissions.setBlock(block, emission)) {
            markChanged();
        }
    }

    @Override
    public void setEmission(Item item, LumenEmission emission) {
        this.emissions.setItem(item, emission);
    }

    @Override
    public void setEmission(EntityType<?> type, LumenEmission emission) {
        this.emissions.setEntity(type, emission);
    }

    @Override
    public void setEmission(RenderType renderType, LumenEmission emission) {
        this.emissions.setRenderType(renderType, emission);
    }

    @Override
    public LumenEmission emission(Block block) {
        return this.emissions.block(block);
    }

    @Override
    public LumenEmission emission(Item item) {
        return this.emissions.item(item);
    }

    @Override
    public LumenEmission emission(EntityType<?> type) {
        return this.emissions.entity(type);
    }

    @Override
    public LumenEmission emission(RenderType renderType) {
        return this.emissions.renderType(renderType);
    }

    public boolean hasRenderTypeEmissions() {
        return this.emissions.hasRenderTypeEmissions();
    }

    public boolean hasEmissions() {
        return this.emissions.hasAny();
    }

    public int blockEmissionIndex(Block block) {
        return this.emissions.blockPaletteIndex(block);
    }

    public LumenEmissionPalette blockEmissionPalette() {
        return this.emissions.blockPalette();
    }

    private <K, V> void putAndMarkIfChanged(Map<K, V> overrides, K key, V value) {
        if (!Objects.equals(overrides.put(key, value), value)) {
            markChanged();
        }
    }

    private <K, V> Map<K, V> withEntry(Map<K, V> current, K key, V value) {
        if (Objects.equals(current.get(key), value)) {
            return current;
        }
        Map<K, V> copy = new IdentityHashMap<>(current);
        copy.put(key, value);
        markChanged();
        return Collections.unmodifiableMap(copy);
    }

    private static <K, V> Map<K, V> withoutEntry(Map<K, V> current, K key) {
        if (!current.containsKey(key)) {
            return current;
        }
        Map<K, V> copy = new IdentityHashMap<>(current);
        copy.remove(key);
        return Collections.unmodifiableMap(copy);
    }

    private static FluidState equivalentState(FluidState state, Fluid reference) {
        if (!(reference instanceof FlowingFluid flowingReference)) {
            return reference.defaultFluidState();
        }
        boolean isFalling = state.hasProperty(FlowingFluid.FALLING) && state.getValue(FlowingFluid.FALLING);
        if (state.isSource()) {
            return flowingReference.getSource(isFalling);
        }
        return flowingReference.getFlowing(state.getAmount(), isFalling);
    }

    private void markChanged() {
        this.resolvedIds = null;
        this.changeCount++;
    }

    private ResolvedIds resolvedIds() {
        ResolvedIds current = this.resolvedIds;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (this.resolvedIds == null) {
                this.resolvedIds = resolveAllRegisteredIds();
            }
            return this.resolvedIds;
        }
    }

    private ResolvedIds resolveAllRegisteredIds() {
        Reference2IntOpenHashMap<BlockState> blockStates = createIdMap();
        for (BlockState state : Block.BLOCK_STATE_REGISTRY) {
            blockStates.put(state, resolveState(state, LIKE_CHAIN_START));
        }
        Reference2IntOpenHashMap<Item> items = createIdMap();
        for (Item item : BuiltInRegistries.ITEM) {
            items.put(item, resolveItem(item, LIKE_CHAIN_START));
        }
        Reference2IntOpenHashMap<EntityType<?>> entities = createIdMap();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            entities.put(type, resolveEntity(type, LIKE_CHAIN_START));
        }
        return new ResolvedIds(blockStates, items, entities);
    }

    private static <T> Reference2IntOpenHashMap<T> createIdMap() {
        Reference2IntOpenHashMap<T> ids = new Reference2IntOpenHashMap<>();
        ids.defaultReturnValue(UNASSIGNED);
        return ids;
    }

    private synchronized int resolveStateOutsideRegistry(BlockState state) {
        return resolveState(state, LIKE_CHAIN_START);
    }

    private synchronized int resolveUncachedItem(Item item) {
        return resolveItem(item, LIKE_CHAIN_START);
    }

    private synchronized int resolveUncachedEntity(EntityType<?> type) {
        return resolveEntity(type, LIKE_CHAIN_START);
    }

    private int resolveState(BlockState state, int likeChainLength) {
        Integer overrideId = this.stateIdOverrides.get(state);
        if (overrideId != null) {
            return overrideId;
        }
        Block block = state.getBlock();
        overrideId = this.blockIdOverrides.get(block);
        if (overrideId != null) {
            return overrideId;
        }
        Block reference = this.blockLikeReferences.get(block);
        if (reference == null) {
            overrideId = this.defaults.blockIds().get(block);
            if (overrideId != null) {
                return overrideId;
            }
            reference = this.defaults.blockLike().get(block);
        }
        if (shouldFollowLike(block, reference, likeChainLength)) {
            return resolveState(LumenBlockStates.copyMatchingProperties(state, reference), likeChainLength + 1);
        }
        return this.packMatchers.blockStateId(state);
    }

    private int resolveItem(Item item, int likeChainLength) {
        Integer overrideId = this.itemIdOverrides.get(item);
        if (overrideId != null) {
            return overrideId;
        }
        Item reference = this.itemLikeReferences.get(item);
        if (reference == null) {
            overrideId = this.defaults.itemIds().get(item);
            if (overrideId != null) {
                return overrideId;
            }
            reference = this.defaults.itemLike().get(item);
        }
        if (shouldFollowLike(item, reference, likeChainLength)) {
            return resolveItem(reference, likeChainLength + 1);
        }
        return this.packMatchers.itemId(item);
    }

    private int resolveEntity(EntityType<?> type, int likeChainLength) {
        Integer overrideId = this.entityIdOverrides.get(type);
        if (overrideId != null) {
            return overrideId;
        }
        EntityType<?> reference = this.entityLikeReferences.get(type);
        if (reference == null) {
            overrideId = this.defaults.entityIds().get(type);
            if (overrideId != null) {
                return overrideId;
            }
            reference = this.defaults.entityLike().get(type);
        }
        if (shouldFollowLike(type, reference, likeChainLength)) {
            return resolveEntity(reference, likeChainLength + 1);
        }
        return this.packMatchers.entityId(type);
    }

    private static <T> boolean shouldFollowLike(T subject, T reference, int likeChainLength) {
        return reference != null && reference != subject && likeChainLength < MAX_LIKE_CHAIN_LENGTH;
    }
}

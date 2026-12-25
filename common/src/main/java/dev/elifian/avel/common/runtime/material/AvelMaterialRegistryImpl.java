package dev.elifian.avel.common.runtime.material;

import dev.elifian.avel.common.api.material.AvelEmission;
import dev.elifian.avel.common.api.material.AvelMaterialRegistry;
import dev.elifian.avel.common.pack.material.AvelMaterials;
import dev.elifian.avel.common.runtime.material.id.AvelBlockStates;
import dev.elifian.avel.common.runtime.material.id.AvelPackMaterialMatchers;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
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
import org.jetbrains.annotations.Nullable;

public final class AvelMaterialRegistryImpl implements AvelMaterialRegistry {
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
    private final AvelMaterialEmissions emissions = new AvelMaterialEmissions();
    private volatile Map<Fluid, Fluid> fluidLikeReferences = Map.of();
    private volatile Map<Fluid, Integer> fluidIdOverrides = Map.of();
    private AvelPackMaterialMatchers packMatchers = AvelPackMaterialMatchers.EMPTY;
    private AvelMaterials installedMaterials = AvelMaterials.EMPTY;
    private volatile AvelMaterialDefaults defaults = AvelMaterialDefaults.EMPTY;
    private volatile ResolvedIds resolvedIds;
    private volatile int changeCount;
    /** Counts every change but installs; a table resolved in the background holds only for the version it read. */
    private int overridesVersion;
    private @Nullable Resolved prepared;
    private @Nullable Resolved uninstalled;

    private record ResolvedIds(Reference2IntOpenHashMap<BlockState> blockStates, Reference2IntOpenHashMap<Item> items, Reference2IntOpenHashMap<EntityType<?>> entities) {
    }

    /** The ids of one pack's materials, resolved against overrides of one version. */
    private record Resolved(AvelMaterials materials, int overridesVersion, AvelPackMaterialMatchers matchers, ResolvedIds ids) {
    }

    /**
     * Takes materials for every later lookup. A table {@link #prepare} resolved for them, or the one of the materials
     * installed before, is taken as is; otherwise the first lookup resolves every registered block state, item and entity.
     */
    public synchronized void install(AvelMaterials materials) {
        if (materials.equals(this.installedMaterials)) return;
        ResolvedIds current = this.resolvedIds;
        Resolved previous = current == null ? null : new Resolved(this.installedMaterials, this.overridesVersion, this.packMatchers, current);
        Resolved ready = this.isCurrent(this.prepared, materials) ? this.prepared : this.isCurrent(this.uninstalled, materials) ? this.uninstalled : null;
        this.installedMaterials = materials;
        this.packMatchers = ready != null ? ready.matchers() : AvelPackMaterialMatchers.parse(materials);
        this.resolvedIds = ready != null ? ready.ids() : null;
        this.changeCount++;
        if (previous != null) this.uninstalled = previous;
    }

    /**
     * Resolves the ids of materials on a background thread, so {@link #install} of the same materials does not resolve
     * them on the thread of the first lookup.
     */
    public CompletableFuture<Void> prepare(AvelMaterials materials) {
        Sources sources;
        int version;
        synchronized (this) {
            boolean isInstalled = materials.equals(this.installedMaterials) && this.resolvedIds != null;
            if (isInstalled || this.isCurrent(this.prepared, materials) || this.isCurrent(this.uninstalled, materials)) return CompletableFuture.completedFuture(null);
            version = this.overridesVersion;
            sources = new Sources(new IdentityHashMap<>(this.stateIdOverrides), new IdentityHashMap<>(this.blockIdOverrides), new IdentityHashMap<>(this.blockLikeReferences), new IdentityHashMap<>(this.itemIdOverrides), new IdentityHashMap<>(this.itemLikeReferences), new IdentityHashMap<>(this.entityIdOverrides), new IdentityHashMap<>(this.entityLikeReferences), this.defaults, AvelPackMaterialMatchers.EMPTY);
        }
        return CompletableFuture.runAsync(() -> this.storePrepared(materials, version, sources.withMatchers(AvelPackMaterialMatchers.parse(materials))), Util.backgroundExecutor());
    }

    private void storePrepared(AvelMaterials materials, int version, Sources sources) {
        ResolvedIds ids = sources.resolveAll();
        synchronized (this) {
            if (version == this.overridesVersion) this.prepared = new Resolved(materials, version, sources.matchers(), ids);
        }
    }

    private boolean isCurrent(@Nullable Resolved resolved, AvelMaterials materials) {
        return resolved != null && resolved.overridesVersion() == this.overridesVersion && resolved.materials().equals(materials);
    }

    public void loadDefaults(ResourceManager resources) {
        installDefaults(AvelMaterialDefaults.load(resources));
    }

    synchronized void installDefaults(AvelMaterialDefaults defaults) {
        if (defaults.equals(this.defaults)) return;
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
        if (hadReference || hadBlockId || hadStateIds) markChanged();
    }

    @Override
    public synchronized void treatFluidLike(Fluid fluid, Fluid reference) {
        Objects.requireNonNull(reference, "reference");
        this.fluidLikeReferences = withEntry(this.fluidLikeReferences, Objects.requireNonNull(fluid, "fluid"), reference);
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
            if (pinned != null) return pinned;
            Fluid reference = fluidReference(current.getType());
            if (reference == null) break;
            current = equivalentState(current, reference);
        }
        return blockStateId(current.createLegacyBlock());
    }

    public Fluid fluidFamily(Fluid fluid) {
        Fluid current = fluid;
        for (int hop = LIKE_CHAIN_START; hop < MAX_LIKE_CHAIN_LENGTH; hop++) {
            Fluid reference = fluidReference(current);
            if (reference == null) return current;
            current = reference;
        }
        return current;
    }

    public boolean hasFluidReferences() {
        return !this.fluidLikeReferences.isEmpty() || !this.defaults.fluidLike().isEmpty();
    }

    private Integer fluidPin(Fluid fluid) {
        Integer pinned = this.fluidIdOverrides.get(fluid);
        return pinned != null || this.fluidLikeReferences.containsKey(fluid) ? pinned : this.defaults.fluidIds().get(fluid);
    }

    private Fluid fluidReference(Fluid fluid) {
        Fluid reference = this.fluidLikeReferences.get(fluid);
        return reference != null || this.fluidIdOverrides.containsKey(fluid) ? reference : this.defaults.fluidLike().get(fluid);
    }

    @Override
    public int blockId(Block block) {
        return blockStateId(block.defaultBlockState());
    }

    @Override
    public int blockStateId(BlockState state) {
        Reference2IntOpenHashMap<BlockState> blockStates = resolvedIds().blockStates();
        if (blockStates.containsKey(state)) return blockStates.getInt(state);
        return resolveStateOutsideRegistry(state);
    }

    @Override
    public int itemId(Item item) {
        Reference2IntOpenHashMap<Item> items = resolvedIds().items();
        if (items.containsKey(item)) return items.getInt(item);
        return resolveUncachedItem(item);
    }

    @Override
    public int entityId(EntityType<?> type) {
        Reference2IntOpenHashMap<EntityType<?>> entities = resolvedIds().entities();
        if (entities.containsKey(type)) return entities.getInt(type);
        return resolveUncachedEntity(type);
    }

    @Override
    public synchronized void setEmission(Block block, AvelEmission emission) {
        if (this.emissions.setBlock(block, emission)) markChanged();
    }

    @Override
    public void setEmission(Item item, AvelEmission emission) {
        this.emissions.setItem(item, emission);
    }

    @Override
    public void setEmission(EntityType<?> type, AvelEmission emission) {
        this.emissions.setEntity(type, emission);
    }

    @Override
    public void setEmission(RenderType renderType, AvelEmission emission) {
        this.emissions.setRenderType(renderType, emission);
    }

    @Override
    public AvelEmission emission(Block block) {
        return this.emissions.block(block);
    }

    @Override
    public AvelEmission emission(Item item) {
        return this.emissions.item(item);
    }

    @Override
    public AvelEmission emission(EntityType<?> type) {
        return this.emissions.entity(type);
    }

    @Override
    public AvelEmission emission(RenderType renderType) {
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

    public AvelEmissionPalette blockEmissionPalette() {
        return this.emissions.blockPalette();
    }

    private <K, V> void putAndMarkIfChanged(Map<K, V> overrides, K key, V value) {
        if (!Objects.equals(overrides.put(key, value), value)) markChanged();
    }

    private <K, V> Map<K, V> withEntry(Map<K, V> current, K key, V value) {
        if (Objects.equals(current.get(key), value)) return current;
        Map<K, V> copy = new IdentityHashMap<>(current);
        copy.put(key, value);
        markChanged();
        return Collections.unmodifiableMap(copy);
    }

    private static <K, V> Map<K, V> withoutEntry(Map<K, V> current, K key) {
        if (!current.containsKey(key)) return current;
        Map<K, V> copy = new IdentityHashMap<>(current);
        copy.remove(key);
        return Collections.unmodifiableMap(copy);
    }

    private static FluidState equivalentState(FluidState state, Fluid reference) {
        if (!(reference instanceof FlowingFluid flowingReference)) return reference.defaultFluidState();
        boolean isFalling = state.hasProperty(FlowingFluid.FALLING) && state.getValue(FlowingFluid.FALLING);
        if (state.isSource()) return flowingReference.getSource(isFalling);
        return flowingReference.getFlowing(state.getAmount(), isFalling);
    }

    private void markChanged() {
        this.resolvedIds = null;
        this.changeCount++;
        this.overridesVersion++;
    }

    private ResolvedIds resolvedIds() {
        ResolvedIds current = this.resolvedIds;
        if (current != null) return current;
        synchronized (this) {
            if (this.resolvedIds == null) this.resolvedIds = this.liveSources().resolveAll();
            return this.resolvedIds;
        }
    }

    /** Reads the fields themselves, so only while holding this registry's lock. */
    private Sources liveSources() {
        return new Sources(this.stateIdOverrides, this.blockIdOverrides, this.blockLikeReferences, this.itemIdOverrides, this.itemLikeReferences, this.entityIdOverrides, this.entityLikeReferences, this.defaults, this.packMatchers);
    }

    private synchronized int resolveStateOutsideRegistry(BlockState state) {
        return this.liveSources().state(state, LIKE_CHAIN_START);
    }

    private synchronized int resolveUncachedItem(Item item) {
        return this.liveSources().item(item, LIKE_CHAIN_START);
    }

    private synchronized int resolveUncachedEntity(EntityType<?> type) {
        return this.liveSources().entity(type, LIKE_CHAIN_START);
    }

    /** What the id of a block state, item or entity follows from: overrides, like references, defaults, then the pack. */
    private record Sources(Map<BlockState, Integer> stateIds, Map<Block, Integer> blockIds, Map<Block, Block> blockLike, Map<Item, Integer> itemIds, Map<Item, Item> itemLike, Map<EntityType<?>, Integer> entityIds, Map<EntityType<?>, EntityType<?>> entityLike, AvelMaterialDefaults defaults, AvelPackMaterialMatchers matchers) {
        Sources withMatchers(AvelPackMaterialMatchers parsed) {
            return new Sources(this.stateIds, this.blockIds, this.blockLike, this.itemIds, this.itemLike, this.entityIds, this.entityLike, this.defaults, parsed);
        }

        ResolvedIds resolveAll() {
            Reference2IntOpenHashMap<BlockState> blockStates = createIdMap();
            for (BlockState state : Block.BLOCK_STATE_REGISTRY) blockStates.put(state, this.state(state, LIKE_CHAIN_START));
            Reference2IntOpenHashMap<Item> items = createIdMap();
            for (Item item : BuiltInRegistries.ITEM) items.put(item, this.item(item, LIKE_CHAIN_START));
            Reference2IntOpenHashMap<EntityType<?>> entities = createIdMap();
            for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) entities.put(type, this.entity(type, LIKE_CHAIN_START));
            return new ResolvedIds(blockStates, items, entities);
        }

        int state(BlockState state, int likeChainLength) {
            Integer overrideId = this.stateIds.get(state);
            if (overrideId != null) return overrideId;
            Block block = state.getBlock();
            overrideId = this.blockIds.get(block);
            if (overrideId != null) return overrideId;
            Block reference = this.blockLike.get(block);
            if (reference == null) {
                overrideId = this.defaults.blockIds().get(block);
                if (overrideId != null) return overrideId;
                reference = this.defaults.blockLike().get(block);
            }
            if (shouldFollowLike(block, reference, likeChainLength)) return this.state(AvelBlockStates.copyMatchingProperties(state, reference), likeChainLength + 1);
            return this.matchers.blockStateId(state);
        }

        int item(Item item, int likeChainLength) {
            Integer overrideId = this.itemIds.get(item);
            if (overrideId != null) return overrideId;
            Item reference = this.itemLike.get(item);
            if (reference == null) {
                overrideId = this.defaults.itemIds().get(item);
                if (overrideId != null) return overrideId;
                reference = this.defaults.itemLike().get(item);
            }
            if (shouldFollowLike(item, reference, likeChainLength)) return this.item(reference, likeChainLength + 1);
            return this.matchers.itemId(item);
        }

        int entity(EntityType<?> type, int likeChainLength) {
            Integer overrideId = this.entityIds.get(type);
            if (overrideId != null) return overrideId;
            EntityType<?> reference = this.entityLike.get(type);
            if (reference == null) {
                overrideId = this.defaults.entityIds().get(type);
                if (overrideId != null) return overrideId;
                reference = this.defaults.entityLike().get(type);
            }
            if (shouldFollowLike(type, reference, likeChainLength)) return this.entity(reference, likeChainLength + 1);
            return this.matchers.entityId(type);
        }
    }

    private static <T> Reference2IntOpenHashMap<T> createIdMap() {
        Reference2IntOpenHashMap<T> ids = new Reference2IntOpenHashMap<>();
        ids.defaultReturnValue(UNASSIGNED);
        return ids;
    }

    private static <T> boolean shouldFollowLike(T subject, T reference, int likeChainLength) {
        return reference != null && reference != subject && likeChainLength < MAX_LIKE_CHAIN_LENGTH;
    }
}

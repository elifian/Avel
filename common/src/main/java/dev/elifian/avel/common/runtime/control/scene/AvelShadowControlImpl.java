package dev.elifian.avel.common.runtime.control.scene;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.shadow.AvelShadowControl;
import java.util.ArrayList;
//#if MC >= 26.3
//$$ import java.util.EnumMap;
//#endif
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.renderer.RenderType;
//#if MC >= 26.3
//$$ import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
//#endif
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class AvelShadowControlImpl implements AvelShadowControl {
    private final Map<EntityType<?>, Decision> entityTypeDecisions = new IdentityHashMap<>();
    private final Map<BlockEntityType<?>, Decision> blockEntityTypeDecisions = new IdentityHashMap<>();
    private final Map<RenderType, Decision> renderTypeDecisions = new IdentityHashMap<>();
    //#if MC >= 26.3
    //$$ private final Map<ChunkSectionLayer, Decision> terrainLayerDecisions = new EnumMap<>(ChunkSectionLayer.class);
    //#endif
    private final List<OwnedFilter> filtersNewestFirst = new ArrayList<>();

    @Override
    public void setCastsShadow(String owner, EntityType<?> type, boolean castsShadow) {
        this.entityTypeDecisions.put(Objects.requireNonNull(type, "type"), new Decision(owner, castsShadow));
    }

    @Override
    public void setCastsShadow(String owner, BlockEntityType<?> type, boolean castsShadow) {
        this.blockEntityTypeDecisions.put(Objects.requireNonNull(type, "type"), new Decision(owner, castsShadow));
    }

    @Override
    public void setCastsShadow(String owner, RenderType renderType, boolean castsShadow) {
        this.renderTypeDecisions.put(Objects.requireNonNull(renderType, "renderType"), new Decision(owner, castsShadow));
    }

    //#if MC >= 26.3
    //$$ @Override
    //$$ public void setCastsShadow(String owner, ChunkSectionLayer layer, boolean castsShadow) {
        //$$ this.terrainLayerDecisions.put(Objects.requireNonNull(layer, "layer"), new Decision(owner, castsShadow));
    //$$ }
    //#endif

    @Override
    public void setEntityFilter(String owner, EntityFilter filter) {
        Objects.requireNonNull(owner, "owner");
        removeFilterOf(owner);
        if (filter != null) this.filtersNewestFirst.add(0, new OwnedFilter(owner, filter));
    }

    @Override
    public void clear(String owner) {
        this.entityTypeDecisions.values().removeIf(decision -> decision.owner().equals(owner));
        this.blockEntityTypeDecisions.values().removeIf(decision -> decision.owner().equals(owner));
        this.renderTypeDecisions.values().removeIf(decision -> decision.owner().equals(owner));
        //#if MC >= 26.3
        //$$ this.terrainLayerDecisions.values().removeIf(decision -> decision.owner().equals(owner));
        //#endif
        removeFilterOf(owner);
    }

    @Override
    public boolean castsShadow(Entity entity, boolean packDefault) {
        for (int i = 0; i < this.filtersNewestFirst.size(); i++) {
            EntityDecision decision = decide(this.filtersNewestFirst.get(i), entity);
            if (decision != EntityDecision.FOLLOW_TYPE) {
                return decision == EntityDecision.CAST;
            }
        }
        Decision typeDecision = this.entityTypeDecisions.get(entity.getType());
        return typeDecision != null ? typeDecision.castsShadow() : packDefault;
    }

    @Override
    public boolean castsShadow(BlockEntity blockEntity, boolean packDefault) {
        Decision typeDecision = this.blockEntityTypeDecisions.get(blockEntity.getType());
        return typeDecision != null ? typeDecision.castsShadow() : packDefault;
    }

    @Override
    public boolean castsShadow(RenderType renderType) {
        Decision decision = this.renderTypeDecisions.get(renderType);
        return decision == null || decision.castsShadow();
    }

    //#if MC >= 26.3
    //$$ @Override
    //$$ public boolean castsShadow(ChunkSectionLayer layer) {
        //$$ Decision decision = this.terrainLayerDecisions.get(layer);
        //$$ return decision == null || decision.castsShadow();
    //$$ }
    //#endif

    @Override
    public boolean hasForcedCasters() {
        return !this.filtersNewestFirst.isEmpty() || containsCastingDecision(this.entityTypeDecisions) || containsCastingDecision(this.blockEntityTypeDecisions);
    }

    public boolean hasForcedEntityCasters() {
        return !this.filtersNewestFirst.isEmpty() || containsCastingDecision(this.entityTypeDecisions);
    }

    public boolean hasForcedBlockEntityCasters() {
        return containsCastingDecision(this.blockEntityTypeDecisions);
    }

    private EntityDecision decide(OwnedFilter ownedFilter, Entity entity) {
        try {
            EntityDecision decision = ownedFilter.filter().decide(entity);
            return decision == null ? EntityDecision.FOLLOW_TYPE : decision;
        } catch (RuntimeException exception) {
            Avel.LOGGER.error("Shadow filter of {} failed and was removed", ownedFilter.owner(), exception);
            this.filtersNewestFirst.remove(ownedFilter);
            return EntityDecision.FOLLOW_TYPE;
        }
    }

    private void removeFilterOf(String owner) {
        this.filtersNewestFirst.removeIf(ownedFilter -> ownedFilter.owner().equals(owner));
    }

    private static boolean containsCastingDecision(Map<?, Decision> decisions) {
        for (Decision decision : decisions.values()) {
            if (decision.castsShadow()) {
                return true;
            }
        }
        return false;
    }

    private record Decision(String owner, boolean castsShadow) {
        Decision {
            Objects.requireNonNull(owner, "owner");
        }
    }

    private record OwnedFilter(String owner, EntityFilter filter) {
    }
}

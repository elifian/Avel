package dev.elifian.chaoslumen.common.runtime.material.id;

import dev.elifian.chaoslumen.common.runtime.material.LumenMaterialRegistryImpl;
import net.minecraft.resources.ResourceLocation;

import static dev.elifian.chaoslumen.common.runtime.material.LumenMaterialRegistryImpl.UNASSIGNED;

record LumenPackOnlyMaterialIds(int currentPlayer, int convertingVillager, int entityShadow, int entityFlame,
        int nameTag, int endCrystalBeam, int playerCape, int elytraWithCape) {
    static final LumenPackOnlyMaterialIds UNRESOLVED = new LumenPackOnlyMaterialIds(UNASSIGNED, UNASSIGNED,
            UNASSIGNED, UNASSIGNED, UNASSIGNED, UNASSIGNED, UNASSIGNED, UNASSIGNED);

    private static final ResourceLocation CURRENT_PLAYER = ResourceLocation.tryParse("minecraft:current_player");
    private static final ResourceLocation CONVERTING_VILLAGER =
            ResourceLocation.tryParse("minecraft:zombie_villager_converting");
    private static final ResourceLocation ENTITY_SHADOW = ResourceLocation.tryParse("minecraft:entity_shadow");
    private static final ResourceLocation ENTITY_FLAME = ResourceLocation.tryParse("minecraft:entity_flame");
    private static final ResourceLocation NAME_TAG = ResourceLocation.tryParse("minecraft:name_tag");
    private static final ResourceLocation END_CRYSTAL_BEAM = ResourceLocation.tryParse("minecraft:end_crystal_beam");
    private static final ResourceLocation PLAYER_CAPE = ResourceLocation.tryParse("minecraft:player_cape");
    private static final ResourceLocation ELYTRA_WITH_CAPE = ResourceLocation.tryParse("minecraft:elytra_with_cape");

    static LumenPackOnlyMaterialIds resolve(LumenMaterialRegistryImpl materials) {
        return new LumenPackOnlyMaterialIds(
                materials.specialEntityId(CURRENT_PLAYER),
                materials.specialEntityId(CONVERTING_VILLAGER),
                materials.specialEntityId(ENTITY_SHADOW),
                materials.specialEntityId(ENTITY_FLAME),
                materials.specialEntityId(NAME_TAG),
                materials.specialEntityId(END_CRYSTAL_BEAM),
                materials.specialItemId(PLAYER_CAPE),
                materials.specialItemId(ELYTRA_WITH_CAPE));
    }

    static boolean isAssigned(int packId) {
        return packId != UNASSIGNED;
    }
}

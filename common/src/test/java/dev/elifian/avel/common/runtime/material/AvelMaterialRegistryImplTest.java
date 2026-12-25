package dev.elifian.avel.common.runtime.material;

import dev.elifian.avel.common.pack.material.AvelMaterials;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
//#if MC >= 26.3
//$$ import net.minecraft.tags.TagLoader;
//$$ import net.minecraft.world.entity.EntityTypes;
//$$ import net.minecraft.world.item.DyeColor;
//#endif

final class AvelMaterialRegistryImplTest {
    @BeforeAll
    static void bootstrapWithTestTags() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        bindTagsReferencedByTestPacks();
    }

    @Test
    void stateFilters() {
        AvelMaterialRegistryImpl registry = registry(
                "10 grass_block:snowy=true",
                "11 minecraft:grass_block minecraft:stone",
                "12 grass_block:snowy=false");
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();

        assertEquals(10, registry.blockStateId(grass.setValue(BlockStateProperties.SNOWY, true)));
        assertEquals(11, registry.blockStateId(grass.setValue(BlockStateProperties.SNOWY, false)));
        assertEquals(11, registry.blockId(Blocks.STONE));
        assertEquals(-1, registry.blockId(Blocks.DIRT));
    }

    @Test
    void commaAlternatives() {
        AvelMaterialRegistryImpl registry = registry("20 minecraft:oak_log:axis=x,z");
        BlockState log = Blocks.OAK_LOG.defaultBlockState();

        assertEquals(20, registry.blockStateId(log.setValue(BlockStateProperties.AXIS, Direction.Axis.X)));
        assertEquals(20, registry.blockStateId(log.setValue(BlockStateProperties.AXIS, Direction.Axis.Z)));
        assertEquals(-1, registry.blockStateId(log.setValue(BlockStateProperties.AXIS, Direction.Axis.Y)));
    }

    @Test
    void tagMembers() {
        AvelMaterialRegistryImpl registry = registry(
                "30 %minecraft:leaves:persistent=true",
                "31 %leaves",
                "32 birch_leaves");
        BlockState oak = Blocks.OAK_LEAVES.defaultBlockState();

        assertEquals(30, registry.blockStateId(oak.setValue(LeavesBlock.PERSISTENT, true)));
        assertEquals(31, registry.blockStateId(oak.setValue(LeavesBlock.PERSISTENT, false)));
        assertEquals(32, registry.blockStateId(Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true)));
        assertEquals(-1, registry.blockId(Blocks.SPRUCE_LEAVES));
    }

    @Test
    void badTokensSkipped() {
        AvelMaterialRegistryImpl registry = registry("40 1 35:2 minecraft:no_such_block stone:no_such_property=1 dirt");

//#if MC >= 26.3
        //$$ assertEquals(-1, registry.blockId(Blocks.WOOL.pick(DyeColor.WHITE)));
//#else
        assertEquals(-1, registry.blockId(Blocks.WHITE_WOOL));
//#endif
        assertEquals(40, registry.blockId(Blocks.STONE));
        assertEquals(40, registry.blockId(Blocks.DIRT));
    }

    @Test
    void modOverrides() {
        AvelMaterialRegistryImpl registry = registry("50 oak_log:axis=x", "51 oak_log");
        BlockState acaciaX = Blocks.ACACIA_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
        BlockState oakY = Blocks.OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y);

        registry.treatBlockLike(Blocks.ACACIA_LOG, Blocks.OAK_LOG);
        assertEquals(50, registry.blockStateId(acaciaX));
        assertEquals(51, registry.blockId(Blocks.ACACIA_LOG));

        registry.assignBlockId(Blocks.OAK_LOG, 60);
        assertEquals(60, registry.blockStateId(oakY));
        assertEquals(60, registry.blockStateId(acaciaX));

        registry.assignBlockStateId(oakY, 61);
        assertEquals(61, registry.blockStateId(oakY));
        assertEquals(60, registry.blockStateId(acaciaX));

        registry.assignBlockId(Blocks.ACACIA_LOG, 62);
        assertEquals(62, registry.blockStateId(acaciaX));
    }

    @Test
    void itemIds() {
        Map<Integer, List<String>> items = new TreeMap<>(Map.of(
                70, List.of("%swords"),
                71, List.of("minecraft:diamond_sword", "torch"),
                72, List.of("torch")));
        AvelMaterialRegistryImpl registry = new AvelMaterialRegistryImpl();
        registry.install(new AvelMaterials(Map.of(), items, Map.of(), Map.of()));

        assertEquals(70, registry.itemId(Items.IRON_SWORD));
        assertEquals(71, registry.itemId(Items.DIAMOND_SWORD));
        assertEquals(71, registry.itemId(Items.TORCH));
        assertEquals(-1, registry.itemId(Items.STONE_SWORD));

        registry.treatItemLike(Items.STONE_SWORD, Items.DIAMOND_SWORD);
        assertEquals(71, registry.itemId(Items.STONE_SWORD));
    }

    @Test
    void entityIds() {
        Map<Integer, List<String>> entities = Map.of(80, List.of("minecraft:zombie", "minecraft:current_player"));
        AvelMaterialRegistryImpl registry = new AvelMaterialRegistryImpl();
        registry.install(new AvelMaterials(Map.of(), Map.of(), entities, Map.of()));

        assertEquals(80, registry.entityId(zombie()));
        assertEquals(-1, registry.entityId(skeleton()));
        assertEquals(80, registry.specialEntityId(location("minecraft:current_player")));
        assertEquals(-1, registry.specialEntityId(location("minecraft:entity_flame")));

        registry.assignEntityId(skeleton(), 81);
        assertEquals(81, registry.entityId(skeleton()));
    }

    @Test
    void installReplacesIds() {
        AvelMaterialRegistryImpl registry = registry("90 stone");
        int installed = registry.changeCount();
        assertEquals(90, registry.blockId(Blocks.STONE));

        registry.install(materials("91 stone"));
        assertEquals(installed + 1, registry.changeCount());
        assertEquals(91, registry.blockId(Blocks.STONE));

        registry.invalidate();
        assertEquals(installed + 1, registry.changeCount());
        assertEquals(91, registry.blockId(Blocks.STONE));

        registry.install(AvelMaterials.EMPTY);
        assertEquals(-1, registry.blockId(Blocks.STONE));
    }

    @Test
    void preparedIdsFollowLaterOverrides() {
        AvelMaterialRegistryImpl registry = registry("90 stone");
        registry.prepare(materials("91 stone dirt")).join();
        registry.assignBlockId(Blocks.DIRT, 5);

        registry.install(materials("91 stone dirt"));
        assertEquals(91, registry.blockId(Blocks.STONE));
        assertEquals(5, registry.blockId(Blocks.DIRT));
    }

    @Test
    void reinstalledMaterialsFollowOverrides() {
        AvelMaterialRegistryImpl registry = registry("90 stone");
        assertEquals(90, registry.blockId(Blocks.STONE));
        registry.install(AvelMaterials.EMPTY);
        registry.assignBlockId(Blocks.STONE, 7);

        registry.install(materials("90 stone"));
        assertEquals(7, registry.blockId(Blocks.STONE));
        registry.forgetBlock(Blocks.STONE);
        assertEquals(90, registry.blockId(Blocks.STONE));
    }

    private static AvelMaterialRegistryImpl registry(String... lines) {
        AvelMaterialRegistryImpl registry = new AvelMaterialRegistryImpl();
        registry.install(materials(lines));
        return registry;
    }

    private static AvelMaterials materials(String... lines) {
        Map<Integer, List<String>> blocks = new LinkedHashMap<>();
        for (String line : lines) {
            String[] words = line.split(" ");
            blocks.put(Integer.parseInt(words[0]), List.of(words).subList(1, words.length));
        }
        return new AvelMaterials(blocks, Map.of(), Map.of(), Map.of());
    }

    private static ResourceLocation location(String name) {
        return ResourceLocation.tryParse(name);
    }

    @SuppressWarnings("deprecation")
    private static void bindTagsReferencedByTestPacks() {
        TagKey<Block> leaves = TagKey.create(Registries.BLOCK, location("minecraft:leaves"));
        Map<TagKey<Block>, List<Holder<Block>>> blockTags = new LinkedHashMap<>();
        blockTags.put(leaves, List.of(Blocks.OAK_LEAVES.builtInRegistryHolder(), Blocks.BIRCH_LEAVES.builtInRegistryHolder()));
//#if MC >= 26.3
        //$$ BuiltInRegistries.BLOCK.prepareTagReload(new TagLoader.LoadResult<>(Registries.BLOCK, blockTags)).apply();
//#else
        BuiltInRegistries.BLOCK.bindTags(blockTags);
//#endif
        TagKey<Item> swords = TagKey.create(Registries.ITEM, location("minecraft:swords"));
        Map<TagKey<Item>, List<Holder<Item>>> itemTags = new LinkedHashMap<>();
        itemTags.put(swords, List.of(Items.IRON_SWORD.builtInRegistryHolder(), Items.DIAMOND_SWORD.builtInRegistryHolder()));
//#if MC >= 26.3
        //$$ BuiltInRegistries.ITEM.prepareTagReload(new TagLoader.LoadResult<>(Registries.ITEM, itemTags)).apply();
//#else
        BuiltInRegistries.ITEM.bindTags(itemTags);
//#endif
    }

//#if MC >= 26.3
    //$$ private static EntityType<?> zombie() {
        //$$ return EntityTypes.ZOMBIE;
    //$$ }
//$$
    //$$ private static EntityType<?> skeleton() {
        //$$ return EntityTypes.SKELETON;
    //$$ }
//#else
    private static EntityType<?> zombie() {
        return EntityType.ZOMBIE;
    }

    private static EntityType<?> skeleton() {
        return EntityType.SKELETON;
    }
//#endif
}

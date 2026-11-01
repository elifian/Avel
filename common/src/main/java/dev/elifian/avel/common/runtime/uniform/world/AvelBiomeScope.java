package dev.elifian.avel.common.runtime.uniform.world;

import dev.elifian.avel.common.mixin.scene.client.BiomeAccessor;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

public final class AvelBiomeScope {
    private static final String BIOME_CONSTANT_PREFIX = "BIOME_";
    private static final String CATEGORY_CONSTANT_PREFIX = "CAT_";
    private static final String VANILLA_NAMESPACE = "minecraft";
    private static final float[] PRECIPITATION_NONE = {0.0f};
    private static final float[] PRECIPITATION_RAIN = {1.0f};
    private static final float[] PRECIPITATION_SNOW = {2.0f};
    private static final float[] UNKNOWN_CONSTANT = {-1.0f};
    private static final float UNKNOWN_BIOME_ID = -1.0f;
    private static final BiomeCategory UNTAGGED_CATEGORY = BiomeCategory.PLAINS;
    private static final Map<String, float[]> CATEGORY_CONSTANTS = categoryConstants();
    private static final Map<ResourceKey<Biome>, Integer> VANILLA_IDS = new HashMap<>();

    private final float[] biomeId = {UNKNOWN_BIOME_ID};
    private final float[] categoryId = {0.0f};
    private final float[] precipitationId = {0.0f};
    private final Map<String, float[]> biomeConstants = new HashMap<>();
    private final Map<ResourceKey<Biome>, Integer> biomeIds = new HashMap<>();
    private Registry<Biome> biomeRegistry;
    private float temperature;
    private float rainfall;

    public void update(ClientLevel level, double x, double y, double z) {
        //#if MC >= 26.3
        //$$ Registry<Biome> registry = level.registryAccess().lookupOrThrow(Registries.BIOME);
        //#else
        Registry<Biome> registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        //#endif
        if (registry != this.biomeRegistry) {
            this.biomeRegistry = registry;
            this.rebuildBiomeConstants(registry);
        }
        BlockPos position = BlockPos.containing(x, y, z);
        Holder<Biome> biome = level.getBiome(position);
        this.biomeId[0] = biome.unwrapKey().map(this.biomeIds::get).orElse((int) UNKNOWN_BIOME_ID);
        this.categoryId[0] = category(biome).ordinal();
        this.temperature = biome.value().getBaseTemperature();
        this.rainfall = ((BiomeAccessor) (Object) biome.value()).avel$climateSettings().downfall();
        //#if MC >= 26.3
        //$$ this.precipitationId[0] = precipitationConstant(biome.value().getPrecipitationAt(position, level.getSeaLevel()))[0];
        //#else
        this.precipitationId[0] = precipitationConstant(biome.value().getPrecipitationAt(position))[0];
        //#endif
    }

    public void write(AvelFrameWriter frame) {
        frame.integer("biome", (int) this.biomeId[0]);
        frame.integer("biome_category", (int) this.categoryId[0]);
        frame.integer("biome_precipitation", (int) this.precipitationId[0]);
        frame.scalar("temperature", this.temperature);
        frame.scalar("rainfall", this.rainfall);
    }

    public float[] lookup(String name) {
        return switch (name) {
            case "biome" -> this.biomeId;
            case "biome_category" -> this.categoryId;
            case "biome_precipitation" -> this.precipitationId;
            case "PPT_NONE" -> PRECIPITATION_NONE;
            case "PPT_RAIN" -> PRECIPITATION_RAIN;
            case "PPT_SNOW" -> PRECIPITATION_SNOW;
            default -> this.lookupNamedConstant(name);
        };
    }

    public static void registerVanilla(ResourceKey<Biome> key) {
        VANILLA_IDS.putIfAbsent(key, VANILLA_IDS.size());
    }

    private void rebuildBiomeConstants(Registry<Biome> registry) {
        this.biomeIds.clear();
        this.biomeIds.putAll(VANILLA_IDS);
        this.biomeConstants.clear();
        for (ResourceKey<Biome> key : registry.registryKeySet()) {
            int id = this.biomeIds.computeIfAbsent(key, ignored -> this.biomeIds.size());
            this.biomeConstants.put(biomeConstantName(key.location()), new float[] {id});
        }
    }

    private static String biomeConstantName(ResourceLocation key) {
        boolean isVanilla = VANILLA_NAMESPACE.equals(key.getNamespace());
        String name = isVanilla ? key.getPath() : key.getNamespace() + "_" + key.getPath();
        return BIOME_CONSTANT_PREFIX + name.toUpperCase(Locale.ROOT).replace('/', '_');
    }

    private static BiomeCategory category(Holder<Biome> biome) {
        for (CategoryTag categoryTag : CATEGORY_TAGS_BY_PRIORITY) {
            if (biome.is(categoryTag.tag())) return categoryTag.category();
        }
        return UNTAGGED_CATEGORY;
    }

    private static float[] precipitationConstant(Biome.Precipitation precipitation) {
        return switch (precipitation) {
            case NONE -> PRECIPITATION_NONE;
            case RAIN -> PRECIPITATION_RAIN;
            case SNOW -> PRECIPITATION_SNOW;
        };
    }

    private float[] lookupNamedConstant(String name) {
        if (name.startsWith(BIOME_CONSTANT_PREFIX)) return this.biomeConstants.getOrDefault(name, UNKNOWN_CONSTANT);
        if (name.startsWith(CATEGORY_CONSTANT_PREFIX)) return CATEGORY_CONSTANTS.getOrDefault(name, UNKNOWN_CONSTANT);
        return null;
    }

    private static Map<String, float[]> categoryConstants() {
        Map<String, float[]> constants = new HashMap<>();
        for (BiomeCategory category : BiomeCategory.values()) {
            constants.put(CATEGORY_CONSTANT_PREFIX + category.name(), new float[] {category.ordinal()});
        }
        return constants;
    }

    private enum BiomeCategory {
        NONE, TAIGA, EXTREME_HILLS, JUNGLE, MESA, PLAINS, SAVANNA, ICY, THE_END, BEACH, FOREST, OCEAN, DESERT, RIVER, SWAMP, MUSHROOM, NETHER, MOUNTAIN, UNDERGROUND
    }

    private record CategoryTag(TagKey<Biome> tag, BiomeCategory category) {
    }

//#if MC >= 26.3
    //$$ private static final List<CategoryTag> CATEGORY_TAGS_BY_PRIORITY = List.of(new CategoryTag(BiomeTags.WITHOUT_WANDERING_TRADER_SPAWNS, BiomeCategory.NONE), new CategoryTag(BiomeTags.HAS_VILLAGE_SNOWY, BiomeCategory.ICY), new CategoryTag(BiomeTags.IS_HILL, BiomeCategory.EXTREME_HILLS), new CategoryTag(BiomeTags.IS_TAIGA, BiomeCategory.TAIGA), new CategoryTag(BiomeTags.IS_OCEAN, BiomeCategory.OCEAN), new CategoryTag(BiomeTags.IS_JUNGLE, BiomeCategory.JUNGLE), new CategoryTag(BiomeTags.IS_FOREST, BiomeCategory.FOREST), new CategoryTag(BiomeTags.IS_BADLANDS, BiomeCategory.MESA), new CategoryTag(BiomeTags.IS_NETHER, BiomeCategory.NETHER), new CategoryTag(BiomeTags.IS_END, BiomeCategory.THE_END), new CategoryTag(BiomeTags.IS_BEACH, BiomeCategory.BEACH), new CategoryTag(BiomeTags.HAS_DESERT_PYRAMID, BiomeCategory.DESERT), new CategoryTag(BiomeTags.IS_RIVER, BiomeCategory.RIVER), new CategoryTag(BiomeTags.HAS_RUINED_PORTAL_SWAMP, BiomeCategory.SWAMP), new CategoryTag(BiomeTags.WITHOUT_ZOMBIE_SIEGES, BiomeCategory.MUSHROOM), new CategoryTag(BiomeTags.IS_MOUNTAIN, BiomeCategory.MOUNTAIN));
//#else
    private static final List<CategoryTag> CATEGORY_TAGS_BY_PRIORITY = List.of(new CategoryTag(BiomeTags.WITHOUT_WANDERING_TRADER_SPAWNS, BiomeCategory.NONE), new CategoryTag(BiomeTags.HAS_VILLAGE_SNOWY, BiomeCategory.ICY), new CategoryTag(BiomeTags.IS_HILL, BiomeCategory.EXTREME_HILLS), new CategoryTag(BiomeTags.IS_TAIGA, BiomeCategory.TAIGA), new CategoryTag(BiomeTags.IS_OCEAN, BiomeCategory.OCEAN), new CategoryTag(BiomeTags.IS_JUNGLE, BiomeCategory.JUNGLE), new CategoryTag(BiomeTags.IS_FOREST, BiomeCategory.FOREST), new CategoryTag(BiomeTags.IS_BADLANDS, BiomeCategory.MESA), new CategoryTag(BiomeTags.IS_NETHER, BiomeCategory.NETHER), new CategoryTag(BiomeTags.IS_END, BiomeCategory.THE_END), new CategoryTag(BiomeTags.IS_BEACH, BiomeCategory.BEACH), new CategoryTag(BiomeTags.HAS_DESERT_PYRAMID, BiomeCategory.DESERT), new CategoryTag(BiomeTags.IS_RIVER, BiomeCategory.RIVER), new CategoryTag(BiomeTags.HAS_CLOSER_WATER_FOG, BiomeCategory.SWAMP), new CategoryTag(BiomeTags.PLAYS_UNDERWATER_MUSIC, BiomeCategory.UNDERGROUND), new CategoryTag(BiomeTags.WITHOUT_ZOMBIE_SIEGES, BiomeCategory.MUSHROOM), new CategoryTag(BiomeTags.IS_MOUNTAIN, BiomeCategory.MOUNTAIN));
//#endif
}

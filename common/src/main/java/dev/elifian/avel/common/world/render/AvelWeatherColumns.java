package dev.elifian.avel.common.world.render;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
//#if MC < 26.3
import net.minecraft.core.Holder;
//#endif

public final class AvelWeatherColumns {
    private static final int AREA_BITS = 5;
    private static final int AREA_SIZE = 1 << AREA_BITS;
    private static final int AREA_MASK = AREA_SIZE - 1;
    private static final int AREA_REACH_BLOCKS = AREA_SIZE / 2;
    private static final int UNKNOWN_Y = Integer.MIN_VALUE;
    private static final Column[] COLUMNS = createColumns();

    private static Level level;
    private static long levelTicks;
    private static int generation;
    private static int areaCenterX;
    private static int areaCenterZ;

    private AvelWeatherColumns() {
    }

    public static void beginFrame(Level currentLevel, long currentLevelTicks, double cameraX, double cameraZ) {
        if (currentLevel != level || currentLevelTicks != levelTicks) {
            level = currentLevel;
            levelTicks = currentLevelTicks;
            forgetAll();
        }
        areaCenterX = (int) Math.floor(cameraX);
        areaCenterZ = (int) Math.floor(cameraZ);
    }

    public static void forgetLevel() {
        level = null;
    }

    public static void onBlockChanged(BlockPos position) {
        forgetIfInsideArea(position.getX(), position.getZ(), position.getX(), position.getZ());
    }

    public static void onSectionOrNeighborsChanged(int sectionX, int sectionZ) {
        int minBlockX = SectionPos.sectionToBlockCoord(sectionX - 1);
        int minBlockZ = SectionPos.sectionToBlockCoord(sectionZ - 1);
        int maxBlockX = SectionPos.sectionToBlockCoord(sectionX + 2) - 1;
        int maxBlockZ = SectionPos.sectionToBlockCoord(sectionZ + 2) - 1;
        forgetIfInsideArea(minBlockX, minBlockZ, maxBlockX, maxBlockZ);
    }

    public static boolean hasMotionBlockingHeight(int x, int z) {
        return column(x, z).hasMotionBlockingHeight;
    }

    public static int motionBlockingHeight(int x, int z) {
        return column(x, z).motionBlockingHeight;
    }

    public static int rememberMotionBlockingHeight(int x, int z, int height) {
        Column column = column(x, z);
        column.hasMotionBlockingHeight = true;
        column.motionBlockingHeight = height;
        return height;
    }

    public static boolean hasLightColor(BlockPos position) {
        return column(position.getX(), position.getZ()).lightY == position.getY();
    }

    public static int lightColor(BlockPos position) {
        return column(position.getX(), position.getZ()).lightColor;
    }

    public static int rememberLightColor(BlockPos position, int lightColor) {
        Column column = column(position.getX(), position.getZ());
        column.lightY = position.getY();
        column.lightColor = lightColor;
        return lightColor;
    }

    private static void forgetIfInsideArea(int minBlockX, int minBlockZ, int maxBlockX, int maxBlockZ) {
        boolean overlapsX = maxBlockX >= areaCenterX - AREA_REACH_BLOCKS && minBlockX <= areaCenterX + AREA_REACH_BLOCKS;
        boolean overlapsZ = maxBlockZ >= areaCenterZ - AREA_REACH_BLOCKS && minBlockZ <= areaCenterZ + AREA_REACH_BLOCKS;
        if (overlapsX && overlapsZ) forgetAll();
    }

    private static void forgetAll() {
        generation++;
    }

    private static Column column(int x, int z) {
        Column column = COLUMNS[(x & AREA_MASK) | (z & AREA_MASK) << AREA_BITS];
        if (column.generation != generation || column.x != x || column.z != z) column.reset(x, z, generation);
        return column;
    }

    private static Column[] createColumns() {
        Column[] columns = new Column[AREA_SIZE * AREA_SIZE];
        for (int i = 0; i < columns.length; i++) columns[i] = new Column();
        return columns;
    }

    private static final class Column {
        private int x;
        private int z;
        private int generation = -1;
        private boolean hasMotionBlockingHeight;
        private int motionBlockingHeight;
        private int precipitationY;
        private Biome.Precipitation precipitation;
        private int lightY;
        private int lightColor;

        private void reset(int columnX, int columnZ, int currentGeneration) {
            this.x = columnX;
            this.z = columnZ;
            this.generation = currentGeneration;
            //#if MC < 26.3
            this.forgetBiome();
            //#endif
            this.hasMotionBlockingHeight = false;
            this.precipitationY = UNKNOWN_Y;
            //#if MC < 26.3
            this.precipitationBiome = null;
            //#endif
            this.precipitation = null;
            this.lightY = UNKNOWN_Y;
        }

        //#if MC < 26.3
        private int biomeY;
        private Holder<Biome> biome;

        private Biome precipitationBiome;
        //#endif

//#if MC < 26.3
        private void forgetBiome() {
            this.biomeY = UNKNOWN_Y;
            this.biome = null;
        }
//#endif
    }

    //#if MC < 26.3
    public static Holder<Biome> cachedBiome(BlockPos position) {
        Column column = column(position.getX(), position.getZ());
        return column.biomeY == position.getY() ? column.biome : null;
    }

    public static Holder<Biome> rememberBiome(BlockPos position, Holder<Biome> biome) {
        Column column = column(position.getX(), position.getZ());
        column.biomeY = position.getY();
        column.biome = biome;
        return biome;
    }
    //#endif

    //#if MC >= 26.3
    //$$ public static Biome.Precipitation cachedPrecipitation(BlockPos position) {
        //$$ Column column = column(position.getX(), position.getZ());
        //$$ return column.precipitationY == position.getY() ? column.precipitation : null;
    //$$ }
//$$
    //$$ public static Biome.Precipitation rememberPrecipitation(BlockPos position, Biome.Precipitation precipitation) {
        //$$ Column column = column(position.getX(), position.getZ());
        //$$ column.precipitationY = position.getY();
        //$$ column.precipitation = precipitation;
        //$$ return precipitation;
    //$$ }
    //#else
    public static Biome.Precipitation cachedPrecipitation(Biome biome, BlockPos position) {
        Column column = column(position.getX(), position.getZ());
        boolean isSameQuery = column.precipitationY == position.getY() && column.precipitationBiome == biome;
        return isSameQuery ? column.precipitation : null;
    }

    public static Biome.Precipitation rememberPrecipitation(Biome biome, BlockPos position, Biome.Precipitation precipitation) {
        Column column = column(position.getX(), position.getZ());
        column.precipitationY = position.getY();
        column.precipitationBiome = biome;
        column.precipitation = precipitation;
        return precipitation;
    }
    //#endif
}

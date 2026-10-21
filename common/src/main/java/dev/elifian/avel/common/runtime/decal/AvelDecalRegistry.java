package dev.elifian.avel.common.runtime.decal;

import dev.elifian.avel.common.api.decal.AvelDecal;
import dev.elifian.avel.common.api.decal.AvelDecalHandle;
import dev.elifian.avel.common.api.decal.AvelDecalTexture;
import dev.elifian.avel.common.api.decal.AvelDecals;
import dev.elifian.avel.common.api.shader.AvelInjectionProvider;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//#endif
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
//#if MC >= 26.3
//$$ import net.minecraft.data.AtlasIds;
//#endif
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class AvelDecalRegistry implements AvelDecals {
    private static final int CHANNEL_MASK = 0xFF;
    private static final float CHANNEL_SCALE = 255.0f;
    private static final int ALPHA_SHIFT = 24;
    private static final int RED_SHIFT = 16;
    private static final int GREEN_SHIFT = 8;
    private static final float ATLAS_SOURCE = 0.0f;
    private static final float IMAGE_SOURCE = 1.0f;
    private static final float MISSING_SOURCE = 2.0f;

    private final Consumer<AvelInjectionProvider> injectionRegistrar;
    private final LongSupplier clockMillis;
    private final ArrayDeque<LiveDecal> decals = new ArrayDeque<>();
    private final AvelDecalGrid grid = new AvelDecalGrid();
    private final AvelDecalGpuBuffer gpuBuffer = new AvelDecalGpuBuffer();
    private final AvelDecalImages images = new AvelDecalImages();
    private final Vector3f gridOriginFromCamera = new Vector3f();
    private AvelDecalInjection injection;
    private boolean hasChanged;
    private int gridOriginCellX = Integer.MIN_VALUE;
    private int gridOriginCellY;
    private int gridOriginCellZ;
    private TextureAtlasSprite builtWithMissingSprite;

    public AvelDecalRegistry(Consumer<AvelInjectionProvider> injectionRegistrar, LongSupplier clockMillis) {
        this.injectionRegistrar = injectionRegistrar;
        this.clockMillis = clockMillis;
    }

    @Override
    public AvelDecalHandle add(String owner, AvelDecal decal) {
        Objects.requireNonNull(owner, "owner");
        LiveDecal live = new LiveDecal(owner, Objects.requireNonNull(decal, "decal"), this.clockMillis.getAsLong());
        if (this.decals.size() >= MAX_DECALS) {
            this.decals.pollFirst().isRemoved = true;
        }
        this.decals.addLast(live);
        this.hasChanged = true;
        registerInjectionOnFirstUse();
        return live;
    }

    @Override
    public void clear(String owner) {
        long nowMillis = this.clockMillis.getAsLong();
        for (LiveDecal live : this.decals) {
            if (live.owner.equals(owner)) {
                live.startFadeOut(nowMillis);
            }
        }
        this.hasChanged = true;
    }

    @Override
    public int count() {
        return this.decals.size();
    }

    int visibleDecalCount() {
        return this.grid.decalCount();
    }

    //#if MC >= 26.3
    //$$ ChaosGpuTexture dataTexture() {
        //$$ return this.gpuBuffer.gpuTexture();
    //$$ }
//$$
    //$$ ChaosGpuTexture imageTexture() {
        //$$ return this.images.gpuTexture();
    //$$ }
    //#else
    int dataTextureId() {
        return this.gpuBuffer.textureId();
    }

    int imageTextureId() {
        return this.images.textureId();
    }
    //#endif

    Vector3f gridOriginFromCamera() {
        return this.gridOriginFromCamera;
    }

    void refreshForFrame() {
        long nowMillis = this.clockMillis.getAsLong();
        boolean hasFadingDecals = removeExpired(nowMillis);
        //#if MC >= 26.3
        //$$ Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        //#else
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        //#endif
        boolean hasGridMoved = moveGridTo(camera);
        TextureAtlasSprite missingSprite = blockAtlas().getSprite(MissingTextureAtlasSprite.getLocation());
        boolean hasAtlasReloaded = missingSprite != this.builtWithMissingSprite;
        if (hasAtlasReloaded) this.images.clear();
        if (this.hasChanged || hasFadingDecals || hasGridMoved || hasAtlasReloaded) {
            rebuild(nowMillis, camera);
            this.images.uploadChanges();
            this.builtWithMissingSprite = missingSprite;
            this.hasChanged = false;
        }
    }

    private void registerInjectionOnFirstUse() {
        if (this.injection == null) {
            this.injection = new AvelDecalInjection(this);
            this.injectionRegistrar.accept(this.injection);
        }
    }

    private boolean removeExpired(long nowMillis) {
        boolean hasFadingDecals = false;
        Iterator<LiveDecal> iterator = this.decals.iterator();
        while (iterator.hasNext()) {
            LiveDecal live = iterator.next();
            float weight = live.weight(nowMillis);
            if (weight <= 0.0f && live.hasStartedFading(nowMillis)) {
                live.isRemoved = true;
                iterator.remove();
                this.hasChanged = true;
            } else if (weight < 1.0f) {
                hasFadingDecals = true;
            }
        }
        return hasFadingDecals;
    }

    private boolean moveGridTo(Vec3 camera) {
        int cellX = Mth.floor(camera.x / AvelDecalGrid.CELL_SIZE) - AvelDecalGrid.GRID_WIDTH / 2;
        int cellY = Mth.floor(camera.y / AvelDecalGrid.CELL_SIZE) - AvelDecalGrid.GRID_HEIGHT / 2;
        int cellZ = Mth.floor(camera.z / AvelDecalGrid.CELL_SIZE) - AvelDecalGrid.GRID_WIDTH / 2;
        this.gridOriginFromCamera.set((float) (cellX * (double) AvelDecalGrid.CELL_SIZE - camera.x),
                (float) (cellY * (double) AvelDecalGrid.CELL_SIZE - camera.y),
                (float) (cellZ * (double) AvelDecalGrid.CELL_SIZE - camera.z));
        boolean hasMoved = cellX != this.gridOriginCellX || cellY != this.gridOriginCellY || cellZ != this.gridOriginCellZ;
        this.gridOriginCellX = cellX;
        this.gridOriginCellY = cellY;
        this.gridOriginCellZ = cellZ;
        return hasMoved;
    }

    private void rebuild(long nowMillis, Vec3 camera) {
        TextureAtlas atlas = blockAtlas();
        List<AvelDecalGrid.GridDecal> placed = new ArrayList<>();
        for (LiveDecal live : this.decals) {
            AvelDecalGrid.GridDecal gridDecal = toGridDecal(live, atlas, live.weight(nowMillis));
            if (gridDecal.opacity() > 0.0f && gridDecal.overlapsGrid()) {
                placed.add(gridDecal);
            }
        }
        if (placed.size() > MAX_VISIBLE_DECALS) {
            placed.sort(Comparator.comparingDouble(gridDecal -> distanceSquaredToCamera(gridDecal, camera)));
        }
        this.grid.build(placed);
        this.gpuBuffer.upload(this.grid);
    }

    private double distanceSquaredToCamera(AvelDecalGrid.GridDecal gridDecal, Vec3 camera) {
        double gridOriginX = this.gridOriginCellX * (double) AvelDecalGrid.CELL_SIZE;
        double gridOriginY = this.gridOriginCellY * (double) AvelDecalGrid.CELL_SIZE;
        double gridOriginZ = this.gridOriginCellZ * (double) AvelDecalGrid.CELL_SIZE;
        return camera.distanceToSqr(gridOriginX + gridDecal.centerX(), gridOriginY + gridDecal.centerY(), gridOriginZ + gridDecal.centerZ());
    }

    private AvelDecalGrid.GridDecal toGridDecal(LiveDecal live, TextureAtlas atlas, float weight) {
        AvelDecal decal = live.decal;
        Vector3f right = decal.right();
        float minU;
        float minV;
        float maxU;
        float maxV;
        float textureSource;
        if (decal.texture() instanceof AvelDecalTexture.Image image) {
            AvelDecalImages.Placement placement = this.images.placement(image.texture());
            minU = placement.u() + image.minU() * placement.width();
            minV = placement.v() + image.minV() * placement.height();
            maxU = placement.u() + image.maxU() * placement.width();
            maxV = placement.v() + image.maxV() * placement.height();
            textureSource = placement.isMissing() ? MISSING_SOURCE : IMAGE_SOURCE;
        } else {
            TextureAtlasSprite sprite = atlas.getSprite(((AvelDecalTexture.Sprite) decal.texture()).sprite());
            minU = sprite.getU0();
            minV = sprite.getV0();
            maxU = sprite.getU1();
            maxV = sprite.getV1();
            textureSource = ATLAS_SOURCE;
        }
        int argb = decal.argb();
        return new AvelDecalGrid.GridDecal(
                (float) (decal.center().x - this.gridOriginCellX * (double) AvelDecalGrid.CELL_SIZE),
                (float) (decal.center().y - this.gridOriginCellY * (double) AvelDecalGrid.CELL_SIZE),
                (float) (decal.center().z - this.gridOriginCellZ * (double) AvelDecalGrid.CELL_SIZE),
                right.x, right.y, right.z, decal.up().x(), decal.up().y(), decal.up().z(),
                decal.normal().x(), decal.normal().y(), decal.normal().z(),
                decal.width() / 2.0f, decal.height() / 2.0f, decal.depth() / 2.0f,
                minU, minV, maxU, maxV,
                channel(argb, RED_SHIFT), channel(argb, GREEN_SHIFT), channel(argb, 0),
                channel(argb, ALPHA_SHIFT) * weight, Mth.clamp(decal.emission(), 0.0f, 1.0f), textureSource);
    }

    private static float channel(int argb, int shift) {
        return (argb >>> shift & CHANNEL_MASK) / CHANNEL_SCALE;
    }

    private static TextureAtlas blockAtlas() {
        //#if MC >= 26.3
        //$$ return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
        //#else
        return Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        //#endif
    }

    private final class LiveDecal implements AvelDecalHandle {
        private static final long NOT_FADING = Long.MAX_VALUE;

        private final String owner;
        private final AvelDecal decal;
        private long fadeStartMillis;
        private boolean isRemoved;

        private LiveDecal(String owner, AvelDecal decal, long addedMillis) {
            this.owner = owner;
            this.decal = decal;
            this.fadeStartMillis = decal.durationMillis() < 0L ? NOT_FADING : addedMillis + decal.durationMillis();
        }

        @Override
        public AvelDecal decal() {
            return this.decal;
        }

        @Override
        public boolean isAlive() {
            return !this.isRemoved;
        }

        @Override
        public void remove() {
            startFadeOut(AvelDecalRegistry.this.clockMillis.getAsLong());
            AvelDecalRegistry.this.hasChanged = true;
        }

        private void startFadeOut(long nowMillis) {
            this.fadeStartMillis = Math.min(this.fadeStartMillis, nowMillis);
        }

        private boolean hasStartedFading(long nowMillis) {
            return nowMillis >= this.fadeStartMillis;
        }

        private float weight(long nowMillis) {
            if (!hasStartedFading(nowMillis)) {
                return 1.0f;
            }
            long fadeOutMillis = this.decal.fadeOutMillis();
            if (fadeOutMillis <= 0L) {
                return 0.0f;
            }
            return Mth.clamp(1.0f - (float) (nowMillis - this.fadeStartMillis) / fadeOutMillis, 0.0f, 1.0f);
        }
    }
}

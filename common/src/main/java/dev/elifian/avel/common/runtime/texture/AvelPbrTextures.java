package dev.elifian.avel.common.runtime.texture;

import com.mojang.blaze3d.platform.NativeImage;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.textures.GpuTextureView;
//#endif
//#if MC < 26.3
import dev.elifian.avel.common.mixin.render.client.texture.AbstractTextureAccessor;
//#endif
import dev.elifian.avel.common.mixin.render.client.texture.TextureAtlasAccessor;
import dev.elifian.avel.common.mixin.render.client.texture.TextureManagerAccessor;
import dev.elifian.chaoslib.common.api.tick.ChaosTicks;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
//#if MC < 26.3
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
//#endif
//#if MC >= 26.3
//$$ import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
//#endif
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.system.MemoryUtil;

public final class AvelPbrTextures implements AutoCloseable {
    private static final int FLAT_NORMAL_ABGR = 0xFFFF7F7F;
    private static final int NO_SPECULAR_ABGR = 0;
    private static final String NORMALS_SUFFIX = "_n";
    private static final String SPECULAR_SUFFIX = "_s";
    private static final String SPRITE_TEXTURE_DIRECTORY = "textures/";
    private static final String PNG_EXTENSION = ".png";
    private static final String LABEL_PREFIX = "avel ";
    //#if MC < 26.3
    private static final int NO_TEXTURE_ID = 0;
    //#endif
    private static final int NO_LEVEL_TICK = 0;
    private static final long NOT_AN_ATLAS = 0L;
    private static final long STILL_POSITION = 0L;
    private static final int STILL_FRAME = 0;
    private static final int SINGLE_MIP_LEVEL = 1;
    private static final int MIN_FRAME_HEIGHT = 1;
    private static final int BYTES_PER_PIXEL = 4;
    private static final PbrEntry NO_ENTRY = PbrEntry.forStandalone(null, null);

    private final ChaosGpuExecutor executor;
    private final ChaosGpuTexture defaultNormals;
    private final ChaosGpuTexture defaultSpecular;
    //#if MC >= 26.3
    //$$ private final Reference2ObjectOpenHashMap<ChaosGpuTexture, PbrEntry> entriesByAlbedo = new Reference2ObjectOpenHashMap<>();
    //#else
    private final Int2ObjectOpenHashMap<PbrEntry> entriesByAlbedo = new Int2ObjectOpenHashMap<>();
    //#endif
    private Object lastBlockAtlasContents;

    public AvelPbrTextures(ChaosGpuExecutor executor, ChaosGpuTexture defaultNormals, ChaosGpuTexture defaultSpecular) {
        this.executor = executor;
        this.defaultNormals = defaultNormals;
        this.defaultSpecular = defaultSpecular;
    }

    public void beginFrame() {
        forgetEntriesAfterResourceReload(Minecraft.getInstance());
    }

    //#if MC >= 26.3
    //$$ public ChaosGpuTexture normals(ChaosGpuTexture albedo) {
    //#else
    public ChaosGpuTexture normals(int albedo) {
    //#endif
        PbrEntry entry = builtEntry(albedo);
        return entry.normals != null ? entry.normals : this.defaultNormals;
    }

    //#if MC >= 26.3
    //$$ public ChaosGpuTexture specular(ChaosGpuTexture albedo) {
    //#else
    public ChaosGpuTexture specular(int albedo) {
    //#endif
        PbrEntry entry = builtEntry(albedo);
        return entry.specular != null ? entry.specular : this.defaultSpecular;
    }

    //#if MC >= 26.3
    //$$ public long atlasSize(ChaosGpuTexture albedo) {
    //#else
    public long atlasSize(int albedo) {
    //#endif
        PbrEntry entry = entryFor(albedo);
        return entry.isAtlas ? packAtlasSize(entry.width, entry.height) : NOT_AN_ATLAS;
    }

    @Override
    public void close() {
        for (PbrEntry entry : this.entriesByAlbedo.values()) entry.closeTextures();
        this.entriesByAlbedo.clear();
    }

    private static long packAtlasSize(int width, int height) {
        return (long) width << Integer.SIZE | height;
    }

    //#if MC >= 26.3
    //$$ private PbrEntry builtEntry(ChaosGpuTexture albedo) {
    //#else
    private PbrEntry builtEntry(int albedo) {
    //#endif
        PbrEntry entry = entryFor(albedo);
        if (!entry.hasBuiltCompanions && entry != NO_ENTRY) {
            entry.hasBuiltCompanions = true;
            buildCompanions(entry);
        }
        if (entry.animatedCompanions.length > 0) advanceAnimatedCompanions(entry);
        return entry;
    }

    //#if MC >= 26.3
    //$$ private PbrEntry entryFor(ChaosGpuTexture albedo) {
    //#else
    private PbrEntry entryFor(int albedo) {
    //#endif
        PbrEntry entry = this.entriesByAlbedo.get(albedo);
        if (entry == null) {
            entry = findAlbedoTexture(Minecraft.getInstance(), albedo);
            this.entriesByAlbedo.put(albedo, entry);
        }
        return entry;
    }

    private void forgetEntriesAfterResourceReload(Minecraft minecraft) {
        Object blockAtlasContents = blockAtlasContents(minecraft);
        if (blockAtlasContents != this.lastBlockAtlasContents) {
            close();
            this.lastBlockAtlasContents = blockAtlasContents;
        }
    }

    private static Object blockAtlasContents(Minecraft minecraft) {
        AbstractTexture blocks = minecraft.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
        if (blocks instanceof TextureAtlas atlas) return ((TextureAtlasAccessor) atlas).avel$sprites();
        return blocks;
    }

    //#if MC >= 26.3
    //$$ private PbrEntry findAlbedoTexture(Minecraft minecraft, ChaosGpuTexture albedo) {
        //$$ if (albedo == null) return NO_ENTRY;
        //$$ GpuTextureView albedoView = this.executor.hostView(albedo);
        //$$ Map<ResourceLocation, AbstractTexture> texturesByLocation = ((TextureManagerAccessor) minecraft.getTextureManager()).avel$byPath();
        //$$ for (Map.Entry<ResourceLocation, AbstractTexture> candidate : texturesByLocation.entrySet()) {
            //$$ AbstractTexture texture = candidate.getValue();
            //$$ boolean hasCompanions = texture instanceof TextureAtlas || texture instanceof SimpleTexture;
            //$$ if (hasCompanions && texture.getTextureView() == albedoView) {
                //$$ return entryForTexture(candidate.getKey(), texture);
            //$$ }
        //$$ }
        //$$ return NO_ENTRY;
    //$$ }
    //#else
    private static PbrEntry findAlbedoTexture(Minecraft minecraft, int albedo) {
        if (albedo <= NO_TEXTURE_ID) return NO_ENTRY;
        Map<ResourceLocation, AbstractTexture> texturesByLocation = ((TextureManagerAccessor) minecraft.getTextureManager()).avel$byPath();
        for (Map.Entry<ResourceLocation, AbstractTexture> candidate : texturesByLocation.entrySet()) {
            AbstractTexture texture = candidate.getValue();
            if (((AbstractTextureAccessor) texture).avel$id() == albedo) {
                return entryForTexture(candidate.getKey(), texture);
            }
        }
        return NO_ENTRY;
    }
    //#endif

    private static PbrEntry entryForTexture(ResourceLocation location, AbstractTexture texture) {
        if (texture instanceof TextureAtlas atlas) return PbrEntry.forAtlas(atlas, location);
        ResourceLocation standaloneLocation = texture instanceof SimpleTexture ? location : null;
        return PbrEntry.forStandalone(texture, standaloneLocation);
    }

    private void buildCompanions(PbrEntry entry) {
        if (entry.isAtlas) {
            buildAtlasCompanions(entry);
        } else if (entry.location != null) {
            entry.normals = loadStandaloneCompanion(entry.location, NORMALS_SUFFIX);
            entry.specular = loadStandaloneCompanion(entry.location, SPECULAR_SUFFIX);
        }
    }

    private void buildAtlasCompanions(PbrEntry entry) {
        Collection<TextureAtlasSprite> sprites = ((TextureAtlasAccessor) entry.texture).avel$sprites().values();
        List<SpriteCompanion> animated = new ArrayList<>();
        entry.normals = buildCompanionAtlas(entry, sprites, NORMALS_SUFFIX, FLAT_NORMAL_ABGR, animated);
        entry.specular = buildCompanionAtlas(entry, sprites, SPECULAR_SUFFIX, NO_SPECULAR_ABGR, animated);
        entry.animatedCompanions = animated.toArray(new SpriteCompanion[0]);
        entry.lastAnimationGeneration = AvelSpriteAnimation.animationGeneration();
        entry.lastLevelTick = levelTick();
    }

    private void advanceAnimatedCompanions(PbrEntry entry) {
        int animationGeneration = AvelSpriteAnimation.animationGeneration();
        int levelTick = levelTick();
        if (animationGeneration == entry.lastAnimationGeneration && levelTick == entry.lastLevelTick) {
            return;
        }
        entry.lastAnimationGeneration = animationGeneration;
        entry.lastLevelTick = levelTick;
        for (SpriteCompanion companion : entry.animatedCompanions) {
            uploadIfFrameChanged(companion, levelTick);
        }
    }

    private void uploadIfFrameChanged(SpriteCompanion companion, int levelTick) {
        long position = companion.animationPosition(levelTick);
        long shownFrameKey = companion.frames.shownFrameKey(position);
        if (shownFrameKey == companion.shownFrameKey) {
            return;
        }
        companion.shownFrameKey = shownFrameKey;
        uploadPixels(companion.atlasTexture, companion.atlasX, companion.atlasY, companion.spritePixels(position), companion.spriteWidth, companion.spriteHeight);
    }

    private static int levelTick() {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null ? (int) ChaosTicks.client() : NO_LEVEL_TICK;
    }

    private ChaosGpuTexture buildCompanionAtlas(PbrEntry entry, Collection<TextureAtlasSprite> sprites, String suffix, int backgroundPixel, List<SpriteCompanion> animated) {
        if (entry.width <= 0 || entry.height <= 0) {
            return null;
        }
        int firstNewAnimated = animated.size();
        int[] atlasPixels = drawCompanions(entry, sprites, suffix, backgroundPixel, animated);
        if (atlasPixels == null) {
            return null;
        }
        ChaosGpuTexture texture = createNearestTexture(LABEL_PREFIX + entry.location + suffix, atlasPixels, entry.width, entry.height);
        for (SpriteCompanion companion : animated.subList(firstNewAnimated, animated.size())) {
            companion.atlasTexture = texture;
        }
        return texture;
    }

    private static int[] drawCompanions(PbrEntry entry, Collection<TextureAtlasSprite> sprites, String suffix, int backgroundPixel, List<SpriteCompanion> animated) {
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        int levelTick = levelTick();
        int[] atlasPixels = null;
        for (TextureAtlasSprite sprite : sprites) {
            SpriteCompanion companion = loadSpriteCompanion(resources, companionLocation(sprite, suffix), sprite);
            if (companion == null || !companion.fitsInside(entry.width, entry.height)) {
                continue;
            }
            if (atlasPixels == null) {
                atlasPixels = new int[entry.width * entry.height];
                Arrays.fill(atlasPixels, backgroundPixel);
            }
            long position = startAnimation(companion, levelTick, animated);
            companion.drawFrameInto(atlasPixels, entry.width, position);
        }
        return atlasPixels;
    }

    private static ResourceLocation companionLocation(TextureAtlasSprite sprite, String suffix) {
        ResourceLocation spriteName = sprite.contents().name();
        return spriteName.withPath(SPRITE_TEXTURE_DIRECTORY + spriteName.getPath() + suffix + PNG_EXTENSION);
    }

    private static long startAnimation(SpriteCompanion companion, int levelTick, List<SpriteCompanion> animated) {
        if (!companion.isAnimated()) {
            return STILL_POSITION;
        }
        long position = companion.animationPosition(levelTick);
        companion.shownFrameKey = companion.frames.shownFrameKey(position);
        animated.add(companion);
        return position;
    }

    private static SpriteCompanion loadSpriteCompanion(ResourceManager resources, ResourceLocation location, TextureAtlasSprite sprite) {
        Optional<Resource> resource = resources.getResource(location);
        if (resource.isEmpty()) return null;
        AnimationMetadataSection metadata = readAnimationMetadata(resource.get());
        NativeImage image = readImage(resource.get());
        if (image == null) return null;
        try {
            AvelSpriteAnimation colourAnimation = ((AvelSpriteAnimation.Sprite) sprite.contents()).avel$animation();
            FrameLayout layout = FrameLayout.of(metadata, colourAnimation, image.getWidth(), image.getHeight(), sprite.contents().width(), sprite.contents().height());
            //#if MC >= 26.3
            //$$ return new SpriteCompanion(image.getPixelsABGR(), image.getWidth(), layout, colourAnimation, sprite);
            //#else
            return new SpriteCompanion(image.getPixelsRGBA(), image.getWidth(), layout, colourAnimation, sprite);
            //#endif
        } finally {
            image.close();
        }
    }

    private static AnimationMetadataSection readAnimationMetadata(Resource resource) {
        try {
            //#if MC >= 26.3
            //$$ return resource.metadata().getSection(AnimationMetadataSection.TYPE).orElse(null);
            //#else
            return resource.metadata().getSection(AnimationMetadataSection.SERIALIZER).orElse(AnimationMetadataSection.EMPTY);
            //#endif
        } catch (IOException | RuntimeException exception) {
            //#if MC >= 26.3
            //$$ return null;
            //#else
            return AnimationMetadataSection.EMPTY;
            //#endif
        }
    }

    private ChaosGpuTexture loadStandaloneCompanion(ResourceLocation location, String suffix) {
        String companionPath = withoutPngExtension(location.getPath()) + suffix + PNG_EXTENSION;
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(location.withPath(companionPath));
        NativeImage image = resource.isPresent() ? readImage(resource.get()) : null;
        if (image == null) return null;
        try {
            //#if MC >= 26.3
            //$$ return createNearestTexture(LABEL_PREFIX + location + suffix, image.getPixelsABGR(), image.getWidth(), image.getHeight());
            //#else
            return createNearestTexture(LABEL_PREFIX + location + suffix, image.getPixelsRGBA(), image.getWidth(), image.getHeight());
            //#endif
        } finally {
            image.close();
        }
    }

    private static String withoutPngExtension(String path) {
        if (path.endsWith(PNG_EXTENSION)) return path.substring(0, path.length() - PNG_EXTENSION.length());
        return path;
    }

    private static NativeImage readImage(Resource resource) {
        try (InputStream stream = resource.open()) {
            //#if MC >= 26.3
            //$$ return NativeImage.read(stream);
            //#else
            return NativeImage.read(NativeImage.Format.RGBA, stream);
            //#endif
        } catch (IOException | RuntimeException exception) {
            return null;
        }
    }

    private ChaosGpuTexture createNearestTexture(String label, int[] abgrPixels, int width, int height) {
        ChaosGpuTexture texture = this.executor.createTexture2D(label, ChaosGpuTextureFormat.RGBA8, width, height, SINGLE_MIP_LEVEL);
        uploadPixels(texture, 0, 0, abgrPixels, width, height);
        this.executor.setSampler(texture, ChaosGpuSampler.NEAREST_REPEAT);
        return texture;
    }

    private void uploadPixels(ChaosGpuTexture texture, int x, int y, int[] abgrPixels, int width, int height) {
        ByteBuffer rgbaBytes = MemoryUtil.memAlloc(abgrPixels.length * BYTES_PER_PIXEL);
        try {
            for (int pixel : abgrPixels) {
                putAsRgbaBytes(rgbaBytes, pixel);
            }
            rgbaBytes.flip();
            this.executor.writeTexture2D(texture, x, y, width, height, ChaosGpuTextureFormat.RGBA8, rgbaBytes);
        } finally {
            MemoryUtil.memFree(rgbaBytes);
        }
    }

    private static void putAsRgbaBytes(ByteBuffer target, int abgrPixel) {
        for (int channel = 0; channel < BYTES_PER_PIXEL; channel++) {
            target.put((byte) (abgrPixel >>> channel * Byte.SIZE));
        }
    }

    private static final class PbrEntry {
        private final AbstractTexture texture;
        private final ResourceLocation location;
        private final boolean isAtlas;
        private final int width;
        private final int height;
        private ChaosGpuTexture normals;
        private ChaosGpuTexture specular;
        private boolean hasBuiltCompanions;
        private SpriteCompanion[] animatedCompanions = new SpriteCompanion[0];
        private int lastAnimationGeneration;
        private int lastLevelTick;

        private PbrEntry(AbstractTexture texture, ResourceLocation location, boolean isAtlas, int width, int height) {
            this.texture = texture;
            this.location = location;
            this.isAtlas = isAtlas;
            this.width = width;
            this.height = height;
        }

        static PbrEntry forAtlas(TextureAtlas atlas, ResourceLocation location) {
            TextureAtlasAccessor accessor = (TextureAtlasAccessor) atlas;
            return new PbrEntry(atlas, location, true, accessor.avel$width(), accessor.avel$height());
        }

        static PbrEntry forStandalone(AbstractTexture texture, ResourceLocation location) {
            return new PbrEntry(texture, location, false, 0, 0);
        }

        void closeTextures() {
            if (this.normals != null) this.normals.close();
            if (this.specular != null) this.specular.close();
        }
    }

    private record FrameLayout(AvelSpriteAnimation frames, int frameWidth, int frameHeight) {
        static FrameLayout of(AnimationMetadataSection metadata, AvelSpriteAnimation colourAnimation, int imageWidth, int imageHeight, int spriteWidth, int spriteHeight) {
            FrameLayout topFrame = topFrame(imageWidth, imageHeight, spriteWidth, spriteHeight);
            //#if MC >= 26.3
            //$$ if (metadata != null) {
            //#else
            if (metadata != AnimationMetadataSection.EMPTY) {
            //#endif
                return ownFrames(metadata, imageWidth, imageHeight, topFrame);
            }
            if (canFollowColourFrames(colourAnimation, imageWidth, imageHeight, spriteWidth, spriteHeight)) {
                return new FrameLayout(colourAnimation, imageWidth / colourAnimation.frameColumns, imageHeight / colourAnimation.frameRows);
            }
            return topFrame;
        }

        private static FrameLayout topFrame(int imageWidth, int imageHeight, int spriteWidth, int spriteHeight) {
            int heightWithSpriteAspect = imageWidth * spriteHeight / spriteWidth;
            int frameHeight = Math.max(MIN_FRAME_HEIGHT, Math.min(imageHeight, heightWithSpriteAspect));
            return new FrameLayout(null, imageWidth, frameHeight);
        }

        private static FrameLayout ownFrames(AnimationMetadataSection metadata, int imageWidth, int imageHeight, FrameLayout topFrame) {
            FrameSize frameSize = metadata.calculateFrameSize(imageWidth, imageHeight);
            if (!tilesImage(frameSize, imageWidth, imageHeight)) {
                return topFrame;
            }
            AvelSpriteAnimation frames = AvelSpriteAnimation.of(metadata, frameSize.width(), frameSize.height(), imageWidth, imageHeight);
            return frames == null ? topFrame : new FrameLayout(frames, frameSize.width(), frameSize.height());
        }

        private static boolean tilesImage(FrameSize frameSize, int imageWidth, int imageHeight) {
            return frameSize.width() > 0 && frameSize.height() > 0 && imageWidth % frameSize.width() == 0 && imageHeight % frameSize.height() == 0;
        }

        private static boolean canFollowColourFrames(AvelSpriteAnimation colourAnimation, int imageWidth, int imageHeight, int spriteWidth, int spriteHeight) {
            if (colourAnimation == null || imageWidth % colourAnimation.frameColumns != 0 || imageHeight % colourAnimation.frameRows != 0) {
                return false;
            }
            long frameWidthBySpriteHeight = (long) imageWidth / colourAnimation.frameColumns * spriteHeight;
            long frameHeightBySpriteWidth = (long) imageHeight / colourAnimation.frameRows * spriteWidth;
            return frameWidthBySpriteHeight == frameHeightBySpriteWidth;
        }
    }

    private static final class SpriteCompanion {
        private final int[] imagePixels;
        private final int imageWidth;
        private final int frameWidth;
        private final int frameHeight;
        private final AvelSpriteAnimation frames;
        private final AvelSpriteAnimation colourAnimation;
        private final int atlasX;
        private final int atlasY;
        private final int spriteWidth;
        private final int spriteHeight;
        private ChaosGpuTexture atlasTexture;
        private long shownFrameKey;

        private SpriteCompanion(int[] imagePixels, int imageWidth, FrameLayout layout, AvelSpriteAnimation colourAnimation, TextureAtlasSprite sprite) {
            this.imagePixels = imagePixels;
            this.imageWidth = imageWidth;
            this.frameWidth = layout.frameWidth();
            this.frameHeight = layout.frameHeight();
            this.frames = layout.frames();
            this.colourAnimation = colourAnimation;
            this.atlasX = sprite.getX();
            this.atlasY = sprite.getY();
            this.spriteWidth = sprite.contents().width();
            this.spriteHeight = sprite.contents().height();
        }

        boolean isAnimated() {
            return this.frames != null;
        }

        boolean fitsInside(int atlasWidth, int atlasHeight) {
            return this.atlasX + this.spriteWidth <= atlasWidth && this.atlasY + this.spriteHeight <= atlasHeight;
        }

        long animationPosition(int levelTick) {
            boolean followsLevelClock = this.colourAnimation == null;
            int elapsedTicks = followsLevelClock ? levelTick : this.colourAnimation.elapsedTicksInCycle();
            return this.frames.positionAfter(elapsedTicks);
        }

        void drawFrameInto(int[] atlasPixels, int atlasWidth, long position) {
            int[] spritePixels = spritePixels(position);
            for (int row = 0; row < this.spriteHeight; row++) {
                int atlasOffset = (this.atlasY + row) * atlasWidth + this.atlasX;
                System.arraycopy(spritePixels, row * this.spriteWidth, atlasPixels, atlasOffset, this.spriteWidth);
            }
        }

        int[] spritePixels(long position) {
            int currentFrame = isAnimated() ? this.frames.sourceFrameIndex(position) : STILL_FRAME;
            boolean isBlending = isAnimated() && this.frames.isBlending(position);
            int nextFrame = isBlending ? this.frames.nextSourceFrameIndex(position) : currentFrame;
            double currentWeight = isBlending ? this.frames.currentFrameWeight(position) : 1.0;
            int[] pixels = new int[this.spriteWidth * this.spriteHeight];
            for (int y = 0; y < this.spriteHeight; y++) {
                for (int x = 0; x < this.spriteWidth; x++) {
                    int currentPixel = scaledFramePixel(currentFrame, x, y);
                    pixels[y * this.spriteWidth + x] = isBlending ? AvelSpriteAnimation.blendPixels(currentWeight, currentPixel, scaledFramePixel(nextFrame, x, y)) : currentPixel;
                }
            }
            return pixels;
        }

        private int scaledFramePixel(int frameIndex, int spriteX, int spriteY) {
            int frameX = spriteX * this.frameWidth / this.spriteWidth;
            int frameY = spriteY * this.frameHeight / this.spriteHeight;
            int originX = isAnimated() ? frameIndex % this.frames.frameColumns * this.frameWidth : 0;
            int originY = isAnimated() ? frameIndex / this.frames.frameColumns * this.frameHeight : 0;
            return this.imagePixels[(originY + frameY) * this.imageWidth + originX + frameX];
        }
    }
}

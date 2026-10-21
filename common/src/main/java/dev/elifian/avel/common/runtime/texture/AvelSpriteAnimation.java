package dev.elifian.avel.common.runtime.texture;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;

public final class AvelSpriteAnimation {
    private static final int POSITION_ENTRY_SHIFT = Integer.SIZE;
    private static final int TICKS_AT_FRAME_START = 0;
    private static final int MIN_FRAMES_TO_ANIMATE = 2;
    private static final int MIN_FRAME_SIZE = 1;
    private static final int CHANNEL_MASK = 0xFF;
    private static final int ALPHA_MASK = 0xFF000000;
    private static final int RED_SHIFT = 0;
    private static final int GREEN_SHIFT = 8;
    private static final int BLUE_SHIFT = 16;

    private static int animationGeneration;

    final int frameColumns;
    final int frameRows;
    private final Frame[] frames;
    private final boolean isInterpolated;
    private final int cycleTicks;
    private int mirroredFrame;
    private int mirroredSubFrame;

    private AvelSpriteAnimation(List<Frame> frames, boolean isInterpolated, int frameColumns, int frameRows) {
        this.frames = frames.toArray(new Frame[0]);
        this.isInterpolated = isInterpolated;
        this.frameColumns = frameColumns;
        this.frameRows = frameRows;
        int cycleTicks = 0;
        for (Frame frame : this.frames) cycleTicks += frame.durationTicks();
        this.cycleTicks = cycleTicks;
    }

    public static AvelSpriteAnimation of(AnimationMetadataSection metadata, int frameWidth, int frameHeight, int imageWidth, int imageHeight) {
        List<Frame> listedFrames = new ArrayList<>();
        //#if MC >= 26.3
        //$$ metadata.frames().ifPresent(listed -> listed.forEach(frame -> listedFrames.add(new Frame(frame.index(), frame.timeOr(metadata.defaultFrameTime())))));
        //#else
        metadata.forEachFrame((sourceIndex, durationTicks) -> listedFrames.add(new Frame(sourceIndex, durationTicks)));
        //#endif
        int frameColumns = Math.max(1, imageWidth / Math.max(MIN_FRAME_SIZE, frameWidth));
        int frameRows = Math.max(1, imageHeight / Math.max(MIN_FRAME_SIZE, frameHeight));
        //#if MC >= 26.3
        //$$ return fromListedFrames(listedFrames, metadata.defaultFrameTime(), metadata.interpolatedFrames(), frameColumns, frameRows);
        //#else
        return fromListedFrames(listedFrames, metadata.getDefaultFrameTime(), metadata.isInterpolatedFrames(), frameColumns, frameRows);
        //#endif
    }

    static AvelSpriteAnimation fromListedFrames(List<Frame> listedFrames, int defaultDurationTicks, boolean isInterpolated, int frameColumns, int frameRows) {
        int imageFrameCount = frameColumns * frameRows;
        List<Frame> frames = listedFrames.isEmpty() ? everyImageFrame(imageFrameCount, defaultDurationTicks) : validListedFrames(listedFrames, imageFrameCount);
        if (frames.size() < MIN_FRAMES_TO_ANIMATE || hasFrameThatNeverAdvances(frames)) return null;
        return new AvelSpriteAnimation(frames, isInterpolated, frameColumns, frameRows);
    }

    static int animationGeneration() {
        return animationGeneration;
    }

    public void ticked(int frame, int subFrame) {
        if (frame == this.mirroredFrame && subFrame == this.mirroredSubFrame) {
            return;
        }
        this.mirroredFrame = Math.floorMod(frame, this.frames.length);
        this.mirroredSubFrame = subFrame;
        animationGeneration++;
    }

    int elapsedTicksInCycle() {
        int ticks = this.mirroredSubFrame;
        for (int entry = 0; entry < this.mirroredFrame; entry++) {
            ticks += this.frames[entry].durationTicks();
        }
        return ticks;
    }

    long positionAfter(int ticks) {
        int remainingTicks = Math.floorMod(ticks, this.cycleTicks);
        int entry = 0;
        while (remainingTicks >= this.frames[entry].durationTicks()) {
            remainingTicks -= this.frames[entry].durationTicks();
            entry++;
        }
        return packPosition(entry, remainingTicks);
    }

    long shownFrameKey(long position) {
        return this.isInterpolated ? position : packPosition(entryOf(position), TICKS_AT_FRAME_START);
    }

    int sourceFrameIndex(long position) {
        return this.frames[entryOf(position)].sourceIndex();
    }

    boolean isBlending(long position) {
        return this.isInterpolated && ticksIntoEntryOf(position) > 0;
    }

    int nextSourceFrameIndex(long position) {
        return this.frames[(entryOf(position) + 1) % this.frames.length].sourceIndex();
    }

    double currentFrameWeight(long position) {
        return 1.0 - (double) ticksIntoEntryOf(position) / this.frames[entryOf(position)].durationTicks();
    }

    static int blendPixels(double currentWeight, int currentPixel, int nextPixel) {
        int red = mixChannel(currentWeight, currentPixel, nextPixel, RED_SHIFT);
        int green = mixChannel(currentWeight, currentPixel, nextPixel, GREEN_SHIFT);
        int blue = mixChannel(currentWeight, currentPixel, nextPixel, BLUE_SHIFT);
        return currentPixel & ALPHA_MASK | blue << BLUE_SHIFT | green << GREEN_SHIFT | red << RED_SHIFT;
    }

    private static List<Frame> everyImageFrame(int imageFrameCount, int durationTicks) {
        List<Frame> frames = new ArrayList<>();
        for (int sourceIndex = 0; sourceIndex < imageFrameCount; sourceIndex++) {
            frames.add(new Frame(sourceIndex, durationTicks));
        }
        return frames;
    }

    private static List<Frame> validListedFrames(List<Frame> listedFrames, int imageFrameCount) {
        List<Frame> frames = new ArrayList<>();
        for (Frame frame : listedFrames) {
            if (frame.durationTicks() > 0 && frame.sourceIndex() >= 0 && frame.sourceIndex() < imageFrameCount) {
                frames.add(frame);
            }
        }
        return frames;
    }

    private static boolean hasFrameThatNeverAdvances(List<Frame> frames) {
        return frames.stream().anyMatch(frame -> frame.durationTicks() <= 0);
    }

    private static long packPosition(int entry, int ticksIntoEntry) {
        return (long) entry << POSITION_ENTRY_SHIFT | ticksIntoEntry;
    }

    private static int entryOf(long position) {
        return (int) (position >>> POSITION_ENTRY_SHIFT);
    }

    private static int ticksIntoEntryOf(long position) {
        return (int) position;
    }

    private static int mixChannel(double currentWeight, int currentPixel, int nextPixel, int shift) {
        int current = currentPixel >> shift & CHANNEL_MASK;
        int next = nextPixel >> shift & CHANNEL_MASK;
        return (int) (currentWeight * current + (1.0 - currentWeight) * next);
    }

    public interface Sprite {
        AvelSpriteAnimation avel$animation();
    }

    public interface Ticker {
        void avel$bind(AvelSpriteAnimation animation);
    }

    record Frame(int sourceIndex, int durationTicks) {
    }
}

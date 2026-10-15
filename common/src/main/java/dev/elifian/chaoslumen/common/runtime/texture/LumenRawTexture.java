package dev.elifian.chaoslumen.common.runtime.texture;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Locale;

record LumenRawTexture(String path, int dimensions, ChaosGpuTextureFormat format, int width, int height, int depth,
        PixelFormat pixelFormat, PixelType pixelType) {
    private static final int RED_CHANNEL = 0;
    private static final int GREEN_CHANNEL = 1;
    private static final int BLUE_CHANNEL = 2;
    private static final int ALPHA_CHANNEL = 3;
    private static final int RGB_COMPONENT_COUNT = 3;
    private static final int RGBA_COMPONENT_COUNT = 4;
    private static final double MISSING_COLOUR_COMPONENT = 0.0;
    private static final double MISSING_ALPHA = 1.0;

    private static final boolean NORMALIZED_DATA = false;
    private static final boolean INTEGER_DATA = true;
    private static final int NOT_PACKED = 0;

    private static final int PATH_WORD = 0;
    private static final int TEXTURE_TYPE_WORD = 1;
    private static final int INTERNAL_FORMAT_WORD = 2;
    private static final int FIRST_SIZE_WORD = 3;
    private static final int WORD_COUNT_WITHOUT_SIZES = 5;
    private static final int WIDTH_INDEX = 0;
    private static final int HEIGHT_INDEX = 1;
    private static final int DEPTH_INDEX = 2;
    private static final int UNDECLARED_SIZE = 1;
    private static final String GL_PREFIX = "GL_";

    private static final int HIGHEST_BYTE_OFFSET = Integer.SIZE - Byte.SIZE;
    private static final int TWO_BITS = 2;
    private static final int TEN_BITS = 10;
    private static final int ELEVEN_BITS = 11;
    private static final int TWO_BIT_MAX = (1 << TWO_BITS) - 1;
    private static final int TEN_BIT_MAX = (1 << TEN_BITS) - 1;
    private static final int UNSIGNED_BYTE_MAX = 0xFF;
    private static final int UNSIGNED_SHORT_MAX = 0xFFFF;
    private static final long UNSIGNED_INT_MAX = 0xFFFFFFFFL;
    private static final double SIGNED_NORMALIZED_MIN = -1.0;

    static LumenRawTexture parse(String declaration) {
        String[] words = declaration.trim().split("\\s+");
        int dimensions = parseTextureType(words).dimensions;
        requireWordCount(words, dimensions);
        ChaosGpuTextureFormat format = parseInternalFormat(words[INTERNAL_FORMAT_WORD]);
        int width = parseSize(words, WIDTH_INDEX);
        int height = parseOptionalSize(words, dimensions, HEIGHT_INDEX);
        int depth = parseOptionalSize(words, dimensions, DEPTH_INDEX);
        int pixelFormatWord = FIRST_SIZE_WORD + dimensions;
        PixelFormat pixelFormat = parseGlEnum(PixelFormat.class, words[pixelFormatWord], "pixel format");
        PixelType pixelType = parseGlEnum(PixelType.class, words[pixelFormatWord + 1], "pixel type");
        requireDataFitsFormat(words[INTERNAL_FORMAT_WORD], format, pixelFormat, pixelType);
        return new LumenRawTexture(words[PATH_WORD], dimensions, format, width, height, depth, pixelFormat, pixelType);
    }

    int texelCount() {
        return this.width * this.height * this.depth;
    }

    int sourceBytes() {
        return this.pixelType.bytesPerTexel(this.pixelFormat.componentCount()) * texelCount();
    }

    ByteBuffer convert(byte[] data) {
        int sourceBytes = sourceBytes();
        if (data.length < sourceBytes) {
            throw new IllegalArgumentException("file holds " + data.length + " bytes, " + sourceBytes + " needed");
        }
        UploadLayout upload = UploadLayout.of(this.format);
        ByteBuffer converted = ByteBuffer.allocateDirect(upload.bytesPerTexel() * texelCount())
                .order(ByteOrder.nativeOrder());
        if (canCopyWithoutConversion(upload)) {
            return converted.put(data, 0, sourceBytes).flip();
        }
        return convertTexels(ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN), upload, converted);
    }

    private static TextureType parseTextureType(String[] words) {
        if (words.length <= TEXTURE_TYPE_WORD) {
            throw new IllegalArgumentException("missing texture type");
        }
        return parseGlEnum(TextureType.class, words[TEXTURE_TYPE_WORD], "texture type");
    }

    private static void requireWordCount(String[] words, int dimensions) {
        if (words.length != WORD_COUNT_WITHOUT_SIZES + dimensions) {
            throw new IllegalArgumentException("expected <path> " + words[TEXTURE_TYPE_WORD] + " <internalFormat> "
                    + dimensions + " size(s) <pixelFormat> <pixelType>");
        }
    }

    private static ChaosGpuTextureFormat parseInternalFormat(String word) {
        ChaosGpuTextureFormat format = parseGlEnum(ChaosGpuTextureFormat.class, word, "internal format");
        if (format.isDepth()) {
            throw new IllegalArgumentException("depth format " + word + " cannot hold raw texture data");
        }
        return format;
    }

    private static int parseOptionalSize(String[] words, int dimensions, int sizeIndex) {
        boolean isDeclared = sizeIndex < dimensions;
        return isDeclared ? parseSize(words, sizeIndex) : UNDECLARED_SIZE;
    }

    private static int parseSize(String[] words, int sizeIndex) {
        String word = words[FIRST_SIZE_WORD + sizeIndex];
        int size;
        try {
            size = Integer.parseInt(word);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("malformed size " + word);
        }
        if (size <= 0) {
            throw new IllegalArgumentException("non-positive size " + word);
        }
        return size;
    }

    private static void requireDataFitsFormat(String internalFormatWord, ChaosGpuTextureFormat format,
            PixelFormat pixelFormat, PixelType pixelType) {
        if (pixelFormat.isInteger() != format.isInteger()) {
            throw new IllegalArgumentException(pixelFormat + " cannot fill " + internalFormatWord
                    + integerMismatchReason(format));
        }
        if (pixelFormat.isInteger() && pixelType.isFloatingPoint()) {
            throw new IllegalArgumentException(pixelFormat + " data cannot be " + pixelType);
        }
        if (pixelType.isPacked() && !pixelType.canPack(pixelFormat)) {
            throw new IllegalArgumentException(pixelType + " does not match " + pixelFormat);
        }
    }

    private static String integerMismatchReason(ChaosGpuTextureFormat format) {
        if (format.isInteger()) {
            return " (integer formats need *_INTEGER data)";
        }
        return " (not an integer format)";
    }

    private static <E extends Enum<E>> E parseGlEnum(Class<E> type, String word, String description) {
        try {
            return Enum.valueOf(type, withoutGlPrefix(word));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("unsupported " + description + " " + word);
        }
    }

    private static String withoutGlPrefix(String word) {
        String upperCase = word.trim().toUpperCase(Locale.ROOT);
        return upperCase.startsWith(GL_PREFIX) ? upperCase.substring(GL_PREFIX.length()) : upperCase;
    }

    private boolean canCopyWithoutConversion(UploadLayout upload) {
        return !this.pixelFormat.isBgrOrdered()
                && this.pixelFormat.componentCount() == upload.channelCount()
                && this.pixelType == upload.pixelType()
                && ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;
    }

    private ByteBuffer convertTexels(ByteBuffer source, UploadLayout upload, ByteBuffer target) {
        boolean shouldNormalize = !this.format.isInteger();
        double[] rgba = new double[RGBA_COMPONENT_COUNT];
        int texelCount = texelCount();
        for (int texel = 0; texel < texelCount; texel++) {
            fillWithMissingComponents(rgba);
            readTexel(source, rgba, shouldNormalize);
            upload.writeTexel(target, rgba);
        }
        return target.flip();
    }

    private static void fillWithMissingComponents(double[] rgba) {
        rgba[RED_CHANNEL] = MISSING_COLOUR_COMPONENT;
        rgba[GREEN_CHANNEL] = MISSING_COLOUR_COMPONENT;
        rgba[BLUE_CHANNEL] = MISSING_COLOUR_COMPONENT;
        rgba[ALPHA_CHANNEL] = MISSING_ALPHA;
    }

    private void readTexel(ByteBuffer source, double[] rgba, boolean shouldNormalize) {
        switch (this.pixelType) {
            case UNSIGNED_INT_8_8_8_8, UNSIGNED_INT_8_8_8_8_REV -> readPackedBytes(source.getInt(), rgba,
                    shouldNormalize);
            case UNSIGNED_INT_2_10_10_10_REV -> readPackedRgb10A2(source.getInt(), rgba, shouldNormalize);
            case UNSIGNED_INT_10F_11F_11F_REV -> readPackedR11G11B10Float(source.getInt(), rgba);
            default -> readSeparateComponents(source, rgba, shouldNormalize);
        }
    }

    private void readPackedBytes(int word, double[] rgba, boolean shouldNormalize) {
        boolean isReversed = this.pixelType == PixelType.UNSIGNED_INT_8_8_8_8_REV;
        for (int component = 0; component < RGBA_COMPONENT_COUNT; component++) {
            int offset = isReversed ? component * Byte.SIZE : HIGHEST_BYTE_OFFSET - component * Byte.SIZE;
            storeUnsignedField(rgba, component, bitField(word, offset, Byte.SIZE), Byte.SIZE, shouldNormalize);
        }
    }

    private void readPackedRgb10A2(int word, double[] rgba, boolean shouldNormalize) {
        for (int component = 0; component < RGB_COMPONENT_COUNT; component++) {
            int offset = component * TEN_BITS;
            storeUnsignedField(rgba, component, bitField(word, offset, TEN_BITS), TEN_BITS, shouldNormalize);
        }
        int alphaComponent = RGB_COMPONENT_COUNT;
        int alphaOffset = alphaComponent * TEN_BITS;
        storeUnsignedField(rgba, alphaComponent, bitField(word, alphaOffset, TWO_BITS), TWO_BITS, shouldNormalize);
    }

    private static void readPackedR11G11B10Float(int word, double[] rgba) {
        rgba[RED_CHANNEL] = LumenHalfFloat.fromElevenBitFloat(bitField(word, 0, ELEVEN_BITS));
        rgba[GREEN_CHANNEL] = LumenHalfFloat.fromElevenBitFloat(bitField(word, ELEVEN_BITS, ELEVEN_BITS));
        rgba[BLUE_CHANNEL] = LumenHalfFloat.fromTenBitFloat(bitField(word, 2 * ELEVEN_BITS, TEN_BITS));
    }

    private void storeUnsignedField(double[] rgba, int component, int bits, int bitCount, boolean shouldNormalize) {
        int maxValue = (1 << bitCount) - 1;
        rgba[this.pixelFormat.channelOf(component)] = shouldNormalize ? bits / (double) maxValue : bits;
    }

    private static int bitField(int word, int offset, int bitCount) {
        return (word >>> offset) & ((1 << bitCount) - 1);
    }

    private void readSeparateComponents(ByteBuffer source, double[] rgba, boolean shouldNormalize) {
        for (int component = 0; component < this.pixelFormat.componentCount(); component++) {
            rgba[this.pixelFormat.channelOf(component)] = readComponent(source, shouldNormalize);
        }
    }

    private double readComponent(ByteBuffer source, boolean shouldNormalize) {
        return switch (this.pixelType) {
            case UNSIGNED_BYTE -> unsignedValue(Byte.toUnsignedInt(source.get()), UNSIGNED_BYTE_MAX, shouldNormalize);
            case BYTE -> signedValue(source.get(), Byte.MAX_VALUE, shouldNormalize);
            case UNSIGNED_SHORT ->
                    unsignedValue(Short.toUnsignedInt(source.getShort()), UNSIGNED_SHORT_MAX, shouldNormalize);
            case SHORT -> signedValue(source.getShort(), Short.MAX_VALUE, shouldNormalize);
            case UNSIGNED_INT -> unsignedValue(Integer.toUnsignedLong(source.getInt()), UNSIGNED_INT_MAX,
                    shouldNormalize);
            case INT -> signedValue(source.getInt(), Integer.MAX_VALUE, shouldNormalize);
            case HALF_FLOAT -> LumenHalfFloat.toFloat(Short.toUnsignedInt(source.getShort()));
            case FLOAT -> source.getFloat();
            default -> throw new IllegalStateException(this.pixelType.name());
        };
    }

    private static double unsignedValue(long value, long maxValue, boolean shouldNormalize) {
        return shouldNormalize ? value / (double) maxValue : value;
    }

    private static double signedValue(long value, long maxValue, boolean shouldNormalize) {
        return shouldNormalize ? Math.max(value / (double) maxValue, SIGNED_NORMALIZED_MIN) : value;
    }

    private enum TextureType {
        TEXTURE_1D(1),
        TEXTURE_2D(2),
        TEXTURE_3D(3);

        private final int dimensions;

        TextureType(int dimensions) {
            this.dimensions = dimensions;
        }
    }

    enum PixelFormat {
        RED(NORMALIZED_DATA, RED_CHANNEL),
        RG(NORMALIZED_DATA, RED_CHANNEL, GREEN_CHANNEL),
        RGB(NORMALIZED_DATA, RED_CHANNEL, GREEN_CHANNEL, BLUE_CHANNEL),
        BGR(NORMALIZED_DATA, BLUE_CHANNEL, GREEN_CHANNEL, RED_CHANNEL),
        RGBA(NORMALIZED_DATA, RED_CHANNEL, GREEN_CHANNEL, BLUE_CHANNEL, ALPHA_CHANNEL),
        BGRA(NORMALIZED_DATA, BLUE_CHANNEL, GREEN_CHANNEL, RED_CHANNEL, ALPHA_CHANNEL),
        RED_INTEGER(INTEGER_DATA, RED_CHANNEL),
        RG_INTEGER(INTEGER_DATA, RED_CHANNEL, GREEN_CHANNEL),
        RGB_INTEGER(INTEGER_DATA, RED_CHANNEL, GREEN_CHANNEL, BLUE_CHANNEL),
        BGR_INTEGER(INTEGER_DATA, BLUE_CHANNEL, GREEN_CHANNEL, RED_CHANNEL),
        RGBA_INTEGER(INTEGER_DATA, RED_CHANNEL, GREEN_CHANNEL, BLUE_CHANNEL, ALPHA_CHANNEL),
        BGRA_INTEGER(INTEGER_DATA, BLUE_CHANNEL, GREEN_CHANNEL, RED_CHANNEL, ALPHA_CHANNEL);

        private final boolean isInteger;
        private final int[] channelOfComponent;

        PixelFormat(boolean isInteger, int... channelOfComponent) {
            this.isInteger = isInteger;
            this.channelOfComponent = channelOfComponent;
        }

        boolean isInteger() {
            return this.isInteger;
        }

        int componentCount() {
            return this.channelOfComponent.length;
        }

        int channelOf(int component) {
            return this.channelOfComponent[component];
        }

        boolean isBgrOrdered() {
            return componentCount() >= RGB_COMPONENT_COUNT && channelOf(0) == BLUE_CHANNEL;
        }
    }

    enum PixelType {
        UNSIGNED_BYTE(Byte.BYTES, NOT_PACKED),
        BYTE(Byte.BYTES, NOT_PACKED),
        UNSIGNED_SHORT(Short.BYTES, NOT_PACKED),
        SHORT(Short.BYTES, NOT_PACKED),
        UNSIGNED_INT(Integer.BYTES, NOT_PACKED),
        INT(Integer.BYTES, NOT_PACKED),
        HALF_FLOAT(Short.BYTES, NOT_PACKED),
        FLOAT(Float.BYTES, NOT_PACKED),
        UNSIGNED_INT_8_8_8_8(Integer.BYTES, RGBA_COMPONENT_COUNT),
        UNSIGNED_INT_8_8_8_8_REV(Integer.BYTES, RGBA_COMPONENT_COUNT),
        UNSIGNED_INT_2_10_10_10_REV(Integer.BYTES, RGBA_COMPONENT_COUNT),
        UNSIGNED_INT_10F_11F_11F_REV(Integer.BYTES, RGB_COMPONENT_COUNT);

        private final int bytesPerValue;
        private final int packedComponentCount;

        PixelType(int bytesPerValue, int packedComponentCount) {
            this.bytesPerValue = bytesPerValue;
            this.packedComponentCount = packedComponentCount;
        }

        boolean isPacked() {
            return this.packedComponentCount != NOT_PACKED;
        }

        boolean isFloatingPoint() {
            return this == HALF_FLOAT || this == FLOAT;
        }

        int bytesPerTexel(int componentCount) {
            return isPacked() ? this.bytesPerValue : this.bytesPerValue * componentCount;
        }

        boolean canPack(PixelFormat pixelFormat) {
            if (this.packedComponentCount != pixelFormat.componentCount()) {
                return false;
            }
            return this.packedComponentCount != RGB_COMPONENT_COUNT || pixelFormat == PixelFormat.RGB;
        }
    }

    private record UploadLayout(ChaosGpuTextureFormat format, int channelCount, PixelType pixelType,
            int bytesPerTexel) {
        static UploadLayout of(ChaosGpuTextureFormat format) {
            PixelType pixelType = uploadPixelType(format);
            int channelCount = format.channels();
            return new UploadLayout(format, channelCount, pixelType, pixelType.bytesPerTexel(channelCount));
        }

        private static PixelType uploadPixelType(ChaosGpuTextureFormat format) {
            return switch (format) {
                case R8, R8UI, RG8, RGB8, RGBA8, RGBA8UI -> PixelType.UNSIGNED_BYTE;
                case R8I, RGBA8_SNORM -> PixelType.BYTE;
                case R16, R16UI, RG16, RGB16, RGBA16, RGBA16UI -> PixelType.UNSIGNED_SHORT;
                case R16F, RG16F, RGB16F, RGBA16F -> PixelType.HALF_FLOAT;
                case R32F, RG32F, RGB32F, RGBA32F -> PixelType.FLOAT;
                case R32UI, RGBA32UI -> PixelType.UNSIGNED_INT;
                case R32I, RGBA32I -> PixelType.INT;
                case R11F_G11F_B10F -> PixelType.UNSIGNED_INT_10F_11F_11F_REV;
                case RGB10_A2 -> PixelType.UNSIGNED_INT_2_10_10_10_REV;
                default -> throw new IllegalArgumentException("unsupported internal format " + format);
            };
        }

        void writeTexel(ByteBuffer target, double[] rgba) {
            switch (this.pixelType) {
                case UNSIGNED_INT_10F_11F_11F_REV -> target.putInt(packR11G11B10Float(rgba));
                case UNSIGNED_INT_2_10_10_10_REV -> target.putInt(packRgb10A2(rgba));
                default -> writeChannels(target, rgba);
            }
        }

        private static int packR11G11B10Float(double[] rgba) {
            return LumenHalfFloat.toElevenBitFloat(rgba[RED_CHANNEL])
                    | LumenHalfFloat.toElevenBitFloat(rgba[GREEN_CHANNEL]) << ELEVEN_BITS
                    | LumenHalfFloat.toTenBitFloat(rgba[BLUE_CHANNEL]) << 2 * ELEVEN_BITS;
        }

        private static int packRgb10A2(double[] rgba) {
            return toUnsignedNormalized(rgba[RED_CHANNEL], TEN_BIT_MAX)
                    | toUnsignedNormalized(rgba[GREEN_CHANNEL], TEN_BIT_MAX) << TEN_BITS
                    | toUnsignedNormalized(rgba[BLUE_CHANNEL], TEN_BIT_MAX) << 2 * TEN_BITS
                    | toUnsignedNormalized(rgba[ALPHA_CHANNEL], TWO_BIT_MAX) << RGB_COMPONENT_COUNT * TEN_BITS;
        }

        private void writeChannels(ByteBuffer target, double[] rgba) {
            boolean isIntegerFormat = this.format.isInteger();
            for (int channel = 0; channel < this.channelCount; channel++) {
                writeComponent(target, rgba[channel], isIntegerFormat);
            }
        }

        private void writeComponent(ByteBuffer target, double value, boolean isIntegerFormat) {
            switch (this.pixelType) {
                case UNSIGNED_BYTE -> target.put((byte) (isIntegerFormat ? roundAndClamp(value, 0, UNSIGNED_BYTE_MAX)
                        : toUnsignedNormalized(value, UNSIGNED_BYTE_MAX)));
                case BYTE -> target.put((byte) (isIntegerFormat ? roundAndClamp(value, Byte.MIN_VALUE, Byte.MAX_VALUE)
                        : toSignedNormalized(value, Byte.MAX_VALUE)));
                case UNSIGNED_SHORT -> target.putShort((short) (isIntegerFormat
                        ? roundAndClamp(value, 0, UNSIGNED_SHORT_MAX)
                        : toUnsignedNormalized(value, UNSIGNED_SHORT_MAX)));
                case HALF_FLOAT -> target.putShort((short) LumenHalfFloat.fromFloat((float) value));
                case FLOAT -> target.putFloat((float) value);
                case UNSIGNED_INT -> target.putInt(truncateToUnsignedInt(value));
                case INT -> target.putInt(truncateToInt(value));
                default -> throw new IllegalStateException(this.pixelType.name());
            }
        }

        private static int roundAndClamp(double value, int min, int max) {
            return (int) Math.max(min, Math.min(max, Math.rint(value)));
        }

        private static int toUnsignedNormalized(double value, int maxValue) {
            return (int) Math.rint(Math.max(0.0, Math.min(1.0, value)) * maxValue);
        }

        private static int toSignedNormalized(double value, int maxValue) {
            return (int) Math.rint(Math.max(-1.0, Math.min(1.0, value)) * maxValue);
        }

        private static int truncateToUnsignedInt(double value) {
            return (int) (long) Math.max(0.0, Math.min((double) UNSIGNED_INT_MAX, value));
        }

        private static int truncateToInt(double value) {
            return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, value));
        }
    }
}

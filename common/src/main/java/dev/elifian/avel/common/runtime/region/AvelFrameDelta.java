package dev.elifian.avel.common.runtime.region;

import dev.elifian.avel.common.runtime.uniform.AvelFrameLayout;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import java.nio.ByteBuffer;

final class AvelFrameDelta {
    private static final int WORD_BYTES = 4;
    private static final boolean[] LIVE_WORDS = liveWords();

    private final int[] offsets;
    private final int[] baseValues;
    private final int[] values;
    private final int[] displaced;

    private AvelFrameDelta(int[] offsets, int[] baseValues, int[] values) {
        this.offsets = offsets;
        this.baseValues = baseValues;
        this.values = values;
        this.displaced = new int[offsets.length];
    }

    static AvelFrameDelta between(ByteBuffer base, ByteBuffer uniforms, ByteBuffer live) {
        int words = Math.min(Math.min(base.capacity(), uniforms.capacity()), live.capacity()) / WORD_BYTES;
        int count = 0;
        for (int word = 0; word < words; word++) {
            int offset = word * WORD_BYTES;
            if (base.getInt(offset) != (LIVE_WORDS[word] ? live : uniforms).getInt(offset)) count++;
        }
        int[] offsets = new int[count];
        int[] baseValues = new int[count];
        int[] values = new int[count];
        int index = 0;
        for (int word = 0; word < words; word++) {
            int offset = word * WORD_BYTES;
            int baseValue = base.getInt(offset);
            int value = (LIVE_WORDS[word] ? live : uniforms).getInt(offset);
            if (baseValue == value) continue;
            offsets[index] = offset;
            baseValues[index] = baseValue;
            values[index] = value;
            index++;
        }
        return new AvelFrameDelta(offsets, baseValues, values);
    }

    void revertToBase(AvelFrameWriter frame) {
        for (int i = 0; i < this.offsets.length; i++) frame.integerAt(this.offsets[i], this.baseValues[i]);
    }

    void apply(AvelFrameWriter frame) {
        ByteBuffer buffer = frame.buffer();
        for (int i = 0; i < this.offsets.length; i++) {
            this.displaced[i] = buffer.getInt(this.offsets[i]);
            frame.integerAt(this.offsets[i], this.values[i]);
        }
    }

    void restore(AvelFrameWriter frame) {
        for (int i = 0; i < this.offsets.length; i++) frame.integerAt(this.offsets[i], this.displaced[i]);
    }

    private static boolean[] liveWords() {
        boolean[] words = new boolean[AvelFrameLayout.SIZE / WORD_BYTES];
        markWords(words, "fogColor", 3);
        markWords(words, "fogMode", 1);
        markWords(words, "fogDensity", 1);
        markWords(words, "fogStart", 1);
        markWords(words, "fogEnd", 1);
        markWords(words, "fogShape", 1);
        return words;
    }

    private static void markWords(boolean[] words, String member, int count) {
        int first = AvelFrameLayout.offset(member) / WORD_BYTES;
        for (int i = 0; i < count; i++) words[first + i] = true;
    }
}

//#file-if MC >= 26.3
package dev.elifian.avel.common.world.terrain;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;

public final class AvelSectionAllocations<K, V> extends Reference2ObjectOpenHashMap<K, V> {
    public AvelSectionAllocations(int expected) {
        super(expected);
    }

    @Override
    public V put(K key, V value) {
        forget(key);
        return super.put(key, value);
    }

    @Override
    public V remove(Object key) {
        forget(key);
        return super.remove(key);
    }

    @Override
    public void clear() {
        for (K key : keySet()) forget(key);
        super.clear();
    }

    private static void forget(Object key) {
        if (key instanceof AvelSectionSliceCache cache) cache.avel$forgetBufferSlices();
    }
}

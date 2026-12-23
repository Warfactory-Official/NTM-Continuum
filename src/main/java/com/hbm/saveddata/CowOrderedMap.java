package com.hbm.saveddata;

import java.util.AbstractMap;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Insertion-ordered map: lock-free reads of an immutable snapshot, writes replace it under the monitor. For rare writes. */
final class CowOrderedMap<K, V> extends AbstractMap<K, V> {

    private volatile Map<K, V> snapshot = Collections.emptyMap();

    @Override
    public V get(Object key) {
        return snapshot.get(key);
    }

    @Override
    public boolean containsKey(Object key) {
        return snapshot.containsKey(key);
    }

    @Override
    public int size() {
        return snapshot.size();
    }

    @Override
    public Set<Entry<K, V>> entrySet() {
        return snapshot.entrySet();
    }

    @Override
    public synchronized V put(K key, V value) {
        Map<K, V> next = new LinkedHashMap<>(snapshot);
        V previous = next.put(key, value);
        snapshot = Collections.unmodifiableMap(next);
        return previous;
    }

    @Override
    public synchronized V remove(Object key) {
        if (!snapshot.containsKey(key)) return null;
        Map<K, V> next = new LinkedHashMap<>(snapshot);
        V previous = next.remove(key);
        snapshot = Collections.unmodifiableMap(next);
        return previous;
    }

    @Override
    public synchronized void clear() {
        snapshot = Collections.emptyMap();
    }
}

package com.hbm.uninos;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Weak, identity-keyed, thread-safe. {@link java.util.WeakHashMap} cannot serve here: reads expunge, so concurrent
 * readers corrupt it. Stale keys are purged on {@link #add}.
 */
public final class WeakIdentitySet<T> extends AbstractSet<T> {

    private final ConcurrentHashMap<Key, Boolean> keys = new ConcurrentHashMap<>();
    private final ReferenceQueue<T> stale = new ReferenceQueue<>();

    @Override
    public boolean add(T value) {
        purge();
        return keys.putIfAbsent(new Key(value, stale), Boolean.TRUE) == null;
    }

    @Override
    public boolean contains(Object value) {
        return value != null && keys.containsKey(new Key(value, null));
    }

    @Override
    public boolean remove(Object value) {
        return value != null && keys.remove(new Key(value, null)) != null;
    }

    @Override
    public boolean isEmpty() {
        return keys.isEmpty();
    }

    @Override
    public int size() {
        return keys.size();
    }

    @Override
    public Iterator<T> iterator() {
        Iterator<Key> inner = keys.keySet().iterator();
        return new Iterator<>() {
            private T next;
            private Key last;

            @Override
            public boolean hasNext() {
                while (next == null && inner.hasNext()) {
                    Key key = inner.next();
                    @SuppressWarnings("unchecked") T value = (T) key.get();
                    if (value == null) {
                        inner.remove();
                    } else {
                        next = value;
                        last = key;
                    }
                }
                return next != null;
            }

            @Override
            public T next() {
                if (!hasNext()) throw new NoSuchElementException();
                T value = next;
                next = null;
                return value;
            }

            @Override
            public void remove() {
                keys.remove(last);
            }
        };
    }

    private void purge() {
        for (Object dead; (dead = stale.poll()) != null; ) keys.remove(dead);
    }

    private static final class Key extends WeakReference<Object> {

        private final int hash;

        @SuppressWarnings({"unchecked", "rawtypes"})
        Key(Object value, ReferenceQueue queue) {
            super(value, queue);
            hash = System.identityHashCode(value);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Key other)) return false;
            Object mine = get();
            return mine != null && mine == other.get();
        }
    }
}

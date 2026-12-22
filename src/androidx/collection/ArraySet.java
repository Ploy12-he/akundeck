package androidx.collection;

import java.util.HashSet;

/**
 * Pengganti minimal androidx.collection.ArraySet untuk kebutuhan
 * wireguard-android (GoBackend hanya memakai konstruktor kosong + antarmuka
 * Set). Artefak resmi androidx.collection tidak terjangkau dari lingkungan
 * build ini; perilaku Set-nya identik untuk pemakaian tersebut.
 */
public class ArraySet<E> extends HashSet<E> {
    public ArraySet() { super(); }
    public ArraySet(int capacity) { super(capacity); }
}

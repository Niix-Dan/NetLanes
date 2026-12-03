package com.niixlabs.netlanes.ordering;

import java.util.HashMap;
import java.util.Map;

public final class NamespaceSequencer {
    private final Map<Integer, Long> expectedSeqByNamespace = new HashMap<>();

    public boolean isNext(int namespaceHash, long sequence) {
        long expected = expectedSeqByNamespace.getOrDefault(namespaceHash, 0L);
        return sequence <= expected;
    }

    public void markConsumed(int namespaceHash, long sequence) {
        long expected = expectedSeqByNamespace.getOrDefault(namespaceHash, 0L);
        if (sequence >= expected) {
            expectedSeqByNamespace.put(namespaceHash, sequence + 1L);
        }
    }

    public void advancePast(int namespaceHash, long sequence) {
        long expected = expectedSeqByNamespace.getOrDefault(namespaceHash, 0L);
        if (sequence >= expected) {
            expectedSeqByNamespace.put(namespaceHash, sequence + 1L);
        }
    }

    public void reset() {
        expectedSeqByNamespace.clear();
    }
}
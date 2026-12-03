package com.niixlabs.netlanes.protocol.compression;

import com.github.luben.zstd.Zstd;
import com.niixlabs.netlanes.protocol.ProtocolConstants;

public final class ZstdFrameCompressor implements FrameCompressor {
    private static final boolean AVAILABLE = probeAvailability();

    public static boolean isAvailable() {
        return AVAILABLE;
    }

    private static boolean probeAvailability() {
        try {
            byte[] sample = new byte[]{1, 2, 3, 4, 5, 6, 7, 8};
            byte[] compressed = Zstd.compress(sample, 1);
            byte[] restored = Zstd.decompress(compressed, sample.length);
            return restored.length == sample.length;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public byte codecId() {
        return ProtocolConstants.CODEC_ZSTD;
    }

    @Override
    public String name() {
        return "ZSTD";
    }

    @Override
    public byte[] compress(byte[] input, int level) {
        int clamped = Math.max(1, Math.min(level, 19));
        return Zstd.compress(input, clamped);
    }

    @Override
    public byte[] decompress(byte[] input, int uncompressedLength) {
        return Zstd.decompress(input, uncompressedLength);
    }
}
package com.niixlabs.netlanes.protocol.compression;

import com.niixlabs.netlanes.config.CompressionMode;
import com.niixlabs.netlanes.protocol.ProtocolConstants;

public final class CompressionCodecRegistry {
    private static final FrameCompressor ZSTD = ZstdFrameCompressor.isAvailable() ? new ZstdFrameCompressor() : null;
    private static final FrameCompressor ZLIB = new ZlibFrameCompressor();

    private CompressionCodecRegistry() {
    }

    public static FrameCompressor resolvePreferred(CompressionMode mode) {
        if (mode == CompressionMode.NONE) {
            return null;
        }
        if (mode == CompressionMode.ZLIB) {
            return ZLIB;
        }
        return ZSTD != null ? ZSTD : ZLIB;
    }

    public static FrameCompressor byCodecId(byte codecId) {
        if (codecId == ProtocolConstants.CODEC_ZSTD) {
            return ZSTD;
        }
        if (codecId == ProtocolConstants.CODEC_ZLIB) {
            return ZLIB;
        }
        return null;
    }

    public static String activeCodecLabel(CompressionMode mode) {
        FrameCompressor compressor = resolvePreferred(mode);
        return compressor == null ? "RAW" : compressor.name();
    }
}
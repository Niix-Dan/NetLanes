package com.niixlabs.netlanes.protocol.compression;

import com.niixlabs.netlanes.protocol.ProtocolConstants;

import java.io.ByteArrayOutputStream;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

public final class ZlibFrameCompressor implements FrameCompressor {
    private final ThreadLocal<Deflater> deflaterLocal = ThreadLocal.withInitial(Deflater::new);
    private final ThreadLocal<Inflater> inflaterLocal = ThreadLocal.withInitial(Inflater::new);
    private final ThreadLocal<byte[]> scratchLocal = ThreadLocal.withInitial(() -> new byte[8192]);

    @Override
    public byte codecId() {
        return ProtocolConstants.CODEC_ZLIB;
    }

    @Override
    public String name() {
        return "ZLIB";
    }

    @Override
    public byte[] compress(byte[] input, int level) {
        int clamped = Math.max(1, Math.min(level, 9));
        Deflater deflater = deflaterLocal.get();
        byte[] scratch = scratchLocal.get();
        deflater.reset();
        deflater.setLevel(clamped);
        deflater.setInput(input);
        deflater.finish();

        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, input.length / 2));
        while (!deflater.finished()) {
            int count = deflater.deflate(scratch);
            if (count <= 0) {
                break;
            }
            out.write(scratch, 0, count);
        }
        return out.toByteArray();
    }

    @Override
    public byte[] decompress(byte[] input, int uncompressedLength) {
        Inflater inflater = inflaterLocal.get();
        inflater.reset();
        inflater.setInput(input);

        byte[] output = new byte[uncompressedLength];
        int offset = 0;
        try {
            while (offset < uncompressedLength && !inflater.finished()) {
                int count = inflater.inflate(output, offset, uncompressedLength - offset);
                if (count == 0 && inflater.needsInput()) {
                    break;
                }
                offset += count;
            }
        } catch (DataFormatException e) {
            throw new IllegalStateException(e);
        }
        if (offset != uncompressedLength) {
            throw new IllegalStateException("Zlib uncompressed length mismatch");
        }
        return output;
    }
}
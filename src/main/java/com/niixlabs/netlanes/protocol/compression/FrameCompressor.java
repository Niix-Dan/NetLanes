package com.niixlabs.netlanes.protocol.compression;

public interface FrameCompressor {
    byte codecId();

    String name();

    byte[] compress(byte[] input, int level);

    byte[] decompress(byte[] input, int uncompressedLength);
}
package com.niixlabs.netlanes.protocol.compression;

import com.niixlabs.netlanes.metrics.LaneMetrics;
import com.niixlabs.netlanes.protocol.ProtocolConstants;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageDecoder;

import java.util.List;

public final class AdaptiveCompressionDecoder extends MessageToMessageDecoder<ByteBuf> {
    private final int maxFrameBytes;
    private final LaneMetrics metrics;

    public AdaptiveCompressionDecoder(int maxFrameBytes, LaneMetrics metrics) {
        this.maxFrameBytes = maxFrameBytes;
        this.metrics = metrics;
    }

    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
        int wireLength = in.readableBytes();
        if (wireLength < 1) {
            return;
        }

        byte codecId = in.readByte();
        if (codecId == ProtocolConstants.CODEC_RAW) {
            int rawLength = in.readableBytes();
            metrics.recordInboundCompression(rawLength, wireLength);
            out.add(in.readRetainedSlice(rawLength));
            return;
        }

        if (in.readableBytes() < 4) {
            throw new IllegalStateException("Truncated compressed frame");
        }

        int uncompressedLength = in.readInt();
        if (uncompressedLength < 0 || uncompressedLength > maxFrameBytes) {
            throw new IllegalStateException("Invalid uncompressed frame length: " + uncompressedLength);
        }

        FrameCompressor compressor = CompressionCodecRegistry.byCodecId(codecId);
        if (compressor == null) {
            throw new IllegalStateException("Unsupported compression codec: " + codecId);
        }

        byte[] compressed = new byte[in.readableBytes()];
        in.readBytes(compressed);
        byte[] raw = compressor.decompress(compressed, uncompressedLength);

        metrics.recordInboundCompression(raw.length, wireLength);
        ByteBuf restored = ctx.alloc().buffer(raw.length);
        restored.writeBytes(raw);
        out.add(restored);
    }
}
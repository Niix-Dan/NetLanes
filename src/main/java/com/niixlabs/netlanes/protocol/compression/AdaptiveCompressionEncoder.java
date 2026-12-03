package com.niixlabs.netlanes.protocol.compression;

import com.niixlabs.netlanes.metrics.LaneMetrics;
import com.niixlabs.netlanes.protocol.ProtocolConstants;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;

public final class AdaptiveCompressionEncoder extends MessageToByteEncoder<ByteBuf> {
    private final FrameCompressor compressor;
    private final int thresholdBytes;
    private final int level;
    private final LaneMetrics metrics;

    public AdaptiveCompressionEncoder(
            FrameCompressor compressor,
            int thresholdBytes,
            int level,
            LaneMetrics metrics
    ) {
        this.compressor = compressor;
        this.thresholdBytes = thresholdBytes;
        this.level = level;
        this.metrics = metrics;
    }

    @Override
    protected void encode(ChannelHandlerContext ctx, ByteBuf msg, ByteBuf out) {
        int rawLength = msg.readableBytes();
        if (compressor == null || rawLength < thresholdBytes) {
            out.writeByte(ProtocolConstants.CODEC_RAW);
            out.writeBytes(msg);
            metrics.recordOutboundCompression(rawLength, rawLength + 1);
            return;
        }

        byte[] raw = new byte[rawLength];
        msg.readBytes(raw);
        byte[] compressed = compressor.compress(raw, level);

        if (compressed.length + 4 >= rawLength) {
            out.writeByte(ProtocolConstants.CODEC_RAW);
            out.writeBytes(raw);
            metrics.recordOutboundCompression(rawLength, rawLength + 1);
            return;
        }

        out.writeByte(compressor.codecId());
        out.writeInt(rawLength);
        out.writeBytes(compressed);
        metrics.recordOutboundCompression(rawLength, compressed.length + 5);
    }
}
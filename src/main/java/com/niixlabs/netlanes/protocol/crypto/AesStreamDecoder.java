package com.niixlabs.netlanes.protocol.crypto;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageDecoder;

import javax.crypto.Cipher;
import java.util.List;

public final class AesStreamDecoder extends MessageToMessageDecoder<ByteBuf> {
    private final AesStreamCipher cipher;

    public AesStreamDecoder(byte[] key, byte laneId, byte direction) {
        this.cipher = new AesStreamCipher(Cipher.DECRYPT_MODE, key, laneId, direction);
    }

    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf msg, List<Object> out) throws Exception {
        out.add(cipher.decipher(ctx, msg));
    }
}
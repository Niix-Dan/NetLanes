package com.niixlabs.netlanes.protocol.crypto;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;

import javax.crypto.Cipher;

public final class AesStreamEncoder extends MessageToByteEncoder<ByteBuf> {
    private final AesStreamCipher cipher;

    public AesStreamEncoder(byte[] key, byte laneId, byte direction) {
        this.cipher = new AesStreamCipher(Cipher.ENCRYPT_MODE, key, laneId, direction);
    }

    @Override
    protected void encode(ChannelHandlerContext ctx, ByteBuf msg, ByteBuf out) throws Exception {
        cipher.encipher(msg, out);
    }
}
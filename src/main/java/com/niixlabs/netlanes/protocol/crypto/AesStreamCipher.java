package com.niixlabs.netlanes.protocol.crypto;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;

import javax.crypto.Cipher;
import javax.crypto.ShortBufferException;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;

public final class AesStreamCipher {
    private final Cipher cipher;
    private byte[] inputBuffer = new byte[0];
    private byte[] outputBuffer = new byte[0];

    public AesStreamCipher(int mode, byte[] key, byte laneId, byte direction) {
        try {
            byte[] iv = deriveIv(key, laneId, direction);
            this.cipher = Cipher.getInstance("AES/CFB8/NoPadding");
            this.cipher.init(mode, new SecretKeySpec(key, "AES"), new IvParameterSpec(iv));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public ByteBuf decipher(ChannelHandlerContext ctx, ByteBuf in) throws ShortBufferException {
        int readable = in.readableBytes();
        byte[] bytes = readToBuffer(in, readable);
        ByteBuf out = ctx.alloc().heapBuffer(cipher.getOutputSize(readable));
        out.writerIndex(cipher.update(bytes, 0, readable, out.array(), out.arrayOffset()));
        return out;
    }

    public void encipher(ByteBuf in, ByteBuf out) throws ShortBufferException {
        int readable = in.readableBytes();
        byte[] bytes = readToBuffer(in, readable);
        int outputSize = cipher.getOutputSize(readable);
        if (outputBuffer.length < outputSize) {
            outputBuffer = new byte[outputSize];
        }
        int written = cipher.update(bytes, 0, readable, outputBuffer);
        out.writeBytes(outputBuffer, 0, written);
    }

    private byte[] readToBuffer(ByteBuf in, int readable) {
        if (inputBuffer.length < readable) {
            inputBuffer = new byte[readable];
        }
        in.readBytes(inputBuffer, 0, readable);
        return inputBuffer;
    }

    private static byte[] deriveIv(byte[] key, byte laneId, byte direction) throws GeneralSecurityException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        digest.update(key);
        digest.update(laneId);
        digest.update(direction);
        return Arrays.copyOf(digest.digest(), 16);
    }
}
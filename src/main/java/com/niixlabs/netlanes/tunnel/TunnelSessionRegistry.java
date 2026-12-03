package com.niixlabs.netlanes.tunnel;

import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class TunnelSessionRegistry {
    private final SecureRandom secureRandom = new SecureRandom();
    private final Map<ByteBuffer, TunnelSession> byToken = new ConcurrentHashMap<>();

    public byte[] generateRandomBytes(int length) {
        byte[] bytes = new byte[length];
        secureRandom.nextBytes(bytes);
        return bytes;
    }

    public void register(TunnelSession session) {
        byToken.put(ByteBuffer.wrap(session.authToken()), session);
    }

    public TunnelSession find(byte[] token) {
        return byToken.get(ByteBuffer.wrap(token));
    }

    public void unregister(TunnelSession session) {
        if (session == null) {
            return;
        }
        byToken.remove(ByteBuffer.wrap(session.authToken()), session);
        session.closeAll();
    }

    public void clearAll() {
        for (TunnelSession session : byToken.values()) {
            session.closeAll();
        }
        byToken.clear();
    }
}
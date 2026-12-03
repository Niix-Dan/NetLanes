package com.niixlabs.netlanes.protocol;

public enum LaneType {
    CRITICAL((byte) 0, true, "CRIT", 32 * 1024, 64 * 1024),
    WORLD((byte) 1, false, "WRLD", 64 * 1024, 256 * 1024),
    MOD_INTERACTIVE((byte) 2, true, "MOD", 32 * 1024, 64 * 1024),
    MOD_BULK((byte) 3, false, "BULK", 64 * 1024, 256 * 1024);

    private final byte id;
    private final boolean lowLatency;
    private final String shortLabel;
    private final int lowWaterMark;
    private final int highWaterMark;

    LaneType(byte id, boolean lowLatency, String shortLabel, int lowWaterMark, int highWaterMark) {
        this.id = id;
        this.lowLatency = lowLatency;
        this.shortLabel = shortLabel;
        this.lowWaterMark = lowWaterMark;
        this.highWaterMark = highWaterMark;
    }

    public byte id() {
        return id;
    }

    public boolean isLowLatency() {
        return lowLatency;
    }

    public boolean isAuxiliary() {
        return this != CRITICAL;
    }

    public String shortLabel() {
        return shortLabel;
    }

    public int lowWaterMark() {
        return lowWaterMark;
    }

    public int highWaterMark() {
        return highWaterMark;
    }

    public static LaneType fromId(byte id) {
        for (LaneType lane : values()) {
            if (lane.id == id) {
                return lane;
            }
        }
        return null;
    }
}
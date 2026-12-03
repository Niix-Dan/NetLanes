package com.niixlabs.netlanes.protocol;

public final class ProtocolConstants {
    public static final int MAGIC_HEADER = 0x4E4C4E32;
    public static final byte MAGIC_BYTE_0 = 0x4E;
    public static final byte MAGIC_BYTE_1 = 0x4C;
    public static final byte MAGIC_BYTE_2 = 0x4E;
    public static final byte MAGIC_BYTE_3 = 0x32;

    public static final int TOKEN_LENGTH = 32;
    public static final int AES_KEY_LENGTH = 16;
    public static final int HANDSHAKE_PACKET_LENGTH = 4 + 1 + TOKEN_LENGTH;

    public static final byte ACK_OK = 0x01;
    public static final byte ACK_REJECT = 0x00;

    public static final byte OPCODE_HEARTBEAT = 0x00;
    public static final byte OPCODE_PACKET = 0x01;
    public static final byte OPCODE_PING = 0x02;
    public static final byte OPCODE_PONG = 0x03;

    public static final byte CODEC_RAW = 0x00;
    public static final byte CODEC_ZSTD = 0x01;
    public static final byte CODEC_ZLIB = 0x02;

    public static final byte DIRECTION_C2S = 0x11;
    public static final byte DIRECTION_S2C = 0x22;

    public static final String DEMUX_HANDLER_NAME = "netlanes_demux";
    public static final String IDLE_HANDLER_NAME = "netlanes_idle";
    public static final String AES_DECODER_NAME = "netlanes_aes_decoder";
    public static final String AES_ENCODER_NAME = "netlanes_aes_encoder";
    public static final String FRAME_DECODER_NAME = "netlanes_frame_decoder";
    public static final String FRAME_ENCODER_NAME = "netlanes_frame_encoder";
    public static final String COMPRESSION_DECODER_NAME = "netlanes_comp_decoder";
    public static final String COMPRESSION_ENCODER_NAME = "netlanes_comp_encoder";
    public static final String AUX_DECODER_NAME = "netlanes_aux_decoder";
    public static final String AUX_ENCODER_NAME = "netlanes_aux_encoder";
    public static final String AUX_HANDLER_NAME = "netlanes_aux_handler";
    public static final String CLIENT_HANDSHAKE_NAME = "netlanes_client_handshake";

    private ProtocolConstants() {
    }
}
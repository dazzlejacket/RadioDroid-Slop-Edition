package net.programmierecke.radiodroid2.station.live.metadata.recognition;

import androidx.annotation.NonNull;

import java.io.ByteArrayOutputStream;

/**
 * Encodes 16-bit little-endian mono PCM samples into a standard RIFF/WAVE
 * byte array for REST recognition providers (AudD, ACRCloud).
 * Plain Java without Android dependencies.
 */
public final class PcmWavEncoder {

    private PcmWavEncoder() {
    }

    /** Returns true if the PCM snippet has enough acoustic energy to be non-silent. */
    public static boolean hasAudibleSignal(@NonNull short[] pcm) {
        if (pcm.length == 0) return false;
        long power = 0L;
        for (short sample : pcm) {
            power += (long) sample * sample;
        }
        return (power / pcm.length) >= 65_536L;
    }

    @NonNull
    public static byte[] encodeMono16BitWav(@NonNull short[] pcm, int sampleRateHz) {
        int dataSize = pcm.length * 2;
        int fileSize = 36 + dataSize;
        ByteArrayOutputStream out = new ByteArrayOutputStream(44 + dataSize);

        writeAscii(out, "RIFF");
        writeIntLE(out, fileSize);
        writeAscii(out, "WAVE");

        writeAscii(out, "fmt ");
        writeIntLE(out, 16);               // PCM subchunk size
        writeShortLE(out, 1);              // PCM format
        writeShortLE(out, 1);              // Mono
        writeIntLE(out, sampleRateHz);
        writeIntLE(out, sampleRateHz * 2); // ByteRate = SampleRate * 1 * 2
        writeShortLE(out, 2);              // BlockAlign
        writeShortLE(out, 16);             // BitsPerSample

        writeAscii(out, "data");
        writeIntLE(out, dataSize);
        for (short s : pcm) {
            out.write(s & 0xFF);
            out.write((s >>> 8) & 0xFF);
        }
        return out.toByteArray();
    }

    private static void writeAscii(ByteArrayOutputStream out, String s) {
        for (int i = 0; i < s.length(); i++) {
            out.write(s.charAt(i));
        }
    }

    private static void writeIntLE(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
        out.write((v >>> 16) & 0xFF);
        out.write((v >>> 24) & 0xFF);
    }

    private static void writeShortLE(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
    }
}

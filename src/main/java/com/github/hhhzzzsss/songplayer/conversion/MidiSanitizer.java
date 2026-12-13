package com.github.hhhzzzsss.songplayer.conversion;

import java.io.ByteArrayOutputStream;

/**
 * Rewrites a slightly malformed MIDI file into one that javax.sound.midi accepts.
 * Some files contain system messages that don't belong in a standard MIDI file (e.g. F3 xx or F0 xx
 * with a bogus length). Java rejects the whole file when it meets one; other players just skip them.
 * Only meta events and channel messages are kept; everything else is dropped (its delta time is preserved).
 */
public class MidiSanitizer {
    public static byte[] sanitize(byte[] d) {
        if (d.length < 14 || d[0] != 'M' || d[1] != 'T' || d[2] != 'h' || d[3] != 'd') return d;
        int hdrLen = readInt(d, 4);
        ByteArrayOutputStream out = new ByteArrayOutputStream(d.length);
        out.write(d, 0, 8 + hdrLen);
        int p = 8 + hdrLen;
        while (p + 8 <= d.length) {
            boolean isTrk = d[p] == 'M' && d[p + 1] == 'T' && d[p + 2] == 'r' && d[p + 3] == 'k';
            int len = readInt(d, p + 4);
            int start = p + 8;
            int end = (len < 0 || start + len > d.length) ? d.length : start + len;
            p = end;
            if (!isTrk) continue;
            byte[] track = sanitizeTrack(d, start, end);
            out.write('M'); out.write('T'); out.write('r'); out.write('k');
            writeInt(out, track.length);
            out.write(track, 0, track.length);
        }
        return out.toByteArray();
    }

    private static byte[] sanitizeTrack(byte[] d, int p, int end) {
        ByteArrayOutputStream t = new ByteArrayOutputStream();
        long pendingDelta = 0;
        int running = -1;
        boolean ended = false;
        try {
            while (p < end && !ended) {
                // delta time
                long delta = 0;
                int b;
                int n = 0;
                do {
                    b = d[p++] & 0xFF;
                    delta = (delta << 7) | (b & 0x7F);
                } while ((b & 0x80) != 0 && ++n < 4);
                pendingDelta += delta;

                int status = d[p] & 0xFF;
                if (status < 0x80) {
                    if (running < 0) break;
                    status = running; // running status: data byte follows directly
                } else {
                    p++;
                }

                if (status == 0xFF) {
                    int type = d[p++] & 0xFF;
                    int[] vl = readVarLen(d, p);
                    int mlen = vl[0];
                    p = vl[1];
                    if (mlen < 0 || p + mlen > end) break;
                    writeVarLen(t, pendingDelta); pendingDelta = 0;
                    t.write(0xFF); t.write(type); writeVarLen(t, mlen);
                    t.write(d, p, mlen);
                    p += mlen;
                    if (type == 0x2F) ended = true;
                    running = -1;
                } else if (status == 0xF0 || status == 0xF7) {
                    int[] vl = readVarLen(d, p);
                    int slen = vl[0];
                    int q = vl[1];
                    boolean valid = slen >= 0 && q + slen <= end
                            && (status == 0xF7 || (slen > 0 && (d[q + slen - 1] & 0xFF) == 0xF7));
                    if (valid) p = q + slen;
                    else p = p + 1; // bogus "sysex": it is really a status byte with one data byte
                    running = -1; // dropped
                } else if (status >= 0xF1) {
                    // system common / realtime messages are not allowed in files; skip their data bytes
                    if (status == 0xF2) p += 2;
                    else if (status == 0xF1 || status == 0xF3) p += 1;
                    running = -1;
                } else {
                    int dataLen = (status >= 0xC0 && status < 0xE0) ? 1 : 2;
                    if (p + dataLen > end) break;
                    writeVarLen(t, pendingDelta); pendingDelta = 0;
                    t.write(status);
                    for (int i = 0; i < dataLen; i++) t.write(d[p + i] & 0x7F);
                    p += dataLen;
                    running = status;
                }
            }
        } catch (ArrayIndexOutOfBoundsException ignored) {
        }
        if (!ended) {
            writeVarLen(t, pendingDelta);
            t.write(0xFF); t.write(0x2F); t.write(0);
        }
        return t.toByteArray();
    }

    private static int readInt(byte[] d, int p) {
        return ((d[p] & 0xFF) << 24) | ((d[p + 1] & 0xFF) << 16) | ((d[p + 2] & 0xFF) << 8) | (d[p + 3] & 0xFF);
    }

    private static void writeInt(ByteArrayOutputStream o, int v) {
        o.write(v >>> 24); o.write(v >>> 16); o.write(v >>> 8); o.write(v);
    }

    private static int[] readVarLen(byte[] d, int p) {
        int v = 0, b, n = 0;
        do {
            b = d[p++] & 0xFF;
            v = (v << 7) | (b & 0x7F);
        } while ((b & 0x80) != 0 && ++n < 4);
        return new int[]{v, p};
    }

    private static void writeVarLen(ByteArrayOutputStream o, long v) {
        byte[] buf = new byte[5];
        int i = 4;
        buf[i] = (byte) (v & 0x7F);
        while ((v >>= 7) > 0) {
            buf[--i] = (byte) (0x80 | (v & 0x7F));
        }
        o.write(buf, i, 5 - i);
    }
}

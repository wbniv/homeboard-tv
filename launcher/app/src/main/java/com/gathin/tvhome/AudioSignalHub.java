package com.gathin.tvhome;

import java.nio.ByteBuffer;
import java.util.concurrent.locks.ReentrantLock;

/** Shared, bounded observation of PCM. A busy reader drops visualization data, never audio. */
final class AudioSignalHub {
    static final AudioSignalHub INSTANCE = new AudioSignalHub();
    static final int CAPACITY = 16384;
    enum Source { HOMEBOARD, SYSTEM }
    private final ReentrantLock lock = new ReentrantLock();
    private final float[][] ring = new float[2][CAPACITY];
    private int cursor, count, rate, channels, encoding, generation;
    private long written, sequence;
    private volatile Source source = Source.HOMEBOARD;
    private volatile boolean playing;
    private volatile int viewers;
    private volatile int status = R.string.hb_scope_wait;
    volatile int epoch;
    volatile boolean beforeEq;
    void beforeEq(boolean value){beforeEq=value;clear();}
    volatile boolean foreground = true;
    static final class Frame {
        final float[][] samples = new float[2][CAPACITY];
        int count, rate, channels, generation, encoding, epoch;
        long written, sequence;
        boolean live;
        void clear() { count = 0; live = false; }
    }
    Source source() { return source; }
    int status() { return status; }
    synchronized void subscribe() { viewers++; }
    synchronized void unsubscribe() { if (viewers > 0) viewers--; if (viewers == 0) clear(); }
    int viewers() { return viewers; }
    void select(Source next) { lock.lock(); try { source = next; epoch++; clearLocked(); status = next == Source.SYSTEM ? R.string.hb_scope_enable : R.string.hb_scope_wait; } finally { lock.unlock(); } }
    void playing(boolean value) { playing = value; if (!value && source == Source.HOMEBOARD) clear(); }
    void stopped(Source owner, int message) { lock.lock(); try { if (source == owner) { epoch++; clearLocked(); status = message; } } finally { lock.unlock(); } }
    void clear() { lock.lock(); try { clearLocked(); } finally { lock.unlock(); } }
    private void clearLocked() { cursor = count = 0; written = 0; generation++; }

    /** PCM16 little-endian and PCM float only; ignores unsupported layouts without breaking playback. */
    void offer(Source owner, ByteBuffer data, int sampleRate, int channelCount, int pcmEncoding, long now) {
        if (SpikeProbe.enabled) SpikeProbe.observe(owner.name(), data, sampleRate, channelCount, pcmEncoding, now);
        if (!foreground || source != owner || viewers == 0 || owner == Source.HOMEBOARD && !playing || !lock.tryLock()) return;
        try {
            if (source != owner || viewers == 0) return;
            if (sampleRate < 8000 || sampleRate > 192000 || channelCount < 1 || channelCount > 2 || pcmEncoding != 2 && pcmEncoding != 4) {
                clearLocked(); status = R.string.hb_scope_format_unavailable; return;
            }
            if (rate != sampleRate || channels != channelCount || encoding != pcmEncoding) {
                clearLocked(); rate = sampleRate; channels = channelCount; encoding = pcmEncoding;
            }
            int bytes = pcmEncoding == 2 ? 2 : 4, stride = channelCount * bytes;
            int frames = data.remaining() / stride;
            // Limit even oversized decoder buffers to the newest bounded window.
            int start = data.position() + Math.max(0, frames - CAPACITY) * stride;
            for (int p = start; p + stride <= data.limit(); p += stride) {
                for (int ch = 0; ch < channelCount; ch++) {
                    int offset = p + ch * bytes;
                    int bits = (data.get(offset) & 255) | (data.get(offset + 1) & 255) << 8;
                    float v;
                    if (bytes == 2) v = (short) bits / 32768f;
                    else {
                        bits |= (data.get(offset + 2) & 255) << 16 | (data.get(offset + 3) & 255) << 24;
                        v = Float.intBitsToFloat(bits);
                        if (!Float.isFinite(v)) v = 0;
                    }
                    ring[ch][cursor] = v;
                }
                cursor = (cursor + 1) % CAPACITY; count = Math.min(Math.min(CAPACITY,rate), count + 1);
            }
            if (frames > 0) { written = now; sequence++; status = R.string.hb_scope_live; }
        } finally { lock.unlock(); }
    }

    /** Copies into a reusable per-view frame. No retained audio survives a stale/invalid source. */
    boolean read(Frame target, int millis, long now) {
        if (!lock.tryLock()) return false;
        try {
            target.epoch=epoch; target.generation = generation; target.rate = rate; target.channels = channels; target.encoding = encoding;
            target.written = written; target.sequence = sequence;
            target.live = foreground && count > 0 && now - written < 500_000_000L;
            target.count = target.live ? Math.min(count, rate * Math.max(20, Math.min(100, millis)) / 1000) : 0;
            for (int ch = 0; ch < channels; ch++) for (int i = 0; i < target.count; i++)
                target.samples[ch][i] = ring[ch][(cursor - target.count + i + CAPACITY) % CAPACITY];
            return true;
        } finally { lock.unlock(); }
    }
    static double peak(Frame frame, int channel) { double max = 0; for (int i=0;i<frame.count;i++) max=Math.max(max,Math.abs(frame.samples[channel][i])); return max; }
    static double rms(Frame frame, int channel) { double sum=0;for(int i=0;i<frame.count;i++) { double v=frame.samples[channel][i];sum+=v*v; }return frame.count==0?0:Math.sqrt(sum/frame.count); }
    static String db(double amplitude) { return amplitude <= 0 ? "−∞" : String.format(java.util.Locale.ROOT,"%.1f",20*Math.log10(amplitude)); }
    /** Min/max preserves impulses that a simple decimator would discard. */
    /** The channel number that asks {@link #envelope} for the mix of both channels, drawn as one lane. */
    static final int MONO = -1;
    static void envelope(Frame frame, int channel, int column, int columns, float[] result) {
        int start=column*frame.count/columns,end=Math.min(frame.count,Math.max(start+1,(column+1)*frame.count/columns));
        float min=Float.POSITIVE_INFINITY,max=Float.NEGATIVE_INFINITY;
        boolean mix=channel==MONO&&frame.channels>1;
        float[] first=frame.samples[Math.max(0,channel)],second=frame.samples[1];
        for(int i=start;i<end;i++){float v=mix?(first[i]+second[i])/2:first[i];min=Math.min(min,v);max=Math.max(max,v);}
        result[0]=min;result[1]=max;
    }
}

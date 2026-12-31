package net.programmierecke.radiodroid2.station.live.metadata.srm;

import android.os.SystemClock;
import androidx.media3.common.C;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.audio.TeeAudioProcessor;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.concurrent.locks.ReentrantLock;

/** A bounded, nonblocking PCM sink that arms only for an explicit SRM window. */
@UnstableApi
public final class SrmAudioTap implements TeeAudioProcessor.AudioBufferSink {
    public static final int SECONDS = 12;
    private final ReentrantLock lock = new ReentrantLock();
    private volatile boolean armed;
    private int rate, channels, encoding, count;
    private long start;
    private short[] pcm;
    private Window ready;

    public static final class Window {
        public final short[] pcm;
        public final int rate;
        public final long start, end;

        public Window(short[] pcm, int rate, long start) {
            this.pcm = pcm;
            this.rate = rate;
            this.start = start;
            this.end = start + SECONDS * 1000L;
        }
    }

    @Override public void flush(int sampleRateHz, int channelCount, int pcmEncoding) {
        cancel();
        rate = sampleRateHz;
        channels = channelCount;
        encoding = pcmEncoding;
    }

    /** Called by the service thread; allocation stays off Media3's audio thread. */
    public void arm() {
        lock.lock();
        try {
            if (armed || ready != null || rate < 8000 || rate > 192000
                    || channels <= 0 || encoding != C.ENCODING_PCM_16BIT) return;
            pcm = new short[rate * SECONDS];
            count = 0;
            armed = true;
        } finally {
            lock.unlock();
        }
    }

    @Override public void handleBuffer(ByteBuffer input) {
        if (!armed || !lock.tryLock()) return;
        try {
            if (!armed) return;
            input.order(ByteOrder.nativeOrder());
            if (count == 0) start = SystemClock.elapsedRealtime();
            while (input.remaining() >= channels * 2 && count < pcm.length) {
                int mono = 0;
                for (int i = 0; i < channels; i++) mono += input.getShort();
                pcm[count++] = (short) (mono / channels);
            }
            if (count == pcm.length) {
                ready = new Window(pcm, rate, start);
                pcm = null;
                armed = false;
            }
        } finally {
            lock.unlock();
        }
    }

    public Window take() {
        lock.lock();
        try {
            Window window = ready;
            ready = null;
            return window;
        } finally {
            lock.unlock();
        }
    }

    public void cancel() {
        lock.lock();
        try {
            armed = false;
            if (pcm != null) Arrays.fill(pcm, (short) 0);
            if (ready != null) Arrays.fill(ready.pcm, (short) 0);
            pcm = null;
            ready = null;
        } finally {
            lock.unlock();
        }
    }
}

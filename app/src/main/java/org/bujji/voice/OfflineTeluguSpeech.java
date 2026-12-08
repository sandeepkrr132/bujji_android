package org.bujji.voice;

import android.content.res.AssetManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.SystemClock;
import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OfflineStream;

import org.bujji.voice.core.OfflineSpeechTiming;

import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Foreground-only PCM capture and on-device Telugu inference. Never saves audio. */
final class OfflineTeluguSpeech {
    interface Listener {
        void ready();     // Fired before the ready beep; audio starts after the beep.
        void capturing();
        void captureEnded();
        void decoding();
        void busy();
        void result(String text); // Empty means no speech.
        void failure();
    }

    private static final int RATE = 16000;
    private static final int FRAME = RATE / 50;
    private static final int MAX_FRAMES = 400;
    private static final int MAX_SPOKEN_SAMPLES = RATE * 11 / 2;
    private static final int VOICE_FLOOR = 220;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final AssetManager assets;
    private OfflineRecognizer recognizer; // Accessed only on worker.
    private AtomicBoolean session;
    private final AtomicBoolean running = new AtomicBoolean();
    private boolean closed;

    OfflineTeluguSpeech(AssetManager assets) {
        this.assets = assets;
    }

    private boolean warmRequested;
    private volatile boolean firstDecodePrimed;

    boolean isFirstDecodePrimed() { return firstDecodePrimed; }

    /** Initializes the model and runs a silent first decode without opening the microphone. */
    void prewarm() {
        if (closed || warmRequested) return;
        warmRequested = true;
        worker.execute(() -> {
            try {
                prepare();
                // A listen already queued gets priority over optional warm-up work.
                if (!running.get()) primeFirstDecode();
            } catch (RuntimeException | LinkageError ignored) {
                // The first explicit listen reports an actionable error.
            }
        });
    }

    private void prepare() {
        if (recognizer == null) {
            OfflineRecognizerConfig config = new OfflineRecognizerConfig();
            config.getFeatConfig().setSampleRate(RATE);
            config.getFeatConfig().setFeatureDim(80);
            config.getModelConfig().getNemo().setModel("offline-speech/model.int8.onnx");
            config.getModelConfig().setTokens("offline-speech/tokens.txt");
            config.getModelConfig().setNumThreads(3);
            config.getModelConfig().setProvider("cpu");
            recognizer = new OfflineRecognizer(assets, config);
        }
    }

    private void primeFirstDecode() {
        OfflineStream stream = recognizer.createStream();
        try {
            // Synthetic, in-memory zero samples. No microphone, transcription or command dispatch.
            stream.acceptWaveform(new float[RATE / 2], RATE);
            recognizer.decode(stream);
            firstDecodePrimed = true;
        } finally {
            stream.release();
        }
    }

    void listen(Listener listener) {
        cancel();
        if (closed) return;
        if (!running.compareAndSet(false,true)) { listener.busy(); return; }
        AtomicBoolean cancelled = new AtomicBoolean();
        session = cancelled;
        worker.execute(() -> {
            try {
                if (cancelled.get()) return;
                prepare();
                if (cancelled.get()) return;
                float[] speech = record(cancelled, listener);
                if (cancelled.get()) return;
                listener.captureEnded();
                if (speech.length == 0) {
                    listener.result("");
                    return;
                }
                listener.decoding();
                OfflineStream stream = recognizer.createStream();
                String text;
                try {
                    stream.acceptWaveform(speech, RATE);
                    recognizer.decode(stream);
                    text = recognizer.getResult(stream).getText().trim();
                } finally {
                    stream.release();
                }
                if (!cancelled.get()) listener.result(text);
            } catch (RuntimeException | LinkageError error) {
                if (!cancelled.get()) listener.failure();
            } finally {
                running.set(false);
            }
        });
    }

    private static float[] record(AtomicBoolean cancelled, Listener listener) {
        int format = AudioFormat.ENCODING_PCM_16BIT;
        int channel = AudioFormat.CHANNEL_IN_MONO;
        int minimum = AudioRecord.getMinBufferSize(RATE, channel, format);
        if (minimum <= 0) throw new IllegalStateException("Unsupported microphone format");
        AudioRecord recorder = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                RATE, channel, format, Math.max(minimum, FRAME * 8));
        try {
            if (recorder.getState() != AudioRecord.STATE_INITIALIZED)
                throw new IllegalStateException("Microphone unavailable");
            if (cancelled.get()) return new float[0];
            listener.ready();
            SystemClock.sleep(165);
            if (cancelled.get()) return new float[0];
            recorder.startRecording();
            if (recorder.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
                throw new IllegalStateException("Microphone did not start");
            listener.capturing();
            long deadline = SystemClock.elapsedRealtime() + 8000;
            short[] frame = new short[FRAME];
            float[] pcm = new float[FRAME * MAX_FRAMES];
            int total = 0, first = -1, last = 0, attack = 0, voicedSamples = 0;
            while (!cancelled.get() && total + FRAME <= pcm.length &&
                    SystemClock.elapsedRealtime() < deadline) {
                int n = recorder.read(frame, 0, FRAME);
                if (n < 0) throw new IllegalStateException("Microphone read failed");
                if (n == 0) continue;
                long square = 0;
                for (int i = 0; i < n; i++) {
                    int sample = frame[i];
                    square += sample * sample;
                    pcm[total + i] = sample / 32768f;
                }
                total += n;
                if (square >= (long) VOICE_FLOOR * VOICE_FLOOR * n) {
                    if (first < 0) {
                        attack += n;
                        // Ignore single pops and taps before a command.
                        if (attack >= RATE * 3 / 50) {
                            first = Math.max(0, total - attack - RATE / 5);
                            voicedSamples = attack;
                            last = total;
                        }
                    } else {
                        last = total;
                        voicedSamples += n;
                    }
                } else if (first < 0) {
                    attack = 0;
                }
                if (first < 0 && total >= RATE * 4) break;
                if (first >= 0 && total - first >= MAX_SPOKEN_SAMPLES) break;
                if (first >= 0 && total > last) {
                    int tail = OfflineSpeechTiming.quietTailMillis(
                            (last - first) / (RATE / 1000), voicedSamples / (RATE / 1000));
                    if (total - last >= tail * (RATE / 1000)) break;
                }
            }
            if (first < 0 || voicedSamples < RATE / 10 || cancelled.get()) return new float[0];
            return Arrays.copyOfRange(pcm, first, Math.min(total, last + RATE / 5));
        } finally {
            try {
                if (recorder.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) recorder.stop();
            } finally {
                recorder.release();
            }
        }
    }

    void cancel() {
        if (session != null) session.set(true);
        session = null;
    }

    void close() {
        if (closed) return;
        cancel();
        closed = true;
        worker.execute(() -> {
            if (recognizer != null) recognizer.release();
            recognizer = null;
        });
        worker.shutdown();
    }
}

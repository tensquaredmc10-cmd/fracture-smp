package com.fracturesmp.client;

import com.fracturesmp.net.VoicePayload;
import io.github.givimad.whisperjni.WhisperContext;
import io.github.givimad.whisperjni.WhisperFullParams;
import io.github.givimad.whisperjni.WhisperJNI;
import io.github.givimad.whisperjni.WhisperSamplingStrategy;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.TargetDataLine;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Push-to-talk speech recognition that runs entirely on the player's own PC (whisper.cpp through whisper-jni).
 * Understands Thai, English and ~100 other languages; the text goes to the server, where fighters react to it.
 * The model (~190 MB) downloads once to config/fracture/voice/ the first time you talk.
 */
public final class VoiceInput {
    private VoiceInput() {}

    public enum State { IDLE, DOWNLOADING, LOADING, LISTENING, THINKING, ERROR }

    public static volatile State state = State.IDLE;
    public static volatile String status = "";
    public static volatile float progress = 0f;
    public static volatile String lastHeard = "";
    public static volatile long lastHeardAt = 0;
    public static volatile float level = 0f;

    private static final int RATE = 16000;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Fracture Voice");
        t.setDaemon(true);
        return t;
    });
    private static final AtomicBoolean recording = new AtomicBoolean(false);
    private static ByteArrayOutputStream buffer;
    private static TargetDataLine mic;
    private static WhisperJNI whisper;
    private static WhisperContext ctx;
    private static String model = "small-q5_1";
    private static String language = "auto";
    private static boolean enabled = true;

    // ------------------------------------------------------------------ settings

    static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("fracture").resolve("voice");
    }

    static void loadSettings() {
        Path f = FabricLoader.getInstance().getConfigDir().resolve("fracture-voice.properties");
        Properties p = new Properties();
        try {
            if (Files.exists(f)) try (InputStream in = Files.newInputStream(f)) {
                p.load(in);
            }
            enabled = Boolean.parseBoolean(p.getProperty("enabled", "true"));
            model = p.getProperty("model", "small-q5_1").trim();
            language = p.getProperty("language", "auto").trim();
            p.setProperty("enabled", String.valueOf(enabled));
            p.setProperty("model", model);
            p.setProperty("language", language);
            try (OutputStream out = Files.newOutputStream(f)) {
                p.store(out, "Untraceable SMP voice. model: tiny, base, small-q5_1 (default), medium-q5_0. language: auto, th, en, ...");
            }
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------ push to talk

    public static void press() {
        if (!enabled || recording.get()) return;
        if (state == State.DOWNLOADING || state == State.LOADING || state == State.THINKING) return;
        if (ctx == null) {
            prepare();
            return;
        }
        try {
            AudioFormat fmt = new AudioFormat(RATE, 16, 1, true, false);
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, fmt);
            mic = (TargetDataLine) AudioSystem.getLine(info);
            mic.open(fmt);
            mic.start();
        } catch (Exception e) {
            fail("No microphone found (" + e.getMessage() + ")");
            return;
        }
        buffer = new ByteArrayOutputStream();
        recording.set(true);
        state = State.LISTENING;
        Thread t = new Thread(() -> {
            byte[] chunk = new byte[3200];
            long start = System.currentTimeMillis();
            while (recording.get() && System.currentTimeMillis() - start < 15000) {
                int n = mic.read(chunk, 0, chunk.length);
                if (n <= 0) continue;
                buffer.write(chunk, 0, n);
                double sum = 0;
                for (int i = 0; i + 1 < n; i += 2) {
                    short s = (short) ((chunk[i] & 0xFF) | (chunk[i + 1] << 8));
                    sum += s * (double) s;
                }
                level = (float) Math.min(1.0, Math.sqrt(sum / Math.max(1, n / 2)) / 6000.0);
            }
            recording.set(false);
        }, "Fracture Mic");
        t.setDaemon(true);
        t.start();
    }

    public static void release() {
        if (!recording.getAndSet(false)) return;
        try {
            mic.stop();
            mic.close();
        } catch (Exception ignored) {
        }
        level = 0f;
        byte[] pcm = buffer.toByteArray();
        if (pcm.length < RATE * 2 * 3 / 10) { // under 0.3 s: a tap, not speech
            state = State.IDLE;
            return;
        }
        state = State.THINKING;
        WORKER.submit(() -> {
            try {
                String text = transcribe(pcm);
                state = State.IDLE;
                if (text.isEmpty()) return;
                lastHeard = text;
                lastHeardAt = System.currentTimeMillis();
                MinecraftClient.getInstance().execute(() -> {
                    if (ClientPlayNetworking.canSend(VoicePayload.ID)) ClientPlayNetworking.send(new VoicePayload(text, language));
                });
            } catch (Throwable e) {
                fail("Couldn't understand that (" + e.getMessage() + ")");
            }
        });
    }

    // ------------------------------------------------------------------ whisper

    private static void prepare() {
        WORKER.submit(() -> {
            try {
                Path file = dir().resolve("ggml-" + model + ".bin");
                if (!Files.exists(file)) download(file);
                state = State.LOADING;
                status = "Loading speech model...";
                WhisperJNI.loadLibrary();
                WhisperJNI.setLibraryLogger(null);
                whisper = new WhisperJNI();
                ctx = whisper.init(file);
                state = State.IDLE;
                status = "Voice ready. Hold the key and talk.";
                lastHeardAt = System.currentTimeMillis();
                lastHeard = "";
            } catch (Throwable e) {
                fail("Voice isn't available on this PC (" + e.getMessage() + ")");
            }
        });
    }

    private static void download(Path file) throws Exception {
        state = State.DOWNLOADING;
        status = "Downloading speech model (one time)...";
        Files.createDirectories(file.getParent());
        Path part = file.resolveSibling(file.getFileName() + ".part");
        HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.ALWAYS).build();
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-" + model + ".bin")).build();
        HttpResponse<InputStream> res = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
        if (res.statusCode() != 200) throw new IllegalStateException("download failed: HTTP " + res.statusCode());
        long total = res.headers().firstValueAsLong("content-length").orElse(-1);
        try (InputStream in = res.body(); OutputStream out = Files.newOutputStream(part)) {
            byte[] buf = new byte[1 << 16];
            long got = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                got += n;
                if (total > 0) progress = got / (float) total;
            }
        }
        Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
    }

    static String transcribe(byte[] pcm) {
        float[] samples = new float[pcm.length / 2];
        for (int i = 0; i < samples.length; i++) {
            short s = (short) ((pcm[2 * i] & 0xFF) | (pcm[2 * i + 1] << 8));
            samples[i] = s / 32768f;
        }
        WhisperFullParams params = new WhisperFullParams(WhisperSamplingStrategy.GREEDY);
        params.language = language;
        params.nThreads = Math.max(2, Math.min(8, Runtime.getRuntime().availableProcessors() - 1));
        params.printProgress = false;
        params.printTimestamps = false;
        params.printRealtime = false;
        params.noContext = true;
        params.translate = false;
        params.suppressNonSpeechTokens = true;
        int r = whisper.full(ctx, params, samples, samples.length);
        if (r != 0) throw new IllegalStateException("whisper error " + r);
        StringBuilder sb = new StringBuilder();
        int n = whisper.fullNSegments(ctx);
        for (int i = 0; i < n; i++) sb.append(whisper.fullGetSegmentText(ctx, i));
        return clean(sb.toString());
    }

    /** Drops the things whisper invents on silence ("[BLANK_AUDIO]", "(music)", "Thanks for watching"...). */
    static String clean(String s) {
        s = s.replaceAll("\\[[^\\]]*\\]", "").replaceAll("\\([^)]*\\)", "").replaceAll("\\*[^*]*\\*", "").trim();
        String l = s.toLowerCase();
        String[] junk = {"thanks for watching", "thank you for watching", "subscribe", "ขอบคุณที่รับชม", "ฝากกดติดตาม", "กดไลค์"};
        for (String j : junk) if (l.contains(j) && l.length() < j.length() + 12) return "";
        return s.length() > 200 ? s.substring(0, 200) : s;
    }

    private static void fail(String why) {
        state = State.ERROR;
        status = why;
        lastHeardAt = System.currentTimeMillis();
    }

    /** CI: load the native library and a tiny model, transcribe a second of silence. */
    public static String selfTest() {
        try {
            model = "tiny";
            Path file = dir().resolve("ggml-tiny.bin");
            if (!Files.exists(file)) download(file);
            WhisperJNI.loadLibrary();
            WhisperJNI.setLibraryLogger(null);
            whisper = new WhisperJNI();
            ctx = whisper.init(file);
            String out = transcribe(new byte[RATE * 2]);
            return "voice=ok text='" + out + "' thai_intent=" + com.fracturesmp.entity.BotChat.class.getSimpleName();
        } catch (Throwable e) {
            return "voice=FAIL " + e;
        }
    }

    public static void register() {
        loadSettings();
    }
}

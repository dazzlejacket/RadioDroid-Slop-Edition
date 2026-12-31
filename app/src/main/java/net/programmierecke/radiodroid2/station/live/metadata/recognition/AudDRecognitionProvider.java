package net.programmierecke.radiodroid2.station.live.metadata.recognition;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.live.metadata.srm.SrmConfirmation;

import org.json.JSONObject;

import java.io.IOException;
import java.util.Locale;

import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Modular music recognition provider for the official AudD REST API
 * ({@code https://api.audd.io/}).
 *
 * <p>Requires a user-supplied API token; no secret is bundled with the app.</p>
 */
public final class AudDRecognitionProvider implements MusicRecognitionProvider {

    public static final String ID = "audd";
    static final String ENDPOINT = "https://api.audd.io/";

    private final OkHttpClient client;
    private final String apiToken;
    private volatile Call inFlight;
    private volatile boolean cancelled;
    private volatile long retryAfterMs;

    public AudDRecognitionProvider(@NonNull OkHttpClient client, @Nullable String apiToken) {
        this.client = client;
        this.apiToken = apiToken == null ? "" : apiToken.trim();
    }

    @NonNull
    @Override
    public String getId() {
        return ID;
    }

    @NonNull
    @Override
    public String getDisplayName() {
        return "AudD";
    }

    @Override
    public boolean isConfigured() {
        return !apiToken.isEmpty();
    }

    @Nullable
    @Override
    public SrmConfirmation.Match recognize(@NonNull short[] pcm16Mono, int sampleRateHz) throws Exception {
        if (!isConfigured() || cancelled || !PcmWavEncoder.hasAudibleSignal(pcm16Mono)) {
            return null;
        }
        byte[] wav = PcmWavEncoder.encodeMono16BitWav(pcm16Mono, sampleRateHz);
        RequestBody body = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("api_token", apiToken)
                .addFormDataPart("file", "sample.wav",
                        RequestBody.create(wav, MediaType.get("audio/wav")))
                .build();
        Call call = client.newCall(new Request.Builder()
                .url(ENDPOINT)
                .post(body)
                .build());
        inFlight = call;
        if (cancelled) call.cancel();
        try (Response response = call.execute()) {
            ResponseBody payload = response.body();
            if (!response.isSuccessful() || payload == null) {
                if (response.code() == 429) {
                    retryAfterMs = 60_000L;
                }
                throw new IOException("AudD HTTP " + response.code());
            }
            return parseResponse(payload.string());
        } finally {
            inFlight = null;
        }
    }

    @Nullable
    public static SrmConfirmation.Match parseResponse(@Nullable String jsonBody) {
        if (jsonBody == null || jsonBody.trim().isEmpty()) {
            return null;
        }
        try {
            JSONObject root = new JSONObject(jsonBody);
            if (!"success".equalsIgnoreCase(root.optString("status", ""))) {
                return null;
            }
            JSONObject result = root.optJSONObject("result");
            if (result == null) {
                return null;
            }
            String artist = result.optString("artist", "").trim();
            String title = result.optString("title", "").trim();
            if (artist.isEmpty() || title.isEmpty()) {
                return null;
            }
            double offset = parseTimecodeSeconds(result.optString("timecode", "0:00"));
            String id = "audd:" + artist.toLowerCase(Locale.ROOT) + ":" + title.toLowerCase(Locale.ROOT);
            return new SrmConfirmation.Match(id, artist, title, offset);
        } catch (Exception ignored) {
            return null;
        }
    }

    static double parseTimecodeSeconds(@Nullable String tc) {
        if (tc == null || tc.trim().isEmpty()) return 0d;
        String[] parts = tc.trim().split(":");
        try {
            if (parts.length == 2) {
                return Integer.parseInt(parts[0]) * 60d + Double.parseDouble(parts[1]);
            }
            if (parts.length == 3) {
                return Integer.parseInt(parts[0]) * 3600d
                        + Integer.parseInt(parts[1]) * 60d
                        + Double.parseDouble(parts[2]);
            }
        } catch (NumberFormatException ignored) {
            return 0d;
        }
        return 0d;
    }

    @Override
    public long getRetryAfterMs() {
        return retryAfterMs;
    }

    @Override
    public void cancel() {
        cancelled = true;
        Call call = inFlight;
        if (call != null) call.cancel();
    }
}

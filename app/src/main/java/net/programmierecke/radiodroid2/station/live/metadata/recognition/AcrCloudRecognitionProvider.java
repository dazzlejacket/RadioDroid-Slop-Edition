package net.programmierecke.radiodroid2.station.live.metadata.recognition;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.live.metadata.srm.SrmConfirmation;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Modular music recognition provider for the official ACRCloud Identify v1
 * REST API ({@code https://<host>/v1/identify}).
 *
 * <p>Requires user-supplied host, access key, and access secret; no secret is
 * bundled with the app.</p>
 */
public final class AcrCloudRecognitionProvider implements MusicRecognitionProvider {

    public static final String ID = "acrcloud";
    private static final String HTTP_URI = "/v1/identify";
    private static final String DATA_TYPE = "audio";
    private static final String SIGNATURE_VERSION = "1";

    private final OkHttpClient client;
    private final String host;
    private final String accessKey;
    private final String accessSecret;
    private volatile Call inFlight;
    private volatile boolean cancelled;
    private volatile long retryAfterMs;

    public AcrCloudRecognitionProvider(@NonNull OkHttpClient client,
                                       @Nullable String host,
                                       @Nullable String accessKey,
                                       @Nullable String accessSecret) {
        this.client = client;
        this.host = cleanHost(host);
        this.accessKey = accessKey == null ? "" : accessKey.trim();
        this.accessSecret = accessSecret == null ? "" : accessSecret.trim();
    }

    @NonNull
    @Override
    public String getId() {
        return ID;
    }

    @NonNull
    @Override
    public String getDisplayName() {
        return "ACRCloud";
    }

    @Override
    public boolean isConfigured() {
        return !host.isEmpty() && !accessKey.isEmpty() && !accessSecret.isEmpty();
    }

    @Nullable
    @Override
    public SrmConfirmation.Match recognize(@NonNull short[] pcm16Mono, int sampleRateHz) throws Exception {
        if (!isConfigured() || cancelled || !PcmWavEncoder.hasAudibleSignal(pcm16Mono)) {
            return null;
        }
        byte[] wav = PcmWavEncoder.encodeMono16BitWav(pcm16Mono, sampleRateHz);
        String timestamp = String.valueOf(System.currentTimeMillis() / 1000L);
        String signature = sign("POST", HTTP_URI, accessKey, DATA_TYPE, SIGNATURE_VERSION, timestamp, accessSecret);

        RequestBody body = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("access_key", accessKey)
                .addFormDataPart("sample_bytes", String.valueOf(wav.length))
                .addFormDataPart("timestamp", timestamp)
                .addFormDataPart("signature", signature)
                .addFormDataPart("data_type", DATA_TYPE)
                .addFormDataPart("signature_version", SIGNATURE_VERSION)
                .addFormDataPart("sample", "sample.wav",
                        RequestBody.create(wav, MediaType.get("audio/wav")))
                .build();

        Call call = client.newCall(new Request.Builder()
                .url("https://" + host + HTTP_URI)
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
                throw new IOException("ACRCloud HTTP " + response.code());
            }
            return parseResponse(payload.string());
        } finally {
            inFlight = null;
        }
    }

    @NonNull
    public static String sign(@NonNull String method,
                              @NonNull String uri,
                              @NonNull String accessKey,
                              @NonNull String dataType,
                              @NonNull String sigVersion,
                              @NonNull String timestamp,
                              @NonNull String accessSecret) throws Exception {
        String stringToSign = method + "\n" + uri + "\n" + accessKey + "\n"
                + dataType + "\n" + sigVersion + "\n" + timestamp;
        Mac mac = Mac.getInstance("HmacSHA1");
        mac.init(new SecretKeySpec(accessSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
        byte[] raw = mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8));
        return encodeBase64(raw);
    }

    @Nullable
    public static SrmConfirmation.Match parseResponse(@Nullable String jsonBody) {
        if (jsonBody == null || jsonBody.trim().isEmpty()) {
            return null;
        }
        try {
            JSONObject root = new JSONObject(jsonBody);
            JSONObject status = root.optJSONObject("status");
            if (status == null || status.optInt("code", -1) != 0) {
                return null;
            }
            JSONObject metadata = root.optJSONObject("metadata");
            if (metadata == null) return null;
            JSONArray music = metadata.optJSONArray("music");
            if (music == null || music.length() == 0) return null;
            JSONObject first = music.optJSONObject(0);
            if (first == null) return null;

            String title = first.optString("title", "").trim();
            String acrid = first.optString("acrid", "").trim();
            String artist = "";
            JSONArray artists = first.optJSONArray("artists");
            if (artists != null && artists.length() > 0) {
                JSONObject a0 = artists.optJSONObject(0);
                if (a0 != null) {
                    artist = a0.optString("name", "").trim();
                }
            }
            if (title.isEmpty() || artist.isEmpty()) {
                return null;
            }
            double offsetSec = Math.max(0d, first.optDouble("play_offset_ms", 0d) / 1000d);
            String id = acrid.isEmpty() ? ("acr:" + artist + ":" + title) : ("acr:" + acrid);
            return new SrmConfirmation.Match(id, artist, title, offsetSec);
        } catch (Exception ignored) {
            return null;
        }
    }

    @NonNull
    private static String cleanHost(@Nullable String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.startsWith("https://")) s = s.substring(8);
        else if (s.startsWith("http://")) s = s.substring(7);
        int slash = s.indexOf('/');
        if (slash >= 0) s = s.substring(0, slash);
        return s.trim();
    }

    /** Pure-Java RFC 4648 Base64 encoder (works in JVM unit tests and Android API 23+). */
    @NonNull
    private static String encodeBase64(@NonNull byte[] data) {
        final char[] alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();
        StringBuilder sb = new StringBuilder(((data.length + 2) / 3) * 4);
        int i = 0;
        while (i < data.length) {
            int b0 = data[i++] & 0xFF;
            int b1 = i < data.length ? (data[i++] & 0xFF) : -1;
            int b2 = i < data.length ? (data[i++] & 0xFF) : -1;
            sb.append(alphabet[b0 >>> 2]);
            sb.append(alphabet[((b0 & 0x03) << 4) | (b1 >= 0 ? (b1 >>> 4) : 0)]);
            sb.append(b1 >= 0 ? alphabet[((b1 & 0x0F) << 2) | (b2 >= 0 ? (b2 >>> 6) : 0)] : '=');
            sb.append(b2 >= 0 ? alphabet[b2 & 0x3F] : '=');
        }
        return sb.toString();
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

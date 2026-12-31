package net.programmierecke.radiodroid2.station.live.metadata.recognition;

import net.programmierecke.radiodroid2.station.live.metadata.srm.SrmConfirmation;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MusicRecognitionResilienceTest {

    private static short[] audiblePcm() {
        short[] pcm = new short[1600];
        for (int i = 0; i < pcm.length; i++) {
            pcm[i] = (short) ((i % 2 == 0) ? 2000 : -2000);
        }
        return pcm;
    }

    @Test
    void wavEncoderProducesValidRiffHeaderAndDetectsSilence() {
        assertFalse(PcmWavEncoder.hasAudibleSignal(new short[100]));
        short[] pcm = audiblePcm();
        assertTrue(PcmWavEncoder.hasAudibleSignal(pcm));
        byte[] wav = PcmWavEncoder.encodeMono16BitWav(pcm, 16000);
        assertEquals(44 + pcm.length * 2, wav.length);
        assertEquals('R', wav[0]);
        assertEquals('I', wav[1]);
        assertEquals('F', wav[2]);
        assertEquals('F', wav[3]);
        assertEquals('W', wav[8]);
        assertEquals('A', wav[9]);
        assertEquals('V', wav[10]);
        assertEquals('E', wav[11]);
    }

    @Test
    void audDAndAcrCloudParseOfficialResponses() throws Exception {
        String auddJson = "{\"status\":\"success\",\"result\":{\"artist\":\"The Replacements\","
                + "\"title\":\"Bastards of Young\",\"timecode\":\"01:25\"}}";
        SrmConfirmation.Match audd = AudDRecognitionProvider.parseResponse(auddJson);
        assertNotNull(audd);
        assertEquals("The Replacements", audd.artist);
        assertEquals("Bastards of Young", audd.title);
        assertEquals(85d, audd.offsetSeconds, 0.01d);

        String acrJson = "{\"status\":{\"code\":0,\"msg\":\"Success\"},\"metadata\":{\"music\":[{"
                + "\"acrid\":\"abc123\",\"title\":\"Left of the Dial\",\"play_offset_ms\":42500,"
                + "\"artists\":[{\"name\":\"The Replacements\"}]}]}}";
        SrmConfirmation.Match acr = AcrCloudRecognitionProvider.parseResponse(acrJson);
        assertNotNull(acr);
        assertEquals("The Replacements", acr.artist);
        assertEquals("Left of the Dial", acr.title);
        assertEquals(42.5d, acr.offsetSeconds, 0.01d);

        String sig = AcrCloudRecognitionProvider.sign("POST", "/v1/identify", "key", "audio", "1", "1700000000", "secret");
        assertFalse(sig.isEmpty());
    }

    @Test
    void shazamKitProviderDegradesCleanlyWhenProprietarySdkNotBundled() {
        ShazamKitRecognitionProvider withoutSdk = new ShazamKitRecognitionProvider("jwt-token", false);
        assertFalse(withoutSdk.isConfigured());
        ShazamKitRecognitionProvider withoutToken = new ShazamKitRecognitionProvider("", true);
        assertFalse(withoutToken.isConfigured());
    }

    @Test
    void managerIsolatesProviderFailuresAndFallsThroughWithoutEverThrowing() {
        MusicRecognitionProvider throwingIo = new MusicRecognitionProvider() {
            @Override public String getId() { return "audd"; }
            @Override public String getDisplayName() { return "AudD"; }
            @Override public boolean isConfigured() { return true; }
            @Override public SrmConfirmation.Match recognize(short[] pcm, int rate) throws Exception {
                throw new IOException("503 Service Unavailable");
            }
            @Override public void cancel() {}
        };
        MusicRecognitionProvider throwingLinkage = new MusicRecognitionProvider() {
            @Override public String getId() { return "songrec"; }
            @Override public String getDisplayName() { return "SongRec"; }
            @Override public boolean isConfigured() { return true; }
            @Override public SrmConfirmation.Match recognize(short[] pcm, int rate) {
                throw new UnsatisfiedLinkError("native lib missing");
            }
            @Override public void cancel() {}
        };
        MusicRecognitionProvider healthyAcr = new MusicRecognitionProvider() {
            @Override public String getId() { return "acrcloud"; }
            @Override public String getDisplayName() { return "ACRCloud"; }
            @Override public boolean isConfigured() { return true; }
            @Override public SrmConfirmation.Match recognize(short[] pcm, int rate) {
                return new SrmConfirmation.Match("acr:1", "Allen Toussaint", "Southern Nights", 12.0);
            }
            @Override public void cancel() {}
        };

        MusicRecognitionManager manager = new MusicRecognitionManager(
                Arrays.asList(throwingIo, throwingLinkage, healthyAcr));
        short[] pcm = audiblePcm();
        MusicRecognitionManager.Outcome outcome = manager.recognize(pcm, 16000, 100_000L);

        assertNotNull(outcome.match);
        assertEquals("acrcloud", outcome.matchedProviderId);
        assertEquals("Allen Toussaint", outcome.match.artist);
        assertEquals(2, outcome.errors.size());
        assertTrue(manager.isCoolingDown("audd", 105_000L));
        assertTrue(manager.isCoolingDown("songrec", 105_000L));
        assertFalse(manager.isCoolingDown("acrcloud", 105_000L));
        // PCM buffer must be zeroed after recognition.
        for (short s : pcm) {
            assertEquals(0, s);
        }
    }

    @Test
    void managerHandlesAllProvidersFailingWithoutThrowing() {
        MusicRecognitionProvider broken = new MusicRecognitionProvider() {
            @Override public String getId() { return "broken"; }
            @Override public String getDisplayName() { return "Broken"; }
            @Override public boolean isConfigured() { return true; }
            @Override public SrmConfirmation.Match recognize(short[] pcm, int rate) {
                throw new RuntimeException("boom");
            }
            @Override public void cancel() {}
        };
        MusicRecognitionManager manager = new MusicRecognitionManager(Collections.singletonList(broken));
        MusicRecognitionManager.Outcome outcome = manager.recognize(audiblePcm(), 16000, 10_000L);
        assertNull(outcome.match);
        assertTrue(outcome.allFailed());
        assertTrue(outcome.suggestedRetryAfterMs >= 10_000L);
    }
}

package net.programmierecke.radiodroid2.station.live.metadata.recognition;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.live.metadata.srm.SrmConfirmation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Fault-isolated orchestrator for modular music recognition providers.
 *
 * <p>Guarantees:</p>
 * <ul>
 *   <li>Providers can be enabled and configured independently.</li>
 *   <li>Each provider has its own exponential backoff / circuit breaker.</li>
 *   <li>Any {@link Throwable} (network error, HTTP 429/5xx, malformed JSON,
 *       or {@link LinkageError}) from one provider is caught, recorded, and
 *       isolated — falling through to the next enabled provider.</li>
 *   <li>{@link #recognize} NEVER throws, ensuring playback and recording can
 *       NEVER stop because a recognition provider fails.</li>
 * </ul>
 */
public final class MusicRecognitionManager {

    public static final class ProviderError {
        @NonNull public final String providerId;
        @NonNull public final String reason;

        public ProviderError(@NonNull String providerId, @NonNull String reason) {
            this.providerId = providerId;
            this.reason = reason;
        }
    }

    public static final class Outcome {
        @Nullable public final SrmConfirmation.Match match;
        @NonNull public final String matchedProviderId;
        @NonNull public final List<ProviderError> errors;
        public final long suggestedRetryAfterMs;

        public Outcome(@Nullable SrmConfirmation.Match match,
                       @NonNull String matchedProviderId,
                       @NonNull List<ProviderError> errors,
                       long suggestedRetryAfterMs) {
            this.match = match;
            this.matchedProviderId = matchedProviderId;
            this.errors = Collections.unmodifiableList(errors);
            this.suggestedRetryAfterMs = suggestedRetryAfterMs;
        }

        public boolean allFailed() {
            return match == null && !errors.isEmpty();
        }
    }

    private static final class CircuitState {
        int consecutiveFailures;
        long cooldownUntilMs;
    }

    private static final long BASE_BACKOFF_MS = 10_000L;
    private static final long MAX_BACKOFF_MS = 300_000L;

    private final List<MusicRecognitionProvider> providers;
    private final Map<String, CircuitState> circuits = new LinkedHashMap<>();
    private volatile MusicRecognitionProvider activeProvider;
    private volatile boolean cancelled;

    public MusicRecognitionManager(@NonNull List<MusicRecognitionProvider> providers) {
        this.providers = Collections.unmodifiableList(new ArrayList<>(providers));
    }

    @NonNull
    public Outcome recognize(@NonNull short[] pcm16Mono, int sampleRateHz, long nowMs) {
        List<ProviderError> errors = new ArrayList<>();
        long maxRetryAfter = 0L;
        try {
            if (cancelled || pcm16Mono.length == 0 || !PcmWavEncoder.hasAudibleSignal(pcm16Mono)) {
                return new Outcome(null, "", errors, 0L);
            }
            for (MusicRecognitionProvider provider : providers) {
                if (cancelled) break;
                if (provider == null || !provider.isConfigured()) continue;
                if (isCoolingDown(provider.getId(), nowMs)) continue;

                activeProvider = provider;
                try {
                    SrmConfirmation.Match match = provider.recognize(pcm16Mono, sampleRateHz);
                    recordSuccess(provider.getId());
                    if (match != null) {
                        return new Outcome(match, provider.getId(), errors, 0L);
                    }
                } catch (Throwable failure) {
                    long retryAfter = 0L;
                    try {
                        retryAfter = provider.getRetryAfterMs();
                    } catch (Throwable ignored) {
                    }
                    long backoff = recordFailure(provider.getId(), nowMs, retryAfter);
                    if (backoff > maxRetryAfter) {
                        maxRetryAfter = backoff;
                    }
                    errors.add(new ProviderError(provider.getId(), failure.getClass().getSimpleName()));
                } finally {
                    activeProvider = null;
                }
            }
            return new Outcome(null, "", errors, maxRetryAfter);
        } catch (Throwable guard) {
            errors.add(new ProviderError("manager", guard.getClass().getSimpleName()));
            return new Outcome(null, "", errors, BASE_BACKOFF_MS);
        } finally {
            Arrays.fill(pcm16Mono, (short) 0);
        }
    }

    public void cancel() {
        cancelled = true;
        MusicRecognitionProvider p = activeProvider;
        if (p != null) {
            try {
                p.cancel();
            } catch (Throwable ignored) {
            }
        }
    }

    public synchronized boolean isCoolingDown(@NonNull String providerId, long nowMs) {
        CircuitState state = circuits.get(providerId);
        return state != null && nowMs < state.cooldownUntilMs;
    }

    public synchronized int failureCount(@NonNull String providerId) {
        CircuitState state = circuits.get(providerId);
        return state == null ? 0 : state.consecutiveFailures;
    }

    private synchronized void recordSuccess(@NonNull String providerId) {
        CircuitState state = circuits.get(providerId);
        if (state != null) {
            state.consecutiveFailures = 0;
            state.cooldownUntilMs = 0L;
        }
    }

    private synchronized long recordFailure(@NonNull String providerId, long nowMs, long retryAfterMs) {
        CircuitState state = circuits.get(providerId);
        if (state == null) {
            state = new CircuitState();
            circuits.put(providerId, state);
        }
        state.consecutiveFailures = Math.min(6, state.consecutiveFailures + 1);
        long expBackoff = Math.min(MAX_BACKOFF_MS, BASE_BACKOFF_MS << Math.min(5, state.consecutiveFailures - 1));
        long wait = Math.max(expBackoff, Math.max(0L, retryAfterMs));
        state.cooldownUntilMs = nowMs + wait;
        return wait;
    }
}

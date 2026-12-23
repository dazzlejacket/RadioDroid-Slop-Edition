package net.programmierecke.radiodroid2.players.exoplayer;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.DefaultAudioSink;
import androidx.media3.exoplayer.audio.TeeAudioProcessor;
import net.programmierecke.radiodroid2.station.live.metadata.srm.SrmAudioTap;

@UnstableApi
public final class SrmRenderersFactory extends DefaultRenderersFactory {
    private final SrmAudioTap tap;

    public SrmRenderersFactory(Context context, SrmAudioTap tap) {
        super(context);
        this.tap = tap;
    }

    @Override protected AudioSink buildAudioSink(@NonNull Context context, boolean enableFloatOutput,
                                                  boolean enableAudioOutputPlaybackParameters) {
        return new DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParameters)
                .setAudioProcessorChain(new DefaultAudioSink.DefaultAudioProcessorChain(new TeeAudioProcessor(tap)))
                .build();
    }
}

package com.gathin.tvhome;

import androidx.media3.common.audio.BaseAudioProcessor;
import java.nio.ByteBuffer;

/** Read-only shared tap; output bytes are unchanged. Lives with the service, not a card. */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class ScopeAudioProcessor extends BaseAudioProcessor {
    private final AudioSignalHub hub;
    ScopeAudioProcessor(AudioSignalHub hub) { this.hub=hub; }
    @Override public AudioFormat onConfigure(AudioFormat format) { return format; }
    @Override public void queueInput(ByteBuffer input) {
        if (!input.hasRemaining()) return;
        if(!hub.beforeEq)hub.offer(AudioSignalHub.Source.HOMEBOARD,input,inputAudioFormat.sampleRate,inputAudioFormat.channelCount,inputAudioFormat.encoding,System.nanoTime());
        replaceOutputBuffer(input.remaining()).put(input).flip();
    }
    @Override protected void onFlush() { if(hub.source()==AudioSignalHub.Source.HOMEBOARD)hub.clear(); }
    @Override protected void onReset() { if(hub.source()==AudioSignalHub.Source.HOMEBOARD)hub.clear(); }
}

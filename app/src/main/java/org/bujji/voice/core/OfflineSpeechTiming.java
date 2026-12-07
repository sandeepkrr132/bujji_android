package org.bujji.voice.core;

/** Rules for ending an offline microphone turn without clipping an early pause. */
public final class OfflineSpeechTiming {
    private OfflineSpeechTiming() {}

    public static int quietTailMillis(long phraseMillis, long voicedMillis) {
        // An early quiet gap may separate the first name from the rest.
        return phraseMillis >= 1600 && voicedMillis >= 360 ? 650 : 800;
    }
}

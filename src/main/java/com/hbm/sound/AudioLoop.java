package com.hbm.sound;

import org.jspecify.annotations.Nullable;

/** A real machine-owned loop whose existing wrapper is maintained by the shared native audio lifecycle. */
public interface AudioLoop {
    @Nullable AudioWrapper getAudioLoop();
    void setAudioLoop(@Nullable AudioWrapper audio);
    @Nullable AudioWrapper createAudioLoop();
    float getVolume(float volume);

    /**
     * Recovers {@code stopped}, a loop the sound engine dropped while the machine still wants it: by default a fresh
     * loop from {@link #createAudioLoop}. A machine whose loop opens with a cue that must not replay on every
     * recovery restarts the same wrapper instead.
     */
    default @Nullable AudioWrapper rebootAudio(AudioWrapper stopped) {
        stopped.stopSound();
        AudioWrapper audio = createAudioLoop();
        if (audio != null) audio.startSound();
        return audio;
    }
    default void audioLoop(boolean running, float volume) {
        setAudioLoop(MachineAudio.tick(this, getAudioLoop(), running, volume, 0F, false));
    }
    default void audioLoop(boolean running, float volume, float pitch) {
        setAudioLoop(MachineAudio.tick(this, getAudioLoop(), running, volume, pitch, true));
    }
}

/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2027 RK_01/RaphiMC and contributors
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.viaversion.viafabricplus.bedrock.appearance;

import net.minecraft.client.Minecraft;
import net.raphimc.viabedrock.api.model.CustomMusic;
import net.raphimc.viabedrock.api.model.SoundPlaybackMessage;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Plays the server's custom music queue on the music channel. Core's {@link CustomMusic.Queue} decides what plays;
 * this class turns its effects into native sound requests and reports when a track ends.
 */
public final class BedrockCustomMusic {

    private static final CustomMusic.Queue QUEUE = new CustomMusic.Queue();
    private static final Map<String, String> FALLBACKS = new HashMap<>();
    private static Playback playing;
    private static CustomMusic.Track pending;
    private static long pendingAt;

    private BedrockCustomMusic() {
    }

    static synchronized void accept(final SoundPlaybackMessage.Music music) {
        final CustomMusic.Track track = music.command().track();
        if (track != null) {
            FALLBACKS.put(track.name(), music.fallback());
        }
        apply(QUEUE.accept(music.command(), playing != null || ambientMusicPlaying()));
    }

    /** Whether custom music owns the music channel, so ambient Java music must stay silent. */
    public static synchronized boolean active() {
        return QUEUE.active();
    }

    static synchronized void tick() {
        if (pending == null || System.nanoTime() - pendingAt < 0) {
            return;
        }
        final CustomMusic.Track track = pending;
        pending = null;
        start(track);
    }

    /**
     * Java stops every sound when the level changes. Keep the queue and start its current track again from the
     * beginning; the native client keeps one music manager across levels.
     */
    static synchronized void restart() {
        playing = null;
        if (pending == null && QUEUE.current() != null) {
            pending = QUEUE.current();
            pendingAt = System.nanoTime();
        }
    }

    static synchronized void clear() {
        QUEUE.clear();
        FALLBACKS.clear();
        playing = null;
        pending = null;
    }

    private static synchronized void ended(final Playback playback) {
        if (playback != playing) {
            return;
        }
        playing = null;
        final CustomMusic.Track current = QUEUE.current();
        // A looping request has no natural end. If it failed or another command stopped it, the native queue keeps
        // the looping entry current instead of advancing, so retrying would only repeat the failure.
        if (current == null || current.loop()) {
            return;
        }
        apply(QUEUE.finished());
    }

    private static void apply(final List<CustomMusic.Effect> effects) {
        for (final CustomMusic.Effect effect : effects) {
            if (effect instanceof CustomMusic.FadeOut fadeOut) {
                playing = null;
                pending = null;
                BedrockSoundPlayback.fadeOutMusic(fadeOut.seconds());
                // Java's ambient music manager has no fade for an outside request; stop it at once.
                Minecraft.getInstance().getMusicManager().stopPlaying();
            } else if (effect instanceof CustomMusic.Start start) {
                if (start.delaySeconds() > 0) {
                    pending = start.track();
                    pendingAt = System.nanoTime() + (long) (start.delaySeconds() * 1_000_000_000D);
                } else {
                    pending = null;
                    start(start.track());
                }
            } else if (effect instanceof CustomMusic.SetVolume volume && playing != null) {
                BedrockSoundPlayback.setMusicVolume(playing.request, volume.volume());
            }
        }
    }

    private static void start(final CustomMusic.Track track) {
        final Minecraft minecraft = Minecraft.getInstance();
        minecraft.getMusicManager().stopPlaying();
        // Set the token first: a failed load can end the request before playMusic returns.
        final Playback playback = new Playback();
        playing = playback;
        playback.request = BedrockSoundPlayback.playMusic(track, FALLBACKS.getOrDefault(track.name(), ""),
                () -> minecraft.execute(() -> ended(playback)));
    }

    private static boolean ambientMusicPlaying() {
        return Minecraft.getInstance().getMusicManager().getCurrentMusicTranslationKey() != null;
    }

    private static final class Playback {
        private Object request;
    }

}

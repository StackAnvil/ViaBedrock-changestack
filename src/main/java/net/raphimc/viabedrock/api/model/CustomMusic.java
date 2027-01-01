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
package net.raphimc.viabedrock.api.model;

import net.pistonmaster.stackanvil.audio.Music;

import com.viaversion.nbt.tag.ByteTag;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.FloatTag;
import com.viaversion.nbt.tag.StringTag;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.LevelEvent;

import java.util.List;

/**
 * Bedrock custom music, as sent by the /music command and the script music API.
 * <p>
 * The server sends LevelEventGenericPacket events 1900 to 1903. The client keeps a queue whose front entry is the
 * current track. {@link Queue} reproduces that queue; the client integration plays its effects on the music channel.
 */
public final class CustomMusic {

    /** The client accepts a stop fade of at most ten seconds. */
    public static final float MAX_STOP_FADE_SECONDS = Music.MAX_STOP_FADE_SECONDS;

    private CustomMusic() {
    }

    public enum Action {
        QUEUE, PLAY, STOP, SET_VOLUME
    }

    public record Track(String name, float volume, float fadeSeconds, boolean loop) {
    }

    /**
     * One custom music event. {@code track} is present for queue and play, {@code fadeSeconds} for stop and
     * {@code volume} for set volume.
     */
    public record Command(Action action, Track track, float fadeSeconds, float volume) {

        /**
         * Reads the event data like the native client: queue and play need all four values, stop needs the fade and
         * set volume needs the volume. A missing value or a value of another tag type drops the event.
         *
         * @return the command, or {@code null} if the client ignores the event
         */
        public static Command read(final LevelEvent event, final CompoundTag data) {
            final StringTag trackName = data.getStringTag("trackName");
            final FloatTag volume = data.getFloatTag("volume");
            final FloatTag fadeSeconds = data.getFloatTag("fadeSeconds");
            final ByteTag repeatMode = data.getByteTag("repeatMode");
            return switch (event) {
                case QueueCustomMusic, PlayCustomMusic -> {
                    if (trackName == null || volume == null || fadeSeconds == null || repeatMode == null) {
                        yield null;
                    }
                    final Track track = new Track(trackName.getValue(), volume.asFloat(), fadeSeconds.asFloat(), repeatMode.asByte() == 1);
                    yield new Command(event == LevelEvent.QueueCustomMusic ? Action.QUEUE : Action.PLAY, track, track.fadeSeconds(), track.volume());
                }
                case StopCustomMusic -> fadeSeconds == null ? null : new Command(Action.STOP, null, fadeSeconds.asFloat(), 0F);
                case SetMusicVolume -> volume == null ? null : new Command(Action.SET_VOLUME, null, 0F, volume.asFloat());
                default -> null;
            };
        }

    }

    /** Something the music channel must do after a queue change. */
    public sealed interface Effect permits Start, FadeOut, SetVolume {
    }

    /** Start {@code track} after {@code delaySeconds}. */
    public record Start(Track track, float delaySeconds) implements Effect {
    }

    /** Fade the playing music to silence over {@code seconds}, then stop it. */
    public record FadeOut(float seconds) implements Effect {
    }

    /** Set the volume of the playing custom track. */
    public record SetVolume(float volume) implements Effect {
    }

    /** The client's custom music queue. Its first entry is the current track. */
    public static final class Queue {

        private final Music.Queue queue = new Music.Queue();

        public List<Effect> accept(final Command command, final boolean musicPlaying) {
            final Track track = command.track();
            final Music.Track value = track == null ? null : new Music.Track(track.name(), track.volume(), track.fadeSeconds(), track.loop());
            return effects(this.queue.accept(new Music.Command(Music.Action.valueOf(command.action().name()), value, command.fadeSeconds(), command.volume()), musicPlaying));
        }

        public List<Effect> finished() {
            return effects(this.queue.finished());
        }

        public boolean active() {
            return this.queue.active();
        }

        public int size() {
            return this.queue.size();
        }

        public Track current() {
            return convert(this.queue.current());
        }

        public void clear() {
            this.queue.clear();
        }

        private static Track convert(final Music.Track track) {
            return track == null ? null : new Track(track.name(), track.volume(), track.fadeSeconds(), track.loop());
        }

        private static List<Effect> effects(final List<Music.Effect> values) {
            return values.stream().<Effect>map(effect -> switch (effect) {
                case Music.Start start -> new Start(convert(start.track()), start.delaySeconds());
                case Music.FadeOut fade -> new FadeOut(fade.seconds());
                case Music.SetVolume volume -> new SetVolume(volume.volume());
            }).toList();
        }

    }

}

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

import net.pistonmaster.stackanvil.audio.PlaybackClock;

import net.pistonmaster.stackanvil.audio.BedrockSoundEnvelope;

import net.pistonmaster.stackanvil.audio.PlaybackSchedule;

import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.mojang.blaze3d.audio.Channel;
import com.mojang.blaze3d.audio.Library;
import com.mojang.blaze3d.audio.SoundBuffer;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockChannelAccess;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockSoundEngine;
import com.viaversion.viafabricplus.bedrock.injection.mixin.features.sound.MixinBedrockChannel;
import com.viaversion.viafabricplus.bedrock.injection.mixin.features.sound.MixinBedrockSoundManager;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.raphimc.viabedrock.api.model.CustomMusic;
import net.raphimc.viabedrock.api.model.SoundPlaybackMessage;
import net.raphimc.viabedrock.api.model.SoundListenerRange;
import net.raphimc.viabedrock.protocol.model.PlaySound;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.model.SoundUpdate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;

import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/** Bedrock PCM channels in the client's existing audio device and listener. */
public final class BedrockSoundPlayback {

    private static final long MAX_ACTIVE_PCM_BYTES = 128L * 1024 * 1024;
    private static final Map<String, SoundSource> CATEGORIES = Map.of(
            "ambient", SoundSource.AMBIENT, "block", SoundSource.BLOCKS,
            "hostile", SoundSource.HOSTILE, "neutral", SoundSource.NEUTRAL,
            "player", SoundSource.PLAYERS, "record", SoundSource.RECORDS,
            "weather", SoundSource.WEATHER, "music", SoundSource.MUSIC, "ui", SoundSource.MASTER);
    private static final Map<SoundEngine, State> STATES = new ConcurrentHashMap<>();
    private static final ExecutorService DECODER = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("Bedrock sound decoder").factory());
    private static final ScheduledThreadPoolExecutor STARTS = new ScheduledThreadPoolExecutor(1,
            Thread.ofPlatform().daemon().name("Bedrock scheduled sounds").factory());

    static {
        STARTS.setRemoveOnCancelPolicy(true);
    }

    private BedrockSoundPlayback() {
    }

    static void play(final BedrockResourceLibrary resources, final String event, final Vec3 position) {
        // The native attached-sound backend snapshots position once and uses 2/1.
        play(event, position, () -> resources.soundEvent(event, bound -> ThreadLocalRandom.current().nextInt(bound), 2, 1, false));
    }

    static void playLevel(final BedrockResourceLibrary resources, final String event, final Vec3 position) {
        if (!FeelFeature.NATIVE_SOUNDS.enabled()) {
            return;
        }
        final var sound = resources.levelSound(event, ThreadLocalRandom.current());
        if (sound == null) {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        final SoundEngine engine = ((MixinBedrockSoundManager) minecraft.getSoundManager()).viaFabricPlusBedrock$engine();
        final var listener = engine.getListenerTransform();
        final Vec3 listenerPosition = listener.position();
        final var source = new Position3f((float) position.x, (float) position.y, (float) position.z);
        if (!SoundListenerRange.passes(source,
                new Position3f((float) listenerPosition.x, (float) listenerPosition.y, (float) listenerPosition.z), sound.volume())) {
            return;
        }
        BedrockSoundCaptions.accept(resources, sound, source);
        play(sound.name(), position, () -> resources.soundEvent(sound.name(),
                bound -> ThreadLocalRandom.current().nextInt(bound), sound.volume(), sound.pitch(), false));
    }

    private static void play(final String event, final Vec3 position, final Resolver resolver) {
        play(event, position, resolver, null);
    }

    private static void play(final String event, final Vec3 position, final Resolver resolver, final ServerRequest request) {
        if (!FeelFeature.NATIVE_SOUNDS.enabled()) {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        final SoundEngine engine = ((MixinBedrockSoundManager) minecraft.getSoundManager()).viaFabricPlusBedrock$engine();
        final var access = (IBedrockSoundEngine) engine;
        if (!access.viaFabricPlusBedrock$isLoaded()) {
            return;
        }
        if (request != null) {
            final Long runtimeId = request.play.sound().soundOptions();
            if (runtimeId != null && minecraft.level != null) {
                request.attachment = new Attachment(position, () -> {
                    if (minecraft.level == null) {
                        return null;
                    }
                    final var actor = BedrockActorState.stateByRuntimeId(runtimeId);
                    if (actor == null) {
                        return null;
                    }
                    return actor.localPlayer() ? minecraft.player : minecraft.level.getEntity(actor.uuid());
                });
            }
            final Vec3 listener = engine.getListenerTransform().position();
            if (!request.source.passesListenerRange((float) listener.x, (float) listener.y, (float) listener.z)) {
                return;
            }
        }
        final State state = STATES.computeIfAbsent(engine, _ -> new State());
        if (state.abandoned) {
            return;
        }
        if (request != null) {
            if (!state.register(request)) {
                return;
            }
            if (request.play.sound().startDelay() == null) {
                BedrockSoundCaptions.accept(request.play);
            }
        }
        if (state.pending.incrementAndGet() > 32) {
            state.pending.decrementAndGet();
            cancel(state, request);
            return;
        }
        final long generation = state.generation.get();
        final long animationGeneration = state.animationGeneration.get();
        DECODER.execute(() -> {
            try {
                if (!current(state, generation, animationGeneration, request)) {
                    return;
                }
                final var sound = resolver.resolve();
                if (sound == null) {
                    cancel(state, request);
                    return;
                }
                if (request != null && !state.resolved(request, sound)) {
                    return;
                }
                final int size = sound.audio().pcm().length;
                // Reserve before queuing onto the client: decoded requests count toward the cap too.
                if (state.bytes.addAndGet(size) > MAX_ACTIVE_PCM_BYTES) {
                    state.bytes.addAndGet(-size);
                    cancel(state, request);
                    return;
                }
                final Runnable allocate = () -> minecraft.execute(() -> {
                    if (!current(state, generation, animationGeneration, request) || !access.viaFabricPlusBedrock$isLoaded()) {
                        state.bytes.addAndGet(-size);
                        cancel(state, request);
                        return;
                    }
                    final Vec3 origin = request != null && request.attachment != null ? request.attachment.sample() : position;
                    if (origin == null) {
                        state.bytes.addAndGet(-size);
                        cancel(state, request);
                        return;
                    }
                    final ChannelAccess channels = access.viaFabricPlusBedrock$channels();
                    channels.createHandle(sound.selection().sample().stream() ? Library.Pool.STREAMING : Library.Pool.STATIC)
                            .whenComplete((handle, error) -> {
                                if (error != null || handle == null) {
                                    state.bytes.addAndGet(-size);
                                    cancel(state, request);
                                    if (error != null) {
                                        ViaFabricPlusBedrock.impl().logger()
                                            .warn("Could not allocate Bedrock animation sound channel", error);
                                    }
                                    return;
                                }
                                if (!current(state, generation, animationGeneration, request)) {
                                    ((IBedrockChannelAccess) channels).viaFabricPlusBedrock$release(
                                            handle, () -> state.bytes.addAndGet(-size));
                                    return;
                                }
                                handle.execute(channel -> {
                                    if (!current(state, generation, animationGeneration, request)) {
                                        ((IBedrockChannelAccess) channels).viaFabricPlusBedrock$release(
                                                handle, () -> state.bytes.addAndGet(-size));
                                        return;
                                    }
                                    start(state, handle, channel, event, sound, origin, access, request);
                                });
                            });
                });
                if (request == null) {
                    allocate.run();
                } else {
                    request.schedule(state, size, allocate);
                }
            } catch (final Exception error) {
                cancel(state, request);
                ViaFabricPlusBedrock.impl().logger().warn("Could not load Bedrock animation sound {}", event, error);
            } finally {
                state.pending.decrementAndGet();
            }
        });
    }

    public static void accept(final SoundPlaybackMessage message) {
        if (message instanceof SoundPlaybackMessage.Play play) {
            final Float delay = play.sound().startDelay();
            if (!PlaybackSchedule.validDelay(delay)) {
                ViaFabricPlusBedrock.impl().logger().warn("Invalid server sound start delay");
                return;
            }
            final ServerRequest request = ServerRequest.fromPacket(play);
            if (request == null) {
                return;
            }
            final var position = play.sound().positionEighths();
            play(play.sound().name(), new Vec3(position.x() / 8D, position.y() / 8D, position.z() / 8D),
                    () -> BedrockServerSounds.resolve(request.play), request);
        } else if (message instanceof SoundPlaybackMessage.Update update) {
            STATES.values().forEach(state -> {
                final ServerRequest request = state.handles.get(update.handle());
                if (request == null) {
                    return;
                }
                if (update.event() instanceof SoundUpdate.Stop) {
                    cancel(state, request);
                    return;
                }
                synchronized (request) {
                    if (request.cancelled) {
                        return;
                    }
                    if (request.handle == null) {
                        if (request.commands.size() >= 256) {
                            cancel(state, request);
                        } else {
                            request.enqueue(update.event(), System.nanoTime());
                        }
                    } else {
                        request.handle.execute(channel -> {
                            if (!request.cancelled) {
                                apply(state, request, channel, update.event());
                            }
                        });
                    }
                }
            });
        } else if (message instanceof SoundPlaybackMessage.Music music) {
            BedrockCustomMusic.accept(music);
        } else if (message instanceof SoundPlaybackMessage.Stop stop) {
            STATES.values().forEach(state -> state.stop(stop));
        }
    }

    /**
     * Plays a custom music track on the music channel. {@code ended} runs once when the request ends for any reason,
     * including a failed load.
     */
    static Object playMusic(final CustomMusic.Track track, final String fallback, final Runnable ended) {
        // No server handle: server sound updates must not reach custom music.
        final PlaySound sound = new PlaySound(track.name(), new BlockPosition(0, 0, 0), track.volume(), 1,
                track.loop() ? -1 : 0, true, null, null, null, null);
        final ServerRequest request = new ServerRequest(new SoundPlaybackMessage.Play(sound, fallback, SoundSource.MUSIC.ordinal()));
        request.music = true;
        request.ended = ended;
        play(track.name(), Vec3.ZERO, () -> BedrockServerSounds.resolve(request.play), request);
        return request;
    }

    /** Fades custom music to silence, then stops it. */
    static void fadeOutMusic(final float seconds) {
        final long now = System.nanoTime();
        STATES.values().forEach(state -> state.requests.forEach(request -> {
            if (!request.music) {
                return;
            }
            request.ended = null;
            if (seconds <= 0) {
                cancel(state, request);
                return;
            }
            synchronized (request) {
                request.envelope.fade(seconds, 0, now);
                request.stopAt = now + (long) (seconds * 1_000_000_000D);
            }
        }));
    }

    static void setMusicVolume(final Object music, final float volume) {
        if (!Float.isFinite(volume) || volume < 0) {
            return;
        }
        STATES.values().forEach(state -> state.requests.forEach(request -> {
            if (request == music && request.stopAt == 0) {
                synchronized (request) {
                    request.envelope.set(volume);
                }
            }
        }));
    }

    public static void stopServer() {
        BedrockCustomMusic.clear();
        BedrockSoundCaptions.clear();
        STATES.values().forEach(state -> state.requests.forEach(request -> cancel(state, request)));
        BedrockServerResources.clear();
    }

    static boolean current(final State state, final long generation, final long animationGeneration, final ServerRequest request) {
        return state.generation.get() == generation && (request == null
                ? state.animationGeneration.get() == animationGeneration : !request.cancelled);
    }

    private static void cancel(final State state, final ServerRequest request) {
        if (request == null) {
            return;
        }
        request.cancelStart(state);
        final Runnable ended = request.ended;
        request.ended = null;
        if (ended != null) {
            ended.run();
        }
        state.requests.remove(request);
        if (request.play.sound().serverHandle() != null) {
            state.handles.remove(request.play.sound().serverHandle(), request);
        }
        if (request.handle != null) {
            request.handle.execute(Channel::stop);
        }
    }

    private static void apply(final State state, final ServerRequest request, final Channel channel, final SoundUpdate.Event event) {
        try {
            if (event instanceof SoundUpdate.Volume volume) {
                request.envelope.set(volume.volume());
            } else if (event instanceof SoundUpdate.Fade fade) {
                request.envelope.fade(fade.duration(), fade.targetVolume(), System.nanoTime());
            } else if (event instanceof SoundUpdate.Pitch pitch) {
                if (!Float.isFinite(pitch.pitch()) || pitch.pitch() <= 0) {
                    return;
                }
                channel.setPitch(pitch.pitch());
            } else if (event instanceof SoundUpdate.Pause) {
                request.paused = true;
                channel.pause();
            } else if (event instanceof SoundUpdate.Resume) {
                request.paused = false;
                if (!state.paused || state.pauseExceptions.contains(request.voice.category)) {
                    channel.unpause();
                }
            } else if (event instanceof SoundUpdate.Seek seek) {
                if (!Float.isFinite(seek.seconds()) || seek.seconds() < 0) {
                    return;
                }
                final int loops = request.stream.remainingLoops(AL10.alGetSourcei(request.voice.source, AL11.AL_SAMPLE_OFFSET));
                final var audio = request.sound.audio();
                channel.stop();
                ((MixinBedrockChannel) channel).viaFabricPlusBedrock$removeProcessedBuffers();
                request.stream.close();
                request.stream = BedrockPcmStream.seek(audio.pcm(), request.stream.getFormat(), loops, seek.seconds());
                channel.attachBufferStream(request.stream);
                channel.play();
                if (request.paused || state.paused && !state.pauseExceptions.contains(request.voice.category)) {
                    channel.pause();
                }
            }
            volume(channel, request.voice, (IBedrockSoundEngine) ((MixinBedrockSoundManager) Minecraft.getInstance().getSoundManager()).viaFabricPlusBedrock$engine());
        } catch (final RuntimeException invalid) {
            ViaFabricPlusBedrock.impl().logger().warn("Could not apply server sound control", invalid);
        }
    }

    private static void start(
            final State state, final ChannelAccess.ChannelHandle handle, final Channel channel,
            final String event, final BedrockBuiltinAssets.Contents.ResolvedSound sound, final Vec3 position,
            final IBedrockSoundEngine engine, final ServerRequest request) {
        final var audio = sound.audio();
        final var selection = sound.selection();
        final boolean music = request != null && request.music;
        final SoundSource category = music ? SoundSource.MUSIC : sound.event().group(CATEGORIES, SoundSource.MASTER);
        // The native client plays custom music on its music channel, not at a position.
        final boolean positional = selection.positional() && !music;
        final AudioFormat format = new AudioFormat(audio.sampleRate(), 16, audio.channels(), true, false);
        SoundBuffer buffer = null;
        try {
            if (request != null) {
                synchronized (request) {
                    final float pitch = request.prepare(audio.pcm(), format, selection, System.nanoTime());
                    if (request.cancelled || request.stream.finished()) {
                        cancel(state, request);
                        ((IBedrockChannelAccess) engine.viaFabricPlusBedrock$channels()).viaFabricPlusBedrock$release(
                                handle, () -> state.bytes.addAndGet(-audio.pcm().length));
                        return;
                    }
                    request.handle = handle;
                    channel.setPitch(pitch);
                }
                channel.attachBufferStream(request.stream);
                if (request.play.sound().startDelay() != null) {
                    final var minecraft = Minecraft.getInstance();
                    minecraft.execute(() -> {
                        if (!request.cancelled) {
                            BedrockSoundCaptions.accept(request.play);
                        }
                    });
                }
            } else if (selection.sample().stream()) {
                channel.attachBufferStream(new PcmStream(audio.pcm(), format));
            } else {
                final ByteBuffer pcm = ByteBuffer.allocateDirect(audio.pcm().length);
                pcm.put(audio.pcm()).flip();
                buffer = new SoundBuffer(pcm, format);
                channel.attachStaticBuffer(buffer);
            }
            if (request == null) {
                channel.setPitch(selection.pitch());
            }
            channel.setLooping(false);
            channel.setRelative(!positional);
            channel.setSelfPosition(positional ? position : Vec3.ZERO);
            final int source = ((MixinBedrockChannel) channel).viaFabricPlusBedrock$source();
            if (positional) {
                final var attenuation = sound.event().attenuation(BedrockSoundEvent.Rolloff.INVERSE);
                AL10.alSourcei(source, AL10.AL_DISTANCE_MODEL,
                        attenuation.rolloff() == BedrockSoundEvent.Rolloff.INVERSE
                                ? AL10.AL_INVERSE_DISTANCE_CLAMPED : AL11.AL_LINEAR_DISTANCE_CLAMPED);
                AL10.alSourcef(source, AL10.AL_REFERENCE_DISTANCE, attenuation.minimum());
                AL10.alSourcef(source, AL10.AL_MAX_DISTANCE, attenuation.maximum());
                AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, 1);
            } else {
                channel.disableAttenuation();
            }
            final Voice voice = new Voice(event, buffer, audio.pcm().length, category, selection.volume(), source, request,
                    positional && request != null ? request.attachment : null);
            state.voices.put(handle, voice);
            if (request != null) {
                request.voice = voice;
            }
            volume(channel, voice, engine);
            if (request != null && request.cancelled) {
                channel.stop();
                return;
            }
            channel.play();
            if (state.paused && !state.pauseExceptions.contains(category) || request != null && request.paused) {
                channel.pause();
            }
        } catch (final RuntimeException error) {
            state.voices.remove(handle);
            cancel(state, request);
            final SoundBuffer failedBuffer = buffer;
            ((IBedrockChannelAccess) engine.viaFabricPlusBedrock$channels()).viaFabricPlusBedrock$release(handle, () -> {
                if (failedBuffer != null) {
                    failedBuffer.discardAlBuffer();
                }
                state.bytes.addAndGet(-audio.pcm().length);
            });
            ViaFabricPlusBedrock.impl().logger().warn("Could not start Bedrock animation sound", error);
        }
    }

    private static void volume(final Channel channel, final Voice voice, final IBedrockSoundEngine engine) {
        final float raw = voice.request == null ? voice.volume
                : voice.request.envelope.volume(System.nanoTime()) * voice.request.sound.selection().sample().volume();
        final float gain = raw * engine.viaFabricPlusBedrock$categoryGain(1, voice.category);
        AL10.alSourcef(voice.source, AL10.AL_MAX_GAIN,
                AL.getCapabilities().AL_SOFT_gain_clamp_ex ? Math.max(1, gain) : 1);
        channel.setVolume(gain);
    }

    public static void tick(final SoundEngine engine) {
        BedrockCustomMusic.tick();
        final State state = STATES.get(engine);
        if (state == null) {
            return;
        }
        state.tickRequests(System.nanoTime());
        final var access = (IBedrockSoundEngine) engine;
        state.voices.forEach((handle, voice) -> {
            if (handle.isStopped()) {
                if (state.voices.remove(handle, voice)) {
                    discardAfterRelease(access.viaFabricPlusBedrock$channels(), handle, voice.buffer);
                    state.bytes.addAndGet(-voice.bytes);
                    cancel(state, voice.request);
                }
            } else {
                final Vec3 position = voice.attachment == null ? null : voice.attachment.position;
                handle.execute(channel -> {
                    if (position != null) {
                        channel.setSelfPosition(position);
                    }
                    volume(channel, voice, access);
                });
            }
        });
    }

    /**
     * Vanilla marks a handle stopped before its sound thread deletes the OpenAL source. Deleting a
     * static buffer that a source still holds fails with AL_INVALID_OPERATION and leaks the buffer, so
     * queue the deletion behind that release on the same single-threaded sound executor.
     */
    static void discardAfterRelease(final ChannelAccess channels, final ChannelAccess.ChannelHandle handle,
                                    final SoundBuffer buffer) {
        if (buffer != null) {
            ((IBedrockChannelAccess) channels).viaFabricPlusBedrock$release(handle, buffer::discardAlBuffer);
        }
    }

    /** Called after vanilla releases every channel, while its OpenAL context still exists. */
    public static void cleared(final SoundEngine engine) {
        BedrockCustomMusic.restart();
        final State state = STATES.remove(engine);
        if (state == null) {
            return;
        }
        state.generation.incrementAndGet();
        state.requests.forEach(request -> cancel(state, request));
        BedrockServerResources.clear();
        state.voices.values().forEach(voice -> {
            if (voice.buffer != null) {
                voice.buffer.discardAlBuffer();
            }
        });
        state.voices.clear();
    }

    /** The emergency path has already destroyed the audio context; do not call OpenAL. */
    public static void abandoned(final SoundEngine engine) {
        final State state = STATES.computeIfAbsent(engine, _ -> new State());
        state.abandoned = true;
        state.generation.incrementAndGet();
        state.requests.forEach(request -> request.cancelStart(state));
        state.requests.clear();
        state.handles.clear();
        BedrockServerResources.clear();
        state.voices.clear();
    }

    public static void stop() {
        STATES.values().forEach(state -> {
            state.animationGeneration.incrementAndGet();
            state.voices.forEach((handle, voice) -> {
                if (voice.request == null) {
                    handle.execute(Channel::stop);
                }
            });
        });
    }

    public static void pause(final SoundEngine engine, final SoundSource[] exceptions) {
        final State state = STATES.computeIfAbsent(engine, _ -> new State());
        state.paused = true;
        state.pauseExceptions = Set.copyOf(Arrays.asList(exceptions));
        state.voices.forEach((handle, voice) -> {
            if (!state.pauseExceptions.contains(voice.category)) {
                handle.execute(Channel::pause);
            }
        });
    }

    public static void resume(final SoundEngine engine) {
        final State state = STATES.get(engine);
        if (state != null) {
            state.paused = false;
            state.pauseExceptions = Set.of();
        }
        // Vanilla resumes all channels; restore restrictions from independent server pause commands.
        if (state != null) {
            state.requests.forEach(request -> {
                if (request.paused && request.handle != null) {
                    request.handle.execute(Channel::pause);
                }
            });
        }
    }

    static final class Attachment {
        private Supplier<Entity> lookup;
        private WeakReference<Entity> target;
        private Vec3 anchor;
        private Vec3 position;

        Attachment(final Vec3 position, final Supplier<Entity> lookup) {
            this.position = position;
            this.lookup = lookup;
            this.sample();
        }

        // Sample on the client thread. Never resolve a reused runtime ID after binding.
        Vec3 sample() {
            if (this.lookup != null) {
                final Entity entity = this.lookup.get();
                if (entity != null && !entity.isRemoved()) {
                    this.target = new WeakReference<>(entity);
                    this.anchor = entity.position();
                    this.lookup = null;
                }
                return this.position;
            }
            final Entity entity = this.target.get();
            if (entity == null || entity.isRemoved()) {
                return null;
            }

            // Bedrock compares float coordinates against the last dispatched actor position.
            final Vec3 current = entity.position();
            final float x = (float) current.x - (float) this.anchor.x;
            final float y = (float) current.y - (float) this.anchor.y;
            final float z = (float) current.z - (float) this.anchor.z;
            if (x * x + y * y + z * z > 0.1F) {
                this.anchor = current;
                this.position = current;
            }
            return this.position;
        }
    }

    static final class ServerRequest {
        Attachment attachment;
        final PlaySound source;
        final SoundPlaybackMessage.Play play;
        final BedrockSoundEnvelope envelope;
        private final ArrayDeque<Command> commands = new ArrayDeque<>();
        private volatile boolean cancelled;
        private volatile boolean paused;
        private volatile boolean music;
        private volatile Runnable ended;
        private volatile long stopAt;
        private long musicGeneration;
        volatile ChannelAccess.ChannelHandle handle;
        private volatile BedrockBuiltinAssets.Contents.ResolvedSound sound;
        private Voice voice;
        BedrockPcmStream stream;
        private final long deadline;
        private ScheduledFuture<?> pendingStart;
        private int reservedBytes;

        ServerRequest(final SoundPlaybackMessage.Play play) {
            this(play, System.nanoTime());
        }

        ServerRequest(final SoundPlaybackMessage.Play play, final long now) {
            this(play, play.sound(), now);
        }

        private ServerRequest(final SoundPlaybackMessage.Play play, final PlaySound source, final long now) {
            this.source = source;
            this.play = play;
            this.envelope = new BedrockSoundEnvelope(play.sound().volume());
            final Float delay = play.sound().startDelay();
            this.deadline = PlaybackSchedule.deadline(now, delay);
        }

        private boolean isMusic() {
            // The mapped Java category applies only if the pack lookup falls back to Java.
            return this.music || this.sound != null && this.sound.event().category().equals("music");
        }

        static ServerRequest fromPacket(final SoundPlaybackMessage.Play play) {
            final PlaySound source = play.sound();
            // The listener radius uses the supplied volume. Only the backend gain is limited.
            final float volume = source.volume() > 0 ? Math.min(source.volume(), 1F) : 0F;
            if (volume == 0 && source.serverHandle() == null) {
                return null;
            }
            if (volume == source.volume()) {
                return new ServerRequest(play);
            }
            final var sound = new PlaySound(source.name(), source.positionEighths(), volume, source.pitch(),
                    source.loopCount(), source.bypassListenerRange(), source.serverHandle(), source.playbackPosition(),
                    source.startDelay(), source.soundOptions());
            return new ServerRequest(new SoundPlaybackMessage.Play(sound, play.fallback(), play.category()), source, System.nanoTime());
        }

        // Decode immediately, but reserve a channel only once the timeline starts. The timer
        // and cancellation transfer ownership of the PCM reservation under the same lock.
        synchronized void schedule(final State state, final int size, final Runnable allocate) {
            final long wait = this.deadline - System.nanoTime();
            if (this.cancelled || state.abandoned) {
                state.bytes.addAndGet(-size);
            } else if (wait <= 0) {
                allocate.run();
            } else if (state.waiting.incrementAndGet() > 256) {
                state.waiting.decrementAndGet();
                state.bytes.addAndGet(-size);
                cancel(state, this);
            } else {
                this.reservedBytes = size;
                this.pendingStart = STARTS.schedule(() -> {
                    synchronized (this) {
                        if (this.pendingStart == null) {
                            return;
                        }
                        this.pendingStart = null;
                        state.waiting.decrementAndGet();
                    }
                    allocate.run();
                }, wait, TimeUnit.NANOSECONDS);
            }
        }

        private synchronized void cancelStart(final State state) {
            this.cancelled = true;
            if (this.pendingStart == null) {
                return;
            }
            this.pendingStart.cancel(false);
            this.pendingStart = null;
            state.waiting.decrementAndGet();
            state.bytes.addAndGet(-this.reservedBytes);
        }

        void enqueue(final SoundUpdate.Event event, final long now) {
            this.commands.addLast(new Command(event, now));
        }

        /** A missing delay starts the clock on readiness. Even an explicit zero starts it on receipt. */
        float prepare(final byte[] pcm, final AudioFormat format, final BedrockSoundEvent.Selection selection, final long now) {
            final var sound = this.play.sound();
            this.stream = new BedrockPcmStream(pcm, format, sound.loopCount(),
                    sound.playbackPosition() == null ? 0 : sound.playbackPosition());
            final long start = sound.startDelay() == null ? now : this.deadline;
            final PlaybackClock clock = new PlaybackClock(start, selection.pitch(), this.paused);
            while (!this.commands.isEmpty()) {
                final Command command = this.commands.removeFirst();
                clock.advance(command.time);
                final SoundUpdate.Event event = command.event;
                if (event instanceof SoundUpdate.Pause) {
                    clock.paused(true);
                } else if (event instanceof SoundUpdate.Resume) {
                    clock.paused(false);
                } else if (event instanceof SoundUpdate.Pitch change && Float.isFinite(change.pitch()) && change.pitch() > 0) {
                    clock.pitch(change.pitch());
                } else if (event instanceof SoundUpdate.Seek seek && valid(seek.seconds())) {
                    this.stream.catchUp(clock.drain());
                    if (this.stream.finished()) {
                        break;
                    }
                    this.stream = BedrockPcmStream.seek(pcm, format, this.stream.remainingLoops(0), seek.seconds());
                } else if (event instanceof SoundUpdate.Volume volume && valid(volume.volume())) {
                    this.envelope.set(volume.volume());
                } else if (event instanceof SoundUpdate.Fade fade && valid(fade.duration()) && valid(fade.targetVolume())) {
                    this.envelope.fade(fade.duration(), fade.targetVolume(), clock.time());
                }
            }
            clock.advance(now);
            this.paused = clock.paused();
            this.stream.catchUp(clock.drain());
            return clock.pitch();
        }

        private static boolean valid(final float value) {
            return Float.isFinite(value) && value >= 0;
        }

        private record Command(SoundUpdate.Event event, long time) {
        }
    }

    @FunctionalInterface
    private interface Resolver {
        BedrockBuiltinAssets.Contents.ResolvedSound resolve() throws IOException;
    }

    static final class State {
        private final AtomicLong generation = new AtomicLong();
        private final AtomicLong animationGeneration = new AtomicLong();
        private final AtomicLong musicStops = new AtomicLong();
        private final AtomicLong bytes = new AtomicLong();
        private final AtomicInteger waiting = new AtomicInteger();
        private final Set<ServerRequest> requests = ConcurrentHashMap.newKeySet();
        private final Map<Long, ServerRequest> handles = new ConcurrentHashMap<>();
        private final AtomicInteger pending = new AtomicInteger();
        final Map<ChannelAccess.ChannelHandle, Voice> voices = new ConcurrentHashMap<>();
        private volatile boolean paused;
        private volatile boolean abandoned;
        private volatile Set<SoundSource> pauseExceptions = Set.of();

        void tickRequests(final long now) {
            this.requests.forEach(request -> {
                if ((request.stopAt != 0 && now - request.stopAt >= 0)
                        || (request.attachment != null && request.attachment.sample() == null)) {
                    cancel(this, request);
                }
            });
        }

        boolean register(final ServerRequest request) {
            final Long id = request.play.sound().serverHandle();
            if (id != null) {
                final ServerRequest existing = this.handles.get(id);
                // Serialize replacement with the sound thread assigning the channel.
                if (existing != null) {
                    synchronized (existing) {
                        if (existing.handle != null && !existing.handle.isStopped()) {
                            return false;
                        }
                        cancel(this, existing);
                    }
                }
                this.handles.put(id, request);
            }
            request.musicGeneration = this.musicStops.get();
            this.requests.add(request);
            return true;
        }

        boolean resolved(final ServerRequest request, final BedrockBuiltinAssets.Contents.ResolvedSound sound) {
            // Publish the pack category before checking the counter. A later stop can then
            // find this request even while it waits for an audio channel.
            request.sound = sound;
            if (request.musicGeneration != this.musicStops.get() && request.isMusic()) {
                cancel(this, request);
            }
            return !request.cancelled;
        }

        void stop(final SoundPlaybackMessage.Stop stop) {
            if (stop.music()) {
                this.musicStops.incrementAndGet();
            }
            this.voices.forEach((handle, voice) -> {
                // Server requests also own delayed starts and handle state. Cancel those below.
                if (voice.request == null && (stop.all() || voice.event.equals(stop.name())
                        || stop.music() && voice.category == SoundSource.MUSIC)) {
                    handle.execute(Channel::stop);
                }
            });
            this.requests.forEach(request -> {
                if (stop.all() || request.play.sound().name().equals(stop.name())
                        || stop.music() && request.isMusic()) {
                    cancel(this, request);
                }
            });
        }
    }

    record Voice(String event, SoundBuffer buffer, int bytes, SoundSource category, float volume, int source, ServerRequest request,
                         Attachment attachment) {
    }

    private static final class PcmStream implements AudioStream {
        private final AudioFormat format;
        private byte[] pcm;
        private int cursor;

        private PcmStream(final byte[] pcm, final AudioFormat format) {
            this.pcm = pcm;
            this.format = format;
        }

        @Override
        public AudioFormat getFormat() {
            return this.format;
        }

        @Override
        public ByteBuffer read(final int requested) {
            if (requested < 0) {
                throw new IllegalArgumentException("Negative PCM buffer size");
            }
            final int frames = requested / this.format.getFrameSize();
            final int count = this.pcm == null ? 0
                    : Math.min(frames * this.format.getFrameSize(), this.pcm.length - this.cursor);
            final ByteBuffer bytes = ByteBuffer.allocateDirect(count);
            if (count > 0) {
                bytes.put(this.pcm, this.cursor, count);
                this.cursor += count;
            }
            return bytes.flip();
        }

        @Override
        public void close() {
            this.pcm = null;
        }
    }

}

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

import com.mojang.blaze3d.audio.Channel;
import com.mojang.blaze3d.audio.SoundBuffer;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockChannelAccess;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.minecraft.SharedConstants;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.server.Bootstrap;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.SoundPlaybackMessage;
import net.raphimc.viabedrock.protocol.model.PlaySound;
import net.raphimc.viabedrock.protocol.model.SoundUpdate;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import javax.sound.sampled.AudioFormat;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

final class BedrockSoundPlaybackTest {

    private static final AudioFormat FORMAT = new AudioFormat(8, 16, 1, true, false);
    private static final byte[] PCM = {1, 0, 2, 0, 3, 0, 4, 0, 5, 0, 6, 0, 7, 0, 8, 0};
    private static final BedrockSoundEvent.Selection SELECTION = new BedrockSoundEvent.Selection(
            new BedrockSoundEvent.Sample("effect", 1, 1, 1, false, false, true, true), 1, 1, false);

    @Test
    void attachedSoundMovesOnlyAfterCumulativeDisplacementExceedsTheNativeThreshold() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final Entity actor = mock(Entity.class);
        final Vec3 packetPosition = new Vec3(6, 8, 2);
        final Vec3 moved = new Vec3(.25, .25, 0);
        when(actor.position()).thenReturn(Vec3.ZERO, new Vec3(.2, 0, 0),
                new Vec3((float) Math.sqrt(.1), 0, 0), moved, new Vec3(.25, .25, .3));
        final var attachment = new BedrockSoundPlayback.Attachment(packetPosition, () -> actor);
        assertEquals(packetPosition, attachment.sample());
        assertEquals(packetPosition, attachment.sample());
        assertEquals(moved, attachment.sample());
        assertEquals(moved, attachment.sample());
        when(actor.isRemoved()).thenReturn(true);
        assertNull(attachment.sample());
    }

    @Test
    void lateSoundTargetKeepsThePacketPositionUntilMovementAndNeverFollowsTheReplacement() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var state = new BedrockSoundPlayback.State();
        final var pending = request(state, "effect");
        final Vec3 packetPosition = new Vec3(6, 8, 2);
        final Vec3 actorPosition = new Vec3(3, 10, -5);
        final Entity actor = mock(Entity.class);
        when(actor.position()).thenReturn(actorPosition);
        final Entity[] target = {null};
        pending.attachment = new BedrockSoundPlayback.Attachment(packetPosition, () -> target[0]);
        state.tickRequests(1);
        assertEquals(packetPosition, pending.attachment.sample());
        assertTrue(BedrockSoundPlayback.current(state, 0, 0, pending));
        target[0] = actor;
        state.tickRequests(2);
        assertEquals(packetPosition, pending.attachment.sample());
        when(actor.position()).thenReturn(Vec3.ZERO);
        assertEquals(Vec3.ZERO, pending.attachment.sample());
        when(actor.isRemoved()).thenReturn(true);
        target[0] = mock(Entity.class);
        state.tickRequests(3);
        assertFalse(BedrockSoundPlayback.current(state, 0, 0, pending));
        verifyNoInteractions(target[0]);
    }

    @Test
    void removingAnActorStopsItsVoiceAndCancelsPendingPlaybackOnlyForThatActor() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var state = new BedrockSoundPlayback.State();
        final Entity actor = mock(Entity.class);
        when(actor.position()).thenReturn(Vec3.ZERO);
        final var active = packet(1, 42L);
        active.attachment = new BedrockSoundPlayback.Attachment(Vec3.ZERO, () -> actor);
        active.handle = mock(ChannelAccess.ChannelHandle.class);
        final Channel channel = mock(Channel.class);
        doAnswer(call -> {
            call.<Consumer<Channel>>getArgument(0).accept(channel);
            return null;
        }).when(active.handle).execute(any());
        assertTrue(state.register(active));
        final var pending = request(state, "effect");
        pending.attachment = active.attachment;
        final var independent = request(state, "effect");
        state.tickRequests(0);
        verifyNoInteractions(channel);
        when(actor.isRemoved()).thenReturn(true);
        state.tickRequests(1);
        state.tickRequests(2);
        verify(channel).stop();
        assertFalse(BedrockSoundPlayback.current(state, 0, 0, pending));
        assertTrue(BedrockSoundPlayback.current(state, 0, 0, independent));
        assertTrue(state.register(packet(1, 42L)));
    }

    @Test
    void omittedDelayStartsWhenReadyButZeroAndPositiveDelaysCatchUpAcrossLoops() {
        final var ready = scheduled(null, 0);
        ready.prepare(PCM, FORMAT, SELECTION, 1_500_000_000L);
        assertEquals(2, ready.stream.read(2).get());
        final var immediate = scheduled(0F, 0);
        immediate.prepare(PCM, FORMAT, SELECTION, 2_000_000_000L);
        assertNull(immediate.stream.read(2));
        final var looped = scheduled(.25F, 0);
        looped.prepare(PCM, FORMAT, SELECTION, 1_500_000_000L);
        assertEquals(4, looped.stream.read(2).get());
        assertEquals(0, looped.stream.remainingLoops(0));
        assertEquals(8, looped.stream.read(100).remaining());
    }

    @Test
    void lateDecodeUsesThePitchPauseAndSeekInEffectAtEachPointOnTheTimeline() {
        final var request = scheduled(.25F, 0);
        request.enqueue(new SoundUpdate.Pitch(2), 125_000_000L);
        request.enqueue(new SoundUpdate.Pause(), 750_000_000L);
        request.enqueue(new SoundUpdate.Seek(.25F), 875_000_000L);
        request.enqueue(new SoundUpdate.Resume(), 1_125_000_000L);
        assertEquals(2, request.prepare(PCM, FORMAT, SELECTION, 1_375_000_000L));
        assertEquals(7, request.stream.read(2).get());
        assertEquals(2, request.stream.read(100).remaining());
    }

    @Test
    void queuedFadesStartWhenReceivedAndUseTheGainAtInterruption() {
        final var request = scheduled(0F, 0);
        request.enqueue(new SoundUpdate.Fade(1, 0), 250_000_000L);
        request.enqueue(new SoundUpdate.Fade(1, 1), 750_000_000L);
        request.prepare(PCM, FORMAT, SELECTION, 1_000_000_000L);
        assertEquals(.625F, request.envelope.volume(1_000_000_000L));

        final var waiting = scheduled(.5F, 0);
        waiting.enqueue(new SoundUpdate.Fade(1, 0), 250_000_000L);
        waiting.prepare(PCM, FORMAT, SELECTION, 750_000_000L);
        assertEquals(.75F, waiting.envelope.volume(750_000_000L));
    }

    @Test
    void queuedPitchReplacesTheResolvedPitchWithoutRepeatingTheSampleMultiplier() {
        final var selection = new BedrockSoundEvent.Selection(
                new BedrockSoundEvent.Sample("effect", 1, .5F, 1, false, false, true, true), 1, .5F, false);
        final var request = scheduled(0F, 0);
        request.enqueue(new SoundUpdate.Pitch(1.5F), 0);
        assertEquals(1.5F, request.prepare(PCM, FORMAT, selection, 250_000_000L));
        assertEquals(5, request.stream.read(2).get());
    }

    @Test
    void queuedSeekDropsSubmillisecondTimeBeforeSelectingTheFrame() {
        final var request = packet(1, 0L);
        request.enqueue(new SoundUpdate.Seek(.0019F), 0);
        request.prepare(PCM, new AudioFormat(4000, 16, 1, true, false), SELECTION, 0);
        assertEquals(5, request.stream.read(2).get());
    }

    @Test
    void loudRequestsKeepTheirExtendedReachButUseUnitPlaybackGain() {
        final var request = packet(2, null);
        assertTrue(request.source.passesListenerRange(24, 0, 0));
        assertFalse(request.source.passesListenerRange(32, 0, 0));
        assertEquals(1F, request.play.sound().volume());
        assertEquals(.5F, packet(.5F, null).play.sound().volume());
    }

    @Test
    void silentRequestsRequireTheHandleForLaterUpdates() {
        for (final float volume : new float[]{0, -1, Float.NaN, Float.NEGATIVE_INFINITY}) {
            assertNull(packet(volume, null));
            assertEquals(0F, packet(volume, 0L).play.sound().volume());
        }
    }

    private static BedrockSoundPlayback.ServerRequest packet(final float volume, final Long handle) {
        final var sound = new PlaySound("effect", new BlockPosition(0, 0, 0), volume, 1, 0, false, handle, null, null, null);
        return BedrockSoundPlayback.ServerRequest.fromPacket(new SoundPlaybackMessage.Play(sound, "", SoundSource.MASTER.ordinal()));
    }

    @Test
    void duplicateHandleKeepsThePlayingVoiceUntilItStops() {
        final var state = new BedrockSoundPlayback.State();
        final var active = packet(1, 0L);
        assertTrue(state.register(active));
        active.handle = mock(ChannelAccess.ChannelHandle.class);
        assertFalse(state.register(packet(1, 0L)));
        assertTrue(BedrockSoundPlayback.current(state, 0, 0, active));
        when(active.handle.isStopped()).thenReturn(true);
        assertTrue(state.register(packet(1, 0L)));
        assertFalse(BedrockSoundPlayback.current(state, 0, 0, active));
    }

    @Test
    void replacingTheHandleAndStoppingByNameCancelScheduledChannelAllocation() {
        final var state = new BedrockSoundPlayback.State();
        final Runnable allocate = mock(Runnable.class);
        final var first = scheduled(60F, System.nanoTime());
        state.register(first);
        first.schedule(state, 0, allocate);
        final var next = scheduled(60F, System.nanoTime());
        state.register(next);
        next.schedule(state, 0, allocate);
        assertFalse(BedrockSoundPlayback.current(state, 0, 0, first));
        assertTrue(BedrockSoundPlayback.current(state, 0, 0, next));
        state.stop(new SoundPlaybackMessage.Stop("effect", false, false));
        assertFalse(BedrockSoundPlayback.current(state, 0, 0, next));
        verifyNoInteractions(allocate);
    }

    @Test
    void scheduledSoundDoesNotOccupyTheChannelBeforeItsDeadline() throws InterruptedException {
        final var state = new BedrockSoundPlayback.State();
        final long start = System.nanoTime();
        final var request = scheduled(.125F, start);
        final var ready = new CountDownLatch(1);
        state.register(request);
        request.schedule(state, 0, ready::countDown);
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        assertTrue(System.nanoTime() - start >= 125_000_000L);
    }

    private static BedrockSoundPlayback.ServerRequest scheduled(final Float delay, final long now) {
        final var sound = new PlaySound("effect", new BlockPosition(0, 0, 0), 1, 1, 1, true, 7L, .125F, delay, null);
        return new BedrockSoundPlayback.ServerRequest(new SoundPlaybackMessage.Play(sound, "", SoundSource.MASTER.ordinal()), now);
    }

    @Test
    void musicStopCoversPackMusicBeforeAndAfterDecodeWithoutStoppingEffects() {
        final var state = new BedrockSoundPlayback.State();
        final var decoding = request(state, "pack.loading");
        final var waitingForChannel = request(state, "pack.ready");
        final var effect = request(state, "pack.effect");
        final var music = resolved("music");
        assertTrue(state.resolved(waitingForChannel, music));

        state.stop(new SoundPlaybackMessage.Stop("", false, true));

        assertFalse(state.resolved(decoding, music));
        assertFalse(BedrockSoundPlayback.current(state, 0, 0, waitingForChannel));
        assertTrue(state.resolved(effect, resolved("block")));
        assertTrue(state.resolved(request(state, "pack.next"), music));
    }

    @Test
    void musicStopUsesThePackCategoryEvenIfTheJavaFallbackIsMusic() {
        final var state = new BedrockSoundPlayback.State();
        final var decoding = request(state, "pack.pending", SoundSource.MUSIC);
        final var ready = request(state, "pack.ready", SoundSource.MUSIC);
        final var effect = resolved("block");
        assertTrue(state.resolved(ready, effect));

        state.stop(new SoundPlaybackMessage.Stop("", false, true));

        assertTrue(state.resolved(decoding, effect));
        assertTrue(BedrockSoundPlayback.current(state, 0, 0, ready));
    }

    @Test
    void musicFlagAlsoStopsTheNamedEffectOrAllEffects() {
        final var state = new BedrockSoundPlayback.State();
        final var named = request(state, "pack.named");
        final var other = request(state, "pack.other");
        final var music = request(state, "pack.music");

        state.stop(new SoundPlaybackMessage.Stop("pack.named", false, true));

        assertFalse(state.resolved(music, resolved("music")));
        assertFalse(BedrockSoundPlayback.current(state, 0, 0, named));
        assertTrue(state.resolved(other, resolved("block")));
        state.stop(new SoundPlaybackMessage.Stop("", true, true));
        assertFalse(BedrockSoundPlayback.current(state, 0, 0, other));
        assertTrue(state.resolved(request(state, "pack.next"), resolved("music")));
    }

    private static BedrockSoundPlayback.ServerRequest request(final BedrockSoundPlayback.State state, final String name) {
        return request(state, name, SoundSource.MASTER);
    }

    private static BedrockSoundPlayback.ServerRequest request(final BedrockSoundPlayback.State state, final String name,
                                                              final SoundSource fallback) {
        final var sound = new PlaySound(name, new BlockPosition(0, 0, 0), 1, 1, 0, true, null, null, null, null);
        final var request = new BedrockSoundPlayback.ServerRequest(new SoundPlaybackMessage.Play(sound, "", fallback.ordinal()));
        state.register(request);
        return request;
    }

    private static BedrockBuiltinAssets.Contents.ResolvedSound resolved(final String category) {
        final var event = new BedrockSoundEvent(category, "", 1, 16, false, List.of());
        return new BedrockBuiltinAssets.Contents.ResolvedSound(event, null, null);
    }

    @Test
    void namedStopReachesEveryMatchingLocalVoiceAndAllStopsTheRest() {
        final var state = new BedrockSoundPlayback.State();
        final var first = localVoice(state, "pack.step");
        final var second = localVoice(state, "pack.step");
        final var other = localVoice(state, "pack.Step");

        state.stop(new SoundPlaybackMessage.Stop("pack.step", false, false));

        verify(first).stop();
        verify(second).stop();
        verify(other, never()).stop();
        state.stop(new SoundPlaybackMessage.Stop("", true, false));
        verify(other).stop();
    }

    private static Channel localVoice(final BedrockSoundPlayback.State state, final String event) {
        final var channel = mock(Channel.class);
        final var handle = mock(ChannelAccess.ChannelHandle.class);
        doAnswer(call -> {
            call.<Consumer<Channel>>getArgument(0).accept(channel);
            return null;
        }).when(handle).execute(any());
        state.voices.put(handle, new BedrockSoundPlayback.Voice(event, null, 0, SoundSource.BLOCKS, 1, 0, null, null));
        return channel;
    }

    @Test
    void stoppedStaticVoicesDeleteTheirBufferOnlyAfterTheSoundThreadReleasesTheSource() {
        final var channels = mock(ChannelAccess.class, withSettings().extraInterfaces(IBedrockChannelAccess.class));
        final var handle = mock(ChannelAccess.ChannelHandle.class);
        final var buffer = mock(SoundBuffer.class);
        BedrockSoundPlayback.discardAfterRelease(channels, handle, buffer);
        verify(buffer, never()).discardAlBuffer();
        final var cleanup = ArgumentCaptor.forClass(Runnable.class);
        verify((IBedrockChannelAccess) channels).viaFabricPlusBedrock$release(eq(handle), cleanup.capture());
        cleanup.getValue().run();
        verify(buffer).discardAlBuffer();
    }

}

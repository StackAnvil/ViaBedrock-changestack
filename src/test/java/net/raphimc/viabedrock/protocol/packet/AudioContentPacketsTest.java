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
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform.MusicPlaybackRestrictions;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.AudioContentPlaybackType;
import net.raphimc.viabedrock.protocol.model.PlaySound;
import net.raphimc.viabedrock.protocol.provider.AudioContentProvider;
import net.raphimc.viabedrock.protocol.storage.AudioContentSession;
import net.raphimc.viabedrock.protocol.storage.AudioContentSession.Disc;
import net.raphimc.viabedrock.protocol.storage.AuthData;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class AudioContentPacketsTest {

    private static final UUID ID = UUID.fromString("12345678-9abc-4def-8123-456789abcdef");
    private static final Disc TRACK = new Disc("minecraft:track_disc", "fixture.silent");
    private static final Disc LOCAL = new Disc("minecraft:music_disc_13", "fixture.local");

    private final UserConnection user = mock(UserConnection.class);
    private final AudioContentProvider.Service service = mock(AudioContentProvider.Service.class);
    private final BedrockProtocol protocol = mock(BedrockProtocol.class);
    private final List<ByteBuf> sent = new ArrayList<>();
    private MockedStatic<PacketWrapper> packets;
    private AudioContentSession session;

    @BeforeEach
    void connect() {
        final Channel channel = mock(Channel.class);
        when(channel.isActive()).thenReturn(true);
        when(this.user.getChannel()).thenReturn(channel);
        final var account = mock(AuthData.class);
        when(this.user.get(AuthData.class)).thenReturn(account);
        when(this.service.authorized()).thenReturn(true);
        when(this.service.restrictions()).thenReturn(new MusicPlaybackRestrictions(false, false, false));
        doAnswer(call -> {
            this.session = call.getArgument(0);
            return null;
        }).when(this.user).put(any(AudioContentSession.class));
        when(this.user.get(AudioContentSession.class)).thenAnswer(call -> this.session);
        AudioContentPackets.register(this.protocol);
        this.packets = mockStatic(PacketWrapper.class);
        this.packets.when(() -> PacketWrapper.create(any(ServerboundBedrockPackets.class), eq(this.user))).thenAnswer(call -> {
            final ServerboundBedrockPackets type = call.getArgument(0);
            final var packet = spy(new PacketWrapperImpl(type, null, this.user));
            doAnswer(send -> {
                final ByteBuf bytes = Unpooled.buffer();
                this.sent.add(bytes);
                packet.writeToBuffer(bytes);
                return null;
            }).when(packet).sendToServer(BedrockProtocol.class);
            return packet;
        });
        AudioContentSession.start(this.user, connection -> this.service);
    }

    @AfterEach
    void disconnect() {
        this.packets.close();
        this.sent.forEach(ByteBuf::release);
    }

    @Test
    void resolvesBothLocalIdFormsAndKeepsSignedPlaybackSeparate() throws Exception {
        final PlaySound compact = sound(ID.toString().replace("-", "") + ":music");
        final PlaySound canonical = sound(ID + ":music");
        when(this.service.playLocal(any(), any(), any())).thenReturn(true);
        when(this.service.playSigned(anyString(), anyString(), any(), any())).thenReturn(true);
        this.play("", "", "music", compact, false);
        this.play("", "", "concurrentmusic", canonical, false);
        this.play("opaque", "", "sound", canonical, false);
        this.play("", "opaque", "sound", compact, false);
        verify(this.service).playLocal(ID, AudioContentPlaybackType.Music, compact);
        verify(this.service).playLocal(ID, AudioContentPlaybackType.ConcurrentMusic, canonical);
        verify(this.service).playSigned("opaque", "", AudioContentPlaybackType.Sound, canonical);
        verify(this.service).playSigned("", "opaque", AudioContentPlaybackType.Sound, compact);
        verify(this.service, never()).failed(anyString());
        assertTrue(this.sent.isEmpty());
    }

    @Test
    void dropsMalformedFramesAndNeverTreatsFailedSignedContentAsLocalGrants() throws Exception {
        final PlaySound valid = sound(ID + ":music");
        this.play("", "", "unknown", valid, false);
        this.play("", "", "music", valid, true);
        this.play("x".repeat(32769), "", "sound", valid, false);
        this.receive(359, data -> data.writeByte(5).writeByte(1));
        this.play("", "", "music", sound("00000000000000000000000000000000:music"), false);
        this.play("", "", "sound", sound("123456789ABC4DEF8123456789ABCDEF:music"), false);
        when(this.service.playSigned(any(), any(), any(), any())).thenThrow(new IllegalStateException());
        this.play("opaque", "unavailable", "music", valid, false);
        verify(this.service, never()).playLocal(any(), any(), any());
        verify(this.service, times(3)).failed(anyString());
        verify(this.service).playSigned("opaque", "unavailable", AudioContentPlaybackType.Music, valid);
    }

    @Test
    void coalescesApprovedRegistrationsAndSplitsAtTheWireLimit() {
        assertFalse(this.session.register(new UUID(0, 0), "m", "s", "p"));
        assertFalse(this.session.register(ID, "m", "s", "x".repeat(32769)));
        assertTrue(this.session.register(ID, "old", "old", "old"));
        assertTrue(this.session.register(ID, "meta", "server", "play"));
        for (int i = 1; i <= 64; i++) {
            assertTrue(this.session.register(new UUID(0, i), "m", "s", "p"));
        }
        this.session.flush();
        this.session.flush();
        assertEquals(2, this.sent.size());
        final ByteBuf first = this.sent.get(0);
        assertEquals(360, BedrockTypes.UNSIGNED_VAR_INT.read(first));
        assertEquals(64, first.readUnsignedByte());
        assertEquals(ID.toString(), BedrockTypes.STRING.read(first));
        assertEquals("meta", BedrockTypes.STRING.read(first));
        assertEquals("server", BedrockTypes.STRING.read(first));
        assertEquals("play", BedrockTypes.STRING.read(first));
        final ByteBuf second = this.sent.get(1);
        assertEquals(360, BedrockTypes.UNSIGNED_VAR_INT.read(second));
        assertEquals(1, second.readUnsignedByte());
        assertEquals(new UUID(0, 64).toString(), BedrockTypes.STRING.read(second));
    }

    @Test
    void correlatesIndependentQueuesAndConsumesEachResponseOnlyOnce() throws Exception {
        when(this.service.playDisc(anyString())).thenReturn(true);
        when(this.service.playSigned(any(), any(), any(), any())).thenReturn(true);
        assertTrue(this.session.select(7, List.of(LOCAL), 0));
        assertTrue(this.sent.isEmpty());
        assertTrue(this.session.select(8, List.of(TRACK), 0));
        assertTrue(this.session.select(9, List.of(TRACK), 0));
        this.request(0, 1);
        this.request(1, 2);
        this.respond(0x81234567, "local");
        this.respond(2, "online");
        this.respond(2, "online");
        this.respond(1, "unknown");
        this.respond(1, "local");
        this.respond(1, "online");
        verify(this.service).playDisc("fixture.local");
        verify(this.service).playDisc("fixture.silent");
        verify(this.service).playSigned(eq("meta"), eq("play"), eq(AudioContentPlaybackType.ConcurrentMusic),
                argThat(sound -> sound.name().equals("fixture.silent")));
        verify(this.service, never()).failed(anyString());
    }

    @Test
    void wrapsOnceOnFailureAndRetiresPendingIds() throws Exception {
        assertTrue(this.session.select(1, List.of(LOCAL, TRACK, TRACK), 2));
        this.respond(1, "notfound");
        verify(this.service).playDisc("fixture.local");
        this.request(1, 2);
        this.respond(2, "pending");
        this.respond(2, "local");
        this.respond(1, "online");
        assertEquals(2, this.sent.size());
        verify(this.service, never()).playSigned(any(), any(), any(), any());
        verify(this.service, never()).playDisc("fixture.silent");
    }

    @Test
    void cancelsReplacedSelectionsAndDropsQueuedGrantsOnAccountChange() throws Exception {
        assertFalse(this.session.select(1, List.of(new Disc(TRACK.item(), "x".repeat(257))), 0));
        assertTrue(this.session.select(1, List.of(TRACK), 0));
        assertTrue(this.session.select(1, List.of(TRACK), 0));
        this.respond(1, "local");
        this.session.cancel(1);
        this.respond(2, "local");
        assertTrue(this.session.register(ID, "m", "s", "p"));
        final var other = mock(AuthData.class);
        when(this.user.get(AuthData.class)).thenReturn(other);
        this.session.flush();
        this.session.onRemove();
        verify(this.service).close();
        verify(this.service, never()).playDisc(anyString());
        assertEquals(2, this.sent.size());
    }

    @Test
    void keepsOldRepliesOutOfReplacementSessionsAndStopsOnDisconnect() throws Exception {
        final AudioContentSession previous = this.session;
        previous.select(1, List.of(TRACK), 0);
        final var replacement = mock(AudioContentProvider.Service.class);
        when(replacement.authorized()).thenReturn(true);
        AudioContentSession.start(this.user, connection -> replacement);
        verify(this.service).close();
        assertFalse(previous.select(1, List.of(TRACK), 0));
        assertTrue(this.session.select(1, List.of(TRACK), 0));
        this.request(1, 2);
        this.respond(1, "local");
        when(this.user.isPendingDisconnect()).thenReturn(true);
        this.respond(2, "online");
        verify(replacement).close();
        verify(replacement, never()).playDisc(anyString());
        verify(replacement, never()).playSigned(any(), any(), any(), any());
    }

    @Test
    void blockingOnlineAudioDiscardsRegistrationsButPreservesLocalDiscs() throws Exception {
        assertTrue(this.session.register(ID, "m", "s", "p"));
        when(this.service.restrictions()).thenReturn(new MusicPlaybackRestrictions(false, true, false));
        this.session.flush();
        this.play("m", "p", "music", sound(ID + ":music"), false);
        when(this.service.playDisc(LOCAL.event())).thenReturn(true);
        assertTrue(this.session.select(1, List.of(LOCAL), 0));
        when(this.service.restrictions()).thenReturn(new MusicPlaybackRestrictions(false, false, false));
        this.session.flush();
        verify(this.service, never()).playSigned(any(), any(), any(), any());
        verify(this.service).failed(ID + ":music");
        assertTrue(this.sent.isEmpty());
    }

    private void request(final int index, final int id) {
        final ByteBuf data = this.sent.get(index);
        assertEquals(362, BedrockTypes.UNSIGNED_VAR_INT.read(data));
        assertEquals(id, data.readIntLE());
        assertEquals(TRACK.event(), BedrockTypes.STRING.read(data));
        assertFalse(data.isReadable());
    }

    private void respond(final int id, final String state) throws Exception {
        this.receive(363, data -> {
            data.writeIntLE(id);
            BedrockTypes.STRING.write(data, state);
            BedrockTypes.STRING.write(data, "meta");
            BedrockTypes.STRING.write(data, "play");
        });
    }

    private static PlaySound sound(final String name) {
        return new PlaySound(name, new BlockPosition(-4, 8, 24), 0F, 1.25F, 2, true, 17L, 3F, 0.25F, 19L);
    }

    private void play(final String metadata, final String playback, final String mode, final PlaySound sound, final boolean trailing) throws Exception {
        this.receive(359, data -> {
            BedrockTypes.STRING.write(data, metadata);
            BedrockTypes.STRING.write(data, playback);
            BedrockTypes.STRING.write(data, mode);
            PlaySound.TYPE.write(data, sound);
            if (trailing) {
                data.writeByte(1);
            }
        });
    }

    private void receive(final int id, final Consumer<ByteBuf> write) throws Exception {
        final var type = ClientboundBedrockPackets.getPacket(id);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(this.protocol).registerClientbound(eq(type), isNull(), handler.capture());
        final var data = Unpooled.buffer();
        try {
            write.accept(data);
            final var packet = new PacketWrapperImpl(type, data, this.user);
            handler.getValue().handle(packet);
            assertTrue(packet.isCancelled());
        } finally {
            data.release();
        }
    }

}

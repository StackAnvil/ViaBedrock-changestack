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

import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.api.model.CustomMusic;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.platform.ViaBedrockConfig.Presentation;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.SoundSource;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.storage.StockMusic;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class StockSoundsTest {

    @Test
    void javaClientsHearCustomCuesWithoutReplacingMappedSounds() {
        final var pack = pack();
        pack.content().putString("sounds/sound_definitions.json", """
                {"sound_definitions":{"server.ding":{"category":"ui","sounds":["sounds/ding"]},
                 "random.click":{"category":"ui","sounds":["sounds/ding"]}}}
                """);
        pack.content().put("sounds/ding.ogg", header("vorbis", 1));
        final var click = new BedrockMappingData.JavaSound(1, "minecraft:ui.button.click", SoundSource.MASTER);
        final var user = mock(UserConnection.class);
        for (Presentation presentation : List.of(Presentation.JAVA, Presentation.NATIVE)) {
            final var storage = new ResourcePackStorage(List.of(pack), List.of(), BaseGameVersion.CURRENT, presentation);
            when(user.get(ResourcePackStorage.class)).thenReturn(storage);
            assertNull(WorldEffectPackets.stockEvent(user, "server.ding", null));
            storage.setLoadedOnJavaClient();
            final String event = WorldEffectPackets.stockEvent(user, "server.ding", null);
            assertNotNull(event);
            final var output = new InMemoryContent();
            storage.stockSounds().write(output);
            assertTrue(output.getJson("assets/viabedrock/sounds.json").has(event.substring("viabedrock:".length())));
            assertNull(WorldEffectPackets.stockEvent(user, "random.click", click));
        }
    }

    @Test
    void acceptedPackPlaysOnlyTheWinningVorbisSampleThroughItsPublishedEvent() {
        final var high = pack();
        final var low = pack();
        low.content().putString("sounds/sound_definitions.json", """
                {"sound_definitions":{"Map:Bell":{"category":"ui","sounds":[
                {"name":"sounds/Big Bell","pitch":1.25,"volume":0.5,"weight":3,"stream":true},
                "sounds/missing","sounds/masked","sounds/opus"]}}}
                """);
        low.content().put("sounds/Big Bell.ogg", header("vorbis", 1));
        low.content().put("sounds/masked.ogg", header("vorbis", 2));
        high.content().put("sounds/masked.wav", new byte[]{1});
        high.content().put("sounds/opus.ogg", header("OpusHd", 3));
        final byte[] chosen = header("vorbis", 4);
        high.content().put("sounds/Big Bell.ogg", chosen);
        final var storage = new ResourcePackStorage(List.of(high, low), List.of(), BaseGameVersion.CURRENT, Presentation.BEDROCK);
        final var user = mock(UserConnection.class);
        when(user.get(ResourcePackStorage.class)).thenReturn(storage);
        final var output = new InMemoryContent();
        storage.stockSounds().write(output);
        assertNull(WorldEffectPackets.stockEvent(user, "Map:Bell", null));
        storage.setLoadedOnJavaClient();
        final String event = WorldEffectPackets.stockEvent(user, "Map:Bell", null);
        assertNotNull(event);
        final var samples = output.getJson("assets/viabedrock/sounds.json").getAsJsonObject(event.substring("viabedrock:".length())).getAsJsonArray("sounds");
        assertEquals(1, samples.size());
        final var sample = samples.get(0).getAsJsonObject();
        assertEquals(3, sample.get("weight").getAsInt());
        assertEquals(1.25F, sample.get("pitch").getAsFloat());
        assertEquals(0.5F, sample.get("volume").getAsFloat());
        assertTrue(sample.get("stream").getAsBoolean());
        final String file = sample.get("name").getAsString().substring("viabedrock:".length());
        assertArrayEquals(chosen, output.get("assets/viabedrock/sounds/" + file + ".ogg"));
        assertEquals(1, output.files("", ".ogg").size());
    }

    @Test
    void musicFollowsThePlayerAndAdvancesAfterTheSampleAndQueueDelayUntilStopped() {
        final var pack = pack();
        pack.content().putString("sounds/sound_definitions.json", """
                {"sound_definitions":{"theme":{"category":"music","sounds":["sounds/theme"]}}}
                """);
        // Identification page followed by a final granule at two seconds, even for stereo.
        final ByteBuffer sample = ByteBuffer.allocate(87).order(ByteOrder.LITTLE_ENDIAN);
        sample.put(header("vorbis", 1)).put(39, (byte) 2).putInt(40, 48000);
        sample.putInt(58, 0x5367674F).put(63, (byte) 4).putLong(64, 96000).putInt(72, 1);
        sample.put(84, (byte) 1).put(85, (byte) 1);
        pack.content().put("sounds/theme.ogg", sample.array());
        final var storage = new ResourcePackStorage(List.of(pack), List.of(), BaseGameVersion.CURRENT, Presentation.ENHANCED);
        storage.setLoadedOnJavaClient();
        final var user = mock(UserConnection.class);
        final var tracker = mock(EntityTracker.class);
        final var player = mock(ClientPlayerEntity.class);
        final var info = mock(ProtocolInfo.class);
        when(user.getProtocolInfo()).thenReturn(info);
        when(info.getServerState()).thenReturn(State.PLAY);
        when(user.get(ResourcePackStorage.class)).thenReturn(storage);
        when(user.get(ChannelStorage.class)).thenReturn(new ChannelStorage());
        when(user.get(EntityTracker.class)).thenReturn(tracker);
        when(tracker.getClientPlayer()).thenReturn(player);
        when(player.javaId()).thenReturn(42);
        final var play = mock(PacketWrapper.class);
        final var stop = mock(PacketWrapper.class);
        final var music = new StockMusic();
        try (var wrappers = mockStatic(PacketWrapper.class)) {
            wrappers.when(() -> PacketWrapper.create(ClientboundPackets26_4.SOUND_ENTITY, user)).thenReturn(play);
            wrappers.when(() -> PacketWrapper.create(ClientboundPackets26_4.STOP_SOUND, user)).thenReturn(stop);
            music.accept(user, new CustomMusic.Command(CustomMusic.Action.PLAY, new CustomMusic.Track("theme", 0.7F, 0, false), 0, 0), 0);
            music.accept(user, new CustomMusic.Command(CustomMusic.Action.QUEUE, new CustomMusic.Track("theme", 0.3F, 1, true), 1, 0), 0);
            verify(play).write(Types.VAR_INT, 42);
            verify(play).write(Types.FLOAT, 0.7F);
            music.tick(user, 2_000_000_000L);
            music.tick(user, 2_999_999_999L);
            verify(play).send(any());
            music.tick(user, 3_000_000_000L);
            music.stopSound(user, "other", false, false);
            music.tick(user, 5_000_000_000L);
            verify(play, times(2)).write(Types.FLOAT, 0.3F);
            music.stopSound(user, "theme", false, false);
            music.tick(user, 8_000_000_000L);
            verify(play, times(3)).send(any());
            music.stopSound(user, "other", false, true);
            verify(stop).send(any());
        }
    }

    private static ResourcePack pack() {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"uuid\":\"" + UUID.randomUUID() + "\",\"version\":[1,0,0],\"name\":\"test\"}}");
        return new ResourcePack(content);
    }

    private static byte[] header(final String codec, final int serial) {
        final byte[] page = new byte[58];
        System.arraycopy("OggS".getBytes(StandardCharsets.US_ASCII), 0, page, 0, 4);
        page[14] = (byte) serial;
        page[26] = 1;
        page[27] = 30;
        page[28] = 1;
        System.arraycopy(codec.getBytes(StandardCharsets.US_ASCII), 0, page, 29, 6);
        return page;
    }

}

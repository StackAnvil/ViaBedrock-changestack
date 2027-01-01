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

import io.netty.buffer.Unpooled;
import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.ResourcePackFixtures;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform.MusicPlaybackRestrictions;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MusicPlaybackFailuresTest {

    private final LanguageTable texts;

    MusicPlaybackFailuresTest() throws Exception {
        final var pack = new InMemoryContent();
        pack.putString("manifest.json", "{\"format_version\":2,\"header\":{\"uuid\":\"" + UUID.randomUUID()
                + "\",\"version\":[1,0,0],\"name\":\"Music test\"}}");
        pack.putString("texts/en_US.lang", """
                disc.ownershipRequired.failedSongs=Ownership %s
                disc.onlineAudioDisabled.failedSong=Disabled %s
                disc.offline.failedSongs=Offline %s
                disc.ownershipOrConnectivity.failedSong=Check %s
                disc.cellularDataDisabled.failedSong=Cellular %s
                """);
        this.texts = ResourcePackFixtures.storage(List.of(new ResourcePack(pack))).resources().language("en_US");
    }

    @Test
    void groupsByCauseInHudOrderAndKeepsServerOrderWithinEachMessage() {
        final byte[] payload = failures("online", "A", "notfound", "B", "local", "C", "pending", "D", "notfound", "É");
        assertEquals(List.of("Ownership B, É", "Disabled A"),
                MusicPlaybackFailures.messages(payload, this.texts, new MusicPlaybackRestrictions(false, true, false)));
    }

    @Test
    void connectivityChangesWhichFailuresNotifyPlayers() {
        final byte[] payload = failures("pending", "A", "notfound", "B", "online", "C");
        assertEquals(List.of("Offline A, C", "Check B"),
                MusicPlaybackFailures.messages(payload, this.texts, new MusicPlaybackRestrictions(true, false, false)));
        final byte[] available = failures("online", "One", "pending", "Two", "local", "Three");
        assertTrue(MusicPlaybackFailures.messages(available, this.texts, new MusicPlaybackRestrictions(false, false, false)).isEmpty());
        assertEquals(List.of("Cellular One"),
                MusicPlaybackFailures.messages(available, this.texts, new MusicPlaybackRestrictions(false, false, true)));
    }

    @Test
    void rejectsTheWholeBatchBeforeNotifyingForAnEarlierSong() {
        final var settings = new MusicPlaybackRestrictions(false, true, false);
        final byte[] valid = failures("online", "A", "online", "B");
        for (final byte[] malformed : List.of(Arrays.copyOf(valid, valid.length - 1), Arrays.copyOf(valid, valid.length + 1),
                failures("online", "A", "unknown", "B"), failures("online", "é".repeat(32769)))) {
            assertTrue(MusicPlaybackFailures.messages(malformed, this.texts, settings).isEmpty());
        }
    }

    @Test
    void acceptsTwentyEightEntriesButRejectsTwentyNineEvenWhenTheyFit() {
        final var settings = new MusicPlaybackRestrictions(false, true, false);
        final String[] songs = new String[58];
        for (int i = 0; i < songs.length; i += 2) {
            songs[i] = "notfound";
            songs[i + 1] = "A";
        }
        assertEquals(List.of("Ownership " + "A, ".repeat(27) + "A"),
                MusicPlaybackFailures.messages(failures(Arrays.copyOf(songs, 56)), this.texts, settings));
        assertTrue(MusicPlaybackFailures.messages(failures(songs), this.texts, settings).isEmpty());
    }

    private static byte[] failures(final String... fields) {
        final var buffer = Unpooled.buffer();
        try {
            buffer.writeByte(fields.length / 2);
            for (final String field : fields) {
                BedrockTypes.STRING.write(buffer, field);
            }
            final byte[] result = new byte[buffer.readableBytes()];
            buffer.readBytes(result);
            return result;
        } finally {
            buffer.release();
        }
    }

}

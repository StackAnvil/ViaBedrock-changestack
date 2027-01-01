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
package net.raphimc.viabedrock.protocol.storage;

import com.google.common.collect.HashBiMap;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.data.generated.java.RegistryKeys;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

final class ChunkHeightRangeTest {

    @Test
    void raisedVoidWorldUsesTheFullColumnBetweenItsFloorAndCeiling() throws Exception {
        final var mappings = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("javaBlockStates");
        mappings.setAccessible(true);
        final Object previous = mappings.get(BedrockProtocol.MAPPINGS);
        try (var via = mockStatic(ViaBedrock.class)) {
            final var platform = mock(ViaBedrockPlatform.class);
            via.when(ViaBedrock::getPlatform).thenReturn(platform);
            when(platform.getLogger()).thenReturn(Logger.getAnonymousLogger());
            mappings.set(BedrockProtocol.MAPPINGS, HashBiMap.create(Map.of(BlockState.fromString("minecraft:air"), 0)));
            final var user = mock(UserConnection.class);
            final var session = mock(GameSessionStorage.class);
            final var packs = mock(ResourcePackStorage.class);
            final var settings = mock(ClientSettingsStorage.class);
            when(user.get(GameSessionStorage.class)).thenReturn(session);
            when(user.get(ResourcePackStorage.class)).thenReturn(packs);
            when(user.get(ClientSettingsStorage.class)).thenReturn(settings);
            when(settings.viewDistance()).thenReturn(12);
            final var registries = new CompoundTag();
            final var dimensions = new CompoundTag();
            final var overworld = new CompoundTag();
            overworld.putInt("min_y", 32);
            overworld.putInt("height", 96);
            dimensions.put(Dimension.OVERWORLD.getKey(), overworld);
            registries.put(RegistryKeys.DIMENSION_TYPE, dimensions);
            registries.put(RegistryKeys.WORLDGEN_BIOME, new CompoundTag());
            when(session.getJavaRegistries()).thenReturn(registries);
            final var tracker = new ChunkTracker(user, Dimension.OVERWORLD);
            final var chunk = tracker.createChunk(0, 0, 6);
            assertSame(chunk.getSections()[0], tracker.getChunkSection(0, 2, 0));
            assertSame(chunk.getSections()[5], tracker.getChunkSection(0, 7, 0));
            assertNull(tracker.getChunkSection(0, 1, 0));
            assertNull(tracker.getChunkSection(0, 8, 0));
            assertEquals(128, tracker.getMaxY());
        } finally {
            mappings.set(BedrockProtocol.MAPPINGS, previous);
        }
    }

}

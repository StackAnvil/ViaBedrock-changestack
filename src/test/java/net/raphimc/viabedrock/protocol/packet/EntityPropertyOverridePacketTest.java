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
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.libs.fastutil.ints.Int2IntOpenHashMap;
import com.viaversion.viaversion.libs.fastutil.ints.Int2ObjectOpenHashMap;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.entity.properties.EntityProperty;
import net.raphimc.viabedrock.api.model.entity.properties.EntityPropertyList;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.UpdateType;
import net.raphimc.viabedrock.protocol.model.EntityProperties;
import net.raphimc.viabedrock.protocol.storage.EntityPropertyTracker;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EntityPropertyOverridePacketTest {

    private static final long ACTOR = -7L;
    private static final EntityPropertyList DEFINITIONS = new EntityPropertyList(List.of(
            new EntityProperty.EnumProperty("example:color", List.of("red", "blue", "green")),
            new EntityProperty.FloatProperty("example:size", 0, 4),
            new EntityProperty.IntProperty("example:level", 0, 10)
    ));
    private static final EntityProperties SYNCED = values(Map.of(0, 0, 2, 3), Map.of(1, 1F));

    @Test
    void namedOverridesChangeTheNextActorSyncAndRestoreItsOriginalValues() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        EntityPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.PLAYER_UPDATE_ENTITY_OVERRIDES), isNull(), handler.capture());
        final var user = mock(UserConnection.class);
        final var tracker = new EntityPropertyTracker(user);
        when(user.get(EntityPropertyTracker.class)).thenReturn(tracker);

        // Protocol 2259 SetIntOverride, RemoveOverride and ClearOverrides with the fixture actor ID.
        receive(handler.getValue(), user, "0d00020e736574696e746f7665727269646502000000");
        assertEquals("green", resolve(tracker, ACTOR, SYNCED).get("example:color"));
        receive(handler.getValue(), user, "0d010310736574666c6f61746f7665727269646500002040");
        assertEquals(2.5F, resolve(tracker, ACTOR, SYNCED).get("example:size"));
        receive(handler.getValue(), user, "0d00010e72656d6f76656f76657272696465");
        assertEquals("red", resolve(tracker, ACTOR, SYNCED).get("example:color"));
        assertEquals(2.5F, resolve(tracker, ACTOR, SYNCED).get("example:size"));
        receive(handler.getValue(), user, "0d00000e636c6561726f7665727269646573");
        assertEquals(1F, resolve(tracker, ACTOR, SYNCED).get("example:size"));
    }

    private static void receive(final PacketHandler handler, final UserConnection user, final String hex) throws Exception {
        final var input = Unpooled.wrappedBuffer(HexFormat.of().parseHex(hex));
        try {
            handler.handle(new PacketWrapperImpl(ClientboundBedrockPackets.PLAYER_UPDATE_ENTITY_OVERRIDES, input, user));
            assertFalse(input.isReadable());
        } finally {
            input.release();
        }
    }

    @Test
    void overridesReplaceSyncedValuesOnlyForThatActor() {
        final EntityPropertyTracker tracker = new EntityPropertyTracker(null);
        EntityPackets.applyPropertyOverride(tracker, ACTOR, 0, UpdateType.SetIntOverride, 2);
        EntityPackets.applyPropertyOverride(tracker, ACTOR, 1, UpdateType.SetFloatOverride, 2.5F);

        assertEquals(Map.of("example:color", "green", "example:size", 2.5F, "example:level", 3), resolve(tracker, ACTOR, SYNCED));
        assertEquals(Map.of("example:color", "red", "example:size", 1F, "example:level", 3), resolve(tracker, ACTOR + 1, SYNCED));
    }

    @Test
    void overridesApplyOnlyToPropertiesInTheSync() {
        final EntityPropertyTracker tracker = new EntityPropertyTracker(null);
        EntityPackets.applyPropertyOverride(tracker, ACTOR, 2, UpdateType.SetIntOverride, 9);

        assertEquals(Map.of("example:color", "red"), resolve(tracker, ACTOR, values(Map.of(0, 0), Map.of())));
        assertEquals(Map.of("example:level", 9), resolve(tracker, ACTOR, values(Map.of(2, 1), Map.of())));
    }

    @Test
    void overrideOfTheOtherValueKindKeepsTheSyncedValue() {
        final EntityPropertyTracker tracker = new EntityPropertyTracker(null);
        EntityPackets.applyPropertyOverride(tracker, ACTOR, 0, UpdateType.SetFloatOverride, 1F);
        EntityPackets.applyPropertyOverride(tracker, ACTOR, 1, UpdateType.SetIntOverride, 3);

        assertEquals(Map.of("example:color", "red", "example:size", 1F, "example:level", 3), resolve(tracker, ACTOR, SYNCED));
    }

    @Test
    void removeAndClearRestoreSyncedValues() {
        final EntityPropertyTracker tracker = new EntityPropertyTracker(null);
        EntityPackets.applyPropertyOverride(tracker, ACTOR, 0, UpdateType.SetIntOverride, 1);
        EntityPackets.applyPropertyOverride(tracker, ACTOR, 2, UpdateType.SetIntOverride, 7);

        EntityPackets.applyPropertyOverride(tracker, ACTOR, 0, UpdateType.RemoveOverride, null);
        assertEquals(Map.of("example:color", "red", "example:size", 1F, "example:level", 7), resolve(tracker, ACTOR, SYNCED));

        EntityPackets.applyPropertyOverride(tracker, ACTOR, 0, UpdateType.ClearOverrides, null);
        assertEquals(Map.of("example:color", "red", "example:size", 1F, "example:level", 3), resolve(tracker, ACTOR, SYNCED));
    }

    @Test
    void nonFiniteFloatOverrideIsRejected() {
        final EntityPropertyTracker tracker = new EntityPropertyTracker(null);
        assertFalse(EntityPackets.applyPropertyOverride(tracker, ACTOR, 1, UpdateType.SetFloatOverride, Float.NaN));

        assertEquals(1F, resolve(tracker, ACTOR, SYNCED).get("example:size"));
    }

    private static Map<String, Object> resolve(final EntityPropertyTracker tracker, final long actor, final EntityProperties synced) {
        return DEFINITIONS.resolveValues(tracker.applyOverrides(actor, synced));
    }

    private static EntityProperties values(final Map<Integer, Integer> integers, final Map<Integer, Float> floats) {
        return new EntityProperties(new Int2IntOpenHashMap(integers), new Int2ObjectOpenHashMap<>(floats));
    }

}

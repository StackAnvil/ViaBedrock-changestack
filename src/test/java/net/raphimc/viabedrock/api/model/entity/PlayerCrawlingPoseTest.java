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
package net.raphimc.viabedrock.api.model.entity;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.enums.java.Relative;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PlayerCrawlingPoseTest {

    private static final List<String> FIELDS = List.of(EntityDataFields.SHARED_FLAGS, EntityDataFields.SILENT,
            EntityDataFields.NO_GRAVITY, EntityDataFields.LIVING_ENTITY_FLAGS, EntityDataFields.POSE, EntityDataFields.SLEEPING_POS);
    private final MappingOverrides mappings = new MappingOverrides();

    @BeforeAll
    static void initializeTypes() throws Exception {
        Class.forName("com.viaversion.viaversion.api.minecraft.data.StructuredDataKey");
    }

    @BeforeEach
    void installMappings() throws Exception {
        this.mappings.set("bedrockEntityDataTypes", Map.of());
        this.mappings.set("javaEntityDataFields", Map.of(EntityTypes26_4.PLAYER, FIELDS));
    }

    @AfterEach
    void restoreMappings() throws Exception {
        this.mappings.close();
    }

    @Test
    void retainsShortBodyAfterSwimmingStopsWithoutAdvertisingSwimming() {
        final PlayerEntity player = player();
        update(player, flags(ActorDataIds.RESERVED_0, ActorFlags.SWIMMING, ActorFlags.SPRINTING));
        final List<EntityData> crawling = update(player, flags(ActorDataIds.RESERVED_0),
                flags(ActorDataIds.RESERVED_092, ActorFlags.CRAWLING));
        assertEquals(3, value(crawling, EntityDataFields.POSE));
        assertEquals((byte) 0, value(crawling, EntityDataFields.SHARED_FLAGS));
        assertTrue(player.entityFlags().contains(ActorFlags.CRAWLING));
        assertFalse(player.entityFlags().contains(ActorFlags.SWIMMING));

        final List<EntityData> sparse = update(player, flags(ActorDataIds.RESERVED_0, ActorFlags.ONFIRE));
        assertEquals(3, value(sparse, EntityDataFields.POSE));
        assertEquals((byte) 1, value(sparse, EntityDataFields.SHARED_FLAGS));
        assertTrue(player.entityFlags().contains(ActorFlags.CRAWLING));
    }

    @Test
    void resumesSwimmingForBothFlagWordOrdersWithoutDuplicatePoseMetadata() {
        for (final boolean lowWordFirst : new boolean[]{false, true}) {
            final PlayerEntity player = player();
            update(player, flags(ActorDataIds.RESERVED_092, ActorFlags.CRAWLING));
            final EntityData low = flags(ActorDataIds.RESERVED_0, ActorFlags.SWIMMING, ActorFlags.SPRINTING);
            final EntityData high = flags(ActorDataIds.RESERVED_092);
            final List<EntityData> result = lowWordFirst ? update(player, low, high) : update(player, high, low);
            assertEquals(3, value(result, EntityDataFields.POSE));
            assertEquals((byte) 24, value(result, EntityDataFields.SHARED_FLAGS));
            assertEquals(1, result.stream().filter(data -> data.id() == FIELDS.indexOf(EntityDataFields.POSE)).count());
            assertFalse(player.entityFlags().contains(ActorFlags.CRAWLING));
        }
    }

    @Test
    void restoresStandingSneakingAndGlidingWhenCrawlingEnds() {
        final ActorFlags[][] lowFlags = {{}, {ActorFlags.SNEAKING}, {ActorFlags.GLIDING}};
        final int[] poses = {0, 5, 1};
        for (int i = 0; i < poses.length; i++) {
            final PlayerEntity player = player();
            update(player, flags(ActorDataIds.RESERVED_0, lowFlags[i]), flags(ActorDataIds.RESERVED_092, ActorFlags.CRAWLING));
            assertEquals(poses[i], value(update(player, flags(ActorDataIds.RESERVED_092)), EntityDataFields.POSE));
        }
    }

    @Test
    void remoteSneakingChangesPoseAndSurvivesAnUnrelatedFlagWordUpdate() {
        final PlayerEntity player = player();
        assertEquals(5, value(update(player, flags(ActorDataIds.RESERVED_0, ActorFlags.SNEAKING)), EntityDataFields.POSE));
        assertEquals(5, value(update(player, flags(ActorDataIds.RESERVED_092)), EntityDataFields.POSE));
        assertEquals(0, value(update(player, flags(ActorDataIds.RESERVED_0)), EntityDataFields.POSE));
    }

    @Test
    void remotePosturesDoNotRequireAnEarlierCrawlingTransition() {
        final ActorFlags[] flags = {ActorFlags.SWIMMING, ActorFlags.GLIDING, ActorFlags.SLEEPING};
        final int[] poses = {3, 1, 2};
        final PlayerEntity player = player();
        for (int i = 0; i < flags.length; i++) {
            final EntityData low = flags(ActorDataIds.RESERVED_0, flags[i].getValue() < Long.SIZE ? new ActorFlags[]{flags[i]} : new ActorFlags[0]);
            final EntityData high = flags(ActorDataIds.RESERVED_092, flags[i].getValue() >= Long.SIZE ? new ActorFlags[]{flags[i]} : new ActorFlags[0]);
            assertEquals(poses[i], value(update(player, low, high), EntityDataFields.POSE));
            assertEquals(0, value(update(player, flags(ActorDataIds.RESERVED_0), flags(ActorDataIds.RESERVED_092)), EntityDataFields.POSE));
        }
    }

    @Test
    void wakeTeleportUsesStandingHeightBeforeSleepMetadataClears() {
        final UserConnection user = mock(UserConnection.class);
        when(user.get(ChannelStorage.class)).thenReturn(mock(ChannelStorage.class));
        when(user.get(ChunkTracker.class)).thenReturn(mock(ChunkTracker.class));
        final var player = spy(new ClientPlayerEntity(user, 1, new UUID(0, 1), new PlayerAbilities(1, (byte) 0, (byte) 0)));
        doNothing().when(player).sendPlayerActionPacketToServer(any());
        player.setInitiallySpawned();
        player.entityData().put(ActorDataIds.RESERVED_092, flags(ActorDataIds.RESERVED_092, ActorFlags.SLEEPING));
        update(player, new EntityData(ActorDataIds.BED_POSITION.getValue(), EntityDataTypesBedrock.BLOCK_POSITION, new BlockPosition(0, 118, 3)));
        player.reportSleeping(true);
        player.setPosition(new Position3f(0.5F, 118.90625F, 3.5F));
        final var asleep = new PacketWrapperImpl(null, null, user);
        player.writePlayerPositionPacketToClient(asleep, Relative.NONE, false);
        assertEquals(118.5625D, asleep.get(Types.DOUBLE, 1));

        final Position3f bed = player.position();
        assertEquals(Position3f.ZERO, player.playerInputDelta(new Position3f(0.5F, 119.62F, 0.5F)));
        player.reportSleeping(false);
        player.confirmTeleport(asleep.get(Types.VAR_INT, 0));
        assertTrue(player.updatePredictionPosition(new Position3f(0.5F, 118.5625F, 3.5F)));
        assertEquals(118.90625F, player.position().y());
        assertEquals(Position3f.ZERO, player.playerInputDelta(bed));
        assertTrue(player.hasSleepingInput());
        assertEquals(118.5625F, player.javaPosition().y());
        assertTrue(player.updatePredictionPosition(new Position3f(-0.5F, 118.1F, 3.5F)));
        assertEquals(118.1F, player.javaPosition().y(), 0.0001F);
        assertEquals(Position3f.ZERO, player.playerInputDelta(bed));
        assertFalse(player.hasSleepingInput());
        final Position3f exit = player.position();
        assertTrue(player.updatePredictionPosition(new Position3f(-0.75F, 118.1F, 3.5F)));
        assertEquals(new Position3f(-0.25F, 0, 0), player.playerInputDelta(exit));

        player.setPosition(new Position3f(0.5F, 119.62F, 0.5F));
        final var awake = new PacketWrapperImpl(null, null, user);
        player.writePlayerPositionPacketToClient(awake, Relative.NONE, false);
        assertEquals(118D, awake.get(Types.DOUBLE, 1), 0.0001D);
        player.confirmTeleport(awake.get(Types.VAR_INT, 0));
        assertTrue(player.updatePredictionPosition(new Position3f(0.5F, 118F, 0.5F)));
        assertEquals(119.62F, player.position().y(), 0.0001F);
    }

    @Test
    void localSleepUsesTheBedHeadAndClearsItWhenOnlyTheFlagChanges() {
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> null);
        final var player = new ClientPlayerEntity(user, 1, new UUID(0, 1), new PlayerAbilities(1, (byte) 0, (byte) 0));
        final BlockPosition head = new BlockPosition(0, 165, 2);
        final EntityData bed = new EntityData(ActorDataIds.BED_POSITION.getValue(), EntityDataTypesBedrock.BLOCK_POSITION, head);
        assertTrue(update(player, bed).isEmpty());

        player.entityData().put(ActorDataIds.RESERVED_092, flags(ActorDataIds.RESERVED_092, ActorFlags.SLEEPING));
        final List<EntityData> asleep = new ArrayList<>();
        player.finishEntityDataUpdate(asleep);
        assertEquals(head, value(asleep, EntityDataFields.SLEEPING_POS));
        assertEquals(2, value(asleep, EntityDataFields.POSE));
        assertEquals(165.5625F, 165.90625F - player.eyeOffset());
        assertTrue(update(player, bed).isEmpty());

        player.entityData().put(ActorDataIds.RESERVED_092, flags(ActorDataIds.RESERVED_092));
        final List<EntityData> awake = new ArrayList<>();
        player.finishEntityDataUpdate(awake);
        assertNull(value(awake, EntityDataFields.SLEEPING_POS));
        assertEquals(0, value(awake, EntityDataFields.POSE));
        assertEquals(165F, 166.62001F - player.eyeOffset(), 0.0001F);
    }

    @Test
    void localPredictedPoseIsNotOverwrittenOutsideTheExistingCrawlingTransition() {
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> null);
        final var player = new ClientPlayerEntity(user, 1, new UUID(0, 1), new PlayerAbilities(1, (byte) 0, (byte) 0));
        player.entityData().put(ActorDataIds.RESERVED_0, flags(ActorDataIds.RESERVED_0, ActorFlags.SNEAKING));
        final List<EntityData> result = new ArrayList<>();
        player.finishEntityDataUpdate(result);
        assertTrue(result.isEmpty());

        player.entityData().put(ActorDataIds.RESERVED_092, flags(ActorDataIds.RESERVED_092, ActorFlags.CRAWLING));
        player.finishEntityDataUpdate(result);
        assertEquals(3, value(result, EntityDataFields.POSE));
        result.clear();
        player.entityData().put(ActorDataIds.RESERVED_092, flags(ActorDataIds.RESERVED_092));
        player.finishEntityDataUpdate(result);
        assertEquals(5, value(result, EntityDataFields.POSE));
        result.clear();
        player.finishEntityDataUpdate(result);
        assertTrue(result.isEmpty());
    }

    private static PlayerEntity player() {
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> null);
        return new PlayerEntity(user, 1, 1, new UUID(0, 1), new PlayerAbilities(1, (byte) 0, (byte) 0));
    }

    private static EntityData flags(final ActorDataIds word, final ActorFlags... flags) {
        long mask = 0;
        for (final ActorFlags flag : flags) {
            final int bit = flag.getValue() - (word == ActorDataIds.RESERVED_092 ? Long.SIZE : 0);
            assertTrue(bit >= 0 && bit < Long.SIZE);
            mask |= 1L << bit;
        }
        return new EntityData(word.getValue(), EntityDataTypesBedrock.LONG, mask);
    }

    private static List<EntityData> update(final PlayerEntity player, final EntityData... data) {
        final List<EntityData> result = new ArrayList<>();
        player.updateEntityData(data, result);
        return result;
    }

    private static Object value(final List<EntityData> data, final String field) {
        return data.stream().filter(entry -> entry.id() == FIELDS.indexOf(field)).findFirst().orElseThrow().value();
    }

}

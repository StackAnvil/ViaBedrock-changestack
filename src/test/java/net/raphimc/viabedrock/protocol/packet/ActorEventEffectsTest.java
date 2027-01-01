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

import com.google.common.collect.HashBiMap;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.Particle;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.api.model.MolangVariables;
import net.raphimc.viabedrock.api.model.NativeParticlePlaybackMessage;
import net.raphimc.viabedrock.api.model.NativeSquidInk;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.api.model.entity.ArmadilloEntity;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.FoodUseFeed;
import net.raphimc.viabedrock.api.model.entity.DroppedItemEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.model.entity.LivingEntity;
import net.raphimc.viabedrock.api.model.entity.PlayerEntity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.ActorSwingPacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ParticleType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ActorSwingSource;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.HandSlot;
import net.raphimc.viabedrock.protocol.data.enums.java.EntityEvent;
import net.raphimc.viabedrock.protocol.data.enums.java.GameEventType;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.data.generated.java.RegistryKeys;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.model.BaseGameVersion;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.ItemFoodProperties;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class ActorEventEffectsTest {

    @Test
    void attacksSwingOrdinaryMobsAndOnlyAcceptedLocalSwingsReply() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var actor = mock(LivingEntity.class);
        final var player = mock(ClientPlayerEntity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(entities.getClientPlayer()).thenReturn(player);
        when(entities.getEntityByRid(7L)).thenReturn(actor);
        when(entities.getEntityByRid(8L)).thenReturn(player);
        when(actor.javaId()).thenReturn(41);
        when(actor.javaType()).thenReturn(EntityTypes26_4.ZOMBIE);
        when(player.javaType()).thenReturn(EntityTypes26_4.PLAYER);
        when(player.startSwing(HandSlot.Mainhand)).thenReturn(false, true);

        try (var replies = mockStatic(ActorSwingPacketFactory.class)) {
            final var swing = actorEvent(user, 7, 4);
            assertEquals(ClientboundPackets26_4.SWING_ANIMATION, swing.getPacketType());
            assertEquals(41, swing.get(Types.VAR_INT, 0));
            assertEquals(0, swing.get(Types.VAR_INT, 1));
            when(actor.javaType()).thenReturn(EntityTypes26_4.IRON_GOLEM);
            final var golem = actorEvent(user, 7, 4);
            assertEquals(ClientboundPackets26_4.ENTITY_EVENT, golem.getPacketType());
            assertEquals((byte) 4, golem.get(Types.BYTE, 0));

            when(actor.javaType()).thenReturn(EntityTypes26_4.EVOKER_FANGS);
            final var fangs = actorEvent(user, 7, 4);
            assertEquals(ClientboundPackets26_4.ENTITY_EVENT, fangs.getPacketType());
            assertEquals((byte) 4, fangs.get(Types.BYTE, 0));
            verify(actor).playSound("fang");

            assertTrue(actorEvent(user, 8, 4).isCancelled());
            replies.verifyNoInteractions();
            assertEquals(ClientboundPackets26_4.SWING_ANIMATION, actorEvent(user, 8, 4).getPacketType());
            replies.verify(() -> ActorSwingPacketFactory.sendSwing(user, 8L, ActorSwingSource.Attack, HandSlot.Mainhand));
        }
    }

    @Test
    void arrowShakePreservesTheTimerAndRequiresTheReceiver() throws Exception {
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var channels = mock(ChannelStorage.class);
        final var arrow = mock(Entity.class);
        final UUID uuid = UUID.randomUUID();
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(user.get(ChannelStorage.class)).thenReturn(channels);
        when(entities.getEntityByRid(7L)).thenReturn(arrow);
        when(arrow.javaUuid()).thenReturn(uuid);
        when(arrow.javaType()).thenReturn(EntityTypes26_4.ARROW);

        assertTrue(actorEvent(user, 7, 39, 7).isCancelled());
        when(channels.hasChannel("viabedrock:arrow_shake")).thenReturn(true);
        for (final int ticks : new int[]{7, 3, 0}) {
            final var packet = actorEvent(user, 7, 39, ticks);
            assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD, packet.getPacketType());
            assertEquals("viabedrock:arrow_shake", packet.get(Types.STRING, 0));
            assertEquals(uuid, packet.get(Types.UUID, 0));
            assertEquals(ticks, packet.get(Types.VAR_INT, 0));
        }
        when(arrow.javaType()).thenReturn(EntityTypes26_4.PIG);
        assertTrue(actorEvent(user, 7, 39, 7).isCancelled());
    }

    @Test
    void rocketExplosionRequiresNonemptyDisplayDataOnTheCurrentRocket() throws Exception {
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var actor = mock(Entity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(entities.getEntityByRid(7L)).thenReturn(actor);
        when(actor.javaId()).thenReturn(42);
        when(actor.javaType()).thenReturn(EntityTypes26_4.FIREWORK_ROCKET);
        assertTrue(actorEvent(user, 7, 25).isCancelled());

        final var tag = new CompoundTag();
        final var display = new EntityData(16, EntityDataTypesBedrock.TAG, tag);
        when(actor.entityData()).thenReturn(Map.of(ActorDataIds.DISPLAY_TILE_RUNTIME_ID, display));
        assertTrue(actorEvent(user, 7, 25).isCancelled());
        tag.put("Fireworks", new CompoundTag());
        final var packet = actorEvent(user, 7, 25);
        assertEquals(42, packet.get(Types.INT, 0));
        assertEquals((byte) 17, packet.get(Types.BYTE, 0));

        when(actor.javaType()).thenReturn(EntityTypes26_4.SHEEP);
        assertTrue(actorEvent(user, 7, 25).isCancelled());
    }

    @Test
    void totemActivationSkipsRemotePlayersButStillProtectsTheLocalPlayer() throws Exception {
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var local = mock(ClientPlayerEntity.class);
        final var remote = mock(PlayerEntity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(entities.getClientPlayer()).thenReturn(local);
        when(entities.getEntityByRid(7L)).thenReturn(local);
        when(entities.getEntityByRid(8L)).thenReturn(remote);
        when(local.javaType()).thenReturn(EntityTypes26_4.PLAYER);
        when(remote.javaType()).thenReturn(EntityTypes26_4.PLAYER);
        when(local.javaId()).thenReturn(42);

        assertTrue(actorEvent(user, 8, 65).isCancelled());
        final var packet = actorEvent(user, 7, 65);
        assertEquals(ClientboundPackets26_4.ENTITY_EVENT, packet.getPacketType());
        assertEquals(42, packet.get(Types.INT, 0));
        assertEquals((byte) 35, packet.get(Types.BYTE, 0));
    }

    @Test
    void guardianCurseShowsOneSilentApparitionAndPlaysTheBedrockSoundOnlyForTheLocalPlayer() throws Exception {
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var local = mock(ClientPlayerEntity.class);
        final var remote = mock(PlayerEntity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(entities.getClientPlayer()).thenReturn(local);
        when(entities.getEntityByRid(7L)).thenReturn(local);
        when(entities.getEntityByRid(8L)).thenReturn(remote);

        assertTrue(actorEvent(user, 8, 35).isCancelled());
        verify(remote, never()).playSound(anyString());
        final var packet = actorEvent(user, 7, 35);
        assertEquals(ClientboundPackets26_4.GAME_EVENT, packet.getPacketType());
        assertEquals((short) GameEventType.GUARDIAN_ELDER_EFFECT.ordinal(), packet.get(Types.UNSIGNED_BYTE, 0));
        assertEquals(0F, packet.get(Types.FLOAT, 0));
        verify(local).playSound("elderguardian.curse");
    }

    @Test
    void remedyPlaysAtTheOffsetPositionOnlyForZombieVillagers() throws Exception {
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var actor = mock(Entity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(entities.getEntityByRid(7L)).thenReturn(actor);
        when(actor.position()).thenReturn(new Position3f(-2F, 4F, 7F));
        when(actor.javaType()).thenReturn(EntityTypes26_4.ZOMBIE_VILLAGER);
        assertTrue(actorEvent(user, 7, 16).isCancelled());
        when(actor.javaType()).thenReturn(EntityTypes26_4.ZOMBIE);
        assertTrue(actorEvent(user, 7, 16).isCancelled());
        verify(actor).playSound("remedy", new Position3f(-1.5F, 4.5F, 7.5F));
    }

    @Test
    void flowerOffersUseTheLatestDurationAndStopOnExpiryOrCancellation() throws Exception {
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var golem = new LivingEntity(user, 1, 7, "minecraft:iron_golem", 42, UUID.randomUUID(), EntityTypes26_4.IRON_GOLEM);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(entities.getEntityByRid(7L)).thenReturn(golem);
        try (var packets = mockStatic(PacketFactory.class)) {
            assertEquals((byte) 11, actorEvent(user, 7, 19, 2).get(Types.BYTE, 0));
            golem.tick();
            assertEquals((byte) 11, actorEvent(user, 7, 19, 3).get(Types.BYTE, 0));
            golem.tick();
            golem.tick();
            packets.verifyNoInteractions();
            golem.tick();
            packets.verify(() -> PacketFactory.sendJavaEntityEvent(user, golem, EntityEvent.STOP_OFFER_FLOWER));
            packets.clearInvocations();

            assertEquals((byte) 11, actorEvent(user, 7, 19, 450).get(Types.BYTE, 0));
            for (int i = 0; i < 401; i++) {
                golem.tick();
            }
            packets.verify(() -> PacketFactory.sendJavaEntityEvent(user, golem, EntityEvent.OFFER_FLOWER));
            assertEquals((byte) 34, actorEvent(user, 7, 20, 5).get(Types.BYTE, 0));
            for (int i = 0; i < 50; i++) {
                golem.tick();
            }
            packets.verifyNoMoreInteractions();
            assertEquals((byte) 34, actorEvent(user, 7, 19, 0).get(Types.BYTE, 0));
            assertTrue(actorEvent(user, 7, 10).isCancelled());
            when(entities.getEntityByRid(7L)).thenReturn(new LivingEntity(user, 1, 7, "minecraft:sheep", 42, UUID.randomUUID(), EntityTypes26_4.SHEEP));
            assertTrue(actorEvent(user, 7, 19, 5).isCancelled());
        }
    }

    @Test
    void localFeedingSkipsOnlyTheFoodJavaIsAlreadyUsing() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var player = mock(ClientPlayerEntity.class);
        final var items = mock(ItemRewriter.class);
        final var feed = new FoodUseFeed();
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(user.get(ItemRewriter.class)).thenReturn(items);
        when(entities.getClientPlayer()).thenReturn(player);
        when(entities.getEntityByRid(7L)).thenReturn(player);
        when(player.foodUseFeed()).thenReturn(feed);
        when(player.position()).thenReturn(new Position3f(0F, 1.62F, 0F));
        when(player.eyeOffset()).thenReturn(1.62F);
        when(player.rotation()).thenReturn(Position3f.ZERO);
        when(items.itemIdentifier(337)).thenReturn("minecraft:wheat");
        when(items.itemIdentifier(604)).thenReturn("minecraft:honey_bottle");
        when(items.foodProperties(any(BedrockItem.class))).thenReturn(ItemFoodProperties.NONE);
        when(items.javaItem(any(BedrockItem.class))).thenReturn(new StructuredItem(5, 1));
        try (var mappings = new MappingOverrides();
             var particles = mockStatic(PacketFactory.class)) {
            mappings.set("javaParticles", HashBiMap.create(Map.of("minecraft:item", 1)));
            feed.start(337 << 16);
            assertTrue(actorEvent(user, 7, 57, 337 << 16).isCancelled());
            verify(player, never()).playSound(eq("eat"), any(Position3f.class));
            assertTrue(actorEvent(user, 7, 57, 604 << 16).isCancelled());
            verify(player).playSound(eq("drink.honey"), any(Position3f.class));
            particles.verifyNoInteractions();

            feed.stop();
            assertTrue(actorEvent(user, 7, 57, 337 << 16).isCancelled());
            verify(player).playSound(eq("eat"), any(Position3f.class));
            particles.verify(() -> PacketFactory.sendJavaLevelParticles(eq(user),
                    argThat(p -> Math.abs(p.y() - 1.62F) < 0.001F && Math.abs(p.z() - 0.54F) < 0.001F),
                    argThat(p -> p.count() == 5)));
        }
    }

    @Test
    void feedingUsesTheRegisteredItemForSoundAndOnlySpawnsCrumbsForFood() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var actor = mock(Entity.class);
        final var items = mock(ItemRewriter.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(user.get(ItemRewriter.class)).thenReturn(items);
        when(entities.getEntityByRid(7L)).thenReturn(actor);
        when(actor.type()).thenReturn("minecraft:wolf");
        when(actor.position()).thenReturn(new Position3f(2F, 4F, 6F));
        when(actor.rotation()).thenReturn(new Position3f(0F, 0F, 90F));
        when(actor.entityData()).thenReturn(Map.of(
                ActorDataIds.RESERVED_053, new EntityData(53, EntityDataTypesBedrock.FLOAT, 2F),
                ActorDataIds.RESERVED_054, new EntityData(54, EntityDataTypesBedrock.FLOAT, 4F),
                ActorDataIds.RESERVED_038, new EntityData(38, EntityDataTypesBedrock.FLOAT, 0.5F)));
        final Position3f mouth = new Position3f(1.1F, 5.7F, 6F);
        when(items.itemIdentifier(418)).thenReturn("minecraft:bone");
        when(items.itemIdentifier(604)).thenReturn("minecraft:honey_bottle");
        when(items.itemIdentifier(430)).thenReturn("minecraft:potion");
        when(items.itemIdentifier(902)).thenReturn("test:juice");
        when(items.foodProperties(any(BedrockItem.class))).thenAnswer(call ->
                call.<BedrockItem>getArgument(0).identifier() == 902
                        ? new ItemFoodProperties(false, false, true, 0, 0F, "drink") : ItemFoodProperties.NONE);
        when(items.javaItem(any(BedrockItem.class))).thenReturn(new StructuredItem(5, 1));
        try (var mappings = new MappingOverrides();
             var particles = mockStatic(PacketFactory.class)) {
            mappings.set("javaParticles", HashBiMap.create(Map.of("minecraft:item", 1)));
            assertTrue(actorEvent(user, 7, 57, 604 << 16).isCancelled());
            verify(actor).playSound("drink.honey", mouth);
            assertTrue(actorEvent(user, 7, 57, 430 << 16 | 5).isCancelled());
            verify(actor).playSound("drink", mouth);
            assertTrue(actorEvent(user, 7, 57, 902 << 16).isCancelled());
            verify(actor, times(2)).playSound("drink", mouth);
            assertTrue(actorEvent(user, 7, 57, 30000 << 16).isCancelled());
            particles.verifyNoInteractions();
            assertTrue(actorEvent(user, 7, 57, 418 << 16).isCancelled());
            verify(actor).playSound("eat", mouth);
            particles.verify(() -> PacketFactory.sendJavaLevelParticles(eq(user), eq(mouth), argThat(p -> p.count() == 5)));

            when(actor.type()).thenReturn("minecraft:armadillo");
            assertTrue(actorEvent(user, 7, 57, 418 << 16).isCancelled());
            verify(actor).playSound("eat", new Position3f(1.2F, 4.48F, 6F));
        }
    }

    @Test
    void instantDeathPlaysSoundAndSpawnsTheCloudWithoutStartingTheDeathTimer() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var actor = mock(LivingEntity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(user.get(ChannelStorage.class)).thenReturn(new ChannelStorage());
        when(entities.getEntityByRid(7L)).thenReturn(actor);
        when(actor.javaType()).thenReturn(EntityTypes26_4.PIG);
        when(actor.position()).thenReturn(new Position3f(2F, 5F, 6F));
        when(actor.eyeOffset()).thenReturn(1F);
        try (var mappings = new MappingOverrides();
             var particles = mockStatic(PacketFactory.class)) {
            mappings.set("bedrockToJavaParticles", Map.of("minecraft:death_explosion_emitter",
                    new BedrockMappingData.JavaParticle(new Particle(1), 0F, 0F, 0F, 0F, 1)));
            assertTrue(actorEvent(user, 7, 61).isCancelled());
            particles.verify(() -> PacketFactory.sendJavaLevelParticles(eq(user), eq(new Position3f(2F, 5F, 6F)),
                    argThat(p -> p.count() == 0 && p.speed() == 1F && p.offsetY() >= -0.05F && p.offsetY() <= 0.07F)), times(20));
            verify(actor).playSound("death", new Position3f(2F, 4F, 6F));

            when(actor.javaType()).thenReturn(EntityTypes26_4.ENDER_DRAGON);
            when(actor.rotation()).thenReturn(new Position3f(0F, 90F, 0F));
            when(actor.entityData()).thenReturn(Map.of(
                    ActorDataIds.RESERVED_053, new EntityData(53, EntityDataTypesBedrock.FLOAT, 16F),
                    ActorDataIds.RESERVED_054, new EntityData(54, EntityDataTypesBedrock.FLOAT, 8F),
                    ActorDataIds.RESERVED_038, new EntityData(38, EntityDataTypesBedrock.FLOAT, 0.5F)));
            assertTrue(actorEvent(user, 7, 61).isCancelled());
            verify(actor).playSound("death", new Position3f(2F, 5F, 2.5F));
            verify(actor, never()).startDeath();
        }
    }

    @Test
    void javaParticlesFollowTheSilverfishBoxAndWitchSpellHeight() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var actor = mock(Entity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(user.get(ChannelStorage.class)).thenReturn(new ChannelStorage());
        when(entities.getEntityByRid(7L)).thenReturn(actor);
        when(actor.javaType()).thenReturn(EntityTypes26_4.SILVERFISH);
        when(actor.position()).thenReturn(new Position3f(2F, 4F, 6F));
        final EntityData width = mock(EntityData.class);
        final EntityData height = mock(EntityData.class);
        when(width.value()).thenReturn(0.4F);
        when(height.value()).thenReturn(0.3F);
        when(actor.entityData()).thenReturn(Map.of(ActorDataIds.RESERVED_053, width, ActorDataIds.RESERVED_054, height));
        try (var mappings = new MappingOverrides();
             var particles = mockStatic(PacketFactory.class)) {
            final var particle = new BedrockMappingData.JavaParticle(new Particle(1), 0F, 0F, 0F, 0F, 1);
            mappings.set("bedrockToJavaParticles", Map.of("minecraft:witchspell_emitter", particle.withCount(35),
                    "minecraft:silverfish_grief_emitter", particle));
            assertTrue(actorEvent(user, 7, 27).isCancelled());
            particles.verify(() -> PacketFactory.sendJavaLevelParticles(eq(user), argThat(p -> p.x() >= 1.4F && p.x() <= 2.4F
                    && p.y() >= 3.8F && p.y() <= 4.3F && p.z() >= 5.4F && p.z() <= 6.4F), argThat(p -> p.count() == 0 && p.speed() == 1F && p.offsetX() >= 0F && p.offsetY() >= 0F && p.offsetZ() >= 0F
                    && Math.abs(Math.sqrt(p.offsetX() * p.offsetX() + p.offsetY() * p.offsetY() + p.offsetZ() * p.offsetZ()) - 0.1) < 0.00001)), times(20));
            particles.clearInvocations();
            when(actor.javaType()).thenReturn(EntityTypes26_4.WITCH);
            assertTrue(actorEvent(user, 7, 24).isCancelled());
            particles.verify(() -> PacketFactory.sendJavaLevelParticles(eq(user), argThat(p -> p.y() >= 4.5F && p.y() <= 4.63F),
                    argThat(p -> p.count() == 0 && p.speed() == 1F && p.offsetY() >= 0F && p.offsetY() <= 0.08251F)), atLeast(10));
        }
    }

    @Test
    void witchAndSilverfishEmitOnlyTheirOwnWorldEffects() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var actor = mock(Entity.class);
        final var channels = new ChannelStorage();
        final var chunks = mock(ChunkTracker.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(user.get(ChannelStorage.class)).thenReturn(channels);
        when(user.get(ChunkTracker.class)).thenReturn(chunks);
        when(chunks.getDimension()).thenReturn(Dimension.OVERWORLD);
        when(entities.getEntityByRid(7L)).thenReturn(actor);
        when(actor.javaType()).thenReturn(EntityTypes26_4.WITCH);
        final Position3f feet = new Position3f(2F, 4F, 6F);
        when(actor.position()).thenReturn(feet);
        try (var mappings = new MappingOverrides()) {
            final var particle = new BedrockMappingData.JavaParticle(new Particle(1), 0F, 0F, 0F, 0F, 1);
            mappings.set("bedrockToJavaParticles", Map.of("minecraft:witchspell_emitter", particle.withCount(35),
                    "minecraft:silverfish_grief_emitter", particle));
            assertTrue(actorEvent(user, 7, 27).isCancelled());
            channels.addChannels(List.of(NativeParticlePlaybackMessage.CHANNEL));
            final var spell = actorEvent(user, 7, 24).get(NativeParticlePlaybackMessage.TYPE, 0);
            assertEquals("minecraft:witchspell_emitter", spell.effect().identifier());
            assertEquals(feet, spell.origin());
            assertNull(spell.actor());
            assertTrue(spell.fallback().length > 0);
            when(actor.javaType()).thenReturn(EntityTypes26_4.SILVERFISH);
            assertTrue(actorEvent(user, 7, 24).isCancelled());
            final EntityData width = mock(EntityData.class);
            final EntityData height = mock(EntityData.class);
            final EntityData scale = mock(EntityData.class);
            when(width.value()).thenReturn(0.8F);
            when(height.value()).thenReturn(0.6F);
            when(scale.value()).thenReturn(0.5F);
            when(actor.entityData()).thenReturn(Map.of(ActorDataIds.RESERVED_053, width, ActorDataIds.RESERVED_054, height, ActorDataIds.RESERVED_038, scale));
            final var merge = actorEvent(user, 7, 27).get(NativeParticlePlaybackMessage.TYPE, 0);
            assertEquals("minecraft:silverfish_grief_emitter", merge.effect().identifier());
            assertEquals(feet, merge.origin());
            assertNull(merge.actor());
            assertEquals(List.of(new MolangVariables.Member("variable.aabb", new MolangVariables.Members(List.of(
                    new MolangVariables.Member("x", new MolangVariables.Scalar(0.4F)),
                    new MolangVariables.Member("y", new MolangVariables.Scalar(0.3F)),
                    new MolangVariables.Member("z", new MolangVariables.Scalar(0.4F)))))), merge.variables().entries());
        }
    }

    @Test
    void treasureHuntSendsThreeFireworksBehindRotatedArmorStands() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var actor = mock(Entity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(entities.getEntityByRid(7L)).thenReturn(actor);
        when(actor.javaType()).thenReturn(EntityTypes26_4.ARMOR_STAND);
        when(actor.position()).thenReturn(new Position3f(2F, 4F, 6F));
        when(actor.rotation()).thenReturn(new Position3f(0F, 90F, 0F));
        try (var mappings = new MappingOverrides();
             var particles = mockStatic(PacketFactory.class)) {
            mappings.set("bedrockToJavaLevelEventParticles", Map.of(ParticleType.Fireworks,
                    new BedrockMappingData.JavaParticle(new Particle(9), 0F, 0F, 0F, 0F, 0)));
            assertTrue(actorEvent(user, 7, 72).isCancelled());
            particles.verify(() -> PacketFactory.sendJavaLevelParticles(eq(user), eq(new Position3f(3.5F, 4F, 6F)),
                    argThat(p -> p.particle().id() == 9 && p.count() == 1 && p.speed() == 0.01F)), times(3));
            particles.verifyNoMoreInteractions();
        }
    }

    @Test
    void villagersShowFiveParticlesAboveTheBodyAndOtherActorsIgnoreMoodEvents() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var actor = mock(Entity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(entities.getEntityByRid(7L)).thenReturn(actor);
        when(actor.javaType()).thenReturn(EntityTypes26_4.VILLAGER);
        when(actor.position()).thenReturn(Position3f.ZERO);
        try (var mappings = new MappingOverrides();
             var particles = mockStatic(PacketFactory.class)) {
            mappings.set("javaParticles", HashBiMap.create(Map.of("minecraft:heart", 1, "minecraft:angry_villager", 2, "minecraft:happy_villager", 3)));
            for (int event = 21; event <= 23; event++) {
                particles.clearInvocations();
                assertTrue(actorEvent(user, 7, event).isCancelled());
                final int id = event - 20;
                particles.verify(() -> PacketFactory.sendJavaLevelParticles(eq(user), eq(new Position3f(0F, 1F, 0F)),
                        argThat(p -> p.particle().id() == id && p.count() == 1)), times(5));
                particles.verifyNoMoreInteractions();
            }
            particles.clearInvocations();
            when(actor.javaType()).thenReturn(EntityTypes26_4.WANDERING_TRADER);
            assertTrue(actorEvent(user, 7, 22).isCancelled());
            assertTrue(actorEvent(user, 7, 23).isCancelled());
            particles.verifyNoInteractions();
        }
    }

    @Test
    void tamingLoveAndGrowthShowParticlesOnArmorStands() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var actor = mock(Entity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(entities.getEntityByRid(7L)).thenReturn(actor);
        when(actor.javaType()).thenReturn(EntityTypes26_4.ARMOR_STAND);
        when(actor.position()).thenReturn(new Position3f(2F, 5F, 3F));
        when(actor.eyeOffset()).thenReturn(1F);
        try (var mappings = new MappingOverrides();
             var particles = mockStatic(PacketFactory.class)) {
            mappings.set("javaParticles", HashBiMap.create(Map.of("minecraft:smoke", 1, "minecraft:heart", 2, "minecraft:happy_villager", 3)));
            for (final int event : new int[]{6, 7, 21, 60}) {
                particles.clearInvocations();
                assertTrue(actorEvent(user, 7, event).isCancelled());
                final int id = event == 6 ? 1 : event == 60 ? 3 : 2;
                particles.verify(() -> PacketFactory.sendJavaLevelParticles(eq(user), eq(new Position3f(2F, 4.5F, 3F)),
                        argThat(p -> p.particle().id() == id && p.count() == 1 && p.speed() == 0.02F)), times(event == 21 ? 3 : 7));
                particles.verifyNoMoreInteractions();
            }
        }
    }

    @Test
    void fleeingDimsOnlyGlowSquidsAndRestartsTheFiveSecondTimer() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var channel = new EmbeddedChannel();
        channel.freezeTime();
        when(user.getChannel()).thenReturn(channel);
        final var squid = mock(Entity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(entities.getEntityByRid(7L)).thenReturn(squid);
        when(squid.javaId()).thenReturn(42);
        when(squid.position()).thenReturn(Position3f.ZERO);
        when(squid.rotation()).thenReturn(Position3f.ZERO);
        when(squid.getJavaEntityDataIndex(EntityDataFields.DARK_TICKS_REMAINING)).thenReturn(23);

        try (var mappings = new MappingOverrides();
             var particles = mockStatic(PacketFactory.class)) {
            mappings.set("javaParticles", HashBiMap.create(Map.of("minecraft:squid_ink", 1, "minecraft:glow_squid_ink", 2, "minecraft:bubble", 3)));
            when(squid.javaType()).thenReturn(EntityTypes26_4.SQUID);
            assertTrue(actorEvent(user, 7, 15).isCancelled());
            verify(squid).playSound("squid.ink_squirt");

            when(squid.javaType()).thenReturn(EntityTypes26_4.GLOW_SQUID);
            for (int i = 0; i < 2; i++) {
                final var packet = actorEvent(user, 7, 15);
                assertEquals(ClientboundPackets26_4.SET_ENTITY_DATA, packet.getPacketType());
                assertEquals(42, packet.get(Types.VAR_INT, 0));
                final var data = packet.get(VersionedTypes.V26_4.entityDataList, 0).getFirst();
                assertEquals(23, data.id());
                assertSame(VersionedTypes.V26_4.entityDataTypes().varIntType, data.dataType());
                assertEquals(100, (int) data.value());
            }
            verify(squid, times(2)).playSound("glow_squid.ink_squirt");
            channel.advanceTimeBy(449, TimeUnit.MILLISECONDS);
            channel.runScheduledPendingTasks();
            particles.verify(() -> PacketFactory.sendJavaLevelParticles(eq(user), eq(Position3f.ZERO),
                    argThat(p -> p.particle().id() == 3 && p.count() == 0 && p.speed() == 1F)), times(15));
            particles.verifyNoMoreInteractions();

            // Ink belongs to the original location even when the actor moves away.
            when(squid.position()).thenReturn(new Position3f(3F, 2F, 1F));
            channel.advanceTimeBy(1, TimeUnit.MILLISECONDS);
            channel.runScheduledPendingTasks();
            particles.verify(() -> PacketFactory.sendJavaLevelParticles(eq(user), eq(Position3f.ZERO),
                    argThat(p -> p.particle().id() == 1 && p.count() == 0 && p.speed() == 1F && p.offsetY() > 0F)), times(15));
            particles.verify(() -> PacketFactory.sendJavaLevelParticles(eq(user), eq(Position3f.ZERO),
                    argThat(p -> p.particle().id() == 2 && p.count() == 0 && p.speed() == 1F && p.offsetY() > 0F)), times(30));
            particles.verifyNoMoreInteractions();

            particles.clearInvocations();
            when(squid.entityFlags()).thenReturn(Set.of(ActorFlags.BABY));
            actorEvent(user, 7, 15);
            channel.advanceTimeBy(450, TimeUnit.MILLISECONDS);
            channel.runScheduledPendingTasks();
            particles.verify(() -> PacketFactory.sendJavaLevelParticles(eq(user), eq(new Position3f(3F, 2F, 1F)),
                    argThat(p -> p.particle().id() == 2 && p.count() == 0 && p.offsetY() > 0F)), times(8));

            actorEvent(user, 7, 15);
            particles.clearInvocations();
            when(user.get(EntityTracker.class)).thenReturn(mock(EntityTracker.class));
            channel.advanceTimeBy(1, TimeUnit.SECONDS);
            channel.runScheduledPendingTasks();
            particles.verifyNoInteractions();
        } finally {
            channel.finishAndReleaseAll();
        }
    }

    private static PacketWrapperImpl actorEvent(final UserConnection user, final int runtimeId, final int event) throws Exception {
        return actorEvent(user, runtimeId, event, 0);
    }

    private static PacketWrapperImpl actorEvent(final UserConnection user, final int runtimeId, final int event, final int data) throws Exception {
        final var protocol = new BedrockProtocol() {
            PacketWrapperImpl handle() throws Exception {
                final var input = Unpooled.buffer();
                BedrockTypes.UNSIGNED_VAR_LONG.writePrimitive(input, runtimeId);
                input.writeByte(event);
                BedrockTypes.VAR_INT.writePrimitive(input, data);
                input.writeBoolean(false);
                try {
                    final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.ENTITY_EVENT, input, user);
                    final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
                    mapping.applyType(packet);
                    mapping.handler().handle(packet);
                    assertEquals(0, input.readableBytes());
                    return packet;
                } finally {
                    input.release();
                }
            }
        };
        EntityPackets.register(protocol);
        return protocol.handle();
    }

    @Test
    void localHurtWithoutDamagePlaysTheCauseSoundWithoutFlashing() throws Exception {
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var session = mock(GameSessionStorage.class);
        final var player = mock(ClientPlayerEntity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(user.get(ChannelStorage.class)).thenReturn(new ChannelStorage());
        when(user.get(GameSessionStorage.class)).thenReturn(session);
        when(session.getBedrockBaseGameVersion()).thenReturn(BaseGameVersion.parse("1.17.0"));
        when(entities.getClientPlayer()).thenReturn(player);
        when(entities.getEntityByRid(7L)).thenReturn(player);

        assertTrue(actorEvent(user, 7, 81, 9).isCancelled());
        verify(player).playSound("mob.player.hurt_drown");
    }

    @Test
    void localDeathPlaysEvenIfTheHealthUpdateArrivedFirst() throws Exception {
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var player = mock(ClientPlayerEntity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(user.get(ChannelStorage.class)).thenReturn(new ChannelStorage());
        when(entities.getClientPlayer()).thenReturn(player);
        when(entities.getEntityByRid(7L)).thenReturn(player);
        when(player.type()).thenReturn("minecraft:player");
        when(player.isDead()).thenReturn(true);

        assertTrue(actorEvent(user, 7, 3).isCancelled());
        verify(player).playSound("death");
    }

    @Test
    void localBerryDamageLetsJavaPlayTheHurtSoundOnce() throws Exception {
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var session = mock(GameSessionStorage.class);
        final var player = mock(ClientPlayerEntity.class);
        final var chunks = mock(ChunkTracker.class);
        final var blocks = mock(BlockStateRewriter.class);
        final var registries = new CompoundTag();
        final var damageTypes = new CompoundTag();
        final var bush = new CompoundTag();
        bush.putString("effects", "poking");
        damageTypes.put("minecraft:cactus", new CompoundTag());
        damageTypes.put("minecraft:sweet_berry_bush", bush);
        registries.put(RegistryKeys.DAMAGE_TYPE, damageTypes);
        when(session.getJavaRegistries()).thenReturn(registries);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(user.get(ChannelStorage.class)).thenReturn(new ChannelStorage());
        when(user.get(GameSessionStorage.class)).thenReturn(session);
        when(user.get(ChunkTracker.class)).thenReturn(chunks);
        when(user.get(BlockStateRewriter.class)).thenReturn(blocks);
        when(entities.getClientPlayer()).thenReturn(player);
        when(entities.getEntityByRid(7L)).thenReturn(player);
        when(player.user()).thenReturn(user);
        when(player.boundingBoxDimensions()).thenReturn(new Entity.BoundingBoxDimensions(Optional.empty(), Optional.empty()));
        when(player.javaPosition()).thenReturn(new Position3f(0.8F, 63F, 1.5F));
        when(chunks.getBlockState(new BlockPosition(1, 63, 1))).thenReturn(42);
        when(blocks.blockState(42)).thenReturn(BlockState.fromString("minecraft:sweet_berry_bush[growth=3]"));

        final var packet = actorEvent(user, 7, 2, 1);
        assertEquals(ClientboundPackets26_4.DAMAGE_EVENT, packet.getPacketType());
        assertEquals(1, packet.get(Types.VAR_INT, 1));
        verify(player, never()).playSound(anyString());
    }

    @Test
    void contactUsesTheCurrentBerryBushEvenInOlderWorlds() throws Exception {
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var session = mock(GameSessionStorage.class);
        final var player = mock(PlayerEntity.class);
        final var chunks = mock(ChunkTracker.class);
        final var blocks = mock(BlockStateRewriter.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(user.get(GameSessionStorage.class)).thenReturn(session);
        when(session.getBedrockBaseGameVersion()).thenReturn(BaseGameVersion.parse("1.16.220"));
        when(user.get(ChunkTracker.class)).thenReturn(chunks);
        when(user.get(BlockStateRewriter.class)).thenReturn(blocks);
        when(entities.getEntityByRid(7L)).thenReturn(player);
        when(player.user()).thenReturn(user);
        when(player.boundingBoxDimensions()).thenReturn(new Entity.BoundingBoxDimensions(Optional.of(0.6F), Optional.of(1.8F)));
        when(player.javaPosition()).thenReturn(new Position3f(0.2F, 63F, 1.5F));
        when(chunks.getBlockState(new BlockPosition(-1, 63, 1))).thenReturn(42, 43);
        when(blocks.blockState(42)).thenReturn(BlockState.fromString("minecraft:sweet_berry_bush[growth=3]"));
        when(blocks.blockState(43)).thenReturn(BlockState.fromString("minecraft:air"));

        assertTrue(actorEvent(user, 7, 81, 0).isCancelled());
        verify(player).playSound("hurt");
        assertTrue(actorEvent(user, 7, 81, 1).isCancelled());
        verify(player).playSound("block.sweet_berry_bush.hurt");
        assertTrue(actorEvent(user, 7, 81, 1).isCancelled());
        when(chunks.getBlockState(new BlockPosition(-1, 63, 1))).thenReturn(42);
        when(player.javaPosition()).thenReturn(new Position3f(0.2995F, 63F, 1.5F));
        assertTrue(actorEvent(user, 7, 81, 1).isCancelled());
        verify(player, times(3)).playSound("hurt");
    }

    @Test
    void remoteHurtSoundRespectsTheWorldVersionAndDamageCause() throws Exception {
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var session = mock(GameSessionStorage.class);
        final var player = mock(PlayerEntity.class);
        final var mob = mock(LivingEntity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(user.get(GameSessionStorage.class)).thenReturn(session);
        when(entities.getEntityByRid(7L)).thenReturn(player);
        when(entities.getEntityByRid(8L)).thenReturn(mob);

        when(session.getBedrockBaseGameVersion()).thenReturn(BaseGameVersion.parse("1.17.0"));
        for (final int cause : new int[]{6, 7, 22, 9, 27, 8}) {
            assertTrue(actorEvent(user, 7, 81, cause).isCancelled());
        }
        verify(player, times(3)).playSound("mob.player.hurt_on_fire");
        verify(player).playSound("mob.player.hurt_drown");
        verify(player).playSound("mob.player.hurt_freeze");
        verify(player).playSound("hurt");
        assertTrue(actorEvent(user, 8, 81, 9).isCancelled());
        verify(mob).playSound("hurt");

        when(session.getBedrockBaseGameVersion()).thenReturn(BaseGameVersion.parse("1.16.220"));
        assertTrue(actorEvent(user, 7, 81, 9).isCancelled());
        verify(player, times(2)).playSound("hurt");
    }

    @Test
    void hurtFeedbackFollowsCurrentTurtleAgeGoatVariantAndArmadilloState() throws Exception {
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(user.get(GameSessionStorage.class)).thenReturn(mock(GameSessionStorage.class));
        final var turtle = mock(LivingEntity.class);
        when(turtle.type()).thenReturn("minecraft:turtle");
        when(entities.getEntityByRid(7L)).thenReturn(turtle);
        when(turtle.entityFlags()).thenReturn(Set.of(ActorFlags.BABY));
        assertTrue(actorEvent(user, 7, 81, 2).isCancelled());
        verify(turtle).playSound("hurt.baby");
        actorEvent(user, 7, 3, 0);
        verify(turtle).playSound("death.baby");
        when(turtle.entityFlags()).thenReturn(Set.of());
        actorEvent(user, 7, 81, 2);
        verify(turtle).playSound("hurt");

        final var goat = mock(LivingEntity.class);
        when(goat.type()).thenReturn("minecraft:goat");
        when(entities.getEntityByRid(8L)).thenReturn(goat);
        actorEvent(user, 8, 81, 2);
        verify(goat).playSound("hurt");
        final var variant = new EntityData(ActorDataIds.VARIANT.getValue(), EntityDataTypesBedrock.INT, 1);
        when(goat.entityData()).thenReturn(Map.of(ActorDataIds.VARIANT, variant));
        actorEvent(user, 8, 81, 2);
        verify(goat).playSound("hurt.screamer");
        actorEvent(user, 8, 3, 0);
        verify(goat).playSound("death.screamer");

        final var armadillo = mock(ArmadilloEntity.class);
        when(entities.getEntityByRid(9L)).thenReturn(armadillo);
        doCallRealMethod().when(armadillo).translateState(anyString(), anyList());
        when(armadillo.isRolledUp()).thenCallRealMethod();
        actorEvent(user, 9, 81, 2);
        armadillo.translateState("rolled_up", new ArrayList<>());
        actorEvent(user, 9, 81, 2);
        armadillo.translateState("rolled_up_unrolling", new ArrayList<>());
        actorEvent(user, 9, 81, 2);
        armadillo.translateState("unrolled", new ArrayList<>());
        actorEvent(user, 9, 81, 2);
        verify(armadillo, times(2)).playSound("hurt.reduced");
        verify(armadillo, times(2)).playSound("hurt");
    }

    @Test
    void guardianDamageAndDeathFollowTheWaterAtItsCurrentFeet() throws Exception {
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var chunks = mock(ChunkTracker.class);
        final var guardian = mock(LivingEntity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(user.get(ChunkTracker.class)).thenReturn(chunks);
        when(user.get(GameSessionStorage.class)).thenReturn(mock(GameSessionStorage.class));
        when(entities.getEntityByRid(7L)).thenReturn(guardian);
        when(guardian.user()).thenReturn(user);
        when(guardian.type()).thenReturn("minecraft:guardian");
        when(guardian.javaPosition()).thenReturn(new Position3f(-0.2F, 63.5F, 1.5F));
        when(chunks.hasWater(new BlockPosition(-1, 63, 1))).thenReturn(true);

        actorEvent(user, 7, 81, 2);
        verify(guardian).playSound("hurt.in.water");
        when(guardian.javaPosition()).thenReturn(new Position3f(0.2F, 63.5F, 1.5F));
        actorEvent(user, 7, 81, 2);
        verify(guardian).playSound("hurt");
        when(guardian.javaPosition()).thenReturn(new Position3f(-0.2F, 63.5F, 1.5F));
        actorEvent(user, 7, 3, 0);
        verify(guardian).playSound("death.in.water");
    }

    @Test
    void droppedItemsIgnoreMobDamageAndDeathButStillEmitBaseActorParticles() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var drop = mock(DroppedItemEntity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(user.get(ChannelStorage.class)).thenReturn(new ChannelStorage());
        when(entities.getEntityByRid(7L)).thenReturn(drop);
        when(drop.javaType()).thenReturn(EntityTypes26_4.ITEM);
        final Position3f position = new Position3f(2F, 5F, 6F);
        when(drop.position()).thenReturn(position);
        try (var mappings = new MappingOverrides();
             var packets = mockStatic(PacketFactory.class)) {
            assertTrue(actorEvent(user, 7, 3).isCancelled());
            verify(drop, never()).playSound("death");
            assertTrue(actorEvent(user, 7, 2).isCancelled());
            assertTrue(actorEvent(user, 7, 81).isCancelled());
            verify(drop, never()).playSound("hurt");
            packets.verifyNoInteractions();

            mappings.set("bedrockToJavaLevelEventParticles", Map.of(ParticleType.BalloonGas,
                    new BedrockMappingData.JavaParticle(new Particle(1), 0F, 0F, 0F, 0F, 1)));
            mappings.set("javaParticles", HashBiMap.create(Map.of("minecraft:block", 2)));
            mappings.set("javaBlockStates", HashBiMap.create(Map.of(BlockState.fromString("minecraft:white_wool"), 23,
                    BlockState.fromString("minecraft:red_wool"), 45)));
            assertEquals(ClientboundPackets26_4.LEVEL_PARTICLES, actorEvent(user, 7, 71).getPacketType());
            packets.verify(() -> PacketFactory.writeJavaLevelParticles(any(), eq(position),
                    argThat(p -> p.count() == 10 && p.particle().getArguments().getFirst().getValue().equals(23))));
            packets.verify(() -> PacketFactory.sendJavaLevelParticles(eq(user), eq(position),
                    argThat(p -> p.count() == 0 && p.speed() == 1F && Math.abs(p.offsetX()) <= 0.2F
                            && Math.abs(p.offsetY()) <= 0.2F && Math.abs(p.offsetZ()) <= 0.2F)), times(10));
            verify(drop).playSound("balloonpop");
            when(drop.entityData()).thenReturn(Map.of(
                    ActorDataIds.COLOR_INDEX, new EntityData(3, EntityDataTypesBedrock.BYTE, (byte) 30),
                    ActorDataIds.RESERVED_053, new EntityData(53, EntityDataTypesBedrock.FLOAT, 2F),
                    ActorDataIds.RESERVED_054, new EntityData(54, EntityDataTypesBedrock.FLOAT, 1F)));
            actorEvent(user, 7, 71);
            packets.verify(() -> PacketFactory.writeJavaLevelParticles(any(), eq(new Position3f(2F, 5.5F, 6F)),
                    argThat(p -> p.offsetX() == 0.75F && p.particle().getArguments().getFirst().getValue().equals(45))));
        }
    }

    @Test
    void drinkEventsSelectTheMobSoundAndIgnoreNonLivingActors() throws Exception {
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var trader = mock(LivingEntity.class);
        final var projectile = mock(Entity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(entities.getEntityByRid(7L)).thenReturn(trader);
        when(entities.getEntityByRid(8L)).thenReturn(projectile);

        for (final int event : new int[]{29, 78}) {
            assertTrue(actorEvent(user, 7, event).isCancelled());
            assertTrue(actorEvent(user, 8, event).isCancelled());
        }
        verify(trader).playSound("drink");
        verify(trader).playSound("drink.milk");
        verify(projectile, never()).playSound(anyString());
    }

    @Test
    void inkReceiverGetsOneWorldBurstInsteadOfTheFallbackParticles() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var channels = mock(ChannelStorage.class);
        final var squid = mock(Entity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(user.get(ChannelStorage.class)).thenReturn(channels);
        when(channels.hasChannel(NativeSquidInk.CHANNEL)).thenReturn(true);
        when(entities.getEntityByRid(7L)).thenReturn(squid);
        when(squid.javaType()).thenReturn(EntityTypes26_4.GLOW_SQUID);
        when(squid.entityFlags()).thenReturn(Set.of(ActorFlags.BABY));
        final var origin = new Position3f(-5F, 63F, 9F);
        when(squid.position()).thenReturn(origin);
        when(squid.rotation()).thenReturn(Position3f.ZERO);
        final var payload = mock(PacketWrapper.class);
        final var buffer = Unpooled.buffer();
        try (var packets = mockStatic(PacketWrapper.class);
             var particles = mockStatic(PacketFactory.class)) {
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user)).thenReturn(payload);
            assertEquals(ClientboundPackets26_4.SET_ENTITY_DATA, actorEvent(user, 7, 15).getPacketType());
            final var burst = ArgumentCaptor.forClass(NativeSquidInk.class);
            verify(payload).write(eq(NativeSquidInk.TYPE), burst.capture());
            verify(payload).send(BedrockProtocol.class);
            particles.verifyNoInteractions();
            NativeSquidInk.TYPE.write(buffer, burst.getValue());
            final var decoded = NativeSquidInk.TYPE.read(buffer);
            assertEquals(origin, decoded.origin());
            assertEquals(-0.25F, decoded.behind().z());
            assertTrue(decoded.glow());
            assertTrue(decoded.baby());
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }

    @Test
    void fleeingEventIsIgnoredForOtherActors() {
        // Only the native Squid and GlowSquid classes override the fleeing event.
        assertNull(EntityPackets.squidInk(EntityTypes26_4.COD));
    }

    @Test
    void balloonGasUsesThePackDirectionWithoutOverridingItsInitialSpeed() throws Exception {
        final var message = directedParticle(ParticleType.BalloonGas, new Position3f(0.1F, 0F, -0.15F));
        assertEquals("minecraft:balloon_gas_particle", message.effect().identifier());
        assertEquals(List.of(new MolangVariables.Member("variable.direction", new MolangVariables.Members(List.of(
                new MolangVariables.Member("x", new MolangVariables.Scalar(0.1F)),
                new MolangVariables.Member("y", new MolangVariables.Scalar(0F)),
                new MolangVariables.Member("z", new MolangVariables.Scalar(-0.15F)))))), message.variables().entries());
    }

    @Test
    void breathEmitterCarriesDirectionAndSpeedWithJavaFallback() throws Exception {
        final var message = directedParticle(ParticleType.DragonBreathFire, new Position3f(0F, 0F, -0.25F));
        assertEquals("minecraft:dragon_breath_fire", message.effect().identifier());
        assertEquals(List.of(new MolangVariables.Member("variable.actor", new MolangVariables.Members(List.of(
                new MolangVariables.Member("direction_x", new MolangVariables.Scalar(0F)),
                new MolangVariables.Member("direction_y", new MolangVariables.Scalar(0F)),
                new MolangVariables.Member("direction_z", new MolangVariables.Scalar(-1F)),
                new MolangVariables.Member("speed", new MolangVariables.Scalar(0.25F)))))), message.variables().entries());
    }

    private static NativeParticlePlaybackMessage directedParticle(final ParticleType type, final Position3f velocity) throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var user = mock(UserConnection.class);
        final var channels = new ChannelStorage();
        channels.addChannels(List.of(NativeParticlePlaybackMessage.CHANNEL));
        final var chunks = mock(ChunkTracker.class);
        when(user.get(ChannelStorage.class)).thenReturn(channels);
        when(user.get(ChunkTracker.class)).thenReturn(chunks);
        when(chunks.getDimension()).thenReturn(Dimension.OVERWORLD);
        final var packet = spy(new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, null, user));
        doNothing().when(packet).send(BedrockProtocol.class);
        final var origin = new Position3f(2F, 5F, -4F);
        try (var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.LEVEL_PARTICLES, user)).thenReturn(packet);
            WorldEffectPackets.sendDirectedParticle(user, type,
                    new EntityPackets.DirectedParticle(origin, velocity),
                    new BedrockMappingData.JavaParticle(new Particle(9), 0F, 0F, 0F, 0F, 0));
        }
        verify(packet).send(BedrockProtocol.class);
        final var message = packet.get(NativeParticlePlaybackMessage.TYPE, 0);
        assertEquals(origin, message.origin());
        assertTrue(message.fallback().length > 0);
        return message;
    }

    @Test
    void onlySittingDragonsOverrideTheBreathPitch() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var actor = mock(Entity.class);
        when(user.get(ChannelStorage.class)).thenReturn(new ChannelStorage());
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(entities.getEntityByRid(7L)).thenReturn(actor);
        when(actor.entityFlags()).thenReturn(Set.of(ActorFlags.SITTING));
        when(actor.position()).thenReturn(new Position3f(2F, 4F, 6F));
        when(actor.rotation()).thenReturn(new Position3f(30F, 0F, 0F));
        try (var mappings = new MappingOverrides();
             var particles = mockStatic(PacketFactory.class)) {
            mappings.set("bedrockToJavaLevelEventParticles", Map.of(ParticleType.DragonBreathFire,
                    new BedrockMappingData.JavaParticle(new Particle(9), 0F, 0F, 0F, 0F, 0)));
            when(actor.javaType()).thenReturn(EntityTypes26_4.PIG);
            when(actor.type()).thenReturn("minecraft:pig");
            when(actor.entityData()).thenReturn(Map.of(
                    ActorDataIds.RESERVED_053, new EntityData(53, EntityDataTypesBedrock.FLOAT, 1F),
                    ActorDataIds.RESERVED_054, new EntityData(54, EntityDataTypesBedrock.FLOAT, 1F)));
            assertTrue(actorEvent(user, 7, 68).isCancelled());
            // The common random ring offset cancels when comparing axes of the head at (2, 4.85, 6.85).
            particles.verify(() -> PacketFactory.sendJavaLevelParticles(eq(user),
                    argThat(pos -> pos != null && Math.abs(pos.y() - pos.x() - 2.85F) < 0.0001F
                            && Math.abs(pos.z() - pos.y() - 2F) < 0.0001F),
                    argThat(p -> Math.abs(p.offsetY() - 0.3F) < 0.0001F)), times(48));

            when(actor.javaType()).thenReturn(EntityTypes26_4.ENDER_DRAGON);
            when(actor.rotation()).thenReturn(new Position3f(30F, 0F, 90F));
            when(actor.entityData()).thenReturn(Map.of(
                    ActorDataIds.RESERVED_053, new EntityData(53, EntityDataTypesBedrock.FLOAT, 16F),
                    ActorDataIds.RESERVED_054, new EntityData(54, EntityDataTypesBedrock.FLOAT, 8F)));
            assertTrue(actorEvent(user, 7, 68).isCancelled());
            // Each ring adds one random offset to all axes of the rotated head at (9, 6, 6).
            particles.verify(() -> PacketFactory.sendJavaLevelParticles(eq(user),
                    argThat(pos -> pos != null && Math.abs(pos.x() - pos.y() - 3F) < 0.0001F && pos.z() == pos.y()),
                    argThat(p -> Math.abs(p.offsetY() + 0.424264F) < 0.0001F)), times(48));
        }
    }

    @Test
    void dragonBreathFansRingsOfSixFromTheHeadAndTurnsEachRing() {
        final AtomicInteger ring = new AtomicInteger();
        // One Gaussian sample per ring, added to all three axes at half scale.
        final List<EntityPackets.DirectedParticle> particles = EntityPackets.dragonBreath(new Position3f(0F, -0.6F, 0.8F),
                new Position3f(10F, 70F, -5F), () -> ring.getAndIncrement() * 2D);

        assertEquals(48, particles.size());
        assertEquals(new Position3f(10F, 70F, -5F), particles.get(0).position());
        assertEquals(new Position3f(11F, 71F, -4F), particles.get(6).position());
        assertSame(particles.get(6).position(), particles.get(11).position());
        // Only the first particle has no horizontal motion. The fan travels opposite the rotated view.
        assertVelocity(0F, 0.36F, 0F, particles.get(0));
        assertVelocity(0.045255F, 0.36F, -0.045255F, particles.get(1));
        assertVelocity(0.22627F, 0.36F, -0.22627F, particles.get(5));
        // The next ring turns the direction by about 11.25 degrees.
        assertVelocity(0.035556F, 0.36F, -0.053214F, particles.get(7));
    }

    private static void assertVelocity(final float x, final float y, final float z, final EntityPackets.DirectedParticle particle) {
        assertEquals(x, particle.velocity().x(), 1.0E-5F);
        assertEquals(y, particle.velocity().y(), 1.0E-5F);
        assertEquals(z, particle.velocity().z(), 1.0E-5F);
    }

}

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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.api.model.PlayerInputPermissions;
import net.raphimc.viabedrock.api.model.PlayerMiningInput;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.Direction;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.GameType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerActionType;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.BlockInteractionSoundTracker;
import net.raphimc.viabedrock.protocol.storage.BreakingTracker;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MiningInputPacketTest {

    private static UserConnection survivalConnection() {
        final UserConnection user = mock(UserConnection.class);
        final ProtocolInfo info = mock(ProtocolInfo.class);
        when(user.getProtocolInfo()).thenReturn(info);
        when(info.getClientState()).thenReturn(State.PLAY);
        final ChannelStorage channels = new ChannelStorage();
        channels.addChannels(List.of(PlayerInputPermissions.CHANNEL));
        when(user.get(ChannelStorage.class)).thenReturn(channels);
        final GameSessionStorage session = mock(GameSessionStorage.class);
        when(session.isBlockBreakingServerAuthoritative()).thenReturn(true);
        when(session.getLevelGameType()).thenReturn(GameType.Survival);
        when(user.get(GameSessionStorage.class)).thenReturn(session);
        final ClientPlayerEntity player = new ClientPlayerEntity(user, 1, UUID.randomUUID(),
                new PlayerAbilities(1, (byte) 0, (byte) 0));
        player.setGameType(GameType.Survival);
        final EntityTracker entities = mock(EntityTracker.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(entities.getClientPlayer()).thenReturn(player);
        return user;
    }

    @Test
    void losingFrameInputBeforeCompletionAbortsInsteadOfPredictingRemoval() {
        final var user = survivalConnection();
        final var entities = user.get(EntityTracker.class);
        final var player = entities.getClientPlayer();
        final var position = new BlockPosition(2, 65, 3);
        final var frame = new EntityTracker.ItemFrame(position, 2);
        when(entities.getItemFrameByJid(17)).thenReturn(frame);
        final var chunks = mock(ChunkTracker.class);
        when(user.get(ChunkTracker.class)).thenReturn(chunks);
        when(chunks.getBlockEntity(position)).thenReturn(new BedrockBlockEntity(position, new CompoundTag()));
        final var breaking = mock(BreakingTracker.class);
        when(user.get(BreakingTracker.class)).thenReturn(breaking);
        when(breaking.progressPerTick(position)).thenReturn(22000L);
        player.attackFrame(17, frame);
        for (final var action : List.of(PlayerActionType.StartDestroyBlock, PlayerActionType.ContinueDestroyBlock)) {
            player.applyMiningInput(new PlayerMiningInput(false, false, true));
            player.applyMiningInput(new PlayerMiningInput(false)); // Java stops ordinary block mining on entity hits.
            player.advanceFrameAttack();
            assertEquals(List.of(new ClientPlayerEntity.AuthInputBlockAction(action, position, 2)), player.authInputBlockActions());
            player.completeAuthInputFrame();
        }
        player.advanceFrameAttack();
        assertEquals(List.of(new ClientPlayerEntity.AuthInputBlockAction(
                PlayerActionType.AbortDestroyBlock, position, 2)), player.authInputBlockActions());
    }

    @Test
    void instantBreakPredictsAirAndChargesTheHeldToolInTheStartFrame() throws Exception {
        final var user = survivalConnection();
        final var player = user.get(EntityTracker.class).getClientPlayer();
        final var chunks = mock(ChunkTracker.class);
        when(user.get(ChunkTracker.class)).thenReturn(chunks);
        when(user.get(BlockInteractionSoundTracker.class)).thenReturn(mock(BlockInteractionSoundTracker.class));
        final var inventory = mock(InventoryTracker.class);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        final var hotbar = mock(InventoryContainer.class);
        when(inventory.getInventoryContainer()).thenReturn(hotbar);
        final var tag = new CompoundTag();
        tag.putInt("Damage", 4);
        final var tool = new BedrockItem(1, (short) 0, (byte) 1, tag);
        tool.setNetId(42);
        when(hotbar.getSelectedHotbarItem()).thenReturn(tool);
        when(hotbar.getSelectedHotbarSlot()).thenReturn((byte) 3);
        final var rewriter = mock(ItemRewriter.class);
        when(user.get(ItemRewriter.class)).thenReturn(rewriter);
        when(rewriter.itemIdentifier(tool)).thenReturn("minecraft:diamond_pickaxe");
        when(user.get(InventoryRequestTracker.class)).thenReturn(mock(InventoryRequestTracker.class));
        final var tags = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("bedrockItemTags");
        tags.setAccessible(true);
        final var previous = tags.get(BedrockProtocol.MAPPINGS);
        final var pos = new BlockPosition(0, 66, 4);
        try {
            tags.set(BedrockProtocol.MAPPINGS, Map.of("minecraft:diamond_pickaxe", Set.of("minecraft:is_tool")));
            accept(user, new PlayerMiningInput(false));
            accept(user, new PlayerMiningInput(true, true));
            ClientPlayerPackets.queueStartDestroyAction(player, pos, Direction.NORTH, false);
            ClientPlayerPackets.finishInstantBreak(user, player);
            ClientPlayerPackets.finishInstantBreak(user, player);
            assertEquals(List.of(PlayerActionType.StartDestroyBlock, PlayerActionType.ContinueDestroyBlock, PlayerActionType.PredictDestroyBlock),
                    player.authInputBlockActions().stream().map(ClientPlayerEntity.AuthInputBlockAction::action).toList());
            assertEquals(List.of(new ItemStackRequestAction.MineBlockAction(3, 5, 42)), player.authInputItemStackRequest().actions());
            verify(chunks).handleBlockChange(pos, 0, chunks.bedrockAirId());
        } finally {
            tags.set(BedrockProtocol.MAPPINGS, previous);
        }
    }

    @Test
    void heldMiningContinuesAcrossTargetsUntilRelease() throws Exception {
        final var user = survivalConnection();
        final var player = user.get(EntityTracker.class).getClientPlayer();
        final BlockPosition first = new BlockPosition(0, 111, 3);
        final BlockPosition nearer = new BlockPosition(0, 111, 2);
        ClientPlayerPackets.queueStartDestroyAction(player, first, Direction.NORTH, false);
        player.completeAuthInputFrame();

        accept(user, new PlayerMiningInput(true));
        player.setBlockBreakingInfo(null);
        player.addAuthInputBlockAction(new ClientPlayerEntity.AuthInputBlockAction(
                PlayerActionType.AbortDestroyBlock, first, Direction.NORTH.ordinal()));
        ClientPlayerPackets.queueStartDestroyAction(player, nearer, Direction.EAST, false);
        assertEquals(List.of(new ClientPlayerEntity.AuthInputBlockAction(
                PlayerActionType.ContinueDestroyBlock, nearer, Direction.EAST.ordinal())), player.authInputBlockActions());
        assertEquals(nearer, player.blockBreakingInfo().position());
        player.completeAuthInputFrame();

        accept(user, new PlayerMiningInput(true));
        accept(user, new PlayerMiningInput(false));
        player.setBlockBreakingInfo(null);
        player.addAuthInputBlockAction(new ClientPlayerEntity.AuthInputBlockAction(
                PlayerActionType.AbortDestroyBlock, nearer, Direction.DOWN.ordinal()));
        ClientPlayerPackets.queueStartDestroyAction(player, first, Direction.NORTH, false);
        assertEquals(List.of(PlayerActionType.AbortDestroyBlock, PlayerActionType.StartDestroyBlock),
                player.authInputBlockActions().stream().map(ClientPlayerEntity.AuthInputBlockAction::action).toList());
    }

    @Test
    void validServerboundInputRetainsMiningWithoutClientboundChannelAdvertisement() throws Exception {
        final var user = survivalConnection();
        final var player = user.get(EntityTracker.class).getClientPlayer();
        assertFalse(player.hasNativeMiningInput());

        // Fabric registers this payload as serverbound; it does not advertise a clientbound receiver.
        accept(user, new PlayerMiningInput(true));
        assertTrue(player.hasNativeMiningInput());
        final BlockPosition first = new BlockPosition(0, 66, 3);
        final BlockPosition next = new BlockPosition(0, 66, 4);
        ClientPlayerPackets.queueCompletedDestroyActions(player, first, Direction.NORTH);
        player.completeAuthInputFrame();
        assertTrue(player.authInputBlockActions().isEmpty());
        ClientPlayerPackets.queueStartDestroyAction(player, next, Direction.NORTH, false);
        assertEquals(List.of(new ClientPlayerEntity.AuthInputBlockAction(
                PlayerActionType.ContinueDestroyBlock, next, Direction.NORTH.ordinal())), player.authInputBlockActions());

        player.completeAuthInputFrame();
        ClientPlayerPackets.queueCompletedDestroyActions(player, next, Direction.NORTH);
        player.completeAuthInputFrame();
        accept(user, new PlayerMiningInput(false));
        accept(user, new PlayerMiningInput(false));
        ClientPlayerPackets.queueStartDestroyAction(player, next, Direction.EAST, false);
        assertEquals(List.of(new ClientPlayerEntity.AuthInputBlockAction(
                PlayerActionType.AbortDestroyBlock, next, 0)), player.authInputBlockActions());
        player.completeAuthInputFrame();
        assertEquals(List.of(new ClientPlayerEntity.AuthInputBlockAction(
                PlayerActionType.StartDestroyBlock, next, Direction.EAST.ordinal())), player.authInputBlockActions());
    }

    @Test
    void cancellationUsesOnlyTheMatchingBlocksProgressInTheSameInputFrame() throws Exception {
        final var user = survivalConnection();
        final var player = user.get(EntityTracker.class).getClientPlayer();
        final BlockPosition pos = new BlockPosition(0, 111, 3);
        final BlockPosition other = new BlockPosition(0, 111, 2);
        accept(user, new PlayerMiningInput(false));
        ClientPlayerPackets.queueStartDestroyAction(player, pos, Direction.NORTH, false);
        player.completeAuthInputFrame();
        final var input = Unpooled.buffer();
        try {
            Types.STRING.write(input, PlayerMiningInput.Progress.CHANNEL);
            PlayerMiningInput.Progress.TYPE.write(input, new PlayerMiningInput.Progress(pos, 73));
            MultiStatePackets.CUSTOM_PAYLOAD_HANDLER.handle(new PacketWrapperImpl(ServerboundPackets26_3.CUSTOM_PAYLOAD, input, user));
        } finally {
            input.release();
        }
        player.abortBlockBreaking(pos, 0);
        assertEquals(List.of(new ClientPlayerEntity.AuthInputBlockAction(
                PlayerActionType.AbortDestroyBlock, pos, 73)), player.authInputBlockActions());

        player.completeAuthInputFrame();
        ClientPlayerPackets.queueStartDestroyAction(player, pos, Direction.NORTH, false);
        player.applyMiningProgress(new PlayerMiningInput.Progress(pos, 46));
        player.completeAuthInputFrame();
        player.abortBlockBreaking(pos, 0);
        assertEquals(0, player.authInputBlockActions().getLast().direction());

        ClientPlayerPackets.queueStartDestroyAction(player, pos, Direction.NORTH, false);
        player.applyMiningProgress(new PlayerMiningInput.Progress(other, 26));
        player.abortBlockBreaking(pos, 0);
        assertEquals(0, player.authInputBlockActions().getLast().direction());
    }

    private static void accept(final UserConnection user, final PlayerMiningInput value) throws Exception {
        final var input = Unpooled.buffer();
        try {
            Types.STRING.write(input, PlayerMiningInput.CHANNEL);
            PlayerMiningInput.TYPE.write(input, value);
            final var packet = new PacketWrapperImpl(ServerboundPackets26_3.CUSTOM_PAYLOAD, input, user);
            MultiStatePackets.CUSTOM_PAYLOAD_HANDLER.handle(packet);
            assertTrue(packet.isCancelled());
            assertFalse(input.isReadable());
        } finally {
            input.release();
        }
    }

}

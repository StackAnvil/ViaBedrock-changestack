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
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.ConnectionFixtures;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.api.chunk.section.BedrockChunkSection;
import net.raphimc.viabedrock.api.chunk.section.BedrockChunkSectionImpl;
import net.raphimc.viabedrock.api.model.NativeContainerMessage;
import net.raphimc.viabedrock.api.model.NativeContainerStatus;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.VirtualContainerCloseCause;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.storage.NativeContainerUiState;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import net.raphimc.viabedrock.protocol.types.item.NetworkItemStackDescriptorType;
import net.raphimc.viabedrock.protocol.types.item.NetworkItemStackFixtures;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ContainerLifecyclePacketTest {

    private static final BlockPosition POSITION = new BlockPosition(0, 64, 0);
    private static Field menusField;
    private static Object previousMenus;
    private static Field mappingsField;
    private static Object previousMappings;

    @BeforeAll
    static void loadContainerMappings() throws Exception {
        // Use the target version's actual menu registry, without loading unrelated pack mappings.
        final var menus = new ArrayList<String>();
        try (var reader = resource("java/via_mappings.json")) {
            for (var menu : JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("menus")) {
                menus.add("minecraft:" + menu.getAsString());
            }
        }
        final var mappings = new EnumMap<ContainerType, Integer>(ContainerType.class);
        try (var reader = resource("custom/container_mappings.json")) {
            for (var entry : JsonParser.parseReader(reader).getAsJsonObject().entrySet()) {
                if (!entry.getValue().isJsonNull()) {
                    final int id = menus.indexOf(entry.getValue().getAsString());
                    assertTrue(id >= 0);
                    mappings.put(ContainerType.valueOf(entry.getKey()), id);
                }
            }
        }
        menusField = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("javaMenus");
        menusField.setAccessible(true);
        previousMenus = menusField.get(BedrockProtocol.MAPPINGS);
        menusField.set(BedrockProtocol.MAPPINGS, menus);
        mappingsField = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("bedrockToJavaContainers");
        mappingsField.setAccessible(true);
        previousMappings = mappingsField.get(BedrockProtocol.MAPPINGS);
        mappingsField.set(BedrockProtocol.MAPPINGS, mappings);
    }

    @AfterAll
    static void restoreMappings() throws Exception {
        menusField.set(BedrockProtocol.MAPPINGS, previousMenus);
        mappingsField.set(BedrockProtocol.MAPPINGS, previousMappings);
    }

    @Test
    void sameMenuReopenedAfterUnflaggedCloseStaysOpenWithoutClientClose() throws Exception {
        try (var f = new Fixture()) {
            f.tag = CustomBlockTags.CHEST;
            f.open(-1, "container.chest");
            final Container menu = f.inventory.getCurrentContainer();
            for (int cycle = 0; cycle < 3; cycle++) {
                assertTrue(f.translate(ClientboundBedrockPackets.CONTAINER_CLOSE, input -> {
                    input.writeByte(8);
                    input.writeByte(ContainerType.NONE.getValue());
                    input.writeBoolean(false);
                }));
                assertTrue(f.translate(ClientboundBedrockPackets.CONTAINER_OPEN, input -> {
                    input.writeByte(8);
                    input.writeByte(ContainerType.CONTAINER.getValue());
                    BedrockTypes.BLOCK_POSITION.write(input, POSITION);
                    BedrockTypes.VAR_LONG.write(input, -1L);
                }));
                assertSame(menu, f.inventory.getCurrentContainer());
            }
            f.packets.verifyNoInteractions();
        }
    }

    @Test
    void reopenedChestRoutesUpdatesAndCloseThroughNewBedrockIdWithoutReplacingJavaScreen() throws Exception {
        try (var f = new Fixture()) {
            f.tag = CustomBlockTags.CHEST;
            f.open(-1, "container.chest");
            final Container menu = f.inventory.getCurrentContainer();
            assertTrue(f.translate(ClientboundBedrockPackets.CONTAINER_OPEN, input -> openAtPosition(input, 9)));
            f.packets.verifyNoInteractions();
            assertSame(menu, f.inventory.getContainerServerbound((byte) 8));
            assertNull(f.inventory.getContainerClientbound((byte) 8, null, null));
            assertSame(menu, f.inventory.getContainerClientbound((byte) 9, null, null));
            menu.beginClose();
            f.packets.verify(() -> PacketFactory.sendBedrockContainerClose(f.user, (byte) 9, ContainerType.NONE));
        }
    }

    @Test
    void retiredBedrockIdCannotDismissTheReboundChest() throws Exception {
        try (var f = new Fixture()) {
            f.tag = CustomBlockTags.CHEST;
            f.open(-1, "container.chest");
            final Container menu = f.inventory.getCurrentContainer();
            assertTrue(f.translate(ClientboundBedrockPackets.CONTAINER_OPEN, input -> openAtPosition(input, 9)));

            assertTrue(f.translate(ClientboundBedrockPackets.CONTAINER_CLOSE, input ->
                    input.writeByte(8).writeByte(ContainerType.CONTAINER.getValue()).writeBoolean(true)));
            assertSame(menu, f.inventory.getContainerServerbound((byte) 8));
            assertSame(menu, f.inventory.getContainerClientbound((byte) 9, null, null));
            f.packets.verifyNoInteractions();
        }
    }

    @Test
    void delayedAcknowledgmentCannotReleaseAnotherChestPendingClose() throws Exception {
        try (var f = new Fixture()) {
            f.tag = CustomBlockTags.CHEST;
            f.open(-1, "container.chest");
            final Container menu = f.inventory.getCurrentContainer();
            menu.beginClose();

            assertTrue(f.translate(ClientboundBedrockPackets.CONTAINER_CLOSE, input ->
                    input.writeByte(7).writeByte(ContainerType.NONE.getValue()).writeBoolean(false)));
            assertSame(menu, f.inventory.getPendingCloseContainer());
            assertTrue(f.translate(ClientboundBedrockPackets.CONTAINER_CLOSE, input ->
                    input.writeByte(8).writeByte(ContainerType.NONE.getValue()).writeBoolean(false)));
            assertNull(f.inventory.getPendingCloseContainer());
        }
    }

    @Test
    void serverCloseAfterRebindDismissesTheOriginalJavaWindow() throws Exception {
        try (var f = new Fixture()) {
            f.tag = CustomBlockTags.CHEST;
            f.open(-1, "container.chest");
            assertTrue(f.translate(ClientboundBedrockPackets.CONTAINER_OPEN, input -> openAtPosition(input, 9)));
            final ByteBuf input = Unpooled.buffer();
            try {
                input.writeByte(9);
                input.writeByte(ContainerType.CONTAINER.getValue());
                input.writeBoolean(true);
                final PacketWrapper close = new PacketWrapperImpl(ClientboundBedrockPackets.CONTAINER_CLOSE, input, f.user);
                f.protocol.translate(close);
                assertFalse(close.isCancelled());
                assertEquals(8, close.get(Types.VAR_INT, 0));
                assertNull(f.inventory.getCurrentContainer());
            } finally {
                input.release();
            }
        }
    }

    @Test
    void loadedBlockWithoutStorageActorIgnoresOpenWithoutReply() throws Exception {
        for (final String tag : new String[]{null, CustomBlockTags.FURNACE}) {
            try (var f = new Fixture()) {
                f.tag = tag;
                assertTrue(f.translate(ClientboundBedrockPackets.CONTAINER_OPEN, input -> openAtPosition(input, 8)));
                assertNull(f.inventory.getCurrentContainer());

                // The block check precedes the open-screen check, so an open menu gets no client close either.
                f.tag = CustomBlockTags.CHEST;
                f.open(-1, "container.chest");
                final Container menu = f.inventory.getCurrentContainer();
                f.tag = tag;
                assertTrue(f.translate(ClientboundBedrockPackets.CONTAINER_OPEN, input -> openAtPosition(input, 9)));
                assertSame(menu, f.inventory.getCurrentContainer());
                f.packets.verifyNoInteractions();
            }
        }
    }

    @Test
    void actorOwnedMenuIgnoresChestAtPlaceholderPosition() throws Exception {
        try (var f = new Fixture()) {
            f.tag = CustomBlockTags.CHEST;
            f.open(123, "container.chest");
            assertNull(f.inventory.getCurrentContainer().position());
            assertEquals(Container.BlockBinding.SERVER, f.inventory.getCurrentContainer().blockBinding());
            assertEquals(1, f.inventory.currentContainerGeneration());
            final var origin = f.inventory.currentContainerOpenContext();
            assertEquals(123, origin.actorUniqueId());
            assertEquals(POSITION, origin.position());
            assertEquals(ContainerType.CONTAINER.getValue(), Byte.toUnsignedInt(origin.nativeType()));
            f.player.setPosition(new Position3f(500, 64, 500));
            f.inventory.tick();
            assertNotNull(f.inventory.getCurrentContainer());
            f.packets.verifyNoInteractions();
            f.take(ContainerEnumName.LevelEntityContainer);
        }
    }

    @Test
    void vehicleTranslationRetainsOriginalNativeTypeAndActorPosition() throws Exception {
        try (var f = new Fixture()) {
            final Entity boat = new Entity(f.user, 123, 45, "minecraft:chest_boat", 47, new UUID(0, 1), null);
            when(f.entities.getEntityByUid(123)).thenReturn(boat);
            f.open(123, "container.chest", ContainerType.CHEST_BOAT);
            final Container menu = f.inventory.getCurrentContainer();
            assertEquals(ContainerType.CONTAINER, menu.type());
            assertEquals(Container.BlockBinding.SERVER, menu.blockBinding());
            assertNull(menu.position());
            final var origin = f.inventory.currentContainerOpenContext();
            assertEquals(ContainerType.CONTAINER.getValue(), Byte.toUnsignedInt(origin.nativeType()));
            assertEquals(POSITION, origin.position());
            assertEquals(boat.uniqueId(), origin.actorUniqueId());
        }
    }

    @Test
    void physicalChestStillClosesOnBreakAndItsSnapshotRetainsTheBinding() throws Exception {
        try (var f = new Fixture()) {
            f.tag = CustomBlockTags.CHEST;
            f.open(-1, "container.chest");
            final Container original = f.inventory.getCurrentContainer();
            assertTrue(original.isBlockBound());
            f.tag = null;
            final Container snapshot = original.copy();
            snapshot.resolveBlockBinding();
            assertTrue(snapshot.isBlockBound());
            f.inventory.tick();
            f.assertClosed(original);
        }
    }

    @Test
    void physicalChestClosesAtRealDistanceWithoutTreatingUnloadedChunkAsAir() throws Exception {
        try (var f = new Fixture()) {
            f.tag = CustomBlockTags.CHEST;
            f.open(-1, "container.chest");
            final Container original = f.inventory.getCurrentContainer();
            f.section = null;
            f.tag = null;
            f.inventory.tick();
            assertSame(original, f.inventory.getCurrentContainer());
            f.packets.verifyNoInteractions();
            f.player.setPosition(new Position3f(7, 64, 0));
            f.inventory.tick();
            f.assertClosed(original);
        }
    }

    @Test
    void containerOpenInMissingChunkOpensNothing() throws Exception {
        try (var f = new Fixture()) {
            f.section = null;
            f.tag = CustomBlockTags.CHEST;
            assertTrue(f.translate(ClientboundBedrockPackets.CONTAINER_OPEN, input -> openAtPosition(input, 8)));
            assertNull(f.inventory.getCurrentContainer());
            assertTrue(f.deferred.isEmpty());
            f.packets.verifyNoInteractions();
        }
    }

    @Test
    void openInPendingSubchunkWaitsAndThenBindsTheArrivedStorageBlock() throws Exception {
        for (final String tag : new String[]{CustomBlockTags.BARREL, CustomBlockTags.SHULKER_BOX}) {
            try (var f = new Fixture()) {
                f.section = new BedrockChunkSectionImpl();
                assertTrue(f.translate(ClientboundBedrockPackets.CONTAINER_OPEN, input -> openAtPosition(input, 8)));
                assertNull(f.inventory.getCurrentContainer());
                final ByteBuf expected = Unpooled.buffer();
                try {
                    openAtPosition(expected, 8);
                    assertArrayEquals(ByteBufUtil.getBytes(expected), f.deferred.getFirst());
                } finally {
                    expected.release();
                }
                f.packets.verifyNoInteractions();

                // The chunk tracker replays the held packet once its subchunk loads.
                f.section = new BedrockChunkSectionImpl(true);
                f.tag = tag;
                f.open(-1, tag.equals(CustomBlockTags.BARREL) ? "container.barrel" : "container.shulkerbox");
                assertEquals(Container.BlockBinding.BLOCK, f.inventory.getCurrentContainer().blockBinding());
                f.take(tag.equals(CustomBlockTags.BARREL)
                        ? ContainerEnumName.BarrelContainer : ContainerEnumName.ShulkerBoxContainer);
            }
        }
    }

    @Test
    void barrelKeepsItsPhysicalTitleAndCustomNamesOverrideTheFallback() throws Exception {
        try (var f = new Fixture()) {
            f.tag = CustomBlockTags.BARREL;
            f.open(-1, "container.barrel");
            assertTrue(f.inventory.getCurrentContainer().isBlockBound());
        }
        try (var f = new Fixture()) {
            f.tag = CustomBlockTags.CHEST;
            final CompoundTag blockEntity = new CompoundTag();
            blockEntity.putString("CustomName", "Social Menu");
            f.blockEntity = new BedrockBlockEntity(POSITION, blockEntity);
            f.storage.put(ResourcePackStorage.class, new ResourcePackStorage(List.of()));
            f.open(-1, null);
            assertEquals("Social Menu", f.inventory.getCurrentContainer().title().asUnformattedString());
        }
    }

    @Test
    void virtualContentsPreserveRequestIdentityAndExcludePadding() throws Exception {
        try (var f = new Fixture()) {
            f.virtualOpen(Long.MIN_VALUE, 10);
            final Container menu = f.inventory.getCurrentContainer();
            assertEquals(10, menu.size());
            assertEquals(18, menu.javaSize());
            assertEquals(-1, menu.javaSlot(10));
            assertEquals("Choose", menu.title().asUnformattedString());
            f.packets.verify(() -> PacketFactory.sendJavaContainerSetContent(f.user, menu));
            f.packets.verifyNoMoreInteractions();
            f.takeExisting(ContainerEnumName.VirtualContainer);
        }
    }

    @Test
    void virtualOpeningBeforeSpawnReportsBusyAndRetiresOnlyThatSession() throws Exception {
        try (var f = new Fixture(false)) {
            f.virtualOpen(9, 9);
            assertFalse(f.inventory.isContainerOpen());
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 9, VirtualContainerCloseCause.UserBusy));

            f.player.setInitiallySpawned();
            f.virtualOpen(9, 9);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 9, VirtualContainerCloseCause.UiCancelled));
            assertFalse(f.inventory.isContainerOpen());
            f.virtualOpen(10, 9);
            assertEquals(9, f.inventory.getCurrentContainer().size());
        }
    }

    @Test
    void dimensionChangesKeepVirtualWindowsBusyUntilTheServerConfirms() throws Exception {
        try (var f = new Fixture()) {
            f.virtualOpen(11, 9);
            f.virtualClose(11, 0, 2);
            f.player.beginDimensionChange(null);
            f.inventory.closeForDimensionChange();
            f.player.setDimensionChangeInfo(null);
            f.protocol.playerLoaded(f.user);
            f.virtualOpen(12, 9);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 11, VirtualContainerCloseCause.ServerRequested));
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 12, VirtualContainerCloseCause.UserBusy));
            f.virtualClose(11, 2, 0);

            f.virtualOpen(13, 9);
            f.player.beginDimensionChange(null);
            f.inventory.closeForDimensionChange();
            f.player.beginDimensionChange(null);
            f.inventory.closeForDimensionChange();
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 13, VirtualContainerCloseCause.UserClosed));
            f.virtualOpen(14, 9);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 14, VirtualContainerCloseCause.UserBusy));
            f.virtualClose(13, 2, 0);
            f.virtualOpen(15, 9);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 15, VirtualContainerCloseCause.UserBusy));
            f.player.setDimensionChangeInfo(null);
            f.protocol.playerLoaded(f.user);
            f.virtualOpen(15, 9);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 15, VirtualContainerCloseCause.UiCancelled));
            f.virtualOpen(16, 9);
            assertNotNull(f.inventory.getCurrentContainer());
        }
    }

    @Test
    void virtualCloseRequiresMatchingConfirmationBeforeReusingTheWindow() throws Exception {
        try (var f = new Fixture()) {
            f.virtualOpen(11, 9);
            final Container first = f.inventory.getCurrentContainer();
            f.virtualClose(11, 0, 2);
            f.packets.verify(() -> PacketFactory.sendJavaContainerClose(f.user, 8));
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 11, VirtualContainerCloseCause.ServerRequested));
            f.virtualClose(10, 2, 0);
            f.virtualOpen(12, 9);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 12, VirtualContainerCloseCause.UserBusy));
            assertSame(first, f.inventory.getPendingCloseContainer());
            f.virtualClose(11, 2, 0);
            f.virtualOpen(13, 54);
            final Container second = f.inventory.getCurrentContainer();
            assertNotNull(second);
            f.virtualClose(11, 0, 2);
            assertSame(second, f.inventory.getCurrentContainer());
            InventoryPackets.handleContainerClose(f.user, second);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 13, VirtualContainerCloseCause.UserClosed));
            assertSame(second, f.inventory.getPendingCloseContainer());
            f.virtualClose(13, 2, 0);
            assertFalse(f.inventory.isContainerOpen());
        }
    }

    @Test
    void serverRequestWaitsForTheVirtualScreenExitBeforeReportingClosed() throws Exception {
        try (var f = new Fixture()) {
            final var state = new NativeContainerUiState();
            f.storage.put(NativeContainerUiState.class, state);
            final var ui = mock(ContainerUi.class);
            when(ui.presents(ContainerUi.Kind.VIRTUAL_CONTAINER)).thenReturn(true);
            f.virtualOpen(11, 9);
            final Container menu = f.inventory.getCurrentContainer();
            final var message = state.prepareVirtual(1, 8, 9, new ContainerUi.Title("Choose", true), ui);
            f.user.get(ChannelStorage.class).addChannels(List.of(NativeContainerMessage.VIRTUAL_CLOSE_CHANNEL));
            f.virtualClose(11, 0, 2);
            f.virtualClose(11, 0, 2);
            f.packets.verify(() -> PacketFactory.requestVirtualScreenClose(f.user, 8, message.sequence()));
            f.packets.verify(() -> PacketFactory.sendJavaContainerClose(f.user, 8), never());
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 11, VirtualContainerCloseCause.ServerRequested), never());
            f.virtualClose(11, 2, 0);
            assertSame(menu, f.inventory.getCurrentContainer());
            InventoryPackets.handleContainerClose(f.user, menu);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 11, VirtualContainerCloseCause.ServerRequested));
            assertSame(menu, f.inventory.getPendingCloseContainer());
            f.virtualClose(11, 2, 0);
            assertFalse(f.inventory.isContainerOpen());
        }
    }

    @Test
    void failedVirtualScreenWaitsForConfirmationAndCannotCloseReusedWindows() throws Exception {
        try (var f = new Fixture()) {
            final var info = mock(ProtocolInfo.class);
            when(info.getClientState()).thenReturn(State.PLAY);
            when(f.user.getProtocolInfo()).thenReturn(info);
            final var state = new NativeContainerUiState();
            f.storage.put(NativeContainerUiState.class, state);
            final var ui = mock(ContainerUi.class);
            when(ui.presents(ContainerUi.Kind.VIRTUAL_CONTAINER)).thenReturn(true);
            final var title = new ContainerUi.Title("Choose", true);
            f.virtualOpen(11, 9);
            final Container first = f.inventory.getCurrentContainer();
            final var message = state.prepareVirtual(1, 8, 9, title, ui);
            final var failure = new NativeContainerStatus(8, message.sequence(), false);
            f.screenStatus(failure);
            assertSame(first, f.inventory.getCurrentContainer());
            f.user.get(ChannelStorage.class).addChannels(List.of(NativeContainerStatus.CHANNEL, NativeContainerMessage.VIRTUAL_CHANNEL));
            f.screenStatus(new NativeContainerStatus(8, message.sequence(), true));
            f.screenStatus(new NativeContainerStatus(7, message.sequence(), false));
            assertSame(first, f.inventory.getCurrentContainer());
            f.screenStatus(failure);
            f.screenStatus(failure);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 11, VirtualContainerCloseCause.UiCreationFailed));
            assertSame(first, f.inventory.getPendingCloseContainer());
            f.virtualOpen(11, 9);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 11, VirtualContainerCloseCause.UiCreationFailed), times(2));
            f.virtualClose(11, 2, 0);
            f.virtualOpen(12, 9);
            final Container second = f.inventory.getCurrentContainer();
            assertNotNull(second);
            state.prepareVirtual(1, 8, 9, title, ui);
            f.screenStatus(failure);
            assertSame(second, f.inventory.getCurrentContainer());
        }
    }

    @Test
    void closeBeforeOpenRetiresTheSessionWithoutClosingAnotherWindow() throws Exception {
        try (var f = new Fixture()) {
            f.virtualClose(12, 0, 2);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 12, VirtualContainerCloseCause.ServerRequested));
            f.virtualOpen(12, 9);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 12, VirtualContainerCloseCause.UiCancelled));
            assertFalse(f.inventory.isContainerOpen());

            f.virtualOpen(13, 9);
            final Container active = f.inventory.getCurrentContainer();
            assertNotNull(active);
            f.virtualClose(14, 0, 2);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 14, VirtualContainerCloseCause.ServerRequested));
            assertSame(active, f.inventory.getCurrentContainer());
            InventoryPackets.handleContainerClose(f.user, active);
            f.virtualClose(13, 0, 2);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 13, VirtualContainerCloseCause.ServerRequested));
            f.virtualOpen(13, 9);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 13, VirtualContainerCloseCause.UserClosed), times(2));
            f.virtualClose(13, 2, 0);
            f.virtualOpen(14, 9);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 14, VirtualContainerCloseCause.UiCancelled));
            assertFalse(f.inventory.isContainerOpen());
        }
    }

    @Test
    void virtualOpeningRejectsReservedWindowsAndOversizedUtf8TitlesBeforeBusyChecks() throws Exception {
        try (var f = new Fixture()) {
            f.virtualOpen(0, 1, 1, "Choose");
            f.virtualOpen(100, 2, 1, "Choose");
            f.virtualOpen(200, 3, 1, "Choose");
            f.virtualOpen(1, 4, 1, "é".repeat(128) + "x");
            assertFalse(f.inventory.isContainerOpen());
            f.virtualOpen(99, 5, 1, "é".repeat(128));
            final Container active = f.inventory.getCurrentContainer();
            assertNotNull(active);
            f.virtualOpen(100, 6, 1, "Choose");
            assertSame(active, f.inventory.getCurrentContainer());
            for (long session : new long[]{1, 2, 3, 4, 6}) {
                f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, session, VirtualContainerCloseCause.InvalidContents));
            }
        }
    }

    @Test
    void virtualSessionsAdvanceUnsignedEvenOnFailureAndRepeatPendingCloseCauses() throws Exception {
        try (var f = new Fixture()) {
            f.virtualOpen(Long.MAX_VALUE, 55);
            f.virtualOpen(Long.MAX_VALUE, 1);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, Long.MAX_VALUE, VirtualContainerCloseCause.UiCancelled));
            assertFalse(f.inventory.isContainerOpen());
            f.virtualOpen(Long.MIN_VALUE, 9);
            final Container active = f.inventory.getCurrentContainer();
            assertNotNull(active);
            f.packets.clearInvocations();
            f.virtualOpen(Long.MIN_VALUE, 1);
            f.packets.verifyNoInteractions();
            assertSame(active, f.inventory.getCurrentContainer());
            f.virtualClose(Long.MIN_VALUE, 0, 2);
            f.virtualOpen(Long.MIN_VALUE, 1);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, Long.MIN_VALUE, VirtualContainerCloseCause.ServerRequested), times(2));
            f.virtualClose(Long.MIN_VALUE, 2, 0);
            f.virtualOpen(Long.MIN_VALUE, 1);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, Long.MIN_VALUE, VirtualContainerCloseCause.UiCancelled));
            assertFalse(f.inventory.isContainerOpen());
            f.virtualOpen(-1L, 1);
            assertNotNull(f.inventory.getCurrentContainer());
        }
    }

    @Test
    void malformedVirtualCloseCannotRetireAnOpeningOrConfirmAnotherSession() throws Exception {
        try (var f = new Fixture()) {
            when(f.user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
            assertTrue(f.translate(ClientboundBedrockPackets.VIRTUAL_CONTAINER_CLOSE, input -> input.writeBytes(new byte[]{8, 0, 2, 1})));
            f.packets.verifyNoInteractions();
            f.virtualOpen(8, 1);
            final Container active = f.inventory.getCurrentContainer();
            assertNotNull(active);
            assertTrue(f.translate(ClientboundBedrockPackets.VIRTUAL_CONTAINER_CLOSE, input -> input.writeBytes(new byte[]{8, 0})));
            assertSame(active, f.inventory.getCurrentContainer());
            f.virtualClose(8, 0, 2);
            assertTrue(f.translate(ClientboundBedrockPackets.VIRTUAL_CONTAINER_CLOSE, input -> input.writeBytes(new byte[]{8, 2, 0, 1})));
            assertSame(active, f.inventory.getPendingCloseContainer());
            f.virtualClose(8, 2, 0);
            assertNull(f.inventory.getPendingCloseContainer());
        }
    }

    @Test
    void incompleteVirtualSlotsAndSurplusDataLeaveTheOpeningAvailable() throws Exception {
        try (var f = new Fixture()) {
            when(f.user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
            final var codec = new NetworkItemStackDescriptorType(0, true, NetworkItemStackFixtures.CONTEXT);
            when(f.user.get(ItemRewriter.class).newItemType()).thenReturn(codec);
            f.storage.put(ResourcePackStorage.class, new ResourcePackStorage(List.of()));
            for (boolean truncated : new boolean[]{true, false}) {
                assertTrue(f.translate(ClientboundBedrockPackets.VIRTUAL_CONTAINER_OPEN, input -> {
                    input.writeBytes(new byte[]{5, 9, 0, 1});
                    if (!truncated) {
                        codec.write(input, BedrockItem.empty());
                        input.writeByte(1);
                    }
                }));
                assertFalse(f.inventory.isContainerOpen());
            }
            f.packets.verifyNoInteractions();
            f.virtualOpen(9, 1);
            assertNotNull(f.inventory.getCurrentContainer());
        }
    }

    @Test
    void invalidVirtualCapacityDoesNotBlockTheNextOpening() throws Exception {
        try (var f = new Fixture()) {
            f.virtualOpen(7, 55);
            f.packets.verify(() -> PacketFactory.sendBedrockVirtualContainerClose(f.user, 7, VirtualContainerCloseCause.InvalidContents));
            assertFalse(f.inventory.isContainerOpen());
            f.virtualOpen(8, 1);
            assertEquals(1, f.inventory.getCurrentContainer().size());
        }
    }

    private static void openAtPosition(final ByteBuf input, final int containerId) throws Exception {
        input.writeByte(containerId);
        input.writeByte(ContainerType.CONTAINER.getValue());
        BedrockTypes.BLOCK_POSITION.write(input, POSITION);
        BedrockTypes.VAR_LONG.write(input, -1L);
    }

    private static InputStreamReader resource(final String path) {
        return new InputStreamReader(Objects.requireNonNull(ContainerLifecyclePacketTest.class
                .getResourceAsStream("/assets/viabedrock/data/" + path)), StandardCharsets.UTF_8);
    }

    private static final class Fixture implements AutoCloseable {
        private final Map<Class<?>, Object> storage = new HashMap<>();
        private final UserConnection user = mock(UserConnection.class);
        private final InventoryTracker inventory = new InventoryTracker(this.user);
        private final EntityTracker entities = mock(EntityTracker.class);
        private final ClientPlayerEntity player = new ClientPlayerEntity(this.user, 1, UUID.randomUUID(),
                new PlayerAbilities(1, (byte) 0, (byte) 0));
        private final TestProtocol protocol = new TestProtocol();
        private final MockedStatic<PacketFactory> packets = mockStatic(PacketFactory.class);
        private final MockedStatic<ViaBedrock> via = mockStatic(ViaBedrock.class);
        private BedrockChunkSection section = new BedrockChunkSectionImpl(true);
        private BedrockBlockEntity blockEntity;
        private String tag;
        private final List<byte[]> deferred = new ArrayList<>();

        private Fixture() {
            this(true);
        }

        private Fixture(final boolean spawned) {
            if (spawned) {
                this.player.setInitiallySpawned();
            }
            ConnectionFixtures.bindStorage(this.user, this.storage);
            this.storage.put(InventoryTracker.class, this.inventory);
            this.storage.put(ChannelStorage.class, new ChannelStorage());
            this.storage.put(InventoryRequestTracker.class, new InventoryRequestTracker(this.user));
            when(this.entities.getClientPlayer()).thenReturn(this.player);
            this.storage.put(EntityTracker.class, this.entities);
            final ChunkTracker chunks = mock(ChunkTracker.class);
            when(chunks.getChunkSection(POSITION)).thenAnswer(call -> this.section);
            when(chunks.getBlockEntity(POSITION)).thenAnswer(call -> this.blockEntity);
            doAnswer(call -> {
                this.deferred.add(call.getArgument(1));
                return null;
            }).when(chunks).deferContainerOpen(eq(POSITION), any());
            this.storage.put(ChunkTracker.class, chunks);
            final BlockStateRewriter blocks = mock(BlockStateRewriter.class);
            when(blocks.tag(anyInt())).thenAnswer(call -> this.tag);
            this.storage.put(BlockStateRewriter.class, blocks);
            this.storage.put(ItemRewriter.class, mock(ItemRewriter.class));
            final ViaBedrockPlatform platform = mock(ViaBedrockPlatform.class);
            when(platform.getLogger()).thenReturn(Logger.getAnonymousLogger());
            this.via.when(ViaBedrock::getPlatform).thenReturn(platform);
            this.player.setPosition(new Position3f(0.5F, 64.5F, 0.5F));
        }

        private void open(final long actorId, final String expectedTitle) throws Exception {
            this.open(actorId, expectedTitle, ContainerType.CONTAINER);
        }

        private void open(final long actorId, final String expectedTitle, final ContainerType screenType) throws Exception {
            final ByteBuf input = Unpooled.buffer();
            final ByteBuf output = Unpooled.buffer();
            try {
                input.writeByte(8);
                input.writeByte(ContainerType.CONTAINER.getValue());
                BedrockTypes.BLOCK_POSITION.write(input, POSITION);
                BedrockTypes.VAR_LONG.write(input, actorId);
                final PacketWrapper packet = new PacketWrapperImpl(ClientboundBedrockPackets.CONTAINER_OPEN, input, this.user);
                this.protocol.translate(packet);
                assertFalse(packet.isCancelled());
                packet.writeToBuffer(output);
                assertEquals(ClientboundPackets26_4.OPEN_SCREEN.getId(), Types.VAR_INT.read(output));
                assertEquals(8, Types.VAR_INT.read(output));
                assertEquals(BedrockProtocol.MAPPINGS.getBedrockToJavaContainers().get(screenType),
                        Types.VAR_INT.read(output));
                final var title = Types.TAG.read(output);
                if (expectedTitle != null) {
                    assertEquals(expectedTitle, assertInstanceOf(CompoundTag.class, title).getString("translate"));
                } else {
                    assertEquals("Social Menu", assertInstanceOf(StringTag.class, title).getValue());
                }
                assertEquals(0, input.readableBytes());
                assertEquals(0, output.readableBytes());
            } finally {
                input.release();
                output.release();
            }
        }

        private void virtualOpen(final long session, final int count) throws Exception {
            this.virtualOpen(8, session, count, "Choose");
        }

        private void virtualOpen(final int window, final long session, final int count, final String title) throws Exception {
            final Container previous = this.inventory.getCurrentContainer();
            this.storage.put(ResourcePackStorage.class, new ResourcePackStorage(List.of()));
            final var codec = new NetworkItemStackDescriptorType(0, true, NetworkItemStackFixtures.CONTEXT);
            when(this.user.get(ItemRewriter.class).newItemType()).thenReturn(codec);
            final ByteBuf input = Unpooled.buffer();
            try {
                input.writeByte(window);
                BedrockTypes.UNSIGNED_VAR_LONG.write(input, session);
                BedrockTypes.STRING.write(input, title);
                BedrockTypes.UNSIGNED_VAR_INT.write(input, count);
                final var stack = new BedrockItem(1);
                stack.setAmount(4);
                stack.setNetId(47);
                for (int i = 0; i < count; i++) {
                    codec.write(input, i == 3 ? stack : BedrockItem.empty());
                }
                final PacketWrapper packet = spy(new PacketWrapperImpl(ClientboundBedrockPackets.VIRTUAL_CONTAINER_OPEN, input, this.user));
                doNothing().when(packet).send(BedrockProtocol.class);
                this.protocol.translate(packet);
                assertTrue(packet.isCancelled());
                if (this.inventory.getCurrentContainer() != previous) {
                    verify(packet).send(BedrockProtocol.class);
                    assertEquals(0, input.readableBytes());
                    assertEquals(window, packet.get(Types.VAR_INT, 0));
                    assertEquals(BedrockProtocol.MAPPINGS.getJavaMenuId("generic_9x" + ((count + 8) / 9)), packet.get(Types.VAR_INT, 1));
                }
            } finally {
                input.release();
            }
        }

        private void screenStatus(final NativeContainerStatus status) throws Exception {
            final ByteBuf input = Unpooled.buffer();
            try {
                Types.STRING.write(input, NativeContainerStatus.CHANNEL);
                NativeContainerStatus.TYPE.write(input, status);
                final var packet = new PacketWrapperImpl(ServerboundPackets26_3.CUSTOM_PAYLOAD, input, this.user);
                MultiStatePackets.CUSTOM_PAYLOAD_HANDLER.handle(packet);
                assertTrue(packet.isCancelled());
            } finally {
                input.release();
            }
        }

        private void virtualClose(final long session, final int kind, final int cause) throws Exception {
            assertTrue(this.translate(ClientboundBedrockPackets.VIRTUAL_CONTAINER_CLOSE, input -> {
                BedrockTypes.UNSIGNED_VAR_LONG.write(input, session);
                input.writeByte(kind);
                input.writeByte(cause);
            }));
        }

        private boolean translate(final ClientboundBedrockPackets id, final PacketBody body) throws Exception {
            final ByteBuf input = Unpooled.buffer();
            try {
                body.write(input);
                final PacketWrapper packet = new PacketWrapperImpl(id, input, this.user);
                this.protocol.translate(packet);
                return packet.isCancelled();
            } finally {
                input.release();
            }
        }

        private void assertClosed(final Container original) {
            assertNull(this.inventory.getCurrentContainer());
            assertSame(original, this.inventory.getPendingCloseContainer());
            this.packets.verify(() -> PacketFactory.sendJavaContainerClose(this.user, (byte) 8));
            this.packets.verify(() -> PacketFactory.sendBedrockContainerClose(this.user, (byte) 8, ContainerType.NONE));
        }

        private void take(final ContainerEnumName expectedSource) {
            final Container menu = this.inventory.getCurrentContainer();
            final BedrockItem stack = new BedrockItem(1);
            stack.setAmount(4);
            stack.setNetId(47);
            menu.setItem(3, stack);
            this.takeExisting(expectedSource);
        }

        private void takeExisting(final ContainerEnumName expectedSource) {
            final Container menu = this.inventory.getCurrentContainer();
            final ItemStackRequestInfo[] captured = new ItemStackRequestInfo[1];
            this.packets.when(() -> PacketFactory.sendBedrockInventoryRequest(eq(this.user), any()))
                    .thenAnswer(call -> {
                        captured[0] = ((ItemStackRequestInfo[]) call.getArgument(1))[0];
                        return null;
                    });
            assertTrue(menu.handleClick(0, (short) 3, (byte) 0, ContainerInput.PICKUP));
            assertNotNull(captured[0]);
            final var action = assertInstanceOf(ItemStackRequestAction.TakeAction.class, captured[0].actions().getFirst());
            assertEquals(expectedSource, action.source().container().name());
            assertEquals(3, action.source().slot());
            assertEquals(47, action.source().stackNetworkId());
            assertEquals(4, action.count());
            assertTrue(menu.getItem(3).isEmpty());
            assertEquals(4, this.inventory.getHudContainer().getItem(0).amount());
        }

        @Override
        public void close() {
            this.via.close();
            this.packets.close();
        }
    }

    @FunctionalInterface
    private interface PacketBody {
        void write(ByteBuf input) throws Exception;
    }

    private static final class TestProtocol extends BedrockProtocol {

        private TestProtocol() {
            ClientPlayerPackets.register(this);
            InventoryPackets.register(this);
        }

        private void playerLoaded(final UserConnection user) throws Exception {
            final var packet = new PacketWrapperImpl(ServerboundPackets26_3.PLAYER_LOADED, Unpooled.EMPTY_BUFFER, user);
            this.serverboundMappings.mappedPacket(State.PLAY, packet.getId()).handler().handle(packet);
            assertTrue(packet.isCancelled());
        }

        private void translate(final PacketWrapper packet) throws Exception {
            final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
            mapping.applyType(packet);
            mapping.handler().handle(packet);
        }
    }

}

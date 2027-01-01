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
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.protocol.packet.State;
import net.raphimc.viabedrock.ConnectionFixtures;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.api.chunk.datapalette.BedrockDataPalette;
import net.raphimc.viabedrock.api.chunk.section.BedrockChunkSectionImpl;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.api.model.NativeContainerData;
import net.raphimc.viabedrock.api.model.container.entity.MerchantContainer;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import java.util.logging.Logger;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.raphimc.viabedrock.api.model.NativeContainerItems;
import net.raphimc.viabedrock.api.model.NativeContainerMessage;
import net.raphimc.viabedrock.api.model.container.ChestContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.api.model.NativeContainerStatus;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.block.HopperContainer;
import net.raphimc.viabedrock.api.model.container.block.Generic3x3Container;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.api.model.container.block.BrewingStandContainer;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.resourcepack.ui.NativeUiContext;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.NativeContainerUiState;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NativeContainerOpeningPacketTest {

    private static ResourcePackStorage packs;
    private static Field statesField;
    private static Object previousStates;
    private static Field menusField;
    private static Object previousMenus;
    private static Field containersField;
    private static Object previousContainers;

    @BeforeAll
    static void loadActualJavaMenuRegistry() throws Exception {
        // Item codecs need the structured data keys before VersionedTypes initializes.
        Class.forName(StructuredDataKey.class.getName());
        packs = createPacks();
        final var menus = new ArrayList<String>();
        try (var reader = new InputStreamReader(NativeContainerOpeningPacketTest.class.getResourceAsStream(
                "/assets/viabedrock/data/java/via_mappings.json"), StandardCharsets.UTF_8)) {
            JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("menus").forEach(menu -> menus.add("minecraft:" + menu.getAsString()));
        }
        statesField = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("javaBlockStates");
        statesField.setAccessible(true);
        previousStates = statesField.get(BedrockProtocol.MAPPINGS);
        statesField.set(BedrockProtocol.MAPPINGS, HashBiMap.create(Map.of(
                BlockState.fromString("minecraft:air"), 0,
                BlockState.fromString("minecraft:chest[type=single,facing=north]"), 1,
                BlockState.fromString("minecraft:chest[type=single,facing=south]"), 2,
                BlockState.fromString("minecraft:trapped_chest[type=single,facing=north]"), 3)));
        menusField = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("javaMenus");
        menusField.setAccessible(true);
        previousMenus = menusField.get(BedrockProtocol.MAPPINGS);
        menusField.set(BedrockProtocol.MAPPINGS, menus);
        containersField = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("bedrockToJavaContainers");
        containersField.setAccessible(true);
        previousContainers = containersField.get(BedrockProtocol.MAPPINGS);
        containersField.set(BedrockProtocol.MAPPINGS, Map.of(ContainerType.CONTAINER, menus.indexOf("minecraft:generic_9x3"),
                ContainerType.MINECART_CHEST, menus.indexOf("minecraft:generic_9x3")));
    }

    @AfterAll
    static void restoreRegistry() throws Exception {
        packs = null;
        statesField.set(BedrockProtocol.MAPPINGS, previousStates);
        menusField.set(BedrockProtocol.MAPPINGS, previousMenus);
        containersField.set(BedrockProtocol.MAPPINGS, previousContainers);
    }

    private static ResourcePackStorage createPacks() {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"uuid\":\"" + UUID.randomUUID()
                + "\",\"version\":[1,0,0],\"name\":\"test\"}}");
        content.putString("ui/chest_screen.json", """
                {"namespace":"chest","small_chest_screen":{"type":"screen","controls":[{"content@$screen_content":{}}],"$screen_content":"chest.small_chest_panel"},
                 "large_chest_screen":{"type":"screen","controls":[{"content@$screen_content":{}}],"$screen_content":"chest.large_chest_panel"},
                 "small_chest_panel":{"type":"panel","controls":[{"caption":{"type":"label","text":"$container_title","localize":"$localize_title"}}]},
                 "large_chest_panel@chest.small_chest_panel":{}}
                """);
        content.putString("texts/en_US.lang", "actor.key=Social Menu\n");
        final var resources = new ResourcePackStorage(List.of(new ResourcePack(content)));
        resources.setLoadedOnJavaClient();
        resources.setUiContextToken("d".repeat(64));
        resources.confirmUiContext(new NativeUiContext.Confirmation(1, "d".repeat(64)));
        return resources;
    }

    @Test
    void withholdsNativePresentationUntilItsConvertedResourcesLoad() throws Exception {
        final var user = mock(UserConnection.class);
        final var channels = new ChannelStorage();
        channels.addChannels(List.of(NativeContainerMessage.CHANNEL));
        final var resources = spy(packs);
        when(resources.isLoadedOnJavaClient()).thenReturn(false);
        final Map<Class<?>, Object> storage = Map.of(ChannelStorage.class, channels,
                NativeContainerUiState.class, new NativeContainerUiState(), ResourcePackStorage.class, resources);
        ConnectionFixtures.bindStorage(user, storage);
        final var sent = new ArrayList<byte[]>();
        final var open = outbound(ClientboundPackets26_4.OPEN_SCREEN, user, sent);
        open.write(Types.VAR_INT, 7);
        try (var factory = mockStatic(PacketWrapper.class)) {
            factory.when(() -> PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user))
                    .thenAnswer(call -> outbound(ClientboundPackets26_4.CUSTOM_PAYLOAD, user, sent));
            ContainerPresentation.sendNativeContainerPresentation(open, ContainerUi.Kind.CHEST_3_ROWS, new ContainerUi.Title("", false));
            assertFalse(open.isCancelled());
            assertTrue(sent.isEmpty());
            when(resources.isLoadedOnJavaClient()).thenReturn(true);
            ContainerPresentation.sendNativeContainerPresentation(open, ContainerUi.Kind.CHEST_3_ROWS, new ContainerUi.Title("", false));
            assertTrue(open.isCancelled());
            assertEquals(2, sent.size());
            final var payload = Unpooled.wrappedBuffer(sent.get(1));
            try {
                Types.VAR_INT.readPrimitive(payload);
                Types.STRING.read(payload);
                assertEquals(1, NativeContainerMessage.TYPE.read(payload).sequence());
            } finally {
                payload.release();
            }
        }
    }

    @Test
    void selectsActualBedrockStorageVariantsAndNegotiatesTheirChannel() throws Exception {
        final var cases = Map.ofEntries(
                Map.entry(ContainerType.HOPPER, ContainerUi.Kind.HOPPER),
                Map.entry(ContainerType.MINECART_HOPPER, ContainerUi.Kind.HOPPER),
                Map.entry(ContainerType.DISPENSER, ContainerUi.Kind.DISPENSER),
                Map.entry(ContainerType.DROPPER, ContainerUi.Kind.DROPPER),
                Map.entry(ContainerType.CHEST_BOAT, ContainerUi.Kind.CHEST_3_ROWS),
                Map.entry(ContainerType.MINECART_CHEST, ContainerUi.Kind.CHEST_3_ROWS));
        for (final var entry : cases.entrySet()) {
            assertEquals(entry.getValue(), ContainerPresentation.nativeContainerKind(entry.getKey(), null, entry.getValue().containerSlots()));
            assertNull(ContainerPresentation.nativeContainerKind(entry.getKey(), null, entry.getValue().containerSlots() + 1));
        }
        final var tags = Map.of(
                CustomBlockTags.BARREL, ContainerUi.Kind.BARREL,
                CustomBlockTags.SHULKER_BOX, ContainerUi.Kind.SHULKER_BOX,
                CustomBlockTags.ENDER_CHEST, ContainerUi.Kind.ENDER_CHEST);
        tags.forEach((tag, kind) -> assertEquals(kind, ContainerPresentation.nativeContainerKind(ContainerType.CONTAINER, tag, 27)));
        assertNull(ContainerPresentation.nativeContainerKind(ContainerType.FURNACE, null, 3));

        Assumptions.assumeTrue(ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var user = mock(UserConnection.class);
        final var channels = new ChannelStorage();
        final var resources = new ResourcePackStorage(List.of());
        resources.setLoadedOnJavaClient();
        resources.setUiContextToken("d".repeat(64));
        resources.confirmUiContext(new NativeUiContext.Confirmation(1, "d".repeat(64)));
        final Map<Class<?>, Object> storage = Map.of(ChannelStorage.class, channels,
                NativeContainerUiState.class, new NativeContainerUiState(), ResourcePackStorage.class, resources);
        ConnectionFixtures.bindStorage(user, storage);
        final var sent = new ArrayList<byte[]>();
        try (var factory = mockStatic(PacketWrapper.class)) {
            factory.when(() -> PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user))
                    .thenAnswer(call -> outbound(ClientboundPackets26_4.CUSTOM_PAYLOAD, user, sent));
            for (final var kind : ContainerUi.Kind.values()) {
                if (kind.logical()) {
                    // A logical container also needs native actions and its item channel; see its own test.
                    continue;
                }
                channels.addChannels(List.of(NativeContainerMessage.CHANNEL));
                final var old = outbound(ClientboundPackets26_4.OPEN_SCREEN, user, sent);
                old.write(Types.VAR_INT, 7);
                if (!kind.legacy()) {
                    ContainerPresentation.sendNativeContainerPresentation(old, kind, new ContainerUi.Title("", false));
                    assertFalse(old.isCancelled());
                    assertTrue(sent.isEmpty());
                }
                channels.addChannels(List.of(NativeContainerMessage.FAMILIES_CHANNEL));
                final var open = outbound(ClientboundPackets26_4.OPEN_SCREEN, user, sent);
                open.write(Types.VAR_INT, 7);
                ContainerPresentation.sendNativeContainerPresentation(open, kind, new ContainerUi.Title("", false));
                if (kind.minimumFormat() > 3) {
                    assertFalse(open.isCancelled());
                    assertTrue(sent.isEmpty());
                    channels.removeChannels(List.of(NativeContainerMessage.FAMILIES_CHANNEL));
                    continue;
                }
                assertTrue(open.isCancelled(), kind.name());
                assertEquals(2, sent.size());
                final var payload = Unpooled.wrappedBuffer(sent.get(1));
                try {
                    assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD.getId(), Types.VAR_INT.readPrimitive(payload));
                    assertEquals(NativeContainerMessage.FAMILIES_CHANNEL, Types.STRING.read(payload));
                    assertEquals(kind, NativeContainerMessage.FAMILIES_TYPE.read(payload).kind());
                    assertFalse(payload.isReadable());
                } finally {
                    payload.release();
                }
                sent.clear();
                channels.removeChannels(List.of(NativeContainerMessage.FAMILIES_CHANNEL));
            }
        }
    }

    @Test
    void brewingRequiresCounterCapabilityAndKeepsNativeInt32Snapshots() throws Exception {
        Assumptions.assumeTrue(ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var user = mock(UserConnection.class);
        final var channels = new ChannelStorage();
        final var tracker = new InventoryTracker(user);
        final var state = new NativeContainerUiState();
        final var brewing = new BrewingStandContainer(user, (byte) 7, null, null);
        tracker.setCurrentContainer(brewing);
        brewing.setData(0, 400);
        brewing.setData(1, 65536);
        brewing.setData(2, Integer.MAX_VALUE);
        final var resources = new ResourcePackStorage(List.of());
        resources.setLoadedOnJavaClient();
        resources.setUiContextToken("d".repeat(64));
        resources.confirmUiContext(new NativeUiContext.Confirmation(1, "d".repeat(64)));
        final Map<Class<?>, Object> storage = Map.of(ChannelStorage.class, channels, InventoryTracker.class, tracker,
                NativeContainerUiState.class, state, ResourcePackStorage.class, resources);
        ConnectionFixtures.bindStorage(user, storage);
        final var sent = new ArrayList<byte[]>();
        try (var factory = mockStatic(PacketWrapper.class)) {
            factory.when(() -> PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user))
                    .thenAnswer(call -> outbound(ClientboundPackets26_4.CUSTOM_PAYLOAD, user, sent));
            channels.addChannels(List.of(NativeContainerMessage.FAMILIES_CHANNEL, NativeContainerMessage.WORKSTATIONS_CHANNEL));
            final var unsupported = outbound(ClientboundPackets26_4.OPEN_SCREEN, user, sent);
            unsupported.write(Types.VAR_INT, 7);
            ContainerPresentation.sendNativeContainerPresentation(unsupported, ContainerUi.Kind.BREWING_STAND, new ContainerUi.Title("", false));
            assertFalse(unsupported.isCancelled());
            assertTrue(sent.isEmpty());
            channels.addChannels(List.of(NativeContainerData.CHANNEL));
            final var open = outbound(ClientboundPackets26_4.OPEN_SCREEN, user, sent);
            open.write(Types.VAR_INT, 7);
            ContainerPresentation.sendNativeContainerPresentation(open, ContainerUi.Kind.BREWING_STAND, new ContainerUi.Title("", false));
            assertTrue(open.isCancelled());
            assertEquals(2, sent.size());
            final var payload = Unpooled.wrappedBuffer(sent.get(1));
            try {
                Types.VAR_INT.readPrimitive(payload);
                assertEquals(NativeContainerMessage.WORKSTATIONS_CHANNEL, Types.STRING.read(payload));
                final var message = NativeContainerMessage.WORKSTATIONS_TYPE.read(payload);
                assertEquals(List.of(400, 65536, Integer.MAX_VALUE), message.data());
                final var input = Unpooled.buffer();
                try {
                    input.writeByte(7);
                    BedrockTypes.VAR_INT.writePrimitive(input, 1);
                    BedrockTypes.VAR_INT.writePrimitive(input, Integer.MAX_VALUE);
                    final var packet = new PacketWrapperImpl(ClientboundPackets26_4.CONTAINER_SET_DATA, input, user);
                    InventoryPackets.handleContainerData(packet);
                    assertFalse(packet.isCancelled());
                    assertEquals(3, sent.size());
                    final var counters = Unpooled.wrappedBuffer(sent.getLast());
                    try {
                        Types.VAR_INT.readPrimitive(counters);
                        assertEquals(NativeContainerData.CHANNEL, Types.STRING.read(counters));
                        final var update = NativeContainerData.TYPE.read(counters);
                        assertEquals(message.sequence(), update.sequence());
                        assertEquals(List.of(400, Integer.MAX_VALUE, Integer.MAX_VALUE), update.data());
                        assertFalse(counters.isReadable());
                    } finally {
                        counters.release();
                    }
                    assertEquals(0, brewing.serverRevision());
                } finally {
                    input.release();
                }
                assertFalse(message.nativeActions());
                assertFalse(payload.isReadable());
            } finally {
                payload.release();
            }
        }
    }

    @Test
    void sendsActualOpenBeforeItsProgramAndKeepsIncreasingSequenceForReusedId() throws Exception {
        final var user = mock(UserConnection.class);
        final var channels = new ChannelStorage();
        channels.addChannels(List.of(NativeContainerMessage.CHANNEL));
        final Map<Class<?>, Object> storage = Map.of(ChannelStorage.class, channels, NativeContainerUiState.class,
                new NativeContainerUiState(), ResourcePackStorage.class, packs);
        ConnectionFixtures.bindStorage(user, storage);
        final List<byte[]> sent = new ArrayList<>();
        try (var factory = mockStatic(PacketWrapper.class)) {
            factory.when(() -> PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user)).thenAnswer(call -> outbound(
                    ClientboundPackets26_4.CUSTOM_PAYLOAD, user, sent));
            for (final String family : List.of("minecraft:generic_9x3", "minecraft:generic_9x6")) {
                final int menuType = BedrockProtocol.MAPPINGS.getJavaMenuId(family);
                final PacketWrapper open = outbound(ClientboundPackets26_4.OPEN_SCREEN, user, sent);
                open.write(Types.VAR_INT, 7);
                open.write(Types.VAR_INT, menuType);
                open.write(Types.TAG, new StringTag("Actual display title"));
                ContainerPresentation.sendNativeContainerPresentation(open, family.equals("minecraft:generic_9x3") ? ContainerUi.Kind.CHEST_3_ROWS : ContainerUi.Kind.CHEST_6_ROWS, new ContainerUi.Title("Raw authored title", false));
                assertTrue(open.isCancelled());
            }
        }
        assertEquals(4, sent.size());
        for (int index = 0; index < 2; index++) {
            final var open = Unpooled.wrappedBuffer(sent.get(index * 2));
            final var payload = Unpooled.wrappedBuffer(sent.get(index * 2 + 1));
            try {
                assertEquals(ClientboundPackets26_4.OPEN_SCREEN.getId(), Types.VAR_INT.readPrimitive(open));
                assertEquals(7, Types.VAR_INT.readPrimitive(open));
                assertEquals(BedrockProtocol.MAPPINGS.getJavaMenuId(index == 0 ? "minecraft:generic_9x3" : "minecraft:generic_9x6"),
                        Types.VAR_INT.readPrimitive(open));
                assertEquals("Actual display title", ((StringTag) Types.TAG.read(open)).getValue());
                assertFalse(open.isReadable());
                assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD.getId(), Types.VAR_INT.readPrimitive(payload));
                final boolean families = user.get(ChannelStorage.class).hasChannel(NativeContainerMessage.FAMILIES_CHANNEL);
                assertEquals(families ? NativeContainerMessage.FAMILIES_CHANNEL : NativeContainerMessage.CHANNEL, Types.STRING.read(payload));
                final var message = (families ? NativeContainerMessage.FAMILIES_TYPE : NativeContainerMessage.TYPE).read(payload);
                assertEquals(7, message.menuId());
                assertEquals(index + 1, message.sequence());
                assertEquals(index == 0 ? ContainerUi.Kind.CHEST_3_ROWS : ContainerUi.Kind.CHEST_6_ROWS, message.kind());
                assertEquals("Raw authored title", message.conditionTitle());
                assertEquals(1, message.context());
                assertFalse(payload.isReadable());
            } finally {
                open.release();
                payload.release();
            }
        }
    }

    @Test
    void ordinaryClientsAndOtherMenuFamiliesKeepTheirOriginalOpenPacket() throws Exception {
        final var user = mock(UserConnection.class);
        final var channels = new ChannelStorage();
        final Map<Class<?>, Object> storage = new HashMap<>();
        storage.put(ChannelStorage.class, channels);
        storage.put(NativeContainerUiState.class, new NativeContainerUiState());
        storage.put(ResourcePackStorage.class, packs);
        ConnectionFixtures.bindStorage(user, storage);
        final var sent = new ArrayList<byte[]>();
        final var open = outbound(ClientboundPackets26_4.OPEN_SCREEN, user, sent);
        ContainerPresentation.sendNativeContainerPresentation(open, ContainerUi.Kind.CHEST_3_ROWS, new ContainerUi.Title("Actual", false));
        channels.addChannels(List.of(NativeContainerMessage.CHANNEL));
        open.write(Types.VAR_INT, 7);
        ContainerPresentation.sendNativeContainerPresentation(open, null, new ContainerUi.Title("Actual", false));
        assertFalse(open.isCancelled());
        assertTrue(sent.isEmpty());
    }

    @Test
    void requiresFamilyNegotiationBeforeOfferingRedstoneStorageActions() throws Exception {
        for (final var type : List.of(ContainerType.HOPPER, ContainerType.DISPENSER, ContainerType.DROPPER)) {
            final var user = mock(UserConnection.class);
            final var tracker = mock(InventoryTracker.class);
            final var channels = new ChannelStorage();
            channels.addChannels(List.of(NativeContainerMessage.CURRENT_CHANNEL, NativeContainerStatus.CHANNEL));
            final var state = new NativeContainerUiState();
            final Container menu = type == ContainerType.HOPPER ? new HopperContainer(user, (byte) 7, null, null)
                    : new Generic3x3Container(user, (byte) 7, type, null, null);
            final Map<Class<?>, Object> storage = Map.of(ChannelStorage.class, channels, NativeContainerUiState.class, state,
                    ResourcePackStorage.class, packs, InventoryTracker.class, tracker, GameSessionStorage.class, mock(GameSessionStorage.class));
            ConnectionFixtures.bindStorage(user, storage);
            when(tracker.getCurrentContainer()).thenReturn(menu);
            final var kind = ContainerPresentation.nativeContainerKind(type, null, menu.size());
            assertNotNull(kind);
            final List<byte[]> sent = new ArrayList<>();
            final var open = outbound(ClientboundPackets26_4.OPEN_SCREEN, user, sent);
            open.write(Types.VAR_INT, 7);
            open.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaMenuId(type == ContainerType.HOPPER ? "minecraft:hopper" : "minecraft:generic_3x3"));
            open.write(Types.TAG, new StringTag("Storage"));
            try (var factory = mockStatic(PacketWrapper.class)) {
                factory.when(() -> PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user)).thenAnswer(call -> outbound(
                        ClientboundPackets26_4.CUSTOM_PAYLOAD, user, sent));
                ContainerPresentation.sendNativeContainerPresentation(open, kind, new ContainerUi.Title("Storage", false));
                assertFalse(open.isCancelled());
                assertTrue(sent.isEmpty());
                channels.addChannels(List.of(NativeContainerMessage.FAMILIES_CHANNEL));
                ContainerPresentation.sendNativeContainerPresentation(open, kind, new ContainerUi.Title("Storage", false));
                assertTrue(open.isCancelled());
            }
            assertEquals(2, sent.size());
            final var payload = Unpooled.wrappedBuffer(sent.get(1));
            try {
                assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD.getId(), Types.VAR_INT.readPrimitive(payload));
                assertEquals(NativeContainerMessage.FAMILIES_CHANNEL, Types.STRING.read(payload));
                final var message = NativeContainerMessage.FAMILIES_TYPE.read(payload);
                assertEquals(kind, message.kind());
                assertEquals(7, message.menuId());
                assertEquals(1, message.sequence());
                assertTrue(message.awaitingContents());
                assertFalse(payload.isReadable());
                assertFalse(state.blocksVanillaClicks());
            } finally {
                payload.release();
            }
        }
    }

    @Test
    void unsupportedProgramsDoNotConsumePresentationSequence() {
        final var state = new NativeContainerUiState();
        assertNull(state.prepare(1, 7, null, new ContainerUi.Title("Actual", false), packs.getContainerUi(), List.of()));
        assertNull(state.prepare(1, 7, ContainerUi.Kind.CHEST_3_ROWS, null, packs.getContainerUi(), List.of()));
        assertNull(state.prepare(1, 7, ContainerUi.Kind.CHEST_3_ROWS, new ContainerUi.Title("Actual", false), new ContainerUi(new JsonUiProgram(List.of())), List.of()));
        final var first = state.prepare(1, 7, ContainerUi.Kind.CHEST_3_ROWS, new ContainerUi.Title("Actual", false), packs.getContainerUi(), List.of());
        final var second = state.prepare(1, 7, ContainerUi.Kind.CHEST_3_ROWS, new ContainerUi.Title("Actual", false), packs.getContainerUi(), List.of());
        assertNotNull(first);
        assertNotNull(second);
        assertEquals(1, first.sequence());
        assertEquals(2, second.sequence());
    }

    @Test
    void actualActorOpenSharesSelectedRawTitleAndTranslatedCaptionWithItsProgram() throws Exception {
        for (final String filtered : List.of("", "actor.key", "§aFiltered caption")) {
            try (var fixture = new OpeningFixture()) {
                final Entity actor = fixture.actor("Primary caption", EntityDataTypesBedrock.STRING);
                actor.entityData().put(ActorDataIds.FILTERED_NAME, new EntityData(132, EntityDataTypesBedrock.STRING, filtered));
                final String selected = filtered.isEmpty() ? "Primary caption" : filtered;
                final String displayed = filtered.equals("actor.key") ? "Social Menu" : filtered.isEmpty() ? "Primary caption" : "Filtered caption";
                fixture.open(123);
                assertEquals(displayed, fixture.inventory.getCurrentContainer().title().asUnformattedString());
                final var message = fixture.message();
                assertEquals(selected, message.conditionTitle());
                assertTrue(message.localizeTitle());
                final var slots = new ArrayList<ContainerUi.Slot>();
                for (int slot = 0; slot < 63; slot++) {
                    slots.add(new ContainerUi.Slot(slot, Map.of()));
                }
                // The frontend view takes the raw title from the message, not from the Java caption.
                final var scene = message.ui(packs.getJsonUiProgram()).resolve(new ContainerUi.MenuView(8,
                        ContainerUi.Kind.CHEST_3_ROWS, "Java caption must not replace raw conditions", slots, Map.of(), List.of()));
                assertNotNull(scene);
                final var content = scene.getAsJsonObject("root").getAsJsonArray("children").get(0).getAsJsonObject();
                final var caption = content.getAsJsonArray("children").get(0).getAsJsonObject();
                assertEquals(filtered.equals("actor.key") ? displayed : selected, caption.get("text").getAsString());
                if (!filtered.isEmpty()) {
                    actor.entityData().put(ActorDataIds.FILTERED_NAME, new EntityData(132, EntityDataTypesBedrock.STRING, "Later update"));
                    assertEquals(displayed, fixture.inventory.getCurrentContainer().title().asUnformattedString());
                    assertEquals(selected, message.conditionTitle());
                }
            }
        }
    }

    /** CubeCraft actors set CONTAINER_SIZE 549 (EggWars shop) and 126 (Skyblock quests) before ContainerOpen. */
    @Test
    void actorMetadataAboveJavaChestsOpensLogicalContainerWithItsFullItemState() throws Exception {
        try (var fixture = new OpeningFixture()) {
            fixture.user.get(ChannelStorage.class).addChannels(List.of(NativeContainerMessage.FAMILIES_CHANNEL,
                    NativeContainerMessage.CURRENT_CHANNEL, NativeContainerStatus.CHANNEL, NativeContainerItems.CHANNEL));
            final var game = mock(GameSessionStorage.class);
            when(game.isInventoryServerAuthoritative()).thenReturn(true);
            fixture.storage.put(GameSessionStorage.class, game);
            final Entity actor = fixture.actor("cc_custom*eggwars_shopEggWars Shop", EntityDataTypesBedrock.STRING);
            actor.entityData().put(ActorDataIds.CONTAINER_SIZE, new EntityData(45, EntityDataTypesBedrock.INT, 549));
            fixture.open(123, 3);
            final var menu = (ChestContainer) fixture.inventory.getCurrentContainer();
            assertTrue(menu.logical());
            assertEquals(549, menu.size());
            assertEquals(54, menu.javaSize());
            final var message = fixture.message();
            assertEquals(ContainerUi.Kind.LOGICAL_CHEST, message.kind());
            assertEquals(549, message.containerSlots());
            final var opened = fixture.items(2);
            assertTrue(opened.reset());
            assertTrue(opened.entries().isEmpty());
            assertEquals(message.sequence(), opened.sequence());

            final BedrockItem[] contents = BedrockItem.emptyArray(549);
            for (int slot = 0; slot < contents.length; slot++) {
                contents[slot] = new BedrockItem(1);
                contents[slot].setAmount(1 + slot % 64);
            }
            assertTrue(menu.setItems(contents));
            PacketFactory.sendNativeContainerItems(fixture.user, menu);
            final var full = fixture.items(3);
            assertFalse(full.reset());
            assertEquals(549, full.entries().size());
            assertEquals(548, full.entries().getLast().slot());
            final var high = new BedrockItem(2);
            high.setAmount(1);
            assertTrue(menu.setItem(487, high));
            PacketFactory.sendNativeContainerItems(fixture.user, menu);
            assertEquals(List.of(487), fixture.items(4).entries().stream().map(NativeContainerItems.Entry::slot).toList());
            assertEquals(5, fixture.sent.size());
        }
    }

    @Test
    void oversizedReceiverKeepsFittingMenusInJavaAndDeliversHighSlotsOnlyWithItemAuthority() throws Exception {
        for (final int size : new int[] {36, 54, 126}) {
            try (var fixture = new OpeningFixture()) {
                final var channels = fixture.user.get(ChannelStorage.class);
                channels.removeChannels(List.of(NativeContainerMessage.CHANNEL));
                channels.addChannels(List.of(NativeContainerMessage.OVERSIZED_CHANNEL, NativeContainerStatus.CHANNEL, NativeContainerItems.CHANNEL));
                final var game = mock(GameSessionStorage.class);
                when(game.isInventoryServerAuthoritative()).thenReturn(true);
                fixture.storage.put(GameSessionStorage.class, game);
                final Entity actor = fixture.actor("Quests", EntityDataTypesBedrock.STRING);
                actor.entityData().put(ActorDataIds.CONTAINER_SIZE, new EntityData(45, EntityDataTypesBedrock.INT, size));
                if (size != 126) {
                    fixture.open(123, 0);
                    assertEquals(size, fixture.inventory.getCurrentContainer().javaSize());
                    continue;
                }
                fixture.open(123, 3);
                final var message = fixture.message(NativeContainerMessage.OVERSIZED_CHANNEL);
                assertTrue(message.nativeActions());
                assertEquals(126, message.containerSlots());
                final var menu = fixture.inventory.getCurrentContainer();
                final var last = new BedrockItem(2);
                last.setAmount(1);
                assertTrue(menu.setItem(125, last));
                PacketFactory.sendNativeContainerItems(fixture.user, menu);
                assertEquals(125, fixture.items(3).entries().getFirst().slot());
            }
        }
    }

    /** The recorded CubeCraft Profile actor advertises 36 slots and sends all 36 items. */
    @Test
    void actorMetadataWithinJavaChestRangeKeepsItemsAndUsesMatchingRows() throws Exception {
        for (final int size : new int[] {36, 28}) {
            try (var fixture = new OpeningFixture()) {
                fixture.user.get(ChannelStorage.class).addChannels(List.of(NativeContainerMessage.FAMILIES_CHANNEL,
                        NativeContainerMessage.CURRENT_CHANNEL, NativeContainerStatus.CHANNEL, NativeContainerItems.CHANNEL));
                final var game = mock(GameSessionStorage.class);
                when(game.isInventoryServerAuthoritative()).thenReturn(true);
                fixture.storage.put(GameSessionStorage.class, game);
                final Entity actor = fixture.actor("cc_custom*profileProfile", EntityDataTypesBedrock.STRING);
                actor.entityData().put(ActorDataIds.CONTAINER_SIZE, new EntityData(45, EntityDataTypesBedrock.INT, size));
                fixture.open(123, 3);
                final var menu = (ChestContainer) fixture.inventory.getCurrentContainer();
                assertTrue(menu.logical());
                assertEquals(size, menu.size());
                assertEquals(36, menu.javaSize());
                assertEquals(ContainerUi.Kind.LOGICAL_CHEST, fixture.message().kind());
                assertEquals(size, fixture.message().containerSlots());
                final var contents = BedrockItem.emptyArray(size);
                contents[size - 1] = new BedrockItem(1);
                contents[size - 1].setAmount(7);
                assertTrue(menu.setItems(contents));
                PacketFactory.sendNativeContainerItems(fixture.user, menu);
                final var items = fixture.items(3);
                // The opening reset already supplied empty cells; only the changed final cell is sent.
                assertEquals(1, items.entries().size());
                assertEquals(size - 1, items.entries().getLast().slot());
                assertEquals(7, menu.getItem(size - 1).amount());
                assertEquals(-1, menu.javaSlot(size));
                assertEquals(size - 1, menu.javaSlot(size - 1));
            }
        }
    }

    @Test
    void actorMetadataRejectsMissingMalformedAndOutOfBoundsSizes() {
        try (var fixture = new OpeningFixture()) {
            final Entity actor = fixture.actor("Profile", EntityDataTypesBedrock.STRING);
            assertEquals(-1, ContainerPresentation.actorContainerSize(actor));
            for (final int size : new int[] {-1, 0, ContainerUi.Kind.MAX_LOGICAL_SLOTS + 1}) {
                actor.entityData().put(ActorDataIds.CONTAINER_SIZE, new EntityData(45, EntityDataTypesBedrock.INT, size));
                assertEquals(-1, ContainerPresentation.actorContainerSize(actor), Integer.toString(size));
            }
            for (final int size : new int[] {1, 27, 36, 54, 126, 549}) {
                actor.entityData().put(ActorDataIds.CONTAINER_SIZE, new EntityData(45, EntityDataTypesBedrock.INT, size));
                assertEquals(size, ContainerPresentation.actorContainerSize(actor));
            }
            actor.entityData().put(ActorDataIds.CONTAINER_SIZE, new EntityData(45, EntityDataTypesBedrock.STRING, "549"));
            assertEquals(-1, ContainerPresentation.actorContainerSize(actor));
        }
    }

    @Test
    void malformedFilteredMetadataDoesNotMaskNameAndMissingNamesKeepDefault() throws Exception {
        try (var fixture = new OpeningFixture()) {
            final Entity actor = fixture.actor("actor.key", EntityDataTypesBedrock.STRING);
            actor.entityData().put(ActorDataIds.FILTERED_NAME, new EntityData(132, EntityDataTypesBedrock.INT, 42));
            fixture.open(123);
            assertEquals("Social Menu", fixture.inventory.getCurrentContainer().title().asUnformattedString());
            assertEquals("actor.key", fixture.message().conditionTitle());
        }
        for (final boolean tracked : List.of(false, true)) {
            try (var fixture = new OpeningFixture()) {
                if (tracked) {
                    fixture.actor(42, EntityDataTypesBedrock.INT);
                }
                fixture.open(123);
                assertEquals("container.chest", fixture.inventory.getCurrentContainer().title().asUnformattedString());
                assertTrue(fixture.message().localizeTitle());
            }
        }
    }

    @Test
    void namedChestMinecartsUseTheirLiteralActorNameAsCaption() throws Exception {
        // Installed Bedrock 1.26.60.5 headers showed "REA owner A" and "REA owner B" for two named chest minecarts.
        for (final String name : List.of("REA owner A", "REA owner B")) {
            try (var fixture = new OpeningFixture()) {
                fixture.actor("minecraft:chest_minecart", name, EntityDataTypesBedrock.STRING);
                fixture.open(123);
                assertEquals(name, fixture.inventory.getCurrentContainer().title().asUnformattedString());
                assertEquals(name, fixture.message().conditionTitle());
            }
        }
        try (var fixture = new OpeningFixture()) {
            fixture.actor("minecraft:chest_minecart", "", EntityDataTypesBedrock.STRING);
            fixture.open(123);
            assertEquals("container.minecart", fixture.inventory.getCurrentContainer().title().asUnformattedString());
        }
    }

    @Test
    void physicalStorageVariantsUseLocalizedDefaultTitles() throws Exception {
        final var titles = Map.of(
                CustomBlockTags.BARREL, "container.barrel",
                CustomBlockTags.SHULKER_BOX, "container.shulkerbox",
                CustomBlockTags.ENDER_CHEST, "container.enderchest");
        for (final var entry : titles.entrySet()) {
            try (var fixture = new OpeningFixture()) {
                fixture.user.get(ChannelStorage.class).addChannels(List.of(NativeContainerMessage.FAMILIES_CHANNEL));
                when(fixture.user.get(ChunkTracker.class).getBlockEntity(OpeningFixture.POSITION)).thenReturn(null);
                when(fixture.user.get(BlockStateRewriter.class).tag(anyInt())).thenReturn(entry.getKey());
                fixture.open(-1);
                final var message = fixture.message();
                assertEquals(ContainerPresentation.nativeContainerKind(ContainerType.CONTAINER, entry.getKey(), 27), message.kind());
                assertEquals(fixture.inventory.getCurrentContainer().title().asUnformattedString(), message.conditionTitle());
                assertEquals(entry.getValue(), message.conditionTitle());
                assertTrue(message.localizeTitle());
            }
        }
    }

    @Test
    void coordinateOnlyChestOpensSixRowsOnlyForAnAdjacentPartner() throws Exception {
        for (final int offset : List.of(-1, 1, 0, 2)) {
            try (var fixture = new OpeningFixture()) {
                final var tag = new CompoundTag();
                tag.putString("id", "Chest");
                tag.putInt("pairx", OpeningFixture.POSITION.x() + offset);
                tag.putInt("pairz", OpeningFixture.POSITION.z());
                when(fixture.user.get(ChunkTracker.class).getBlockEntity(OpeningFixture.POSITION))
                        .thenReturn(new BedrockBlockEntity(OpeningFixture.POSITION, tag));
                fixture.open(-1);
                final boolean paired = Math.abs(offset) == 1;
                assertEquals(paired ? 54 : 27, fixture.inventory.getCurrentContainer().size());
                assertEquals(paired ? ContainerUi.Kind.CHEST_6_ROWS : ContainerUi.Kind.CHEST_3_ROWS,
                        fixture.message().kind());
            }
        }
    }

    @Test
    void stalePairCoordinatesOverrideTheLeadFlagWhenThePartnerIsGoneOrIncompatible() throws Exception {
        final BlockPosition partner = new BlockPosition(1, 64, 0);
        for (final int neighbor : List.of(0, 1, 2, 3)) {
            try (var fixture = new OpeningFixture()) {
                final var chunks = fixture.user.get(ChunkTracker.class);
                final var tag = new CompoundTag();
                tag.putString("id", "Chest");
                tag.putByte("pairlead", (byte) 1);
                tag.putInt("pairx", partner.x());
                tag.putInt("pairz", partner.z());
                when(chunks.getBlockEntity(OpeningFixture.POSITION)).thenReturn(new BedrockBlockEntity(OpeningFixture.POSITION, tag));
                final var section = new BedrockChunkSectionImpl(true);
                section.addPalette(PaletteType.BLOCKS, new BedrockDataPalette());
                when(chunks.getChunkSection(partner)).thenReturn(section);
                when(chunks.getJavaBlockState(partner)).thenReturn(neighbor);
                fixture.open(-1);
                assertEquals(neighbor == 1 ? 54 : 27, fixture.inventory.getCurrentContainer().size());
                assertEquals(neighbor == 1 ? "container.chestDouble" : "container.chest", fixture.message().conditionTitle());
            }
        }
    }

    @Test
    void pairedChestUsesLargeDefaultTitleAndPreservesCustomNames() throws Exception {
        for (final boolean named : List.of(false, true)) {
            try (var fixture = new OpeningFixture()) {
                final var tag = new CompoundTag();
                tag.putString("id", "Chest");
                tag.putByte("pairlead", (byte) 1);
                if (named) {
                    tag.putString("CustomName", "actor.key");
                }
                when(fixture.user.get(ChunkTracker.class).getBlockEntity(OpeningFixture.POSITION))
                        .thenReturn(new BedrockBlockEntity(OpeningFixture.POSITION, tag));
                fixture.open(-1);
                final var message = fixture.message();
                assertEquals(54, fixture.inventory.getCurrentContainer().size());
                assertEquals(ContainerUi.Kind.CHEST_6_ROWS, message.kind());
                assertEquals(named ? "Social Menu" : "container.chestDouble",
                        fixture.inventory.getCurrentContainer().title().asUnformattedString());
                assertEquals(named ? "actor.key" : "container.chestDouble", message.conditionTitle());
                assertEquals(!named, message.localizeTitle());
            }
        }
    }

    @Test
    void physicalCustomNameKeepsTranslatedJavaCaptionAndRawNativeTitle() throws Exception {
        try (var fixture = new OpeningFixture()) {
            fixture.open(-1);
            assertEquals("Social Menu", fixture.inventory.getCurrentContainer().title().asUnformattedString());
            final var message = fixture.message();
            assertEquals("actor.key", message.conditionTitle());
            assertFalse(message.localizeTitle());
        }
    }

    private static PacketWrapper outbound(final ClientboundPackets26_4 type, final UserConnection user, final List<byte[]> sent) throws Exception {
        final PacketWrapper wrapper = spy(new PacketWrapperImpl(type, null, user));
        doAnswer(call -> {
            final var buffer = Unpooled.buffer();
            try {
                wrapper.writeToBuffer(buffer);
                final byte[] bytes = new byte[buffer.readableBytes()];
                buffer.readBytes(bytes);
                sent.add(bytes);
                return null;
            } finally {
                buffer.release();
            }
        }).when(wrapper).send(BedrockProtocol.class);
        return wrapper;
    }

    @Test
    void opensMerchantWhenAnotherPlayerTradedLast() throws Exception {
        try (var fixture = new OpeningFixture();
             var packets = mockStatic(PacketFactory.class)) {
            fixture.actor("minecraft:villager_v2", "Librarian", EntityDataTypesBedrock.STRING);
            final var offers = mock(PacketWrapper.class);
            fixture.wrappers.when(() -> PacketWrapper.create(ClientboundPackets26_4.MERCHANT_OFFERS, fixture.user)).thenReturn(offers);
            final var input = Unpooled.buffer();
            try {
                input.writeByte(8);
                input.writeByte(ContainerType.TRADE.getValue());
                BedrockTypes.VAR_INT.write(input, 0);
                BedrockTypes.VAR_INT.write(input, 1);
                BedrockTypes.VAR_LONG.write(input, 123L);
                BedrockTypes.VAR_LONG.write(input, 42L); // The connected player has ID 1.
                BedrockTypes.STRING.write(input, "Librarian");
                input.writeBoolean(true);
                input.writeBoolean(true);
                final var data = new CompoundTag();
                data.put("Recipes", new ListTag<>(CompoundTag.class));
                BedrockTypes.NETWORK_TAG.write(input, data);
                final PacketWrapper packet = spy(new PacketWrapperImpl(ClientboundBedrockPackets.UPDATE_TRADE, input, fixture.user));
                doNothing().when(packet).send(BedrockProtocol.class);
                fixture.protocol.translate(packet);

                final var merchant = assertInstanceOf(MerchantContainer.class, fixture.inventory.getCurrentContainer());
                assertEquals(123L, merchant.traderId());
                assertEquals(BedrockProtocol.MAPPINGS.getJavaMenuId("minecraft:merchant"), packet.get(Types.VAR_INT, 1));
                verify(packet).send(BedrockProtocol.class);
                verify(offers).send(BedrockProtocol.class);
                packets.verify(() -> PacketFactory.sendBedrockContainerClose(fixture.user, (byte) 8, ContainerType.NONE), never());
            } finally {
                input.release();
            }
        }
    }

    private static final class OpeningFixture implements AutoCloseable {

        private static final BlockPosition POSITION = new BlockPosition(0, 64, 0);
        private final UserConnection user = mock(UserConnection.class);
        private final Map<Class<?>, Object> storage = new HashMap<>();
        private final InventoryTracker inventory = new InventoryTracker(this.user);
        private final EntityTracker entities = mock(EntityTracker.class);
        private final TestProtocol protocol = new TestProtocol();
        private final List<byte[]> sent = new ArrayList<>();
        private final MockedStatic<ViaBedrock> via = mockStatic(ViaBedrock.class);
        private final MockedStatic<PacketWrapper> wrappers = mockStatic(PacketWrapper.class);

        private OpeningFixture() {
            ConnectionFixtures.bindStorage(this.user, this.storage);
            final var channels = new ChannelStorage();
            channels.addChannels(List.of(NativeContainerMessage.CHANNEL));
            this.storage.put(ChannelStorage.class, channels);
            this.storage.put(NativeContainerUiState.class, new NativeContainerUiState());
            this.storage.put(ResourcePackStorage.class, packs);
            this.storage.put(InventoryTracker.class, this.inventory);
            this.storage.put(EntityTracker.class, this.entities);
            final var player = new ClientPlayerEntity(this.user, 1, new UUID(0, 1), new PlayerAbilities(1, (byte) 0, (byte) 0));
            player.setPosition(new Position3f(0.5F, 64.5F, 0.5F));
            when(this.entities.getClientPlayer()).thenReturn(player);
            final var chunks = mock(ChunkTracker.class);
            when(chunks.getJavaBlockState(POSITION)).thenReturn(1);
            when(chunks.getChunkSection(POSITION)).thenReturn(new BedrockChunkSectionImpl(true));
            final var tag = new CompoundTag();
            tag.putString("CustomName", "actor.key");
            when(chunks.getBlockEntity(POSITION)).thenReturn(new BedrockBlockEntity(POSITION, tag));
            this.storage.put(ChunkTracker.class, chunks);
            final var blocks = mock(BlockStateRewriter.class);
            when(blocks.tag(anyInt())).thenReturn("chest");
            this.storage.put(BlockStateRewriter.class, blocks);
            this.storage.put(ItemRewriter.class, mock(ItemRewriter.class));
            final var platform = mock(ViaBedrockPlatform.class);
            when(platform.getLogger()).thenReturn(Logger.getAnonymousLogger());
            this.via.when(ViaBedrock::getPlatform).thenReturn(platform);
            this.wrappers.when(() -> PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, this.user))
                    .thenAnswer(call -> outbound(ClientboundPackets26_4.CUSTOM_PAYLOAD, this.user, this.sent));
        }

        private Entity actor(final Object name, final EntityDataTypesBedrock type) {
            return this.actor("minecraft:npc", name, type);
        }

        private Entity actor(final String identifier, final Object name, final EntityDataTypesBedrock type) {
            final var actor = new Entity(this.user, 123, 45, identifier, 47, new UUID(0, 2), null);
            actor.entityData().put(ActorDataIds.NAME, new EntityData(4, type, name));
            when(this.entities.getEntityByUid(123)).thenReturn(actor);
            return actor;
        }

        private void open(final long actorId) throws Exception {
            this.open(actorId, 2);
        }

        private void open(final long actorId, final int packets) throws Exception {
            final var input = Unpooled.buffer();
            try {
                input.writeByte(8);
                input.writeByte(ContainerType.CONTAINER.getValue());
                BedrockTypes.BLOCK_POSITION.write(input, POSITION);
                BedrockTypes.VAR_LONG.write(input, actorId);
                final PacketWrapper packet = spy(new PacketWrapperImpl(ClientboundBedrockPackets.CONTAINER_OPEN, input, this.user));
                doAnswer(call -> {
                    final var output = Unpooled.buffer();
                    try {
                        packet.writeToBuffer(output);
                        final byte[] bytes = new byte[output.readableBytes()];
                        output.readBytes(bytes);
                        this.sent.add(bytes);
                    } finally {
                        output.release();
                    }
                    return null;
                }).when(packet).send(BedrockProtocol.class);
                this.protocol.translate(packet);
                assertEquals(0, input.readableBytes());
                assertEquals(packets, this.sent.size());
                if (packets == 0) {
                    assertFalse(packet.isCancelled());
                    return;
                }
                assertTrue(packet.isCancelled());
                final var open = Unpooled.wrappedBuffer(this.sent.getFirst());
                try {
                    assertEquals(ClientboundPackets26_4.OPEN_SCREEN.getId(), Types.VAR_INT.readPrimitive(open));
                    assertEquals(8, Types.VAR_INT.readPrimitive(open));
                    assertEquals(BedrockProtocol.MAPPINGS.getJavaMenuId("minecraft:generic_9x"
                            + this.inventory.getCurrentContainer().javaSize() / 9), Types.VAR_INT.readPrimitive(open));
                    assertEquals(TextUtil.textComponentToNbt(this.inventory.getCurrentContainer().title()), Types.TAG.read(open));
                    assertFalse(open.isReadable());
                } finally {
                    open.release();
                }
            } finally {
                input.release();
            }
        }

        private NativeContainerMessage message() {
            return this.message(this.user.get(ChannelStorage.class).hasChannel(NativeContainerMessage.FAMILIES_CHANNEL)
                    ? NativeContainerMessage.FAMILIES_CHANNEL : NativeContainerMessage.CHANNEL);
        }

        private NativeContainerMessage message(final String channel) {
            final var payload = Unpooled.wrappedBuffer(this.sent.get(1));
            try {
                assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD.getId(), Types.VAR_INT.readPrimitive(payload));
                final boolean families = !channel.equals(NativeContainerMessage.CHANNEL);
                assertEquals(channel, Types.STRING.read(payload));
                final var message = (families ? NativeContainerMessage.FAMILIES_TYPE : NativeContainerMessage.TYPE).read(payload);
                assertFalse(payload.isReadable());
                return message;
            } finally {
                payload.release();
            }
        }

        private NativeContainerItems items(final int index) {
            final var payload = Unpooled.wrappedBuffer(this.sent.get(index));
            try {
                assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD.getId(), Types.VAR_INT.readPrimitive(payload));
                assertEquals(NativeContainerItems.CHANNEL, Types.STRING.read(payload));
                final var items = NativeContainerItems.TYPE.read(payload);
                assertFalse(payload.isReadable());
                return items;
            } finally {
                payload.release();
            }
        }

        @Override
        public void close() {
            this.wrappers.close();
            this.via.close();
        }
    }

    private static final class TestProtocol extends BedrockProtocol {

        private TestProtocol() {
            InventoryPackets.register(this);
            TradePackets.register(this);
        }

        private void translate(final PacketWrapper packet) throws Exception {
            final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
            mapping.applyType(packet);
            mapping.handler().handle(packet);
        }
    }

}

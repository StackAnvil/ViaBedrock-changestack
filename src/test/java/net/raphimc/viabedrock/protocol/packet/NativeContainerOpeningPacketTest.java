/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import io.netty.buffer.Unpooled;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.raphimc.viabedrock.api.model.NativeContainerMessage;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.NativeContainerUiState;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NativeContainerOpeningPacketTest {

    private static Field menusField;
    private static Object previousMenus;

    @BeforeAll
    static void loadActualJavaMenuRegistry() throws Exception {
        final var menus = new ArrayList<String>();
        try (var reader = new InputStreamReader(NativeContainerOpeningPacketTest.class.getResourceAsStream(
                "/assets/viabedrock/data/java/via_mappings.json"), StandardCharsets.UTF_8)) {
            JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("menus").forEach(menu -> menus.add("minecraft:" + menu.getAsString()));
        }
        menusField = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("javaMenus");
        menusField.setAccessible(true);
        previousMenus = menusField.get(BedrockProtocol.MAPPINGS);
        menusField.set(BedrockProtocol.MAPPINGS, menus);
    }

    @AfterAll
    static void restoreRegistry() throws Exception {
        menusField.set(BedrockProtocol.MAPPINGS, previousMenus);
    }

    private static ResourcePackStorage packs() {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"uuid\":\"" + UUID.randomUUID()
                + "\",\"version\":[1,0,0],\"name\":\"test\"}}");
        content.putString("ui/chest_screen.json", """
                {"namespace":"chest","small_chest_screen":{"$screen_content":"chest.small_chest_panel"},
                 "large_chest_screen":{"$screen_content":"chest.large_chest_panel"},
                 "small_chest_panel":{"type":"panel","controls":[{"caption":{"type":"label","text":"$container_title"}}]},
                 "large_chest_panel@chest.small_chest_panel":{}}
                """);
        return new ResourcePackStorage(List.of(new ResourcePack(content)));
    }

    @Test
    void sendsActualOpenBeforeItsProgramAndKeepsIncreasingSequenceForReusedId() throws Exception {
        final var user = mock(UserConnection.class);
        final var channels = new ChannelStorage();
        channels.addChannels(List.of(NativeContainerMessage.CHANNEL));
        final Map<Class<?>, Object> storage = Map.of(ChannelStorage.class, channels, NativeContainerUiState.class,
                new NativeContainerUiState(), ResourcePackStorage.class, packs());
        when(user.get(any())).thenAnswer(call -> storage.get(call.getArgument(0)));
        final List<byte[]> sent = new ArrayList<>();
        try (var factory = mockStatic(PacketWrapper.class)) {
            factory.when(() -> PacketWrapper.create(ClientboundPackets26_3.CUSTOM_PAYLOAD, user)).thenAnswer(call -> outbound(
                    ClientboundPackets26_3.CUSTOM_PAYLOAD, user, sent));
            for (final String family : List.of("minecraft:generic_9x3", "minecraft:generic_9x6")) {
                final int menuType = BedrockProtocol.MAPPINGS.getJavaMenuId(family);
                final PacketWrapper open = outbound(ClientboundPackets26_3.OPEN_SCREEN, user, sent);
                open.write(Types.VAR_INT, 7);
                open.write(Types.VAR_INT, menuType);
                open.write(Types.TAG, new StringTag("Actual display title"));
                InventoryPackets.sendNativeContainerPresentation(open, menuType, "Raw authored title");
                assertTrue(open.isCancelled());
            }
        }
        assertEquals(4, sent.size());
        for (int index = 0; index < 2; index++) {
            final var open = Unpooled.wrappedBuffer(sent.get(index * 2));
            final var payload = Unpooled.wrappedBuffer(sent.get(index * 2 + 1));
            try {
                assertEquals(ClientboundPackets26_3.OPEN_SCREEN.getId(), Types.VAR_INT.readPrimitive(open));
                assertEquals(7, Types.VAR_INT.readPrimitive(open));
                assertEquals(BedrockProtocol.MAPPINGS.getJavaMenuId(index == 0 ? "minecraft:generic_9x3" : "minecraft:generic_9x6"),
                        Types.VAR_INT.readPrimitive(open));
                assertEquals("Actual display title", ((StringTag) Types.TAG.read(open)).getValue());
                assertFalse(open.isReadable());
                assertEquals(ClientboundPackets26_3.CUSTOM_PAYLOAD.getId(), Types.VAR_INT.readPrimitive(payload));
                assertEquals(NativeContainerMessage.CHANNEL, Types.STRING.read(payload));
                final var message = NativeContainerMessage.TYPE.read(payload);
                assertEquals(7, message.menuId());
                assertEquals(index + 1, message.sequence());
                assertEquals(index == 0 ? ContainerUi.Kind.CHEST_3_ROWS : ContainerUi.Kind.CHEST_6_ROWS, message.kind());
                assertEquals("Raw authored title", message.conditionTitle());
                assertNotNull(ContainerUi.fromProgram(JsonParser.parseString(message.program()).getAsJsonObject()));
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
        storage.put(ResourcePackStorage.class, packs());
        when(user.get(any())).thenAnswer(call -> storage.get(call.getArgument(0)));
        final var sent = new ArrayList<byte[]>();
        final var open = outbound(ClientboundPackets26_3.OPEN_SCREEN, user, sent);
        InventoryPackets.sendNativeContainerPresentation(open, BedrockProtocol.MAPPINGS.getJavaMenuId("minecraft:generic_9x3"), "Actual");
        channels.addChannels(List.of(NativeContainerMessage.CHANNEL));
        open.write(Types.VAR_INT, 7);
        InventoryPackets.sendNativeContainerPresentation(open, BedrockProtocol.MAPPINGS.getJavaMenuId("minecraft:furnace"), "Actual");
        assertFalse(open.isCancelled());
        assertTrue(sent.isEmpty());
    }

    @Test
    void unsupportedProgramsDoNotConsumePresentationSequence() {
        final var state = new NativeContainerUiState();
        assertNull(state.prepare(7, null, "Actual", packs().getContainerUi()));
        assertNull(state.prepare(7, ContainerUi.Kind.CHEST_3_ROWS, "Actual", new ContainerUi(new JsonUiProgram(List.of()))));
        final var first = state.prepare(7, ContainerUi.Kind.CHEST_3_ROWS, "Actual", packs().getContainerUi());
        final var second = state.prepare(7, ContainerUi.Kind.CHEST_3_ROWS, "Actual", packs().getContainerUi());
        assertNotNull(first);
        assertNotNull(second);
        assertEquals(1, first.sequence());
        assertEquals(2, second.sequence());
    }

    private static PacketWrapper outbound(final ClientboundPackets26_3 type, final UserConnection user, final List<byte[]> sent) throws Exception {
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

}

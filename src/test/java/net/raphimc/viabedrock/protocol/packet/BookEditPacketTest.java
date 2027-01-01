/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.packet;

import com.google.common.collect.HashBiMap;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import io.netty.buffer.Unpooled;
import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.raphimc.viabedrock.ConnectionFixtures;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.ClientSettingsStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BookEditPacketTest {

    @Test
    void savingKeepsTrailingPhotosWithFilteredNamesOnly() throws Exception {
        final CompoundTag page = new CompoundTag();
        page.putString("filteredPhotoname", "landmark");
        final CompoundTag tag = new CompoundTag();
        tag.put("pages", new ListTag<>(List.of(page)));
        final BedrockItem book = new BedrockItem(521, (short) 0, (byte) 1, tag);
        assertTrue(save(book, true).isEmpty());
        final ListTag<?> pages = (ListTag<?>) book.tag().get("pages");
        assertEquals("landmark", ((CompoundTag) pages.get(0)).getString("filteredPhotoname"));
    }

    @Test
    void trimmingTrailingTextKeepsPhotosInTheirOriginalPositions() throws Exception {
        final CompoundTag first = new CompoundTag();
        first.putString("text", "Original");
        final CompoundTag caption = new CompoundTag();
        caption.putString("text", "Cleared");
        caption.putString("photoname", "map");
        final CompoundTag photo = new CompoundTag();
        photo.putString("text", "");
        photo.putString("photoname", "landmark");
        final CompoundTag tag = new CompoundTag();
        final CompoundTag removed = new CompoundTag();
        removed.putString("text", "Remove me");
        tag.put("pages", new ListTag<>(List.of(first, caption, new CompoundTag(), photo, removed)));
        final BedrockItem book = new BedrockItem(521, (short) 0, (byte) 1, tag);
        assertEquals(List.of(new Edit(0, "Revised", ""), new Edit(1, "", "map"), new Edit(4, null, null)),
                save(book, false, "Revised"));
        final ListTag<?> pages = (ListTag<?>) book.tag().get("pages");
        assertEquals("landmark", ((CompoundTag) pages.get(3)).getString("photoname"));
        assertTrue(save(book, false, "Revised").isEmpty());
    }

    @Test
    void savingPreservesTrailingPagesHiddenByTheFilter() throws Exception {
        final CompoundTag page = new CompoundTag();
        page.putString("text", "Hidden");
        page.putString("filteredText", "");
        final CompoundTag tag = new CompoundTag();
        tag.put("pages", new ListTag<>(List.of(page)));
        final BedrockItem book = new BedrockItem(521, (short) 0, (byte) 1, tag);
        assertTrue(save(book, true).isEmpty());
        final ListTag<?> pages = (ListTag<?>) book.tag().get("pages");
        assertEquals("Hidden", ((CompoundTag) pages.get(0)).getString("text"));
    }

    @Test
    void clearingTheLastVisiblePageKeepsItsUnseenSuffix() throws Exception {
        final CompoundTag page = new CompoundTag();
        page.putString("text", "A".repeat(1023) + "🐈tail");
        final CompoundTag tag = new CompoundTag();
        tag.put("pages", new ListTag<>(List.of(page)));
        final BedrockItem book = new BedrockItem(521, (short) 0, (byte) 1, tag);

        assertEquals(List.of(new Edit(0, "🐈tail", "")), save(book, false));
        assertTrue(save(book, false, "🐈tail").isEmpty());
    }

    @Test
    void savingVisiblePagesKeepsHiddenTextAndBedrockPhotosAcrossEdits() throws Exception {
        final String prefix = "A".repeat(1023);
        final CompoundTag first = new CompoundTag();
        first.putString("text", prefix + "🐈tail");
        final CompoundTag second = new CompoundTag();
        second.putString("text", "Original");
        second.putString("photoname", "map");
        final CompoundTag tag = new CompoundTag();
        tag.put("pages", new ListTag<>(List.of(first, second)));
        final BedrockItem book = new BedrockItem(521, (short) 0, (byte) 1, tag);
        assertEquals(List.of(new Edit(1, "Revised", "map")), save(book, false, prefix, "Revised"));
        assertEquals(List.of(new Edit(0, "Start🐈tail", "")), save(book, false, "Start", "Revised"));
        final ListTag<?> pages = (ListTag<?>) book.tag().get("pages");
        assertEquals("Start🐈tail", ((CompoundTag) pages.get(0)).getString("text"));
        assertEquals("map", ((CompoundTag) pages.get(1)).getString("photoname"));
    }

    @Test
    void savingAnotherPageKeepsTranslatedTextAndReplacesOnlyAnEditedTranslation() throws Exception {
        final CompoundTag first = new CompoundTag();
        final String translated = """
                {"rawtext":[{"rawtext":[{"text":"Fresh "},{"translate":"item.apple.name"}]}]}
                """;
        first.putString("text", translated);
        final CompoundTag tag = new CompoundTag();
        tag.put("pages", new ListTag<>(List.of(first, new CompoundTag())));
        final BedrockItem book = new BedrockItem(521, (short) 0, (byte) 1, tag);

        assertEquals(List.of(new Edit(1, "Notes", "")), save(book, false, "Fresh Apple", "Notes"));
        final ListTag<?> pages = (ListTag<?>) book.tag().get("pages");
        assertEquals(translated, ((CompoundTag) pages.get(0)).getString("text"));
        assertEquals(List.of(new Edit(0, "Red apple", "")), save(book, false, "Red apple", "Notes"));
    }

    @Test
    void filteredEditsDoNotAppendTheUnfilteredSuffix() throws Exception {
        final CompoundTag page = new CompoundTag();
        page.putString("text", "hidden".repeat(220));
        page.putString("filteredText", "Visible");
        final CompoundTag tag = new CompoundTag();
        tag.put("pages", new ListTag<>(List.of(page)));
        final BedrockItem book = new BedrockItem(521, (short) 0, (byte) 1, tag);

        assertEquals(List.of(), save(book, true, "Visible"));
        assertEquals(List.of(new Edit(0, "Revised", "")), save(book, true, "Revised"));
        assertEquals(List.of(), save(book, true, "Revised"));
    }

    @Test
    void oversizedLaterPageDoesNotPartiallySaveAnEarlierEdit() throws Exception {
        final CompoundTag first = new CompoundTag();
        first.putString("text", "First");
        final CompoundTag second = new CompoundTag();
        second.putString("text", "Second");
        final CompoundTag tag = new CompoundTag();
        tag.put("pages", new ListTag<>(List.of(first, second)));
        final BedrockItem book = new BedrockItem(521, (short) 0, (byte) 1, tag);
        final String full = "猫".repeat(256);
        assertEquals(List.of(), save(book, false, true, "Changed", full + "a"));
        assertEquals(List.of(new Edit(0, "Changed", ""), new Edit(1, full, "")), save(book, false, "Changed", full));
    }

    private static List<Edit> save(final BedrockItem book, final boolean filtered, final String... pages) throws Exception {
        return save(book, filtered, false, pages);
    }

    private static List<Edit> save(final BedrockItem book, final boolean filtered, final boolean rejected, final String... pages) throws Exception {
        final UserConnection user = mock(UserConnection.class);
        final var stores = new HashMap<Class<?>, Object>();
        ConnectionFixtures.bindStorage(user, stores);
        final ResourcePackStorage packs = mock(ResourcePackStorage.class);
        when(packs.getTexts()).thenReturn(new LanguageTable(Map.of("item.apple.name", "Apple")));
        stores.put(ResourcePackStorage.class, packs);
        final var settings = mock(ClientSettingsStorage.class);
        when(settings.textFiltering()).thenReturn(filtered);
        stores.put(ClientSettingsStorage.class, settings);
        final InventoryTracker inventory = mock(InventoryTracker.class);
        final InventoryContainer container = mock(InventoryContainer.class);
        final ItemRewriter items = mock(ItemRewriter.class);
        final var identifiers = HashBiMap.<String, Integer>create();
        identifiers.put("minecraft:writable_book", 521);
        when(items.getItems()).thenReturn(identifiers);
        stores.put(ItemRewriter.class, items);
        stores.put(InventoryTracker.class, inventory);
        when(inventory.getInventoryContainer()).thenReturn(container);
        when(container.getSelectedHotbarSlot()).thenReturn((byte) 2);

        when(container.getItem(2)).thenReturn(book);

        final TestProtocol protocol = new TestProtocol();
        final List<Edit> sent = new ArrayList<>();
        try (var wrappers = mockStatic(PacketWrapper.class);
                var factory = mockStatic(PacketFactory.class)) {
            wrappers.when(() -> PacketWrapper.create(ServerboundBedrockPackets.BOOK_EDIT, user)).thenAnswer(call -> {
                final var edit = spy(new PacketWrapperImpl(ServerboundBedrockPackets.BOOK_EDIT, null, user));
                doAnswer(send -> {
                    assertEquals(2, edit.get(BedrockTypes.VAR_INT, 0));
                    if (edit.get(Types.UNSIGNED_BYTE, 0) == 2) {
                        sent.add(new Edit(edit.get(BedrockTypes.VAR_INT, 1), null, null));
                        return null;
                    }
                    assertEquals((short) 0, edit.get(Types.UNSIGNED_BYTE, 0));
                    sent.add(new Edit(edit.get(BedrockTypes.VAR_INT, 1),
                            edit.get(BedrockTypes.STRING, 0), edit.get(BedrockTypes.STRING, 1)));
                    return null;
                }).when(edit).sendToServer(BedrockProtocol.class);
                return edit;
            });

            protocol.save(user, pages);
            factory.verify(() -> PacketFactory.sendJavaContainerSetContent(user, container), times(rejected ? 1 : 0));
            factory.verify(() -> PacketFactory.sendJavaSystemChat(user, TextUtil.stringToNbt(
                    "Book not saved. Page 2 exceeds the Bedrock limit of 768 bytes.")), times(rejected ? 1 : 0));
        }
        return sent;
    }

    private record Edit(int page, String text, String photo) {
    }

    private static final class TestProtocol extends BedrockProtocol {

        private TestProtocol() {
            InventoryPackets.register(this);
        }

        private void save(final UserConnection user, final String... pages) throws Exception {
            final var input = Unpooled.buffer();
            try {
                Types.VAR_INT.writePrimitive(input, 2);
                Types.VAR_INT.writePrimitive(input, pages.length);
                for (String page : pages) {
                    Types.STRING.write(input, page);
                }
                input.writeBoolean(false);
                final var packet = new PacketWrapperImpl(ServerboundPackets26_3.EDIT_BOOK, input, user);
                final var mapping = this.serverboundMappings.mappedPacket(State.PLAY, packet.getId());
                mapping.applyType(packet);
                mapping.handler().handle(packet);
                assertTrue(packet.isCancelled());
            } finally {
                input.release();
            }
        }

    }

}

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
    void explicitMovesCarryPhotosEvenWhenTheCaptionsMatch() throws Exception {
        final CompoundTag first = new CompoundTag();
        first.putString("text", "same");
        first.putString("photoname", "lake");
        first.putString("filteredPhotoname", "safe");
        final CompoundTag second = new CompoundTag();
        second.putString("text", "same");
        second.putString("photoname", "mountain");
        final CompoundTag tag = new CompoundTag();
        tag.put("pages", new ListTag<>(List.of(first, second)));
        final BedrockItem book = new BedrockItem(521, (short) 0, (byte) 1, tag);

        assertEquals(List.of(new Swap(0, 1)), save(book, true, false, new byte[]{0}, "same", "same"));
        final ListTag<?> pages = (ListTag<?>) book.tag().get("pages");
        assertEquals(second, pages.get(0));
        assertEquals(first, pages.get(1));
        assertTrue(save(book, true, "same", "same").isEmpty());
    }

    @Test
    void movingNewPagesAppendsThemBeforeSwappingAndEditingCaptions() throws Exception {
        final CompoundTag first = new CompoundTag();
        first.putString("text", "one");
        final CompoundTag photo = new CompoundTag();
        photo.putString("photoname", "lake");
        final CompoundTag tag = new CompoundTag();
        tag.put("pages", new ListTag<>(List.of(first, photo)));
        final BedrockItem book = new BedrockItem(521, (short) 0, (byte) 1, tag);

        assertEquals(List.of(new Add(2, "", ""), new Swap(1, 2), new Edit(1, "new", "")),
                save(book, false, false, new byte[]{1}, "one", "new", ""));
        assertEquals(photo, ((ListTag<?>) book.tag().get("pages")).get(2));
    }

    @Test
    void invalidMoveOrOversizedCaptionCannotPartiallyReorderTheBook() throws Exception {
        final CompoundTag first = new CompoundTag();
        first.putString("text", "one");
        final CompoundTag second = new CompoundTag();
        second.putString("text", "two");
        final CompoundTag tag = new CompoundTag();
        tag.put("pages", new ListTag<>(List.of(first, second)));
        final BedrockItem book = new BedrockItem(521, (short) 0, (byte) 1, tag);
        final CompoundTag original = tag.copy();

        assertTrue(save(book, false, false, new byte[]{0, 100}, "two", "one").isEmpty());
        assertTrue(save(book, false, true, new byte[]{0}, "two", "界".repeat(257)).isEmpty());
        assertEquals(original, book.tag());
    }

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

    private static List<Action> save(final BedrockItem book, final boolean filtered, final String... pages) throws Exception {
        return save(book, filtered, false, pages);
    }

    private static List<Action> save(final BedrockItem book, final boolean filtered, final boolean rejected, final String... pages) throws Exception {
        return save(book, filtered, rejected, null, pages);
    }

    private static List<Action> save(final BedrockItem book, final boolean filtered, final boolean rejected, final byte[] moves,
                                   final String... pages) throws Exception {
        final UserConnection user = mock(UserConnection.class, RETURNS_DEEP_STUBS);
        when(user.getProtocolInfo().getClientState()).thenReturn(State.PLAY);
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
        final List<Action> sent = new ArrayList<>();
        try (var wrappers = mockStatic(PacketWrapper.class);
                var factory = mockStatic(PacketFactory.class)) {
            wrappers.when(() -> PacketWrapper.create(ServerboundBedrockPackets.BOOK_EDIT, user)).thenAnswer(call -> {
                final var edit = spy(new PacketWrapperImpl(ServerboundBedrockPackets.BOOK_EDIT, null, user));
                doAnswer(send -> {
                    assertEquals(2, edit.get(BedrockTypes.VAR_INT, 0));
                    if (edit.get(Types.UNSIGNED_BYTE, 0) == 3) {
                        sent.add(new Swap(edit.get(BedrockTypes.VAR_INT, 1), edit.get(BedrockTypes.VAR_INT, 2)));
                        return null;
                    }
                    if (edit.get(Types.UNSIGNED_BYTE, 0) == 2) {
                        sent.add(new Edit(edit.get(BedrockTypes.VAR_INT, 1), null, null));
                        return null;
                    }
                    if (edit.get(Types.UNSIGNED_BYTE, 0) == 1) {
                        sent.add(new Add(edit.get(BedrockTypes.VAR_INT, 1),
                                edit.get(BedrockTypes.STRING, 0), edit.get(BedrockTypes.STRING, 1)));
                        return null;
                    }
                    assertEquals((short) 0, edit.get(Types.UNSIGNED_BYTE, 0));
                    sent.add(new Edit(edit.get(BedrockTypes.VAR_INT, 1),
                            edit.get(BedrockTypes.STRING, 0), edit.get(BedrockTypes.STRING, 1)));
                    return null;
                }).when(edit).sendToServer(BedrockProtocol.class);
                return edit;
            });

            protocol.save(user, moves, pages);
            factory.verify(() -> PacketFactory.sendJavaContainerSetContent(user, container), times(rejected ? 1 : 0));
            factory.verify(() -> PacketFactory.sendJavaSystemChat(user, TextUtil.stringToNbt(
                    "Book not saved. Page 2 exceeds the Bedrock limit of 768 bytes.")), times(rejected ? 1 : 0));
        }
        return sent;
    }

    private interface Action {
    }

    private record Edit(int page, String text, String photo) implements Action {
    }

    private record Add(int page, String text, String photo) implements Action {
    }

    private record Swap(int left, int right) implements Action {
    }

    private static final class TestProtocol extends BedrockProtocol {

        private TestProtocol() {
            InventoryPackets.register(this);
        }

        private void save(final UserConnection user, final byte[] moves, final String... pages) throws Exception {
            final var input = Unpooled.buffer();
            try {
                if (moves != null) {
                    Types.STRING.write(input, InventoryPackets.BOOK_MOVES_CHANNEL);
                    Types.VAR_INT.writePrimitive(input, 2);
                    Types.VAR_INT.writePrimitive(input, moves.length);
                    input.writeBytes(moves);
                }
                Types.VAR_INT.writePrimitive(input, 2);
                Types.VAR_INT.writePrimitive(input, pages.length);
                for (String page : pages) {
                    Types.STRING.write(input, page);
                }
                input.writeBoolean(false);
                if (moves != null) {
                    final var payload = new PacketWrapperImpl(ServerboundPackets26_3.CUSTOM_PAYLOAD, input, user);
                    MultiStatePackets.CUSTOM_PAYLOAD_HANDLER.handle(payload);
                    assertTrue(payload.isCancelled());
                    return;
                }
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

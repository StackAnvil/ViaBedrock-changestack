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
package net.raphimc.viabedrock.protocol.rewriter.blockentity;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.platform.ViaBedrockConfig;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.packet.ClientPlayerPackets;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.ClientSettingsStorage;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SignBlockEntityRewriterTest {

    private static final int BLACK = 0xFF000000;
    private static final int BLUE = 0xFF003CFF;

    @Test
    void editorRequiresAnExistingSignAndPreservesTheRequestedFace() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        ClientPlayerPackets.register(protocol);
        final var capture = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.OPEN_SIGN),
                eq(ClientboundPackets26_4.OPEN_SIGN_EDITOR), capture.capture());
        final var user = mock(UserConnection.class);
        final var packs = mock(ResourcePackStorage.class);
        when(packs.getPresentation()).thenReturn(ViaBedrockConfig.Presentation.JAVA);
        when(user.get(ResourcePackStorage.class)).thenReturn(packs);
        final var chunks = mock(ChunkTracker.class);
        final var states = mock(BlockStateRewriter.class);
        when(user.get(ChunkTracker.class)).thenReturn(chunks);
        when(user.get(BlockStateRewriter.class)).thenReturn(states);
        final var position = new BlockPosition(-3, 70, 5);
        when(chunks.getBlockState(position)).thenReturn(12);
        when(states.tag(12)).thenReturn(CustomBlockTags.SIGN);
        final var handler = capture.getValue();
        assertTrue(open(handler, user, position, true).isCancelled());
        when(chunks.getBlockEntity(position)).thenReturn(new BedrockBlockEntity(position, new CompoundTag()));
        final var front = open(handler, user, position, true);
        assertFalse(front.isCancelled());
        assertEquals(position, front.get(Types.BLOCK_POSITION1_14, 0));
        assertEquals(1, front.get(Types.VAR_INT, 0));

        when(states.tag(12)).thenReturn(CustomBlockTags.HANGING_SIGN);
        final var back = open(handler, user, position, false);
        assertFalse(back.isCancelled());
        assertEquals(0, back.get(Types.VAR_INT, 0));

        when(states.tag(12)).thenReturn(null);
        assertTrue(open(handler, user, position, false).isCancelled());
    }

    private static PacketWrapperImpl open(final PacketHandler handler, final UserConnection user, final BlockPosition position, final boolean front) throws Exception {
        final var bytes = Unpooled.buffer();
        try {
            BedrockTypes.BLOCK_POSITION.write(bytes, position);
            Types.BOOLEAN.write(bytes, front);
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.OPEN_SIGN, bytes, user);
            handler.handle(packet);
            return packet;
        } finally {
            bytes.release();
        }
    }

    @Test
    void stockRowsWrapWordsWithoutChangingTheEditorSource() {
        final var front = new CompoundTag();
        front.putString("Text", "aaaaaaaa bbbbbbbb\nsecond\nthird\nfourth");
        final var sign = new CompoundTag();
        sign.put("FrontText", front);
        final var source = new BedrockBlockEntity(new BlockPosition(0, 0, 0), sign);
        final var rewriter = new SignBlockEntityRewriter();
        final var layout = new StockSignLayout(false, "en_us", point -> point == ' ' ? 4 : 6);
        final var rows = rewriter.translate(source, Function.identity(), layout).tag().getCompoundTag("front_text").getListTag("messages");
        assertEquals("aaaaaaaa ", text(rows.get(0)));
        assertEquals("bbbbbbbb", text(rows.get(1)));
        assertEquals("third", text(rows.get(3)));
        final var editor = rewriter.translate(source, Function.identity(), null).tag().getCompoundTag("front_text").getListTag("messages");
        assertEquals("aaaaaaaa bbbbbbbb", text(editor.get(0)));
        assertEquals("fourth", text(editor.get(3)));
    }

    @Test
    void hangingSignsHyphenateOnlyInsideWordsAndRespectLocaleAndFallbackFonts() {
        final var layout = new StockSignLayout(true, "en_us", point -> point > 65535 ? 0 : 6);
        assertEquals("§cabcdefghi-\njkl", layout.wrap("§cabcdefghijkl", true));
        assertEquals("abcdefghij\nkl", new StockSignLayout(true, "ja_JP", point -> 6).wrap("abcdefghijkl", true));
        assertEquals("木".repeat(10) + "\n木", layout.wrap("木".repeat(11), false));
        assertEquals("abcdefghijkl😀", layout.wrap("abcdefghijkl😀", true));
    }

    @Test
    void signFacesResolveRawMessagesAndKeepFilteredLinesSeparate() {
        final CompoundTag front = new CompoundTag();
        front.putString("Text", "{\"rawtext\":[{\"text\":\"Fresh \"},{\"text\":\"fruit\\nOne each\"}]}");
        front.putString("FilteredText", "{\"rawtext\":[{\"text\":\"Fruit\"}]}");
        final CompoundTag back = new CompoundTag();
        back.putString("Text", "{\"author\":\"literal\"}");
        back.putString("FilteredText", "");
        final CompoundTag sign = new CompoundTag();
        sign.put("FrontText", front);
        sign.put("BackText", back);

        final var source = new BedrockBlockEntity(new BlockPosition(0, 0, 0), sign);
        final var result = new SignBlockEntityRewriter().toJava(null, source).tag();
        final CompoundTag face = result.getCompoundTag("front_text");
        assertEquals("Fresh fruit", text(face.getListTag("messages").get(0)));
        assertEquals("One each", text(face.getListTag("messages").get(1)));
        assertEquals("Fruit", text(face.getListTag("filtered_messages").get(0)));
        assertEquals("", text(face.getListTag("filtered_messages").get(1)));
        final CompoundTag other = result.getCompoundTag("back_text");
        assertEquals("{\"author\":\"literal\"}", text(other.getListTag("messages").get(0)));
        assertFalse(other.contains("filtered_messages"));
    }

    @Test
    void closingTheEditorKeepsTheOriginalAndAnEditOnlyReplacesTheSelectedFace() {
        final var packs = mock(ResourcePackStorage.class);
        when(packs.getTexts()).thenReturn(new LanguageTable(Map.of("item.apple.name", "Apple")));
        final var settings = mock(ClientSettingsStorage.class);
        final var user = mock(UserConnection.class);
        when(user.get(ResourcePackStorage.class)).thenReturn(packs);
        when(user.get(ClientSettingsStorage.class)).thenReturn(settings);
        final String raw = "{\"rawtext\":[{\"translate\":\"item.apple.name\"},{\"text\":\"\\n§lFruit\\n3\\n4\\n5\"}]}";
        final CompoundTag back = new CompoundTag();
        back.putString("Text", raw);
        back.putString("FilteredText", "Food");
        final CompoundTag front = new CompoundTag();
        front.putString("Text", "Other side");
        front.putString("FilteredText", "Other");
        final CompoundTag sign = new CompoundTag();
        sign.put("FrontText", front);
        sign.put("BackText", back);
        final var source = new BedrockBlockEntity(new BlockPosition(0, 0, 0), sign);

        final var unchanged = SignBlockEntityRewriter.edit(user, source, false, List.of("Apple", "Fruit", "3", "4"));
        assertEquals(raw, unchanged.getCompoundTag("BackText").getString("Text"));
        when(settings.textFiltering()).thenReturn(true);
        final var filtered = SignBlockEntityRewriter.edit(user, source, false, List.of("Food", "", "", ""));
        assertEquals(raw, filtered.getCompoundTag("BackText").getString("Text"));
        assertEquals("Food", filtered.getCompoundTag("BackText").getString("FilteredText"));

        final var edited = SignBlockEntityRewriter.edit(user, source, false, List.of("Price", "", "2", ""));
        assertEquals("Price\n\n2", edited.getCompoundTag("BackText").getString("Text"));
        assertEquals("", edited.getCompoundTag("BackText").getString("FilteredText"));
        assertEquals("Other side", edited.getCompoundTag("FrontText").getString("Text"));
        assertEquals("Other", edited.getCompoundTag("FrontText").getString("FilteredText"));
        assertEquals(raw, source.tag().getCompoundTag("BackText").getString("Text"));

        front.putInt("SignTextColor", 0x30000000);
        final var hidden = SignBlockEntityRewriter.edit(user, source, true, List.of("", "", "", ""));
        assertEquals("Other side", hidden.getCompoundTag("FrontText").getString("Text"));
    }

    @Test
    void undyedSignsKeepFormattingColorsAcrossLines() {
        final ListTag<?> messages = frontMessages("§cRed line\nplain second\n§rnormal", BLACK);
        assertEquals(Set.of("#FF5555"), colors(messages.get(0)));
        // PersistFormatting carries the color to the next line until a reset, as on Bedrock.
        assertEquals(Set.of("#FF5555"), colors(messages.get(1)));
        assertEquals(Set.of("#000000"), colors(messages.get(2)));
    }

    @Test
    void dyedSignsReplaceFormattingColorsWithTheDyeColor() {
        final ListTag<?> messages = frontMessages("blue\n§eyellow code", BLUE);
        assertEquals(Set.of("#003CFF"), colors(messages.get(0)));
        assertEquals(Set.of("#003CFF"), colors(messages.get(1)));
    }

    @Test
    void signTextStopsAtTheClientsFiveHundredTwelveByteLimit() {
        // Each "§a" code is three UTF-8 bytes, so 170 codes leave room for "ab". A cut two-byte character is dropped.
        final ListTag<?> messages = frontMessages("§a".repeat(170) + "abc\nnext", BLACK);
        assertEquals("ab", text(messages.get(0)));
        assertEquals("", text(messages.get(1)));
        assertEquals("a", text(frontMessages("§a".repeat(170) + "aé", BLACK).get(0)));
    }

    @Test
    void unlitSignsDimColoredTextToHalf() {
        final ListTag<?> undyed = frontText("§cRed\n§rplain", BLACK, false).getListTag("messages");
        assertEquals(Set.of("#802B2B"), colors(undyed.get(0)));
        assertEquals(Set.of("#000000"), colors(undyed.get(1)));
        assertEquals(Set.of("#001E80"), colors(frontText("blue", BLUE, false).getListTag("messages").get(0)));
    }

    @Test
    void facesCarryTheBedrockFlagsThatJavaSignTextCannotExpress() {
        final CompoundTag bedrock = new CompoundTag();
        bedrock.putString("Text", "text");
        bedrock.putByte("IgnoreLighting", (byte) 1);
        bedrock.putByte("HideGlowOutline", (byte) 1);
        bedrock.putByte("PersistFormatting", (byte) 0);
        final CompoundTag fullBright = toJava(bedrock);
        assertFalse(fullBright.getBoolean("has_glowing_text"));
        assertTrue(fullBright.getBoolean(SignBlockEntityRewriter.FULL_BRIGHT_TAG));
        assertFalse(fullBright.getBoolean(SignBlockEntityRewriter.PERSIST_FORMATTING_TAG, true));

        final CompoundTag glowing = frontText("text", BLACK, true);
        assertTrue(glowing.getBoolean("has_glowing_text"));
        assertFalse(glowing.contains(SignBlockEntityRewriter.FULL_BRIGHT_TAG));
        assertFalse(glowing.contains(SignBlockEntityRewriter.PERSIST_FORMATTING_TAG));
    }

    /** Lit faces keep the full colors, so these messages show the color choice alone. */
    private static ListTag<?> frontMessages(final String text, final int color) {
        return frontText(text, color, true).getListTag("messages");
    }

    private static CompoundTag frontText(final String text, final int color, final boolean ignoreLighting) {
        final CompoundTag front = new CompoundTag();
        front.putString("Text", text);
        front.putInt("SignTextColor", color);
        front.putByte("IgnoreLighting", (byte) (ignoreLighting ? 1 : 0));
        front.putByte("PersistFormatting", (byte) 1);
        return toJava(front);
    }

    private static CompoundTag toJava(final CompoundTag front) {
        final CompoundTag sign = new CompoundTag();
        sign.putString("id", "Sign");
        sign.put("FrontText", front);
        final var java = new SignBlockEntityRewriter().toJava(null, new BedrockBlockEntity(new BlockPosition(0, 0, 0), sign));
        return java.tag().getCompoundTag("front_text");
    }

    private static String text(final Tag tag) {
        final StringBuilder text = new StringBuilder();
        collectText(tag, text);
        return text.toString();
    }

    private static void collectText(final Tag tag, final StringBuilder text) {
        if (tag instanceof CompoundTag compound) {
            text.append(compound.getString("text", ""));
            if (compound.get("extra") instanceof ListTag<?> extra) {
                extra.forEach(child -> collectText(child, text));
            }
        } else if (tag instanceof ListTag<?> list) {
            list.forEach(child -> collectText(child, text));
        } else if (tag instanceof StringTag string) {
            text.append(string.getValue());
        }
    }

    private static Set<String> colors(final Tag tag) {
        final Set<String> colors = new HashSet<>();
        collect(tag, colors);
        return colors;
    }

    private static void collect(final Tag tag, final Set<String> colors) {
        if (tag instanceof CompoundTag compound) {
            if (compound.get("color") instanceof StringTag color && !compound.getString("text", "").isEmpty()) {
                colors.add(color.getValue().toUpperCase().startsWith("#") ? color.getValue().toUpperCase() : color.getValue());
            }
            compound.values().forEach(child -> collect(child, colors));
        } else if (tag instanceof ListTag<?> list) {
            list.forEach(child -> collect(child, colors));
        }
    }

}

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.viaversion.nbt.tag.ByteArrayTag;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import java.util.List;
import org.junit.jupiter.api.Test;

class ActionFormTextResponseTest {

    private static CompoundTag values(final String... text) {
        final ListTag<StringTag> values = new ListTag<>(StringTag.class);
        for (final String value : text) {
            values.add(new StringTag(value));
        }
        final CompoundTag payload = new CompoundTag();
        payload.put("text_values", values);
        return payload;
    }

    @Test
    void presentedSearchTextBecomesTheNativeStringArrayResponse() {
        assertEquals("[\"red\"]", FormPackets.actionTextResponse(values("red"), List.of(100)));
        assertEquals("[\"\"]", FormPackets.actionTextResponse(values(""), List.of(100)));
    }

    /** Native 1.26.60 control: untouched search sends [null]; focus alone or a cleared field sends [""]. */
    @Test
    void untouchedFieldsAreNullWhileFocusedEmptyFieldsStayStrings() {
        final CompoundTag untouched = values("");
        untouched.put("text_set", new ByteArrayTag(new byte[] {0}));
        assertEquals("[null]", FormPackets.actionTextResponse(untouched, List.of(100)));
        final CompoundTag focused = values("");
        focused.put("text_set", new ByteArrayTag(new byte[] {1}));
        assertEquals("[\"\"]", FormPackets.actionTextResponse(focused, List.of(100)));
        final CompoundTag mixed = values("", "red");
        mixed.put("text_set", new ByteArrayTag(new byte[] {0, 1}));
        assertEquals("[null,\"red\"]", FormPackets.actionTextResponse(mixed, List.of(100, 100)));
    }

    @Test
    void unsetFlagsMustMatchEmptyPresentedValues() {
        final CompoundTag unsetText = values("red");
        unsetText.put("text_set", new ByteArrayTag(new byte[] {0}));
        assertNull(FormPackets.actionTextResponse(unsetText, List.of(100)));
        final CompoundTag shortFlags = values("", "");
        shortFlags.put("text_set", new ByteArrayTag(new byte[] {0}));
        assertNull(FormPackets.actionTextResponse(shortFlags, List.of(100, 100)));
        final CompoundTag unknownFlag = values("");
        unknownFlag.put("text_set", new ByteArrayTag(new byte[] {2}));
        assertNull(FormPackets.actionTextResponse(unknownFlag, List.of(100)));
    }

    @Test
    void textValuesOutsideThePresentedInputsAreRejected() {
        assertNull(FormPackets.actionTextResponse(values("red"), List.of()));
        assertNull(FormPackets.actionTextResponse(values("red", "blue"), List.of(100)));
        assertNull(FormPackets.actionTextResponse(values("toolong"), List.of(3)));
        final CompoundTag withButton = values("red");
        withButton.put("button_id", new IntTag(0));
        assertNull(FormPackets.actionTextResponse(withButton, List.of(100)));
    }

}

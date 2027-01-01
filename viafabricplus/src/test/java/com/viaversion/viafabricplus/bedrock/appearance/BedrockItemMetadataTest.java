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
package com.viaversion.viafabricplus.bedrock.appearance;

import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.item.component.CustomData;
import net.raphimc.viabedrock.protocol.model.ItemAnimationData;
import net.raphimc.viabedrock.protocol.rewriter.ItemDataRewriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BedrockItemMetadataTest {

    @AfterEach
    void clear() {
        BedrockItemMetadata.clear();
    }

    @Test
    void sharesOneDefensiveReadAcrossRepeatedSkinAndAttachableQueries() {
        final var data = spy(CustomData.of(tag()));
        final var expected = new ItemAnimationData(72, List.of("minecraft:is_spear"), 9,
                new ItemAnimationData.KineticWeapon(4, 11, 12, 13), true);
        final var metadata = BedrockItemMetadata.get(data);
        assertEquals("fixture:spear", metadata.identifier());
        assertEquals(expected, metadata.animation());
        for (int frame = 0; frame < 1024; frame++) {
            assertSame(metadata, BedrockItemMetadata.get(data));
            assertEquals("fixture:spear", BedrockItemMetadata.get(data).identifier());
        }
        verify(data, times(1)).copyTag();
        assertThrows(UnsupportedOperationException.class, () -> metadata.animation().tags().add("other"));
    }

    @Test
    void replacementComponentsInvalidateByIdentityAndSessionClearRetiresSnapshots() {
        final var original = CustomData.of(tag());
        final var equalCopy = CustomData.of(original.copyTag());
        assertEquals(original, equalCopy);
        final var data = spy(original);
        final var first = BedrockItemMetadata.get(data);
        final var equivalent = spy(equalCopy);
        final var second = BedrockItemMetadata.get(equivalent);
        assertNotSame(first, second);
        verify(equivalent, times(1)).copyTag();
        final var replacement = data.update(tag -> {
            tag.putString(ItemDataRewriter.BEDROCK_IDENTIFIER_TAG, "fixture:replacement");
            tag.putInt(ItemDataRewriter.BEDROCK_USE_DURATION_TAG, 34);
            tag.putBoolean(ItemDataRewriter.BEDROCK_AIR_USE_TAG, true);
        });
        assertEquals("fixture:replacement", BedrockItemMetadata.get(replacement).identifier());
        assertEquals(34, BedrockItemMetadata.get(replacement).animation().useDurationTicks());
        assertEquals(Boolean.TRUE, BedrockItemMetadata.get(replacement).retainsAirUse());
        assertEquals(Boolean.FALSE, first.retainsAirUse());
        assertSame(first, BedrockItemMetadata.get(data));
        assertEquals(72, first.animation().useDurationTicks());
        BedrockItemMetadata.clear();
        assertNotSame(first, BedrockItemMetadata.get(data));
    }

    @Test
    void missingAndInvalidNativeMetadataKeepJavaFallbacks() {
        assertNull(BedrockItemMetadata.get(null).identifier());
        assertNull(BedrockItemMetadata.get(null).retainsAirUse());
        assertFalse(BedrockItemMetadata.get(null).releaseOnStop());
        assertEquals(ItemAnimationData.EMPTY, BedrockItemMetadata.get(null).animation());
        final var malformed = new CompoundTag();
        malformed.putInt(ItemDataRewriter.BEDROCK_IDENTIFIER_TAG, 7);
        malformed.putInt(ItemDataRewriter.BEDROCK_USE_DURATION_TAG, -1);
        final var metadata = BedrockItemMetadata.get(CustomData.of(malformed));
        assertNull(metadata.identifier());
        assertEquals(ItemAnimationData.EMPTY, metadata.animation());
    }

    private static CompoundTag tag() {
        final var tag = new CompoundTag();
        tag.putString(ItemDataRewriter.BEDROCK_IDENTIFIER_TAG, "fixture:spear");
        tag.putInt(ItemDataRewriter.BEDROCK_USE_DURATION_TAG, 72);
        tag.putBoolean(ItemDataRewriter.BEDROCK_AIR_USE_TAG, false);
        final var animation = new CompoundTag();
        final var tags = new ListTag();
        tags.add(StringTag.valueOf("minecraft:is_spear"));
        tags.add(StringTag.valueOf("minecraft:is_spear"));
        animation.put("tags", tags);
        animation.putInt("swing_duration_ticks", 9);
        final var kinetic = new CompoundTag();
        kinetic.putInt("delay", 4);
        kinetic.putInt("damage_duration", 11);
        kinetic.putInt("knockback_duration", 12);
        kinetic.putInt("dismount_duration", 13);
        animation.put("kinetic_weapon", kinetic);
        animation.putBoolean("wearable_armor", true);
        tag.put(ItemDataRewriter.BEDROCK_ANIMATION_TAG, animation);
        // Native server items can carry much more data than the animation queries actually need.
        for (int index = 0; index < 256; index++) {
            final var payload = new CompoundTag();
            payload.putByteArray("payload", new byte[256]);
            tag.put("unrelated_" + index, payload);
        }
        return tag;
    }

}

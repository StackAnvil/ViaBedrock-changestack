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
package com.viaversion.viafabricplus.bedrock.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.properties.StructureMode;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;

import static com.viaversion.viafabricplus.bedrock.screen.NativeStructureEditorControls.ANIMATION_MODE;
import static com.viaversion.viafabricplus.bedrock.screen.NativeStructureEditorControls.ANIMATION_TIME;
import static com.viaversion.viafabricplus.bedrock.screen.NativeStructureEditorControls.KEEP_STRUCTURE_VOID;
import static com.viaversion.viafabricplus.bedrock.screen.NativeStructureEditorControls.REDSTONE_SAVE_MODE;
import static com.viaversion.viafabricplus.bedrock.screen.NativeStructureEditorControls.REMOVE_BLOCKS;
import static com.viaversion.viafabricplus.bedrock.screen.NativeStructureEditorControls.WATERLOG_BLOCKS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NativeStructureEditorControlsTest {

    @Test
    void eachModeShowsTheNativeEditorSettings() {
        assertEquals(EnumSet.of(REMOVE_BLOCKS, REDSTONE_SAVE_MODE), NativeStructureEditorControls.shownIn(StructureMode.SAVE));
        assertEquals(EnumSet.of(REMOVE_BLOCKS, WATERLOG_BLOCKS, KEEP_STRUCTURE_VOID, ANIMATION_MODE, ANIMATION_TIME), NativeStructureEditorControls.shownIn(StructureMode.LOAD));
        assertTrue(NativeStructureEditorControls.shownIn(StructureMode.CORNER).isEmpty());
        assertTrue(NativeStructureEditorControls.shownIn(StructureMode.DATA).isEmpty());
    }

    @Test
    void editingAnUnqualifiedNameDoesNotAddTheJavaNamespace() {
        final EditBox field = editBox();
        field.setValue("minecraft:tower");
        NativeStructureEditorControls.configureName(field, "tower");
        field.insertText("_east");
        assertEquals("tower_east", field.getValue());
        field.setValue("a".repeat(31));
        assertEquals("a".repeat(30), field.getValue());
        NativeStructureEditorControls.configureName(field, "Example".repeat(5));
        assertEquals("Example".repeat(5), field.getValue());
    }

    @Test
    void openingTheEditorRestoresTheWholeBedrockDataField() {
        final EditBox field = editBox();
        final String data = "界".repeat(256);
        field.setMaxLength(128);
        field.setValue(data);
        NativeStructureEditorControls.configureData(field, data);
        field.insertText("x");
        assertEquals(data, field.getValue());
    }

    @Test
    void openingTheEditorPreservesTheExactIntegrityRatio() {
        final EditBox field = editBox();
        field.setValue("0.3333");
        final float ratio = 33.333F / 100F;
        NativeStructureEditorControls.configureIntegrity(field, ratio);
        assertEquals(ratio, Float.parseFloat(field.getValue()));
    }

    @Test
    void pastedAnimationTimeKeepsTheLastTwoDecimalPlaces() {
        final Font font = mock(Font.class);
        when(font.plainSubstrByWidth(anyString(), anyInt())).thenAnswer(call -> call.getArgument(0));
        final EditBox time = NativeStructureEditorControls.animationTimeBox(font, 0, 0, 18);
        time.insertText("0.000000019");
        assertEquals("0.00000001", time.getValue());
        assertEquals(1E-8F, NativeStructureEditorControls.animationSeconds(time.getValue()));
    }

    @Test
    void animationTimeAcceptsOnlyNonNegativeSeconds() {
        assertEquals(2.5F, NativeStructureEditorControls.animationSeconds("2.5"));
        assertNull(NativeStructureEditorControls.animationSeconds("-1"));
        assertNull(NativeStructureEditorControls.animationSeconds("NaN"));
        assertNull(NativeStructureEditorControls.animationSeconds("abc"));
    }

    private static EditBox editBox() {
        final Font font = mock(Font.class);
        when(font.plainSubstrByWidth(anyString(), anyInt())).thenAnswer(call -> call.getArgument(0));
        when(font.plainSubstrByWidth(anyString(), anyInt(), anyBoolean())).thenAnswer(call -> call.getArgument(0));
        return new EditBox(font, 0, 0, 40, 18, Component.empty());
    }

}

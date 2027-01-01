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
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.StructureBlockType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class StructureBlockBlockEntityRewriterTest {

    @Test
    void showsNativeEditorFieldsInTheJavaStructureBlock() {
        final CompoundTag bedrock = new CompoundTag();
        bedrock.putString("id", "StructureBlock");
        bedrock.putInt("data", StructureBlockType.Export.getValue());
        bedrock.putString("structureName", "house");
        bedrock.putString("dataField", "chest");
        bedrock.putByte("mirror", (byte) 3);
        bedrock.putByte("rotation", (byte) 2);
        bedrock.putByte("removeBlocks", (byte) 1);
        bedrock.putByte("keepStructureVoid", (byte) 1);
        bedrock.putFloat("integrity", 40F);

        final CompoundTag java = new StructureBlockBlockEntityRewriter().toJava(null, new BedrockBlockEntity(new BlockPosition(1, 2, 3), bedrock)).tag();

        assertEquals("SAVE", java.getString("mode"));
        assertEquals("house", java.getString("name"));
        assertEquals("chest", java.getString("metadata"));
        assertEquals("NONE", java.getString("mirror"));
        assertEquals("CLOCKWISE_180", java.getString("rotation"));
        assertEquals(0.4F, java.getFloat("integrity"));
        assertEquals(1, java.getByte("keepStructureVoid"));
        assertFalse(java.contains("showair"));
    }

    @Test
    void mapsEveryBedrockStructureBlockTypeToJavaModes() {
        assertEquals("DATA", StructureBlockBlockEntityRewriter.JAVA_MODES[StructureBlockBlockEntityRewriter.javaMode(StructureBlockType.Data.getValue())]);
        assertEquals("SAVE", StructureBlockBlockEntityRewriter.JAVA_MODES[StructureBlockBlockEntityRewriter.javaMode(StructureBlockType.Save.getValue())]);
        assertEquals("LOAD", StructureBlockBlockEntityRewriter.JAVA_MODES[StructureBlockBlockEntityRewriter.javaMode(StructureBlockType.Load.getValue())]);
        assertEquals("CORNER", StructureBlockBlockEntityRewriter.JAVA_MODES[StructureBlockBlockEntityRewriter.javaMode(StructureBlockType.Corner.getValue())]);
        assertEquals("DATA", StructureBlockBlockEntityRewriter.JAVA_MODES[StructureBlockBlockEntityRewriter.javaMode(StructureBlockType.Invalid.getValue())]);
        for (int javaMode = 0; javaMode < StructureBlockBlockEntityRewriter.JAVA_MODES.length; javaMode++) {
            assertEquals(javaMode, StructureBlockBlockEntityRewriter.javaMode(StructureBlockBlockEntityRewriter.bedrockMode(javaMode)));
        }
    }

}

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
package net.raphimc.viabedrock.api.model.entity;

import com.viaversion.viaversion.api.minecraft.Vector3f;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import net.raphimc.viabedrock.api.model.entity.CustomEntity.DisplayState;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.pistonmaster.cubeconverter.data.bedrock.controller.BedrockRenderController;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CustomEntityDisplayTest {

    private static final List<String> FIELDS = List.of(EntityDataFields.ITEM_STACK, EntityDataFields.SCALE,
            EntityDataFields.TRANSLATION, EntityDataFields.BRIGHTNESS_OVERRIDE);

    @BeforeAll
    static void initializeStructuredDataKeys() throws Exception {
        Class.forName("com.viaversion.viaversion.api.minecraft.data.StructuredDataKey");
    }

    @Test
    void animatedAdditiveReflectionCannotCoverAnExistingDisplay() {
        final InMemoryContent pack = new InMemoryContent();
        pack.putString("manifest.json", """
                {"format_version":2,"header":{"name":"test","uuid":"00000000-0000-0000-0000-000000000001","version":[1,0,0]}}
                """);
        pack.putString("materials/entity.material", """
                {"materials":{"reflection:entity_emissive":{"+states":["Blending"],"blendSrc":"One","blendDst":"One"},
                              "glass:entity":{"states":["Blending"],"blendSrc":"SourceAlpha","blendDst":"OneMinusSrcAlpha"}}}
                """);
        final ResourcePackStorage packs = new ResourcePackStorage(List.of(new ResourcePack(pack)));
        final var motion = new BedrockRenderController.UvAnimation("q.rotation_to_camera(1)", "0", "1", "1");
        final var reflection = new CustomEntity.EvaluatedModel("reflection", "shell", List.of("environment"),
                Map.of("*", "reflection"), true, .5F, motion);
        assertTrue(reflection.visibleOnDisplay(packs, 0));
        assertFalse(reflection.visibleOnDisplay(packs, 1));
        final var glass = new CustomEntity.EvaluatedModel("glass", "shell", List.of("glass"),
                Map.of("*", "glass"), true, 1F, motion);
        assertTrue(glass.visibleOnDisplay(packs, 1));
    }

    @Test
    void textureAnimationRetainsPoseAndRestoresWorldLightWhenTheControllerChanges() {
        final var frame = new DisplayState("idle", 2F, true);
        final var item = new StructuredItem(1, 1, new StructuredDataContainer());
        final var initial = frame.changes(null, FIELDS::indexOf, () -> item);
        assertEquals(0xF000F0, (int) initial.getLast().value());
        final var lit = new DisplayState("walk", 2F, false);
        final var changes = lit.changes(frame, FIELDS::indexOf, () -> item);
        assertEquals(List.of(0, 3), changes.stream().map(EntityData::id).toList());
        assertSame(item, changes.getFirst().value());
        assertEquals(-1, (int) changes.getLast().value());
        assertTrue(lit.changes(lit, FIELDS::indexOf, () -> fail("Unexpected item rebuild")).isEmpty());
    }

    @Test
    void scaleUpdatesKeepTheFeetAnchoredWithoutResendingTheItem() {
        final var frame = new DisplayState("idle", 2F, false);
        final var larger = new DisplayState("idle", 3F, false);
        final var changes = larger.changes(frame, FIELDS::indexOf, () -> fail("Unexpected item rebuild"));
        assertEquals(List.of(1, 2), changes.stream().map(EntityData::id).toList());
        assertEquals(new Vector3f(3F, 3F, 3F), changes.getFirst().value());
        assertEquals(new Vector3f(0F, 1.5F, 0F), changes.getLast().value());
    }

}

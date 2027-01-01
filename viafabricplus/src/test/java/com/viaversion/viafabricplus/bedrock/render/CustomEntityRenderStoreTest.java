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
package com.viaversion.viafabricplus.bedrock.render;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import net.raphimc.viabedrock.api.model.entity.CustomEntity;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import net.raphimc.viabedrock.api.model.NativeCustomEntityMessage;
import java.util.List;

final class CustomEntityRenderStoreTest {

    @Test
    void retainsOrderedSamplerBindingsWhenOnlyTheSecondaryTextureChanges() {
        final UUID uuid = UUID.randomUUID();
        final var textures = new ArrayList<>(List.of("textures/body", "textures/mask"));
        final var first = new CustomEntity.EvaluatedModel("body", "geometry.body", textures, Map.of(), false, 1F, null);
        final var second = new CustomEntity.EvaluatedModel("body", "geometry.body", List.of("textures/body", "textures/other"),
                Map.of(), false, 1F, null);
        try {
            CustomEntityRenderStore.apply(new NativeCustomEntityMessage.Snapshot(uuid, "test:actor", 1F, List.of(first)));
            final var before = CustomEntityRenderStore.get(uuid);
            textures.clear();
            CustomEntityRenderStore.apply(new NativeCustomEntityMessage.Snapshot(uuid, "test:actor", 1F, List.of(second)));
            assertEquals(1, before.models().size());
            assertEquals(2, before.models().getFirst().textureValues().size());
            assertEquals(first, before.models().getFirst());
            assertEquals(second, CustomEntityRenderStore.get(uuid).models().getFirst());
            assertThrows(UnsupportedOperationException.class, () -> before.models().getFirst().textureValues().clear());
        } finally {
            CustomEntityRenderStore.clear();
        }
    }

    @Test
    void scaleUpdatesPublishIndependentImmutableSnapshots() {
        final UUID uuid = UUID.randomUUID();
        final var models = new ArrayList<CustomEntity.EvaluatedModel>();
        try {
            CustomEntityRenderStore.apply(new NativeCustomEntityMessage.Snapshot(uuid, "test:actor", 5F, models));
            final var before = CustomEntityRenderStore.get(uuid);
            models.add(null);
            assertEquals(0, before.models().size());

            CustomEntityRenderStore.apply(new NativeCustomEntityMessage.Snapshot(uuid, "test:actor", 1.7F, before.models()));
            assertEquals(5F, before.scale());
            assertEquals(1.7F, CustomEntityRenderStore.get(uuid).scale());
        } finally {
            CustomEntityRenderStore.clear();
        }
    }

    @Test
    void clearsSelectionsRemovesActorsAndSeparatesReusedIdentities() {
        final UUID first = UUID.randomUUID();
        final UUID second = UUID.randomUUID();
        final var model = new CustomEntity.EvaluatedModel("body", "geometry.body", List.of("textures/body"), Map.of(), false, 1F, null);
        try {
            CustomEntityRenderStore.apply(new NativeCustomEntityMessage.Snapshot(first, "test:actor", 2F, List.of(model)));
            CustomEntityRenderStore.apply(new NativeCustomEntityMessage.Snapshot(second, "test:actor", 3F, List.of(model)));
            CustomEntityRenderStore.apply(new NativeCustomEntityMessage.Snapshot(first, "test:actor", 0F, List.of()));
            assertTrue(CustomEntityRenderStore.get(first).models().isEmpty());
            assertEquals(0F, CustomEntityRenderStore.get(first).scale());
            CustomEntityRenderStore.apply(new NativeCustomEntityMessage.Remove(first));
            assertNull(CustomEntityRenderStore.get(first));
            assertEquals(3F, CustomEntityRenderStore.get(second).scale());
            CustomEntityRenderStore.apply(new NativeCustomEntityMessage.Snapshot(first, "test:replacement", -1F, List.of(model)));
            assertEquals(-1F, CustomEntityRenderStore.get(first).scale());
            CustomEntityRenderStore.clear();
            assertNull(CustomEntityRenderStore.get(first));
            assertNull(CustomEntityRenderStore.get(second));
        } finally {
            CustomEntityRenderStore.clear();
        }
    }

}

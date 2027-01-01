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

import com.google.gson.JsonParser;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiPlayerCamera;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class BedrockGuiHeadLookTest {

    @Test
    void inventoryPreviewHeadTurnsByNativeCursorAngle() {
        // Native 1.26.60.5 sets the actor and head yaw to 40 atan(dx / 40) and the body yaw to 20 atan(dx / 40).
        // Paired captures with the cursor 20, 40 and 80 units right of the preview match a head turned 18.5, 31.4
        // and 44.3 degrees, so the look query adds only the head's turn relative to the body.
        final var properties = JsonParser.parseString("{\"property_bag\":{\"#look_at_cursor\":true}}").getAsJsonObject();
        final var control = new NativeUiLayout.Rect(40, 40, 40, 60);
        for (final float offset : new float[] {20, 40, 80, -20}) {
            final var camera = NativeUiPlayerCamera.resolve(control, new NativeUiLayout.Rect(0, 0, 400, 300), 0,
                    properties, new NativeUiPlayerCamera.Cursor(60 + offset, 70),
                    new NativeUiPlayerCamera.Rotation(0, 0, 0, 0, 0, 0), false, false, false);
            final var state = new AvatarRenderState();
            final Map<String, Object> queries = new HashMap<>();
            try (var context = new BedrockGuiActorContext(UUID.randomUUID(), UUID.randomUUID())) {
                context.pose(camera.pitch(), camera.yaw(), camera.bodyYaw(), camera.headYaw(), camera.modelTransform());
                context.scoped(() -> {
                    BedrockGuiActorContext.extracted(state);
                    BedrockPlayerSkins.lookQueries(queries, state);
                    return null;
                });
            }
            final float angle = (float) Math.atan(-offset / 40F);
            assertEquals(angle * 20F, (float) queries.get("target_y_rotation"), 1e-4F);
            assertEquals(angle * 40F, state.bodyRot + (float) queries.get("target_y_rotation"), 1e-4F);
        }
    }

}

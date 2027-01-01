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

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.viaversion.viafabricplus.bedrock.render.BedrockGeometry;
import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerAnimationState;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

final class BedrockPlayerHeadwearTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void hidesOnlyTheHeadwearSurfaceAndRestoresItsVerticesAfterHelmetRemoval() throws Exception {
        // Bedrock 1.26.60.5: an owned Black Hat loses exactly four brim vertices with a helmet.
        final var geometry = BedrockGeometryModel.fromJson("""
                {"minecraft:geometry":[{"description":{"identifier":"geometry.headwear","texture_width":256,"texture_height":256},
                 "bones":[{"name":"head","pivot":[0,24,0],
                   "cubes":[{"origin":[-4,24,-4],"size":[8,8,8],"uv":[64,64]}]},
                  {"name":"helmet","parent":"head","pivot":[0,29.6,0],
                   "cubes":[{"origin":[-6,29.6,-6],"size":[12,0,12],"inflate":0.68,
                     "pivot":[0,29.6,0],"uv":{"up":{"uv":[13,13],"uv_size":[-12,-12]}}}]}]}]}
                """).getFirst();
        final var library = BedrockResourceLibrary.read(Map.of(
                "library/vanilla/entity/player.entity.json", """
                        {"minecraft:client_entity":{"description":{"identifier":"minecraft:player",
                         "scripts":{"pre_animation":["v.helmet_layer_visible = !query.has_head_gear;"]},
                         "render_controllers":["controller.render.player.third_person"]}}}
                        """.getBytes(StandardCharsets.UTF_8),
                "library/vanilla/render_controllers/player.json", """
                        {"render_controllers":{"controller.render.player.third_person":{
                         "part_visibility":[{"*":true},{"helmet":"v.helmet_layer_visible"}]}}}
                        """.getBytes(StandardCharsets.UTF_8)));
        final var playback = BedrockActorAnimation.read(library, BedrockClassicOptions.EMPTY).playback();
        final var actor = mock(LivingEntity.class);
        final var head = mock(ItemStack.class);
        when(actor.getItemBySlot(any(EquipmentSlot.class))).thenReturn(ItemStack.EMPTY);
        when(actor.getItemBySlot(EquipmentSlot.HEAD)).thenReturn(head);
        when(head.copy()).thenReturn(head);
        final var model = BedrockGeometry.playerModel(geometry, false);
        final var state = new State();
        final var frames = new ArrayList<List<List<Float>>>();
        for (final boolean empty : new boolean[]{true, false, true}) {
            when(head.isEmpty()).thenReturn(empty);
            playback.sample(frames.size(), new BedrockActorAnimation.Frame(
                    BedrockActorQueries.equipmentAndVehicle(actor), Map.of()));
            state.visibility = playback.visibility();
            model.setupAnim(state);
            final var emitted = new ArrayList<List<Float>>();
            final var consumer = mock(VertexConsumer.class);
            doAnswer(call -> {
                emitted.add(List.of(call.getArgument(0), call.getArgument(1), call.getArgument(2),
                        call.getArgument(4), call.getArgument(5)));
                return null;
            }).when(consumer).addVertex(anyFloat(), anyFloat(), anyFloat(), anyInt(), anyFloat(), anyFloat(),
                    anyInt(), anyInt(), anyFloat(), anyFloat(), anyFloat());
            model.root().render(new PoseStack(), consumer, 0, 0, -1);
            assertEquals(empty ? 28 : 24, emitted.size());
            frames.add(List.copyOf(emitted));
        }
        assertEquals(frames.getFirst(), frames.getLast());
        assertTrue(frames.getFirst().containsAll(frames.get(1)));
    }

    private static final class State extends AvatarRenderState implements BedrockPlayerAnimationState {
        private BedrockActorAnimation.Visibility visibility = BedrockActorAnimation.Visibility.UNSPECIFIED;
        private Map<String, BedrockBoneAnimation.Transform> pose = Map.of();

        @Override
        public BedrockActorAnimation.Visibility bedrockBodyVisibility() {
            return this.visibility;
        }

        @Override
        public void bedrockBodyVisibility(final BedrockActorAnimation.Visibility value) {
            this.visibility = value;
        }

        @Override
        public Map<String, BedrockBoneAnimation.Transform> bedrockAnimationPose() {
            return this.pose;
        }

        @Override
        public void bedrockAnimationPose(final Map<String, BedrockBoneAnimation.Transform> value) {
            this.pose = value;
        }
    }

}

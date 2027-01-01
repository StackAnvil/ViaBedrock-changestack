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

import com.mojang.blaze3d.vertex.PoseStack;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.minecraft.world.phys.Vec3;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertNull;
import org.joml.Vector3f;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

final class BedrockEntityRendererTest {

    @Test
    void transformedVisibilityBoxCanEnterRangeBeforeTheActorOrigin() {
        final var models = BedrockGeometryModel.fromJson("""
            {"minecraft:geometry":[{"description":{"identifier":"geometry.wide","visible_bounds_width":8,
              "visible_bounds_height":4,"visible_bounds_offset":[1,2,0]}},{"description":{"identifier":"geometry.unknown"}}]}
            """);
        final var bounds = BedrockEntityRenderer.Bounds.read(models.getFirst());
        final var box = bounds.world(new Vec3(102, 0, 0), 2F, new BedrockBoneAnimation.Vector(1, 0, 1), 90);
        assertEquals(94D, box.minX, 1e-5);
        assertEquals(94D * 94D, box.distanceToSqr(Vec3.ZERO), 1e-5);
        assertEquals(2D, box.getCenter().z, 1e-5);
        assertEquals(8D, box.maxY, 1e-5);
        assertNull(BedrockEntityRenderer.Bounds.read(models.getLast()));
    }

    @Test
    void appliesAnimatedOverlayToTheSelectedSecondaryLayerOnly() throws Exception {
        final var content = new InMemoryContent();
        content.putString("manifest.json", """
            {"format_version":2,"header":{"name":"overlay","uuid":"23cda812-032f-4999-9b78-c6129f12937c","version":[1,0,0]}}
            """);
        content.putString("entity/actor.json", """
            {"minecraft:client_entity":{"description":{"identifier":"test:actor",
             "geometry":{"default":"geometry.base","shine":"geometry.shine"},
             "scripts":{"pre_animation":["v.amount = q.life_time;"]},
             "render_controllers":["controller.render.base",{"controller.render.skip":"0"},"controller.render.shine"]}}}
            """);
        content.putString("render_controllers/actor.json", """
            {"render_controllers":{"controller.render.base":{"geometry":"Geometry.default"},
             "controller.render.skip":{"geometry":"Geometry.default"},
             "controller.render.shine":{"geometry":"Geometry.shine","overlay_color":{"r":1,"g":0.5,"b":0,"a":"v.amount"}}}}
            """);
        final var packs = new ResourcePackStorage(List.of(new ResourcePack(content)));
        final var playback = BedrockActorAnimation.serverEntity(packs, "test:actor").playback();
        final var layers = new ArrayList<BedrockActorAnimation.Layer>();
        playback.sample(0, new BedrockActorFrame(0, 0, 0, 0, 0).input(null));
        playback.visibility(layers);
        assertEquals(2, layers.size());
        assertEquals("geometry.shine", layers.getLast().geometry());
        final var shine = packs.getRenderControllers().get(layers.getLast().controller()).colors().get("overlay_color");
        assertEquals(OverlayTexture.NO_OVERLAY, BedrockEntityRenderer.overlay(shine, playback));
        playback.sample(.8F, new BedrockActorFrame(.8F, 0, 0, 0, 0).input(null));
        assertEquals(0xE60080FF, BedrockEntityRenderer.overlay(shine, playback));
        final var base = packs.getRenderControllers().get(layers.getFirst().controller());
        assertEquals(OverlayTexture.NO_OVERLAY, BedrockEntityRenderer.overlay(base.colors().get("overlay_color"), playback));
    }

    @Test
    void ignoresVanillaRenderStates() {
        final var context = new EntityRendererProvider.Context(
            null, null, null, null, null, null, null, null, null, null, null
        );
        final var renderer = new BedrockEntityRenderer(context);

        assertDoesNotThrow(() -> renderer.submit(new EntityRenderState(), null, null, null));
    }

    @Test
    void scalesGeometryAroundNativeActorOrigin() {
        for (float scale : new float[]{1F, 1.7F, 5F, 0F, -2F}) {
            final PoseStack poses = new PoseStack();
            poses.translate(12F, 34F, 56F);
            BedrockEntityRenderer.applyActorTransform(poses, 180F, scale);

            // BedrockGeometry places the native origin at Java model Y=24/16.
            final Vector3f origin = poses.last().pose().transformPosition(new Vector3f(0F, 1.5F, 0F));
            assertEquals(12F, origin.x, 0.00001F);
            assertEquals(34F, origin.y, 0.00001F);
            assertEquals(56F, origin.z, 0.00001F);

            final Vector3f vertex = poses.last().pose().transformPosition(new Vector3f(-1F, 0.5F, 1F));
            assertEquals(12F + scale, vertex.x, 0.00001F);
            assertEquals(34F + scale, vertex.y, 0.00001F);
            assertEquals(56F + scale, vertex.z, 0.00001F);
        }
    }

    @Test
    void multipliesAuthoredScriptScaleOntoTheEntityScale() {
        // Lifeboat's lobby sign is a one-block plane with scripts.scale 8; native draws it eight blocks tall.
        final PoseStack poses = new PoseStack();
        BedrockEntityRenderer.applyActorTransform(poses, 180F, 1.5F,
                new BedrockBoneAnimation.Vector(8F, 8F, 8F));
        final Vector3f origin = poses.last().pose().transformPosition(new Vector3f(0F, 1.5F, 0F));
        assertEquals(0F, origin.y, 0.00001F);
        // One block above the native origin in Java model space.
        final Vector3f top = poses.last().pose().transformPosition(new Vector3f(0F, 0.5F, 0F));
        assertEquals(12F, top.y, 0.00001F);
    }

}

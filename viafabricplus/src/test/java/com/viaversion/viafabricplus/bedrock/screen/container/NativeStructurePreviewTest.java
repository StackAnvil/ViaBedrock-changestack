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
package com.viaversion.viafabricplus.bedrock.screen.container;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiAnimationLifecycle;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix3x2fStack;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class NativeStructurePreviewTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void stageAxesFollowTheParentWidthAndKeepOnePixelStrokesAtJavaScaleTwo() {
        final var panel = NativeUiScene.parse("""
                {"format":1,"root":{"type":"panel","children":[{"type":"custom","renderer":"3d_structure_renderer"}]}}
                """, Set.of(NativeStructurePreview.RENDERER)).root();
        final var screen = new NativeUiLayout.Rect(0, 0, 640, 360);
        final var stage = new NativeUiLayout.Box(panel.children().getFirst(), new NativeUiLayout.Rect(15, 20, 66, 96),
                screen, null, null, 0, List.of());
        final var root = new NativeUiLayout.Box(panel, new NativeUiLayout.Rect(0, 0, 213, 140), screen, null, null, 0, List.of(stage));
        final var graphics = mock(GuiGraphicsExtractor.class);
        final var pose = new Matrix3x2fStack(4);
        when(graphics.pose()).thenReturn(pose);
        final List<Vector2f> endpoints = new ArrayList<>();
        doAnswer(_ -> {
            endpoints.add(pose.transformPosition(new Vector2f(1, .5F)));
            assertEquals(.5F, pose.transformDirection(new Vector2f(0, 1)).length(), .001F);
            return null;
        }).when(graphics).fill(eq(0), eq(0), eq(1), eq(1), anyInt());

        new NativeStructurePreview().drawAxes(graphics, root, stage, 1, 2);
        // The shifted Bedrock fixture projects green up, red slightly up and left, and blue to the right.
        assertEquals(3, endpoints.size());
        assertTrue(endpoints.get(0).equals(new Vector2f(75.89F, 20.54F), .02F));
        assertTrue(endpoints.get(1).equals(new Vector2f(75.48F, 24.31F), .02F));
        assertTrue(endpoints.get(2).equals(new Vector2f(80.52F, 25.04F), .02F));
        assertEquals(new Vector2f(), pose.transformPosition(new Vector2f()));
    }

    @Test
    void dragRotatesOnlyTheBoundPreviewUsingItsUnclippedSizeAndStopsOnRelease() {
        final String stage = """
                {"format":1,"root":{"type":"input_panel","name":"stage","gesture_tracking_button":"button.turn_structure",
                 "always_handle_controller_direction":true,"button_mappings":[{"from_button_id":"button.menu_select",
                 "to_button_id":"button.turn_structure","mapping_type":"pressed","button_up_right_of_first_refusal":true}],
                 "children":[{"type":"panel","children":[{"type":"custom","renderer":"3d_structure_renderer","gesture_source":"stage"}]},
                             {"type":"custom","renderer":"3d_structure_renderer"}]}}
                """;
        final var panel = NativeUiScene.parse(stage, Set.of(NativeStructurePreview.RENDERER)).root();
        final var node = panel.children().getFirst().children().getFirst();
        final var bounds = new NativeUiLayout.Rect(0, 0, 200, 100);
        final var clip = new NativeUiLayout.Rect(0, 0, 100, 100);
        final var preview = new NativeUiLayout.Box(node, bounds, clip, null, null, 0, List.of());
        final var root = new NativeUiLayout.Box(panel, bounds, clip, null, null, 0, List.of(preview));
        final var draws = List.of(new NativeUiPresentation.Draw(root, 1, 1, true), new NativeUiPresentation.Draw(preview, 1, 1, true));
        final var input = new NativeContainerInput(_ -> {
        });
        input.prepare(panel);
        input.layout(root, draws, 200, 100);
        input.initialize();
        input.pointer(25, 30, 1, 0, true);
        final var structures = new NativeStructurePreview();
        structures.prepare(panel);
        final var initial = structures.rotation(node);
        assertTrue(structures.press(0, input.button("button.menu_select", true, 1, 1, true), draws));
        structures.drag(0, 50, 40, draws);
        final var expected = new Quaternionf().rotationX((float) Math.PI)
                .rotateX((float) Math.toRadians(90)).rotateY((float) Math.toRadians(185));
        assertEquals(expected, structures.rotation(node));
        assertEquals(initial, structures.rotation(panel.children().getLast()));
        final var lifecycle = new NativeUiAnimationLifecycle(panel);
        final var refreshed = NativeUiScene.parse(stage, Set.of(NativeStructurePreview.RENDERER)).root();
        structures.prepare(refreshed, lifecycle.replaceRoot(refreshed, 1));
        final var target = refreshed.children().getFirst().children().getFirst();
        assertEquals(expected, structures.rotation(target));
        final var box = new NativeUiLayout.Box(target, bounds, clip, null, null, 0, List.of());
        final var updated = List.of(new NativeUiPresentation.Draw(box, 1, 1, true));
        structures.drag(0, -50, 0, updated);
        final var rotated = structures.rotation(target);
        assertNotEquals(expected, rotated);
        structures.release(0);
        structures.drag(0, -50, -40, updated);
        assertEquals(rotated, structures.rotation(target));

        final var next = NativeUiScene.parse(stage, Set.of(NativeStructurePreview.RENDERER)).root();
        next.set("collection_index", 1);
        structures.prepare(next, lifecycle.replaceRoot(next, 2));
        assertEquals(initial, structures.rotation(next.children().getFirst().children().getFirst()));
    }

    @Test
    void playerOnlyStageShowsThePlayerWithoutBlocksOrOtherActors() {
        final var region = NativeStructurePreview.Region.read(JsonParser.parseString("""
                {"#bottom_left_block":[0,0,0],"#top_right_block":[4,4,4],
                 "#include_players":true,"#include_entities":false,"#remove_blocks":true}
                """));
        final var client = mock(Minecraft.class);
        client.level = mock(ClientLevel.class);
        final var dispatcher = mock(EntityRenderDispatcher.class);
        when(client.getEntityRenderDispatcher()).thenReturn(dispatcher);
        final var player = mock(Player.class);
        final var mob = mock(Entity.class);
        when(client.level.getEntities((Entity) null, region.bounds())).thenReturn(List.of(mob, player));
        final var playerState = new EntityRenderState();
        when(dispatcher.extractEntity(player, .5F)).thenReturn(playerState);
        final var mobState = new EntityRenderState();
        when(dispatcher.extractEntity(mob, .5F)).thenReturn(mobState);

        final var previews = new NativeStructurePreview();
        final var camera = new CameraRenderState();
        final var pose = new PoseStack();
        final var collector = mock(SubmitNodeCollector.class);
        previews.extract(client, region, new Object(), 1, .5F).submit(dispatcher, camera, pose, collector);
        verify(dispatcher).submit(playerState, camera, -2, -2, -2, pose, collector);
        verify(dispatcher, never()).extractEntity(mob, .5F);
        verify(client.level, never()).getBlockState(any(BlockPos.class));

        clearInvocations(dispatcher);
        final var both = new NativeStructurePreview.Region(region.bounds(), region.volume(), false, true, true);
        previews.extract(client, both, new Object(), 1, .5F).submit(dispatcher, camera, pose, collector);
        final var order = inOrder(dispatcher);
        order.verify(dispatcher).submit(playerState, camera, -2, -2, -2, pose, collector);
        order.verify(dispatcher).submit(mobState, camera, -2, -2, -2, pose, collector);
        order.verifyNoMoreInteractions();
    }

    @Test
    void wideShopStageCentersActorsInTheAuthoredRegionAndExcludesPlayers() {
        final var client = mock(Minecraft.class);
        client.level = mock(ClientLevel.class);
        final var dispatcher = mock(EntityRenderDispatcher.class);
        when(client.getEntityRenderDispatcher()).thenReturn(dispatcher);
        final var entity = mock(Entity.class);
        final var player = mock(Player.class);
        final var bounds = new AABB(-12, 252, 24, -8, 256, 28);
        when(client.level.getEntities((Entity) null, bounds)).thenReturn(List.of(player, entity));
        final var actor = new EntityRenderState();
        actor.x = -9.5;
        actor.y = 253;
        actor.z = 26;
        when(dispatcher.extractEntity(entity, .5F)).thenReturn(actor);
        final var node = NativeUiScene.parse("""
                {"format":1,"root":{"type":"custom","renderer":"3d_structure_renderer","property_bag":{
                 "#bottom_left_block":[-12,252,24],"#top_right_block":[-8,256,28],
                 "#include_entities":true,"#include_players":false,"#remove_blocks":true}}}
                """, Set.of(NativeStructurePreview.RENDERER)).root();
        final var box = new NativeUiLayout.Box(node, new NativeUiLayout.Rect(-1555, 60, 3750, 200),
                new NativeUiLayout.Rect(0, 0, 640, 320), null, null, 0, List.of());
        final var graphics = mock(GuiGraphicsExtractor.class);
        when(graphics.guiWidth()).thenReturn(640);
        when(graphics.guiHeight()).thenReturn(320);
        new NativeStructurePreview().draw(client, graphics, box, .75F, .5F);
        final var frame = ArgumentCaptor.forClass(NativeStructurePreview.Frame.class);
        verify(graphics).entity(frame.capture(), floatThat(scale -> Math.abs(scale - 27.424137F) < .0001F), any(), any(), isNull(), eq(220), eq(60), eq(420), eq(260));
        verify(client.level, never()).getBlockState(any(BlockPos.class));
        verify(dispatcher, never()).extractEntity(eq(player), anyFloat());
        final var pose = new PoseStack();
        final var collector = mock(SubmitNodeCollector.class);
        final var camera = new CameraRenderState();
        frame.getValue().submit(dispatcher, camera, pose, collector);
        verify(dispatcher).submit(actor, camera, .5, -1, 0, pose, collector);

        // A shorter screen and a partial scroll clip must not shrink or recenter the stage.
        when(graphics.guiHeight()).thenReturn(120);
        final var clipped = new NativeUiLayout.Box(node, new NativeUiLayout.Rect(-1555, -40, 3750, 200),
                new NativeUiLayout.Rect(310, 0, 90, 120), null, null, 0, List.of());
        new NativeStructurePreview().draw(client, graphics, clipped, .75F, .5F);
        verify(graphics).entity(any(), floatThat(scale -> Math.abs(scale - 27.424137F) < .0001F),
                any(), any(), isNull(), eq(220), eq(0), eq(420), eq(120));
    }

    @Test
    void thumbnailsKeepSeparatePicturesAndTheNextFrameCanReuseThem() {
        final var client = mock(Minecraft.class);
        client.level = mock(ClientLevel.class);
        final var dispatcher = mock(EntityRenderDispatcher.class);
        when(client.getEntityRenderDispatcher()).thenReturn(dispatcher);
        final var entity = mock(Entity.class);
        when(client.level.getEntities((Entity) null, new AABB(0, 0, 0, 1, 1, 1))).thenReturn(List.of(entity));
        when(dispatcher.extractEntity(entity, 0)).thenReturn(new EntityRenderState());
        final var node = NativeUiScene.parse("""
                {"format":1,"root":{"type":"custom","renderer":"3d_structure_renderer","property_bag":{
                 "#bottom_left_block":[0,0,0],"#top_right_block":[1,1,1],"#include_entities":true,"#remove_blocks":true}}}
                """, Set.of(NativeStructurePreview.RENDERER)).root();
        final var graphics = mock(GuiGraphicsExtractor.class);
        when(graphics.guiWidth()).thenReturn(320);
        when(graphics.guiHeight()).thenReturn(320);
        final var screen = new NativeUiLayout.Rect(0, 0, 320, 320);
        final var stage = new NativeUiLayout.Box(node, screen, screen, null, null, 0, List.of());
        final var previews = new NativeStructurePreview();
        for (int i = 0; i < 6; i++) {
            final var bounds = new NativeUiLayout.Rect(i * 48, 0, 48, 48);
            previews.draw(client, graphics, new NativeUiLayout.Box(node, bounds, screen, null, null, 0, List.of()), 1, 0);
        }
        for (int i = 0; i < 4; i++) {
            previews.draw(client, graphics, stage, 1, 0);
        }
        previews.beginFrame();
        previews.draw(client, graphics, stage, 1, 0);
        final var frames = ArgumentCaptor.forClass(NativeStructurePreview.Frame.class);
        verify(graphics, times(10)).entity(frames.capture(), anyFloat(), any(), any(), isNull(), anyInt(), anyInt(), anyInt(), anyInt());
        final var pictures = frames.getAllValues().stream().map(frame -> frame.picture()).toList();
        assertEquals(9, pictures.subList(0, 9).stream().distinct().count());
        assertSame(pictures.getFirst(), pictures.getLast());
    }

    @Test
    void excludesTheUpperFaceAndNeverReadsAnUnloadedNeighbor() {
        final var client = mock(Minecraft.class);
        client.level = mock(ClientLevel.class);
        final var chunks = mock(ClientChunkCache.class);
        when(client.level.getChunkSource()).thenReturn(chunks);
        when(chunks.hasChunk(-1, 0)).thenReturn(true);
        when(client.level.isInsideBuildHeight(any(BlockPos.class))).thenReturn(true);
        when(client.level.getBlockState(any(BlockPos.class))).thenReturn(Blocks.STONE.defaultBlockState());
        final var region = NativeStructurePreview.Region.read(JsonParser.parseString("""
                {"#bottom_left_block":[1,253,5],"#top_right_block":[-2,252,4]}
                """));
        try (var _ = mockConstruction(BlockModelResolver.class);
             var models = mockConstruction(BlockModelRenderState.class)) {
            final var frame = new NativeStructurePreview().extract(client, region, new Object(), 1, 0);
            final var pose = new PoseStack();
            final var collector = mock(SubmitNodeCollector.class);
            final var positions = new ArrayList<Vector3f>();
            final var model = models.constructed().getFirst();
            doAnswer(_ -> {
                positions.add(pose.last().pose().getTranslation(new Vector3f()));
                return null;
            }).when(model).submit(eq(pose), eq(collector), anyInt(), anyInt(), anyInt());
            frame.submit(mock(EntityRenderDispatcher.class), new CameraRenderState(), pose, collector);
            assertEquals(List.of(new Vector3f(-1.5F, -.5F, -.5F), new Vector3f(-.5F, -.5F, -.5F)), positions);
            verify(client.level, times(2)).getBlockState(any(BlockPos.class));
            verify(chunks).hasChunk(0, 0);
            verify(chunks).hasChunk(-1, 0);
        }
    }

    @Test
    void largeRegionReadsOnlyTheLoadedSliceAcrossTheChunkBoundary() {
        final var client = mock(Minecraft.class);
        client.level = mock(ClientLevel.class);
        final var chunks = mock(ClientChunkCache.class);
        when(client.level.getChunkSource()).thenReturn(chunks);
        when(chunks.hasChunk(1, 0)).thenReturn(true);
        when(client.level.isInsideBuildHeight(any(BlockPos.class))).thenReturn(true);
        when(client.level.getBlockState(any(BlockPos.class))).thenReturn(Blocks.AIR.defaultBlockState());
        final var region = NativeStructurePreview.Region.read(JsonParser.parseString("""
                {"#bottom_left_block":[0,0,0],"#top_right_block":[17,16,16]}
                """));
        try (var _ = mockConstruction(BlockModelResolver.class)) {
            new NativeStructurePreview().extract(client, region, new Object(), 1, 0);
            verify(client.level, times(256)).getBlockState(argThat(pos -> pos.getX() == 16));
            verify(client.level, never()).getBlockState(argThat(pos -> pos.getX() < 16));
            verify(chunks).hasChunk(0, 0);
            verify(chunks).hasChunk(1, 0);
        }
    }

    @Test
    void skipsUnresolvedAndOversizedRegionsBeforeWorldAccess() {
        assertNull(NativeStructurePreview.Region.read(JsonParser.parseString("""
                {"#bottom_left_block":[-2,16,5],"#top_right_block":[4,16,7]}
                """)));
        assertNull(NativeStructurePreview.Region.read(JsonParser.parseString("""
                {"#bottom_left_block":"$stage_from","#top_right_block":[1,2,3]}
                """)));
        assertNull(NativeStructurePreview.Region.read(JsonParser.parseString("""
                {"#bottom_left_block":[-30000000,0,-30000000],"#top_right_block":[30000000,255,30000000]}
                """)));
    }

}

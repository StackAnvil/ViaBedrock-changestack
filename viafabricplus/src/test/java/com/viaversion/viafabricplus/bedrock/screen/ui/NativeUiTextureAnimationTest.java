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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import net.pistonmaster.stackanvil.jsonui.NativeUiImageRegions;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class NativeUiTextureAnimationTest {

    @Test
    void interpolatesTexturePixelsAndPreservesClippingAndAuthoredCrop() {
        final var uv = JsonParser.parseString("{\"anim_type\":\"uv\",\"from\":[2,4],\"to\":[18,-12],\"duration\":1,\"reset_event\":\"reset\"}").getAsJsonObject();
        final var node = node(uv);
        node.properties().add("uv_size", JsonParser.parseString("[16,8]"));
        node.properties().addProperty("clip_direction", "left");
        node.properties().addProperty("clip_ratio", .5F);
        final var authored = node.properties().deepCopy();
        final var animations = new NativeUiAnimations();
        animations.advance(node, 500_000_000);
        final var source = animations.source(node, 256, 128);
        assertEquals(new NativeUiImageRegions.Source(10, -4, 16, 8), source);
        final var regions = NativeUiImageRegions.regions(node, new NativeUiLayout.Rect(0, 0, 64, 32), source);
        assertEquals(List.of(new NativeUiImageRegions.Region(0, 0, 32, 32, 10, -4, 18, 4)), regions);
        assertEquals(authored, node.properties());
        animations.event(node, "reset", 500_000_000);
        assertEquals(new NativeUiImageRegions.Source(2, 4, 16, 8), animations.source(node, 256, 128));
    }

    @Test
    void advancesOneFlipbookFramePerUpdateAndRetainsItsClockAcrossRefreshes() {
        final var node = node(flipbook());
        node.properties().add("uv_size", JsonParser.parseString("[32,24]"));
        final var lifecycle = new NativeUiAnimationLifecycle(node);
        final var animations = lifecycle.animations();
        lifecycle.advance(750_000_000);
        final var first = animations.source(node, 256, 128);
        assertEquals(new NativeUiImageRegions.Source(64.00390625F, 0, 63.9921875F, 24), first);
        // Layout and extraction share a timestamp, so the same frame must not consume the backlog twice.
        animations.opacityAt(node, 750_000_000);
        assertEquals(first, animations.source(node, 256, 128));
        final var replacement = new NativeUiScene.Node(node.name(), node.type(), node.properties().deepCopy(), List.of(), node.action());
        lifecycle.replaceRoot(replacement, 750_000_000);
        assertEquals(first, animations.source(replacement, 256, 128));
        lifecycle.advance(751_000_000);
        assertEquals(new NativeUiImageRegions.Source(128.00390625F, 0, 63.9921875F, 24), animations.source(replacement, 256, 128));
        assertEquals(new NativeUiImageRegions.Source(64.00390625F, 0, 31.9921875F, 24), animations.source(replacement, 128, 64));
    }

    @Test
    void reversesAtLoopBoundariesAndRetainsDirectionWhenReset() {
        final var flipbook = flipbook();
        flipbook.addProperty("orientation", "vertical");
        flipbook.addProperty("reversible", true);
        flipbook.addProperty("reset_event", "reset");
        final var node = node(flipbook);
        node.properties().add("uv_size", JsonParser.parseString("[32,24]"));
        final var animations = new NativeUiAnimations();
        for (int i = 1; i <= 4; i++) {
            animations.advance(node, i * 250_000_000L);
        }
        assertEquals(new NativeUiImageRegions.Source(0, 96.00390625F, 32, 31.9921875F), animations.source(node, 256, 128));
        animations.event(node, "reset", 1_000_000_000);
        assertEquals(new NativeUiImageRegions.Source(0, 0, 32, 31.9921875F), animations.source(node, 256, 128));
        animations.advance(node, 1_250_000_000);
        assertEquals(new NativeUiImageRegions.Source(0, 64.00390625F, 32, 31.9921875F), animations.source(node, 256, 128));
    }

    @Test
    void holdsResettableTerminalFramesAndStartsSuccessorsOnlyAfterCompletion() {
        for (final boolean resettable : new boolean[] {true, false}) {
            final var flipbook = flipbook();
            flipbook.addProperty("looping", false);
            flipbook.addProperty("resettable", resettable);
            flipbook.addProperty("reset_event", "reset");
            flipbook.addProperty("next_index", 1);
            final var alpha = JsonParser.parseString("{\"anim_type\":\"alpha\",\"from\":1,\"to\":0,\"duration\":1}").getAsJsonObject();
            final var node = node(flipbook, alpha);
            final var roots = new JsonArray();
            roots.add(0);
            node.properties().getAsJsonObject("animation_program").add("roots", roots);
            final var animations = new NativeUiAnimations();
            for (int i = 1; i <= 5; i++) {
                animations.advance(node, i * 250_000_000L);
            }
            assertEquals(resettable ? 1 : .75F, animations.opacityAt(node, 1_250_000_000).current());
            assertEquals(192.00390625F, animations.source(node, 256, 128).u());
            if (resettable) {
                animations.event(node, "reset", 1_250_000_000);
                animations.advance(node, 1_500_000_000);
                assertEquals(64.00390625F, animations.source(node, 256, 128).u());
            }
        }
    }

    private static JsonObject flipbook() {
        return JsonParser.parseString("{\"anim_type\":\"flip_book\",\"fps\":4,\"frame_count\":4}").getAsJsonObject();
    }

    private static NativeUiScene.Node node(final JsonObject... definitions) {
        final var properties = new JsonObject();
        final var tracks = new JsonArray();
        for (final var definition : definitions) {
            tracks.add(definition.deepCopy());
        }
        AnimationPrograms.attach(properties, tracks, false);
        return new NativeUiScene.Node("", "image", properties, List.of(), Integer.MIN_VALUE);
    }

}

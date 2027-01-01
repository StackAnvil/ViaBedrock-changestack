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
package com.viaversion.viafabricplus.bedrock.render.hud;

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class BedrockScoreboardImagesTest {

    private static final Identifier FONT = Identifier.parse("viabedrock:scoreboard/" + "a".repeat(64));
    private static final Identifier TEXTURE = Identifier.parse("viabedrock:textures/scoreboard/" + "a".repeat(64) + ".png");

    @AfterEach
    void clear() {
        BedrockScoreboardImages.clear();
    }

    @Test
    void tiedScoresUseCaseSensitiveDisplayNamesInsteadOfRowIds() {
        final var high = new PlayerScoreEntry("row:4", Integer.MAX_VALUE, Component.literal("Top"), null);
        final var lower = new PlayerScoreEntry("row:1", 10, Component.literal("lime"), null);
        final var upper = new PlayerScoreEntry("row:2", 10, Component.literal("Zulu"), null);
        final var first = new PlayerScoreEntry("row:3", 10, Component.literal("Apple"), null);
        final var order = Comparator.comparingInt(PlayerScoreEntry::value).reversed().thenComparing(PlayerScoreEntry::owner);
        assertEquals(List.of(high, first, upper, lower), List.of(lower, upper, first, high).stream()
                .sorted(BedrockScoreboardRenderer.sidebarOrder(order)).toList());
    }

    @Test
    void plainSidebarFitsTheWidestNameAndScoreOnDifferentRowsAndKeepsAnEmptyTitleVisible() {
        assertEquals(new BedrockScoreboardRenderer.TextLayout(492, 129, 209),
            BedrockScoreboardRenderer.textLayout(640, 347, 29, 99, 36, 7));
        assertEquals(new BedrockScoreboardRenderer.TextLayout(468, 164, 174),
            BedrockScoreboardRenderer.textLayout(640, 347, 168, 0, 0, 0));
    }

    @Test
    void onlyAnAcceptedServerPackAndExactDedicatedTitleActivateImages() {
        final var listener = new BedrockScoreboardImages();
        final var local = resources(PackSource.DEFAULT, true);
        listener.apply(listener.prepare(local, null), local, null);
        assertNull(BedrockScoreboardImages.image(title()));
        final var accepted = resources(PackSource.SERVER, true);
        listener.apply(listener.prepare(accepted, null), accepted, null);
        assertNotNull(BedrockScoreboardImages.image(title()));
        assertNull(BedrockScoreboardImages.image(Component.literal("ordinary")));
        assertNull(BedrockScoreboardImages.image(title().append("extra")));
        assertNull(BedrockScoreboardImages.image(Component.literal("other").withStyle(style -> style.withFont(new FontDescription.Resource(FONT)))));
    }

    @Test
    void missingServerImageOrFontResourcesNeverActivateMetadata() {
        final var listener = new BedrockScoreboardImages();
        final var incomplete = resources(PackSource.SERVER, false);
        listener.apply(listener.prepare(incomplete, null), incomplete, null);
        assertNull(BedrockScoreboardImages.image(title()));
    }

    @Test
    void removedPackAndStaleReloadCompletionCannotReactivateImages() {
        final var listener = new BedrockScoreboardImages();
        final var accepted = resources(PackSource.SERVER, true);
        final var pending = listener.prepare(accepted, null);
        BedrockScoreboardImages.clear();
        listener.apply(pending, accepted, null);
        assertNull(BedrockScoreboardImages.image(title()));
        listener.apply(listener.prepare(accepted, null), accepted, null);
        assertNotNull(BedrockScoreboardImages.image(title()));
        final var older = listener.prepare(accepted, null);
        final var removed = resources();
        listener.apply(listener.prepare(removed, null), removed, null);
        listener.apply(older, accepted, null);
        assertNull(BedrockScoreboardImages.image(title()));
    }

    @Test
    void invalidProtocolDimensionsAndConflictingFontsAreRejected() {
        final JsonObject metadata = metadata();
        assertThrows(UnsupportedOperationException.class, () -> BedrockScoreboardImages.parse(metadata).clear());
        metadata.addProperty("bedrock_protocol", ProtocolConstants.BEDROCK_PROTOCOL_VERSION + .5);
        assertThrows(ArithmeticException.class, () -> BedrockScoreboardImages.parse(metadata));
        metadata.addProperty("bedrock_protocol", ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
        final JsonObject image = metadata.getAsJsonArray("images").get(0).getAsJsonObject();
        image.addProperty("height", 0);
        assertThrows(IllegalArgumentException.class, () -> BedrockScoreboardImages.parse(metadata));
        image.addProperty("height", 21);
        image.addProperty("source_width", 360);
        image.addProperty("source_height", 94);
        image.addProperty("keep_ratio", true);
        metadata.getAsJsonArray("images").add(image.deepCopy());
        assertThrows(IllegalArgumentException.class, () -> BedrockScoreboardImages.parse(metadata));
    }

    @Test
    void authoredHeaderAndRowsDoNotOverlapAtDifferentViewportSizes() {
        final var image = BedrockScoreboardImages.parse(metadata()).get(FONT);
        for (int width : new int[]{320, 640, 1280}) {
            for (int rows : new int[]{0, 1, 9, 15}) {
                final var layout = BedrockScoreboardRenderer.layout(width, 347, 100, rows, image);
                assertEquals(21, layout.rowTop() - layout.headerTop());
                assertTrue(Math.abs((layout.headerTop() + layout.bottom()) / 2 - 347 / 2) <= 1);
                assertEquals(rows * 10, layout.bottom() - layout.rowTop());
                assertEquals(layout.headerTop(), layout.imageY());
                assertEquals(layout.left() + 17, layout.imageX());
                assertTrue(layout.imageY() + image.height() <= layout.rowTop());
            }
        }
    }

    @Test
    void rectangularImagesFitInsideTheAuthoredHeaderUnlessRatioIsExplicitlyDisabled() {
        final var metadata = metadata();
        final var definition = metadata.getAsJsonArray("images").get(0).getAsJsonObject();
        for (final boolean keepRatio : new boolean[]{true, false}) {
            definition.addProperty("keep_ratio", keepRatio);
            final var image = BedrockScoreboardImages.parse(metadata).get(FONT);
            final var layout = BedrockScoreboardRenderer.layout(640, 347, 100, 8, image);
            final var bounds = BedrockScoreboardRenderer.imageBounds(layout, image);
            assertEquals(image.width(), bounds.right() - bounds.left(), .00001F);
            assertEquals(keepRatio ? 17.233333F : 21F, bounds.bottom() - bounds.top(), .00002F);
            assertEquals(layout.imageY() + (keepRatio ? 1.883333F : 0), bounds.top(), .00002F);
            assertTrue(bounds.top() >= layout.headerTop());
            assertTrue(bounds.bottom() <= layout.rowTop());
        }
        definition.addProperty("keep_ratio", "false");
        assertThrows(IllegalArgumentException.class, () -> BedrockScoreboardImages.parse(metadata));
    }

    @Test
    void positiveAndNegativeImageOffsetsRemainInsideTheHeaderBudget() {
        for (int y : new int[]{-20, -1, 0, 1, 20}) {
            final var image = new BedrockScoreboardImages.Image(FONT, TEXTURE, 66, 21, 4, y, 10, null, 360, 94, true);
            final var layout = BedrockScoreboardRenderer.layout(640, 347, 100, 8, image);
            assertTrue(layout.imageY() >= layout.headerTop());
            assertTrue(layout.imageY() + image.height() <= layout.rowTop());
        }
    }

    @Test
    void nineSlicePreservesBordersAndCoversTheAuthoredPanelExactlyOnce() {
        final var image = BedrockScoreboardImages.parse(panelMetadata()).get(FONT);
        final var layout = BedrockScoreboardRenderer.layout(640, 347, 110, 8, image);
        assertEquals(113, layout.backgroundRight() - layout.backgroundLeft());
        assertEquals(106, layout.backgroundBottom() - layout.backgroundTop());
        assertEquals(layout.left() + 2, layout.rowX());
        assertEquals(layout.headerTop() + 20, layout.rowTop());
        final var quads = BedrockScoreboardRenderer.slices(layout, image.background());
        assertEquals(9, quads.size());
        assertEquals(2, quads.getFirst().right() - quads.getFirst().left());
        assertEquals(2, quads.getFirst().sourceWidth());
        final int[][] coverage = new int[106][113];
        for (final var quad : quads) {
            assertTrue(quad.u() >= 0 && quad.v() >= 0);
            assertTrue(quad.u() + quad.sourceWidth() <= 6 && quad.v() + quad.sourceHeight() <= 6);
            for (int y = quad.top(); y < quad.bottom(); y++) {
                for (int x = quad.left(); x < quad.right(); x++) {
                    coverage[y - layout.backgroundTop()][x - layout.backgroundLeft()]++;
                }
            }
        }
        for (final var row : coverage) {
            for (final int covered : row) {
                assertEquals(1, covered);
            }
        }
    }

    @Test
    void malformedPanelMetadataNeverActivatesAnImage() {
        for (int invalid = 0; invalid < 3; invalid++) {
            final var metadata = panelMetadata();
            final var panel = metadata.getAsJsonArray("images").get(0).getAsJsonObject().getAsJsonObject("background");
            if (invalid == 0) {
                panel.addProperty("alpha", Double.NaN);
            }
            if (invalid == 1) {
                panel.addProperty("slice", 4);
            }
            if (invalid == 2) {
                panel.addProperty("texture", "viabedrock:textures/other.png");
            }
            assertThrows(IllegalArgumentException.class, () -> BedrockScoreboardImages.parse(metadata));
        }
    }

    private static JsonObject panelMetadata() {
        final var metadata = metadata();
        final var panel = new JsonObject();
        panel.addProperty("texture", TEXTURE.toString().replace(".png", "_background.png"));
        panel.addProperty("alpha", 0.5);
        panel.addProperty("base_width", 6);
        panel.addProperty("base_height", 6);
        panel.addProperty("slice", 2);
        panel.addProperty("padding_x", 3);
        panel.addProperty("padding_y", 5);
        panel.addProperty("row_offset_x", 2);
        panel.addProperty("row_offset_y", -1);
        metadata.getAsJsonArray("images").get(0).getAsJsonObject().add("background", panel);
        return metadata;
    }

    private static MutableComponent title() {
        return Component.literal(Character.toString(0xE000)).withStyle(style -> style.withFont(new FontDescription.Resource(FONT)));
    }

    private static JsonObject metadata() {
        final JsonObject metadata = new JsonObject();
        metadata.addProperty("format", 1);
        metadata.addProperty("bedrock_protocol", ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
        final JsonObject image = new JsonObject();
        image.addProperty("font", FONT.toString());
        image.addProperty("texture", TEXTURE.toString());
        image.addProperty("width", 66);
        image.addProperty("height", 21);
        image.addProperty("source_width", 360);
        image.addProperty("source_height", 94);
        image.addProperty("keep_ratio", true);
        image.addProperty("row_height", 10);
        image.addProperty("offset_x", 0);
        image.addProperty("offset_y", 0);
        final JsonArray images = new JsonArray();
        images.add(image);
        metadata.add("images", images);
        return metadata;
    }

    private static ResourceManager resources(final PackSource source, final boolean complete) {
        final PackLocationInfo location = new PackLocationInfo("fixture", Component.empty(), source, Optional.empty());
        final PackResources pack = (PackResources) Proxy.newProxyInstance(PackResources.class.getClassLoader(), new Class<?>[]{PackResources.class},
            (_, method, _) -> method.getName().equals("location") ? location : null);
        final Resource metadata = new Resource(pack, () -> new ByteArrayInputStream(metadata().toString().getBytes(StandardCharsets.UTF_8)));
        final ResourceManager resourceManager = (ResourceManager) Proxy.newProxyInstance(ResourceManager.class.getClassLoader(), new Class<?>[]{ResourceManager.class},
            (_, method, _) -> switch (method.getName()) {
                case "getResourceStack" -> List.of(metadata);
                case "getResource" -> complete ? Optional.of(metadata) : Optional.empty();
                default -> null;
            });
        return resourceManager;
    }

    private static ResourceManager resources() {
        return (ResourceManager) Proxy.newProxyInstance(ResourceManager.class.getClassLoader(), new Class<?>[]{ResourceManager.class},
            (_, method, _) -> method.getName().equals("getResourceStack") ? List.of() : null);
    }

}

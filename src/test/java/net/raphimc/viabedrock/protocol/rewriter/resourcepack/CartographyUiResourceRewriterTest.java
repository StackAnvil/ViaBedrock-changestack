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
package net.raphimc.viabedrock.protocol.rewriter.resourcepack;

import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

final class CartographyUiResourceRewriterTest {

    @Test
    void retainsHigherPackPixelsAndDoesNotExportUnrelatedAssets() {
        final var lower = pack(0xFF112233, 2);
        final var higher = pack(0xFF445566, 3);
        final var output = CartographyUiResourceRewriter.convert(new ResourcePackStorage(List.of(higher, lower)));
        final var image = output.getImage("assets/viabedrock/textures/cartography/cartography_table_copy.png").getImage();
        assertEquals(3, image.getWidth());
        assertEquals(0xFF445566, image.getRGB(0, 0));
        assertEquals(1, output.files("", ".png").size());
    }

    @Test
    void oversizedHigherImageDoesNotRevealLowerPack() {
        final var output = CartographyUiResourceRewriter.convert(new ResourcePackStorage(List.of(pack(-1, 1025), pack(-1, 2))));
        assertEquals(0, output.files("", ".png").size());
    }

    private static ResourcePack pack(final int color, final int width) {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"uuid\":\"" + UUID.randomUUID() + "\",\"version\":[1,0,0],\"name\":\"test\"}}");
        final var image = new BufferedImage(width, 2, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, color);
        content.putPngImage("textures/ui/cartography_table_copy.png", image);
        content.putPngImage("textures/ui/unrelated.png", image);
        return new ResourcePack(content);
    }

}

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
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.rewriter.ResourcePackRewriter;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class CartographyUiResourceRewriter implements ResourcePackRewriter.Rewriter {

    public static final List<String> IMAGES = List.of("cartography_table_empty", "cartography_table_copy",
            "cartography_table_map", "cartography_table_zoom", "cartography_table_glass", "anvil-plus", "arrow");

    @Override
    public void submitTasks(final ResourcePackStorage storage, final Consumer<Supplier<Content>> submitter) {
        submitter.accept(() -> convert(storage));
    }

    public static Content convert(final ResourcePackStorage storage) {
        final Content output = new InMemoryContent();
        for (final String name : IMAGES) {
            for (final ResourcePack pack : storage.getPackStackTopToBottom()) {
                final var source = pack.content().getShortnameImage("textures/ui/" + name);
                if (source == null) {
                    continue;
                }
                final var image = source.getImage();
                if (image != null && image.getWidth() <= 1024 && image.getHeight() <= 1024) {
                    output.putPngImage("assets/viabedrock/textures/cartography/" + name + ".png", image);
                }
                break;
            }
        }
        return output;
    }

}

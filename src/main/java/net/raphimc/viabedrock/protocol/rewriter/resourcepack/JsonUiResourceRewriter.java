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

import java.util.function.Consumer;
import java.util.function.Supplier;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.rewriter.ResourcePackRewriter;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

/**
 * Java font definitions and stock HUD and inventory sprites. Native scenes resolve their images from the accepted Bedrock
 * packs nested in the same Java pack through {@link net.raphimc.viabedrock.api.resourcepack.ui.UiTextureSources}.
 */
public final class JsonUiResourceRewriter implements ResourcePackRewriter.Rewriter {

    @Override
    public void submitTasks(final ResourcePackStorage storage, final Consumer<Supplier<Content>> submitter) {
        submitter.accept(() -> convert(storage));
    }

    public static Content convert(final ResourcePackStorage storage) {
        final Content result = new InMemoryContent();
        storage.getJsonUiProgram().fontResources().forEach(result::put);
        if (storage.getPresentation().usesStockBedrock()) {
            StockHudSprites.write(storage.getJsonUiProgram(), result);
            StockInventorySprites.write(storage.getJsonUiProgram(), result);
        }
        return result;
    }

}

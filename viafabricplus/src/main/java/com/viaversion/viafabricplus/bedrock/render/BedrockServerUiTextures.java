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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.api.resourcepack.ui.UiTextureSources;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Serves native UI images from the accepted Bedrock packs nested in the server's Java pack.
 * The backend names each image with a UI texture identifier but does not copy it into the Java pack. This lookup
 * converts the image from the same bundled UI layer and accepted layers that built the backend's UI program, and
 * attributes it to the server pack that indexes those layers. A pack that supplies the identifier directly still wins.
 * One instance belongs to one resource manager generation and is discarded with it on reload.
 */
public final class BedrockServerUiTextures {

    private static final Logger LOGGER = LogManager.getLogger("Bedrock UI textures");
    private static Prepared prepared;
    private boolean loaded;
    private PackResources pack;
    private UiTextureSources textures;

    /** Returns the found resource unchanged; only an absent server UI image can resolve from accepted sources. */
    public synchronized Optional<Resource> lookup(final Identifier id, final Optional<Resource> found, final ResourceManager resources) {
        if (found.isPresent() || !id.getNamespace().equals("viabedrock") || !id.getPath().startsWith("textures/server_ui/")) {
            return found;
        }
        if (!this.loaded) {
            this.loaded = true;
            try {
                final var source = BedrockAcceptedResources.source(resources);
                final var archive = source == null ? Optional.<NativeActorLibrary.Archive>empty() : BedrockAcceptedResources.archive(source);
                if (archive.isPresent()) {
                    this.pack = source.pack();
                    final UiTextureSources ready = prepared(source.pack());
                    this.textures = ready != null ? ready : sources(archive.get());
                }
            } catch (final IOException | RuntimeException invalid) {
                LOGGER.debug("Ignoring unreadable accepted UI sources", invalid);
            }
        }
        if (this.textures == null) {
            return found;
        }
        final byte[] bytes = this.textures.resolve(id.getPath());
        return bytes == null ? found : Optional.of(new Resource(this.pack, () -> new ByteArrayInputStream(bytes)));
    }

    /**
     * Indexes the accepted UI images of a reload's server pack on the reload worker. Hashing every image name took
     * about 19 ms on the client thread in the frame that showed the first form after a join.
     */
    public static void prepare(final PackResources pack, final NativeActorLibrary.Archive archive) {
        final UiTextureSources textures;
        try {
            textures = sources(archive);
        } catch (final RuntimeException invalid) {
            // The first lookup retries and reports it; the UI program does not depend on this index.
            LOGGER.debug("Could not prepare accepted UI sources", invalid);
            return;
        }
        synchronized (BedrockServerUiTextures.class) {
            prepared = new Prepared(pack, textures);
        }
    }

    private static synchronized UiTextureSources prepared(final PackResources pack) {
        return prepared != null && prepared.pack == pack ? prepared.textures : null;
    }

    private static UiTextureSources sources(final NativeActorLibrary.Archive archive) {
        return UiTextureSources.of(archive.layers().stream().map(NativeActorLibrary.Layer::resources).toList());
    }

    private record Prepared(PackResources pack, UiTextureSources textures) {
    }

}

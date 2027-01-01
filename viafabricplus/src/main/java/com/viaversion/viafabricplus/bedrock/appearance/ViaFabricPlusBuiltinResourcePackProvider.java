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

import com.viaversion.viaversion.api.connection.UserConnection;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;
import net.pistonmaster.stackanvil.packconversion.ResourcePackExecutor;
import net.raphimc.viabedrock.protocol.provider.BuiltinResourcePackProvider;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

/** Supplies bundled native visual and actor resources on ViaBedrock's resource-pack worker. */
public final class ViaFabricPlusBuiltinResourcePackProvider extends BuiltinResourcePackProvider implements AutoCloseable {

    private final LibraryLoader library;
    private final ResourcePackExecutor preparation = new ResourcePackExecutor(1, 1, "Bedrock Builtin Asset Preparation");
    private CompletableFuture<BedrockResourceLibrary> prepared;

    public ViaFabricPlusBuiltinResourcePackProvider() {
        this(() -> BedrockBuiltinAssets.load().library());
    }

    ViaFabricPlusBuiltinResourcePackProvider(final LibraryLoader library) {
        this.library = library;
    }

    /** Starts the same validated load that joining awaits, without blocking client startup. */
    public void prepare() {
        this.preparedLibrary();
    }

    private synchronized CompletableFuture<BedrockResourceLibrary> preparedLibrary() {
        if (this.prepared == null) {
            this.prepared = this.preparation.submit(() -> {
                try {
                    return this.library.load();
                } catch (final IOException error) {
                    throw new CompletionException(error);
                }
            });
        }
        return this.prepared;
    }

    @Override
    public List<ResourcePack> load(final UserConnection user, final BaseGameVersion version) throws IOException {
        try {
            return this.preparedLibrary().get().forVersion(version).resourcePacks();
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while preparing bundled Bedrock assets", interrupted);
        } catch (final ExecutionException failed) {
            Throwable cause = failed.getCause();
            while (cause instanceof CompletionException && cause.getCause() != null) {
                cause = cause.getCause();
            }
            if (cause instanceof IOException error) {
                throw error;
            }
            throw new IOException("Failed to prepare bundled Bedrock assets", cause);
        }
    }

    @Override
    public void close() {
        this.preparation.stop();
    }

    @FunctionalInterface
    interface LibraryLoader {
        BedrockResourceLibrary load() throws IOException;
    }

}

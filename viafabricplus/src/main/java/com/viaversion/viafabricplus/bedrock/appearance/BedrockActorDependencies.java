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

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

/** One shared native dependency selection and parsed model library per accepted resource generation. */
final class BedrockActorDependencies {

    private static ResourcePackStorage source;
    private static CompletableFuture<Resolved> dependencies;

    private BedrockActorDependencies() {
    }

    static synchronized CompletableFuture<Resolved> get(final ResourcePackStorage accepted) {
        if (source != accepted) {
            clear();
            source = accepted;
            dependencies = CompletableFuture.supplyAsync(() -> {
                try {
                    return resolve(BedrockBuiltinAssets.load().library(), accepted);
                } catch (final IOException invalid) {
                    throw new CompletionException(invalid);
                }
            });
        }
        return dependencies;
    }

    static Resolved resolve(final BedrockResourceLibrary builtin, final ResourcePackStorage accepted) throws IOException {
        // Direct connections already include the very same bundled visual packs. Reuse them below
        // core metadata instead of selecting and parsing every licensed model a second time.
        final var selected = builtin.forVersion(accepted.getBaseGameVersion());
        final var builtinPacks = selected.resourcePacks();
        // A proxy connection receives copies of ViaBedrock's bundled vanilla packs, so identity does not match them.
        // Only server packs layer above the selected vanilla stack: a copied low pack such as vanilla_trial
        // (min_engine_version 1.2.6) would otherwise become the top pack and select legacy client entities.
        final var acceptedPacks = accepted.getPackStackBottomToTop().stream()
                .filter(pack -> !builtinPacks.contains(pack) && accepted.isServerPack(pack)).toList();
        return merge(selected, NativeActorLibrary.resources(acceptedPacks, accepted::isServerPack));
    }

    static Resolved merge(final BedrockResourceLibrary builtin, final List<NativeActorLibrary.Layer> accepted) throws IOException {
        final var layers = new ArrayList<>(builtin.actorLayers());
        layers.addAll(accepted);
        final var library = BedrockResourceLibrary.withServerPacks(builtin,
                accepted.stream().map(NativeActorLibrary.Layer::resources).toList());
        return new Resolved(library, List.copyOf(layers));
    }

    static synchronized void clear() {
        if (dependencies != null) {
            dependencies.cancel(false);
        }
        source = null;
        dependencies = null;
    }

    record Resolved(BedrockResourceLibrary library, List<NativeActorLibrary.Layer> layers) {
    }

}

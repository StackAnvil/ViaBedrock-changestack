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
package net.raphimc.viabedrock.protocol.packet;

import net.pistonmaster.stackanvil.packs.ResourcePackPreparation;

import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.protocol.storage.ResourcePackDownloadTracker;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Verifies completed downloads in workers and publishes only the receiving session's current entry. */
final class ResourcePackDownloadCompletion {

    private ResourcePackDownloadCompletion() {
    }

    static void finish(final Function<Supplier<ResourcePack>, CompletableFuture<ResourcePack>> workers, final Executor eventLoop,
                       final BooleanSupplier sessionCurrent, final ResourcePackDownloadTracker tracker, final String key,
                       final ResourcePackDownloadTracker.Download download, final Consumer<ResourcePack> loaded, final Consumer<Throwable> failed) {
        ResourcePackPreparation.prepare(workers, eventLoop, () -> sessionCurrent.getAsBoolean() && tracker.get(key) == download,
                download::verifyAndParse, (pack, error) -> {
                    if (error != null) {
                        failed.accept(error);
                        return;
                    }
                    tracker.remove(key);
                    loaded.accept(pack);
                }, failed);
    }

}

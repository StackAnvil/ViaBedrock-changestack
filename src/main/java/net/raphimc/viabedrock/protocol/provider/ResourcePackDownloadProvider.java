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
package net.raphimc.viabedrock.protocol.provider;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.platform.providers.Provider;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.pistonmaster.cubeconverter.resource.PackManifest;

/**
 * Chooses which server resource packs to download before ViaBedrock requests them. The Bedrock client asks the
 * player at this point. The default downloads every pack, so platforms without a prompt keep their behavior.
 */
public class ResourcePackDownloadProvider implements Provider {

    /** Called on the connection's event loop only when at least one offered pack is neither built in nor cached. */
    public CompletableFuture<Choice> choose(final UserConnection user, final Offer offer) {
        return CompletableFuture.completedFuture(Choice.DOWNLOAD_ALL);
    }

    public enum Choice {
        DOWNLOAD_ALL,
        /** Downloads only the packs that the server or its add-ons require. */
        DOWNLOAD_REQUIRED,
        /** Joins without downloading. Only valid when nothing is required. */
        DOWNLOAD_NONE,
        /** Leaves the server without downloading. The platform shows its own disconnect. */
        LEAVE
    }

    /**
     * The packs that would be downloaded.
     *
     * @param serverRequired the server requires every pack, so only {@link Choice#DOWNLOAD_ALL} or {@link Choice#LEAVE} can join
     */
    public record Offer(boolean serverRequired, List<Pack> packs) {

        public Offer {
            packs = List.copyOf(packs);
        }

        public boolean hasRequired() {
            return this.serverRequired || this.packs.stream().anyMatch(Pack::required);
        }

        public boolean hasOptional() {
            return !this.serverRequired && this.packs.stream().anyMatch(pack -> !pack.required());
        }

        public long size() {
            return this.packs.stream().mapToLong(Pack::size).sum();
        }

        public long requiredSize() {
            return this.serverRequired ? this.size() : this.packs.stream().filter(Pack::required).mapToLong(Pack::size).sum();
        }

        /** Required packs always download unless the player leaves, so a choice can never join without them. */
        public List<Pack> downloads(final Choice choice) {
            return switch (choice) {
                case DOWNLOAD_ALL -> this.packs;
                case DOWNLOAD_REQUIRED, DOWNLOAD_NONE -> this.serverRequired ? this.packs : this.packs.stream().filter(Pack::required).toList();
                case LEAVE -> List.of();
            };
        }
    }

    /**
     * One offered pack.
     *
     * @param required the pack belongs to an add-on, so the world needs it to play
     */
    public record Pack(PackManifest.Id key, long size, boolean required, boolean rayTracing) {

        public Pack(final PackManifest.Id key, final long size, final boolean required) {
            this(key, size, required, false);
        }

    }

}

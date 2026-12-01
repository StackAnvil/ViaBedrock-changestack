/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.provider;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.platform.providers.Provider;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;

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
    public record Pack(ResourcePack.Key key, long size, boolean required) {
    }

}

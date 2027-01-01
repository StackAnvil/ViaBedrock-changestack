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

import net.pistonmaster.stackanvil.emotes.BedrockEmoteMessages;
import net.pistonmaster.stackanvil.emotes.EmotePack;
import net.pistonmaster.stackanvil.marketplace.MarketplaceCatalog;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Loads native emote previews using the selected account's catalog and receipt. */
public final class BedrockEmotes {

    private BedrockEmotes() {
    }

    public static CompletableFuture<Emote> load(
            final BedrockAuthManager account, final BedrockCharacterProfiles.WardrobeItem item) {
        return CompletableFuture.supplyAsync(
                () -> {
                    try {
                        if (!"persona_emote".equals(item.type())) {
                            throw new IOException("Choose a Bedrock emote");
                        }
                        if (isBuiltin(item.packId())) {
                            return read(BedrockBuiltinAssets.load().piece(item.packId()));
                        }
                        return loadPublished(account, item.id(), item.packId());
                    } catch (final Exception e) {
                        throw new IllegalStateException("Could not load the Bedrock emote", e);
                    }
                });
    }

    static CompletableFuture<Emote> loadRemote(final BedrockAuthManager account, final UUID id) {
        if (isBuiltin(id.toString())) {
            return loadBuiltin(id);
        }
        return CompletableFuture.supplyAsync(
                () -> {
                    try {
                        final String product =
                                EmotePack.catalogProduct(
                                        BedrockMarketplaceAssets.searchPack(account, id), id);
                        return loadPublished(account, product, id.toString());
                    } catch (final Exception failure) {
                        throw new IllegalStateException(
                                "Could not load the remote Bedrock emote", failure);
                    }
                });
    }

    private static Emote loadPublished(
            final BedrockAuthManager account, final String product, final String pack)
            throws Exception {
        final var published = BedrockMarketplaceAssets.published(account, product);
        EmotePack.validateCatalog(published, product, pack);
        // Native previews include locked and paid emotes. They use the account's existing receipt
        // keys without acquiring an entitlement or saving a recipe.
        return read(
                BedrockMarketplaceAssets.decode(
                        MarketplaceCatalog.download(published, "personabinary"),
                        pack,
                        BedrockMarketplaceAssets.accountKeys(account).values()));
    }

    public static boolean isBuiltin(final String id) {
        return "persona_emote".equals(BedrockPersonaProfile.defaultType(id));
    }

    static CompletableFuture<Emote> loadBuiltin(final UUID id) {
        return CompletableFuture.supplyAsync(
                () -> {
                    try {
                        return read(BedrockBuiltinAssets.load().piece(id.toString()));
                    } catch (final Exception e) {
                        throw new IllegalStateException(
                                "Could not load the built-in Bedrock emote", e);
                    }
                });
    }

    static Emote read(final BedrockMarketplaceAssets.Pack pack) throws IOException {
        final var definition = EmotePack.read(pack.id(), pack.files());
        try {
            return new Emote(definition.id(), BedrockBoneAnimation.parse(definition.animation()), definition.messages());
        } catch (final RuntimeException invalid) {
            throw new IOException("Invalid Bedrock emote metadata", invalid);
        }
    }

    public record Emote(UUID id, BedrockBoneAnimation animation, BedrockEmoteMessages messages) {
    }

}

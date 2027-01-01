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

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import net.raphimc.viabedrock.protocol.storage.AuthData;
import org.jetbrains.annotations.Nullable;

/** A read-only catalog destination. An offer ID never authorizes a transaction. */
public record BedrockStoreOffer(UUID id, boolean persona) {

    @Nullable
    public Details load(final BedrockAuthManager account, final AuthData identity, final String language) {
        if (!account.getSessionKeyPair().getPublic().equals(identity.getSessionKeyPair().getPublic())) {
            return null;
        }
        try {
            return this.resolve(BedrockMarketplaceAssets.published(account, this.id.toString()), language);
        } catch (final InterruptedException _) {
            Thread.currentThread().interrupt();
            return null;
        } catch (final Exception _) {
            return null;
        }
    }

    @Nullable
    Details resolve(final JsonObject item, final String language) {
        if (!this.id.toString().equalsIgnoreCase(text(item, "Id"))) {
            return null;
        }
        if (this.persona && !"PersonaDurable".equals(text(item, "ContentType"))) {
            return null;
        }
        final String title = localized(item, "Title", language);
        if (title.isBlank()) {
            return null;
        }
        final String creator = item.has("DisplayProperties") && item.get("DisplayProperties").isJsonObject()
                ? text(item.getAsJsonObject("DisplayProperties"), "creatorName") : "";
        return new Details(title, creator, localized(item, "Description", language));
    }

    private static String localized(final JsonObject item, final String key, final String language) {
        if (!item.has(key) || !item.get(key).isJsonObject()) {
            return "";
        }
        final var translations = item.getAsJsonObject(key);
        final var locale = Locale.forLanguageTag(language.replace('_', '-'));
        for (final var name : List.of(locale.toLanguageTag(), locale.toString(), language, "neutral", "NEUTRAL", "en-US", "en_US")) {
            final String value = text(translations, name);
            if (!value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    private static String text(final JsonObject source, final String key) {
        final var value = source == null ? null : source.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : "";
    }

    public record Details(String title, String creator, String description) {
    }

}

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
package net.raphimc.viabedrock.api.resourcepack;

import com.viaversion.viaversion.libs.gson.JsonObject;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * A separate Java resource pack that carries the original Bedrock packs for clients that render them natively.
 * Only clients that register {@link #CHANNEL} receive it, so it has no size cap; others keep the converted pack only.
 */
public final class NativeResourcePayloadPack {

    /** A configuration channel: the client registers it to request the payload, and the server registers it back. */
    public static final String CHANNEL = "viabedrock:native_resources";

    public static Content create(final ResourcePackStorage storage) {
        try {
            final Content content = BedrockResourcePackPayloads.export(storage.getBaseGameVersion().toString(),
                    storage.getPackStackBottomToTop(), storage::isServerPack);
            final JsonObject metadata = content.getJson("pack.mcmeta");
            final JsonObject pack = new JsonObject();
            pack.addProperty("description", "ViaBedrock native resources");
            pack.addProperty("min_format", ProtocolConstants.JAVA_PACK_VERSION);
            pack.addProperty("max_format", ProtocolConstants.JAVA_PACK_VERSION);
            metadata.add("pack", pack);
            content.putJson("pack.mcmeta", metadata);
            return content;
        } catch (final IOException invalid) {
            throw new UncheckedIOException(invalid);
        }
    }

    private NativeResourcePayloadPack() {
    }

}

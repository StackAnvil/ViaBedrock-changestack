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

import net.pistonmaster.stackanvil.persona.PersonaModel;

import net.pistonmaster.stackanvil.persona.PersonaBody;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.util.Map;

/** Checks account coverage before assembling the equipped body and cape. */
final class BedrockPersonaBody {

    private BedrockPersonaBody() {
    }

    static boolean available(
            final BedrockCharacterProfiles.Slot slot,
            final BedrockPersonaProfile profile,
            final Map<String, BedrockMarketplaceAssets.Pack> packs)
            throws IOException {
        if (profile.pieces().stream()
                .anyMatch(
                        piece ->
                                !packs.containsKey(piece.id())
                                        && !packs.containsKey(piece.packId()))) {
            return false;
        }
        final var cape = BedrockPersonaCape.read(slot, packs);
        for (final String id : slot.pieceIds()) {
            if (id.endsWith("/e") || id.endsWith("/de")) {
                continue;
            }
            if (cape != null && cape.packId().equalsIgnoreCase(id.split("/", 2)[0])) {
                continue;
            }
            if (profile.pieces().stream()
                    .noneMatch(piece -> piece.id().equalsIgnoreCase(id.split("/", 2)[0]))) {
                return false;
            }
        }
        return true;
    }

    static PersonaModel.Converted assemble(
            final BedrockCharacterProfiles.Slot slot,
            final Map<String, BedrockMarketplaceAssets.Pack> packs,
            final JsonObject capeModel)
            throws IOException {
        BedrockPersonaCape.read(slot, packs);
        return PersonaBody.assemble(slot, packs, BedrockPersonaCape.read(slot, packs), capeModel);
    }

}

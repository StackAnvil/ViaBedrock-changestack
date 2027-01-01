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
package com.viaversion.viafabricplus.bedrock.protocoltranslator.impl.provider.viabedrock;

import com.viaversion.viafabricplus.bedrock.appearance.BedrockAppearanceStore;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockPersonaAnimations;
import com.viaversion.viafabricplus.bedrock.party.BedrockPartyService;

import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.features.friends.BedrockFriendsService;
import com.viaversion.viafabricplus.bedrock.lan.BedrockLanSession;
import com.viaversion.viafabricplus.bedrock.protocoltranslator.network.BedrockHttpSession;
import com.viaversion.viaversion.api.connection.UserConnection;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import net.raphimc.viabedrock.protocol.model.SkinData;
import net.raphimc.viabedrock.protocol.types.primitive.ImageType;
import net.raphimc.viabedrock.protocol.provider.SkinProvider;

/** Sends the selected appearance and any friend-world or HTTP signaling nonce in Bedrock's client data. */
public final class ViaFabricPlusSkinProvider extends SkinProvider {

    @Override
    public Map<String, Object> getClientPlayerSkin(final UserConnection user) {
        final Map<String, Object> claims = super.getClientPlayerSkin(user);
        BedrockPartyService.appendLoginClaims(user, claims);
        try {
            final var addon = ViaFabricPlusBedrock.impl();
            final String accountId = BedrockAppearanceStore.accountId(addon.account().get());
            final var appearance = addon.appearances().load(accountId);
            final var skin = appearance.skin();
            claims.put("SkinId", appearance.skinId());
            claims.put("SkinData", Base64.getEncoder().encodeToString(ImageType.getImageData(skin)));
            claims.put("SkinImageWidth", skin.getWidth());
            claims.put("SkinImageHeight", skin.getHeight());
            final SkinData selected = appearance.skinData("");
            claims.put("SkinResourcePatch", Base64.getEncoder().encodeToString(selected.skinResourcePatch().getBytes(StandardCharsets.UTF_8)));
            claims.put("ArmSize", selected.armSize());
            if (appearance.classicModel() != null || appearance.persona() != null) {
                claims.put("SkinGeometryData", Base64.getEncoder().encodeToString(selected.geometryData().getBytes(StandardCharsets.UTF_8)));
                claims.put("SkinGeometryDataEngineVersion", Base64.getEncoder().encodeToString(selected.geometryDataEngineVersion().getBytes(StandardCharsets.UTF_8)));
            }
            if (appearance.persona() != null) {
                final var persona = appearance.persona();
                claims.put("PersonaSkin", true);
                claims.put("AnimatedImageData", BedrockPersonaAnimations.claims(persona.animations()));
                claims.put("ProfileHash", persona.profileHash());
                claims.put("SkinColor", persona.skinColor());
                claims.put("PersonaPieces", persona.profile().pieceClaims());
                claims.put("PieceTintColors", persona.profile().tintClaims());
            }
            if (appearance.cape() != null) {
                claims.put("CapeId", appearance.capeId());
                claims.put("CapeData", Base64.getEncoder().encodeToString(ImageType.getImageData(appearance.cape())));
                claims.put("CapeImageWidth", appearance.cape().getWidth());
                claims.put("CapeImageHeight", appearance.cape().getHeight());
                claims.put("CapeOnClassicSkin", appearance.persona() == null);
            }
        } catch (final IOException e) {
            ViaFabricPlusBedrock.impl().logger().warn("Could not load the selected Bedrock appearance; using Steve", e);
        }
        final BedrockLanSession lan = user.get(BedrockLanSession.class);
        String nonce = lan == null ? null : lan.nonce();
        if (nonce == null) {
            final BedrockHttpSession http = user.get(BedrockHttpSession.class);
            if (http != null) {
                nonce = http.nonce();
            }
        }
        if (nonce == null) {
            nonce = BedrockFriendsService.nonceFor(user.getChannel().remoteAddress());
        }
        if (nonce != null) {
            claims.put("Nonce", nonce);
        }
        return claims;
    }

}

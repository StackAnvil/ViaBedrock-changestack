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
package com.viaversion.viafabricplus.bedrock.features.realms;

import com.google.gson.JsonPrimitive;
import net.pistonmaster.stackanvil.realms.BedrockRealmTransfer;
import net.pistonmaster.stackanvil.realms.StoryAccount;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

import java.io.IOException;

public record ClientRealmAccount(BedrockAuthManager account) implements StoryAccount {

    public static final BedrockRealmTransfer TRANSFER = new BedrockRealmTransfer(
            ProtocolConstants.BEDROCK_VERSION_NAME, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);

    @Override
    public String clientVersion() {
        return ProtocolConstants.BEDROCK_VERSION_NAME;
    }

    @Override
    public String realmsAuthorization() throws IOException {
        return this.account.getRealmsXstsToken().getUpToDate().getAuthorizationHeader();
    }

    @Override
    public String xboxAuthorization() throws IOException {
        return this.account.getXboxLiveXstsToken().getUpToDate().getAuthorizationHeader();
    }

    @Override
    public String cachedPlayerId() {
        final var profile = this.account.getXboxUserProfile().getCached();
        return profile == null ? null : profile.getId();
    }

    @Override
    public JsonPrimitive titleId() throws IOException {
        return new JsonPrimitive(this.account.getXblTitleToken().getUpToDate().getTitleId());
    }

}

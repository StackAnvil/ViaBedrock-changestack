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
package com.viaversion.viafabricplus.bedrock.features.friends;

import com.viaversion.viafabricplus.bedrock.visual.BedrockPlayerImages;
import net.pistonmaster.stackanvil.social.SocialAccount;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;

import java.io.IOException;
import java.net.http.HttpResponse;

public record ClientSocialAccount(BedrockAuthManager account) implements SocialAccount {

    @Override
    public String authorization() throws IOException {
        return this.account.getXboxLiveXstsToken().getUpToDate().getAuthorizationHeader();
    }

    @Override
    public void remember(final String xuid, final String picture) {
        BedrockPlayerImages.remember(xuid, picture);
    }

    @Override
    public void rememberName(final String xuid, final String name) {
        BedrockPlayerImages.rememberName(xuid, name);
    }

    @Override
    public IOException failure(final String operation, final HttpResponse<String> response) {
        return BedrockXboxError.response(operation, response);
    }

}

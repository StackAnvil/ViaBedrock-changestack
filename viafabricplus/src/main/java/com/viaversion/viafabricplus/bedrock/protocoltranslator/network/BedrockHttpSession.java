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
package com.viaversion.viafabricplus.bedrock.protocoltranslator.network;

import com.viaversion.viaversion.api.connection.StorableObject;
import net.raphimc.viabedrock.netty.nethernet.BedrockHttpSignaling;
import org.jetbrains.annotations.Nullable;

/** Holds the HTTP signaling session so its capability nonce can be sent during login. */
public record BedrockHttpSession(BedrockHttpSignaling signaling) implements StorableObject {

    public @Nullable String nonce() {
        return this.signaling.getNonce();
    }

}

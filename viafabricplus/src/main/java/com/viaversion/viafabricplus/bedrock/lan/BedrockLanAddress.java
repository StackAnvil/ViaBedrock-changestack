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
package com.viaversion.viafabricplus.bedrock.lan;

import net.pistonmaster.stackanvil.nethernet.BedrockLanWorld;

import java.net.SocketAddress;

/** Keeps discovery metadata and the chosen login mode with one connection attempt. */
public final class BedrockLanAddress extends SocketAddress {

    private final BedrockLanWorld world;
    private final BedrockLanWorld.AuthMode authMode;

    public BedrockLanAddress(final BedrockLanWorld world, final BedrockLanWorld.AuthMode authMode) {
        this.world = world;
        this.authMode = authMode;
    }

    public BedrockLanWorld world() {
        return this.world;
    }

    public BedrockLanWorld.AuthMode authMode() {
        return this.authMode;
    }

    @Override
    public String toString() {
        return this.world.responder().toString();
    }

}

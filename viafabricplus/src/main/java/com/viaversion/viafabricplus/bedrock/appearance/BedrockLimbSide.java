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

import net.pistonmaster.stackanvil.persona.LimbSide;

import java.io.IOException;

/** Native recipe side flags for owned, free, and built-in arms and legs. */
public enum BedrockLimbSide {

    LEFT, RIGHT, BOTH;

    private LimbSide side() {
        return LimbSide.valueOf(this.name());
    }

    public int mask() {
        return this.side().mask();
    }

    public static BedrockLimbSide fromRecipe(final String id) {
        return valueOf(LimbSide.fromRecipe(id).name());
    }

    static boolean supportsSides(final String id) {
        return LimbSide.supportsSides(id);
    }

    public String recipe(final String id) throws IOException {
        return this.side().recipe(id);
    }

    public String packetType(final String category) {
        return this.side().packetType(category);
    }

    static BedrockLimbSide fromMask(final int mask) {
        return valueOf(LimbSide.fromMask(mask).name());
    }

}

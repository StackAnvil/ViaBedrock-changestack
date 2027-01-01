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

import net.pistonmaster.cubeconverter.data.bedrock.controller.BedrockRenderController;
import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import com.google.gson.JsonObject;

/** A render controller's per-surface color: four Molang expressions, defaulting to opaque white. */
record BedrockControllerColor(String red, String green, String blue, String alpha) {

    static final BedrockControllerColor WHITE = new BedrockControllerColor("1", "1", "1", "1");

    static BedrockControllerColor read(final JsonObject color) {
        if (color == null) {
            return WHITE;
        }
        final var channels = BedrockRenderController.Color.surface(GsonTrees.toViaVersion(color).getAsJsonObject());
        return new BedrockControllerColor(channels.red(), channels.green(), channels.blue(), channels.alpha());
    }

}

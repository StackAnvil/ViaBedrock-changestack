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

import com.google.gson.JsonPrimitive;
import net.pistonmaster.cubeconverter.particle.ParticleCurves;

import java.io.IOException;

record BedrockParticleCurves(ParticleCurves<BedrockMolang> curves) {

    static BedrockParticleCurves compile(final ParticleCurves.Definitions curves) throws IOException {
        return new BedrockParticleCurves(curves.<BedrockMolang>compile(
                (source, fallback) -> {
                    final var program = BedrockMolang.Program.parse(new JsonPrimitive(source), fallback);
                    return environment -> environment.evaluate(program, fallback);
                },
                name -> {
                    final var handle = BedrockMolang.variableHandle(name);
                    return (environment, result) -> environment.variable(handle, result);
                }));
    }

    void apply(final BedrockMolang environment) {
        this.curves.apply(environment);
    }

}

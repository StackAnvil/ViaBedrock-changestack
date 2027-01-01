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
package net.raphimc.viabedrock.api.resourcepack.ui;

import net.pistonmaster.stackanvil.forms.DataDrivenScreen;

import com.google.gson.JsonParser;

import net.pistonmaster.cubeconverter.resource.PackJson;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Evaluates native data-driven UI root definitions ({@code ddui/root/*.json}) against the client data stores.
 * Bedrock 1.26.60 renders them on the OreUI {@code /gameplay/data-driven} route: {@code Context} selects
 * {@code $.<store>.<property>}, {@code Context.List} repeats its children for each list entry as {@code [index]},
 * {@code Visibility} hides its children, and {@code Form.*} components bind getters, setters and actions by path.
 */
public final class DataDrivenScreenUi extends DataDrivenScreen {

    public DataDrivenScreenUi(final List<Map<String, byte[]>> bottomToTop) {
        super(bottomToTop, bytes -> JsonParser.parseString(PackJson.object(bytes).toString()).getAsJsonObject());
    }

    /** The built-in DDUI pack below the accepted resource packs. */
    public static DataDrivenScreenUi of(final Collection<ResourcePack> bottomToTop) {
        final List<Map<String, byte[]>> layers = new ArrayList<>();
        layers.add(JsonUiProgram.builtinFiles());
        for (final ResourcePack pack : bottomToTop) {
            final Map<String, byte[]> files = new LinkedHashMap<>();
            for (final String path : pack.content().files(ROOT, ".json")) {
                final byte[] bytes = pack.content().get(path);
                if (bytes != null) {
                    files.put(path, bytes);
                }
            }
            layers.add(files);
        }
        return new DataDrivenScreenUi(layers);
    }

}

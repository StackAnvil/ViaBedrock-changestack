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
package net.raphimc.viabedrock.protocol.provider;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.platform.providers.Provider;
import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;

import java.util.List;

/** Supplies licensed native images and actor resources missing from the bundled metadata packs. */
public class BuiltinResourcePackProvider implements Provider {

    /**
     * Called on the resource pack executor, where acquisition may block.
     * Return image and actor resource packs (plus manifests) in bottom-to-top order, or an empty list.
     * The packs supply lower-priority resources and are never advertised to the server.
     */
    public List<ResourcePack> load(final UserConnection user, final BaseGameVersion version) throws Exception {
        return BundledImagePacks.load().stream().filter(version::includes).toList();
    }

}

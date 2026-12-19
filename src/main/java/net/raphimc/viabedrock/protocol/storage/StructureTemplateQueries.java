/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Structure blocks that wait for a saved template query, keyed by structure name. */
public final class StructureTemplateQueries implements StorableObject {

    static final int MAX_PENDING_NAMES = 16;
    private final Map<String, Set<BlockPosition>> pending = new LinkedHashMap<>();

    public static StructureTemplateQueries of(final UserConnection user) {
        StructureTemplateQueries queries = user.get(StructureTemplateQueries.class);
        if (queries == null) {
            queries = new StructureTemplateQueries();
            user.put(queries);
        }
        return queries;
    }

    public void add(final String name, final BlockPosition position) {
        if (!this.pending.containsKey(name) && this.pending.size() >= MAX_PENDING_NAMES) {
            this.pending.remove(this.pending.keySet().iterator().next());
        }
        this.pending.computeIfAbsent(name, key -> new LinkedHashSet<>()).add(position);
    }

    public List<BlockPosition> complete(final String name) {
        final Set<BlockPosition> positions = this.pending.remove(name);
        return positions != null ? new ArrayList<>(positions) : List.of();
    }

}

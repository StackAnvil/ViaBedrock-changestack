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

import net.raphimc.viabedrock.api.chunk.BedrockChunk;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;

/** Structure blocks that wait for a saved template query, keyed by structure name. */
public final class StructureTemplateQueries implements StorableObject {

    private static final int MAX_PENDING_PER_NAME = 16;
    private static final int MAX_PENDING_NAMES = 16;
    private final Map<String, Deque<Request>> pending = new LinkedHashMap<>();

    public static StructureTemplateQueries of(final UserConnection user) {
        StructureTemplateQueries queries = user.get(StructureTemplateQueries.class);
        if (queries == null) {
            queries = new StructureTemplateQueries();
            user.put(queries);
        }
        return queries;
    }

    public boolean add(final String name, final BlockPosition position, final ChunkTracker chunks) {
        final BedrockChunk chunk = chunks.getChunk(position.x() >> 4, position.z() >> 4);
        if (chunk == null) {
            return false;
        }
        if (!this.pending.containsKey(name) && this.pending.size() >= MAX_PENDING_NAMES) {
            this.pending.remove(this.pending.keySet().iterator().next());
        }
        final Deque<Request> requests = this.pending.computeIfAbsent(name, key -> new ArrayDeque<>());
        if (requests.size() >= MAX_PENDING_PER_NAME) {
            return false;
        }
        requests.addLast(new Request(position, new WeakReference<>(chunk)));
        return true;
    }

    public BlockPosition complete(final String name, final ChunkTracker chunks) {
        final Deque<Request> requests = this.pending.get(name);
        if (requests == null) {
            return null;
        }
        // Replies identify only the name. Consume one request even when its chunk has since unloaded.
        final Request request = requests.removeFirst();
        if (requests.isEmpty()) {
            this.pending.remove(name);
        }
        final BlockPosition position = request.position();
        final BedrockChunk chunk = chunks.getChunk(position.x() >> 4, position.z() >> 4);
        return chunk != null && request.chunk().refersTo(chunk) ? position : null;
    }

    private record Request(BlockPosition position, WeakReference<BedrockChunk> chunk) {
    }

}

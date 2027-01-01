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
package com.viaversion.viafabricplus.bedrock.block;

import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viaversion.api.connection.UserConnection;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.Vec3;
import net.pistonmaster.stackanvil.blocks.CustomBlockVisual;
import net.raphimc.viabedrock.api.model.CustomBlockProperties;
import net.pistonmaster.stackanvil.blocks.NativeBlockGeometry;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Session-specific shapes for block states reserved by the resource-pack converter. */
public final class BedrockCustomBlocks {

    private static volatile Snapshot snapshot = Snapshot.empty();
    private static final Object NO_SESSION = new Object();

    private BedrockCustomBlocks() {
    }

    public static synchronized void clear() {
        snapshot = Snapshot.empty();
    }

    @Nullable
    public static Visual current(final BlockState state) {
        final Snapshot current = currentSnapshot();
        return current == null ? null : visual(current, state);
    }

    @Nullable
    private static Visual visual(final Snapshot current, final BlockState state) {
        // Chunk meshing asks every state for its shapes and light, so each state remembers its lookup per snapshot.
        // One immutable holder keeps the generation and its result together across meshing threads.
        final var holder = (CachedState) state;
        final CachedVisual cached = holder.viaFabricPlusBedrock$customVisual();
        if (cached != null && cached.generation() == current.generation()) {
            return cached.visual();
        }
        final Visual visual = current.visuals().isEmpty() ? null : current.visuals().get(BedrockCarrierBlock.visualId(state));
        holder.viaFabricPlusBedrock$customVisual(new CachedVisual(current.generation(), visual));
        return visual;
    }

    /**
     * Whether a state's custom collision leaves its block, resolved against the current session once, or null when no
     * custom block's collision does. A collision query asks this for every cell it walks.
     */
    @Nullable
    public static Predicate<BlockState> extendedCollisions() {
        final Snapshot current = currentSnapshot();
        if (current == null || !current.extendedCollision()) {
            return null;
        }
        return state -> {
            final Visual visual = visual(current, state);
            return visual != null && visual.largeCollision();
        };
    }

    public static boolean hasCustomBlocks() {
        final Snapshot current = currentSnapshot();
        return current != null && !current.visuals().isEmpty();
    }

    /** An object that changes whenever the custom block definitions do. */
    public static Object generation() {
        final Snapshot current = currentSnapshot();
        return current != null ? current.generation() : NO_SESSION;
    }

    @Nullable
    private static Snapshot currentSnapshot() {
        final Snapshot current = snapshot;
        final Minecraft client = Minecraft.getInstance();
        final var listener = client == null ? null : client.getConnection();
        if (listener == null) {
            return null;
        }
        final Object owner = listener.getConnection();
        // Keep the Via lookup and the definitions in the same session so clear() invalidates both.
        final UserConnection connection = current.connection() == owner && current.user() != null
            ? current.user() : ViaFabricPlus.api().userConnection();
        final ResourcePackStorage storage = connection != null ? connection.get(ResourcePackStorage.class) : null;
        final Map<Integer, CustomBlockVisual> direct = storage != null ? storage.getCustomBlockVisuals() : Map.of();
        final Map<Integer, CustomBlockProperties> remote = BedrockCustomBlockResources.current();
        if (current.matches(owner, connection, direct, remote)) {
            return current;
        }
        return createSnapshot(current, owner, connection, direct, remote);
    }

    private static synchronized Snapshot createSnapshot(final Snapshot previous, final Object owner, final @Nullable UserConnection user,
                                                        final Map<Integer, CustomBlockVisual> direct, final Map<Integer, CustomBlockProperties> remote) {
        final Snapshot current = snapshot;
        if (current.matches(owner, user, direct, remote)) {
            return current;
        }
        final Map<Integer, Visual> visuals = new HashMap<>();
        if (!direct.isEmpty()) {
            direct.forEach((state, definition) -> visuals.put(state, visual(CustomBlockProperties.of(definition))));
        } else {
            remote.forEach((state, definition) -> visuals.put(state, visual(definition)));
        }
        final Snapshot updated = new Snapshot(new Object(), owner, user, direct, remote, Map.copyOf(visuals),
            visuals.values().stream().anyMatch(Visual::largeCollision));
        // A meshing task that started before a disconnect or reload must not publish the old definitions again.
        if (current == previous) {
            snapshot = updated;
        }
        return updated;
    }

    static Visual visual(final CustomBlockProperties definition) {
        final VoxelShape collision = shape(definition.collisionBoxes());
        final VoxelShape selection = shape(definition.selectionBoxes());
        final boolean fullCollision = Shapes.equal(collision, Shapes.block());
        final var offset = definition.randomOffset();
        final boolean largeCollision = !collision.isEmpty() && (collision.bounds().minX + Math.floor(offset.x().min()) < 0
            || collision.bounds().minY + Math.floor(offset.y().min()) < 0 || collision.bounds().minZ + Math.floor(offset.z().min()) < 0
            || collision.bounds().maxX + Math.floor(offset.x().max()) > 1 || collision.bounds().maxY + Math.floor(offset.y().max()) > 1
            || collision.bounds().maxZ + Math.floor(offset.z().max()) > 1);
        return new Visual(definition, collision, selection, definition.occluding() ? Shapes.block() : Shapes.empty(), fullCollision, largeCollision);
    }

    static VoxelShape shape(final List<CustomBlockVisual.Box> boxes) {
        VoxelShape shape = Shapes.empty();
        for (final CustomBlockVisual.Box box : boxes) {
            shape = Shapes.or(shape, Shapes.box(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()));
        }
        return shape.optimize();
    }

    public static VoxelShape cameraShape(final NativeBlockGeometry geometry, final BlockPos pos) {
        return cameraShape(geometry.cameraBoxesAt(pos.getX(), pos.getY(), pos.getZ()), pos);
    }

    private static VoxelShape cameraShape(final List<CustomBlockVisual.Box> boxes, final BlockPos pos) {
        final var shape = localShape(boxes, pos);
        return shape.isEmpty() ? shape : Shapes.create(shape.bounds());
    }

    private static VoxelShape localShape(final List<CustomBlockVisual.Box> boxes, final BlockPos pos) {
        VoxelShape shape = Shapes.empty();
        for (final var box : boxes) {
            shape = Shapes.or(shape, Shapes.box(box.minX() - pos.getX(), box.minY() - pos.getY(), box.minZ() - pos.getZ(),
                box.maxX() - pos.getX(), box.maxY() - pos.getY(), box.maxZ() - pos.getZ()));
        }
        return shape.optimize();
    }

    /** Block state storage for its custom visual, implemented on BlockStateBase. */
    public interface CachedState {
        @Nullable
        // Keep the method name in sync with the mixin.
        @SuppressWarnings("checkstyle:MethodName")
        CachedVisual viaFabricPlusBedrock$customVisual();

        // Keep the method name in sync with the mixin.
        @SuppressWarnings("checkstyle:MethodName")
        void viaFabricPlusBedrock$customVisual(CachedVisual visual);
    }

    public record CachedVisual(Object generation, @Nullable Visual visual) {
    }

    public record Visual(CustomBlockProperties definition, VoxelShape collision, VoxelShape selection, VoxelShape occlusion,
                         boolean fullCollision, boolean largeCollision) {

        public Vec3 offset(final BlockPos pos) {
            final var offset = this.definition.randomOffset().at(pos.getX(), pos.getY(), pos.getZ());
            return new Vec3(offset.x(), offset.y(), offset.z());
        }

        public VoxelShape collision(final BlockPos pos) {
            return localShape(this.definition.collisionBoxesAt(pos.getX(), pos.getY(), pos.getZ()), pos);
        }

        public VoxelShape selection(final BlockPos pos) {
            return localShape(this.definition.selectionBoxesAt(pos.getX(), pos.getY(), pos.getZ()), pos);
        }

        public VoxelShape camera(final BlockPos pos) {
            return cameraShape(this.definition.cameraBoxesAt(pos.getX(), pos.getY(), pos.getZ()), pos);
        }

    }

    // Globally interned block states may outlive the session. Give them only the identity token and their own visual.
    private record Snapshot(Object generation, @Nullable Object connection, @Nullable UserConnection user,
                            Map<Integer, CustomBlockVisual> direct, Map<Integer, CustomBlockProperties> remote,
                            Map<Integer, Visual> visuals, boolean extendedCollision) {
        static Snapshot empty() {
            return new Snapshot(new Object(), null, null, Map.of(), Map.of(), Map.of(), false);
        }

        boolean matches(final Object owner, final @Nullable UserConnection user, final Map<Integer, CustomBlockVisual> direct,
                        final Map<Integer, CustomBlockProperties> remote) {
            return this.connection == owner && this.user == user && this.direct == direct && this.remote == remote;
        }
    }

}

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
package com.viaversion.viafabricplus.bedrock.render;

import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import java.lang.ref.WeakReference;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.item.FallingBlockEntity;

public record BlockActorSyncPayload(BlockPos position, long actorId, byte mode) implements CustomPacketPayload {

    private static final Type<BlockActorSyncPayload> TYPE = new Type<>(Identifier.parse("viabedrock:block_actor_sync"));
    static final StreamCodec<RegistryFriendlyByteBuf, BlockActorSyncPayload> CODEC = CustomPacketPayload.codec(
            (payload, buffer) -> buffer.writeBlockPos(payload.position).writeLong(payload.actorId).writeByte(payload.mode),
            buffer -> new BlockActorSyncPayload(buffer.readBlockPos(), buffer.readLong(), buffer.readByte()));
    private static final Map<FallingBlockEntity, Visibility> ACTORS = new WeakHashMap<>();
    private static final LinkedHashMap<SectionActor, Pending> PENDING = new LinkedHashMap<>();

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, client) ->
                ClientPlayNetworking.registerReceiver(TYPE, (payload, _) -> {
                    if (client.getConnection() != listener || client.level == null || !BedrockInputPermissions.isBedrockConnection()) {
                        return;
                    }
                    if (payload.actorId == -1 || payload.mode != 1 && payload.mode != 2) {
                        return;
                    }
                    // CREATE can precede AddActor. Bind to the actual entity when the section is ready.
                    final var mesh = meshAt(client, payload.position);
                    if (mesh == null) {
                        return;
                    }
                    final var key = new SectionActor(payload.actorId, payload.position.getX() >> 4,
                            payload.position.getY() >> 4, payload.position.getZ() >> 4);
                    // Coalesce only updates waiting on the same section. Bound the backlog for unloaded actors.
                    PENDING.remove(key);
                    if (PENDING.size() >= 4096) {
                        PENDING.pollFirstEntry();
                    }
                    PENDING.put(key, new Pending(payload, new WeakReference<>(mesh), BedrockActorState.uuidByUniqueId(payload.actorId)));
                }));
        ClientEntityEvents.ENTITY_LOAD.register((entity, _) -> {
            if (entity instanceof FallingBlockEntity block && BedrockInputPermissions.isBedrockConnection()) {
                ACTORS.put(block, new Visibility(System.nanoTime()));
            }
        });
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, _) -> {
            if (entity instanceof FallingBlockEntity block) {
                ACTORS.remove(block);
                final UUID uuid = block.getUUID();
                PENDING.values().removeIf(pending -> uuid.equals(pending.expected)
                        || uuid.equals(BedrockActorState.uuidByUniqueId(pending.message.actorId)));
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!PENDING.isEmpty()) {
                PENDING.values().removeIf(pending -> pending.apply(client));
            }
        });
    }

    static void clear() {
        PENDING.clear();
        ACTORS.clear();
    }

    private static SectionMesh meshAt(final Minecraft client, final BlockPos position) {
        final var view = client.levelRenderer.viewArea();
        final var section = view == null ? null : view.getRenderSectionAt(position);
        return section == null ? null : section.getSectionMesh();
    }

    public static boolean visible(final FallingBlockEntity block) {
        final Visibility state = ACTORS.get(block);
        if (state == null) {
            return true;
        }
        if (!PENDING.isEmpty()) {
            final var snapshot = BedrockActorState.state(block.getUUID());
            if (snapshot != null && snapshot.uniqueId() != null) {
                final long actor = snapshot.uniqueId();
                PENDING.values().removeIf(pending -> pending.message.actorId == actor && pending.apply(Minecraft.getInstance()));
            }
        }
        return state.visible(System.nanoTime());
    }

    @Override
    public Type<BlockActorSyncPayload> type() {
        return TYPE;
    }

    private record SectionActor(long actor, int x, int y, int z) {
    }

    private record Pending(BlockActorSyncPayload message, WeakReference<SectionMesh> before, UUID expected) {
        boolean apply(final Minecraft client) {
            if (client.level == null) {
                return true;
            }
            final var mesh = meshAt(client, this.message.position);
            if (mesh == null) {
                return true;
            }
            if (mesh == this.before.get()) {
                return false;
            }
            final UUID id = BedrockActorState.uuidByUniqueId(this.message.actorId);
            if (id != null && (this.expected == null || this.expected.equals(id)) && client.level.getEntity(id) instanceof FallingBlockEntity block) {
                final var visibility = ACTORS.get(block);
                if (visibility != null) {
                    visibility.accept(this.message.mode);
                }
            }
            return true;
        }
    }

    static final class Visibility {
        private final long added;
        private byte mode;

        Visibility(final long added) {
            this.added = added;
        }

        void accept(final byte mode) {
            if (mode == 1 || mode == 2) {
                this.mode = mode;
            }
        }

        boolean visible(final long now) {
            if (this.mode == 0 && now - this.added > 150_000_000L) {
                this.mode = 1;
            }
            return this.mode == 1;
        }
    }

}

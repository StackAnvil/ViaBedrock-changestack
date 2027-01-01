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
package com.viaversion.viafabricplus.bedrock.camera;

import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.pistonmaster.stackanvil.camera.CameraAimAssistBlocks;
import net.pistonmaster.stackanvil.camera.CameraAimAssistFrustum;
import net.pistonmaster.stackanvil.camera.CameraAimAssistTargeting;
import net.pistonmaster.stackanvil.camera.CameraAimAssistTargeting.Candidate;
import net.pistonmaster.stackanvil.camera.CameraPose.Vector;
import net.pistonmaster.stackanvil.camera.CameraRaycast.Box;
import net.pistonmaster.stackanvil.interactions.PickingReach;
import net.raphimc.viabedrock.api.model.CameraAimAssistMessage.Binding;
import net.raphimc.viabedrock.api.model.CameraAimAssistView;
import net.raphimc.viabedrock.api.model.NativeActorBoundsMessage;
import net.raphimc.viabedrock.protocol.model.CameraAimAssistRegistry.ActorKey;
import net.raphimc.viabedrock.protocol.model.Position3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class BedrockActorAim {

    private BedrockActorAim() {
    }

    private static boolean validDimension(final Float size, final float scale) {
        return size != null && Float.isFinite(size) && size >= 0 && scale >= 0 && size * scale < 1E9F;
    }

    static int priority(final Map<ActorKey, Integer> priorities, final Binding local, final int exclusionPreset, final int actorId) {
        // A held-item refresh latches actor exclusions. A preset change still updates ordinary priorities.
        if (exclusionPreset >= 0 && priorities.getOrDefault(new ActorKey(exclusionPreset, 0, actorId), 0) == -2) {
            return 0;
        }
        return priorities.getOrDefault(new ActorKey(local.presetId(), local.categoryId(), actorId), 0);
    }

    static List<Candidate<Actor>> candidates(final LocalPlayer player, final ClientLevel level, final CameraAimAssistView view, final int exclusionPreset,
                                              final CameraAimAssistFrustum frustum, final CameraAimAssistBlocks.World world) {
        final Binding local = BedrockCameraAimAssist.binding(player.getUUID());
        if (local == null || !local.localPlayer() || local.presetId() < 0 || local.categoryId() < 0) {
            return List.of();
        }
        final var excluded = view.definitions().presets().stream().filter(preset -> preset.name().equals(view.active().preset()))
                .findFirst().map(preset -> preset.entities()).orElse(List.of());
        final List<Candidate<Actor>> candidates = new ArrayList<>();
        for (final var actor : level.getEntities(player, player.getBoundingBox().inflate(frustum.distance()), EntitySelector.NO_SPECTATORS)) {
            if (candidates.size() >= 101) {
                break;
            }
            if (!actor.isAlive() || player.isPassengerOfSameVehicle(actor)) {
                continue;
            }
            final UUID uuid = actor.getUUID();
            final Binding binding = BedrockCameraAimAssist.binding(uuid);
            if (binding == null || binding.localPlayer() || binding.actorId() < 0) {
                continue;
            }
            final int priority = priority(view.actorPriorities(), local, exclusionPreset, binding.actorId());
            if (priority <= 0) {
                continue;
            }
            final var state = BedrockActorState.state(uuid);
            if (state == null || excluded.contains(state.identifier())) {
                continue;
            }
            final var bounds = BedrockActorState.bounds(uuid);
            if (bounds == null || !bounds.lifetime().equals(binding.lifetime()) || !validDimension(bounds.width(), state.scale())
                    || !validDimension(bounds.height(), state.scale())) {
                continue;
            }
            final float radius = NativeActorBoundsMessage.scaledDimension(bounds.width(), state.scale()) * .5F;
            final float height = NativeActorBoundsMessage.scaledDimension(bounds.height(), state.scale());
            final float x = (float) actor.getX();
            final float y = (float) actor.getY();
            final float z = (float) actor.getZ();
            final var box = new Box(x - radius, y, z - radius, x + radius, y + height, z + radius);
            final var id = new Actor(actor.getId(), uuid, binding.lifetime());
            for (final var candidate : frustum.candidates(id, List.of(), List.of(), box, candidates.size(), CameraAimAssistTargeting.priorityScale(priority))) {
                final Vector point = candidate.points().getFirst();
                if (CameraAimAssistBlocks.cast(frustum.origin(), point, 16, true, false, world) == null) {
                    candidates.add(candidate);
                }
            }
        }
        return candidates;
    }

    record Actor(int id, UUID uuid, UUID lifetime) {
        Entity resolve(final LocalPlayer player) {
            final Entity actor = player.level().getEntity(this.id);
            if (actor == null || !this.uuid.equals(actor.getUUID()) || !this.lifetime.equals(BedrockActorState.lifetime(this.uuid))
                    || !EntitySelector.CAN_BE_PICKED.test(actor) || !actor.isAlive() || player.isPassengerOfSameVehicle(actor)) {
                return null;
            }
            return actor;
        }

        EntityHitResult hit(final LocalPlayer player, final Position3f point) {
            final Entity actor = this.resolve(player);
            if (actor == null) {
                return null;
            }
            final var position = new Vec3(point.x(), point.y(), point.z());
            final double range = player.entityInteractionRange();
            final var eye = player.getEyePosition();
            final var box = actor.getBoundingBox();
            if (!PickingReach.actor(eye.x, eye.y, eye.z, range * range, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ)
                    || !player.hasLineOfSight(actor)) {
                return null;
            }
            return new EntityHitResult(actor, position);
        }
    }

}

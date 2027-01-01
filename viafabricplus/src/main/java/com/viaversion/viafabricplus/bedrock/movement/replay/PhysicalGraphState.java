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
package com.viaversion.viafabricplus.bedrock.movement.replay;

import net.raphimc.viabedrock.api.model.ActorMetadataCommand;
import net.raphimc.viabedrock.api.model.PlayerCorrection;
import net.raphimc.viabedrock.api.model.PlayerModeMessage;
import net.raphimc.viabedrock.api.model.ActorMotionCommand;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Player, vehicle, and seat members share one capture and one chronological replay. */
public final class PhysicalGraphState {

    private final Map<Entity, PhysicalActorState> actors;
    private final long controlLease;

    private PhysicalGraphState(final Map<Entity, PhysicalActorState> actors, final long controlLease) {
        this.actors = Collections.unmodifiableMap(new IdentityHashMap<>(actors));
        this.controlLease = controlLease;
    }

    public static PhysicalGraphState capture(final Iterable<Entity> actors, final Iterable<Entity> members, final long controlLease) {
        final Map<Entity, PhysicalActorState> values = new IdentityHashMap<>();
        actors.forEach(actor -> values.put(actor, PhysicalActorState.capture(actor)));
        members.forEach(actor -> {
            if (!values.containsKey(actor)) {
                values.put(actor, PhysicalActorState.relationships(actor));
            }
        });
        return new PhysicalGraphState(values, controlLease);
    }

    public PhysicalActorState correctionTarget(final Entity actor, final LocalPlayer player,
                                                final PlayerCorrection command, final long currentLease) {
        final PhysicalActorState state = this.actors.get(actor);
        return state != null && state.accepts(command, player) && (!command.vehicle() || this.controlLease == currentLease) ? state : null;
    }

    public boolean acceptsMotion(final Entity actor, final LocalPlayer player, final ActorMotionCommand command, final long currentLease) {
        final PhysicalActorState state = this.actors.get(actor);
        return state != null && state.accepts(command, player) && (!command.vehicle() || this.controlLease == currentLease);
    }

    public boolean acceptsMetadata(final Entity actor, final LocalPlayer player, final ActorMetadataCommand command, final long lease) {
        final PhysicalActorState state = this.actors.get(actor);
        final var target = command.target();
        if (state == null || !state.physical() || !state.valid(player) || state.metadata() == null
                || state.id() != target.entityId() || !state.metadata().uuid().equals(target.uuid())
                || !state.metadata().lifetime().equals(target.lifetime())) {
            return false;
        }
        if (command.vehicleEpoch() == -1) {
            return actor == player;
        }
        return this.controlLease == lease && state.correction().authoritative()
                && player.getUUID().equals(state.correction().controller());
    }

    public boolean acceptsMode(final LocalPlayer player, final PlayerModeMessage message) {
        final PhysicalActorState state = this.actors.get(player);
        return state != null && state.physical() && state.valid(player) && state.mode() != null
                && state.id() == message.entityId() && state.uuid().equals(message.uuid())
                && Objects.equals(state.nativeLifetime(), message.lifetime());
    }

    public boolean valid(final LocalPlayer player) {
        return this.actors.values().stream().allMatch(actor -> actor.valid(player));
    }

    public void restore() {
        this.actors.values().forEach(PhysicalActorState::restore);
    }

    /** Refresh the historical graph's participants, independently of today's mount and seat layout. */
    public PhysicalGraphState recapture() {
        final Map<Entity, PhysicalActorState> values = new IdentityHashMap<>();
        this.actors.forEach((actor, previous) -> values.put(actor,
                previous.physical() ? PhysicalActorState.capture(actor) : PhysicalActorState.relationships(actor)));
        return new PhysicalGraphState(values, this.controlLease);
    }

    public Changes changesSince(final PhysicalGraphState previous) {
        final List<Runnable> changes = new ArrayList<>();
        this.actors.forEach((actor, value) -> {
            final PhysicalActorState before = previous.actors.get(actor);
            if (before == null || before.physical() != value.physical()) {
                changes.add(value::restore);
            } else {
                if (!Objects.equals(value.metadata(), before.metadata())) {
                    changes.add(() -> PhysicalReplayContext.changeActor(value.uuid(), before.metadata(), value.metadata()));
                }
                changes.add(value.state().changesSince(before.state())::apply);
            }
        });
        return new Changes(changes);
    }

    public record Changes(List<Runnable> values) {
        public Changes {
            values = List.copyOf(values);
        }

        public void apply() {
            this.values.forEach(Runnable::run);
        }
    }

}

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

import java.util.EnumSet;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.minecraft.world.entity.Entity;
import net.minecraft.client.player.ClientInput;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.Connection;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.raphimc.viabedrock.api.model.PlayerInputPermissions;
import net.raphimc.viabedrock.api.model.PlayerModeMessage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import net.minecraft.world.level.Level;
import net.raphimc.viabedrock.api.model.NativeActorMessage;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** Historical physics runs on the client thread. Other threads retain normal network and world behavior. */
public final class PhysicalReplayContext {

    private static final ThreadLocal<State> CURRENT = new ThreadLocal<>();
    // Actor and world lookups ask for the replay state on every read, and replay runs only briefly within a tick.
    private static final AtomicInteger ACTIVE = new AtomicInteger();
    private static final ThreadLocal<PhysicalStep> RECORDING = new ThreadLocal<>();

    private PhysicalReplayContext() {
    }

    public static Scope enter(final Level level, final Connection connection, final Set<Entity> predictedActors) {
        if (CURRENT.get() != null) {
            throw new IllegalStateException("Physical replay is already running");
        }
        CURRENT.set(new State(level, connection, predictedActors));
        ACTIVE.incrementAndGet();
        final AtomicBoolean open = new AtomicBoolean(true);
        return () -> {
            if (!open.getAndSet(false)) {
                return;
            }
            CURRENT.remove();
            ACTIVE.decrementAndGet();
        };
    }

    /** The replay state of this thread, without the thread-local lookup while no replay runs. */
    private static State current() {
        return ACTIVE.get() == 0 ? null : CURRENT.get();
    }

    public static boolean replaying() {
        return current() != null;
    }

    public static boolean predicts(final Entity actor) {
        final State state = current();
        return state != null && (state.step == null ? state.actors : state.step.predictedActors).contains(actor);
    }

    public static boolean recording() {
        return RECORDING.get() != null;
    }

    public static boolean suppressesNetwork(final Connection connection) {
        final State state = current();
        return state != null && state.connection == connection;
    }

    public static PlayerInputPermissions permissions(final PlayerInputPermissions live) {
        final State state = current();
        return state != null && state.permissions != null ? state.permissions : live;
    }

    public static void restorePermissions(final PlayerInputPermissions value) {
        CURRENT.get().permissions = value;
    }

    public static GameType gameMode(final GameType live) {
        final State state = current();
        return state != null && state.gameMode != null ? state.gameMode : live;
    }

    public static GameType gameMode(final Player player, final GameType live) {
        final State state = current();
        return state != null && state.gameMode != null && player == Minecraft.getInstance().player ? state.gameMode : live;
    }

    public static void restoreGameMode(final GameType value) {
        CURRENT.get().gameMode = value;
    }

    public static PlayerModeMessage.State playerMode(final PlayerModeMessage.State live) {
        final State state = current();
        return state != null && state.playerModeSet ? state.playerMode : live;
    }

    public static void restorePlayerMode(final PlayerModeMessage.State value) {
        final State state = current();
        state.playerMode = value;
        state.playerModeSet = true;
    }

    public static Entity camera(final Entity liveCamera) {
        final State state = current();
        return state != null && state.step != null ? state.step.camera : liveCamera;
    }

    public static void recordItemUse(final Entity actor, final PhysicalItemUse use) {
        final PhysicalStep recording = RECORDING.get();
        if (recording != null) {
            recording.itemUse.put(actor, use);
        }
    }

    public static PhysicalItemUse itemUse(final Entity actor) {
        final State state = current();
        if (state == null || state.step == null || !state.step.itemUse.containsKey(actor)) {
            throw new IllegalStateException("Historical physics requested unrecorded item-use input");
        }
        return state.step.itemUse.get(actor);
    }

    public static void recordFoodEligibility(final FoodData food) {
        final PhysicalStep recording = RECORDING.get();
        if (recording != null) {
            recording.foodEligibility.put(food, food.hasEnoughFood());
        }
    }

    public static boolean foodEligibility(final FoodData food, final boolean live) {
        final State state = current();
        if (state == null || state.step == null) {
            return live;
        }
        final Boolean eligible = state.step.foodEligibility.get(food);
        if (eligible == null) {
            throw new IllegalStateException("Historical physics requested unrecorded food eligibility");
        }
        return eligible;
    }

    public static ItemStack equipment(final LivingEntity actor, final EquipmentSlot slot) {
        final State state = current();
        if (state == null || state.step == null) {
            return null;
        }
        final var equipment = state.step.equipment.get(actor);
        return equipment == null ? null : equipment.get(slot).copy();
    }

    public static void frame(final long frame) {
        CURRENT.get().frame = frame;
    }

    public static long completedFrame(final long liveFrame) {
        final State state = current();
        return state == null ? liveFrame : state.frame - 1;
    }

    public static Long gameTime(final Level level) {
        final State state = current();
        return state != null && state.level == level && state.step != null ? state.step.gameTime : null;
    }

    public static NativeActorMessage.Snapshot actor(final UUID uuid, final Supplier<NativeActorMessage.Snapshot> live) {
        final State state = current();
        return state != null && state.metadata.containsKey(uuid) ? state.metadata.get(uuid) : live.get();
    }

    /** A later name or property update must not reset replayed flag words or scale. */
    static void changeActor(final UUID uuid, final NativeActorMessage.Snapshot previous, final NativeActorMessage.Snapshot next) {
        final var current = CURRENT.get().metadata.get(uuid);
        if (previous == null || next == null || current == null || current == previous
                || !current.lifetime().equals(next.lifetime()) || !previous.lifetime().equals(next.lifetime())) {
            actor(uuid, next);
            return;
        }
        final var flags = EnumSet.noneOf(ActorFlags.class);
        int changedWords = 0;
        for (ActorFlags flag : ActorFlags.values()) {
            if (previous.flags().contains(flag) != next.flags().contains(flag)) {
                changedWords |= 1 << (flag.getValue() / Long.SIZE);
            }
        }
        for (ActorFlags flag : ActorFlags.values()) {
            final boolean changed = (changedWords & (1 << (flag.getValue() / Long.SIZE))) != 0;
            if ((changed ? next : current).flags().contains(flag)) {
                flags.add(flag);
            }
        }
        actor(uuid, new NativeActorMessage.Snapshot(next.uuid(), next.lifetime(), next.localPlayer(), next.runtimeId(),
                next.identifier(), next.name(), previous.scale() == next.scale() ? current.scale() : next.scale(), flags,
                next.variant(), next.markVariant(), next.spellColor(), next.properties(), next.uniqueId(),
                next.targetId(), next.integerMetadata(), next.colors(), next.numericMetadata()));
    }

    public static void actor(final UUID uuid, final NativeActorMessage.Snapshot value) {
        CURRENT.get().metadata.put(uuid, value);
    }

    public static PhysicalCollisionCache collisions(final Entity actor) {
        final State state = current();
        if (state != null) {
            if (state.step == null || !state.step.predictedActors.contains(actor)) {
                return null;
            }
            return state.collisions.computeIfAbsent(actor, entity -> new PhysicalCollisionCache(
                    PhysicalCollisions.position(entity.position()), state.step.collisionInputs.get(entity)));
        }
        final PhysicalStep recording = RECORDING.get();
        if (recording == null || !recording.predictedActors.contains(actor)) {
            return null;
        }
        return recording.collisions.computeIfAbsent(actor, entity -> new PhysicalCollisionCache(PhysicalCollisions.position(entity.position()), null));
    }

    /** Gather this step's input before its controlled vehicle, then reuse it in the passenger tick. */
    public static boolean pollBeforeVehicle(final Entity vehicle, final ClientInput input, final Runnable livePoll) {
        final PhysicalStep step = inputStep();
        if (step == null || !step.predictedActors.contains(vehicle)) {
            return false;
        }
        if (step.earlyInputs.add(input)) {
            pollValue(input, livePoll);
        }
        return true;
    }

    public static void poll(final ClientInput input, final Runnable livePoll) {
        final PhysicalStep step = inputStep();
        if (step == null || !step.earlyInputs.remove(input)) {
            pollValue(input, livePoll);
        }
    }

    private static PhysicalStep inputStep() {
        final State state = current();
        return state != null ? state.step : RECORDING.get();
    }

    /** Keyboard steering changes the player's heading inside the input poll, before travel. */
    public static void applyInputRotation(final Runnable rotation) {
        final PhysicalStep recording = RECORDING.get();
        if (recording != null) {
            recording.inputRotation = rotation;
        }
        rotation.run();
    }

    private static void pollValue(final ClientInput input, final Runnable livePoll) {
        final State state = current();
        if (state != null) {
            if (state.step == null || state.poll >= state.step.inputs.size()) {
                throw new IllegalStateException("Historical physics requested an unrecorded input poll");
            }
            state.step.inputs.get(state.poll++).restore(input);
        } else {
            livePoll.run();
            final PhysicalStep recording = RECORDING.get();
            if (recording != null) {
                recording.inputs.add(new Poll(PhysicalInput.capture(input), recording.inputRotation));
                recording.inputRotation = null;
            }
        }
    }

    private record Poll(PhysicalInput input, Runnable rotation) {
        void restore(final ClientInput target) {
            this.input.restore(target);
            if (this.rotation != null) {
                this.rotation.run();
            }
        }
    }

    public static final class PhysicalStep {
        private final long gameTime;
        private final Runnable run;
        private final Runnable historical;
        private final Set<Entity> predictedActors;
        private final Entity camera;
        private final Map<Entity, PhysicalItemUse> itemUse = new IdentityHashMap<>();
        private final Map<FoodData, Boolean> foodEligibility = new IdentityHashMap<>();
        private final Map<LivingEntity, Map<EquipmentSlot, ItemStack>> equipment = new IdentityHashMap<>();
        private Runnable inputRotation;
        private final List<Poll> inputs = new ArrayList<>();
        private final Set<ClientInput> earlyInputs = Collections.newSetFromMap(new IdentityHashMap<>());
        private final Map<Entity, PhysicalCollisionCache.Snapshot> collisionInputs = new IdentityHashMap<>();
        private final Map<Entity, PhysicalCollisionCache> collisions = new IdentityHashMap<>();

        public PhysicalStep(final long gameTime, final Set<Entity> predictedActors, final Entity camera,
                            final Iterable<Entity> actors, final Runnable run) {
            this(gameTime, predictedActors, camera, actors, run, run);
        }

        public PhysicalStep(final long gameTime, final Set<Entity> predictedActors, final Entity camera,
                            final Iterable<Entity> actors, final Runnable run, final Runnable historical) {
            this.gameTime = gameTime;
            this.run = run;
            this.historical = historical;
            final Set<Entity> owned = Collections.newSetFromMap(new IdentityHashMap<>());
            owned.addAll(predictedActors);
            this.predictedActors = Collections.unmodifiableSet(owned);
            this.camera = camera;
            actors.forEach(actor -> {
                if (!(actor instanceof LivingEntity living)) {
                    return;
                }
                final Map<EquipmentSlot, ItemStack> equipment = new EnumMap<>(EquipmentSlot.class);
                for (EquipmentSlot slot : EquipmentSlot.values()) {
                    equipment.put(slot, living.getItemBySlot(slot).copy());
                }
                this.equipment.put(living, equipment);
            });
        }

        public void record() {
            final PhysicalStep previous = RECORDING.get();
            RECORDING.set(this);
            try {
                this.run.run();
            } finally {
                this.earlyInputs.clear();
                this.collisions.forEach((actor, cache) -> this.collisionInputs.put(actor, cache.snapshot()));
                this.collisions.clear();
                if (previous == null) {
                    RECORDING.remove();
                } else {
                    RECORDING.set(previous);
                }
            }
        }

        public void replay() {
            final State state = current();
            state.step = this;
            state.poll = 0;
            state.collisions.clear();
            try {
                this.historical.run();
                if (state.poll != this.inputs.size()) {
                    throw new IllegalStateException("Historical physics skipped a recorded input poll");
                }
            } finally {
                this.earlyInputs.clear();
                state.step = null;
                state.poll = 0;
                state.collisions.clear();
            }
        }
    }

    public interface Scope extends AutoCloseable {
        @Override
        void close();
    }

    private static final class State {
        private final Level level;
        private final Connection connection;
        private final Set<Entity> actors;
        private final Map<UUID, NativeActorMessage.Snapshot> metadata = new HashMap<>();
        private PlayerInputPermissions permissions;
        private GameType gameMode;
        private PlayerModeMessage.State playerMode;
        private boolean playerModeSet;
        private long frame = -1;
        private PhysicalStep step;
        private final Map<Entity, PhysicalCollisionCache> collisions = new IdentityHashMap<>();
        private int poll;

        private State(final Level level, final Connection connection, final Set<Entity> actors) {
            this.level = level;
            this.connection = connection;
            this.actors = actors;
        }
    }

}

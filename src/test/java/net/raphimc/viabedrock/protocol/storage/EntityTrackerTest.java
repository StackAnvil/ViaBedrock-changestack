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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import net.raphimc.viabedrock.api.model.PlayerInputPermissions;
import net.raphimc.viabedrock.api.model.entity.AbstractHorseEntity;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.model.entity.PlayerEntity;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ActorLinkType;
import net.raphimc.viabedrock.protocol.data.enums.java.InputFlag;
import net.raphimc.viabedrock.protocol.model.EntityAttribute;
import net.raphimc.viabedrock.protocol.model.EntityLink;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class EntityTrackerTest {

    @Test
    void removesDespawnedPassengersFromVehicles() {
        final UserConnection user = user();
        final EntityTracker tracker = new EntityTracker(user);
        final Entity vehicle = tracker.addEntity(10, 100, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        final Entity removed = tracker.addEntity(11, 101, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        final Entity remaining = tracker.addEntity(12, 102, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        vehicle.addPassenger(removed.uniqueId());
        vehicle.addPassenger(remaining.uniqueId());

        tracker.removeEntity(removed);

        assertEquals(List.of(remaining.uniqueId()), vehicle.passengers());
        assertEquals(List.of(remaining), tracker.getTrackedPassengers(vehicle));
    }

    @Test
    void mountingDescendantKeepsTheOriginalRideAndSendsNoPassengerChanges() {
        final EntityTracker tracker = new EntityTracker(user());
        final Entity vehicle = tracker.addEntity(10, 100, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        final Entity rider = tracker.addEntity(11, 101, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        final Entity child = tracker.addEntity(12, 102, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        final Entity grandchild = tracker.addEntity(13, 103, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        tracker.applyEntityLink(link(vehicle.uniqueId(), rider.uniqueId(), ActorLinkType.Riding));
        tracker.applyEntityLink(link(rider.uniqueId(), child.uniqueId(), ActorLinkType.Riding));
        tracker.applyEntityLink(link(child.uniqueId(), grandchild.uniqueId(), ActorLinkType.Riding));
        tracker.drainPassengerUpdates();

        tracker.applyEntityLink(link(grandchild.uniqueId(), rider.uniqueId(), ActorLinkType.Riding));

        assertEquals(vehicle.runtimeId(), rider.mountEntityRuntimeId());
        assertEquals(List.of(rider), tracker.getTrackedPassengers(vehicle));
        assertEquals(List.of(child), tracker.getTrackedPassengers(rider));
        assertEquals(List.of(grandchild), tracker.getTrackedPassengers(child));
        assertTrue(grandchild.passengers().isEmpty());
        assertTrue(tracker.drainPassengerUpdates().isEmpty());
    }

    @Test
    void unlinkRemovesStaleUniqueIdWithoutLivePassenger() {
        final EntityTracker tracker = new EntityTracker(user());
        final Entity vehicle = tracker.addEntity(10, 100, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        final Entity remaining = tracker.addEntity(12, 102, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        vehicle.addPassenger(11);
        vehicle.addPassenger(remaining.uniqueId());

        tracker.applyEntityLink(link(vehicle.uniqueId(), 11, ActorLinkType.None));

        assertEquals(List.of(remaining.uniqueId()), vehicle.passengers());
        assertEquals(List.of(remaining), tracker.getTrackedPassengers(vehicle));
        assertEquals(List.of(vehicle), tracker.drainPassengerUpdates());
    }

    @Test
    void prunesUnknownPassengersBeforeEncodingPassengers() {
        final EntityTracker tracker = new EntityTracker(user());
        final Entity vehicle = tracker.addEntity(10, 100, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        final Entity passenger = tracker.addEntity(11, 101, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        vehicle.addPassenger(99);
        vehicle.addPassenger(passenger.uniqueId());

        assertEquals(List.of(passenger), tracker.getTrackedPassengers(vehicle));
        assertEquals(List.of(passenger.uniqueId()), vehicle.passengers());
    }

    @Test
    void removingVehicleClearsLocalMountState() {
        final UserConnection user = user();
        final EntityTracker tracker = new EntityTracker(user);
        final ClientPlayerEntity player = new ClientPlayerEntity(user, 1, UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0));
        tracker.addEntity(player, false);
        final Entity vehicle = tracker.addEntity(10, 100, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        vehicle.setPosition(new Position3f(12F, 64F, 8F));
        player.setPosition(new Position3f(0F, 65.62001F, 0F));
        player.setMountEntityRuntimeId(vehicle.runtimeId());
        vehicle.addPassenger(player.uniqueId());

        tracker.removeEntity(vehicle);

        assertEquals(-1, player.mountEntityRuntimeId());
        assertEquals(new Position3f(12F, 65.62001F, 8F), player.position());
        assertSame(player, tracker.getEntityByUid(player.uniqueId()));
    }

    @Test
    void serverUnlinkWithoutAnExitKeepsThePositionTheServerSentBeforeIt() {
        // Native happy ghast unlink: MovePlayer put the rider on the ghast's back, then the unlink kept it there.
        final UserConnection user = user();
        final EntityTracker tracker = new EntityTracker(user);
        final ClientPlayerEntity player = new ClientPlayerEntity(user, 1, UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0));
        tracker.addEntity(player, false);
        final Entity ghast = tracker.addEntity(10, 100, "minecraft:happy_ghast", EntityTypes26_4.HAPPY_GHAST);
        ghast.setPosition(new Position3f(60.5F, 101F, 44.5F));
        player.setMountEntityRuntimeId(ghast.runtimeId());
        ghast.addPassenger(player.uniqueId());
        player.setPosition(new Position3f(60.5F, 108.265F, 44.5F));

        player.leaveVehicleOnUnlink(ghast);

        assertEquals(-1, player.mountEntityRuntimeId());
        assertEquals(new Position3f(60.5F, 108.265F, 44.5F), player.position());
    }

    @Test
    void nonPlayerRidersRetainTheirArrivalOrder() {
        final EntityTracker tracker = new EntityTracker(user());
        final Entity vehicle = tracker.addEntity(10, 100, EntityTypes26_4.OAK_BOAT.identifier(), EntityTypes26_4.OAK_BOAT);
        tracker.addEntity(11, 101, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        tracker.addEntity(12, 102, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);

        tracker.applyEntityLink(link(10, 11, ActorLinkType.Passenger));
        tracker.applyEntityLink(link(10, 12, ActorLinkType.Riding));
        tracker.applyEntityLink(link(10, 12, ActorLinkType.Riding));

        assertEquals(List.of(11L, 12L), vehicle.passengers());
    }

    @Test
    void linksReceivedWithSpawnSurviveUntilBothEntitiesExist() {
        final EntityTracker tracker = new EntityTracker(user());
        final Entity vehicle = tracker.addEntity(10, 100, EntityTypes26_4.OAK_BOAT.identifier(), EntityTypes26_4.OAK_BOAT);

        tracker.applyEntityLink(link(10, 11, ActorLinkType.Riding));
        final Entity passenger = tracker.addEntity(11, 101, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);

        assertEquals(vehicle.runtimeId(), passenger.mountEntityRuntimeId());
        assertEquals(List.of(11L), vehicle.passengers());
        tracker.applyEntityLink(link(10, 11, ActorLinkType.None));
        assertEquals(List.of(), vehicle.passengers());
        assertEquals(-1, passenger.mountEntityRuntimeId());
    }

    @Test
    void lateVehicleSpawnCannotOverrideTheCurrentMount() {
        final EntityTracker tracker = new EntityTracker(user());
        final Entity passenger = tracker.addEntity(11, 101, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        final Entity current = tracker.addEntity(12, 102, EntityTypes26_4.OAK_BOAT.identifier(), EntityTypes26_4.OAK_BOAT);
        tracker.applyEntityLink(link(10, 11, ActorLinkType.Riding));
        tracker.applyEntityLink(link(12, 11, ActorLinkType.Riding));
        assertEquals(List.of(current), tracker.drainPassengerUpdates());

        final Entity late = tracker.addEntity(10, 100, EntityTypes26_4.OAK_BOAT.identifier(), EntityTypes26_4.OAK_BOAT);
        assertEquals(current.runtimeId(), passenger.mountEntityRuntimeId());
        assertEquals(List.of(11L), current.passengers());
        assertTrue(late.passengers().isEmpty());
        assertTrue(tracker.drainPassengerUpdates().isEmpty());
    }

    @Test
    void unlinkForAnOldVehiclePreservesTheNewPendingRide() {
        final EntityTracker tracker = new EntityTracker(user());
        tracker.applyEntityLink(link(10, 11, ActorLinkType.Riding));
        tracker.applyEntityLink(link(12, 11, ActorLinkType.Riding));
        tracker.applyEntityLink(link(10, 11, ActorLinkType.None));
        final Entity passenger = tracker.addEntity(11, 101, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        final Entity current = tracker.addEntity(12, 102, EntityTypes26_4.OAK_BOAT.identifier(), EntityTypes26_4.OAK_BOAT);

        assertEquals(current.runtimeId(), passenger.mountEntityRuntimeId());
        assertEquals(List.of(11L), current.passengers());
    }

    @Test
    void removalBeforeSpawnDiscardsOnlyLinksInvolvingTheRemovedActor() {
        final EntityTracker tracker = new EntityTracker(user());
        tracker.applyEntityLink(link(10, 11, ActorLinkType.Riding));
        tracker.applyEntityLink(link(11, 12, ActorLinkType.Riding));
        tracker.applyEntityLink(link(10, 13, ActorLinkType.Riding));
        tracker.discardPendingLinks(11);

        final Entity vehicle = tracker.addEntity(10, 100, EntityTypes26_4.OAK_BOAT.identifier(), EntityTypes26_4.OAK_BOAT);
        final Entity replacement = tracker.addEntity(11, 101, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        final Entity formerRider = tracker.addEntity(12, 102, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        tracker.addEntity(13, 103, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);

        assertEquals(-1, replacement.mountEntityRuntimeId());
        assertEquals(-1, formerRider.mountEntityRuntimeId());
        assertEquals(List.of(13L), vehicle.passengers());
    }

    @Test
    void movingRemotePassengerClearsPreviousVehicleAndDespawnedMount() {
        final EntityTracker tracker = new EntityTracker(user());
        final Entity first = tracker.addEntity(10, 100, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        final Entity second = tracker.addEntity(20, 200, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        final Entity passenger = tracker.addEntity(11, 101, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        tracker.applyEntityLink(link(10, 11, ActorLinkType.Riding));
        tracker.applyEntityLink(link(20, 11, ActorLinkType.Riding));
        tracker.applyEntityLink(link(10, 11, ActorLinkType.None));
        assertEquals(List.of(), first.passengers());
        assertEquals(second.runtimeId(), passenger.mountEntityRuntimeId());
        tracker.removeEntity(second);
        assertEquals(-1, passenger.mountEntityRuntimeId());
    }

    @Test
    void staleVehicleUnlinkCannotTeleportPlayerOffReplacementMount() {
        final UserConnection user = user();
        final EntityTracker tracker = new EntityTracker(user);
        final int[] corrections = {0};
        final ClientPlayerEntity player = new ClientPlayerEntity(user, 1, UUID.randomUUID(),
                new PlayerAbilities(1, (byte) 0, (byte) 0)) {
            @Override
            public void scheduleDismountPositionCorrection() {
                corrections[0]++;
            }
        };
        tracker.addEntity(player, false);
        final Entity first = tracker.addEntity(10, 100, EntityTypes26_4.OAK_BOAT.identifier(), EntityTypes26_4.OAK_BOAT);
        final Entity second = tracker.addEntity(20, 200, EntityTypes26_4.OAK_BOAT.identifier(), EntityTypes26_4.OAK_BOAT);
        second.setPosition(new Position3f(12F, 64F, 8F));
        final Position3f position = new Position3f(3F, 75F, 4F);
        player.setPosition(position);
        tracker.applyEntityLink(link(first.uniqueId(), player.uniqueId(), ActorLinkType.Riding));
        tracker.applyEntityLink(link(second.uniqueId(), player.uniqueId(), ActorLinkType.Riding));
        tracker.drainPassengerUpdates();

        tracker.applyEntityLink(link(first.uniqueId(), player.uniqueId(), ActorLinkType.None));

        assertEquals(second.runtimeId(), player.mountEntityRuntimeId());
        assertEquals(position, player.position());
        assertEquals(0, corrections[0]);
        assertEquals(List.of(), tracker.drainPassengerUpdates());

        tracker.applyEntityLink(link(second.uniqueId(), player.uniqueId(), ActorLinkType.None));
        tracker.applyEntityLink(link(second.uniqueId(), player.uniqueId(), ActorLinkType.None));
        assertEquals(-1, player.mountEntityRuntimeId());
        assertEquals(1, corrections[0]);
        assertEquals(List.of(), second.passengers());
    }

    @Test
    void serverUnlinkReportsTheNativeExitOnceAndPlacesThePlayerThere() {
        final UserConnection user = user();
        final EntityTracker tracker = new EntityTracker(user);
        final Position3f exit = new Position3f(50.5F, 101F, 52.5F);
        final List<Position3f> requests = new ArrayList<>();
        final ClientPlayerEntity player = new ClientPlayerEntity(user, 1, UUID.randomUUID(),
                new PlayerAbilities(1, (byte) 0, (byte) 0)) {
            @Override
            protected Position3f dismountExit(final Entity vehicle) {
                return exit;
            }

            @Override
            protected void sendDismountRequest(final Position3f eye) {
                requests.add(eye);
            }

            @Override
            public void scheduleDismountPositionCorrection() {
            }
        };
        tracker.addEntity(player, false);
        final Entity boat = tracker.addEntity(10, 100, EntityTypes26_4.OAK_BOAT.identifier(), EntityTypes26_4.OAK_BOAT);
        boat.setPosition(new Position3f(50.5F, 101.375F, 53.5F));
        tracker.applyEntityLink(link(boat.uniqueId(), player.uniqueId(), ActorLinkType.Riding));

        // Native 1.26.60.5 answers a server unlink with its own stop-riding interact that carries the exit.
        tracker.applyEntityLink(link(boat.uniqueId(), player.uniqueId(), ActorLinkType.None));

        assertEquals(List.of(new Position3f(50.5F, 102.62101F, 52.5F)), requests);
        assertEquals(new Position3f(50.5F, 102.62001F, 52.5F), player.position());
        assertEquals(requests.getFirst(), player.takeDismountInputPosition());
        assertEquals(player.position(), player.takeDismountInputPosition());
        assertEquals(-1, player.mountEntityRuntimeId());
    }

    @Test
    void serverUnlinkSearchesFromTheSeatThePlayerHeldAheadOfMobRider() {
        final UserConnection user = user();
        final EntityTracker tracker = new EntityTracker(user);
        final List<Position3f> requests = new ArrayList<>();
        final ClientPlayerEntity player = new ClientPlayerEntity(user, 1, UUID.randomUUID(),
                new PlayerAbilities(1, (byte) 0, (byte) 0)) {
            @Override
            protected Position3f dismountExit(final Entity vehicle) {
                return this.dismountSeat(vehicle);
            }

            @Override
            protected void sendDismountRequest(final Position3f eye) {
                requests.add(eye);
            }

            @Override
            public void scheduleDismountPositionCorrection() {
            }
        };
        tracker.addEntity(player, false);
        final Entity boat = tracker.addEntity(10, 100, "minecraft:boat", EntityTypes26_4.OAK_BOAT);
        boat.setPosition(new Position3f(60.5F, 101.375F, 87.5F));
        boat.setRotation(new Position3f(0F, 90F, 0F));
        final Entity villager = tracker.addEntity(11, 101, EntityTypes26_4.VILLAGER.identifier(), EntityTypes26_4.VILLAGER);
        tracker.applyEntityLink(link(boat.uniqueId(), villager.uniqueId(), ActorLinkType.Riding));
        tracker.applyEntityLink(link(boat.uniqueId(), player.uniqueId(), ActorLinkType.Passenger));

        // Native 1.26.60.5 left this boat one block from the 0.2 seat (z 86.7), where the server kept it; the -0.6 seat gave 85.9.
        tracker.applyEntityLink(link(boat.uniqueId(), player.uniqueId(), ActorLinkType.None));

        assertEquals(List.of(new Position3f(60.5F, 101.375F + player.eyeOffset() + 0.001F, 87.7F)), requests);
        assertEquals(List.of(villager.uniqueId()), boat.passengers());
    }

    private static EntityTracker dismountTracker(final List<Position3f> requests) {
        final Object[] storages = new Object[2];
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> method.getName().equals("get")
                        ? args[0] == PlayerInputStorage.class ? storages[0] : args[0] == EntityTracker.class ? storages[1] : null
                        : null);
        storages[0] = new PlayerInputStorage(user);
        final EntityTracker tracker = new EntityTracker(user);
        storages[1] = tracker;
        final ClientPlayerEntity player = new ClientPlayerEntity(user, 1, UUID.randomUUID(),
                new PlayerAbilities(1, (byte) 0, (byte) 0)) {
            @Override
            protected Position3f dismountExit(final Entity vehicle) {
                return vehicle.javaPosition().add(-0.2F, 0F, -1F);
            }

            @Override
            protected void sendDismountRequest(final Position3f eye) {
                requests.add(eye);
            }

            @Override
            public void scheduleDismountPositionCorrection() {
            }
        };
        tracker.addEntity(player, false);
        return tracker;
    }

    @Test
    void horseWithoutJumpStrengthUsesJumpPermissionForJumpExit() {
        final List<Position3f> requests = new ArrayList<>();
        final EntityTracker tracker = dismountTracker(requests);
        final ClientPlayerEntity player = tracker.getClientPlayer();
        final AbstractHorseEntity horse = (AbstractHorseEntity) tracker.addEntity(10, 100, EntityTypes26_4.HORSE.identifier(), EntityTypes26_4.HORSE);
        horse.setPosition(new Position3f(50.5F, 101F, 53.5F));
        tracker.applyEntityLink(link(horse.uniqueId(), player.uniqueId(), ActorLinkType.Riding));
        player.setInputFlags(EnumSet.of(InputFlag.JUMP));
        final PlayerInputStorage input = player.user().get(PlayerInputStorage.class);
        input.setPermissions(new PlayerInputPermissions(PlayerInputPermissions.Control.JUMP.mask()));
        assertFalse(player.handleHorseJumpExit(horse, () -> fail("Blocked jump sent mounted input")));
        assertEquals(horse.runtimeId(), player.mountEntityRuntimeId());
        assertTrue(requests.isEmpty());

        input.setPermissions(new PlayerInputPermissions(PlayerInputPermissions.Control.DISMOUNT.mask()));
        assertTrue(player.handleHorseJumpExit(horse, () -> assertTrue(requests.isEmpty())));
        assertEquals(-1, player.mountEntityRuntimeId());
        assertTrue(horse.passengers().isEmpty());
        tracker.applyEntityLink(link(horse.uniqueId(), player.uniqueId(), ActorLinkType.None));
        assertEquals(1, requests.size());
    }

    @Test
    void serverJumpStrengthKeepsTheRiderMounted() {
        final List<Position3f> requests = new ArrayList<>();
        final EntityTracker tracker = dismountTracker(requests);
        final ClientPlayerEntity player = tracker.getClientPlayer();
        final AbstractHorseEntity horse = (AbstractHorseEntity) tracker.addEntity(10, 100, EntityTypes26_4.HORSE.identifier(), EntityTypes26_4.HORSE);
        tracker.applyEntityLink(link(horse.uniqueId(), player.uniqueId(), ActorLinkType.Riding));
        player.setInputFlags(EnumSet.of(InputFlag.JUMP));
        horse.attributes().put("minecraft:horse.jump_strength", new EntityAttribute("minecraft:horse.jump_strength", 0.7F, 0F, 2F));
        assertFalse(player.handleHorseJumpExit(horse, () -> fail("Normal jump must use the mounted input path")));
        assertTrue(requests.isEmpty());
        assertFalse(player.isLeavingVehicle());
    }

    @Test
    void sneakPressLeavesOnItsOwnTickWithoutBecomingSneakInput() {
        final List<Position3f> requests = new ArrayList<>();
        final EntityTracker tracker = dismountTracker(requests);
        final ClientPlayerEntity player = tracker.getClientPlayer();
        final Entity horse = tracker.addEntity(10, 100, EntityTypes26_4.HORSE.identifier(), EntityTypes26_4.HORSE);
        horse.setPosition(new Position3f(50.5F, 101F, 53.5F));
        tracker.applyEntityLink(link(horse.uniqueId(), player.uniqueId(), ActorLinkType.Riding));
        final Position3f eye = new Position3f(50.3F, 102.62001F, 52.5F);

        // Native 1.26.60.5 sends the interact on the press tick, and that tick's input already stands at the exit.
        player.setInputFlags(EnumSet.of(InputFlag.SHIFT));
        assertTrue(player.dismountOnSneakPress(true));
        assertEquals(List.of(eye.add(0F, 0.001F, 0F)), requests);
        assertTrue(player.isLeavingVehicle());
        assertEquals(requests.getFirst(), player.position());

        // The held key stays the dismount press after the unlink, through the tick that releases it.
        tracker.applyEntityLink(link(horse.uniqueId(), player.uniqueId(), ActorLinkType.None));
        assertFalse(player.isLeavingVehicle());
        assertTrue(player.dismountOnSneakPress(true));
        player.setInputFlags(EnumSet.noneOf(InputFlag.class));
        assertTrue(player.dismountOnSneakPress(false));
        assertFalse(player.dismountOnSneakPress(false));
        assertEquals(List.of(eye.add(0F, 0.001F, 0F)), requests);
        assertEquals(eye, player.position());
    }

    @Test
    void switchingMountsDiscardsTheFirstMountsPendingExit() {
        final List<Position3f> requests = new ArrayList<>();
        final EntityTracker tracker = dismountTracker(requests);
        final ClientPlayerEntity player = tracker.getClientPlayer();
        final Entity first = tracker.addEntity(10, 100, EntityTypes26_4.HORSE.identifier(), EntityTypes26_4.HORSE);
        final Entity second = tracker.addEntity(11, 101, EntityTypes26_4.HORSE.identifier(), EntityTypes26_4.HORSE);
        first.setPosition(new Position3f(50.5F, 101F, 53.5F));
        second.setPosition(new Position3f(80.5F, 102F, 13.5F));
        tracker.applyEntityLink(link(first.uniqueId(), player.uniqueId(), ActorLinkType.Riding));
        player.setInputFlags(EnumSet.of(InputFlag.SHIFT));
        player.dismountOnSneakPress(true);
        tracker.applyEntityLink(link(first.uniqueId(), player.uniqueId(), ActorLinkType.Riding));
        assertTrue(player.isLeavingVehicle());

        tracker.applyEntityLink(link(second.uniqueId(), player.uniqueId(), ActorLinkType.Riding));
        tracker.applyEntityLink(link(first.uniqueId(), player.uniqueId(), ActorLinkType.None));
        assertFalse(player.isLeavingVehicle());
        assertEquals(second.runtimeId(), player.mountEntityRuntimeId());
        player.dismountOnSneakPress(true);
        assertEquals(1, requests.size());

        tracker.applyEntityLink(link(second.uniqueId(), player.uniqueId(), ActorLinkType.None));
        assertEquals(2, requests.size());
        assertEquals(new Position3f(80.3F, 102F + player.eyeOffset(), 12.5F), player.position());
        assertEquals(player.position().add(0F, 0.001F, 0F), requests.getLast());
    }

    @Test
    void repeatedRiderLinkPreservesExistingSeatOwnership() {
        final UserConnection user = user();
        final EntityTracker tracker = new EntityTracker(user);
        final Entity vehicle = tracker.addEntity(10, 100, EntityTypes26_4.OAK_BOAT.identifier(), EntityTypes26_4.OAK_BOAT);
        final Entity first = actor(tracker, user, 11, false);
        final Entity second = actor(tracker, user, 12, true);
        vehicle.addPassenger(first.uniqueId());
        vehicle.addPassenger(second.uniqueId());
        first.setMountEntityRuntimeId(vehicle.runtimeId());
        second.setMountEntityRuntimeId(vehicle.runtimeId());

        tracker.applyEntityLink(link(10, 12, ActorLinkType.Riding));

        assertEquals(List.of(first.uniqueId(), second.uniqueId()), vehicle.passengers());
        assertEquals(vehicle.runtimeId(), first.mountEntityRuntimeId());
        assertEquals(vehicle.runtimeId(), second.mountEntityRuntimeId());
        assertEquals(List.of(), tracker.drainPassengerUpdates());
    }

    @Test
    void unknownRoleCannotCreateOrReplacePendingMembership() {
        final EntityTracker tracker = new EntityTracker(user());
        final Entity vehicle = tracker.addEntity(10, 100, EntityTypes26_4.OAK_BOAT.identifier(), EntityTypes26_4.OAK_BOAT);
        tracker.applyEntityLink(link(10, 11, ActorLinkType.Riding));
        tracker.applyEntityLink(link(10, 11, null));
        tracker.applyEntityLink(link(10, 12, null));

        final Entity rider = tracker.addEntity(11, 101, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        final Entity unrelated = tracker.addEntity(12, 102, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        tracker.drainPassengerUpdates();
        tracker.applyEntityLink(link(10, 12, null));

        assertEquals(List.of(rider.uniqueId()), vehicle.passengers());
        assertEquals(vehicle.runtimeId(), rider.mountEntityRuntimeId());
        assertEquals(-1, unrelated.mountEntityRuntimeId());
        assertEquals(List.of(), tracker.drainPassengerUpdates());
    }

    @Test
    void matchesNativeResolvedMembershipDecisions() throws IOException {
        final String fixture = System.getenv("STACKANVIL_NATIVE_ENTITY_LINKS");
        assumeTrue(fixture != null);
        final List<String> cases = Files.readAllLines(Path.of(fixture));
        int compared = 0;
        for (final String line : cases.subList(1, cases.size())) {
            final String[] sample = line.split("\t");
            final EntityTracker tracker = new EntityTracker(user());
            final Entity vehicle = tracker.addEntity(101, 1001, EntityTypes26_4.OAK_BOAT.identifier(), EntityTypes26_4.OAK_BOAT);
            final Entity passenger = tracker.addEntity(202, 2002, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
            final boolean member = Integer.parseInt(sample[0]) != 0;
            if (member) {
                vehicle.addPassenger(passenger.uniqueId());
                passenger.setMountEntityRuntimeId(vehicle.runtimeId());
            }
            final boolean added = Integer.parseInt(sample[4]) != 0;
            final boolean removed = Integer.parseInt(sample[5]) != 0;

            tracker.applyEntityLink(new EntityLink(vehicle.uniqueId(), passenger.uniqueId(),
                    ActorLinkType.getByValue(Integer.parseInt(sample[1])), Integer.parseInt(sample[2]) != 0,
                    Integer.parseInt(sample[3]) != 0, 1.25F));

            final boolean retained = added || member && !removed;
            assertEquals(retained ? List.of(passenger.uniqueId()) : List.of(), vehicle.passengers());
            assertEquals(retained ? vehicle.runtimeId() : -1, passenger.mountEntityRuntimeId());
            assertEquals(added || removed ? List.of(vehicle) : List.of(), tracker.drainPassengerUpdates());
            compared++;
        }
        assertEquals(40, compared);
    }

    @Test
    void playerPrecedesNonPlayerWithoutReplacingAnExistingPlayer() {
        final UserConnection user = user();
        final EntityTracker tracker = new EntityTracker(user);
        final Entity vehicle = tracker.addEntity(10, 100, EntityTypes26_4.OAK_BOAT.identifier(), EntityTypes26_4.OAK_BOAT);
        actor(tracker, user, 11, false);
        actor(tracker, user, 12, true);
        actor(tracker, user, 13, true);
        tracker.applyEntityLink(link(10, 11, ActorLinkType.Passenger));
        tracker.applyEntityLink(link(10, 12, ActorLinkType.Passenger));
        assertEquals(List.of(12L, 11L), vehicle.passengers());

        tracker.applyEntityLink(link(10, 13, ActorLinkType.Riding));

        assertEquals(List.of(12L, 11L, 13L), vehicle.passengers());
    }

    @Test
    void selfMountCannotBecomePendingOrResolvedMembership() {
        final EntityTracker tracker = new EntityTracker(user());
        tracker.applyEntityLink(link(10, 10, ActorLinkType.Riding));
        final Entity actor = tracker.addEntity(10, 100, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
        tracker.applyEntityLink(link(10, 10, ActorLinkType.Passenger));

        assertEquals(List.of(), actor.passengers());
        assertEquals(-1, actor.mountEntityRuntimeId());
        assertEquals(List.of(), tracker.drainPassengerUpdates());
    }

    @Test
    void matchesNativeSeatInsertionsForBothLinkRoles() throws IOException {
        final String fixture = System.getenv("STACKANVIL_NATIVE_SEAT_INSERTIONS");
        assumeTrue(fixture != null);
        final List<String> cases = Files.readAllLines(Path.of(fixture));
        int compared = 0;
        for (final String line : cases.subList(1, cases.size())) {
            final String[] sample = line.split("\t");
            for (final ActorLinkType role : List.of(ActorLinkType.Riding, ActorLinkType.Passenger)) {
                final UserConnection user = user();
                final EntityTracker tracker = new EntityTracker(user);
                final Entity vehicle = tracker.addEntity(101, 1101, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
                final Entity passenger = actor(tracker, user, 202, Integer.parseInt(sample[0]) != 0);
                final List<Long> expected = new ArrayList<>();
                for (int i = 0; i < Integer.parseInt(sample[3]); i++) {
                    final long id = 203L + i;
                    expected.add(id);
                    if (Integer.parseInt(sample[2]) != 0) {
                        actor(tracker, user, id, i == 0 && Integer.parseInt(sample[1]) != 0);
                    }
                    vehicle.addPassenger(id);
                }
                expected.add(Integer.parseInt(sample[4]), passenger.uniqueId());

                tracker.applyEntityLink(link(vehicle.uniqueId(), passenger.uniqueId(), role));

                assertEquals(expected, vehicle.passengers());
                assertEquals(vehicle.runtimeId(), passenger.mountEntityRuntimeId());
                assertEquals(List.of(vehicle), tracker.drainPassengerUpdates());
                compared++;
            }
        }
        assertEquals(448, compared);
    }

    private static Entity actor(final EntityTracker tracker, final UserConnection user, final long id, final boolean player) {
        return player ? tracker.addEntity(new PlayerEntity(user, id + 1000, tracker.getNextJavaEntityId(), UUID.randomUUID(),
                new PlayerAbilities(id, (byte) 0, (byte) 0)), false)
                : tracker.addEntity(id, id + 1000, EntityTypes26_4.PIG.identifier(), EntityTypes26_4.PIG);
    }

    private static EntityLink link(final long vehicle, final long passenger, final ActorLinkType type) {
        return new EntityLink(vehicle, passenger, type, false, false, 0F);
    }

    private static UserConnection user() {
        return (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> null);
    }

}

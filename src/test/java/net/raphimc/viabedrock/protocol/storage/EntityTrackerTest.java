/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_3;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ActorLinkType;
import net.raphimc.viabedrock.protocol.model.EntityLink;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class EntityTrackerTest {

    @Test
    void removesDespawnedPassengersFromVehicles() {
        final UserConnection user = user();
        final EntityTracker tracker = new EntityTracker(user);
        final Entity vehicle = tracker.addEntity(10, 100, EntityTypes26_3.PIG.identifier(), EntityTypes26_3.PIG);
        final Entity removed = tracker.addEntity(11, 101, EntityTypes26_3.PIG.identifier(), EntityTypes26_3.PIG);
        final Entity remaining = tracker.addEntity(12, 102, EntityTypes26_3.PIG.identifier(), EntityTypes26_3.PIG);
        vehicle.addPassenger(removed.uniqueId());
        vehicle.addPassenger(remaining.uniqueId());

        tracker.removeEntity(removed);

        assertEquals(List.of(remaining.uniqueId()), vehicle.passengers());
        assertEquals(List.of(remaining), tracker.getTrackedPassengers(vehicle));
    }

    @Test
    void prunesUnknownPassengersBeforeEncodingPassengers() {
        final EntityTracker tracker = new EntityTracker(user());
        final Entity vehicle = tracker.addEntity(10, 100, EntityTypes26_3.PIG.identifier(), EntityTypes26_3.PIG);
        final Entity passenger = tracker.addEntity(11, 101, EntityTypes26_3.PIG.identifier(), EntityTypes26_3.PIG);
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
        final Entity vehicle = tracker.addEntity(10, 100, EntityTypes26_3.PIG.identifier(), EntityTypes26_3.PIG);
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
    void riderPrecedesPassengerRegardlessOfLinkArrivalOrder() {
        final EntityTracker tracker = new EntityTracker(user());
        final Entity vehicle = tracker.addEntity(10, 100, EntityTypes26_3.OAK_BOAT.identifier(), EntityTypes26_3.OAK_BOAT);
        tracker.addEntity(11, 101, EntityTypes26_3.PIG.identifier(), EntityTypes26_3.PIG);
        tracker.addEntity(12, 102, EntityTypes26_3.PIG.identifier(), EntityTypes26_3.PIG);

        tracker.applyEntityLink(link(10, 11, ActorLinkType.Passenger));
        tracker.applyEntityLink(link(10, 12, ActorLinkType.Riding));
        tracker.applyEntityLink(link(10, 12, ActorLinkType.Riding));

        assertEquals(List.of(12L, 11L), vehicle.passengers());
    }

    @Test
    void linksReceivedWithSpawnSurviveUntilBothEntitiesExist() {
        final EntityTracker tracker = new EntityTracker(user());
        final Entity vehicle = tracker.addEntity(10, 100, EntityTypes26_3.OAK_BOAT.identifier(), EntityTypes26_3.OAK_BOAT);

        tracker.applyEntityLink(link(10, 11, ActorLinkType.Riding));
        final Entity passenger = tracker.addEntity(11, 101, EntityTypes26_3.PIG.identifier(), EntityTypes26_3.PIG);

        assertEquals(vehicle.runtimeId(), passenger.mountEntityRuntimeId());
        assertEquals(List.of(11L), vehicle.passengers());
        tracker.applyEntityLink(link(10, 11, ActorLinkType.None));
        assertEquals(List.of(), vehicle.passengers());
        assertEquals(-1, passenger.mountEntityRuntimeId());
    }

    @Test
    void movingRemotePassengerClearsPreviousVehicleAndDespawnedMount() {
        final EntityTracker tracker = new EntityTracker(user());
        final Entity first = tracker.addEntity(10, 100, EntityTypes26_3.PIG.identifier(), EntityTypes26_3.PIG);
        final Entity second = tracker.addEntity(20, 200, EntityTypes26_3.PIG.identifier(), EntityTypes26_3.PIG);
        final Entity passenger = tracker.addEntity(11, 101, EntityTypes26_3.PIG.identifier(), EntityTypes26_3.PIG);
        tracker.applyEntityLink(link(10, 11, ActorLinkType.Riding));
        tracker.applyEntityLink(link(20, 11, ActorLinkType.Riding));
        tracker.applyEntityLink(link(10, 11, ActorLinkType.None));
        assertEquals(List.of(), first.passengers());
        assertEquals(second.runtimeId(), passenger.mountEntityRuntimeId());
        tracker.removeEntity(second);
        assertEquals(-1, passenger.mountEntityRuntimeId());
    }

    private static EntityLink link(final long vehicle, final long passenger, final ActorLinkType type) {
        return new EntityLink(vehicle, passenger, type, false, false, 0F);
    }

    private static UserConnection user() {
        return (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> null);
    }

}

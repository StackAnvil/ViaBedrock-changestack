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
package com.viaversion.viafabricplus.bedrock.input;

import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalGraphState;
import net.pistonmaster.stackanvil.movement.PhysicalReplayHistory;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.raphimc.viabedrock.api.model.PlayerUpdateTiming;
import net.pistonmaster.stackanvil.movement.PlayerModeTiming;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class PhysicalUpdateSchedulingTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void aServerSpeedChangeAtAnEarlierTickMovesEveryLaterReplayedFrame() throws ReflectiveOperationException {
        final LocalPlayer player = mock(LocalPlayer.class);
        when(player.level()).thenReturn(mock(ClientLevel.class));
        final AttributeMap attributes = new AttributeMap(Player.createAttributes().build());
        when(player.getAttributes()).thenReturn(attributes);
        final AttributeInstance speed = attributes.getInstance(Attributes.MOVEMENT_SPEED);
        final double[] position = {0};
        // Each frame snapshot owns the position and the speed base, as the physical graph does.
        final Map<PhysicalGraphState, double[]> snapshots = new IdentityHashMap<>();
        final var history = new PhysicalReplayHistory<PhysicalGraphState>(8, () -> {
            final var state = mock(PhysicalGraphState.class);
            snapshots.put(state, new double[]{position[0], speed.getBaseValue()});
            return state;
        }, state -> state, state -> {
            position[0] = snapshots.get(state)[0];
            speed.setBaseValue(snapshots.get(state)[1]);
        }, (_, _) -> () -> {
        }, _ -> true, _ -> {
        }, _ -> {
        });
        final Runnable walk = () -> position[0] += speed.getValue();
        for (long frame = 15; frame <= 20; frame++) {
            history.begin(frame);
            history.record(walk);
            walk.run();
            history.complete(frame);
        }
        // The vanilla handler has already applied the update live, after the retained frames.
        speed.setBaseValue(.2);
        history.begin(21);

        final var sessionType = Class.forName(BedrockPhysicalReplay.class.getName() + "$Session");
        final var constructor = sessionType.getDeclaredConstructor(LocalPlayer.class);
        constructor.setAccessible(true);
        final Object session = constructor.newInstance(player);
        final var historyField = sessionType.getDeclaredField("history");
        historyField.setAccessible(true);
        historyField.set(session, history);
        final var schedule = sessionType.getDeclaredMethod("scheduleUpdate", PlayerUpdateTiming.class, Runnable.class);
        schedule.setAccessible(true);
        // Input tick 105 completed frame 20; server tick 102 is followed by frame 18.
        schedule.invoke(session, new PlayerUpdateTiming(1, UUID.randomUUID(), UUID.randomUUID(),
                new PlayerModeTiming(102, 105, 20, 100, 17, 18)), (Runnable) () -> BedrockPhysicalReplay.applyAttributes(player,
                List.of(new ClientboundUpdateAttributesPacket.AttributeSnapshot(Attributes.MOVEMENT_SPEED, .2, List.of()))));

        history.replay();
        // Frames 15 to 17 keep 0.1 per tick; frames 18 to 20 replay at the server's 0.2.
        assertEquals(.9, position[0], 1e-6);
        assertEquals(.2, speed.getBaseValue());
    }

}

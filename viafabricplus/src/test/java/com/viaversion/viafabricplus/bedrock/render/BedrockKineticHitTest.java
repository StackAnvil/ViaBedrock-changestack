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

import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorQueries;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.api.model.NativeKineticHit;
import net.raphimc.viabedrock.protocol.rewriter.ItemDataRewriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BedrockKineticHitTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @AfterEach
    void clear() {
        BedrockActorState.clear();
    }

    @Test
    void spearControllerSeesTheLatestHitOnlyDuringTheSameUseAndLifetime() {
        final var player = mock(Player.class);
        final var uuid = UUID.randomUUID();
        final var lifetime = UUID.randomUUID();
        final var item = mock(ItemStack.class);
        final var animation = new CompoundTag();
        animation.put("kinetic_weapon", new CompoundTag());
        final var tag = new CompoundTag();
        tag.put(ItemDataRewriter.BEDROCK_ANIMATION_TAG, animation);
        when(item.get(DataComponents.CUSTOM_DATA)).thenReturn(CustomData.of(tag));
        when(player.getUseItem()).thenReturn(item);
        when(player.getUUID()).thenReturn(uuid);
        when(player.level()).thenReturn(mock(Level.class));
        when(player.isUsingItem()).thenReturn(true);
        when(player.getTicksUsingItem()).thenReturn(10);
        BedrockActorState.apply(new NativeActorMessage.Snapshot(uuid, lifetime, false, 7,
                "minecraft:player", "", 1, Set.of(), 0, 0, null, Map.of(), null, null, Map.of(), null), null);

        BedrockActorState.recordHit(player, new NativeKineticHit(7, UUID.randomUUID(), 1));
        assertEquals(-1F, age(player));
        BedrockActorState.recordHit(player, new NativeKineticHit(7, lifetime, 1));
        assertEquals(0F, age(player));
        player.tickCount += 5;
        when(player.getTicksUsingItem()).thenReturn(15);
        assertEquals(5F, age(player));
        player.tickCount++;
        when(player.getTicksUsingItem()).thenReturn(16);
        assertEquals(6F, age(player));
        BedrockActorState.recordHit(player, new NativeKineticHit(7, lifetime, 2));
        assertEquals(0F, age(player));
        when(player.getTicksUsingItem()).thenReturn(1);
        assertEquals(-1F, age(player));
        when(player.isUsingItem()).thenReturn(false);
        BedrockActorState.recordHit(player, new NativeKineticHit(7, lifetime, 2));
        assertEquals(-1F, age(player));
    }

    private static Object age(final Player player) {
        return BedrockActorQueries.actorMotion(player, 0).get("ticks_since_last_kinetic_weapon_hit");
    }

}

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

import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.raphimc.viabedrock.protocol.rewriter.ItemDataRewriter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

final class BedrockItemUseReleaseTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // The client normally receives holder defaults from the server, so bind them when this class runs alone.
        if (!Items.PAPER.builtInRegistryHolder().areComponentsBound()) {
            Items.PAPER.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
    }

    @Test
    void mouseUpReleasesNativeShooterOnceWithoutTheJavaUseCycle() throws Exception {
        final var game = mock(Minecraft.class);
        final var player = mock(LocalPlayer.class);
        when(player.getOffhandItem()).thenReturn(ItemStack.EMPTY);
        final var mode = mock(MultiPlayerGameMode.class);
        final var inventory = mock(Inventory.class);
        Minecraft.class.getField("player").set(game, player);
        Minecraft.class.getField("gameMode").set(game, mode);
        when(game.getConnection()).thenReturn(mock(ClientPacketListener.class));
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getSelectedSlot()).thenReturn(0);
        final var tag = new CompoundTag();
        tag.putString(ItemDataRewriter.BEDROCK_IDENTIFIER_TAG, "fixture:shooter");
        tag.putBoolean(ItemDataRewriter.BEDROCK_USE_RELEASE_TAG, true);
        final var item = new ItemStack(Items.PAPER);
        item.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        when(player.getMainHandItem()).thenReturn(item);
        when(player.isUsingItem()).thenReturn(false);
        try (var _ = MinecraftFixture.use(game);
             var permissions = mockStatic(BedrockInputPermissions.class);
             var _ = mockStatic(ClientPlayNetworking.class)) {
            permissions.when(BedrockInputPermissions::isBedrockConnection).thenReturn(true);
            BedrockItemUse.beginItemPrediction(InteractionHand.MAIN_HAND, item);
            BedrockItemUse.airResult(InteractionHand.MAIN_HAND);
            BedrockItemUse.releaseKey();
            BedrockItemUse.releaseKey();
            verify(mode, times(1)).releaseUsingItem(player);

            // Sharing the Java carrier does not give an ordinary native item a release lifetime.
            clearInvocations(mode);
            tag.putString(ItemDataRewriter.BEDROCK_IDENTIFIER_TAG, "fixture:ordinary");
            tag.putBoolean(ItemDataRewriter.BEDROCK_USE_RELEASE_TAG, false);
            item.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            BedrockItemUse.beginItemPrediction(InteractionHand.MAIN_HAND, item);
            BedrockItemUse.airResult(InteractionHand.MAIN_HAND);
            BedrockItemUse.releaseKey();
            verifyNoInteractions(mode);
        }
    }

}

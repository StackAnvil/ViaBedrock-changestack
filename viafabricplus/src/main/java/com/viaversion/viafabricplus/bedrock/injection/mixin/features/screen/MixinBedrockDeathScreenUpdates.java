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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.screen;

import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.screen.death.BedrockDeathScreenUpdates;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class MixinBedrockDeathScreenUpdates implements BedrockDeathScreenUpdates.Owner {

    @Unique
    private final BedrockDeathScreenUpdates bedrockDeathScreens = new BedrockDeathScreenUpdates();

    @Override
    public BedrockDeathScreenUpdates bedrockDeathScreens() {
        return this.bedrockDeathScreens;
    }

    @Inject(method = "handlePlayerCombatKill", at = @At(value = "INVOKE", target =
        "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
        shift = At.Shift.AFTER), cancellable = true)
    private void updateReason(final ClientboundPlayerCombatKillPacket packet, final CallbackInfo ci) {
        final var client = Minecraft.getInstance();
        final var player = client.player;
        if (!BedrockInputPermissions.isBedrockConnection() || player == null || !player.isDeadOrDying()
                || player.getId() != packet.playerId()) {
            return;
        }
        if (!player.shouldShowDeathScreen()) {
            this.bedrockDeathScreens.respawn((ClientPacketListener) (Object) this, client.getConnection(), player, null);
            ci.cancel();
            return;
        }
        // A dead local player need not remain registered in the world's entity lookup.
        final var incoming = new DeathScreen(packet.message(), client.level.getLevelData().isHardcore(), player);
        if (!this.bedrockDeathScreens.receive((ClientPacketListener) (Object) this,
                client.getConnection(), player, client.gui.screen(), incoming)) {
            client.gui.setScreen(incoming);
        }
        ci.cancel();
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void retireDeathScreen(final CallbackInfo ci) {
        final var client = Minecraft.getInstance();
        this.bedrockDeathScreens.tick(client.getConnection(), client.player, client.gui.screen());
    }

}

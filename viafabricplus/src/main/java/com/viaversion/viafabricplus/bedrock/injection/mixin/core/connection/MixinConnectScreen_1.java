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
package com.viaversion.viafabricplus.bedrock.injection.mixin.core.connection;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.screen.FeelPresetScreen;
import com.viaversion.viafabricplus.bedrock.servers.BedrockServerConnection;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelPresetJoin;
import com.viaversion.viafabricplus.injection.access.core.IConnection;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import java.io.IOException;
import java.security.KeyPair;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.Connection;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import net.raphimc.minecraftauth.bedrock.model.MinecraftMultiplayerToken;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import net.raphimc.viabedrock.protocol.storage.AuthData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.gui.screens.ConnectScreen$1")
public abstract class MixinConnectScreen_1 {

    @Shadow
    @Final
    private ConnectScreen this$0;
    @Shadow
    @Final
    private ServerData val$server;

    @WrapMethod(method = "run")
    private void scopeFeelChoice(final Operation<Void> original) {
        FeelPresetJoin.run(this::viaFabricPlusBedrock$confirm, () -> original.call());
    }

    // ViaFabricPlus resolves forced, cached and auto-detected versions inside its Optional.get wrapper.
    @Inject(method = "run", at = @At(value = "INVOKE", target = "Ljava/util/Optional;get()Ljava/lang/Object;",
            remap = false, shift = At.Shift.AFTER), cancellable = true)
    private void stopCancelledJoin(final CallbackInfo ci) {
        if (FeelPresetJoin.cancelled()) {
            ci.cancel();
        }
    }

    @Unique
    private boolean viaFabricPlusBedrock$confirm(final ProtocolVersion resolved) {
        final var settings = ViaFabricPlusBedrock.impl().settings();
        if (!settings.needsFeelChoice(resolved)) {
            return true;
        }

        final Minecraft client = Minecraft.getInstance();
        final ConnectScreen connecting = this.this$0;
        final var decision = new CompletableFuture<Boolean>();
        CompletableFuture.runAsync(() -> {
            if (client.gui.screen() != connecting) {
                decision.complete(false);
                return;
            }
            client.gui.setScreen(new FeelPresetScreen(((ConnectScreenAccess) connecting).viaFabricPlusBedrock$parent(), preset -> {
                settings.chooseFeel(preset);
                decision.complete(true);
                client.gui.setScreen(connecting);
            }, () -> decision.complete(false)));
        }, client).join();
        return decision.join();
    }

    @WrapOperation(method = "run", at = @At(value = "INVOKE", target = "Ljava/lang/Exception;getMessage()Ljava/lang/String;", remap = false))
    private String handleNullExceptionMessage(final Exception instance, final Operation<String> original) {
        // Vanilla doesn't have these cases, but we do because of NetherNet and other modifications to the Netty pipeline
        return instance.getMessage() == null ? "" : original.call(instance);
    }

    @Inject(method = "run", at = @At(value = "INVOKE", target = "Lio/netty/channel/ChannelFuture;syncUninterruptibly()Lio/netty/channel/ChannelFuture;", remap = false, shift = At.Shift.AFTER))
    private void setupBedrockAccount(final CallbackInfo ci, @Local final Connection clientConnection) throws IOException {
        if (!ViaFabricPlus.api().targetVersion().equals(BedrockProtocolVersion.BEDROCK_LATEST)) {
            return;
        }

        final UserConnection connection = ((IConnection) clientConnection).viaFabricPlus$getUserConnection();
        BedrockServerConnection.configureMatchmaking(this.val$server, connection);
        if (connection.has(AuthData.class)) {
            return; // Signaling and game login must retain the same identity and session key.
        }
        final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
        if (account == null) {
            ViaFabricPlusBedrock.impl().logger().warn("Could not get Bedrock account. Joining online mode servers will not work!");
            return;
        }

        final MinecraftMultiplayerToken multiplayerToken = account.getMinecraftMultiplayerToken().refresh();
        final KeyPair sessionKeyPair = account.getSessionKeyPair();
        final UUID deviceId = account.getDeviceId();

        connection.put(new AuthData(multiplayerToken.getToken(), sessionKeyPair, deviceId));
    }

}

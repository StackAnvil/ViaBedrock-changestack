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
package com.viaversion.viafabricplus.bedrock.screen;

import com.viaversion.viafabricplus.bedrock.features.friends.ClientSocialAccount;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.features.friends.BedrockSocialService;
import com.viaversion.viafabricplus.bedrock.features.friends.BedrockXboxError;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.screen.impl.friends.BedrockFriendProfileScreen;
import com.viaversion.viafabricplus.screen.base.VFPScreen;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.raphimc.viabedrock.protocol.packet.OtherPlayerPackets;
import org.jspecify.annotations.NonNull;

/** Keep server requests separate from user-initiated Xbox lookups. */
public final class BedrockProfileRequestScreen extends Screen {

    private final ClientPacketListener owner;
    private final String xuid;
    private Button lookup;
    private boolean loading;
    private int delay = 10;

    private BedrockProfileRequestScreen(final ClientPacketListener owner, final long xuid) {
        super(Component.translatable("bedrock_profile.viafabricplus.xbox_profile"));
        this.owner = owner;
        this.xuid = Long.toUnsignedString(xuid);
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(Request.TYPE, Request.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, client) ->
            ClientPlayNetworking.registerReceiver(Request.TYPE, (payload, _) -> client.execute(() -> {
                if (payload.xuid() != 0 && client.getConnection() == listener && client.level != null
                        && BedrockInputPermissions.isBedrockConnection() && client.gui.screen() == null) {
                    client.gui.setScreen(new BedrockProfileRequestScreen(listener, payload.xuid()));
                }
            })));
    }

    @Override
    protected void init() {
        final int y = this.height / 2 + 24;
        final int width = Math.min(140, (this.width - 30) / 2);
        this.lookup = this.addRenderableWidget(Button.builder(Component.translatable("bedrock_profile.viafabricplus.lookup"),
            _ -> this.lookup()).bounds(this.width / 2 - width - 3, y, width, 20).build());
        this.lookup.active = false;
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, _ -> this.onClose())
            .bounds(this.width / 2 + 3, y, width, 20).build());
    }

    @Override
    public void tick() {
        if (this.delay > 0) {
            this.delay--;
        }
        this.lookup.active = this.delay == 0 && !this.loading && ViaFabricPlusBedrock.impl().account().get() != null;
    }

    @Override
    public void extractRenderState(final @NonNull GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        final int center = this.width / 2;
        graphics.centeredText(this.font, this.title, center, this.height / 2 - 42, -1);
        graphics.centeredText(this.font, Component.translatable("bedrock_profile.viafabricplus.player_id", this.xuid),
            center, this.height / 2 - 20, -1);
        final String key = this.loading ? "loading" : ViaFabricPlusBedrock.impl().account().get() == null ? "sign_in" : "request";
        graphics.centeredText(this.font, Component.translatable("bedrock_profile.viafabricplus." + key),
            center, this.height / 2 - 4, -1);
    }

    private void lookup() {
        final var account = ViaFabricPlusBedrock.impl().account().get();
        if (account == null || this.loading || this.minecraft.getConnection() != this.owner) {
            return;
        }
        this.loading = true;
        this.lookup.active = false;
        account.getXboxUserProfile().getUpToDateAsync().thenCombineAsync(BedrockSocialService.profile(new ClientSocialAccount(account), this.xuid),
            (local, profile) -> {
                final boolean self = this.xuid.equals(local.getId());
                final Component relationship = Component.translatable(self
                    ? "bedrock_friends.viafabricplus.profile_self" : "bedrock_friends.viafabricplus.profile_not_friend");
                return new BedrockFriendProfileScreen(profile, relationship, self, profile.friend());
            }, this.minecraft).whenCompleteAsync((screen, error) -> {
                if (this.minecraft.getConnection() != this.owner || this.minecraft.gui.screen() != this) {
                    return;
                }
                this.loading = false;
                if (ViaFabricPlusBedrock.impl().account().get() != account) {
                    return;
                }
                if (error != null) {
                    VFPScreen.showToast(BedrockXboxError.describe(error));
                } else {
                    screen.open(null);
                }
            }, this.minecraft);
    }

    private record Request(long xuid) implements CustomPacketPayload {
        private static final Type<Request> TYPE = new Type<>(Identifier.parse(OtherPlayerPackets.SHOW_PROFILE_CHANNEL));
        private static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = CustomPacketPayload.codec(
            (payload, buffer) -> buffer.writeLong(payload.xuid()), buffer -> new Request(buffer.readLong()));

        @Override
        public Type<Request> type() {
            return TYPE;
        }
    }

}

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
package com.viaversion.viafabricplus.bedrock.resourcepack;

import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viaversion.api.connection.UserConnection;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.raphimc.viabedrock.protocol.provider.ResourcePackDownloadProvider;

/** Applies the download setting, or shows the Bedrock dialog when the player should choose. */
public final class ViaFabricPlusResourcePackDownloadProvider extends ResourcePackDownloadProvider {

    @Override
    public CompletableFuture<Choice> choose(final UserConnection user, final Offer offer) {
        final Choice automatic = ViaFabricPlusBedrock.impl().settings().resourcePackDownloads().value().choice();
        if (automatic != null) {
            return CompletableFuture.completedFuture(automatic);
        }
        final CompletableFuture<Choice> choice = new CompletableFuture<>();
        Minecraft.getInstance().execute(() -> BedrockResourcePackPromptScreen.open(offer, choice));
        return choice.thenApply(chosen -> {
            if (chosen == Choice.LEAVE) {
                // Java disconnects with this reason when the player declines a required server pack.
                final Connection connection = user.getChannel().pipeline().get(Connection.class);
                if (connection != null) {
                    connection.disconnect(Component.translatable("multiplayer.requiredTexturePrompt.disconnect"));
                }
            }
            return chosen;
        });
    }

}

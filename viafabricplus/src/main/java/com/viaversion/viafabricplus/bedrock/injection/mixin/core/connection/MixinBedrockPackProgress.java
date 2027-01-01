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

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.resourcepack.BedrockResourcePackPrompt;
import com.viaversion.viafabricplus.injection.access.core.IConnection;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.raphimc.viabedrock.protocol.storage.ResourcePackDownloadTracker;
import net.raphimc.viabedrock.protocol.storage.ResourcePackDownloadTracker.Progress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ConnectScreen.class)
public abstract class MixinBedrockPackProgress extends Screen {

    @Shadow
    private volatile Connection connection;

    protected MixinBedrockPackProgress() {
        super(Component.empty());
    }

    @Unique
    private Progress bedrockPackProgress() {
        final Connection current = this.connection;
        if (!(current instanceof IConnection extension) || !current.isConnected()) {
            return null;
        }
        final var user = extension.viaFabricPlus$getUserConnection();
        final var tracker = user == null ? null : user.get(ResourcePackDownloadTracker.class);
        return tracker == null ? null : tracker.progress();
    }

    @Override
    public boolean keyPressed(final KeyEvent event) {
        if (event.isEscape() && this.bedrockPackProgress() != null) {
            for (final var child : this.children()) {
                if (child instanceof Button button && button.isActive() && button.getMessage().equals(CommonComponents.GUI_CANCEL)) {
                    button.onPress(event);
                    return true;
                }
            }
        }
        return super.keyPressed(event);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;centeredText(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"), require = 1)
    private void drawBedrockPackProgress(final GuiGraphicsExtractor graphics, final Font font, final Component status,
                                         final int x, final int y, final int color, final Operation<Void> original) {
        final Progress progress = this.bedrockPackProgress();
        if (progress == null) {
            original.call(graphics, font, status, x, y, color);
            return;
        }

        final Component title = Component.translatable("bedrock_resource_packs.viafabricplus.downloading", progress.completed(), progress.total());
        original.call(graphics, font, title, x, y, color);
        graphics.centeredText(font, "(" + BedrockResourcePackPrompt.formatSize(progress.receivedBytes()) + " / "
                + BedrockResourcePackPrompt.formatSize(progress.totalBytes()) + ")", x, y + 15, color);
        final int left = x - 100;
        final int width = (int) (200L * Math.min(progress.receivedBytes(), progress.totalBytes()) / progress.totalBytes());
        graphics.fill(left, y + 33, left + 200, y + 36, 0xFF353535);
        if (width > 0) {
            graphics.fill(left, y + 33, left + width, y + 36, 0xFF83C932);
        }
    }

}

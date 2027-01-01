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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.inventory;

import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockBookMoves;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.screen.BookMovesPayload;
import com.viaversion.viafabricplus.bedrock.screen.BookPageMoves;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(BookEditScreen.class)
public abstract class MixinBedrockBookEditScreen extends Screen implements IBedrockBookMoves {

    @Shadow
    @Final
    private List<String> pages;
    @Shadow
    @Final
    private InteractionHand hand;
    @Shadow
    private int currentPage;
    @Unique
    private BookPageMoves viaFabricPlusBedrock$moves;
    @Unique
    private Button viaFabricPlusBedrock$moveLeft;
    @Unique
    private Button viaFabricPlusBedrock$moveRight;

    protected MixinBedrockBookEditScreen(final Component title) {
        super(title);
    }

    @Shadow
    protected abstract int backgroundLeft();

    @Shadow
    protected abstract int backgroundTop();

    @Shadow
    protected abstract void updatePageContent();

    @Shadow
    protected abstract void updateButtonVisibility();

    @Inject(method = "init", at = @At("TAIL"))
    private void addMoveButtons(final CallbackInfo ci) {
        if (this.hand != InteractionHand.MAIN_HAND || !BedrockInputPermissions.isBedrockConnection()
                || !ClientPlayNetworking.canSend(BookMovesPayload.TYPE)) {
            return;
        }
        if (this.viaFabricPlusBedrock$moves == null) {
            this.viaFabricPlusBedrock$moves = new BookPageMoves(this.pages.size());
        }
        // Keep the controls outside the page, clear of the text and navigation arrows.
        this.viaFabricPlusBedrock$moveLeft = this.viaFabricPlusBedrock$moveButton(-1, this.backgroundLeft() - 22);
        this.viaFabricPlusBedrock$moveRight = this.viaFabricPlusBedrock$moveButton(1, this.backgroundLeft() + 194);
        this.updateButtonVisibility();
    }

    @Unique
    private Button viaFabricPlusBedrock$moveButton(final int direction, final int x) {
        final Component label = Component.translatable(direction < 0 ? "book.viafabricplus.move_left" : "book.viafabricplus.move_right");
        return this.addRenderableWidget(Button.builder(Component.literal(direction < 0 ? "←" : "→"), _ -> {
            this.viaFabricPlusBedrock$moves.swap(this.pages, Math.min(this.currentPage, this.currentPage + direction));
            this.currentPage += direction;
            this.updatePageContent();
            this.updateButtonVisibility();
        }).bounds(x, this.backgroundTop() + 80, 20, 20).tooltip(Tooltip.create(label)).createNarration(_ -> label.copy()).build());
    }

    @Inject(method = "updateButtonVisibility", at = @At("TAIL"))
    private void updateMoveButtons(final CallbackInfo ci) {
        if (this.viaFabricPlusBedrock$moveLeft == null) {
            return;
        }
        this.viaFabricPlusBedrock$moveLeft.setVisible(this.viaFabricPlusBedrock$moves.canSwap(this.currentPage - 1, this.pages.size()));
        this.viaFabricPlusBedrock$moveRight.setVisible(this.viaFabricPlusBedrock$moves.canSwap(this.currentPage, this.pages.size()));
    }

    @ModifyArg(method = "saveChanges", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private Packet<?> movePagesOnSave(final Packet<?> packet) {
        return this.viaFabricPlusBedrock$withBookMoves(packet);
    }

    @Override
    public Packet<?> viaFabricPlusBedrock$withBookMoves(final Packet<?> packet) {
        return this.viaFabricPlusBedrock$moves == null ? packet : this.viaFabricPlusBedrock$moves.withMoves(packet);
    }

}

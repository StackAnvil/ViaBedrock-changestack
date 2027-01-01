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

import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import java.util.List;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.JigsawBlockEditScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(JigsawBlockEditScreen.class)
public abstract class MixinBedrockJigsawScreen extends Screen {

    protected MixinBedrockJigsawScreen(final Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void removeGenerationControls(final CallbackInfo ci) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return;
        }

        // Bedrock exposes the joint selector but has no generation depth, keep-jigsaws toggle or generate action.
        for (final var child : List.copyOf(this.children())) {
            if (child instanceof AbstractSliderButton
                    || child instanceof CycleButton<?> cycle && cycle.getValue() instanceof Boolean
                    || child instanceof AbstractWidget widget && widget.getMessage().equals(Component.translatable("jigsaw_block.generate"))) {
                this.removeWidget(child);
            }
        }
    }

}

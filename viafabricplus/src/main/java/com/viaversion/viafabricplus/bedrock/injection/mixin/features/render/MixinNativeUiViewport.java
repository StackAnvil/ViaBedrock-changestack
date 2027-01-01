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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.render;

import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Screen.class)
public abstract class MixinNativeUiViewport {

    @ModifyVariable(method = {"init(II)V", "resize(II)V"}, at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int nativeWidth(final int width) {
        return (Object) this instanceof NativeUiScreen screen ? screen.nativeViewport().width() : width;
    }

    @ModifyVariable(method = {"init(II)V", "resize(II)V"}, at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private int nativeHeight(final int height) {
        return (Object) this instanceof NativeUiScreen screen ? screen.nativeViewport().height() : height;
    }

}

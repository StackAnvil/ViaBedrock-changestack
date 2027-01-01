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

import com.mojang.blaze3d.font.GlyphProvider;
import com.viaversion.viafabricplus.bedrock.render.font.BedrockBitmapFont;
import java.util.List;
import net.minecraft.client.gui.font.FontManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Java's font preparation asks every provider for every codepoint before the font sets exist. Search the joined pages
 * there as well. The caller's list keeps the fallback that is inserted first and the separate pages it owns.
 */
@Mixin(FontManager.class)
public abstract class MixinBedrockFontWarmup {

    @ModifyVariable(method = "finalizeProviderLoading", argsOnly = true,
            at = @At(value = "INVOKE", target = "Ljava/util/List;add(ILjava/lang/Object;)V", shift = At.Shift.AFTER))
    private List<GlyphProvider.Conditional> searchJoinedPages(final List<GlyphProvider.Conditional> providers) {
        return BedrockBitmapFont.joinPages(providers);
    }

}

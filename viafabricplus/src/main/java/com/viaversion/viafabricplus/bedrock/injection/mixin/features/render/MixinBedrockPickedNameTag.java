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

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorPicking;
import com.viaversion.viafabricplus.bedrock.render.BedrockNameTagAnchors;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.world.entity.Entity;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Java shows a named actor's tag while the crosshair picks it, in the base renderer that the native actor renderer
 * inherits and again in the mob renderer. Native picking aims at the actor's interaction proxies, so the picked
 * proxy has to count as its actor, as the native producer (0x145397810) shows a tag the player looks at.
 */
@Mixin({EntityRenderer.class, MobRenderer.class})
public abstract class MixinBedrockPickedNameTag {

    @ModifyExpressionValue(method = {"shouldShowName(Lnet/minecraft/world/entity/Entity;D)Z", "shouldShowName(Lnet/minecraft/world/entity/Mob;D)Z"},
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;crosshairPickEntity:Lnet/minecraft/world/entity/Entity;"))
    private Entity pickedProxyOwner(final Entity picked) {
        if (!BedrockNameTagAnchors.enabled(ViaFabricPlus.api().targetVersion().equals(BedrockProtocolVersion.BEDROCK_LATEST))) {
            return picked;
        }
        return BedrockNameTagAnchors.lookedAt(picked, BedrockActorPicking::owner);
    }

}

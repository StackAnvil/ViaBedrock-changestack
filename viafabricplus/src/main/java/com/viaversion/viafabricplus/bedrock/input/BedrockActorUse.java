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
package com.viaversion.viafabricplus.bedrock.input;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.HoveredActor;

/**
 * Native actor use. A native 1.26.60.5 client reports the actor under its crosshair, and the server answers with the
 * player's interact text for that actor and the held item. A use on the actor then sends the actor use and, only when
 * that text is empty and the hand holds an item, the item's ordinary air use: stone on a cow or husk sent both, while
 * wheat (text {@code action.interact.feed}), a bucket on a cow and an empty hand sent only the actor use.
 */
public final class BedrockActorUse {

    private static final String FISHING_TEXT = "action.interact.fishing";
    private static HoveredActor reported = HoveredActor.NONE;
    // The server sends the text only when it changes, so a session starts without one.
    private static String interactText = "";

    private BedrockActorUse() {
    }

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(HoveredActorPayload.TYPE, HoveredActorPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(InteractTextPayload.TYPE, InteractTextPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(InteractTextPayload.TYPE, (payload, _) -> interactText = payload.text());
        ClientPlayConnectionEvents.INIT.register((_, _) -> reset());
        ClientPlayConnectionEvents.DISCONNECT.register((_, _) -> reset());
    }

    private static void reset() {
        reported = HoveredActor.NONE;
        interactText = "";
    }

    /** Sends the crosshair actor when it changes, as the native client does before a use. */
    public static void reportHoveredActor(final Minecraft client) {
        if (client.player == null || client.getConnection() == null || !BedrockInputPermissions.isBedrockConnection()
                || !ClientPlayNetworking.canSend(HoveredActorPayload.TYPE)) {
            return;
        }
        final HoveredActor hovered = client.hitResult instanceof EntityHitResult hit ? hovered(hit) : HoveredActor.NONE;
        if (!hovered.equals(reported)) {
            reported = hovered;
            ClientPlayNetworking.send(new HoveredActorPayload(hovered));
        }
    }

    private static HoveredActor hovered(final EntityHitResult hit) {
        final Entity entity = hit.getEntity();
        // The same entity-relative hit point that Java's interact packet carries. ViaBedrock resolves a dragon part id
        // to the dragon and adds the dragon's position, so a part's hit is reported relative to the dragon.
        final Entity anchor = entity instanceof EnderDragonPart part ? part.parentMob : entity;
        final Vec3 relative = hit.getLocation().subtract(anchor.getX(), anchor.getY(), anchor.getZ());
        return new HoveredActor(entity.getId(), (float) relative.x, (float) relative.y, (float) relative.z);
    }

    /**
     * ViaBedrock picks Bedrock actors through Java interaction entities, whose local interaction always succeeds, so Java
     * would never reach the air use. Let it continue when the server offered no interaction for the held item.
     */
    public static InteractionResult result(final Entity entity, final InteractionHand hand, final ItemStack item,
                                           final InteractionResult result) {
        return entity instanceof Interaction && result instanceof InteractionResult.Success
            && continuesToAirUse(hand, item.isEmpty(), BedrockInputPermissions.isBedrockConnection() ? interactText : null)
            ? InteractionResult.PASS : result;
    }

    /**
     * The fishing rod supplies its own interact text over a mob (native 1.26.60.5 item override 0x147bb1520), so the
     * text names no actor interaction. Native casts the rod on a tap at a cow whose text is {@value #FISHING_TEXT}.
     */
    static boolean continuesToAirUse(final InteractionHand hand, final boolean emptyHand, final String interactText) {
        return hand == InteractionHand.MAIN_HAND && !emptyHand && interactText != null
            && (interactText.isEmpty() || FISHING_TEXT.equals(interactText));
    }

}

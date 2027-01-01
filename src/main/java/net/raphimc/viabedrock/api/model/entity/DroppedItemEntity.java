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
package net.raphimc.viabedrock.api.model.entity;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ActorEvent;

import java.util.UUID;

public final class DroppedItemEntity extends Entity {

    private final int maximum;
    private Item stack;

    public DroppedItemEntity(final UserConnection user, final long uniqueId, final long runtimeId, final int javaId, final Item stack, final int maximum) {
        super(user, uniqueId, runtimeId, "minecraft:item", javaId, UUID.randomUUID(), EntityTypes26_4.ITEM);
        this.stack = stack;
        this.maximum = maximum > 0 ? maximum : 255;
    }

    public static boolean handlesEvent(final ActorEvent event) {
        // The item handles stack changes itself and delegates everything else to Actor, not Mob.
        return switch (event) {
            case UPDATE_STACK_SIZE, TAMING_FAILED, TAMING_SUCCEEDED, LOVE_HEARTS, GROUND_DUST, SHAKE, FEED, BABY_AGE,
                    INSTANT_DEATH, NOTIFY_TRADE, LEASH_DESTROYED, PUKE, BALLOON_POP, TREASURE_HUNT, VIBRATION_DETECTED -> true;
            default -> false;
        };
    }

    public int pickupAmount() {
        return this.stack.isEmpty() ? 0 : this.stack.amount();
    }

    /** Return new metadata only when the effective count changes. Never mutate the item in an earlier packet. */
    public Item updateStackSize(final int data) {
        final int amount = Math.min(data & 0xFF, this.maximum);
        if (this.stack.isEmpty() || this.stack.amount() == amount) {
            return null;
        }
        if (amount == 0) {
            this.stack = StructuredItem.empty();
        } else {
            this.stack = this.stack.copy();
            this.stack.setAmount(amount);
        }
        return this.stack;
    }

}

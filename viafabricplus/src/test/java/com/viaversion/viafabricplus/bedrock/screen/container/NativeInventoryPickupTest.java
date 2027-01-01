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
package com.viaversion.viafabricplus.bedrock.screen.container;

import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3x2f;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class NativeInventoryPickupTest {

    @Test
    void blockPickupKeepsTheBottomCenterFixedWhileSpritesExpandFromTheCenter() {
        final var pose = new Matrix3x2f();
        NativeInventoryPickup.transform(0.5F, true).apply(pose);
        assertEquals(8F, pose.m20() + 8F * pose.m00(), 0.00001F);
        assertEquals(16F, pose.m21() + 16F * pose.m11());
        assertEquals(16F / 1.5F, 16F * pose.m00());
        assertEquals(-4F, pose.m21());

        NativeInventoryPickup.transform(0.5F, false).apply(pose.identity());
        assertEquals(-2F, pose.m20());
        assertEquals(-2F, pose.m21());
        assertEquals(1.25F, pose.m00());
        assertEquals(1.25F, pose.m11());
    }

    @Test
    void replacementCancelsPickupEvenWhenTheNewStackLooksIdentical() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var holder = Items.APPLE.builtInRegistryHolder();
        if (!holder.areComponentsBound()) {
            holder.bindComponents(DataComponentMap.EMPTY);
        }
        final var slot = new Slot(new SimpleContainer(1), 0, 0, 0, Slot.Section.CONTAINER);
        slot.set(new ItemStack(Items.APPLE));
        final var animation = new NativeInventoryPickup();
        final var node = NativeUiScene.parse("""
                {"format":1,"root":{"type":"custom","renderer":"inventory_item_renderer","property_bag":{"#show_item_pickup":true}}}
                """, Set.of("inventory_item_renderer")).root();
        animation.received(slot, 0);
        assertEquals(1.5F, animation.transform(slot, node, 0).height());
        assertEquals(1.25F, animation.transform(slot, node, 100_999_999).height());
        node.get("property_bag").getAsJsonObject().addProperty("#show_item_pickup", false);
        assertEquals(1F, animation.transform(slot, node, 101_000_000).height());
        node.get("property_bag").getAsJsonObject().remove("#show_item_pickup");
        slot.set(new ItemStack(Items.APPLE));
        assertEquals(1F, animation.transform(slot, node, 120_000_000).height());
        animation.received(slot, 120_000_000);
        assertEquals(1.25F, animation.transform(slot, node, 220_000_000).height());
        assertEquals(1F, animation.transform(slot, node, 320_000_000).height());
    }

}

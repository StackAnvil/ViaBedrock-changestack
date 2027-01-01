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
package com.viaversion.viafabricplus.bedrock.render;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockFirstPersonItemRenderingTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        for (final var item : List.of(Items.BOW, Items.CROSSBOW, Items.ARROW, Items.FIREWORK_ROCKET, Items.FILLED_MAP)) {
            if (!item.builtInRegistryHolder().areComponentsBound()) {
                item.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
            }
        }
    }

    @Test
    void distinguishesStandbyAndLoadedProjectileGeometriesWithoutRetainingTheOldCharge() {
        final var crossbow = new ItemStack(Items.CROSSBOW);
        assertEquals(0, BedrockFirstPersonItemRendering.animationFrame(crossbow, false, 0F, ItemStack.EMPTY));
        crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.ofNonEmpty(List.of(new ItemStack(Items.ARROW))));
        assertEquals(4, BedrockFirstPersonItemRendering.animationFrame(crossbow, false, 0F, ItemStack.EMPTY));
        crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.ofNonEmpty(List.of(new ItemStack(Items.FIREWORK_ROCKET))));
        assertEquals(5, BedrockFirstPersonItemRendering.animationFrame(crossbow, false, 0F, ItemStack.EMPTY));
        crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY);
        assertEquals(0, BedrockFirstPersonItemRendering.animationFrame(crossbow, false, 0F, ItemStack.EMPTY));
    }

    @Test
    void selectsBowDrawFramesAndResetsWhenUseEnds() {
        final var bow = new ItemStack(Items.BOW);
        assertEquals(0, BedrockFirstPersonItemRendering.animationFrame(bow, false, 0F, ItemStack.EMPTY));
        assertEquals(1, BedrockFirstPersonItemRendering.animationFrame(bow, true, 0F, ItemStack.EMPTY));
        assertEquals(1, BedrockFirstPersonItemRendering.animationFrame(bow, true, 4.99F, ItemStack.EMPTY));
        assertEquals(2, BedrockFirstPersonItemRendering.animationFrame(bow, true, 5F, ItemStack.EMPTY));
        assertEquals(3, BedrockFirstPersonItemRendering.animationFrame(bow, true, 10F, ItemStack.EMPTY));
        assertEquals(3, BedrockFirstPersonItemRendering.animationFrame(bow, true, 20F, ItemStack.EMPTY));
        assertEquals(0, BedrockFirstPersonItemRendering.animationFrame(bow, false, 20F, ItemStack.EMPTY));
    }

    @Test
    void previewsAmmunitionOnlyAtTheEndOfTheDrawAndResetsOnRelease() {
        final var crossbow = new ItemStack(Items.CROSSBOW);
        final var rocket = new ItemStack(Items.FIREWORK_ROCKET);
        assertEquals(0, BedrockFirstPersonItemRendering.animationFrame(crossbow, true, 6.99F, rocket));
        assertEquals(1, BedrockFirstPersonItemRendering.animationFrame(crossbow, true, 7F, rocket));
        assertEquals(2, BedrockFirstPersonItemRendering.animationFrame(crossbow, true, 13F, rocket));
        assertEquals(3, BedrockFirstPersonItemRendering.animationFrame(crossbow, true, 21F, rocket));
        assertEquals(5, BedrockFirstPersonItemRendering.animationFrame(crossbow, true, 22F, rocket));
        assertEquals(4, BedrockFirstPersonItemRendering.animationFrame(crossbow, true, 22F, ItemStack.EMPTY));
        assertEquals(0, BedrockFirstPersonItemRendering.animationFrame(crossbow, false, 22F, rocket));
        assertEquals(3, BedrockFirstPersonItemRendering.crossbowFrame(8, 10, true));
        assertEquals(5, BedrockFirstPersonItemRendering.crossbowFrame(9, 10, true));
        assertEquals(0, BedrockFirstPersonItemRendering.crossbowFrame(10, 10, true));
        crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.ofNonEmpty(List.of(new ItemStack(Items.ARROW))));
        assertEquals(4, BedrockFirstPersonItemRendering.animationFrame(crossbow, true, 26F, rocket));
    }

    @Test
    void keepsMapsInTheJavaCameraAndHandPath() {
        final var map = new ItemStack(Items.FILLED_MAP);
        final var crossbow = new ItemStack(Items.CROSSBOW);
        assertTrue(BedrockFirstPersonItemRendering.usesJavaRenderer(map, ItemStack.EMPTY));
        assertTrue(BedrockFirstPersonItemRendering.usesJavaRenderer(crossbow, map));
        assertFalse(BedrockFirstPersonItemRendering.usesJavaRenderer(crossbow, ItemStack.EMPTY));
    }

}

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

import static org.junit.jupiter.api.Assertions.*;

import com.viaversion.viafabricplus.bedrock.appearance.BedrockPlayerControllers;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

final class BedrockEquippedAttachableTest {

    @Test
    void hiddenArmorKeepsWingsHeadsPumpkinsAndHeldItemsVisible() {
        assertTrue(BedrockPlayerAttachables.hiddenEquipment(true, "minecraft:iron_chestplate", EquipmentSlot.CHEST));
        assertFalse(BedrockPlayerAttachables.hiddenEquipment(true, "minecraft:elytra", EquipmentSlot.CHEST));
        assertFalse(BedrockPlayerAttachables.hiddenEquipment(true, "minecraft:iron_helmet", EquipmentSlot.MAINHAND));
        for (final String item : List.of("minecraft:zombie_head", "minecraft:skeleton_skull", "minecraft:carved_pumpkin")) {
            assertFalse(BedrockPlayerAttachables.hiddenEquipment(true, item, EquipmentSlot.HEAD));
        }
    }

    @Test
    void reservesTheBannerAtlasForVisiblePatternsOrBaseColor() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var shield = Items.SHIELD;
        if (!shield.builtInRegistryHolder().areComponentsBound()) {
            shield.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
        final var stack = new ItemStack(shield);
        stack.remove(DataComponents.BANNER_PATTERNS);
        stack.remove(DataComponents.BASE_COLOR);
        assertFalse(BedrockPlayerAttachables.requiresBannerAtlas(stack));

        stack.set(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY);
        assertFalse(BedrockPlayerAttachables.requiresBannerAtlas(stack));
        stack.set(DataComponents.BASE_COLOR, DyeColor.RED);
        assertTrue(BedrockPlayerAttachables.requiresBannerAtlas(stack));
        stack.remove(DataComponents.BASE_COLOR);

        final var pattern = Holder.direct(new BannerPattern(
                Identifier.withDefaultNamespace("stripe_center"), "block.minecraft.banner.stripe_center"));
        stack.set(DataComponents.BANNER_PATTERNS,
                new BannerPatternLayers(List.of(
                        new BannerPatternLayers.Layer(pattern, DyeColor.WHITE))));
        assertTrue(BedrockPlayerAttachables.requiresBannerAtlas(stack));
        stack.set(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY);
        assertFalse(BedrockPlayerAttachables.requiresBannerAtlas(stack));
    }

    @Test
    void disabledAttachablesAdmitNoArmorOrHeldSlot() {
        final var disabled = Map.of("enable_attachables", false);
        for (final var slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND)) {
            assertFalse(admits(slot, false, disabled));
            assertTrue(admits(slot, false, Map.of()));
            assertTrue(admits(slot, false, Map.of("enable_attachables", true)));
        }
    }

    @Test
    void spectatorsAdmitNoAttachableInAnySlot() {
        for (final var slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND)) {
            assertFalse(BedrockPlayerAttachables.admits(slot, false, false, false, true, Map.of()));
            assertFalse(BedrockPlayerAttachables.admits(slot, false, false, true, true, Map.of()));
        }
    }

    @Test
    void hiddenArmorAdmitsOnlyItemsThatAreNotArmor() {
        final var hidden = Map.of("hide_armor", true);
        assertFalse(admits(EquipmentSlot.CHEST, true, hidden));
        assertFalse(admits(EquipmentSlot.HEAD, true, hidden));
        assertTrue(admits(EquipmentSlot.CHEST, false, hidden));
        assertTrue(admits(EquipmentSlot.CHEST, true, Map.of()));
        assertTrue(admits(EquipmentSlot.CHEST, true, Map.of("hide_armor", false)));
    }

    @Test
    void heldArmorNeverUsesAnAttachable() {
        assertFalse(admits(EquipmentSlot.MAINHAND, true, Map.of()));
        assertFalse(admits(EquipmentSlot.OFFHAND, true, Map.of()));
        assertTrue(admits(EquipmentSlot.MAINHAND, false, Map.of()));
    }

    @Test
    void firstPersonSkipsWornArmorAndTransparentAttachables() {
        assertFalse(BedrockPlayerAttachables.admits(EquipmentSlot.HEAD, true, false, true, false, Map.of()));
        assertTrue(BedrockPlayerAttachables.admits(EquipmentSlot.HEAD, false, false, true, false, Map.of()));
        assertFalse(BedrockPlayerAttachables.admits(EquipmentSlot.MAINHAND, false, true, true, false, Map.of()));
        assertTrue(BedrockPlayerAttachables.admits(EquipmentSlot.MAINHAND, false, true, false, false, Map.of()));
        assertTrue(BedrockPlayerAttachables.admits(EquipmentSlot.MAINHAND, false, false, true, false, Map.of()));
    }

    @Test
    void nativeArmorCheckFollowsArmorItemsWolfArmorAndHarnessTag() {
        for (final String identifier : List.of("minecraft:copper_helmet", "minecraft:netherite_boots",
                "minecraft:turtle_helmet", "minecraft:elytra", "minecraft:wolf_armor")) {
            assertTrue(BedrockPlayerAttachables.armor(identifier, List.of(), false), identifier);
        }
        assertTrue(BedrockPlayerAttachables.armor("minecraft:black_harness", List.of("minecraft:harness"), false));
        assertTrue(BedrockPlayerAttachables.armor("example:saddlebag", List.of("minecraft:harness"), false));
        for (final String identifier : List.of("minecraft:black_harness", "minecraft:iron_horse_armor",
                "minecraft:carved_pumpkin", "minecraft:skull", "example:crown")) {
            assertFalse(BedrockPlayerAttachables.armor(identifier, List.of(), false), identifier);
        }
        assertFalse(BedrockPlayerAttachables.armor(null, List.of("minecraft:is_armor"), false));
        // A custom component item worn in a native armor slot is armor, so hide_armor removes its attachable.
        assertTrue(BedrockPlayerAttachables.armor("example:crown", List.of(), true));
        assertFalse(admits(EquipmentSlot.HEAD, BedrockPlayerAttachables.armor("example:crown", List.of(), true), Map.of("hide_armor", true)));
    }

    private static boolean admits(final EquipmentSlot slot, final boolean armor, final Map<String, Boolean> rendering) {
        return BedrockPlayerAttachables.admits(slot, armor, false, false, false, rendering);
    }

    @Test
    void exposesNativeItemSlotContextNames() {
        assertEquals("head", BedrockPlayerAttachables.slotName(EquipmentSlot.HEAD));
        assertEquals("torso", BedrockPlayerAttachables.slotName(EquipmentSlot.CHEST));
        assertEquals("", BedrockPlayerAttachables.slotName(EquipmentSlot.LEGS));
        assertEquals("", BedrockPlayerAttachables.slotName(EquipmentSlot.FEET));
        assertEquals("main_hand", BedrockPlayerAttachables.slotName(EquipmentSlot.MAINHAND));
        assertEquals("off_hand", BedrockPlayerAttachables.slotName(EquipmentSlot.OFFHAND));
    }

    @Test
    void resolvesCanonicalPackIdentityAndRetainsTheSelectedVariant() {
        final var model = Identifier.fromNamespaceAndPath("viabedrock", "attachables/test/wearable");
        final var first = BedrockPlayerAttachables.identify(model, List.of(), Set.of("test:wearable"));
        assertEquals(new BedrockPlayerAttachables.ItemIdentity("test:wearable", "default"), first);
        final var alternate = BedrockPlayerAttachables.identify(model, List.of("alternate"), Set.of("test:wearable"));
        assertEquals("alternate", alternate.variant());
        assertNotEquals(first, alternate);
        assertNull(BedrockPlayerAttachables.identify(model, List.of(), Set.of("test:other")));
        assertNull(BedrockPlayerAttachables.identify(Identifier.fromNamespaceAndPath("minecraft", model.getPath()), List.of(), Set.of("test:wearable")));
        assertNull(BedrockPlayerAttachables.identify(model, List.of(), Set.of("test:wearable", "test/wearable")));
    }

    @Test
    void retainsSlotPlaybackAcrossFramesAndResetsOnReplacementUnequipAndNewConnectionCache() {
        final var cache = new BedrockEquipmentCache<Object>();
        final var first = new BedrockPlayerAttachables.ItemIdentity("test:first", "default");
        final var second = new BedrockPlayerAttachables.ItemIdentity("test:second", "default");
        final var chest = EquipmentSlot.CHEST;
        final var initial = cache.update(chest, first, 40, Object::new);
        assertSame(initial, cache.update(chest, first, 60, () -> fail("Stable equipment must retain its playback")));
        assertEquals(1, initial.elapsed(60));
        assertEquals(0, initial.elapsed(20));
        final var head = cache.update(EquipmentSlot.HEAD, first, 80, Object::new);
        assertNotSame(initial.value(), head.value());
        final var replacement = cache.update(chest, second, 90, Object::new);
        assertNotSame(initial.value(), replacement.value());
        assertEquals(0, replacement.elapsed(90));
        assertNull(cache.update(chest, null, 100, () -> fail("Unequip must not allocate playback")));
        assertNotSame(replacement.value(), cache.update(chest, second, 110, Object::new).value());
        assertNotSame(head.value(), new BedrockEquipmentCache<>().update(EquipmentSlot.HEAD, first, 120, Object::new).value());
    }

    @Test
    void inheritsOneOwnerBodyDeformationAndRetainsLocalChildPivots() throws Exception {
        final var model = BedrockGeometry.animatedModel(geometry(), Map.of());
        final var body = model.model().root().getChild("root").getChild("waist").getChild("body");
        final var wing = body.getChild("wing");
        final var deformation = new Matrix4f().translate(2, 3, 4).rotateY((float) Math.PI / 2).scale(2);
        for (int frame = 0; frame < 3; frame++) {
            model.pose(Map.of());
            model.bind(Map.of("body", deformation));
            final var locator = new BedrockModelLocators.Locator("wing", 0, 0, 0, 0, 0, 0, false);
            final var actual = model.locatorTransform(locator).getTranslation(new Vector3f());
            final var expected = deformation.transformPosition(new Vector3f(4, 0, 2), new Vector3f());
            assertEquals(expected.x, actual.x, .0001F);
            assertEquals(expected.y, actual.y, .0001F);
            assertEquals(expected.z, actual.z, .0001F);
            assertEquals(4, wing.x);
            assertEquals(2, wing.z);
        }
        model.pose(Map.of());
        model.bind(Map.of());
        assertEquals(0, body.x);
        assertEquals(-12, body.y);
    }

    @Test
    void appliesOrderedSurfaceVisibilityWithoutHidingControlledChildBones() throws Exception {
        final var model = BedrockGeometry.animatedModel(geometry(), Map.of());
        final var body = model.model().root().getChild("root").getChild("waist").getChild("body");
        final var wing = body.getChild("wing");
        model.visibility(List.of(new BedrockPlayerControllers.Visibility("*", false), new BedrockPlayerControllers.Visibility("wing", true)));
        assertFalse(body.getChild("cube_0").visible);
        assertTrue(wing.getChild("cube_0").visible);
        model.visibility(List.of(new BedrockPlayerControllers.Visibility("w*", false)));
        assertTrue(body.getChild("cube_0").visible);
        assertFalse(wing.getChild("cube_0").visible);
        model.visibility(List.of());
        assertTrue(wing.getChild("cube_0").visible);
    }

    private static BedrockGeometryModel geometry() throws Exception {
        return BedrockGeometryModel.fromJson("""
            {"minecraft:geometry":[{"description":{"identifier":"geometry.worn","texture_width":64,"texture_height":64},
             "bones":[{"name":"root","pivot":[0,0,0]},
              {"name":"waist","parent":"root","pivot":[0,12,0]},
              {"name":"body","parent":"waist","pivot":[0,24,0],"cubes":[{"origin":[-1,20,-1],"size":[2,4,2],"uv":[0,0]}]},
              {"name":"wing","parent":"body","pivot":[4,24,2],"cubes":[{"origin":[4,20,2],"size":[8,8,0],"uv":{"south":{"uv":[0,0],"uv_size":[8,8]}}}]}]}]}
            """).getFirst();
    }

}

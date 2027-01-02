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
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import org.junit.jupiter.api.Test;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.GameRulesStorage;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class NativeEquipmentHoverTextTest {

    private static final Map<String, String> TEXT = Map.of(
            "enchantment.damage.all", "Sharpness", "enchantment.protect.all", "Protection",
            "enchantment.level.2", "II", "enchantment.level.4", "IV",
            "attribute.name.generic.attackDamage", "Attack Damage", "attribute.name.generic.armor", "Armor",
            "item.dyed", "Dyed");

    @Test
    void selectedLabelKeepsStackOrderAndOmitsAttributesAndLore() {
        final var data = stack(17, 2);
        data.getListTag("ench", CompoundTag.class).add(stack(9, 4).getListTag("ench", CompoundTag.class).get(0));
        data.getListTag("ench", CompoundTag.class).add(stack(28, 1).getListTag("ench", CompoundTag.class).get(0));
        assertEquals("§o§bTitle§r\n§7Unbreaking II§r\n§7Sharpness IV§r\n§7Curse of Vanishing",
                NativeEquipmentHoverText.selected("minecraft:diamond_sword", "Title", true, data, key -> switch (key) {
                    case "enchantment.durability" -> "Unbreaking";
                    case "enchantment.curse.vanishing" -> "Curse of Vanishing";
                    default -> TEXT.getOrDefault(key, key);
                }));
        assertEquals("§fApple§r\n", NativeEquipmentHoverText.selected("minecraft:apple", "Apple", false, null, Function.identity()));
        assertEquals("§o§bSun§r\n", NativeEquipmentHoverText.selected("minecraft:nether_star", "Sun", true, null, Function.identity()));
        assertEquals("§dElytra§r\n§7Protection II",
                NativeEquipmentHoverText.selected("minecraft:elytra", "Elytra", false, stack(0, 2), TEXT::get));
    }

    @Test
    void ordinaryNamesKeepLoreAndEquipmentWithoutCustomItalics() {
        assertEquals("§fDiamant§r", NativeEquipmentHoverText.describe(false, "minecraft:diamond", null, Function.identity(), "Diamant"));
        final var data = stack(9, 2);
        data.getCompoundTag("display").remove("Name");
        assertEquals("§bSword§r\n§r§9Sharpness II§r\n§9+6 Attack Damage§r\n§5§oDetails",
                NativeEquipmentHoverText.describe(false, "minecraft:wooden_sword", data, key -> TEXT.getOrDefault(key, key), "Sword"));
        data.getCompoundTag("display").putString("FilteredName", "Hidden");
        assertNull(NativeEquipmentHoverText.describe(false, "minecraft:wooden_sword", data, Function.identity(), "Sword"));
    }

    @Test
    void emptyAndUnidentifiedSlotsDoNotRequireDefinitionOrComponentLookups() {
        final var rewriter = mock(ItemRewriter.class, CALLS_REAL_METHODS);
        final var empty = mock(BedrockItem.class);
        when(empty.isEmpty()).thenReturn(true);
        assertEquals("", rewriter.itemHoverText(empty));
        verify(rewriter, never()).itemIdentifier(empty);
        final var unknown = mock(BedrockItem.class);
        final var data = stack(9, 2);
        when(unknown.tag()).thenReturn(data);
        doReturn(null).when(rewriter).itemIdentifier(unknown);
        assertNull(rewriter.itemHoverText(unknown));
        data.remove("ench");
        assertEquals("§o§fTitle§r\n§5§oDetails", rewriter.itemHoverText(unknown));
    }

    @Test
    void blockListSectionsFollowTheShowTagsRuleAndRequireBuiltinBlockNames() {
        final var user = mock(UserConnection.class);
        final var rules = mock(GameRulesStorage.class);
        final var blocks = mock(BlockStateRewriter.class);
        final var resources = mock(ResourcePackStorage.class, RETURNS_DEEP_STUBS);
        when(user.get(GameRulesStorage.class)).thenReturn(rules);
        when(user.get(BlockStateRewriter.class)).thenReturn(blocks);
        when(user.get(ResourcePackStorage.class)).thenReturn(resources);
        when(resources.getTexts().translate(anyString())).thenAnswer(call -> Map.of("item.canBreak", "Can break:",
                "tile.stone.stone.name", "Stone").getOrDefault(call.getArgument(0), call.getArgument(0)));
        final var rewriter = mock(ItemRewriter.class, CALLS_REAL_METHODS);
        doReturn(user).when(rewriter).user();
        final var item = mock(BedrockItem.class);
        final var data = stack(9, 2);
        data.remove("ench");
        when(item.tag()).thenReturn(data);
        when(item.canBreak()).thenReturn(new String[]{"stone"});
        doReturn(null).when(rewriter).itemIdentifier(item);
        when(blocks.restrictionBlocks(any())).thenReturn(Set.of("minecraft:stone"));
        when(rules.getGameRule("showTags")).thenReturn(true);
        assertEquals("§o§fTitle§r\n§5§oDetails\n\n§7Can break:\n§8Stone§r", rewriter.itemHoverText(item));
        when(rules.getGameRule("showTags")).thenReturn(false);
        assertEquals("§o§fTitle§r\n§5§oDetails", rewriter.itemHoverText(item));
        when(rules.getGameRule("showTags")).thenReturn(true);
        when(blocks.restrictionBlocks(any())).thenReturn(Set.of("pack:custom_block"));
        assertNull(rewriter.itemHoverText(item));
    }

    @Test
    void lockDetailsAndRetentionFollowAuthoredLoreAndTheShowTagsRule() {
        final var user = mock(UserConnection.class);
        final var rules = mock(GameRulesStorage.class);
        final var resources = mock(ResourcePackStorage.class, RETURNS_DEEP_STUBS);
        when(user.get(GameRulesStorage.class)).thenReturn(rules);
        when(user.get(ResourcePackStorage.class)).thenReturn(resources);
        final var strings = Map.of(
                "item.itemLock.cantMove", "Fixed slot",
                "item.itemLock.cantDrop", "Backpack only",
                "item.itemLock.hoverText.cantBe.moved", "move",
                "item.itemLock.hoverText.cantBe.dropped", "drop",
                "item.itemLock.hoverText.cantBe.removed", "remove",
                "item.itemLock.hoverText.cantBe.craftedWith", "craft",
                "item.itemLock.keepOnDeath", "Retained");
        when(resources.getTexts().translate(anyString())).thenAnswer(call -> strings.get(call.<String>getArgument(0)));
        final var rewriter = mock(ItemRewriter.class, CALLS_REAL_METHODS);
        doReturn(user).when(rewriter).user();
        final CompoundTag data = stack(9, 2);
        data.remove("ench");
        data.putByte("minecraft:item_lock", (byte) 1);
        data.putBoolean("minecraft:keep_on_death", true);
        final BedrockItem item = new BedrockItem(306, (short) 0, (byte) 7, data);
        doReturn(null).when(rewriter).itemIdentifier(item);
        final String lore = "§o§fTitle§r\n§5§oDetails";
        final String common = "\n    - drop\n    - remove\n    - craft";
        when(rules.getGameRule("showTags")).thenReturn(true);
        assertEquals(lore + "\n§fFixed slot\n    - move" + common + "\nRetained", rewriter.itemHoverText(item));

        when(rules.getGameRule("showTags")).thenReturn(false);
        assertEquals(lore, rewriter.itemHoverText(item));
        when(rules.getGameRule("showTags")).thenReturn(true);
        data.putByte("minecraft:item_lock", (byte) 2);
        assertEquals(lore + "\n§fBackpack only" + common + "\nRetained", rewriter.itemHoverText(item));
        data.putInt("minecraft:item_lock", 1);
        assertEquals(lore + "\nRetained", rewriter.itemHoverText(item));
        data.putBoolean("minecraft:keep_on_death", false);
        assertEquals(lore, rewriter.itemHoverText(item));
    }

    @Test
    void keepsEnchantmentAndDamageBeforeTheAuthoredLore() {
        final var data = stack(9, 2);
        assertEquals("§o§bTitle§r\n§r§9Sharpness II§r\n§9+6 Attack Damage§r\n§5§oDetails",
                NativeEquipmentHoverText.describe(false, "minecraft:wooden_sword", data, key -> TEXT.getOrDefault(key, key)));
        data.getCompoundTag("display").putString("Name", "§r ");
        assertTrue(NativeEquipmentHoverText.describe(false, "minecraft:diamond_sword", data, Function.identity())
                .startsWith("§o§b§r §r\n§r§9enchantment.damage.all enchantment.level.2§r\n§9+9 "));
        final var entries = data.getListTag("ench", CompoundTag.class);
        final var duplicate = new CompoundTag();
        duplicate.putShort("id", (short) 9);
        duplicate.putShort("lvl", (short) 5);
        entries.add(duplicate);
        assertTrue(NativeEquipmentHoverText.describe(false, "minecraft:wooden_sword", data, key -> TEXT.getOrDefault(key, key))
                .contains("\n§9+6 Attack Damage§r"));
    }

    @Test
    void keepsDyedArmorSectionsAndCurrentLanguageBeforeLore() {
        final var data = stack(0, 4);
        data.putInt("customColor", 65280);
        assertEquals("§o§bTitle§r\n§r§9Protection IV§r§r\n§9+3 Armor§r\n\nDyed\n§5§oDetails",
                NativeEquipmentHoverText.describe(false, "minecraft:leather_chestplate", data, key -> TEXT.getOrDefault(key, key)));
        final String translated = NativeEquipmentHoverText.describe(false, "minecraft:leather_chestplate", data,
                key -> key.equals("item.dyed") ? "Teint" : TEXT.getOrDefault(key, key));
        assertTrue(translated.contains("\n\nTeint\n§5§oDetails"));
        assertNull(NativeEquipmentHoverText.describe(false, "custom:leather_chestplate", data, Function.identity()));
        data.put("Trim", new CompoundTag());
        assertNull(NativeEquipmentHoverText.describe(false, "minecraft:leather_chestplate", data, Function.identity()));
    }

    private static CompoundTag stack(final int id, final int level) {
        final var data = new CompoundTag();
        final var display = new CompoundTag();
        display.putString("Name", "Title");
        final var lore = new ListTag<>(StringTag.class);
        lore.add(new StringTag("Details"));
        display.put("Lore", lore);
        data.put("display", display);
        final var enchantment = new CompoundTag();
        enchantment.putShort("id", (short) id);
        enchantment.putShort("lvl", (short) level);
        final var entries = new ListTag<>(CompoundTag.class);
        entries.add(enchantment);
        data.put("ench", entries);
        return data;
    }

}

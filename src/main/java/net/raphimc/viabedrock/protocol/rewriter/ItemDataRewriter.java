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
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.nbt.tag.*;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.data.StructuredData;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.libs.fastutil.ints.IntSortedSets;
import com.viaversion.viaversion.api.minecraft.item.data.BlockStateProperties;
import com.viaversion.viaversion.api.minecraft.item.data.BannerPatternLayer;
import net.raphimc.viabedrock.protocol.data.enums.DyeColor;
import net.raphimc.viabedrock.protocol.data.generated.java.RegistryKeys;
import com.viaversion.viaversion.api.minecraft.item.data.Enchantments;
import com.viaversion.viaversion.protocols.v26_3to26_4.data.MaxDamage26_4;
import com.viaversion.viaversion.api.minecraft.item.data.EnumTypes;
import com.viaversion.viaversion.api.minecraft.item.data.FilterableComponent;
import com.viaversion.viaversion.api.minecraft.item.data.FilterableString;
import com.viaversion.viaversion.api.minecraft.item.data.Instrument1_21_2;
import com.viaversion.viaversion.api.minecraft.item.data.PotionContents;
import com.viaversion.viaversion.api.minecraft.item.data.PotionEffect;
import com.viaversion.viaversion.api.minecraft.item.data.PotionEffectData;
import com.viaversion.viaversion.api.minecraft.item.data.SuspiciousStewEffect;
import com.viaversion.viaversion.api.minecraft.item.data.TooltipDisplay;
import com.viaversion.viaversion.api.minecraft.item.data.WritableBook;
import com.viaversion.viaversion.api.minecraft.item.data.WrittenBook;
import com.viaversion.viaversion.api.minecraft.item.data.trim.ArmorTrim26_3;
import com.viaversion.viaversion.util.Key;
import com.viaversion.viaversion.libs.mcstructs.text.utils.TextUtils;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.util.RegistryUtil;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.Enchant_Type;
import net.raphimc.viabedrock.protocol.model.BannerPatterns;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FireworkData;
import net.raphimc.viabedrock.protocol.rewriter.blockentity.DecoratedPotBlockEntityRewriter;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.model.ItemAirUseProperties;
import net.raphimc.viabedrock.protocol.model.ItemAnimationData;
import net.raphimc.viabedrock.api.model.NativeItemStackData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.logging.Level;

public final class ItemDataRewriter {

    public static final String BEDROCK_STACK_TAG = "viabedrock:item_stack";
    public static final String BEDROCK_IDENTIFIER_TAG = "viabedrock:item_identifier";
    public static final String BEDROCK_ANIMATION_TAG = "viabedrock:item_animation";
    public static final String BEDROCK_USE_DURATION_TAG = "viabedrock:item_use_duration";
    public static final String BEDROCK_BLOCK_PLACER_TAG = "viabedrock:block_placer";
    public static final String BEDROCK_AIR_USE_TAG = "viabedrock:item_air_use";
    public static final String BEDROCK_TIMED_USE_TAG = "viabedrock:item_timed_use_ticks";
    public static final String BEDROCK_CHARGE_ON_DRAW_TAG = "viabedrock:charge_on_draw";
    public static final String BEDROCK_USE_RELEASE_TAG = "viabedrock:item_use_release";

    public static final int MAX_BOOK_PAGES = 100;
    public static final int MAX_WRITABLE_PAGE_LENGTH = 1024;
    public static final int MAX_BOOK_TITLE_LENGTH = 32;

    static final int MAX_LORE_LINES = 256;

    // Indexed by Bedrock auxiliary value. Durations are in ticks (1.26.70.3, 0x14415cf80).
    private static final SuspiciousStewEffect[] STEW_EFFECTS = {
            stew("night_vision", 100), stew("jump_boost", 100), stew("weakness", 140), stew("blindness", 140),
            stew("poison", 220), stew("saturation", 6), stew("saturation", 6), stew("fire_resistance", 60),
            stew("regeneration", 140), stew("wither", 140), stew("night_vision", 100), stew("blindness", 140),
            stew("nausea", 140)
    };

    static int javaDamage(final Item javaItem, final int bedrockDamage) {
        final var components = javaItem.dataContainer();
        final Integer customMax = components.get(StructuredDataKey.MAX_DAMAGE);
        final int maxDamage = customMax != null ? customMax : MaxDamage26_4.maxDamage(javaItem.identifier());
        int damage = Math.max(0, bedrockDamage);
        // Java 26.4 rejects breakable item templates with no durability left.
        if (maxDamage > 0 && !components.hasValue(StructuredDataKey.UNBREAKABLE1_21_5)) {
            damage = Math.min(damage, maxDamage - 1);
        }
        return damage;
    }

    static void applyJavaOverride(final CompoundTag override, final StructuredDataContainer data, final CompoundTag registries) {
        final PotionContents potionContents = potionContents(override);
        if (potionContents != null) {
            data.set(StructuredDataKey.POTION_CONTENTS1_21_2, potionContents);
        }

        final BlockStateProperties blockState = blockStateProperties(override.getCompoundTag("BlockStateTag"));
        if (blockState != null) {
            data.set(StructuredDataKey.BLOCK_STATE, blockState);
        }

        if (override.get("instrument") instanceof StringTag instrument) {
            final CompoundTag instrumentRegistry = registries.getCompoundTag("minecraft:instrument");
            final int instrumentId = registryIndex(instrumentRegistry, instrument.getValue());
            if (instrumentId >= 0) {
                data.set(StructuredDataKey.INSTRUMENT26_3, Holder.<Instrument1_21_2>of(instrumentId));
            }
        }
    }

    static Tag[] itemLore(final CompoundTag display) {
        return itemLore(display, Function.identity());
    }

    static Tag[] itemLore(final CompoundTag display, final Function<String, String> translator) {
        if (!(display.get("Lore") instanceof ListTag<?> lore)) {
            return null;
        }
        final List<Tag> lines = new ArrayList<>();
        for (final Tag entry : lore) {
            final String text = entry instanceof StringTag value ? TextUtil.resolveRawText(value.getValue(), translator) : "";
            // Each native entry starts purple and italic. Split after parsing so
            // formatting carries across embedded LF without leaking to the next entry.
            for (final var line : TextUtils.split(TextUtil.stringToTextComponent("§5§o" + text), "\n", false)) {
                lines.add(TextUtil.textComponentToNbt(line));
                // Java counts rendered lines, including embedded line breaks inside a single Bedrock entry.
                if (lines.size() == MAX_LORE_LINES) {
                    return lines.toArray(Tag[]::new);
                }
            }
        }
        return lines.toArray(Tag[]::new);
    }

    static PotionContents potionContents(final CompoundTag override) {
        Integer potion = null;
        if (override.get("Potion") instanceof StringTag potionTag) {
            final int id = enumIndex(EnumTypes.POTION.keys(), potionTag.getValue());
            if (id >= 0) {
                potion = id;
            }
        }

        final Integer customColor = override.get("CustomPotionColor") instanceof NumberTag color ? color.asInt() : null;
        final List<PotionEffect> effects = new ArrayList<>();
        if (override.get("custom_potion_effects") instanceof ListTag<?> customEffects) {
            for (Tag effectTag : customEffects) {
                if (!(effectTag instanceof CompoundTag effect) || !(effect.get("id") instanceof StringTag idTag)) {
                    continue;
                }
                final int effectId = enumIndex(EnumTypes.MOB_EFFECT.keys(), idTag.getValue());
                if (effectId < 0) {
                    continue;
                }
                final int amplifier = effect.get("amplifier") instanceof NumberTag value ? value.asInt() : 0;
                final int duration = effect.get("duration") instanceof NumberTag value ? value.asInt() : 0;
                final boolean ambient = effect.get("ambient") instanceof NumberTag value && value.asByte() != 0;
                final boolean showParticles = !(effect.get("show_particles") instanceof NumberTag value) || value.asByte() != 0;
                final boolean showIcon = !(effect.get("show_icon") instanceof NumberTag value) || value.asByte() != 0;
                effects.add(new PotionEffect(effectId, new PotionEffectData(amplifier, duration, ambient, showParticles, showIcon, null)));
            }
        }

        return potion == null && customColor == null && effects.isEmpty()
                ? null : new PotionContents(potion, customColor, effects.toArray(PotionEffect[]::new));
    }

    static BlockStateProperties blockStateProperties(final CompoundTag blockState) {
        if (blockState == null || blockState.isEmpty()) {
            return null;
        }
        final Map<String, String> properties = new HashMap<>();
        for (Map.Entry<String, Tag> entry : blockState.entrySet()) {
            if (entry.getValue() instanceof StringTag string) {
                properties.put(entry.getKey(), string.getValue());
            } else if (entry.getValue() instanceof NumberTag number) {
                properties.put(entry.getKey(), Integer.toString(number.asInt()));
            }
        }
        return properties.isEmpty() ? null : new BlockStateProperties(properties);
    }

    static int registryIndex(final CompoundTag registry, final String identifier) {
        if (registry == null) {
            return -1;
        }
        int index = 0;
        for (String key : registry.keySet()) {
            if (Key.of(key).equals(Key.of(identifier))) {
                return index;
            }
            index++;
        }
        return -1;
    }

    private static int enumIndex(final Key[] keys, final String identifier) {
        final Key key = Key.of(identifier);
        for (int index = 0; index < keys.length; index++) {
            if (keys[index].equals(key)) {
                return index;
            }
        }
        return -1;
    }

    private static String bookText(final String text, final int limit) {
        if (text.length() <= limit) {
            return text;
        }
        // Java counts UTF-16 code units. Keep a character that crosses the boundary intact on the Bedrock stack.
        return text.substring(0, Character.isHighSurrogate(text.charAt(limit - 1)) ? limit - 1 : limit);
    }

    public static String writablePageText(final String text) {
        return bookText(text, MAX_WRITABLE_PAGE_LENGTH);
    }

    /** Decode before truncation so the editor can compare its visible text without rewriting an untouched page. */
    public static FilterableString bookPage(final Tag page, final Function<String, String> translator) {
        if (!(page instanceof CompoundTag content)) {
            return new FilterableString("", null);
        }
        final String text = TextUtil.resolveRawText(content.getString("text", ""), translator);
        final String filtered = content.get("filteredText") instanceof StringTag value
                ? TextUtil.resolveRawText(value.getValue(), translator) : null;
        return new FilterableString(text, filtered);
    }

    static WritableBook writableBook(final CompoundTag bedrockTag, final Function<String, String> translator) {
        if (!(bedrockTag.get("pages") instanceof ListTag<?> pages)) {
            return null;
        }
        final FilterableString[] javaPages = new FilterableString[Math.min(pages.size(), MAX_BOOK_PAGES)];
        for (int index = 0; index < javaPages.length; index++) {
            final FilterableString page = bookPage(pages.get(index), translator);
            javaPages[index] = new FilterableString(writablePageText(page.raw()),
                    page.filtered() != null ? writablePageText(page.filtered()) : null);
        }
        return new WritableBook(javaPages);
    }

    static WrittenBook writtenBook(final CompoundTag bedrockTag, final Function<String, String> translator) {
        if (!(bedrockTag.get("pages") instanceof ListTag<?> pages)) {
            return null;
        }
        final FilterableComponent[] javaPages = new FilterableComponent[Math.min(pages.size(), MAX_BOOK_PAGES)];
        for (int index = 0; index < javaPages.length; index++) {
            final FilterableString page = bookPage(pages.get(index), translator);
            javaPages[index] = new FilterableComponent(TextUtil.stringToNbt(page.raw()),
                    page.filtered() != null ? TextUtil.stringToNbt(page.filtered()) : null);
        }
        final FilterableString title = new FilterableString(bookText(bedrockTag.getString("title", ""), MAX_BOOK_TITLE_LENGTH), null);
        final int generation = bedrockTag.get("generation") instanceof NumberTag value
                ? Math.max(0, Math.min(value.asInt(), 3)) : 0;
        return new WrittenBook(title, bedrockTag.getString("author", ""), generation, javaPages, true);
    }

    static void handleShulkerBox(final CompoundTag tag, final Item box, final Function<CompoundTag, Item> convert) {
        final ListTag<CompoundTag> entries = tag.getListTag("Items", CompoundTag.class);
        if (entries == null || entries.isEmpty()) {
            return;
        }

        // A missing item template is null on the wire. A present template must contain a nonempty stack.
        final Item[] contents = new Item[27];
        for (final CompoundTag entry : entries) {
            final int slot = entry.getByte("Slot", (byte) -1);
            if (slot < 0 || slot >= contents.length) {
                continue;
            }

            final Item item = convert.apply(entry);
            if (item != null && !item.isEmpty()) {
                contents[slot] = item;
            }
        }
        box.dataContainer().set(VersionedTypes.V26_4.structuredDataKeys().container, contents);
    }

    public static CompoundTag chargedProjectile(final CompoundTag bedrockTag) {
        final CompoundTag charged = bedrockTag == null ? null : bedrockTag.getCompoundTag("chargedItem");
        if (charged == null || charged.getByte("Count") == 0) {
            return null;
        }
        // Only native ammunition may reach the nested converter or trigger a predicted shot.
        final String identifier = charged.getString("Name", "");
        return identifier.equals("minecraft:arrow") || identifier.equals("minecraft:firework_rocket") ? charged : null;
    }

    static Item[] chargedProjectiles(final CompoundTag bedrockTag, final Function<CompoundTag, Item> convert) {
        final CompoundTag charged = chargedProjectile(bedrockTag);
        if (charged == null) {
            return new Item[0];
        }
        final Item projectile = convert.apply(charged);
        return projectile == null || projectile.isEmpty() ? new Item[0] : new Item[]{projectile};
    }

    private static SuspiciousStewEffect stew(final String effect, final int ticks) {
        return new SuspiciousStewEffect(enumIndex(EnumTypes.MOB_EFFECT.keys(), "minecraft:" + effect), ticks);
    }

    /** Auxiliary variants translated by native item data rather than legacy mapping overrides. */
    static boolean hasNativeAuxiliaryValue(final String identifier, final int value) {
        return switch (identifier) {
            case "minecraft:ominous_bottle" -> value >= 0 && value <= 4;
            case "minecraft:suspicious_stew" -> value >= 0 && value < STEW_EFFECTS.length;
            // The explosion component carries the actual colors; this value is the native creative color index.
            case "minecraft:firework_star" -> value >= 0 && value <= 15;
            // Native item_aliases map legacy dye index 3 to cocoa beans; Geyser servers send that value.
            case "minecraft:cocoa_beans" -> value == 3;
            default -> false;
        };
    }

    /**
     * Native ArmorTrim reads the string Pattern and Material ids from the stack's Trim compound. Vanilla Bedrock
     * ids match the Java registry keys; an id without a Java entry stays native-only.
     */
    static ArmorTrim26_3 armorTrim(final CompoundTag tag, final CompoundTag registries) {
        if (!(tag.get("Trim") instanceof CompoundTag trim)
                || !(trim.get("Material") instanceof StringTag material)
                || !(trim.get("Pattern") instanceof StringTag pattern)) {
            return null;
        }
        final int materialId = registryIndex(registries.getCompoundTag(RegistryKeys.TRIM_MATERIAL), material.getValue());
        final int patternId = registryIndex(registries.getCompoundTag(RegistryKeys.TRIM_PATTERN), pattern.getValue());
        return materialId < 0 || patternId < 0 ? null : new ArmorTrim26_3(Holder.of(materialId), Holder.of(patternId));
    }

    public static BannerPatternLayer[] bannerPatterns(final CompoundTag tag, final CompoundTag registry,
                                                     final Map<String, String> mappings) {
        return bannerPatterns(tag, registry, mappings, false);
    }

    private static BannerPatternLayer[] bannerPatterns(final CompoundTag tag, final CompoundTag registry,
                                                       final Map<String, String> mappings, final boolean shield) {
        final ListTag<CompoundTag> patterns = shield ? tag.getListTag("Patterns", CompoundTag.class) : BannerPatterns.layers(tag);
        if (patterns == null) {
            return new BannerPatternLayer[0];
        }
        final List<BannerPatternLayer> result = new ArrayList<>();
        for (int index = 0; index < (shield ? Math.min(6, patterns.size()) : patterns.size()); index++) {
            final CompoundTag layer = patterns.get(index);
            final String code = layer.getString("Pattern", "");
            final String name = shield ? mappings.getOrDefault(code, "minecraft:base") : mappings.get(code);
            final int value = layer.getInt("Color", DyeColor.BLACK.bedrockId());
            final DyeColor color = shield ? DyeColor.getByBedrockId(value & 255, DyeColor.PURPLE) : DyeColor.getByBedrockId(value);
            final int id = name == null ? -1 : registryIndex(registry, name);
            if (id >= 0 && color != null) {
                result.add(new BannerPatternLayer(Holder.of(id), color.javaId()));
            }
        }
        return result.toArray(BannerPatternLayer[]::new);
    }

    // BedrockTag can be null
    public static void handleItem(final UserConnection user, final String identifier, final BedrockItem bedrockItem, final CompoundTag bedrockTag, final Item javaItem) {

        if (identifier.equals("minecraft:ominous_bottle")
                && hasNativeAuxiliaryValue(identifier, bedrockItem.data() & 0xFFFF)) {
            javaItem.dataContainer().set(StructuredDataKey.OMINOUS_BOTTLE_AMPLIFIER, bedrockItem.data() & 0xFFFF);
        } else if (identifier.equals("minecraft:suspicious_stew") && hasNativeAuxiliaryValue(identifier, bedrockItem.data())) {
            javaItem.dataContainer().set(StructuredDataKey.SUSPICIOUS_STEW_EFFECTS,
                    new SuspiciousStewEffect[]{STEW_EFFECTS[bedrockItem.data()]});
        }

        if (identifier.equals("minecraft:firework_rocket")) {
            javaItem.dataContainer().set(StructuredDataKey.FIREWORKS,
                    FireworkData.fireworks(bedrockTag == null ? null : bedrockTag.getCompoundTag("Fireworks")));
        } else if (identifier.equals("minecraft:firework_star") && bedrockTag != null
                && bedrockTag.get("FireworksItem") instanceof CompoundTag explosion) {
            javaItem.dataContainer().set(StructuredDataKey.FIREWORK_EXPLOSION, FireworkData.explosion(explosion));
        }

        if (identifier.equals("minecraft:crossbow")) {
            javaItem.dataContainer().set(VersionedTypes.V26_4.structuredDataKeys().chargedProjectiles,
                    chargedProjectiles(bedrockTag, user.get(ItemRewriter.class)::javaItemStack));
        }

        if (bedrockTag != null) {
            if (identifier.equals("minecraft:decorated_pot") && bedrockTag.get("sherds") instanceof ListTag<?> sherds) {
                final var decorations = DecoratedPotBlockEntityRewriter.itemDecorations(sherds);
                if (decorations != null) {
                    javaItem.dataContainer().set(VersionedTypes.V26_4.structuredDataKeys().potDecorations, decorations);
                }
            }

            if (bedrockTag.get("display") instanceof CompoundTag display) {
                final Tag[] lore = itemLore(display, user.get(ResourcePackStorage.class).getTexts().lookup());
                if (lore != null) {
                    javaItem.dataContainer().set(StructuredDataKey.LORE, lore);
                }
            }

            final ArmorTrim26_3 trim = armorTrim(bedrockTag, BedrockProtocol.MAPPINGS.getJavaRegistries());
            if (trim != null) {
                javaItem.dataContainer().set(StructuredDataKey.TRIM26_3, trim);
            }

            if (identifier.equals("minecraft:banner") || identifier.equals("minecraft:shield")) {
                javaItem.dataContainer().set(StructuredDataKey.BANNER_PATTERNS,
                        bannerPatterns(bedrockTag, BedrockProtocol.MAPPINGS.getJavaRegistries().getCompoundTag(RegistryKeys.BANNER_PATTERN),
                                BedrockProtocol.MAPPINGS.getBedrockToJavaBannerPatterns(), identifier.equals("minecraft:shield")));
                if (identifier.equals("minecraft:banner") && BannerPatterns.isOminous(bedrockTag)) {
                    // The layers approximate a single Bedrock design and are not loom instructions.
                    final int patternsId = javaItem.dataContainer().getData(StructuredDataKey.BANNER_PATTERNS).id();
                    javaItem.dataContainer().set(StructuredDataKey.TOOLTIP_DISPLAY26_4,
                            new TooltipDisplay(false, IntSortedSets.singleton(patternsId)));
                }
                final var patterns = bedrockTag.getListTag("Patterns", CompoundTag.class);
                if (identifier.equals("minecraft:shield") && (bedrockTag.get("Base") instanceof IntTag
                        || patterns != null && !patterns.isEmpty())) {
                    final int base = bedrockTag.getInt("Base", 0);
                    final DyeColor color = DyeColor.getByBedrockId(base == -1 ? 15 : base & 255, DyeColor.PURPLE);
                    javaItem.dataContainer().set(StructuredDataKey.BASE_COLOR, (int) color.javaId());
                }
            }

            if (identifier.equals("minecraft:writable_book")) {
                final WritableBook content = writableBook(bedrockTag, user.get(ResourcePackStorage.class).getTexts().lookup());
                if (content != null) {
                    javaItem.dataContainer().set(StructuredDataKey.WRITABLE_BOOK_CONTENT, content);
                }
            } else if (identifier.equals("minecraft:written_book")) {
                final WrittenBook content = writtenBook(bedrockTag, user.get(ResourcePackStorage.class).getTexts().lookup());
                if (content != null) {
                    javaItem.dataContainer().set(StructuredDataKey.WRITTEN_BOOK_CONTENT, content);
                }
            }

            if (bedrockTag.get("Damage") instanceof NumberTag durability) {
                javaItem.dataContainer().set(StructuredDataKey.DAMAGE, javaDamage(javaItem, durability.asInt()));
            }

            if (bedrockTag.get("ench") instanceof ListTag<?> enchantments) {

                final StructuredDataKey<Enchantments> key = identifier.equals("minecraft:enchanted_book")
                        ? StructuredDataKey.STORED_ENCHANTMENTS1_21_5 : StructuredDataKey.ENCHANTMENTS1_21_5;
                final StructuredData<Enchantments> enchantmentsData = javaItem.dataContainer().getData(key);
                final Enchantments javaEnchantments;
                if (enchantmentsData == null || enchantmentsData.isEmpty()) {
                    javaEnchantments = new Enchantments(true);
                } else {
                    javaEnchantments = enchantmentsData.value();
                }

                if (enchantments.isEmpty()) {
                    javaItem.dataContainer().set(StructuredDataKey.ENCHANTMENT_GLINT_OVERRIDE, true);
                }
                for (Tag enchantment : enchantments) {
                    if (enchantment instanceof CompoundTag compoundTag) {
                        //id and lvl must be a short. Else bedrock defaults to protection (id 0) and lvl 0 (TODO: implement the fallback)
                        if (compoundTag.get("id") instanceof ShortTag idTag && compoundTag.get("lvl") instanceof ShortTag levelTag) {
                            final Enchant_Type bedrockId = Enchant_Type.getByValue(idTag.asInt() & 0xFF);

                            if (bedrockId == null) {
                                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown enchantment with id " + idTag.asInt() + " and level " + levelTag.asInt());
                                continue;
                            }

                            final int level = bedrockItem.enchantmentLevel(bedrockId);

                            final String javaEnchantmentId = BedrockProtocol.MAPPINGS.getBedrockToJavaEnchantments().get(bedrockId);

                            //Update the java item with the enchantment
                            if (javaEnchantmentId != null) {
                                final CompoundTag enchantmentsRegistry = (CompoundTag) BedrockProtocol.MAPPINGS.getJavaRegistries().get("minecraft:enchantment");
                                final CompoundTag enchantmentEntry = (CompoundTag) enchantmentsRegistry.get(javaEnchantmentId);
                                if (enchantmentEntry == null) {
                                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Enchantment entry is null for enchantment " + javaEnchantmentId);
                                } else {
                                    final int javaId = RegistryUtil.getRegistryIndex(enchantmentsRegistry, enchantmentEntry);
                                    javaEnchantments.add(javaId, level);
                                }
                            } else {
                                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown enchantment with id " + bedrockId + " and level " + level);
                            }
                        }
                    }
                }

                javaItem.dataContainer().set(key, javaEnchantments);
            }

        }
    }

    /** Retain native identity and animation context across Java mappings and proxy connections. */
    static CompoundTag withBedrockItemData(final CompoundTag javaData, final String identifier, final ItemAnimationData animation, final NativeItemStackData nativeStack) {
        return withBedrockItemData(javaData, identifier, animation, nativeStack, ItemAirUseProperties.NONE);
    }

    static CompoundTag withBedrockItemData(final CompoundTag javaData, final String identifier, final ItemAnimationData animation,
                                         final NativeItemStackData nativeStack, final ItemAirUseProperties airUse) {
        final CompoundTag data = javaData == null ? new CompoundTag() : javaData.copy();
        data.putString(BEDROCK_IDENTIFIER_TAG, identifier);
        data.putBoolean(BEDROCK_AIR_USE_TAG, airUse.retainsAirUse());
        data.putBoolean(BEDROCK_USE_RELEASE_TAG, airUse.releaseOnStop());
        if (airUse.shooter() != null && airUse.shooter().chargeOnDraw() && chargedProjectile(nativeStack.userData()) != null) {
            data.putBoolean(BEDROCK_CHARGE_ON_DRAW_TAG, true);
        } else {
            data.remove(BEDROCK_CHARGE_ON_DRAW_TAG);
        }
        if (airUse.timedUseTicks() != null) {
            data.putInt(BEDROCK_TIMED_USE_TAG, airUse.timedUseTicks());
        } else {
            data.remove(BEDROCK_TIMED_USE_TAG);
        }
        data.put(BEDROCK_STACK_TAG, nativeStack.toTag());
        if (animation.useDurationTicks() != null) {
            data.putInt(BEDROCK_USE_DURATION_TAG, animation.useDurationTicks());
        } else {
            data.remove(BEDROCK_USE_DURATION_TAG);
        }
        final CompoundTag renderData = animation.renderTag();
        if (!renderData.isEmpty()) {
            data.put(BEDROCK_ANIMATION_TAG, renderData);
        } else {
            data.remove(BEDROCK_ANIMATION_TAG);
        }
        return data;
    }

    private ItemDataRewriter() {
    }

}

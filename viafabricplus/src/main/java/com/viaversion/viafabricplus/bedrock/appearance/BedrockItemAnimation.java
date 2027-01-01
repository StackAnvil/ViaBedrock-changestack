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
package com.viaversion.viafabricplus.bedrock.appearance;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.raphimc.viabedrock.protocol.model.ItemAnimationData;

/**
 * The target player's item queries use remaining ticks and distinguish equipped and rendered hands.
 */
public record BedrockItemAnimation(
        Item mainHand,
        Item offHand,
        Item renderedMainHand,
        Item renderedOffHand,
        int remainingTicks) {

    /** Keep elapsed use ticks unchanged when Java and native item durations differ. */
    public static int remainingTicks(final int nativeMax, final int javaMax,
                                     final int javaRemaining, final boolean using) {
        if (!using || javaRemaining <= 0 || nativeMax <= 0) {
            return 0;
        }
        final long elapsed = Math.max(0L, (long) javaMax - javaRemaining);
        return (int) Math.max(0L, (long) nativeMax - elapsed);
    }

    public Map<String, Object> queries() {
        final var kinetic = this.mainHand.animation().kineticWeapon();
        final Integer swingTicks = this.mainHand.animation().swingDurationTicks();
        final Map<String, Object> queries = new HashMap<>(Map.of(
                "kinetic_weapon_delay", kinetic == null ? 0 : kinetic.delay(),
                "kinetic_weapon_damage_duration", kinetic == null ? 0 : kinetic.damageDuration(),
                "kinetic_weapon_knockback_duration", kinetic == null ? 0 : kinetic.knockbackDuration(),
                "kinetic_weapon_dismount_duration", kinetic == null ? 0 : kinetic.dismountDuration(),
                "base_swing_duration", (swingTicks == null ? 6 : swingTicks) * 0.05F,
                "main_hand_item_use_duration",
                        this.mainHand.name().isEmpty() ? 0 : this.remainingTicks,
                "main_hand_item_max_duration",
                        this.mainHand.name().isEmpty() ? 0 : this.mainHand.maxUseTicks(),
                "item_remaining_use_duration", (BedrockActorAnimation.Query) this::remaining,
                "item_is_charged",
                        (BedrockActorAnimation.Query)
                                arguments -> {
                                    final Item item = this.hand(arguments, false);
                                    return item != null && item.charged();
                                },
                "get_equipped_item_name",
                        (BedrockActorAnimation.Query)
                                arguments -> {
                                    final boolean rendered =
                                            arguments.size() == 2
                                                    && arguments.get(1) instanceof Number number
                                                    && number.floatValue() != 0;
                                    final Item item = this.hand(arguments, rendered);
                                    return item == null ? "" : item.name();
                                }));
        // Target 1.26.60.5 query.is_item_equipped (0x142cc2820) selects a hand like item_is_charged and tests for an item.
        queries.put("is_item_equipped", (BedrockActorAnimation.Query) arguments -> {
            final Item item = arguments.size() > 1 ? null : this.hand(arguments, false);
            return item != null && !item.name().isEmpty();
        });
        return Map.copyOf(queries);
    }

    public static Map<String, Object> equipmentQueries(final Map<String, Item> equipment) {
        final Map<String, Item> snapshot = Map.copyOf(equipment);
        return Map.of("is_item_name_any", (BedrockActorAnimation.Query) arguments -> {
            if (arguments.size() < 2 || !(arguments.getFirst() instanceof String slot)) {
                return false;
            }
            final Item item = snapshot.get(slot);
            if (item == null) {
                return false;
            }
            int firstName = 1;
            if (arguments.get(1) instanceof Number index) {
                if (index.floatValue() != 0) {
                    return false;
                }
                firstName++;
            }
            for (final Object name : arguments.subList(firstName, arguments.size())) {
                if (item.identifier().equals(name)) {
                    return true;
                }
            }
            return false;
        }, "equipped_item_any_tag", (BedrockActorAnimation.Query) arguments -> {
            if (arguments.size() < 2 || !(arguments.getFirst() instanceof String slot)) {
                return false;
            }
            final Item item = snapshot.get(slot);
            if (item == null) {
                return false;
            }
            for (final Object tag : arguments.subList(1, arguments.size())) {
                if (tag instanceof String name && item.animation().tags().contains(name)) {
                    return true;
                }
            }
            return false;
        });
    }

    private Item hand(final List<Object> arguments, final boolean rendered) {
        if (arguments.isEmpty() || "main_hand".equals(arguments.getFirst())) {
            return rendered ? this.renderedMainHand : this.mainHand;
        }
        if ("off_hand".equals(arguments.getFirst())) {
            return rendered ? this.renderedOffHand : this.offHand;
        }
        if (arguments.getFirst() instanceof Number number && Float.isFinite(number.floatValue())) {
            return switch ((int) number.floatValue()) {
                case 0 -> rendered ? this.renderedMainHand : this.mainHand;
                case 1 -> rendered ? this.renderedOffHand : this.offHand;
                default -> null;
            };
        }
        return null;
    }

    private float remaining(final List<Object> arguments) {
        if (arguments.size() > 2) {
            return 0;
        }
        Item item = this.mainHand;
        Number normalization = null;
        if (!arguments.isEmpty()) {
            final Object first = arguments.getFirst();
            if (first instanceof String slot) {
                item =
                    switch (slot) {
                        case "main_hand" -> this.mainHand;
                        case "off_hand" -> this.offHand;
                        default -> null;
                    };
                if (arguments.size() == 2) {
                    if (!(arguments.get(1) instanceof Number number)) {
                        return 0;
                    }
                    normalization = number;
                }
            } else if (first instanceof Number number && arguments.size() == 1) {
                normalization = number;
            } else {
                return 0;
            }
        }
        if (item == null || item.name().isEmpty()) {
            return 0;
        }
        if (normalization == null) {
            // The target retains the ticks-to-seconds bug for an explicit slot-only argument.
            return this.remainingTicks * (arguments.isEmpty() ? 0.05F : 20F);
        }
        if (item.maxUseTicks() < 1) {
            return 0;
        }
        return normalization.floatValue()
                * Math.clamp((float) this.remainingTicks / item.maxUseTicks(), 0, 1);
    }

    public record Item(String identifier, int maxUseTicks, boolean charged, ItemAnimationData animation) {
        public static final Item EMPTY = new Item("", 0, false, ItemAnimationData.EMPTY);

        public Item {
            if (!identifier.isEmpty() && identifier.indexOf(':') < 0) {
                identifier = "minecraft:" + identifier;
            }
        }

        /** The deprecated equipped-name query returns the path, while name matching retains the namespace. */
        public String name() {
            return this.identifier.substring(this.identifier.indexOf(':') + 1);
        }

        public static Item fromIdentifiers(final String bedrockIdentifier, final String javaName,
                                           final int maxUseTicks, final boolean charged, final ItemAnimationData animation) {
            final String name = bedrockIdentifier == null || bedrockIdentifier.isEmpty()
                    ? javaName : bedrockIdentifier;
            return new Item(name, animation.useDurationTicks() == null ? maxUseTicks : animation.useDurationTicks(), charged, animation);
        }
    }

    public enum Action {
        OTHER,
        TRIDENT,
        SPYGLASS,
        GOAT_HORN,
        BRUSH
    }

    /** The native player keeps the active use stack separate from its equipped hands. */
    public record Use(Item activeItem, Item mainHand, int remainingTicks, Action mainHandAction) {
        public Map<String, Float> variables() {
            final boolean active = !this.activeItem.name().isEmpty();
            final int elapsed = this.activeItem.maxUseTicks() - this.remainingTicks;
            final int startupTicks = this.activeItem.maxUseTicks() - 24;
            final int intervalTicks = elapsed - startupTicks;
            final boolean specialized = !this.mainHand.name().isEmpty() && this.remainingTicks > 0;
            final boolean brandishing = specialized && this.mainHandAction == Action.TRIDENT;
            return Map.of(
                    "use_item_startup_progress",
                            !active
                                    ? 0F
                                    : intervalTicks > 0
                                            ? 1F
                                            : 1F - (float) -intervalTicks / startupTicks,
                    "use_item_interval_progress",
                            active && intervalTicks > 0 ? (intervalTicks & 3) * 0.25F : 0F,
                    "is_brandishing_spear", brandishing ? 1F : 0F,
                    "charge_amount",
                            brandishing
                                    ? Math.clamp(
                                            (this.mainHand.maxUseTicks() - this.remainingTicks)
                                                    / 10F,
                                            0,
                                            1)
                                    : 0F,
                    "is_holding_spyglass",
                            specialized && this.mainHandAction == Action.SPYGLASS ? 1F : 0F,
                    "is_tooting_goat_horn",
                            specialized && this.mainHandAction == Action.GOAT_HORN ? 1F : 0F,
                    "is_using_brush", specialized && this.mainHandAction == Action.BRUSH ? 1F : 0F);
        }
    }

}

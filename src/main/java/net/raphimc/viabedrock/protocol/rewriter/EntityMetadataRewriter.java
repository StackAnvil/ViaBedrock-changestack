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
/*
 * Portions Copyright (C) 2026 Peaks2000 - https://github.com/Peaks2000/ViaBedrock
 *
 * The creeper SWELL_DIR and IS_IGNITED translation is adapted from Peaks2000's ViaBedrock fork:
 * https://github.com/Peaks2000/ViaBedrock/commit/1e8a269e2b8ec238fdc545603e70050e10f1bc72
 * Modified by StackAnvil in 2026: inlined the swell direction and documented the native swell rules.
 */
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.EulerAngle;
import com.viaversion.viaversion.api.minecraft.VillagerData;
import com.viaversion.viaversion.api.minecraft.Particle;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityDataType;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.util.Key;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.entity.ArmadilloEntity;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.CustomEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.model.entity.LivingEntity;
import net.raphimc.viabedrock.api.util.MathUtil;
import net.raphimc.viabedrock.api.util.RegistryUtil;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.api.model.entity.properties.EntityProperty;
import net.raphimc.viabedrock.api.model.entity.properties.EntityPropertyList;
import net.raphimc.viabedrock.protocol.storage.EntityPropertyTracker;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ParticleType;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.data.generated.java.RegistryKeys;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.InteractionHand;
import net.raphimc.viabedrock.protocol.model.EntityAttribute;
import net.raphimc.viabedrock.protocol.model.EntityProperties;
import net.raphimc.viabedrock.protocol.storage.EntityReferenceTracker;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;

import net.raphimc.viabedrock.protocol.model.BedrockItem;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;
import java.util.logging.Level;

public final class EntityMetadataRewriter {

    private static final int VEHICLE_FULL_STRUCTURAL_INTEGRITY = 40;
    private static final int JAVA_PLAYER_AIR_SUPPLY = 300;

    public static boolean rewrite(final UserConnection user, final Entity entity, final ActorDataIds id, final EntityData entityData, final List<EntityData> javaEntityData) {
        final EntityTracker entityTracker = user.get(EntityTracker.class);

        switch (id) {
            case NAME, NAME_RAW_TEXT -> {
                final boolean npc = entity.type().equals("minecraft:npc");
                if (!shouldTranslateName(entity) || npc != (id == ActorDataIds.NAME_RAW_TEXT)) {
                    break;
                }
                if (npc) {
                    // The mannequin's default description would add another NPC label below the name.
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.DESCRIPTION),
                            VersionedTypes.V26_4.entityDataTypes().optionalComponentType, null));
                }
                final String name = entityData.value();
                final Tag javaName = name.isEmpty() ? null : TextUtil.stringToNbt(npc ? "§e" + name : name, user);
                javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.CUSTOM_NAME), VersionedTypes.V26_4.entityDataTypes().optionalComponentType, javaName));
                updateNameVisibility(entity, javaEntityData);
            }
            case NAMETAG_ALWAYS_SHOW -> {
                if (!shouldTranslateName(entity)) {
                    break;
                }
                updateNameVisibility(entity, javaEntityData);
            }
            case RESERVED_139 -> {
                updateLivingUse(entity, javaEntityData);
            }
            case RESERVED_0, RESERVED_092 -> { // Entity flags mask
                final Set<ActorFlags> bedrockFlags = entity.entityFlags();
                updateSharedFlags(entity, javaEntityData);
                updatePotionItem(user, entity, javaEntityData);

                updateLivingUse(entity, javaEntityData);
                if (id == ActorDataIds.RESERVED_0 && entity.javaType().is(EntityTypes26_4.WITCH)) {
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.USING_ITEM),
                            VersionedTypes.V26_4.entityDataTypes().booleanType, bedrockFlags.contains(ActorFlags.USINGITEM)));
                }

                // Fangs stay silent on Java from spawn. Bedrock flags still control their translated attack sound.
                if (entity.javaType() != EntityTypes26_4.EVOKER_FANGS) {
                    // Java wardens play their own heartbeat unless silent; the translation plays the server's heartbeat data instead.
                    final boolean javaSilent = bedrockFlags.contains(ActorFlags.SILENT) || entity.javaType() == EntityTypes26_4.WARDEN;
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.SILENT), VersionedTypes.V26_4.entityDataTypes().booleanType, javaSilent));
                }
                javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.NO_GRAVITY), VersionedTypes.V26_4.entityDataTypes().booleanType, !bedrockFlags.contains(ActorFlags.HAS_GRAVITY)));

                if (entity.javaType().is(EntityTypes26_4.END_CRYSTAL)) {
                    final boolean showBottom = bedrockFlags.contains(ActorFlags.SHOW_BOTTOM);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.SHOW_BOTTOM), VersionedTypes.V26_4.entityDataTypes().booleanType, showBottom));
                }

                if (entity.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_ARROW)) {
                    byte arrowBitMask = 0;
                    if (bedrockFlags.contains(ActorFlags.CRITICAL)) {
                        arrowBitMask |= 0x01;
                    }
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.FLAGS), VersionedTypes.V26_4.entityDataTypes().byteType, arrowBitMask));
                    if (entity.javaType().is(EntityTypes26_4.TRIDENT)) {
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.FOIL),
                                VersionedTypes.V26_4.entityDataTypes().booleanType, bedrockFlags.contains(ActorFlags.ENCHANTED)));
                    }
                }

                if (entity.javaType().isOrHasParent(EntityTypes26_4.MOB)) {
                    updateMobFlags(entity, javaEntityData);
                }

                if (entity.javaType().is(EntityTypes26_4.GHAST)) {
                    final boolean attacking = bedrockFlags.contains(ActorFlags.CHARGED);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.IS_CHARGING), VersionedTypes.V26_4.entityDataTypes().booleanType, attacking));
                }

                if (entity.javaType().is(EntityTypes26_4.SNOW_GOLEM)) {
                    final byte hasPumpkin = (byte) (bedrockFlags.contains(ActorFlags.SHEARED) ? 0 : 0x10);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.PUMPKIN), VersionedTypes.V26_4.entityDataTypes().byteType, hasPumpkin));
                }

                if (entity.javaType().is(EntityTypes26_4.ALLAY)) {
                    final boolean dancing = bedrockFlags.contains(ActorFlags.DANCING);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.DANCING), VersionedTypes.V26_4.entityDataTypes().booleanType, dancing));
                }

                if (entity.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_AGEABLE)) {
                    final boolean isBaby = bedrockFlags.contains(ActorFlags.BABY);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.BABY), VersionedTypes.V26_4.entityDataTypes().booleanType, isBaby));

                    if (hasBedrockBabyRenderCompensation(entity)) {
                        final EntityData scaleData = entity.entityData().get(ActorDataIds.RESERVED_038);
                        if (scaleData != null) {
                            updateScale(entity, readNumber(scaleData).floatValue(), javaEntityData);
                        }
                    }
                }

                if (entity.javaType().is(EntityTypes26_4.AXOLOTL)) {
                    final boolean playingDead = bedrockFlags.contains(ActorFlags.PLAYING_DEAD);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.PLAYING_DEAD), VersionedTypes.V26_4.entityDataTypes().booleanType, playingDead));
                }

                if (entity.javaType().is(EntityTypes26_4.BEE)) {
                    // Bedrock signals both edges of anger without sending an expiry tick.
                    final long angerEnd = bedrockFlags.contains(ActorFlags.ANGRY) ? Long.MAX_VALUE : 0L;
                    final int index = entity.getJavaEntityDataIndex(EntityDataFields.ANGER_END_TIME);
                    javaEntityData.removeIf(data -> data.id() == index);
                    javaEntityData.add(new EntityData(index, VersionedTypes.V26_4.entityDataTypes().longType, angerEnd));
                }

                if (entity.javaType().is(EntityTypes26_4.FOX)) {
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.FLAGS), VersionedTypes.V26_4.entityDataTypes().byteType, foxFlags(bedrockFlags)));
                }

                if (entity.javaType().is(EntityTypes26_4.PANDA)) {
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.FLAGS), VersionedTypes.V26_4.entityDataTypes().byteType, pandaFlags(bedrockFlags)));
                }

                if (entity.javaType().is(EntityTypes26_4.OCELOT)) {
                    final boolean isTrusting = bedrockFlags.contains(ActorFlags.TRUSTING);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.TRUSTING), VersionedTypes.V26_4.entityDataTypes().booleanType, isTrusting));
                }

                if (entity.javaType().is(EntityTypes26_4.SHEEP)) {
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.WOOL), VersionedTypes.V26_4.entityDataTypes().byteType, sheepWool(entity)));
                }

                if (entity.javaType().is(EntityTypes26_4.SNIFFER)) {
                    int sniffingState = 0;
                    if (bedrockFlags.contains(ActorFlags.IDLING)) {
                        sniffingState = 0;
                    } else if (bedrockFlags.contains(ActorFlags.FEELING_HAPPY)) {
                        sniffingState = 1;
                    } else if (bedrockFlags.contains(ActorFlags.SCENTING)) {
                        sniffingState = 2;
                    } else if (bedrockFlags.contains(ActorFlags.SNIFFING)) {
                        sniffingState = 3;
                    } else if (bedrockFlags.contains(ActorFlags.SEARCHING)) {
                        sniffingState = 4;
                    } else if (bedrockFlags.contains(ActorFlags.DIGGING)) {
                        sniffingState = 5;
                    } else if (bedrockFlags.contains(ActorFlags.RISING)) {
                        sniffingState = 6;
                    } else {
                        sniffingState = 0;
                    }

                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.STATE), VersionedTypes.V26_4.entityDataTypes().snifferState, sniffingState));
                }

                if (entity.javaType().is(EntityTypes26_4.STRIDER)) {
                    final boolean shaking = bedrockFlags.contains(ActorFlags.SHAKING);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.SUFFOCATING), VersionedTypes.V26_4.entityDataTypes().booleanType, shaking));
                }

                if (entity.javaType().is(EntityTypes26_4.TURTLE)) { //TODO: Test
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.HAS_EGG), VersionedTypes.V26_4.entityDataTypes().booleanType, bedrockFlags.contains(ActorFlags.IS_PREGNANT)));
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.LAYING_EGG), VersionedTypes.V26_4.entityDataTypes().booleanType, bedrockFlags.contains(ActorFlags.LAYING_EGG)));
                }

                if (entity.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_HORSE)) {
                    byte horseFlags = 0;
                    if (bedrockFlags.contains(ActorFlags.TAMED)) {
                        horseFlags |= 0x02;
                    }
                    if (bedrockFlags.contains(ActorFlags.EATING)) {
                        horseFlags |= 0x10;
                    }
                    // A camel can keep STANDING after a dash. It is not rearing like a horse.
                    if (bedrockFlags.contains(ActorFlags.STANDING) && !entity.javaType().isOrHasParent(EntityTypes26_4.CAMEL)) {
                        horseFlags |= 0x20;
                    }
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.FLAGS), VersionedTypes.V26_4.entityDataTypes().byteType, horseFlags));
                }

                if (entity.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_CHESTED_HORSE)) {
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.CHEST), VersionedTypes.V26_4.entityDataTypes().booleanType, bedrockFlags.contains(ActorFlags.CHESTED)));
                }

                if (entity.javaType().isOrHasParent(EntityTypes26_4.TAMABLE_ANIMAL)) {
                    byte tamableBitMask = 0;
                    if (bedrockFlags.contains(ActorFlags.SITTING)) {
                        tamableBitMask |= 0x01;
                    }
                    if (bedrockFlags.contains(ActorFlags.TAMED)) {
                        tamableBitMask |= 0x04;
                    }

                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.FLAGS), VersionedTypes.V26_4.entityDataTypes().byteType, tamableBitMask));
                }

                if (entity.javaType().is(EntityTypes26_4.CAT)) {
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.IS_LYING), VersionedTypes.V26_4.entityDataTypes().booleanType, bedrockFlags.contains(ActorFlags.RESTING)));
                }

                if (entity.javaType().is(EntityTypes26_4.VEX)) {
                    final byte charging = (byte) (bedrockFlags.contains(ActorFlags.CHARGING) ? 0x01 : 0);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.FLAGS), VersionedTypes.V26_4.entityDataTypes().byteType, charging));
                }

                if (entity.javaType().is(EntityTypes26_4.BLAZE)) {
                    final byte onFire = (byte) (bedrockFlags.contains(ActorFlags.CHARGED) ? 0x01 : 0);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.FLAGS), VersionedTypes.V26_4.entityDataTypes().byteType, onFire));
                }

                if (entity.javaType().is(EntityTypes26_4.BOGGED)) {
                    final boolean isSheared = bedrockFlags.contains(ActorFlags.SHEARED);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.SHEARED), VersionedTypes.V26_4.entityDataTypes().booleanType, isSheared));
                }

                if (entity.javaType().is(EntityTypes26_4.CREEPER)) {
                    final boolean charged = bedrockFlags.contains(ActorFlags.CHARGED);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.IS_POWERED), VersionedTypes.V26_4.entityDataTypes().booleanType, charged));

                    // Native creepers swell while IGNITED is set and shrink once it clears, between 0 and 30 ticks.
                    // Java's SWELL_DIR drives the same client-side swell. IS_IGNITED would latch the direction at +1.
                    final boolean ignited = bedrockFlags.contains(ActorFlags.IGNITED);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.SWELL_DIR), VersionedTypes.V26_4.entityDataTypes().varIntType, ignited ? 1 : -1));
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.IS_IGNITED), VersionedTypes.V26_4.entityDataTypes().booleanType, false));
                }

                if (entity.javaType().is(EntityTypes26_4.SPIDER)) {
                    final boolean climbing = bedrockFlags.contains(ActorFlags.WALLCLIMBING);
                    final byte mask = (byte) (climbing ? 1 : 0);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.FLAGS), VersionedTypes.V26_4.entityDataTypes().byteType, mask));
                }

                if (entity.javaType().is(EntityTypes26_4.ZOGLIN)) {
                    final boolean isBaby = bedrockFlags.contains(ActorFlags.BABY);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.BABY), VersionedTypes.V26_4.entityDataTypes().booleanType, isBaby));
                }

                // Skeletons and piglin relatives shake during conversion without IS_TRANSFORMING.
                if (id == ActorDataIds.RESERVED_0 && entity.javaType().is(EntityTypes26_4.SKELETON)) {
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.STRAY_CONVERSION),
                            VersionedTypes.V26_4.entityDataTypes().booleanType, bedrockFlags.contains(ActorFlags.SHAKING)));
                }
                if (id == ActorDataIds.RESERVED_0 && (entity.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_PIGLIN)
                        || entity.javaType().is(EntityTypes26_4.HOGLIN))) {
                    // Otherwise Java assumes that every piglin outside the Nether is converting.
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.IMMUNE_TO_ZOMBIFICATION),
                            VersionedTypes.V26_4.entityDataTypes().booleanType, !bedrockFlags.contains(ActorFlags.SHAKING)));
                }

                if (entity.javaType().isOrHasParent(EntityTypes26_4.ZOMBIE)) {
                    final boolean converting = bedrockFlags.contains(ActorFlags.SHAKING) && bedrockFlags.contains(ActorFlags.IS_TRANSFORMING);
                    // Curing a villager has a dedicated Java flag. The other conversions share the same shake.
                    final String conversion = switch (entity.javaType()) {
                        case ZOMBIE_VILLAGER -> EntityDataFields.CONVERTING;
                        case ZOMBIE -> EntityDataFields.FROSTBITE_CONVERSION;
                        default -> EntityDataFields.DROWNED_CONVERSION;
                    };
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(conversion), VersionedTypes.V26_4.entityDataTypes().booleanType, converting));
                    final boolean isBaby = bedrockFlags.contains(ActorFlags.BABY);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.BABY), VersionedTypes.V26_4.entityDataTypes().booleanType, isBaby));
                }

                if (entity.javaType().is(EntityTypes26_4.PIGLIN)) {
                    final boolean isBaby = bedrockFlags.contains(ActorFlags.BABY);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.BABY), VersionedTypes.V26_4.entityDataTypes().booleanType, isBaby));

                    final boolean isDancing = bedrockFlags.contains(ActorFlags.DANCING);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.IS_DANCING), VersionedTypes.V26_4.entityDataTypes().booleanType, isDancing));
                }

                updateCrossbowPose(entity, javaEntityData);

                if (entity.javaType().isOrHasParent(EntityTypes26_4.SPELLCASTER_ILLAGER)) {
                    javaEntityData.add(spellCasting(entity));
                }

                if (entity.javaType().is(EntityTypes26_4.POLAR_BEAR)) {
                    // Java animates the polar bear's stand, which query.standing_scale reads, from its STANDING data.
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.STANDING), VersionedTypes.V26_4.entityDataTypes().booleanType, bedrockFlags.contains(ActorFlags.STANDING)));
                }

                if (entity.javaType().is(EntityTypes26_4.ENDERMAN)) {
                    final boolean angry = bedrockFlags.contains(ActorFlags.ANGRY);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.CREEPY), VersionedTypes.V26_4.entityDataTypes().booleanType, angry));
                }

                if (entity.javaType().is(EntityTypes26_4.WOLF)) {
                    // Bedrock signals both edges of anger without sending an expiry tick.
                    final long angerEnd = bedrockFlags.contains(ActorFlags.ANGRY) ? Long.MAX_VALUE : 0L;
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.ANGER_END_TIME), VersionedTypes.V26_4.entityDataTypes().longType, angerEnd));
                    // The native wolf animations read is_interested (INTERESTED) for the begging head tilt.
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.INTERESTED), VersionedTypes.V26_4.entityDataTypes().booleanType, bedrockFlags.contains(ActorFlags.INTERESTED)));
                }

                if (entity.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_RAIDER)) {
                    final boolean isCelebrating = bedrockFlags.contains(ActorFlags.CELEBRATING);
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.IS_CELEBRATING), VersionedTypes.V26_4.entityDataTypes().booleanType, isCelebrating));
                }

            }
            case CHARGE_AMOUNT -> updateCrossbowPose(entity, javaEntityData);
            case VARIANT, MARK_VARIANT, TRADE_TIER -> {
                // NPCs use these selectors for the native actor and dialogue skin, not Java mannequin metadata.
                if (id != ActorDataIds.TRADE_TIER && entity.type().equals("minecraft:npc")) {
                    break;
                }
                // Legacy Bedrock villagers use different profession IDs.
                if (entity.type().equals("minecraft:villager_v2") || entity.type().equals("minecraft:zombie_villager_v2")) {
                    rewriteVillagerData(entity, javaEntityData);
                    break;
                }
                if (id == ActorDataIds.MARK_VARIANT && entity.javaType().is(EntityTypes26_4.TROPICAL_FISH)) {
                    addTropicalFishVariant(entity, javaEntityData);
                    break;
                }
                if (id != ActorDataIds.VARIANT) {
                    return false;
                }
                final int variant = readNumber(entityData).intValue();

                switch (entity.javaType()) {
                    case GOAT -> {
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.IS_SCREAMING_GOAT), VersionedTypes.V26_4.entityDataTypes().booleanType, variant == 1));
                    }
                    case PANDA -> {
                        // Bedrock sends the expressed trait. Java shows brown and weak only if both genes match.
                        final byte gene = (byte) (variant >= 0 && variant <= 6 ? variant : 0);
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.MAIN_GENE), VersionedTypes.V26_4.entityDataTypes().byteType, gene));
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.HIDDEN_GENE), VersionedTypes.V26_4.entityDataTypes().byteType, gene));
                    }
                    case PIGLIN, PIGLIN_BRUTE -> {
                        updateCrossbowPose(entity, javaEntityData);
                        updateMobFlags(entity, javaEntityData);
                    }
                    case CUSHION -> {
                        final int color = cushionColor(variant);
                        if (color >= 0) {
                            javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.COLOR), VersionedTypes.V26_4.entityDataTypes().dyeColorType, color));
                        } else {
                            ViaBedrock.getPlatform().getLogger().warning("Unknown cushion variant " + variant + " for entity " + entity.type());
                        }
                    }
                    case WOLF -> {
                        final int javaVariant = switch (variant) {
                            case 0 -> 4; // PALE
                            case 1 -> 7; // ASHEN
                            case 2 -> 6; // BLACK
                            case 3 -> 2; // CHESTNUT
                            case 4 -> 1; // RUSTY
                            case 5 -> 8; // SNOWY
                            case 6 -> 0; // SPOTTED
                            case 7 -> 3; // STRIPED
                            case 8 -> 5; // WOODS
                            default -> {
                                ViaBedrock.getPlatform().getLogger().warning("Unknown wolf variant " + variant + ", defaulting to PALE.");
                                yield 4;
                            }
                        };
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.VARIANT), VersionedTypes.V26_4.entityDataTypes().wolfVariantType, javaVariant));
                    }
                    case HORSE -> {
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.TYPE_VARIANT), VersionedTypes.V26_4.entityDataTypes().varIntType, variant));
                    }
                    case LLAMA, TRADER_LLAMA -> {
                        final int javaVariant = switch (variant) {
                            case 0, 1, 2, 3 -> variant;
                            default -> {
                                ViaBedrock.getPlatform().getLogger().warning("Unknown llama variant " + variant + ", defaulting to CREAMY.");
                                yield 0;
                            }
                        };
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.VARIANT), VersionedTypes.V26_4.entityDataTypes().varIntType, javaVariant));
                    }
                    case FROG -> {
                        final int javaVariant = switch (variant) {
                            case 0 -> 1; // TEMPERATE
                            case 1 -> 2; // COLD
                            case 2 -> 0; // WARM
                            default -> {
                                ViaBedrock.getPlatform().getLogger().warning("Unknown frog variant " + variant + ", defaulting to TEMPERATE.");
                                yield 1;
                            }
                        };
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.VARIANT), VersionedTypes.V26_4.entityDataTypes().frogVariantType, javaVariant));
                    }
                    case TROPICAL_FISH -> {
                        addTropicalFishVariant(entity, javaEntityData);
                    }
                    case PUFFERFISH -> {
                    } // For some reason bedrock sends the puffed state here as well as in the PUFFED_STATE Actor ID so we ignore this one
                    case SHULKER -> {
                        final byte color = (byte) (variant >= 0 && variant < 16 ? 15 - variant : 16);
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.COLOR), VersionedTypes.V26_4.entityDataTypes().byteType, color));
                    }
                    case AXOLOTL -> {
                        final int javaVariant = switch (variant) {
                            case 0 -> 0; // LUCY
                            case 1 -> 3; // CYAN
                            case 2 -> 2; // GOLD
                            case 3 -> 1; // WILD
                            case 4 -> 4; // BLUE
                            default -> {
                                ViaBedrock.getPlatform().getLogger().warning("Unknown axolotl variant " + variant + ", defaulting to LUCY.");
                                yield 2;
                            }
                        };
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.VARIANT), VersionedTypes.V26_4.entityDataTypes().varIntType, javaVariant));
                    }
                    case MOOSHROOM -> {
                        final int javaVariant = switch (variant) {
                            case 0 -> 0; // RED
                            case 1 -> 1; // BROWN
                            default -> {
                                ViaBedrock.getPlatform().getLogger().warning("Unknown mooshroom variant " + variant + ", defaulting to RED.");
                                yield 0;
                            }
                        };
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.TYPE), VersionedTypes.V26_4.entityDataTypes().varIntType, javaVariant));
                    }
                    case SLIME, MAGMA_CUBE, SULFUR_CUBE -> {
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.SIZE), VersionedTypes.V26_4.entityDataTypes().varIntType, variant));
                    }
                    case RABBIT -> { // TODO: Test when I can
                        final int javaVariant = variant;
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.TYPE), VersionedTypes.V26_4.entityDataTypes().varIntType, javaVariant));
                    }
                    case FOX -> {
                        // controller.render.fox.v2 indexes [red, arctic] by query.variant; Java's fox types are red 0 and snow 1.
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.TYPE), VersionedTypes.V26_4.entityDataTypes().varIntType, variant == 1 ? 1 : 0));
                    }
                    case PARROT -> { // TODO: Test when I can
                        final int javaVariant = variant;
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.VARIANT), VersionedTypes.V26_4.entityDataTypes().varIntType, javaVariant));
                    }
                    case CAT -> {
                        final String javaVariant = switch (variant) {
                            case 0 -> "minecraft:white";
                            case 1 -> "minecraft:black";
                            case 2 -> "minecraft:red";
                            case 3 -> "minecraft:siamese";
                            case 4 -> "minecraft:british_shorthair";
                            case 5 -> "minecraft:calico";
                            case 6 -> "minecraft:persian";
                            case 7 -> "minecraft:ragdoll";
                            case 8 -> "minecraft:tabby";
                            case 9 -> "minecraft:all_black";
                            case 10 -> "minecraft:jellie";
                            default -> {
                                ViaBedrock.getPlatform().getLogger().warning("Unknown cat variant " + variant + ", defaulting to BLACK.");
                                yield "minecraft:black";
                            }
                        };
                        final CompoundTag catVariants = user.get(GameSessionStorage.class).getJavaRegistries().getCompoundTag(RegistryKeys.CAT_VARIANT);
                        final CompoundTag entry = catVariants.getCompoundTag(javaVariant);
                        if (entry == null) {
                            ViaBedrock.getPlatform().getLogger().warning("Missing cat variant " + javaVariant + " in the Java registry.");
                            break;
                        }
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.VARIANT), VersionedTypes.V26_4.entityDataTypes().catVariantType, RegistryUtil.getRegistryIndex(catVariants, entry)));
                    }
                    case FALLING_BLOCK -> {
                        // The block state travels in the spawn data; Java has no metadata for it.
                    }
                    default -> {
                        // Pack entities read the value as query.variant, which The Hive's studio lights update every tick.
                        if (variant != 0 && !(entity instanceof CustomEntity)) { // For some reason bedrock seems to send variant 0 for many entities that don't have variants
                            ViaBedrock.getPlatform().getLogger().warning("Received non-zero VARIANT " + variant + " for unsupported entity " + entity.type());
                        }
                    }
                }

            }
            case COLOR_INDEX -> {
                final int javaColorIndex = readNumber(entityData).intValue();

                switch (entity.javaType()) {
                    case TROPICAL_FISH -> addTropicalFishVariant(entity, javaEntityData);
                    case WOLF, CAT -> {
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.COLLAR_COLOR), VersionedTypes.V26_4.entityDataTypes().varIntType, javaColorIndex));
                    }
                    case SHEEP -> {
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.WOOL), VersionedTypes.V26_4.entityDataTypes().byteType, sheepWool(entity)));
                    }
                    default -> {
                        if (javaColorIndex != 0) { // For some reason bedrock seems to send color index 0 for many entities that don't have colors
                            ViaBedrock.getPlatform().getLogger().warning("Received non-zero COLOR_INDEX " + javaColorIndex + " for unsupported entity " + entity.type());
                        }
                    }
                }
            }
            case COLOR_2_INDEX -> {
                if (entity.javaType().is(EntityTypes26_4.TROPICAL_FISH)) {
                    addTropicalFishVariant(entity, javaEntityData);
                }
            }
            case HURT, HURT_DIR -> {
                if (entity.javaType().isOrHasParent(EntityTypes26_4.VEHICLE)) {
                    final String field = id == ActorDataIds.HURT ? EntityDataFields.HURT : EntityDataFields.HURTDIR;
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(field),
                            VersionedTypes.V26_4.entityDataTypes().varIntType, readNumber(entityData).intValue()));
                }
            }
            case STRUCTURAL_INTEGRITY -> {
                if (entity.javaType().isOrHasParent(EntityTypes26_4.VEHICLE)) {
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.DAMAGE),
                            VersionedTypes.V26_4.entityDataTypes().floatType, vehicleDamage(readNumber(entityData).intValue())));
                }
            }
            case ROW_TIME_LEFT, ROW_TIME_RIGHT -> {
                if (entity.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_BOAT)) {
                    final String field = id == ActorDataIds.ROW_TIME_LEFT ? EntityDataFields.PADDLE_LEFT : EntityDataFields.PADDLE_RIGHT;
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(field),
                            VersionedTypes.V26_4.entityDataTypes().booleanType, boatPaddleTurning(entity, id)));
                }
            }
            case DISPLAY_TILE_RUNTIME_ID, CUSTOM_DISPLAY, DISPLAY_OFFSET -> {
                if (entity.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_MINECART)) {
                    if (id != ActorDataIds.DISPLAY_OFFSET) {
                        final int index = entity.getJavaEntityDataIndex(EntityDataFields.CUSTOM_DISPLAY_BLOCK);
                        final int blockState = minecartDisplayBlockState(entity, user.get(BlockStateRewriter.class)::javaId);
                        javaEntityData.removeIf(data -> data.id() == index);
                        javaEntityData.add(new EntityData(index, VersionedTypes.V26_4.entityDataTypes().optionalBlockStateType, blockState));
                    }
                    if (id != ActorDataIds.DISPLAY_TILE_RUNTIME_ID) {
                        final int index = entity.getJavaEntityDataIndex(EntityDataFields.DISPLAY_OFFSET);
                        javaEntityData.removeIf(data -> data.id() == index);
                        javaEntityData.add(new EntityData(index, VersionedTypes.V26_4.entityDataTypes().varIntType, minecartDisplayOffset(entity)));
                    }
                } else if (id == ActorDataIds.CUSTOM_DISPLAY && entity.javaType().is(EntityTypes26_4.ARROW) && entityData.dataType() == EntityDataTypesBedrock.BYTE) {
                    final GameSessionStorage session = user.get(GameSessionStorage.class);
                    final int color = VisibleMobEffects.arrowColor(entityData.<Byte>value(), session == null ? null : session.getBedrockBaseGameVersion());
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.EFFECT_COLOR),
                            VersionedTypes.V26_4.entityDataTypes().varIntType, color));
                } else if (id == ActorDataIds.DISPLAY_TILE_RUNTIME_ID && entity.javaType().is(EntityTypes26_4.FIREWORK_ROCKET)) {
                    final Item rocket = fireworkDisplayItem(entityData, user.get(ItemRewriter.class)::javaItemStack);
                    if (rocket != null) {
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.FIREWORKS_ITEM),
                                VersionedTypes.V26_4.entityDataTypes().itemType, rocket));
                    }
                }
            }
            case OWNER -> {
                if (entity.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_HORSE)) {
                    break; // The Java client gets horse taming state from the horse flags.
                }
                final long ownerId = readNumber(entityData).longValue();
                if (entity.javaType().is(EntityTypes26_4.ITEM)) {
                    break; // The Bedrock server enforces who can pick up a dropped item.
                }
                if (entity.javaType().isOrHasParent(EntityTypes26_4.TAMABLE_ANIMAL)) {
                    javaEntityData.add(entityTracker.references().update(entity, EntityReferenceTracker.Kind.OWNER, ownerId));
                } else if (EntityReferenceTracker.isProjectile(entity.javaType())) {
                    entityTracker.references().updateProjectileOwner(user, entity, ownerId);
                } else if (ownerId != -1L) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received OWNER for non-TAMEABLE_ANIMAL entity " + entity.type());
                }
            }
            case LEASH_HOLDER -> entityTracker.references().updateLeashHolder(user, entity, readNumber(entityData).longValue());
            case FUSE_TIME -> {
                final int fuseTime = readNumber(entityData).intValue();
                if (entity.javaType().is(EntityTypes26_4.TNT)) {
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.FUSE), VersionedTypes.V26_4.entityDataTypes().varIntType, fuseTime));
                } else if (entity.javaType() == EntityTypes26_4.SULFUR_CUBE) {
                    // Bedrock transmits the first tick after decrementing, including a final tick at zero.
                    final int duration = fuseTime < 0 ? -1 : Math.min(fuseTime, Integer.MAX_VALUE - 1) + 1;
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.MAX_FUSE),
                            VersionedTypes.V26_4.entityDataTypes().varIntType, duration));
                }
            }
            case AIR_SUPPLY, AIR_SUPPLY_MAX -> {
                final boolean player = entity.javaType().is(EntityTypes26_4.PLAYER);
                final EntityData current = entity.entityData().get(ActorDataIds.AIR_SUPPLY);
                if (current == null || !player && id == ActorDataIds.AIR_SUPPLY_MAX) {
                    break;
                }
                int ticks = readNumber(current).intValue();
                final EntityData maximum = entity.entityData().get(ActorDataIds.AIR_SUPPLY_MAX);
                if (player && maximum != null && ticks > 0) {
                    // Scale only the Java bubble bar. Negative ticks count down to the next drowning hit.
                    final int capacity = readNumber(maximum).intValue();
                    if (capacity > 0 && capacity != JAVA_PLAYER_AIR_SUPPLY) {
                        ticks = Math.ceilDiv(Math.min(ticks, capacity) * JAVA_PLAYER_AIR_SUPPLY, capacity);
                    }
                }
                final int index = entity.getJavaEntityDataIndex(EntityDataFields.AIR_SUPPLY);
                javaEntityData.removeIf(data -> data.id() == index);
                javaEntityData.add(new EntityData(index, VersionedTypes.V26_4.entityDataTypes().varIntType, ticks));
            }
            case POSE_INDEX -> {
                if (!entity.javaType().is(EntityTypes26_4.ARMOR_STAND)) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received POSE_INDEX for non-ARMOR_STAND entity " + entity.type());
                    break;
                }

                updateArmorStandFlags(entity, javaEntityData);

                final int poseIndex = readNumber(entityData).intValue();

                final EulerAngle headPose;
                final EulerAngle bodyPose;
                final EulerAngle leftArmPose;
                final EulerAngle rightArmPose;
                final EulerAngle leftLegPose;
                final EulerAngle rightLegPose;

                //Poses from https://github.com/lpsmods/armor-stand-poses/blob/1.21/datapack/datapack/data/poses/function/armor_stand/defaults.mcfunction
                switch (poseIndex) {
                    case 0 -> { // DEFAULT
                        headPose = new EulerAngle(0f, 0f, 0f);
                        bodyPose = new EulerAngle(0f, 0f, 0f);
                        leftArmPose = new EulerAngle(-10f, 0f, -10f);
                        rightArmPose = new EulerAngle(-15f, 0f, 10f);
                        leftLegPose = new EulerAngle(-1f, 0f, -1f);
                        rightLegPose = new EulerAngle(1f, 0f, 1f);
                    }
                    case 1 -> { // NONE
                        headPose = new EulerAngle(0f, 0f, 0f);
                        bodyPose = new EulerAngle(0f, 0f, 0f);
                        leftArmPose = new EulerAngle(0f, 0f, 0f);
                        rightArmPose = new EulerAngle(0f, 0f, 0f);
                        leftLegPose = new EulerAngle(0f, 0f, 0f);
                        rightLegPose = new EulerAngle(0f, 0f, 0f);
                    }
                    case 2 -> { // SOLEMN
                        headPose = new EulerAngle(15f, 0f, 0f);
                        bodyPose = new EulerAngle(0f, 0f, 2f);
                        leftArmPose = new EulerAngle(-30f, 15f, 15f);
                        rightArmPose = new EulerAngle(-60f, -20f, -10f);
                        leftLegPose = new EulerAngle(-1f, 0f, -1f);
                        rightLegPose = new EulerAngle(1f, 0f, 1f);
                    }
                    case 3 -> { // ATHENA
                        headPose = new EulerAngle(-5f, 0f, 0f);
                        bodyPose = new EulerAngle(0f, 0f, 2f);
                        leftArmPose = new EulerAngle(10f, 0f, -5f);
                        rightArmPose = new EulerAngle(-60f, 20f, -10f);
                        leftLegPose = new EulerAngle(-3f, -3f, -3f);
                        rightLegPose = new EulerAngle(3f, 3f, 3f);
                    }
                    case 4 -> { // BRANDISH
                        headPose = new EulerAngle(-15f, 0f, 0f);
                        bodyPose = new EulerAngle(0f, 0f, -2f);
                        leftArmPose = new EulerAngle(20f, 0f, -10f);
                        rightArmPose = new EulerAngle(-110f, 50f, 0f);
                        leftLegPose = new EulerAngle(5f, -3f, -3f);
                        rightLegPose = new EulerAngle(-5f, 3f, 3f);
                    }
                    case 5 -> { // HONOR
                        headPose = new EulerAngle(-15f, 0f, 0f);
                        bodyPose = new EulerAngle(0f, 0f, 0f);
                        leftArmPose = new EulerAngle(-110f, 35f, 0f);
                        rightArmPose = new EulerAngle(-110f, -35f, 0f);
                        leftLegPose = new EulerAngle(5f, -3f, -3f);
                        rightLegPose = new EulerAngle(-5f, 3f, 3f);
                    }
                    case 6 -> { // ENTERTAIN
                        headPose = new EulerAngle(-15f, 0f, 0f);
                        bodyPose = new EulerAngle(0f, 0f, 0f);
                        leftArmPose = new EulerAngle(-110f, -35f, 0f);
                        rightArmPose = new EulerAngle(-110f, 35f, 0f);
                        leftLegPose = new EulerAngle(5f, -3f, -3f);
                        rightLegPose = new EulerAngle(-5f, 3f, 3f);
                    }
                    case 7 -> { // SALUTE
                        headPose = new EulerAngle(0f, 0f, 0f);
                        bodyPose = new EulerAngle(0f, 0f, 0f);
                        leftArmPose = new EulerAngle(10f, 0f, -5f);
                        rightArmPose = new EulerAngle(-70f, -40f, 0f);
                        leftLegPose = new EulerAngle(-1f, 0f, -1f);
                        rightLegPose = new EulerAngle(1f, 0f, 1f);
                    }
                    case 8 -> { // RIPOSTE
                        headPose = new EulerAngle(16f, 20f, 0f);
                        bodyPose = new EulerAngle(0f, 0f, 0f);
                        leftArmPose = new EulerAngle(4f, 8f, 237f);
                        rightArmPose = new EulerAngle(246f, 0f, 89f);
                        leftLegPose = new EulerAngle(-14f, -18f, -16f);
                        rightLegPose = new EulerAngle(8f, 20f, 4f);
                    }
                    case 9 -> { // ZOMBIE
                        headPose = new EulerAngle(-10f, 0f, -5f);
                        bodyPose = new EulerAngle(0f, 0f, 0f);
                        leftArmPose = new EulerAngle(-105f, 0f, 0f);
                        rightArmPose = new EulerAngle(-100f, 0f, 0f);
                        leftLegPose = new EulerAngle(7f, 0f, 0f);
                        rightLegPose = new EulerAngle(-46f, 0f, 0f);
                    }
                    case 10 -> { // CAN_CAN_A
                        headPose = new EulerAngle(-5f, 18f, 0f);
                        bodyPose = new EulerAngle(0f, 22f, 0f);
                        leftArmPose = new EulerAngle(8f, 0f, -114f);
                        rightArmPose = new EulerAngle(0f, 84f, 111f);
                        leftLegPose = new EulerAngle(-111f, 55f, 0f);
                        rightLegPose = new EulerAngle(0f, 23f, -13f);
                    }
                    case 11 -> { // CAN_CAN_B
                        headPose = new EulerAngle(-10f, -20f, 0f);
                        bodyPose = new EulerAngle(0f, -18f, 0f);
                        leftArmPose = new EulerAngle(0f, 0f, -112f);
                        rightArmPose = new EulerAngle(8f, 90f, 111f);
                        leftLegPose = new EulerAngle(0f, 0f, 13f);
                        rightLegPose = new EulerAngle(-119f, -42f, 0f);
                    }
                    case 12 -> { // HERO
                        headPose = new EulerAngle(-4f, 67f, 0f);
                        bodyPose = new EulerAngle(0f, 8f, 0f);
                        leftArmPose = new EulerAngle(16f, 32f, -8f);
                        rightArmPose = new EulerAngle(-99f, 63f, 0f);
                        leftLegPose = new EulerAngle(0f, -75f, -8f);
                        rightLegPose = new EulerAngle(4f, 63f, 8f);
                    }
                    default -> {
                        // Fallback to none
                        headPose = new EulerAngle(0f, 0f, 0f);
                        bodyPose = new EulerAngle(0f, 0f, 0f);
                        leftArmPose = new EulerAngle(0f, 0f, 0f);
                        rightArmPose = new EulerAngle(0f, 0f, 0f);
                        leftLegPose = new EulerAngle(0f, 0f, 0f);
                        rightLegPose = new EulerAngle(0f, 0f, 0f);
                        ViaBedrock.getPlatform().getLogger().warning("Unknown armor stand pose index " + poseIndex + ", defaulting to NONE.");
                    }
                }

                javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.HEAD_POSE), VersionedTypes.V26_4.entityDataTypes().rotationsType, headPose));
                javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.BODY_POSE), VersionedTypes.V26_4.entityDataTypes().rotationsType, bodyPose));
                javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.LEFT_ARM_POSE), VersionedTypes.V26_4.entityDataTypes().rotationsType, leftArmPose));
                javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.RIGHT_ARM_POSE), VersionedTypes.V26_4.entityDataTypes().rotationsType, rightArmPose));
                javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.LEFT_LEG_POSE), VersionedTypes.V26_4.entityDataTypes().rotationsType, leftLegPose));
                javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.RIGHT_LEG_POSE), VersionedTypes.V26_4.entityDataTypes().rotationsType, rightLegPose));
            }
            case PUFFED_STATE -> {
                final int javaPuffedState = readNumber(entityData).intValue();
                if (entity.javaType().is(EntityTypes26_4.PUFFERFISH)) {
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.PUFF_STATE), VersionedTypes.V26_4.entityDataTypes().varIntType, javaPuffedState));
                } else {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received PUFFED_STATE for non-PUFFERFISH entity " + entity.type());
                }
            }
            case FREEZING_EFFECT_STRENGTH -> {
                final float freezingStrength = readNumber(entityData).floatValue();

                // Java freezing strength is from 0-140 whereas Bedrock is from 0.0-1.0
                final int javaStrength = Math.round(freezingStrength * 140f);
                javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.TICKS_FROZEN), VersionedTypes.V26_4.entityDataTypes().varIntType, javaStrength));
            }
            case GOAT_HORN_COUNT -> {
                if (entity.javaType().is(EntityTypes26_4.GOAT)) {
                    // In bedrock the goat always loses its right horn first, whereas in java its random
                    final int hornCount = readNumber(entityData).intValue();
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.HAS_LEFT_HORN), VersionedTypes.V26_4.entityDataTypes().booleanType, hornCount > 0));
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.HAS_RIGHT_HORN), VersionedTypes.V26_4.entityDataTypes().booleanType, hornCount >= 2));
                } else {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received GOAT_HORN_COUNT for non-GOAT entity " + entity.type());
                }
            }
            case EATING_COUNTER -> {
                final int eatingCounter = readNumber(entityData).intValue();
                if (entity.javaType().is(EntityTypes26_4.PANDA)) {
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.EAT_COUNTER), VersionedTypes.V26_4.entityDataTypes().varIntType, eatingCounter));
                } else if (eatingCounter != 0) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received EATING_COUNTER for non-PANDA entity " + entity.type() + " with non-zero value " + eatingCounter);
                }
            }
            case ATTACH_FACE -> {
                if (entity.javaType().is(EntityTypes26_4.SHULKER)) {
                    final int javaAttachFace = readNumber(entityData).intValue();
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.ATTACH_FACE), VersionedTypes.V26_4.entityDataTypes().directionType, javaAttachFace));
                } else {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received ATTACH_FACE for non-SHULKER entity " + entity.type());
                }
            }
            case PEEK_ID -> {
                if (entity.javaType().is(EntityTypes26_4.SHULKER)) {
                    final byte peek = readNumber(entityData).byteValue();
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.PEEK), VersionedTypes.V26_4.entityDataTypes().byteType, peek));
                } else {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received PEEK_ID for non-SHULKER entity " + entity.type());
                }
            }
            case ATTACHED, ATTACH_POS -> { // Not needed in java
                if (!entity.javaType().is(EntityTypes26_4.SHULKER)) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received ATTACH for non-SHULKER entity " + entity.type());
                }
            }
            case DATA_RADIUS -> {
                if (entity.javaType().isOrHasParent(EntityTypes26_4.AREA_EFFECT_CLOUD)) {
                    final float radius = readNumber(entityData).floatValue();
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.RADIUS), VersionedTypes.V26_4.entityDataTypes().floatType, radius));
                } else {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received DATA_RADIUS for non-AREA_EFFECT_CLOUD entity " + entity.type());
                }
            }
            case DATA_WAITING -> {
                if (entity.javaType().is(EntityTypes26_4.AREA_EFFECT_CLOUD)) {
                    final boolean isWaiting = readNumber(entityData).intValue() != 0;
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.WAITING), VersionedTypes.V26_4.entityDataTypes().booleanType, isWaiting));
                } else {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received DATA_WAITING for non-AREA_EFFECT_CLOUD entity " + entity.type());
                }
            }
            case VISIBLE_MOB_EFFECTS -> {
                if (entity.javaType().isOrHasParent(EntityTypes26_4.LIVING_ENTITY)) {
                    final GameSessionStorage session = user.get(GameSessionStorage.class);
                    final VisibleMobEffects effects = VisibleMobEffects.decode(readNumber(entityData).longValue(),
                            session == null ? null : session.getBedrockBaseGameVersion());
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.EFFECT_PARTICLES),
                            VersionedTypes.V26_4.entityDataTypes().particlesType, effects.particles()));
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.EFFECT_AMBIENCE),
                            VersionedTypes.V26_4.entityDataTypes().booleanType, effects.ambient()));
                }
            }
            case DATA_PARTICLE, EFFECT_COLOR -> {
                if (entity.javaType().is(EntityTypes26_4.AREA_EFFECT_CLOUD)) {
                    final Particle particle = cloudParticle(entity);
                    if (particle != null) {
                        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.PARTICLE),
                                VersionedTypes.V26_4.entityDataTypes().particleType, particle));
                    }
                } else if (id == ActorDataIds.DATA_PARTICLE) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received DATA_PARTICLE for non-AREA_EFFECT_CLOUD entity " + entity.type());
                }
            }
            case AUX_VALUE_DATA -> updatePotionItem(user, entity, javaEntityData);
            case VALUE -> {
                if (entity.javaType().is(EntityTypes26_4.EXPERIENCE_ORB)) {
                    final int exp = readNumber(entityData).intValue();
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.VALUE), VersionedTypes.V26_4.entityDataTypes().varIntType, exp));
                } else {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received VALUE for non-EXPERIENCE_ORB entity " + entity.type());
                }
            }
            case INV -> {
                if (entity.javaType().is(EntityTypes26_4.WITHER)) {
                    final int invulnerabilityTicks = readNumber(entityData).intValue();
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.INV), VersionedTypes.V26_4.entityDataTypes().varIntType, invulnerabilityTicks));
                } else {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received INV for non-WITHER entity " + entity.type());
                }
            }
            case TARGET_A, TARGET_B, TARGET_C -> {
                if (entity.javaType().is(EntityTypes26_4.WITHER)) {
                    final EntityReferenceTracker.Kind kind = switch (id) {
                        case TARGET_A -> EntityReferenceTracker.Kind.WITHER_TARGET_A;
                        case TARGET_B -> EntityReferenceTracker.Kind.WITHER_TARGET_B;
                        case TARGET_C -> EntityReferenceTracker.Kind.WITHER_TARGET_C;
                        default -> throw new IllegalArgumentException("Not a wither head: " + id);
                    };
                    javaEntityData.add(entityTracker.references().update(entity, kind, readNumber(entityData).longValue()));
                } else {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received " + id + " for non-WITHER entity " + entity.type());
                }
            }
            case TARGET -> {
                final long targetId = readNumber(entityData).longValue();
                if (entity.javaType().isOrHasParent(EntityTypes26_4.GUARDIAN)) {
                    javaEntityData.add(entityTracker.references().update(entity, EntityReferenceTracker.Kind.GUARDIAN_TARGET, targetId));
                } else if (entity.javaType().is(EntityTypes26_4.FISHING_BOBBER)) {
                    javaEntityData.add(entityTracker.references().update(entity, EntityReferenceTracker.Kind.FISHING_TARGET, targetId));
                } else if (showsTargetPose(entity)) {
                    updateMobFlags(entity, javaEntityData);
                } else if (targetId != 0 && !entity.javaType().isOrHasParent(EntityTypes26_4.MOB)) {
                    // Mobs can acquire a target without a Java target field. A frog uses it only while eating.
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received TARGET for unsupported entity " + entity.type() + " with non-zero value " + targetId);
                }
            }
            case BLOCK_TARGET -> {
                if (entity.javaType().is(EntityTypes26_4.END_CRYSTAL)) {
                    // Bedrock uses the zero position to clear the beam. Java expects an absent target.
                    if (!(entityData.getValue() instanceof BlockPosition target)) {
                        return false;
                    }
                    final boolean idle = target.x() == 0 && target.y() == 0 && target.z() == 0;
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.BEAM_TARGET), VersionedTypes.V26_4.entityDataTypes().optionalBlockPositionType, idle ? null : target));
                } else {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received BLOCK_TARGET for non-END_CRYSTAL entity " + entity.type());
                }
            }
            case RESERVED_038 -> { // SCALE
                final float scale = readNumber(entityData).floatValue();
                updateSharedFlags(entity, javaEntityData);
                updateScale(entity, scale, javaEntityData);
                updateInteractionDimensions(entity, true, true, javaEntityData);
            }
            case RESERVED_053, RESERVED_054 -> { // Native collision-box base width and height
                updateInteractionDimensions(entity, id == ActorDataIds.RESERVED_053, id == ActorDataIds.RESERVED_054, javaEntityData);
                if (entity.javaType().is(EntityTypes26_4.ARMOR_STAND) && entity.type().equals("minecraft:armor_stand")
                        && entity.entityData().containsKey(ActorDataIds.RESERVED_053) && entity.entityData().containsKey(ActorDataIds.RESERVED_054)) {
                    updateArmorStandFlags(entity, javaEntityData);
                }
            }
            case COMMAND_NAME -> {
                if (entity.javaType().is(EntityTypes26_4.COMMAND_BLOCK_MINECART)) {
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.COMMAND_NAME),
                            VersionedTypes.V26_4.entityDataTypes().stringType, entityData.value()));
                }
            }
            case LAST_COMMAND_OUTPUT -> {
                if (entity.javaType().is(EntityTypes26_4.COMMAND_BLOCK_MINECART)) {
                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.LAST_OUTPUT),
                            VersionedTypes.V26_4.entityDataTypes().componentType, commandOutput(user, entityData.value())));
                }
            }
            case DATA_SPELL_CASTING_COLOR -> {
                if (!entity.javaType().isOrHasParent(EntityTypes26_4.SPELLCASTER_ILLAGER)) {
                    return false;
                }
                javaEntityData.add(spellCasting(entity));
            }
            case HITBOX -> {
                // Retained metadata drives separate picking targets after the full sparse update.
            }
            case AGENT, BALLOON_ANCHOR -> {
            } // Education edition only, ignore
            default -> {
                return false;
            }
        }

        return true;
    }

    private static void rewriteVillagerData(final Entity entity, final List<EntityData> javaEntityData) {
        // Java uses the built-in villager type and profession registry IDs.
        final int type = switch (getIntEntityData(entity, ActorDataIds.MARK_VARIANT)) {
            case 1 -> 0; // DESERT
            case 2 -> 1; // JUNGLE
            case 3 -> 3; // SAVANNA
            case 4 -> 4; // SNOW
            case 5 -> 5; // SWAMP
            case 6 -> 6; // TAIGA
            default -> 2; // PLAINS
        };
        final int profession = switch (getIntEntityData(entity, ActorDataIds.VARIANT)) {
            case 1 -> 5; // FARMER
            case 2 -> 6; // FISHERMAN
            case 3 -> 12; // SHEPHERD
            case 4 -> 7; // FLETCHER
            case 5 -> 9; // LIBRARIAN
            case 6 -> 3; // CARTOGRAPHER
            case 7 -> 4; // CLERIC
            case 8 -> 1; // ARMORER
            case 9 -> 14; // WEAPONSMITH
            case 10 -> 13; // TOOLSMITH
            case 11 -> 2; // BUTCHER
            case 12 -> 8; // LEATHERWORKER
            case 13 -> 10; // MASON
            case 14 -> 11; // NITWIT
            default -> 0; // NONE
        };
        final int level = MathUtil.clamp(getIntEntityData(entity, ActorDataIds.TRADE_TIER), 0, 4) + 1;
        final int index = entity.getJavaEntityDataIndex(EntityDataFields.VILLAGER_DATA);
        // Several Bedrock fields can change in the same packet. Send only the latest combined value.
        javaEntityData.removeIf(data -> data.id() == index);
        javaEntityData.add(new EntityData(index, VersionedTypes.V26_4.entityDataTypes().villagerDataType, new VillagerData(type, profession, level)));
    }

    private static void updateCrossbowPose(final Entity entity, final List<EntityData> javaEntityData) {
        final boolean piglin = entity.javaType().is(EntityTypes26_4.PIGLIN);
        if (!piglin && !entity.javaType().is(EntityTypes26_4.PILLAGER)) {
            return;
        }

        // Bedrock's attack_state selects the loaded pose before the last positive charge sample clears.
        final Set<ActorFlags> flags = entity.entityFlags();
        final EntityData amount = entity.entityData().get(ActorDataIds.CHARGE_AMOUNT);
        final boolean drawing = !flags.contains(ActorFlags.CHARGED) && amount != null && readNumber(amount).byteValue() > 0;
        final boolean charging = drawing && (!piglin || (getIntEntityData(entity, ActorDataIds.VARIANT) == 0 && !flags.contains(ActorFlags.ADMIRING)));
        final int index = entity.getJavaEntityDataIndex(EntityDataFields.IS_CHARGING_CROSSBOW);
        javaEntityData.removeIf(data -> data.id() == index);
        javaEntityData.add(new EntityData(index, VersionedTypes.V26_4.entityDataTypes().booleanType, charging));
    }

    private static int getIntEntityData(final Entity entity, final ActorDataIds id) {
        final EntityData data = entity.entityData().get(id);
        return data != null ? data.<Integer>value() : 0;
    }

    /** Java's minecart editor shows LAST_OUTPUT as its previous output. An empty Bedrock output stays empty. */
    static Tag commandOutput(final UserConnection user, final String output) {
        return output.isEmpty() ? TextUtil.stringToNbt("") : TextUtil.stringToNbt(output, user);
    }

    public static void rewriteProperties(final UserConnection user, final Entity entity, final EntityProperties syncedProperties, final List<EntityData> javaEntityData) {
        final EntityPropertyTracker epTracker = user.get(EntityPropertyTracker.class);
        final EntityProperties properties = epTracker.applyOverrides(entity.uniqueId(), syncedProperties);
        final CompoundTag registries = BedrockProtocol.MAPPINGS.getJavaRegistries();
        final EntityPropertyList expectedProperties = epTracker.getEntityProperties(entity.type());
        if (expectedProperties == null) {
            //ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to find expected properties for entity " + entity.type());
            return;
        }
        entity.retainEntityProperties(expectedProperties.resolveValues(properties));

        for (EntityPropertyList.IntValue propertyValue : expectedProperties.resolveInts(properties.intProperties())) {
            final int i = propertyValue.value();
            final EntityProperty property = propertyValue.property();

            if (property instanceof EntityProperty.BooleanProperty booleanProperty) {
                final boolean value = i != 0;

                switch (booleanProperty.identifier()) {
                    case "minecraft:can_move" -> {
                        if (entity.javaType().is(EntityTypes26_4.HAPPY_GHAST)) {
                            javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.STAYS_STILL), VersionedTypes.V26_4.entityDataTypes().booleanType, !value));
                        } else {
                            ViaBedrock.getPlatform().getLogger().warning("Received can_move property for non-HAPPY_GHAST entity " + entity.type());
                        }
                    }
                    case "minecraft:has_nectar" -> {
                        if (entity.javaType().is(EntityTypes26_4.BEE)) {
                            final byte flags = (byte) (value ? 0x08 : 0);
                            javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.FLAGS), VersionedTypes.V26_4.entityDataTypes().byteType, flags));
                        } else {
                            ViaBedrock.getPlatform().getLogger().warning("Received has_nectar property for non-BEE entity " + entity.type());
                        }
                    }
                    default -> {
                    }
                }
            } else if (property instanceof EntityProperty.IntProperty integerProperty) {
                ViaBedrock.getPlatform().getLogger().fine("Ignoring int property " + integerProperty.identifier() + " for entity " + entity.type());
            } else if (property instanceof EntityProperty.EnumProperty enumProperty) {
                if (i < 0 || i >= enumProperty.possibleValues().size()) {
                    ViaBedrock.getPlatform().getLogger().warning("Received invalid value " + i + " for enum property " + enumProperty.identifier() + " on entity " + entity.type());
                    continue;
                }
                final String value = enumProperty.possibleValues().get(i);

                switch (enumProperty.identifier()) {
                    case "minecraft:climate_variant" -> {
                        final String namespacedVariant = Key.namespaced(value);
                        if (entity.javaType().is(EntityTypes26_4.EGG)) {
                            final String identifier = switch (namespacedVariant) {
                                case "minecraft:temperate" -> "minecraft:egg";
                                case "minecraft:warm" -> "minecraft:brown_egg";
                                default -> "minecraft:blue_egg";
                            };
                            final ItemRewriter items = user.get(ItemRewriter.class);
                            if (items != null) {
                                final Item egg = projectileDisplayItem(identifier, (short) 0, items::javaItemStack);
                                if (egg != null && !egg.isEmpty()) {
                                    javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.ITEM_STACK),
                                            VersionedTypes.V26_4.entityDataTypes().itemType, egg));
                                }
                            }
                            continue;
                        }

                        final String registryName = switch (entity.javaType()) {
                            case CHICKEN -> RegistryKeys.CHICKEN_VARIANT;
                            case COW -> RegistryKeys.COW_VARIANT;
                            case PIG -> RegistryKeys.PIG_VARIANT;
                            default -> {
                                ViaBedrock.getPlatform().getLogger().warning("Received climate_variant for unsupported entity " + entity.type());
                                yield null;
                            }
                        };
                        final EntityDataType variantType = switch (entity.javaType()) {
                            case CHICKEN -> VersionedTypes.V26_4.entityDataTypes().chickenVariantType;
                            case COW -> VersionedTypes.V26_4.entityDataTypes().cowVariantType;
                            case PIG -> VersionedTypes.V26_4.entityDataTypes().pigVariantType;
                            default -> null;
                        };

                        if (registryName != null && variantType != null) {
                            final CompoundTag variantRegistry = registries.getCompoundTag(registryName);
                            final int javaVariant = registryIndex(variantRegistry, namespacedVariant);

                            if (javaVariant != -1) {
                                javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.VARIANT), variantType, javaVariant));
                            } else {
                                ViaBedrock.getPlatform().getLogger().warning("Failed to find variant " + namespacedVariant + " in registry " + registryName + " for entity " + entity.type());
                            }
                        }
                    }
                    case "minecraft:sound_variant" -> {
                        final String namespacedVariant = Key.namespaced(javaSoundVariant(value));

                        final String registryName = switch (entity.javaType()) {
                            case CHICKEN -> RegistryKeys.CHICKEN_SOUND_VARIANT;
                            case COW -> RegistryKeys.COW_SOUND_VARIANT;
                            case PIG -> RegistryKeys.PIG_SOUND_VARIANT;
                            case WOLF -> RegistryKeys.WOLF_SOUND_VARIANT;
                            case CAT -> RegistryKeys.CAT_SOUND_VARIANT;
                            default -> {
                                ViaBedrock.getPlatform().getLogger().warning("Received sound_variant for unsupported entity " + entity.type());
                                yield null;
                            }
                        };
                        final EntityDataType variantType = switch (entity.javaType()) {
                            case CHICKEN -> VersionedTypes.V26_4.entityDataTypes().chickenSoundVariant;
                            case COW -> VersionedTypes.V26_4.entityDataTypes().cowSoundVariant;
                            case PIG -> VersionedTypes.V26_4.entityDataTypes().pigSoundVariant;
                            case WOLF -> VersionedTypes.V26_4.entityDataTypes().wolfSoundVariantType;
                            case CAT -> VersionedTypes.V26_4.entityDataTypes().catSoundVariant;
                            default -> null;
                        };

                        if (registryName != null && variantType != null) {
                            final CompoundTag variantRegistry = registries.getCompoundTag(registryName);
                            final int javaVariant = registryIndex(variantRegistry, namespacedVariant);

                            if (javaVariant != -1) {
                                javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.SOUND_VARIANT), variantType, javaVariant));
                            } else {
                                ViaBedrock.getPlatform().getLogger().warning("Failed to find sound variant " + namespacedVariant + " in registry " + registryName + " for entity " + entity.type());
                            }
                        }
                    }
                    case "minecraft:armadillo_state" -> {
                        if (entity instanceof ArmadilloEntity armadillo) {
                            armadillo.translateState(value, javaEntityData);
                        } else {
                            ViaBedrock.getPlatform().getLogger().warning("Received armadillo_state for non-ARMADILLO entity " + entity.type());
                        }
                    }
                    case "minecraft:chest_interaction" -> {
                        if (entity.javaType().is(EntityTypes26_4.COPPER_GOLEM)) {
                            final int state = switch (value) {
                                case "none" -> 0; // IDLE
                                case "take" -> 1; // GETTING_ITEM
                                case "take_fail" -> 2; // GETTING_NO_ITEM
                                case "put" -> 3; // DROPPING_ITEM
                                case "put_fail" -> 4; // DROPPING_NO_ITEM
                                default -> -1;
                            };

                            if (state != -1) {
                                javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.COPPER_GOLEM_STATE), VersionedTypes.V26_4.entityDataTypes().copperGolemState, state));
                            } else {
                                ViaBedrock.getPlatform().getLogger().warning("Received unknown chest_interaction state " + value + " for COPPER_GOLEM entity " + entity.type());
                            }
                        } else {
                            ViaBedrock.getPlatform().getLogger().warning("Received chest_interaction for non-COPPER_GOLEM entity " + entity.type());
                        }
                    }
                    case "minecraft:oxidation_level" -> {
                        if (entity.javaType().is(EntityTypes26_4.COPPER_GOLEM)) {
                            final int state = switch (value) {
                                case "unoxidized" -> 0; // UNAFFECTED
                                case "exposed" -> 1; // EXPOSED
                                case "weathered" -> 2; // WEATHERED
                                case "oxidized" -> 3; // OXIDIZED
                                default -> -1;
                            };

                            if (state != -1) {
                                javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.WEATHER_STATE), VersionedTypes.V26_4.entityDataTypes().weatheringCopperState, state));
                            } else {
                                ViaBedrock.getPlatform().getLogger().warning("Received unknown oxidation_level state " + value + " for COPPER_GOLEM entity " + entity.type());
                            }
                        } else {
                            ViaBedrock.getPlatform().getLogger().warning("Received oxidation_level for non-COPPER_GOLEM entity " + entity.type());
                        }
                    }
                    default -> ViaBedrock.getPlatform().getLogger().fine("Ignoring enum property " + enumProperty.identifier() + " for entity " + entity.type());
                }
            }
        }

        for (EntityPropertyList.FloatValue propertyValue : expectedProperties.resolveFloats(properties.floatProperties())) {
            ViaBedrock.getPlatform().getLogger().fine("Ignoring float property " + propertyValue.property().identifier() + " for entity " + entity.type());
        }
    }

    private static int registryIndex(final CompoundTag registry, final String name) {
        if (registry == null) {
            return -1;
        }

        int index = 0;
        for (String key : registry.keySet()) {
            if (key.equals(name)) {
                return index;
            }
            index++;
        }
        return -1;
    }

    private static void updateArmorStandFlags(final Entity entity, final List<EntityData> javaEntityData) {
        byte flags = (byte) (entity.entityData().containsKey(ActorDataIds.POSE_INDEX) ? 0x04 : 0); // Has arms
        // Java marker dimensions represent an explicitly empty native armor-stand box.
        // Actor scale alone cannot establish marker semantics.
        if (entity.type().equals("minecraft:armor_stand")
                && isZeroBaseDimension(entity, ActorDataIds.RESERVED_053) && isZeroBaseDimension(entity, ActorDataIds.RESERVED_054)) {
            flags |= 0x10;
        }
        final int index = entity.getJavaEntityDataIndex(EntityDataFields.CLIENT_FLAGS);
        javaEntityData.removeIf(data -> data.id() == index);
        javaEntityData.add(new EntityData(index, VersionedTypes.V26_4.entityDataTypes().byteType, flags));
    }

    private static boolean isZeroBaseDimension(final Entity entity, final ActorDataIds id) {
        final EntityData data = entity.entityData().get(id);
        return data != null && data.value() instanceof Number number && number.doubleValue() == 0D;
    }

    private static void updateInteractionDimensions(final Entity entity, final boolean width, final boolean height, final List<EntityData> javaEntityData) {
        if (!entity.javaType().is(EntityTypes26_4.INTERACTION)) {
            return;
        }
        final var dimensions = entity.boundingBoxDimensions();
        if (width) {
            dimensions.width().ifPresent(value -> updateInteractionDimension(entity, EntityDataFields.WIDTH, value, javaEntityData));
        }
        if (height) {
            dimensions.height().ifPresent(value -> updateInteractionDimension(entity, EntityDataFields.HEIGHT, value, javaEntityData));
        }
    }

    private static void updateInteractionDimension(final Entity entity, final String field, final float value, final List<EntityData> javaEntityData) {
        final int index = entity.getJavaEntityDataIndex(field);
        javaEntityData.removeIf(data -> data.id() == index);
        javaEntityData.add(new EntityData(index, VersionedTypes.V26_4.entityDataTypes().floatType, value));
    }

    private static void updateNameVisibility(final Entity entity, final List<EntityData> javaEntityData) {
        final EntityData name = entity.entityData().get(entity.type().equals("minecraft:npc")
                ? ActorDataIds.NAME_RAW_TEXT : ActorDataIds.NAME);
        final EntityData alwaysShow = entity.entityData().get(ActorDataIds.NAMETAG_ALWAYS_SHOW);
        // Players have a profile/team name even without custom NAME metadata.
        // Other Java actors fall back to their translated type label when NAME is empty.
        final boolean hasName = entity.javaType().is(EntityTypes26_4.PLAYER)
                || name != null && !((String) name.value()).isEmpty();
        final boolean visible = hasName && alwaysShow != null && readNumber(alwaysShow).intValue() != 0;
        final int index = entity.getJavaEntityDataIndex(EntityDataFields.CUSTOM_NAME_VISIBLE);
        javaEntityData.removeIf(data -> data.id() == index);
        javaEntityData.add(new EntityData(index, VersionedTypes.V26_4.entityDataTypes().booleanType, visible));
    }

    private static void updateMobFlags(final Entity entity, final List<EntityData> javaEntityData) {
        byte mobBitMask = 0;
        if (entity.entityFlags().contains(ActorFlags.NOAI)) {
            mobBitMask |= 0x01;
        }
        // The vindicator unfolds its arms on anger. Celebrating uses a separate pose even while angry.
        final boolean attackingVindicator = entity.javaType().is(EntityTypes26_4.VINDICATOR)
                && entity.entityFlags().contains(ActorFlags.ANGRY) && !entity.entityFlags().contains(ActorFlags.CELEBRATING);
        if (attackingVindicator || skeletonAiming(entity) || attacksTarget(entity)) {
            mobBitMask |= 0x04; // Aggressive
        }
        final int index = entity.getJavaEntityDataIndex(EntityDataFields.MOB_FLAGS);
        javaEntityData.removeIf(data -> data.id() == index);
        javaEntityData.add(new EntityData(index, VersionedTypes.V26_4.entityDataTypes().byteType, mobBitMask));
    }

    private static boolean attacksTarget(final Entity entity) {
        if (!showsTargetPose(entity) || entity.nativeTargetId() == 0) {
            return false;
        }
        // Both piglin controllers interrupt their melee pose while admiring an item.
        return !entity.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_PIGLIN)
                || (getIntEntityData(entity, ActorDataIds.VARIANT) == 1 && !entity.entityFlags().contains(ActorFlags.ADMIRING));
    }

    /**
     * Native skeletons and zombies use controller.animation.humanoid.bow_and_arrow, which raises the arms
     * toward the target while query.has_target is set. Java draws the same pose for an aggressive mob.
     * Native drowned do not use that controller.
     */
    static boolean showsTargetPose(final Entity entity) {
        return entity.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_PIGLIN)
                || entity.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_SKELETON)
                || entity.javaType().isOrHasParent(EntityTypes26_4.ZOMBIE) && !entity.javaType().is(EntityTypes26_4.DROWNED);
    }

    private static void updateSharedFlags(final Entity entity, final List<EntityData> javaEntityData) {
        final int index = entity.getJavaEntityDataIndex(EntityDataFields.SHARED_FLAGS);
        javaEntityData.removeIf(data -> data.id() == index);
        javaEntityData.add(new EntityData(index, VersionedTypes.V26_4.entityDataTypes().byteType, sharedFlags(entity)));
    }

    static byte sharedFlags(final Entity entity) {
        final Set<ActorFlags> bedrockFlags = entity.entityFlags();
        byte javaBitMask = 0; // https://minecraft.wiki/w/Java_Edition_protocol/Entity_metadata#Entity
        if (bedrockFlags.contains(ActorFlags.ONFIRE)) {
            javaBitMask |= (1 << 0);
        }
        if (bedrockFlags.contains(ActorFlags.SNEAKING)) {
            javaBitMask |= (1 << 1);
        }
        if (bedrockFlags.contains(ActorFlags.RIDING)) {
            javaBitMask |= (1 << 2);
        }
        if (bedrockFlags.contains(ActorFlags.SPRINTING)) {
            javaBitMask |= (1 << 3);
        }
        if (bedrockFlags.contains(ActorFlags.SWIMMING)) {
            javaBitMask |= (1 << 4);
        }
        // Native zero scale collapses the actor body; Java living scale clamps above zero.
        if (bedrockFlags.contains(ActorFlags.INVISIBLE) || entity.scale() == 0F) {
            javaBitMask |= (1 << 5);
        }
        if (bedrockFlags.contains(ActorFlags.GLIDING)) {
            javaBitMask |= (byte) (1 << 7);
        }

        return javaBitMask;
    }

    static boolean shouldTranslateName(final Entity entity) {
        // Bedrock uses NAME for an item's label, a projectile's source item, and
        // experience orbs. Java treats these as visible custom entity names.
        return !entity.javaType().is(EntityTypes26_4.ITEM)
                && !entity.javaType().isOrHasParent(EntityTypes26_4.PROJECTILE)
                && !entity.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_FIREBALL)
                && !entity.javaType().is(EntityTypes26_4.EYE_OF_ENDER)
                && !entity.javaType().is(EntityTypes26_4.EXPERIENCE_ORB);
    }

    static int cushionColor(final int bedrockVariant) {
        // Bedrock's cushion render controller orders dyes black to white. Java's
        // DyeColor metadata uses white to black, so the indexes are reversed.
        return bedrockVariant >= 0 && bedrockVariant < 16 ? 15 - bedrockVariant : -1;
    }

    /**
     * The native fox animations read is_sitting, is_stalking, is_interested and is_sleeping. Java draws the same poses
     * from its sitting, crouching, interested and sleeping bits.
     */
    static byte foxFlags(final Set<ActorFlags> flags) {
        byte mask = 0;
        if (flags.contains(ActorFlags.SITTING)) {
            mask |= 0x01;
        }
        if (flags.contains(ActorFlags.STALKING)) {
            mask |= 0x04;
        }
        if (flags.contains(ActorFlags.INTERESTED)) {
            mask |= 0x08;
        }
        if (flags.contains(ActorFlags.SLEEPING)) {
            mask |= 0x20;
        }
        return mask;
    }

    /** The native panda animations read SNEEZING, ROLLING, SITTING and LAYING_DOWN. Java uses one bit for each pose. */
    static byte pandaFlags(final Set<ActorFlags> flags) {
        byte mask = 0;
        if (flags.contains(ActorFlags.SNEEZING)) {
            mask |= 0x02;
        }
        if (flags.contains(ActorFlags.ROLLING)) {
            mask |= 0x04;
        }
        if (flags.contains(ActorFlags.SITTING)) {
            mask |= 0x08;
        }
        if (flags.contains(ActorFlags.LAYING_DOWN)) {
            mask |= 0x10;
        }
        return mask;
    }

    private static EntityData spellCasting(final Entity entity) {
        final EntityData color = entity.entityData().get(ActorDataIds.DATA_SPELL_CASTING_COLOR);
        final byte spell = entity.entityFlags().contains(ActorFlags.CASTING) ? javaSpell(color == null ? 0 : readNumber(color).intValue()) : 0;
        return new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.SPELL_CASTING), VersionedTypes.V26_4.entityDataTypes().byteType, spell);
    }

    /**
     * Java draws a casting spellcaster from its spell id, while Bedrock sends CASTING with the spell's particle color. The
     * vanilla evoker colors #B3B3CC, #664D59 and #B38033 are Java's vex, fang and wololo colors, so the nearest Java spell
     * color selects the id.
     */
    static byte javaSpell(final int argb) {
        final int[][] colors = {{0xB3, 0xB3, 0xCC}, {0x66, 0x4D, 0x59}, {0xB3, 0x80, 0x33}, {0x4D, 0x4D, 0xCC}, {0x1A, 0x1A, 0x33}};
        final int red = argb >> 16 & 0xFF;
        final int green = argb >> 8 & 0xFF;
        final int blue = argb & 0xFF;
        int best = 0;
        int bestDistance = Integer.MAX_VALUE;
        for (int i = 0; i < colors.length; i++) {
            final int dr = red - colors[i][0];
            final int dg = green - colors[i][1];
            final int db = blue - colors[i][2];
            final int distance = dr * dr + dg * dg + db * db;
            if (distance < bestDistance) {
                best = i;
                bestDistance = distance;
            }
        }
        return (byte) (best + 1);
    }

    /** An empty hand or an item without a block state carries nothing, which Java encodes as 0. */
    public static int carriedBlockState(final BedrockItem item, final IntUnaryOperator bedrockToJavaBlockState) {
        if (item == null || item.isEmpty() || !item.hasBlockState()) {
            return 0;
        }
        return Math.max(0, bedrockToJavaBlockState.applyAsInt(item.blockRuntimeId()));
    }

    private static boolean skeletonAiming(final Entity entity) {
        final Set<ActorFlags> flags = entity.entityFlags();
        return entity.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_SKELETON)
                && (flags.contains(ActorFlags.USINGITEM) || flags.contains(ActorFlags.CHARGING) || flags.contains(ActorFlags.FACING_TARGET_TO_RANGE_ATTACK));
    }

    /**
     * Java's using-item flag also slows its own player, so BLOCKING only counts with a shield in hand. The server sets
     * BLOCKING and TRANSITION_BLOCKING whenever a player starts sneaking. Native moves at sneaking speed without a
     * shield, while a Java using-item tick would apply the held item's use slowdown and draw a server correction.
     */
    static byte livingUseFlags(final Set<ActorFlags> flags, final boolean skeleton, final boolean offhandShield, final boolean mainhandShield) {
        final boolean blocking = flags.contains(ActorFlags.BLOCKING) && (offhandShield || mainhandShield);
        if (!flags.contains(ActorFlags.USINGITEM) && !(skeleton && flags.contains(ActorFlags.CHARGING)) && !blocking) {
            return 0;
        }
        final boolean offhand = blocking ? offhandShield : flags.contains(ActorFlags.USING_OFFHAND_ITEM);
        return (byte) (offhand ? 3 : 1);
    }

    private static void updateLivingUse(final Entity entity, final List<EntityData> javaEntityData) {
        if (entity.javaType().isOrHasParent(EntityTypes26_4.LIVING_ENTITY)) {
            // USINGITEM and USING_OFFHAND_ITEM arrive in separate flag words in the same update.
            final EntityData use = livingUseMetadata(entity);
            javaEntityData.removeIf(data -> data.id() == use.id());
            javaEntityData.add(use);
        }
    }

    public static EntityData livingUseMetadata(final Entity entity) {
        final boolean offhandShield;
        final boolean mainhandShield;
        if (entity instanceof ClientPlayerEntity clientPlayer && clientPlayer.isShieldBlocking()) {
            offhandShield = clientPlayer.shieldBlockingHand() == InteractionHand.OFF_HAND;
            mainhandShield = !offhandShield;
        } else if (entity instanceof ClientPlayerEntity clientPlayer) {
            // The server does not send equipment packets for the local player; read its own hands.
            final int shield = clientPlayer.user().get(ItemRewriter.class).getItems().getOrDefault("minecraft:shield", -1);
            final InventoryTracker inventory = clientPlayer.user().get(InventoryTracker.class);
            offhandShield = inventory.getOffhandContainer().getItem(0).identifier() == shield;
            mainhandShield = inventory.getInventoryContainer().getSelectedHotbarItem().identifier() == shield;
        } else {
            offhandShield = entity.isOffhandShield();
            mainhandShield = entity.isMainhandShield();
        }
        return new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.LIVING_ENTITY_FLAGS),
                VersionedTypes.V26_4.entityDataTypes().byteType, livingUseFlags(entity.entityFlags(),
                        entity.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_SKELETON), offhandShield, mainhandShield));
    }

    static byte sheepWool(final Entity entity) {
        final EntityData colorData = entity.entityData().get(ActorDataIds.COLOR_INDEX);
        final int color = colorData != null ? readNumber(colorData).intValue() & 0x0F : 0;
        return (byte) (color | (entity.entityFlags().contains(ActorFlags.SHEARED) ? 0x10 : 0));
    }

    private static void addTropicalFishVariant(final Entity entity, final List<EntityData> javaEntityData) {
        final int variant = tropicalFishVariant(entity);
        if (variant >= 0) {
            javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.TYPE_VARIANT),
                    VersionedTypes.V26_4.entityDataTypes().varIntType, variant));
        }
    }

    static int tropicalFishVariant(final Entity entity) {
        final int base = tropicalFishComponent(entity, ActorDataIds.VARIANT, 1);
        final int pattern = tropicalFishComponent(entity, ActorDataIds.MARK_VARIANT, 5);
        final int baseColor = tropicalFishComponent(entity, ActorDataIds.COLOR_INDEX, 15);
        final int patternColor = tropicalFishComponent(entity, ActorDataIds.COLOR_2_INDEX, 15);
        if (base < 0 || pattern < 0 || baseColor < 0 || patternColor < 0) {
            return -1;
        }
        return base | pattern << 8 | baseColor << 16 | patternColor << 24;
    }

    private static int tropicalFishComponent(final Entity entity, final ActorDataIds id, final int maximum) {
        final EntityData data = entity.entityData().get(id);
        if (data == null) {
            return 0;
        }
        final int value = readNumber(data).intValue();
        return value >= 0 && value <= maximum ? value : -1;
    }

    /**
     * Native vehicles scale their hurt wobble by 40 minus STRUCTURAL_INTEGRITY, where Java scales it by DAMAGE.
     */
    static float vehicleDamage(final int structuralIntegrity) {
        return Math.max(0, VEHICLE_FULL_STRUCTURAL_INTEGRITY - structuralIntegrity);
    }

    static boolean boatPaddleTurning(final Entity entity, final ActorDataIds id) {
        final EntityData data = entity.entityData().get(id);
        return data != null && readNumber(data).floatValue() > 0f;
    }

    private static boolean customMinecartDisplay(final Entity entity) {
        final EntityData custom = entity.entityData().get(ActorDataIds.CUSTOM_DISPLAY);
        return custom != null && custom.dataType() == EntityDataTypesBedrock.BYTE && custom.<Byte>value() == 1;
    }

    static int minecartDisplayOffset(final Entity entity) {
        if (!customMinecartDisplay(entity)) {
            return entity.javaType() == EntityTypes26_4.HOPPER_MINECART ? 1 : 6;
        }
        final EntityData offset = entity.entityData().get(ActorDataIds.DISPLAY_OFFSET);
        return offset != null && offset.dataType() == EntityDataTypesBedrock.INT ? offset.<Integer>value() : 6;
    }

    static int minecartDisplayBlockState(final Entity entity, final IntUnaryOperator bedrockToJavaBlockState) {
        final EntityData tile = entity.entityData().get(ActorDataIds.DISPLAY_TILE_RUNTIME_ID);
        if (!customMinecartDisplay(entity) || tile == null || tile.dataType() != EntityDataTypesBedrock.INT) {
            return 0;
        }
        return Math.max(0, bedrockToJavaBlockState.applyAsInt(tile.<Integer>value()));
    }

    private static void updateScale(final Entity entity, final float scale, final List<EntityData> javaEntityData) {
        if (!entity.javaType().isOrHasParent(EntityTypes26_4.LIVING_ENTITY) || scale == 0f) {
            return;
        }

        if (entity.javaType().is(EntityTypes26_4.SALMON)) {
            final int type = salmonType(scale);
            javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.TYPE), VersionedTypes.V26_4.entityDataTypes().varIntType, type));
        }

        final LivingEntity livingEntity = (LivingEntity) entity;
        livingEntity.updateAttributes(new EntityAttribute("minecraft:scale", javaScale(entity, scale), (float) 1 / 16, 16));
    }

    static float javaScale(final Entity entity, final float bedrockScale) {
        // Java salmon sizes and baby models are already represented by their entity data.
        if (entity.javaType().is(EntityTypes26_4.SALMON) && (bedrockScale == 0.5f || bedrockScale == 1f || bedrockScale == 1.5f)) {
            return 1f;
        }
        if (hasBedrockBabyRenderCompensation(entity) && entity.entityFlags().contains(ActorFlags.BABY)) {
            return bedrockScale * 2f;
        }
        return bedrockScale;
    }

    private static boolean hasBedrockBabyRenderCompensation(final Entity entity) {
        // These vanilla Bedrock baby models render at twice their entity scale.
        return switch (entity.javaType()) {
            case AXOLOTL, BEE, CHICKEN, COW, FOX, GOAT, MOOSHROOM, OCELOT, PIG, SHEEP, WOLF -> true;
            default -> false;
        };
    }

    static int salmonType(final float scale) {
        if (scale == 0.5f) {
            return 0; // SMALL
        }
        if (scale == 1.5f) {
            return 2; // LARGE
        }
        return 1; // MEDIUM, including custom scales
    }

    /**
     * Bedrock names the base sound variant "default" and the angry wolf "mad". Java's sound variant registries name
     * them "classic" and "angry"; the other names match.
     */
    static String javaSoundVariant(final String bedrockVariant) {
        return switch (bedrockVariant) {
            case "default" -> "classic";
            case "mad" -> "angry";
            default -> bedrockVariant;
        };
    }

    private static Number readNumber(final EntityData data) {
        if (data.dataType() == null || data.getValue() == null) {
            throw new IllegalArgumentException("EntityData " + data.id() + " has null data type or value");
        }
        return switch ((EntityDataTypesBedrock) data.dataType()) {
            case BYTE -> (byte) data.getValue();
            case SHORT -> (short) data.getValue();
            case INT -> (int) data.getValue();
            case FLOAT -> (float) data.getValue();
            case LONG -> (long) data.getValue();
            default -> throw new IllegalArgumentException("Unsupported number type: " + data.dataType());
        };
    }

    static Item fireworkDisplayItem(final EntityData data, final Function<CompoundTag, Item> convert) {
        if (data.dataType() != EntityDataTypesBedrock.TAG || !(data.value() instanceof CompoundTag tag)) {
            return null;
        }
        // Rocket metadata contains item user data, rather than a saved item stack.
        // Convert the complete tag through the ordinary item path, including empty
        // metadata updates that clear the previous explosions and flight value.
        final CompoundTag stack = new CompoundTag();
        stack.putString("Name", "minecraft:firework_rocket");
        stack.putByte("Count", (byte) 1);
        stack.put("tag", tag.copy());
        return convert.apply(stack);
    }

    private static void updatePotionItem(final UserConnection user, final Entity entity, final List<EntityData> javaEntityData) {
        if (!entity.javaType().is(EntityTypes26_4.SPLASH_POTION) && !entity.javaType().is(EntityTypes26_4.LINGERING_POTION)) {
            return;
        }
        final ItemRewriter items = user.get(ItemRewriter.class);
        if (items == null) {
            return;
        }
        javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.ITEM_STACK),
                VersionedTypes.V26_4.entityDataTypes().itemType, potionDisplayItem(entity, items::javaItemStack)));
    }

    static Item potionDisplayItem(final Entity entity, final Function<CompoundTag, Item> convert) {
        final String identifier = entity.entityFlags().contains(ActorFlags.LINGERING)
                || "minecraft:lingering_potion".equals(entity.type()) ? "minecraft:lingering_potion" : "minecraft:splash_potion";
        final EntityData auxiliary = entity.entityData().get(ActorDataIds.AUX_VALUE_DATA);
        final short damage = auxiliary == null ? 0 : readNumber(auxiliary).shortValue();
        return projectileDisplayItem(identifier, damage, convert);
    }

    private static Item projectileDisplayItem(final String identifier, final short damage, final Function<CompoundTag, Item> convert) {
        final CompoundTag stack = new CompoundTag();
        stack.putString("Name", identifier);
        stack.putShort("Damage", damage);
        stack.putByte("Count", (byte) 1);
        return convert.apply(stack);
    }

    private static boolean needsLevelEventData(final ParticleType type) {
        return switch (type) {
            case Terrain, BrushDust, IconCrack, Food, FallingDust -> true;
            default -> false;
        };
    }

    static Particle cloudParticle(final Entity entity) {
        final EntityData nativeParticle = entity.entityData().get(ActorDataIds.DATA_PARTICLE);
        if (nativeParticle == null) {
            return null;
        }
        final ParticleType type = ParticleType.getByValue(readNumber(nativeParticle).intValue());
        final var mapping = BedrockProtocol.MAPPINGS.getBedrockToJavaLevelEventParticles().get(type);
        if (mapping == null || needsLevelEventData(type)) {
            // A cloud carries no block, item or dust color for these types. Java cannot decode their particles
            // without one, and Geyser servers send Terrain clouds, so keep the current Java particle instead.
            return null;
        }
        final Particle particle = mapping.particle().copy();
        if (type == ParticleType.MobSpell || type == ParticleType.MobSpellAmbient || type == ParticleType.MobSpellInstantaneous) {
            final EntityData nativeColor = entity.entityData().get(ActorDataIds.EFFECT_COLOR);
            final int color = nativeColor == null ? 0 : readNumber(nativeColor).intValue();
            particle.add(Types.INT, 0xFF000000 | color & 0xFFFFFF);
        }
        return particle;
    }

    private EntityMetadataRewriter() {
    }

}

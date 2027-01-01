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

import net.pistonmaster.stackanvil.molang.BedrockQueryLayer;

import net.pistonmaster.stackanvil.actors.ActorQueries;

import net.pistonmaster.cubeconverter.molang.runtime.value.MolangColor;
import com.google.common.collect.MapMaker;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.util.Mth;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.Donkey;
import net.minecraft.world.entity.animal.nautilus.AbstractNautilus;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.animal.equine.Mule;
import net.minecraft.world.entity.animal.equine.SkeletonHorse;
import net.minecraft.world.entity.animal.equine.ZombieHorse;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.polarbear.PolarBear;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.monster.cubemob.AbstractCubeMob;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.phys.Vec3;
import com.google.common.base.Suppliers;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.api.model.NativeActorIntegerQueries;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;

/** Immutable live actor inputs shared by animation frames and attached particle contexts. */
public final class BedrockActorQueries {

    /**
     * Rendered-frame queries that a sample answers only from its own state. Native state adds only set flags, so flags
     * from the rendered frame must not outlive it.
     */
    private static final Set<String> SAMPLED_ONLY = sampledOnly();
    /** Target 1.26.60.5 SharedTypes::Legacy::ArmorSlot: head, torso, legs, feet, body. */
    private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
        EquipmentSlot.FEET, EquipmentSlot.BODY};
    // A Java carrier can outlive a native actor. Weak identity keys also separate carriers with reused entity IDs.
    private static final Map<Entity, ActorClocks> CLOCKS = new MapMaker().weakKeys().makeMap();
    private static final Map<Entity, Vibration> VIBRATIONS = new MapMaker().weakKeys().makeMap();
    private static final EquipmentSlot[] EQUIPMENT_COUNT_SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.BODY};
    // Llama queries run for each llama every frame, and values() copies the array on every call.
    private static final DyeColor[] DYE_COLORS = DyeColor.values();
    /** Refresh native metadata even when the actor has not produced another render frame. */
    /*
     * Snapshots are immutable and replaced when the server updates the actor, so their queries are derived once.
     * Every rendered actor reads them on every frame, and the flag queries alone have hundreds of entries.
     */
    private static final Map<NativeActorMessage.Snapshot, Map<String, Object>> NATIVE_STATES = new MapMaker().weakKeys().makeMap();
    private static final Map<String, Object> ABSENT_STATE = nativeQueries(null);

    private BedrockActorQueries() {
    }

    private static Set<String> sampledOnly() {
        final Set<String> names = new HashSet<>(NativeActorIntegerQueries.names());
        names.addAll(NativeActorFlagQueries.FLAGS.keySet());
        names.addAll(List.of("has_target", "has_head_gear", "is_riding_any_entity_of_type"));
        return Set.copyOf(names);
    }

    /**
     * The rendered queries with live actor state on top. The result layers the new state over {@code rendered}
     * instead of copying it, since attached emitters sample every rendered actor each frame.
     */
    public static Map<String, Object> sample(final Entity actor, final NativeActorMessage.Snapshot state,
                                              final Map<String, ?> rendered) {
        final Map<String, Object> queries = HashMap.newHashMap(64);
        queries.putAll(nativeState(state));
        queries.put("is_emoting", isEmoting(actor.getUUID(), state));
        queries.putAll(actorState(actor, state));
        queries.put("is_alive", actor.isAlive());
        queries.put("is_on_ground", actor.onGround());
        queries.put("is_in_water", actor.isInWater());
        queries.put("ground_speed", groundSpeed(positionDelta(actor)));
        queries.put("is_riding", actor.isPassenger());
        queries.putAll(equipmentAndVehicle(actor));
        // Native queries read the actor's status flags. Java state only stands in where no native snapshot exists and for
        // the local player, whose flags Java predicts. A native custom actor can use a non-living Java carrier.
        if (actor instanceof LivingEntity living && (state == null || state.localPlayer())) {
            queries.put("is_sneaking", living.isShiftKeyDown());
            queries.put("is_swimming", living.isSwimming());
            queries.put("is_gliding", living.isFallFlying());
            queries.put("is_sleeping", living.isSleeping());
            queries.put("is_using_item", living.isUsingItem());
        } else if (state == null) {
            queries.put("is_sneaking", actor.isShiftKeyDown());
            queries.put("is_swimming", actor.isSwimming());
        }
        return BedrockQueryLayer.owning(rendered, SAMPLED_ONLY, queries);
    }

    /**
     * Entity state that target 1.26.60.5 queries read from the actor itself. Values are captured now, so query closures
     * do not retain the entity. The returned map is new, and callers merge it into their frame queries.
     */
    public static Map<String, Object> actorMotion(final Entity actor, final float partial) {
        // Sized for every motion query, so frame building does not rehash as it fills.
        final Map<String, Object> queries = HashMap.newHashMap(48);
        // query.has_rider (0x142cb80d0) tests whether the actor carries passengers.
        queries.put("has_rider", actor.isVehicle());
        final Vec3 position = actor.position();
        queries.put("position", (BedrockActorAnimation.Query) args -> switch (headIndex(args)) {
            case 0 -> (float) position.x;
            case 1 -> (float) position.y;
            case 2 -> (float) position.z;
            default -> 0F;
        });
        // Capture passenger order and angles before animation sampling moves to a worker.
        final List<Entity> riders = actor.getPassengers();
        if (riders.isEmpty()) {
            queries.put("rider_head_x_rotation", 0F);
            queries.put("rider_head_y_rotation", 0F);
        } else {
            final float[] pitches = new float[riders.size()];
            final float[] yaws = new float[riders.size()];
            for (int i = 0; i < riders.size(); i++) {
                final Entity rider = riders.get(i);
                pitches[i] = Mth.rotLerp(partial, rider.xRotO, rider.getXRot());
                yaws[i] = rider instanceof LivingEntity living ? Mth.rotLerp(partial, living.yHeadRotO, living.yHeadRot)
                        : Mth.rotLerp(partial, rider.yRotO, rider.getYRot());
            }
            final boolean horse = equine(actor);
            final float body = horse && actor instanceof LivingEntity living
                    ? Mth.rotLerp(partial, living.yBodyRotO, living.yBodyRot) : 0F;
            queries.put("rider_head_x_rotation", (BedrockActorAnimation.Query) args -> {
                final int index = headIndex(args);
                return index >= 0 && index < pitches.length ? pitches[index] : 0F;
            });
            queries.put("rider_head_y_rotation", (BedrockActorAnimation.Query) args -> {
                if (args.size() != (horse ? 2 : 1) || !(args.getFirst() instanceof Number seat)) {
                    return 0F;
                }
                final int index = seat.intValue();
                if (index < 0 || index >= yaws.length) {
                    return 0F;
                }
                if (!horse) {
                    return yaws[index];
                }
                if (!(args.getLast() instanceof Number limit)) {
                    return 0F;
                }
                final float clamp = Math.abs(limit.floatValue());
                return Math.clamp(Mth.wrapDegrees(yaws[index] - body), -clamp, clamp);
            });
        }
        // query.time_of_day (0x142cc8b80) is fmod(time + 6000, 24000) / 24000, so midnight is 0 and noon 0.5.
        if (actor.level() != null) {
            queries.put("time_of_day", (actor.level().getOverworldClockTime() + 6000L) % 24000L / 24000F);
        }
        // query.yaw_speed (Actor vtable +0x80, 0x142c300c0) is the wrapped per-tick body yaw change times 20, in degrees
        // per second. It reads the same component as the body yaw virtual (0x142c384e0).
        queries.put("yaw_speed", actor instanceof LivingEntity living
                ? Mth.wrapDegrees(living.yBodyRot - living.yBodyRotO) * 20F : 0F);
        // query.swelling_dir (0x142cb9340) reads the swell component's direction, 0 without the component. Creepers
        // mirror it in Java. The wither's death system grows its swell without writing a direction, so it stays 0.
        queries.put("swelling_dir", actor instanceof Creeper creeper ? (float) creeper.getSwellDir() : 0F);
        // query.unhappy_counter (0x142cb2d90) is a stub that always answers 0.
        queries.put("unhappy_counter", 0F);
        if (!(actor instanceof Player)) {
            // query.cape_flap_amount answers the resting 6 / 126 for actors other than players.
            queries.put("cape_flap_amount", 6F / 126F);
            // query.is_jumping tests the jump component (0x8fd20e98). Only the server registers JumpControlSystem, so a
            // client never sees it on remote actors.
            queries.put("is_jumping", false);
        }
        float hitAge = -1F;
        if (actor instanceof Player player && actor.level() != null) {
            hitAge = BedrockActorState.state(player.getUUID()) != null ? BedrockActorState.kineticHitAge(player)
                    : kineticHitTicks(player.lastKineticHitFeedbackTime, actor.level().getGameTime());
        }
        queries.put("ticks_since_last_kinetic_weapon_hit", hitAge);
        // query.vertical_speed (0x142cb3b80) is the actor's per-tick vertical position change in blocks per second.
        queries.put("vertical_speed", (float) positionDelta(actor).y * 20F);
        final float pitch = Mth.rotLerp(partial, actor.xRotO, actor.getXRot());
        // query.eye_target_x_rotation (0x142cb9c60) and query.eye_target_y_rotation (0x142cb9d20) return the guardian eye
        // offset from 0x14acd6bc0: twice the root of the horizontal turn toward the look target, and 1 when the target
        // is below the eye. Java's GuardianModel computes the same offset; both answer 0 without a target.
        final float[] eye = actor instanceof Guardian guardian ? guardianEye(guardian, partial) : new float[2];
        queries.put("eye_target_x_rotation", eye[0]);
        queries.put("eye_target_y_rotation", eye[1]);
        // query.is_carrying_block (0x142cb9210) answers only for the enderman: 1 while its held block is not air. Java keeps
        // that block as the carried block state.
        queries.put("is_carrying_block", actor instanceof Enderman enderman && enderman.getCarriedBlock() != null
                && !enderman.getCarriedBlock().isAir());
        if (actor instanceof LivingEntity living) {
            // query.health (0x142cc0250) rounds the health attribute up to a whole number (0x142977d40) and answers 0 at
            // or below zero; the iron golem's crack textures read it.
            queries.put("health", nativeHealth(living.getHealth()));
            // query.equipment_count (0x142cba860, helper 0x140ba0bc0) counts the non-empty hand, armor and body slots.
            int equipped = 0;
            for (final EquipmentSlot slot : EQUIPMENT_COUNT_SLOTS) {
                final ItemStack item = living.getItemBySlot(slot);
                if (item != null && !item.isEmpty()) {
                    equipped++;
                }
            }
            queries.put("equipment_count", (float) equipped);
        }
        // A frame can outlive its actor. Resolve the common surface only if a pack asks for it.
        final Vec3 feet = actor.position();
        final var surface = Suppliers.memoize(() -> BedrockParticleSurface.sample(feet));
        queries.put("surface_particle_texture_coordinate", (BedrockActorAnimation.Query) _ -> surface.get().origin());
        queries.put("surface_particle_texture_size", (BedrockActorAnimation.Query) _ -> surface.get().size());
        queries.put("surface_particle_color", (BedrockActorAnimation.Query) _ -> surface.get().color());
        // query.body_x_rotation (0x142cb4470) interpolates the actor pitch with the delta wrapped to [-180, 180).
        queries.put("body_x_rotation", pitch);
        // query.time_stamp (0x142cb8120) is the level tick.
        if (actor.level() != null) {
            queries.put("time_stamp", (float) actor.level().getGameTime());
        }
        // query.is_levitating (0x142cb3f90) tests mob effect 24, levitation.
        queries.put("is_levitating", actor instanceof LivingEntity living && living.hasEffect(MobEffects.LEVITATION));
        // query.current_squish_value (0x142cb7b80) and query.previous_squish_value (0x142cb7c10) answer the slime family's
        // raw squish fields and 0 for other actors.
        queries.put("current_squish_value", actor instanceof AbstractCubeMob cube ? cube.squish : 0F);
        queries.put("previous_squish_value", actor instanceof AbstractCubeMob cube ? cube.oSquish : 0F);
        // query.wing_flap_position (0x142cb7ca0) and query.wing_flap_speed (0x142cb7de0) read the wing flap component,
        // 0 without one. The parrot keeps the same flap state in Java.
        queries.put("wing_flap_position", actor instanceof Parrot parrot ? parrot.flap : 0F);
        queries.put("wing_flap_speed", actor instanceof Parrot parrot ? parrot.flapSpeed : 0F);
        // query.standing_scale (0x142cb4e60) squares the polar bear's interpolated stand animation divided by 6, which
        // Java's getStandingAnimationScale returns before the square.
        final float standing = actor instanceof PolarBear bear ? bear.getStandingAnimationScale(partial) : 0F;
        queries.put("standing_scale", standing * standing);
        // query.is_grazing (0x142cbf440) asks equines for their eating state and sheep for a running eat timer.
        queries.put("is_grazing", actor instanceof AbstractHorse horse ? horse.isEating()
                : actor instanceof Sheep sheep && sheep.eatAnimationTick > 0);
        queries.put("head_roll_angle", actor instanceof Wolf wolf ? wolf.getHeadRollAngle(partial) : 0F);
        // The timer advances one tick before the angle reported to the animation.
        queries.put("is_shaking_wetness", actor instanceof Wolf wolf && wolf.shakeAnim > 0F);
        queries.put("shake_angle", actor instanceof Wolf wolf ? wolf.shakeAnimO : 0F);
        final float yaw = Mth.rotLerp(partial, actor.yRotO, actor.getYRot());
        final boolean wither = actor instanceof WitherBoss;
        final float[] witherPitch = wither ? ((WitherBoss) actor).getHeadXRots().clone() : new float[2];
        final float[] witherYaw = wither ? ((WitherBoss) actor).getHeadYRots().clone() : new float[2];
        // query.head_x_rotation (0x142cb53a0): index 0 is the interpolated pitch, 1 and 2 are the wither's side heads.
        queries.put("head_x_rotation", (BedrockActorAnimation.Query) args -> headIndex(args) == 0 ? pitch
                : wither && (headIndex(args) == 1 || headIndex(args) == 2) ? witherPitch[headIndex(args) - 1] : 0F);
        if (equine(actor) && actor instanceof LivingEntity living) {
            // Equine actors return the head yaw relative to the body, clamped to the argument.
            final float relative = Mth.wrapDegrees(Mth.rotLerp(partial, living.yHeadRotO, living.yHeadRot)
                    - Mth.rotLerp(partial, living.yBodyRotO, living.yBodyRot));
            queries.put("head_y_rotation", (BedrockActorAnimation.Query) args -> args.size() == 1
                    && args.getFirst() instanceof Number limit ? Math.clamp(relative, -Math.abs(limit.floatValue()), Math.abs(limit.floatValue())) : 0F);
        } else {
            // Other actors read a head index like query.head_x_rotation.
            queries.put("head_y_rotation", (BedrockActorAnimation.Query) args -> headIndex(args) == 0 ? yaw
                    : wither && (headIndex(args) == 1 || headIndex(args) == 2) ? witherYaw[headIndex(args) - 1] : 0F);
        }
        return queries;
    }

    /** The truncated head index of a single numeric argument, or -1 for any other argument list. */
    private static int headIndex(final List<Object> args) {
        return args.size() == 1 && args.getFirst() instanceof Number index ? (int) index.floatValue() : -1;
    }

    /** Target 1.26.60.5 ActorType.EquineAnimal (0x205300) covers horses, donkeys and mules, not llamas or camels. */
    public static boolean equine(final Entity actor) {
        return actor instanceof Horse || actor instanceof Donkey || actor instanceof Mule
                || actor instanceof SkeletonHorse || actor instanceof ZombieHorse;
    }

    /** Bedrock horse armor index: none, leather, iron, gold, diamond, copper, netherite; -1 for anything else. */
    public static int equineArmorIndex(final ItemStack body) {
        if (body == null || body.isEmpty()) {
            return 0;
        }
        if (body.is(Items.LEATHER_HORSE_ARMOR)) {
            return 1;
        }
        if (body.is(Items.IRON_HORSE_ARMOR)) {
            return 2;
        }
        if (body.is(Items.GOLDEN_HORSE_ARMOR)) {
            return 3;
        }
        if (body.is(Items.DIAMOND_HORSE_ARMOR)) {
            return 4;
        }
        if (body.is(Items.COPPER_HORSE_ARMOR)) {
            return 5;
        }
        if (body.is(Items.NETHERITE_HORSE_ARMOR)) {
            return 6;
        }
        return -1;
    }

    /** Whether the native controller draws this body item itself instead of through a Java equipment layer. */
    public static boolean nativeBodyEquipment(final Entity actor, final ItemStack body) {
        if (body == null || body.isEmpty()) {
            return false;
        }
        if (equine(actor)) {
            return equineArmorIndex(body) >= 1;
        }
        return actor instanceof Llama && llamaDecorIndex(body) > 0;
    }

    private static ItemStack armorItem(final ItemStack[] armor, final List<Object> args, final int count) {
        if (args.size() != count || !(args.getFirst() instanceof Number slot)) {
            return null;
        }
        final int index = (int) slot.floatValue();
        return index < 0 || index >= armor.length || armor[index].isEmpty() ? null : armor[index];
    }

    public static void vibrationDetected(final Entity actor, final NativeActorMessage.Snapshot state) {
        VIBRATIONS.put(actor, new Vibration(state.lifetime(), actor.level().getGameTime()));
    }

    private static float[] guardianEye(final Guardian guardian, final float partial) {
        Entity target = guardian.getActiveAttackTarget();
        if (target == null) {
            final Minecraft client = Minecraft.getInstance();
            target = client == null ? null : client.getCameraEntity();
        }
        if (target == null) {
            return new float[2];
        }
        return guardianEye(guardian.getEyePosition(partial), guardian.getViewVector(partial), target.getEyePosition(partial));
    }

    static float[] guardianEye(final Vec3 eye, final Vec3 view, final Vec3 lookAt) {
        final Vec3 horizontal = new Vec3(view.x, 0D, view.z);
        final Vec3 side = new Vec3(eye.x - lookAt.x, 0D, eye.z - lookAt.z).normalize().yRot((float) Math.PI / 2F);
        final double turn = horizontal.dot(side);
        return new float[]{Mth.sqrt((float) Math.abs(turn)) * 2F * (float) Math.signum(turn), lookAt.y - eye.y > 0D ? 0F : 1F};
    }

    static float nativeHealth(final float health) {
        return ActorQueries.nativeHealth(health);
    }

    static float wolfTailAngle(final Set<ActorFlags> flags, final float health, final float maxHealth) {
        return ActorQueries.wolfTailAngle(flags.contains(ActorFlags.ANGRY), flags.contains(ActorFlags.TAMED), health, maxHealth);
    }

    static float kineticHitTicks(final long lastHit, final long gameTime) {
        return ActorQueries.kineticHitTicks(lastHit, gameTime);
    }

    /** Bedrock llama decor index: 0 for none, 1-16 in DyeColor order, -1 for a non-carpet body item. */
    public static int llamaDecorIndex(final ItemStack body) {
        if (body == null || body.isEmpty()) {
            return 0;
        }
        for (final DyeColor color : DYE_COLORS) {
            if (body.is(Items.CARPET.pick(color))) {
                return color.getId() + 1;
            }
        }
        return -1;
    }

    /**
     * Target 1.26.60.5 query.armor_texture_slot (Actor vtable +0x248, 0x142c33410). EquineAnimal (0x205300) actors read
     * their horse armor index, which the vanilla horse array orders none, leather, iron, gold, diamond. Nautilus
     * (0x2395) and ZombieNautilus (0x12396) read their own armor index. Other actors return the armor texture type,
     * which follows the native armor texture registration order (0x145945660): leather, chain, iron, diamond, gold,
     * elytra, turtle. They answer -1 for an empty slot or an item outside that list.
     */
    private static int armorTextureType(final ArmorOwner owner, final ItemStack item) {
        return switch (owner) {
            case EQUINE -> equineArmorIndex(item);
            case NAUTILUS -> 0;
            case OTHER -> {
                if (item == null) {
                    yield -1;
                }
                if (item.is(Items.LEATHER_HELMET) || item.is(Items.LEATHER_CHESTPLATE) || item.is(Items.LEATHER_LEGGINGS)
                        || item.is(Items.LEATHER_BOOTS)) {
                    yield 0;
                }
                if (item.is(Items.CHAINMAIL_HELMET) || item.is(Items.CHAINMAIL_CHESTPLATE) || item.is(Items.CHAINMAIL_LEGGINGS)
                        || item.is(Items.CHAINMAIL_BOOTS)) {
                    yield 1;
                }
                if (item.is(Items.IRON_HELMET) || item.is(Items.IRON_CHESTPLATE) || item.is(Items.IRON_LEGGINGS)
                        || item.is(Items.IRON_BOOTS)) {
                    yield 2;
                }
                if (item.is(Items.DIAMOND_HELMET) || item.is(Items.DIAMOND_CHESTPLATE) || item.is(Items.DIAMOND_LEGGINGS)
                        || item.is(Items.DIAMOND_BOOTS)) {
                    yield 3;
                }
                if (item.is(Items.GOLDEN_HELMET) || item.is(Items.GOLDEN_CHESTPLATE) || item.is(Items.GOLDEN_LEGGINGS)
                        || item.is(Items.GOLDEN_BOOTS)) {
                    yield 4;
                }
                if (item.is(Items.ELYTRA)) {
                    yield 5;
                }
                if (item.is(Items.TURTLE_HELMET)) {
                    yield 6;
                }
                yield -1;
            }
        };
    }

    /**
     * Target 1.26.60.5 query.armor_color_slot (Actor vtable +0x250, 0x142c336c0) answers 1 unless the slot item is
     * colorable, then reads its color channel. Undyed leather keeps the default leather color.
     */
    private static boolean dyeable(final ItemStack item) {
        return item.has(DataComponents.DYED_COLOR) || item.is(Items.LEATHER_HELMET) || item.is(Items.LEATHER_CHESTPLATE)
                || item.is(Items.LEATHER_LEGGINGS) || item.is(Items.LEATHER_BOOTS) || item.is(Items.LEATHER_HORSE_ARMOR)
                || item.is(Items.WOLF_ARMOR);
    }

    /** Capture equipment and native vehicle identity without retaining entities in query closures. */
    public static Map<String, Object> equipmentAndVehicle(final Entity actor) {
        final Map<String, Object> queries = new HashMap<>();
        if (actor instanceof LivingEntity living) {
            queries.put("has_head_gear", !living.getItemBySlot(EquipmentSlot.HEAD).isEmpty());
            // query.is_item_equipped reads the carried main-hand item without an argument; 'main_hand' or 0 and
            // 'off_hand' or 1 pick a hand, and any other argument answers 0. Players answer it from their item animation.
            final ItemStack mainHand = living.getItemBySlot(EquipmentSlot.MAINHAND);
            final ItemStack offHand = living.getItemBySlot(EquipmentSlot.OFFHAND);
            final boolean main = mainHand != null && !mainHand.isEmpty();
            final boolean off = offHand != null && !offHand.isEmpty();
            queries.put("is_item_equipped", (BedrockActorAnimation.Query) arguments -> {
                if (arguments.isEmpty() || "main_hand".equals(arguments.getFirst())) {
                    return main;
                }
                if ("off_hand".equals(arguments.getFirst())) {
                    return off;
                }
                if (arguments.size() == 1 && arguments.getFirst() instanceof Number number && Float.isFinite(number.floatValue())) {
                    return switch ((int) number.floatValue()) {
                        case 0 -> main;
                        case 1 -> off;
                        default -> false;
                    };
                }
                return false;
            });
            final ItemStack[] armor = new ItemStack[ARMOR_SLOTS.length];
            for (int slot = 0; slot < armor.length; slot++) {
                armor[slot] = living.getItemBySlot(ARMOR_SLOTS[slot]).copy();
            }
            final ArmorOwner owner = equine(actor) ? ArmorOwner.EQUINE
                    : actor instanceof AbstractNautilus ? ArmorOwner.NAUTILUS : ArmorOwner.OTHER;
            // Capture the body item, not the actor, so the query map does not retain the weak entity key.
            final ItemStack body = owner == ArmorOwner.EQUINE ? living.getItemBySlot(EquipmentSlot.BODY).copy() : null;
            queries.put("armor_texture_slot", (BedrockActorAnimation.Query) args -> {
                if (owner == ArmorOwner.EQUINE) {
                    return (float) equineArmorIndex(body);
                }
                if (args.size() != 1) {
                    return 0F;
                }
                return (float) armorTextureType(owner, armorItem(armor, args, 1));
            });
            queries.put("armor_color_slot", (BedrockActorAnimation.Query) args -> {
                final ItemStack item = armorItem(armor, args, 2);
                if (item == null || !(args.get(1) instanceof Number channel) || !dyeable(item)) {
                    return 1F;
                }
                final int rgb = DyedItemColor.getOrDefault(item, DyedItemColor.LEATHER_COLOR);
                return switch ((int) channel.floatValue()) {
                    case 0 -> (rgb >> 16 & 0xFF) / 255F;
                    case 1 -> (rgb >> 8 & 0xFF) / 255F;
                    case 2 -> (rgb & 0xFF) / 255F;
                    default -> 1F;
                };
            });
        }
        final Entity vehicle = actor.getVehicle();
        final var state = vehicle == null ? null : BedrockActorState.state(vehicle.getUUID());
        if (vehicle == null || state != null && !state.identifier().isEmpty()) {
            final String identifier = vehicle == null ? "" : state.identifier();
            queries.put("is_riding_any_entity_of_type", (BedrockActorAnimation.Query) arguments ->
                    !identifier.isEmpty() && arguments.stream().anyMatch(identifier::equals));
        }
        // Target 1.26.60.5 query.has_any_leashed_entity_of_type (0x143f6a150) needs string arguments and answers 1 when an
        // actor leashed to this one has one of those identifiers. No argument or a non-string argument answers 0.
        final WeakReference<Entity> holder = new WeakReference<>(actor);
        queries.put("has_any_leashed_entity_of_type", (BedrockActorAnimation.Query) arguments ->
                !arguments.isEmpty() && arguments.stream().allMatch(String.class::isInstance)
                        && leashedIdentifiers(holder.get()).stream().anyMatch(arguments::contains));
        return queries;
    }

    private static List<String> leashedIdentifiers(final Entity holder) {
        if (holder == null || holder.level() == null) {
            return List.of();
        }
        return holder.level().getEntities(holder, holder.getBoundingBox().inflate(Leashable.MAXIMUM_ALLOWED_LEASHED_DIST),
                        entity -> entity instanceof Leashable leashable && leashable.getLeashHolder() == holder).stream()
                .map(entity -> BedrockActorState.state(entity.getUUID()))
                .filter(state -> state != null && !state.identifier().isEmpty())
                .map(NativeActorMessage.Snapshot::identifier)
                .toList();
    }

    /**
     * Queries that need both the Java actor and its native snapshot, and that native keeps as client-side actor state.
     * Natively drawn world actors and particle attachments both read them.
     */
    public static Map<String, Object> actorState(final Entity actor, final NativeActorMessage.Snapshot state) {
        final Map<String, Object> queries = new HashMap<>();
        // The native panda tick (0x149a88eb0) adds 1 each tick to the sneeze counter (0x28d4de72) while SNEEZING is set
        // and to the roll counter (0x17f5049d) while ROLLING is set, and resets each to 0 otherwise.
        // query.sneeze_counter (0x142cb4be0) and query.roll_counter (0x142cb4d20) return those counters.
        final Set<ActorFlags> counted = state == null ? Set.of() : state.flags();
        final long gameTime = actor.level() == null ? 0L : actor.level().getGameTime();
        // query.heartbeat_phase (0x142cbb010) reads the heartbeat component that 0x146d27200 updates each tick: a beat
        // starts once the level tick passes the last beat by HEARTBEAT_INTERVAL_TICKS, and the phase is the ticks since
        // the beat over the interval, clamped to [0, 1]. A zero interval keeps the phase at 0.
        final int interval = state == null || state.integerMetadata() == null ? 0
                : state.integerMetadata().getOrDefault(ActorDataIds.HEARTBEAT_INTERVAL_TICKS, 0);
        final var clocks = ActorClocks.sample(actor, state == null ? null : state.lifetime(), counted, interval, gameTime);
        queries.put("sneeze_counter", clocks == null ? 0F : ActorClocks.count(clocks.sneeze, gameTime));
        queries.put("roll_counter", clocks == null ? 0F : ActorClocks.count(clocks.roll, gameTime));
        queries.put("heartbeat_phase", interval <= 0 ? 0F : (float) (gameTime - clocks.beat) / interval);
        // The native query (0x14196e1b0) measures level ticks from actor event 77, even after tendril motion ends.
        final var vibration = VIBRATIONS.get(actor);
        if (vibration != null && state != null && vibration.lifetime().equals(state.lifetime())) {
            queries.put("time_since_last_vibration_detection", Math.max(0L, gameTime - vibration.tick()) * 0.05F);
        }
        // query.tail_angle (0x142cb9480) answers only for the wolf: 1.5393804 while ANGRY (25), the tamed health curve
        // while TAMED (28) and pi / 5 otherwise. Java's own tail angle uses a different tamed curve.
        queries.put("tail_angle", actor instanceof Wolf wolf ? wolfTailAngle(counted, wolf.getHealth(), wolf.getMaxHealth()) : 0F);
        return queries;
    }

    public static Map<String, Object> nativeState(final NativeActorMessage.Snapshot state) {
        if (state == null) {
            return ABSENT_STATE;
        }
        return NATIVE_STATES.computeIfAbsent(state, BedrockActorQueries::nativeQueries);
    }

    private static Map<String, Object> nativeQueries(final NativeActorMessage.Snapshot state) {
        final Map<String, Object> queries = new HashMap<>();
        queries.putAll(state == null ? Map.of() : NativeActorIntegerQueries.values(state.identifier(), state.integerMetadata()));
        final Map<ActorDataIds, Number> data = state == null || state.numericMetadata() == null ? Map.of() : state.numericMetadata();
        // Target 1.26.60.5 query.has_owner (0x142cb7fa0) reads the OWNER long and answers 1 unless it is -1 or absent.
        queries.put("has_owner", data.get(ActorDataIds.OWNER) instanceof Long owner && owner != -1L);
        // query.is_shield_powered (0x142cb78b0) answers 0 for actors other than the wither. A wither answers 0 only while
        // its AERIAL_ATTACK short is nonzero.
        queries.put("is_shield_powered", state != null && "minecraft:wither".equals(state.identifier())
                && !(data.get(ActorDataIds.AERIAL_ATTACK) instanceof Short attack && attack != 0));
        final Set<ActorFlags> flags = state == null ? Set.of() : state.flags();
        if (state != null && state.targetId() != null) {
            queries.put("has_target", state.targetId() != 0);
        }
        NativeActorFlagQueries.put(queries, flags);
        queries.put("is_riding", flags.contains(ActorFlags.RIDING));
        // Target 1.26.60.5 query.model_scale (0x142cbfaa0) returns the model scale in blocks per pixel, which is
        // the actor SCALE data divided by the 16-pixel model unit. Horse scripts subtract it from 0.0625.
        queries.put("model_scale", state == null ? 1F / 16F : state.scale() / 16F);
        // query.is_ghost (0x142cb9be0) is 1 only for the elder guardian ghost; real guardians keep their ghost field false.
        queries.put("is_ghost", state != null && "minecraft:elder_guardian_ghost".equals(state.identifier()));
        // query.get_name (0x142cc0410) returns the actor's name tag as a string.
        queries.put("get_name", state == null ? "" : state.name());
        final Map<String, Object> properties = state == null ? Map.of() : state.properties();
        queries.put("variant", state == null ? 0 : state.variant());
        queries.put("mark_variant", state == null ? 0 : state.markVariant());
        // Target 1.26.60.5 query.property logs and returns 0 for a non-string or unknown name instead of failing.
        queries.put("property", (BedrockActorAnimation.Query) args -> args.size() != 1 || !(args.getFirst() instanceof String name)
                ? 0F : properties.getOrDefault(name, 0F));
        queries.put("has_property", (BedrockActorAnimation.Query) args -> !args.isEmpty()
                && properties.containsKey(String.valueOf(args.getFirst())));
        queries.put("spellcolor", state == null || state.spellColor() == null ? MolangColor.ZERO
                : MolangColor.fromArgb(state.spellColor()));
        return Map.copyOf(queries);
    }

    /** Native metadata and accepted emote playback both contribute current actor status. */
    public static boolean isEmoting(final UUID actor, final NativeActorMessage.Snapshot state) {
        // Local playback cancels before the server necessarily clears its metadata flag.
        return actor != null && BedrockEmotePlayback.playing(actor)
                || state != null && !state.localPlayer() && state.flags().contains(ActorFlags.EMOTING);
    }

    /**
     * The per-tick position change. Target 1.26.60.5 ground_speed and vertical_speed read this delta (component
     * 0xf96968b0). Java's delta movement only follows motion packets, so it stays at zero for remote mobs that walk.
     */
    public static Vec3 positionDelta(final Entity actor) {
        return new Vec3(actor.getX() - actor.xo, actor.getY() - actor.yo, actor.getZ() - actor.zo);
    }

    public static float groundSpeed(final Vec3 movement) {
        return ActorQueries.groundSpeed(movement.x, movement.y, movement.z);
    }

    private record Vibration(UUID lifetime, long tick) {
    }

    private record ActorClocks(UUID lifetime, long sneeze, long roll, long beat) {
        private static final long INACTIVE = Long.MIN_VALUE;

        static ActorClocks sample(final Entity actor, final UUID lifetime, final Set<ActorFlags> flags, final int interval, final long now) {
            final boolean sneezing = flags.contains(ActorFlags.SNEEZING);
            final boolean rolling = flags.contains(ActorFlags.ROLLING);
            final var previous = CLOCKS.get(actor);
            if (!sneezing && !rolling && interval <= 0) {
                if (previous != null) {
                    CLOCKS.remove(actor);
                }
                return null;
            }
            final boolean same = previous != null && previous.lifetime.equals(lifetime);
            final long sneeze = start(sneezing, same ? previous.sneeze : INACTIVE, now);
            final long roll = start(rolling, same ? previous.roll : INACTIVE, now);
            final long beat = start(interval > 0, same && previous.beat >= now - interval ? previous.beat : INACTIVE, now);
            if (same && previous.sneeze == sneeze && previous.roll == roll && previous.beat == beat) {
                return previous;
            }
            final var clocks = new ActorClocks(lifetime, sneeze, roll, beat);
            CLOCKS.put(actor, clocks);
            return clocks;
        }

        private static long start(final boolean active, final long previous, final long now) {
            if (!active) {
                return INACTIVE;
            }
            return previous == INACTIVE || previous > now ? now : previous;
        }

        private static float count(final long start, final long now) {
            return start == INACTIVE ? 0F : now - start + 1L;
        }
    }

    private enum ArmorOwner {

        EQUINE, NAUTILUS, OTHER

    }

}

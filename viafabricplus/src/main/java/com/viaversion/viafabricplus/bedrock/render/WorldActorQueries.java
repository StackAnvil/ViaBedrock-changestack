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

import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorQueries;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockCatAnimation;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockCatAnimation;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.cubemob.SulfurCube;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.model.Position3f;

import java.util.HashMap;
import java.util.Map;

final class WorldActorQueries {

    private static final int DRAGON_HISTORY_FRAMES = 24;

    private WorldActorQueries() {
    }

    static Map<String, Object> actorQueries(final Entity entity, final NativeActorMessage.Snapshot snapshot,
                                          final float partial, final float yaw, final Map<String, Object> input) {
        final Map<String, Object> queries = new HashMap<>(input);
        queries.putAll(BedrockActorQueries.equipmentAndVehicle(entity));
        queries.putAll(BedrockActorQueries.actorMotion(entity, partial));
        queries.putAll(BedrockActorQueries.actorState(entity, snapshot));
        queries.put("is_alive", entity.isAlive());
        queries.put("is_on_ground", entity.onGround());
        queries.put("is_in_water", entity.isInWater());
        queries.put("is_in_lava", entity.isInLava());
        queries.put("is_in_ui", false);
        queries.put("is_first_person", false);
        queries.put("frame_alpha", partial);
        // Unit tests evaluate the query map without a game renderer, so the camera stays optional.
        final var minecraft = Minecraft.getInstance();
        final var renderer = minecraft == null ? null : minecraft.gameRenderer;
        final var camera = renderer == null ? null : renderer.mainCamera();
        queries.put("camera_rotation", camera == null ? BedrockActorFrame.cameraRotation(0F, 0F)
                : BedrockActorFrame.cameraRotation(camera.xRot(), camera.yRot()));
        // query.is_attached_to_entity hides the fireworks rocket body. A free rocket is never attached.
        queries.put("is_attached_to_entity", false);
        // Native query.hurt_time and query.hurt_direction read the HURT and HURT_DIR actor data as floats.
        queries.put("hurt_time", actorData(snapshot, ActorDataIds.HURT));
        queries.put("hurt_direction", actorData(snapshot, ActorDataIds.HURT_DIR));
        // query.shake_time drives a stuck arrow's wobble; Java keeps the same countdown on the arrow.
        queries.put("shake_time", entity instanceof AbstractArrow arrow ? (float) arrow.shakeTime : 0F);
        queries.put("position_delta", positionDeltaQuery(entity));
        if (entity instanceof LivingEntity living) {
            queries.putAll(BedrockPlayerSkins.equipmentQueries(living));
            // query.swim_amount is the interpolated swim pose (0x140bb1500), which Java keeps as getSwimAmount.
            queries.put("swim_amount", living.getSwimAmount(partial));
            queries.put("target_x_rotation", Mth.rotLerp(partial, entity.xRotO, entity.getXRot()));
            queries.put("target_y_rotation", Mth.rotLerp(partial, living.yHeadRotO, living.yHeadRot) - yaw);
            queries.put("modified_distance_moved", living.walkAnimation.position(partial));
            // Target 1.26.60.5 query.modified_move_speed (0x142cb46f0) clamps the walk speed to 1 and scales babies by 1.5.
            queries.put("modified_move_speed", Math.min(living.walkAnimation.speed(partial), 1F)
                    * (snapshot != null && snapshot.flags().contains(ActorFlags.BABY) ? 1.5F : 1F));
            queries.put("ground_speed", BedrockActorQueries.groundSpeed(BedrockActorQueries.positionDelta(entity)));
            queries.put("is_riding", entity.isPassenger());
            queries.putAll(BedrockPlayerSkins.heldItemQueries(living));
        } else {
            // Non-living actors read their own pitch and a zero head rotation relative to the body.
            queries.put("target_x_rotation", Mth.rotLerp(partial, entity.xRotO, entity.getXRot()));
            queries.put("target_y_rotation", 0F);
            if (entity instanceof EndCrystal crystal) {
                queries.put("show_bottom", crystal.showsBottom());
            }
        }
        // query.sit_amount (0x142cb4aa0) and query.lie_amount (0x142cb4b30) answer only for the panda. Their helpers
        // 0x149a89730 and 0x149a89ab0 clamp the current and previous amounts to [0, 1] and interpolate them with the
        // frame alpha.
        final boolean panda = snapshot != null && "minecraft:panda".equals(snapshot.identifier());
        final Map<ActorDataIds, Number> data = snapshot == null ? null : snapshot.numericMetadata();
        queries.put("sit_amount", panda ? pandaAmount(data, ActorDataIds.SITTING_AMOUNT, ActorDataIds.SITTING_AMOUNT_PREVIOUS, partial) : 0F);
        queries.put("lie_amount", panda ? pandaAmount(data, ActorDataIds.LAYING_AMOUNT, ActorDataIds.LAYING_AMOUNT_PREVIOUS, partial) : 0F);
        // Native query.swell_amount (0x142cb4fe0) interpolates the client swell and divides by 28. Creepers swell like
        // Creeper.getSwelling. Only ClientWitherBossTickDeathSystem (0x144ae8ee0) grows a wither's swell, by 1 per tick
        // of its death animation, so it follows the Java client death ticks.
        // The dragon's wing flap and death animation read its flap time and death ticks.
        if (entity instanceof EnderDragon dragon) {
            queries.put("wing_flap_position", Mth.lerp(partial, dragon.oFlapTime, dragon.flapTime));
            queries.put("death_ticks", (float) dragon.dragonDeathTime);
        }
        if (entity instanceof Creeper creeper) {
            queries.put("swell_amount", creeper.getSwelling(partial));
        } else if (entity instanceof WitherBoss wither) {
            queries.put("swell_amount", witherSwell(wither.deathTime, partial));
        }
        // Native query.fuse_time is -1 until a sulfur cube is primed, then the remaining fuse ticks.
        if (entity instanceof SulfurCube cube) {
            queries.put("fuse_time", cube.isPrimed() ? cube.getFuse() : -1);
        }
        // query.overlay_alpha (0x142cb7a40) reads the wither's overlay component. The same death system adds 0.005 per
        // tick, while the living wither tick (0x1438b5720) fades it by 0.0075 per tick toward 0.
        if (entity instanceof WitherBoss wither) {
            queries.put("overlay_alpha", Math.min(1F, wither.deathTime * .005F));
        }
        return queries;
    }

    static float pandaAmount(final Map<ActorDataIds, Number> data, final ActorDataIds current, final ActorDataIds previous,
                             final float partial) {
        if (data == null) {
            return 0F;
        }
        final float from = data.get(previous) instanceof Float value ? Math.clamp(value, 0F, 1F) : 0F;
        final float to = data.get(current) instanceof Float value ? Math.clamp(value, 0F, 1F) : 0F;
        return from + (to - from) * partial;
    }

    /** The previous swell is one death tick behind while the wither dies, and both stay 0 before that. */
    static float witherSwell(final int deathTicks, final float partial) {
        return deathTicks <= 0 ? 0F : (deathTicks - 1 + partial) / 28F;
    }

    static Map<String, Float> actorVariables(final Entity entity, final NativeActorMessage.Snapshot snapshot, final float partial) {
        if (snapshot != null && "minecraft:goat".equals(snapshot.identifier())) {
            final var metadata = snapshot.integerMetadata();
            final int horns = metadata == null ? 2 : metadata.getOrDefault(ActorDataIds.GOAT_HORN_COUNT, 2);
            return Map.of("goat_has_left_horn", horns > 0 ? 1F : 0F, "goat_has_right_horn", horns >= 2 ? 1F : 0F);
        }
        if (snapshot != null && "minecraft:tropicalfish".equals(snapshot.identifier())) {
            // Native fish copy their variant and mark_variant into the two controller variables.
            return Map.of("tropicalfish.base", (float) snapshot.variant(),
                    "tropicalfish.pattern", (float) (snapshot.variant() * 6 + snapshot.markVariant()));
        }
        if (BedrockActorQueries.equine(entity) && entity instanceof LivingEntity living) {
            // Native controllers read the horse armor index from this variable, not from an armor query argument.
            return Map.of("armor_texture_slot",
                    (float) BedrockActorQueries.equineArmorIndex(living.getItemBySlot(EquipmentSlot.BODY)));
        }
        if (entity instanceof Llama llama) {
            // Bedrock maps llama armor to slot.armor.chest, so Java keeps the carpet in the chest slot.
            ItemStack decor = llama.getItemBySlot(EquipmentSlot.CHEST);
            if (decor.isEmpty()) {
                decor = llama.getItemBySlot(EquipmentSlot.BODY);
            }
            // 0 is the no-carpet entry; the controller keeps the trader decor for mark_variant 1 at 0.
            return Map.of("DecorTextureIndex", (float) BedrockActorQueries.llamaDecorIndex(decor));
        }
        if (entity instanceof Cat cat) {
            final var animation = ((IBedrockCatAnimation) cat).viaFabricPlusBedrock$catAnimation();
            if (snapshot == null) {
                return animation.variables(null, partial, false);
            }
            final var bounds = BedrockCatAnimation.playerSearchBounds(
                    new Position3f((float) cat.getX(), (float) cat.getY(), (float) cat.getZ()),
                    snapshot, BedrockActorState.bounds(cat.getUUID()));
            final boolean lieOnPlayer = cat.level().getEntitiesOfClass(Player.class,
                    new AABB(bounds.minX(), bounds.minY(), bounds.minZ(), bounds.maxX(), bounds.maxY(), bounds.maxZ()))
                    .stream().anyMatch(Player::isSleeping);
            return animation.variables(snapshot, partial, lieOnPlayer);
        }
        if (entity instanceof ArmorStand) {
            // The native engine copies POSE_INDEX and HURT into the variables that the vanilla pose and wiggle controllers read.
            return Map.of("armor_stand.pose_index", actorData(snapshot, ActorDataIds.POSE_INDEX),
                    "armor_stand.hurt_time", actorData(snapshot, ActorDataIds.HURT));
        }
        if (entity instanceof EnderDragon dragon) {
            // The vanilla dragon scripts read the engine's flight history as historical_frame_N.rot_y and .pos_y
            // (frames 0 to 23); Java keeps the same history for its dragon renderer.
            final Map<String, Float> history = new HashMap<>();
            for (int frame = 0; frame < DRAGON_HISTORY_FRAMES; frame++) {
                final var sample = dragon.flightHistory.get(frame, partial);
                history.put("historical_frame_" + frame + ".rot_y", sample.yRot());
                history.put("historical_frame_" + frame + ".pos_y", (float) sample.y());
            }
            return Map.copyOf(history);
        }
        if (entity instanceof Shulker shulker) {
            return Map.of("shulker.peekamount", shulker.getClientPeekAmount(partial),
                    "shulker.facingdirection", (float) shulker.getAttachFace().get3DDataValue());
        }
        return Map.of();
    }

    /** Integer actor data as the native float input, or zero when the server did not send an integer value. */
    static float actorData(final NativeActorMessage.Snapshot snapshot, final ActorDataIds id) {
        final var metadata = snapshot == null ? null : snapshot.integerMetadata();
        return metadata == null ? 0F : metadata.getOrDefault(id, 0).floatValue();
    }

    static BedrockActorAnimation.Query positionDeltaQuery(final Entity entity) {
        final double dx = entity.getX() - entity.xo;
        final double dy = entity.getY() - entity.yo;
        final double dz = entity.getZ() - entity.zo;
        return args -> args.size() != 1 ? 0F : switch (((Number) args.getFirst()).intValue()) {
            case 0 -> dx;
            case 1 -> dy;
            case 2 -> dz;
            default -> 0F;
        };
    }

}

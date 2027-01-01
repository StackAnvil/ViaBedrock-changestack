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

import net.pistonmaster.cubeconverter.molang.runtime.value.MolangUv;
import com.google.gson.JsonParser;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.function.Predicate;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BedrockActorQueriesTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        for (final var item : List.of(Items.DIAMOND_HELMET, Items.CARVED_PUMPKIN,
                Items.LEATHER_HELMET, Items.ELYTRA, Items.DIAMOND_HORSE_ARMOR, Items.IRON_HORSE_ARMOR,
                Items.LEATHER_HORSE_ARMOR, Items.GOLDEN_HORSE_ARMOR, Items.COPPER_HORSE_ARMOR,
                Items.NETHERITE_HORSE_ARMOR, Items.SADDLE)) {
            if (!item.builtInRegistryHolder().areComponentsBound()) {
                item.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
            }
        }
    }

    @Test
    void bannerPhaseUsesTheAbsoluteActorPosition() {
        final Entity actor = mock(Entity.class);
        when(actor.position()).thenReturn(new Vec3(-12, 72, 15));
        final var position = (BedrockActorAnimation.Query) BedrockActorQueries.actorMotion(actor, 1F).get("position");
        assertEquals(-12F, position.evaluate(List.of(0)));
        assertEquals(72F, position.evaluate(List.of(1)));
        assertEquals(15F, position.evaluate(List.of(2)));
        assertEquals(0F, position.evaluate(List.of(3)));
    }

    @Test
    void mountSamplesTheRequestedPassengerBeforeTheWorkerRuns() {
        final Entity mount = mock(Entity.class);
        final var rider = mock(LivingEntity.class);
        rider.yHeadRotO = 170;
        rider.yHeadRot = -170;
        when(rider.getXRot()).thenReturn(50F);
        when(mount.getPassengers()).thenReturn(List.of(mock(Entity.class), rider));
        final var queries = BedrockActorQueries.actorMotion(mount, .5F);
        rider.yHeadRot = 0;
        final var pitch = (BedrockActorAnimation.Query) queries.get("rider_head_x_rotation");
        final var yaw = (BedrockActorAnimation.Query) queries.get("rider_head_y_rotation");
        assertEquals(25F, pitch.evaluate(List.of(1)));
        assertEquals(180F, yaw.evaluate(List.of(1)));
        assertEquals(0F, yaw.evaluate(List.of(2)));
        assertEquals(0F, pitch.evaluate(List.of(-1)));
        final Horse horse = mock(Horse.class);
        when(horse.getPassengers()).thenReturn(List.of(rider));
        when(horse.getItemBySlot(any())).thenReturn(ItemStack.EMPTY);
        horse.yBodyRot = 45;
        final var horseYaw = (BedrockActorAnimation.Query) BedrockActorQueries.actorMotion(horse, 1F).get("rider_head_y_rotation");
        assertEquals(-20F, horseYaw.evaluate(List.of(0, 20)));
    }

    @Test
    void samplesHeadEquipmentWithoutRetainingStacksOrStaleCarrierValues() throws Exception {
        final var actor = mock(LivingEntity.class);
        when(actor.getDeltaMovement()).thenReturn(Vec3.ZERO);
        when(actor.getItemBySlot(any(EquipmentSlot.class))).thenReturn(ItemStack.EMPTY);
        final var environment = new BedrockMolang();
        final var expression = BedrockMolang.Program.parse(JsonParser.parseString("\"q.has_head_gear ? 7 : 3\""), 0);
        Map<String, Object> captured = Map.of("geometry_scale", 2F);
        Map<String, Object> helmet = null;
        for (final ItemStack head : List.of(ItemStack.EMPTY, new ItemStack(Items.DIAMOND_HELMET),
                new ItemStack(Items.CARVED_PUMPKIN), ItemStack.EMPTY)) {
            when(actor.getItemBySlot(EquipmentSlot.HEAD)).thenReturn(head);
            captured = BedrockActorQueries.sample(actor, state(Set.of()), captured);
            environment.resetQueries(captured);
            assertEquals(head.isEmpty() ? 3 : 7, environment.evaluate(expression, 0));
            assertTrue(environment.hasCompleteQueries());
            assertEquals(2F, captured.get("geometry_scale"));
            if (!head.isEmpty()) {
                helmet = captured;
            }
        }
        environment.resetQueries(helmet);
        assertEquals(7, environment.evaluate(expression, 0));
        final var carrier = mock(Entity.class);
        when(carrier.getDeltaMovement()).thenReturn(Vec3.ZERO);
        final var unknown = BedrockActorQueries.sample(carrier, state(Set.of()), helmet);
        assertFalse(unknown.containsKey("has_head_gear"));
        assertEquals(true, helmet.get("has_head_gear"));
    }

    @Test
    void samplesNativeVehicleTypesAndClearsUnavailableOrDismountedBindings() throws Exception {
        final var actor = mock(Entity.class);
        when(actor.getDeltaMovement()).thenReturn(Vec3.ZERO);
        final var vehicle = mock(Entity.class);
        final UUID vehicleId = UUID.randomUUID();
        when(vehicle.getUUID()).thenReturn(vehicleId);
        final var known = new HashMap<UUID, NativeActorMessage.Snapshot>();
        final var environment = new BedrockMolang();
        final var expression = BedrockMolang.Program.parse(JsonParser.parseString(
                "\"q.is_riding_any_entity_of_type('minecraft:horse','test:boat') ? 9 : 4\""), 0);
        Map<String, Object> captured = Map.of();
        Map<String, Object> mounted = null;
        try (var states = mockStatic(BedrockActorState.class)) {
            states.when(() -> BedrockActorState.state(vehicleId)).thenAnswer(_ -> known.get(vehicleId));
            for (final String identifier : List.of("", "minecraft:boat", "minecraft:horse", "test:boat")) {
                when(actor.getVehicle()).thenReturn(identifier.isEmpty() ? null : vehicle);
                final var source = state(Set.of());
                known.put(vehicleId, new NativeActorMessage.Snapshot(vehicleId, UUID.randomUUID(), false, 1,
                        identifier, "", 1F, Set.of(), 0, 0, null, Map.of()));
                captured = BedrockActorQueries.sample(actor, source, captured);
                environment.resetQueries(captured);
                assertEquals(identifier.equals("minecraft:horse") || identifier.equals("test:boat") ? 9 : 4,
                        environment.evaluate(expression, 0));
                assertTrue(environment.hasCompleteQueries());
                mounted = captured;
            }
            known.clear();
            final var unavailable = BedrockActorQueries.sample(actor, state(Set.of()), captured);
            assertFalse(unavailable.containsKey("is_riding_any_entity_of_type"));
            environment.resetQueries(unavailable);
            environment.evaluate(expression, 0);
            assertFalse(environment.hasCompleteQueries());
            when(actor.getVehicle()).thenReturn(null);
            final var dismounted = BedrockActorQueries.sample(actor, state(Set.of()), unavailable);
            environment.resetQueries(dismounted);
            assertEquals(4, environment.evaluate(expression, 0));
            assertTrue(environment.hasCompleteQueries());
            environment.resetQueries(mounted);
            assertEquals(9, environment.evaluate(expression, 0));
        }
    }

    @Test
    void evaluatesNativeIntegerQueriesAcrossUpdatesAndClearsUnavailableVersions() throws Exception {
        final var carrier = mock(Entity.class);
        when(carrier.getDeltaMovement()).thenReturn(Vec3.ZERO);
        final var legacy = state(Set.of());
        final var environment = new BedrockMolang();
        final var expression = BedrockMolang.Program.parse(JsonParser.parseString("\"q.skin_id + 10 * q.trade_tier\""), 0);
        Map<String, Object> captured = Map.of("geometry_scale", 2F);
        Map<String, Object> first = null;
        for (final var metadata : List.of(Map.of(ActorDataIds.SKIN_ID, 2, ActorDataIds.TRADE_TIER, 3),
                Map.of(ActorDataIds.SKIN_ID, -1), Map.<ActorDataIds, Integer>of())) {
            final var current = new NativeActorMessage.Snapshot(legacy.uuid(), legacy.lifetime(), false, legacy.runtimeId(),
                    legacy.identifier(), legacy.name(), 1F, Set.of(), 0, 0, null, Map.of(), -7L, 0L, metadata);
            captured = BedrockActorQueries.sample(carrier, current, captured);
            environment.queries(captured);
            assertEquals(metadata.getOrDefault(ActorDataIds.SKIN_ID, 0) + 10 * metadata.getOrDefault(ActorDataIds.TRADE_TIER, 0),
                    environment.evaluate(expression, 0));
            assertEquals(2F, captured.get("geometry_scale"));
            if (first == null) {
                first = captured;
            }
        }
        environment.queries(first);
        assertEquals(32, environment.evaluate(expression, 0));
        for (final var retired : Arrays.asList(legacy, null)) {
            final var unavailable = BedrockActorQueries.sample(carrier, retired, first);
            assertFalse(unavailable.containsKey("skin_id"));
            assertFalse(unavailable.containsKey("trade_tier"));
            assertEquals(2F, unavailable.get("geometry_scale"));
        }
        assertThrows(UnsupportedOperationException.class, () -> BedrockActorQueries.sample(carrier, legacy, Map.of()).clear());
    }

    @Test
    void evaluatesTargetMetadataWithoutTrackedTargetAndClearsUnknownLegacyState() throws Exception {
        final var carrier = mock(Entity.class);
        when(carrier.getDeltaMovement()).thenReturn(Vec3.ZERO);
        final var legacy = state(Set.of());
        final var environment = new BedrockMolang();
        final var expression = BedrockMolang.Program.parse(JsonParser.parseString("\"q.has_target ? 9 : 4\""), 0);
        Map<String, Object> captured = Map.of();
        for (long target : new long[]{0, 1, -1, Long.MIN_VALUE, Long.MAX_VALUE}) {
            final var current = new NativeActorMessage.Snapshot(legacy.uuid(), legacy.lifetime(), false, legacy.runtimeId(),
                    legacy.identifier(), legacy.name(), 1F, Set.of(), 0, 0, null, Map.of(), -7L, target);
            captured = BedrockActorQueries.sample(carrier, current, captured);
            environment.queries(captured);
            assertEquals(target == 0 ? 4 : 9, environment.evaluate(expression, 0));
        }
        assertEquals(true, captured.get("has_target"));
        assertFalse(BedrockActorQueries.sample(carrier, legacy, captured).containsKey("has_target"));
        assertFalse(BedrockActorQueries.sample(carrier, null, captured).containsKey("has_target"));
        assertEquals(true, captured.get("has_target"));
    }

    @Test
    void refreshesLocalPlayerStatusWithoutAnotherAnimationFrameOrSharedMutableQueries() throws Exception {
        final var actor = mock(LivingEntity.class);
        when(actor.getDeltaMovement()).thenReturn(Vec3.ZERO);
        when(actor.getItemBySlot(any(EquipmentSlot.class))).thenReturn(ItemStack.EMPTY);
        // Java predicts the local player's status, so its state replaces the snapshot flags.
        final var nativeState = localState(Set.of(ActorFlags.SNEAKING, ActorFlags.RIDING, ActorFlags.SWIMMING,
                ActorFlags.GLIDING, ActorFlags.SLEEPING, ActorFlags.USINGITEM));
        final Map<String, Object> stale = Map.of("is_sneaking", false, "is_riding", false, "is_swimming", false,
                "is_gliding", false, "is_sleeping", false, "is_using_item", false, "geometry_scale", 2F);
        final var expression = BedrockMolang.Program.parse(JsonParser.parseString(
                "\"q.is_sneaking+2*q.is_riding+4*q.is_swimming+8*q.is_gliding+16*q.is_sleeping+32*q.is_using_item\""), 0);
        final var environment = new BedrockMolang();
        Map<String, Object> first = null;
        for (int bits = 0; bits < 64; bits++) {
            when(actor.isShiftKeyDown()).thenReturn((bits & 1) != 0);
            when(actor.isPassenger()).thenReturn((bits & 2) != 0);
            when(actor.isSwimming()).thenReturn((bits & 4) != 0);
            when(actor.isFallFlying()).thenReturn((bits & 8) != 0);
            when(actor.isSleeping()).thenReturn((bits & 16) != 0);
            when(actor.isUsingItem()).thenReturn((bits & 32) != 0);
            final var queries = BedrockActorQueries.sample(actor, nativeState, stale);
            environment.queries(queries);
            assertEquals(bits, environment.evaluate(expression, 0));
            assertEquals(2F, queries.get("geometry_scale"));
            if (first == null) {
                first = queries;
            }
        }
        assertEquals(false, first.get("is_riding"));
        assertEquals(false, stale.get("is_riding"));
        assertThrows(UnsupportedOperationException.class, () -> BedrockActorQueries.sample(actor, nativeState, stale).clear());
    }

    @Test
    void retainsNativeCarrierStatusAndReplacesRetiredMetadataWithoutTheRender() throws Exception {
        final var carrier = mock(Entity.class);
        when(carrier.getDeltaMovement()).thenReturn(Vec3.ZERO);
        when(carrier.isPassenger()).thenReturn(true);
        final var current = BedrockActorQueries.sample(carrier, state(Set.of(ActorFlags.SNEAKING, ActorFlags.SWIMMING,
                ActorFlags.GLIDING, ActorFlags.SLEEPING, ActorFlags.USINGITEM, ActorFlags.CRAWLING,
                ActorFlags.BABY, ActorFlags.SITTING, ActorFlags.SADDLED, ActorFlags.CHARGING,
                ActorFlags.HAS_DASH_COOLDOWN, ActorFlags.TAMED)), Map.of());
        final var environment = new BedrockMolang();
        final var expression = BedrockMolang.Program.parse(JsonParser.parseString(
                "\"q.is_sneaking+q.is_riding+q.is_swimming+q.is_gliding+q.is_sleeping+q.is_using_item"
                        + "+q.is_crawling+q.is_baby+q.is_sitting+q.is_saddled+q.is_charging+q.has_dash_cooldown+q.is_tamed\""), 0);
        environment.queries(current);
        assertEquals(13, environment.evaluate(expression, 0));
        when(carrier.isPassenger()).thenReturn(false);
        environment.queries(BedrockActorQueries.sample(carrier, state(Set.of()), current));
        assertEquals(0, environment.evaluate(expression, 0));
        environment.queries(current);
        assertEquals(13, environment.evaluate(expression, 0));
        environment.queries(BedrockActorQueries.sample(carrier, null, current));
        assertEquals(0, environment.evaluate(expression, 0));
    }

    @Test
    void remoteActorsKeepTheirNativeStatusFlagsOverJavaState() throws Exception {
        final var actor = mock(LivingEntity.class);
        when(actor.getDeltaMovement()).thenReturn(Vec3.ZERO);
        when(actor.getItemBySlot(any(EquipmentSlot.class))).thenReturn(ItemStack.EMPTY);
        when(actor.isSleeping()).thenReturn(false);
        when(actor.isSwimming()).thenReturn(true);
        final var queries = BedrockActorQueries.sample(actor, state(Set.of(ActorFlags.SLEEPING, ActorFlags.SHEARED)), Map.of());
        assertEquals(true, queries.get("is_sleeping"));
        assertEquals(true, queries.get("is_sheared"));
        // A clear flag reads as 0 without counting as a missing query, as the native callback returns 0.0.
        final var environment = new BedrockMolang();
        environment.resetQueries(queries);
        assertEquals(0, environment.evaluate(BedrockMolang.Program.parse(JsonParser.parseString("\"q.is_swimming\""), 1), 1));
        assertTrue(environment.hasCompleteQueries());
        // Target 1.26.60.5 registers these three names on one TIMER_FLAG_2 callback.
        final var timer = BedrockActorQueries.nativeState(state(Set.of(ActorFlags.TIMER_FLAG_2)));
        assertEquals(true, timer.get("is_feeling_happy"));
        assertEquals(true, timer.get("is_rising"));
        assertEquals(true, timer.get("timer_flag_2"));
    }

    @Test
    void answersUnknownOrNonStringPropertiesWithZeroAndPublishesTheModelScale() {
        final var snapshot = new NativeActorMessage.Snapshot(UUID.randomUUID(), UUID.randomUUID(), false, 1,
                "test:carrier", "", 2F, Set.of(), 0, 0, null, Map.of("test:mode", 3));
        final var queries = BedrockActorQueries.nativeState(snapshot);
        final var property = (BedrockActorAnimation.Query) queries.get("property");
        assertEquals(3, property.evaluate(List.of("test:mode")));
        assertEquals(0F, property.evaluate(List.of("test:missing")));
        assertEquals(0F, property.evaluate(List.of(5F)));
        assertEquals(0F, property.evaluate(List.of()));
        assertEquals(2F / 16F, queries.get("model_scale"));
    }

    @Test
    void clampsEquineHeadYawAndReadsOtherActorsByHeadIndex() {
        final var horse = mock(Horse.class);
        when(horse.getY()).thenReturn(.5);
        horse.yHeadRotO = horse.yHeadRot = 50F;
        horse.yBodyRotO = horse.yBodyRot = 10F;
        final var equine = BedrockActorQueries.actorMotion(horse, 1F);
        final var equineYaw = (BedrockActorAnimation.Query) equine.get("head_y_rotation");
        assertEquals(30F, equineYaw.evaluate(List.of(30F)));
        assertEquals(40F, equineYaw.evaluate(List.of(60F)));
        assertEquals(0F, equineYaw.evaluate(List.of()));
        assertEquals(10F, equine.get("vertical_speed"));

        final var actor = mock(LivingEntity.class);
        when(actor.getDeltaMovement()).thenReturn(Vec3.ZERO);
        when(actor.getYRot()).thenReturn(120F);
        when(actor.getXRot()).thenReturn(-20F);
        actor.yRotO = 120F;
        actor.xRotO = -20F;
        final var other = BedrockActorQueries.actorMotion(actor, 1F);
        final var yaw = (BedrockActorAnimation.Query) other.get("head_y_rotation");
        final var pitch = (BedrockActorAnimation.Query) other.get("head_x_rotation");
        assertEquals(120F, yaw.evaluate(List.of(0F)));
        assertEquals(0F, yaw.evaluate(List.of(1F)));
        assertEquals(-20F, pitch.evaluate(List.of(0.9F)));
        assertEquals(0F, pitch.evaluate(List.of()));
    }

    @Test
    void reportsArmorTextureTypesColorsAndBodyYawSpeedBySlot() {
        final var actor = mock(LivingEntity.class);
        when(actor.getItemBySlot(any(EquipmentSlot.class))).thenReturn(ItemStack.EMPTY);
        when(actor.getItemBySlot(EquipmentSlot.HEAD)).thenReturn(new ItemStack(Items.LEATHER_HELMET));
        when(actor.getItemBySlot(EquipmentSlot.CHEST)).thenReturn(new ItemStack(Items.ELYTRA));
        when(actor.getItemBySlot(EquipmentSlot.BODY)).thenReturn(new ItemStack(Items.DIAMOND_HORSE_ARMOR));
        final var queries = BedrockActorQueries.equipmentAndVehicle(actor);
        final var texture = (BedrockActorAnimation.Query) queries.get("armor_texture_slot");
        final var color = (BedrockActorAnimation.Query) queries.get("armor_color_slot");
        // Native order: leather 0 ... elytra 5. The vanilla cape controller hides the cape for 5 in the torso slot.
        assertEquals(0F, texture.evaluate(List.of(0F)));
        assertEquals(5F, texture.evaluate(List.of(1F)));
        assertEquals(-1F, texture.evaluate(List.of(2F)));
        assertEquals(-1F, texture.evaluate(List.of(4F)));
        assertEquals(0F, texture.evaluate(List.of()));
        final var horse = mock(Horse.class);
        when(horse.getItemBySlot(any(EquipmentSlot.class))).thenReturn(ItemStack.EMPTY);
        when(horse.getItemBySlot(EquipmentSlot.BODY)).thenReturn(new ItemStack(Items.DIAMOND_HORSE_ARMOR));
        final var horseTexture = (BedrockActorAnimation.Query) BedrockActorQueries.equipmentAndVehicle(horse).get("armor_texture_slot");
        // The horse reads its body armor and ignores the query argument: none, leather, iron, gold, diamond.
        assertEquals(4F, horseTexture.evaluate(List.of(4F)));
        assertEquals(4F, horseTexture.evaluate(List.of(1F)));
        assertEquals(0xA0 / 255F, (float) color.evaluate(List.of(0F, 0F)), 1.0E-6F);
        assertEquals(1F, color.evaluate(List.of(0F, 3F)));
        assertEquals(1F, color.evaluate(List.of(1F, 0F)));
        assertEquals(1F, color.evaluate(List.of(0F)));

        when(actor.getDeltaMovement()).thenReturn(Vec3.ZERO);
        actor.yBodyRotO = 350F;
        actor.yBodyRot = 5F;
        assertEquals(300F, (float) BedrockActorQueries.actorMotion(actor, 1F).get("yaw_speed"), 1.0E-4F);
    }

    @Test
    void mapsEveryHorseArmorToItsBedrockArrayIndex() {
        assertEquals(0, BedrockActorQueries.equineArmorIndex(ItemStack.EMPTY));
        assertEquals(1, BedrockActorQueries.equineArmorIndex(new ItemStack(Items.LEATHER_HORSE_ARMOR)));
        assertEquals(2, BedrockActorQueries.equineArmorIndex(new ItemStack(Items.IRON_HORSE_ARMOR)));
        assertEquals(3, BedrockActorQueries.equineArmorIndex(new ItemStack(Items.GOLDEN_HORSE_ARMOR)));
        assertEquals(4, BedrockActorQueries.equineArmorIndex(new ItemStack(Items.DIAMOND_HORSE_ARMOR)));
        assertEquals(5, BedrockActorQueries.equineArmorIndex(new ItemStack(Items.COPPER_HORSE_ARMOR)));
        assertEquals(6, BedrockActorQueries.equineArmorIndex(new ItemStack(Items.NETHERITE_HORSE_ARMOR)));
        assertEquals(-1, BedrockActorQueries.equineArmorIndex(new ItemStack(Items.SADDLE)));
    }

    @Test
    void mapsLlamaCarpetsToBedrockDecorIndexes() {
        assertEquals(0, BedrockActorQueries.llamaDecorIndex(ItemStack.EMPTY));
        assertEquals(1, BedrockActorQueries.llamaDecorIndex(carpet(DyeColor.WHITE)));
        assertEquals(9, BedrockActorQueries.llamaDecorIndex(carpet(DyeColor.LIGHT_GRAY)));
        assertEquals(16, BedrockActorQueries.llamaDecorIndex(carpet(DyeColor.BLACK)));
        assertEquals(-1, BedrockActorQueries.llamaDecorIndex(new ItemStack(Items.IRON_HORSE_ARMOR)));
    }

    private static ItemStack carpet(final DyeColor color) {
        final Item item = Items.CARPET.pick(color);
        if (!item.builtInRegistryHolder().areComponentsBound()) {
            item.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
        return new ItemStack(item);
    }

    @Test
    void readsAngryAndPoweredFromTheirNativeStatusFlags() throws Exception {
        // Galaxite blasters start reloading on is_angry and choose the team texture from is_powered.
        final var expression = BedrockMolang.Program.parse(JsonParser.parseString("\"q.is_angry+2*q.is_powered\""), 0);
        final var environment = new BedrockMolang();
        environment.resetQueries(BedrockActorQueries.nativeState(state(Set.of(ActorFlags.ANGRY, ActorFlags.POWERED))));
        assertEquals(3, environment.evaluate(expression, 0));
        environment.resetQueries(BedrockActorQueries.nativeState(state(Set.of(ActorFlags.CHARGED, ActorFlags.IGNITED))));
        assertEquals(0, environment.evaluate(expression, 0));
        assertTrue(environment.hasCompleteQueries());
    }

    private static NativeActorMessage.Snapshot localState(final Set<ActorFlags> flags) {
        return new NativeActorMessage.Snapshot(UUID.randomUUID(), UUID.randomUUID(), true, 1,
                "test:carrier", "", 1, flags, 0, 0, null, Map.of());
    }

    private static NativeActorMessage.Snapshot state(final Set<ActorFlags> flags) {
        return new NativeActorMessage.Snapshot(UUID.randomUUID(), UUID.randomUUID(), false, 1,
                "test:carrier", "", 1, flags, 0, 0, null, Map.of());
    }

    @Test
    void readsWitherShieldAndOwnerFromTheirNativeDataTypes() {
        final var shielded = BedrockActorQueries.nativeState(typedState("minecraft:wither", Map.of(ActorDataIds.OWNER, 42L)));
        assertEquals(true, shielded.get("is_shield_powered"));
        assertEquals(true, shielded.get("has_owner"));
        final var attacking = BedrockActorQueries.nativeState(typedState("minecraft:wither",
                Map.of(ActorDataIds.AERIAL_ATTACK, (short) 1, ActorDataIds.OWNER, -1L)));
        assertEquals(false, attacking.get("is_shield_powered"));
        assertEquals(false, attacking.get("has_owner"));
        assertEquals(false, BedrockActorQueries.nativeState(typedState("minecraft:zombie", Map.of())).get("is_shield_powered"));
    }

    private static NativeActorMessage.Snapshot typedState(final String identifier, final Map<ActorDataIds, Number> data) {
        return new NativeActorMessage.Snapshot(UUID.randomUUID(), UUID.randomUUID(), false, 1, identifier, "", 1F, Set.of(),
                0, 0, null, Map.of(), 1L, 0L, Map.of(), new NativeActorMessage.Colors(0, 0), data);
    }

    @Test
    void countsWholeTicksSinceTheLastKineticHitAndAnswersMinusOneBeforeIt() {
        assertEquals(-1F, BedrockActorQueries.kineticHitTicks(Integer.MIN_VALUE, 100L));
        assertEquals(0F, BedrockActorQueries.kineticHitTicks(100L, 100L));
        assertEquals(5F, BedrockActorQueries.kineticHitTicks(95L, 100L));
    }

    @Test
    @SuppressWarnings("unchecked")
    void matchesLeashedActorIdentifiersOnlyForStringArguments() {
        final var ghast = mock(Entity.class);
        final var level = mock(Level.class);
        when(ghast.level()).thenReturn(level);
        when(ghast.getBoundingBox()).thenReturn(new AABB(0, 0, 0, 4, 4, 4));
        final var boat = mock(Boat.class);
        final UUID boatId = UUID.randomUUID();
        when(boat.getUUID()).thenReturn(boatId);
        when(boat.getLeashHolder()).thenReturn(ghast);
        final var loose = mock(Boat.class);
        when(loose.getUUID()).thenReturn(UUID.randomUUID());
        when(level.getEntities(eq(ghast), any(AABB.class), any(Predicate.class))).thenAnswer(call -> {
            final Predicate<Entity> filter = call.getArgument(2);
            return List.<Entity>of(boat, loose).stream().filter(filter).toList();
        });
        try (var states = mockStatic(BedrockActorState.class)) {
            states.when(() -> BedrockActorState.state(boatId)).thenReturn(new NativeActorMessage.Snapshot(boatId, UUID.randomUUID(),
                    false, 1, "minecraft:chest_boat", "", 1F, Set.of(), 0, 0, null, Map.of()));
            final var query = (BedrockActorAnimation.Query) BedrockActorQueries.equipmentAndVehicle(ghast).get("has_any_leashed_entity_of_type");
            assertEquals(true, query.evaluate(List.of("minecraft:boat", "minecraft:chest_boat")));
            assertEquals(false, query.evaluate(List.of("minecraft:horse")));
            assertEquals(false, query.evaluate(List.of()));
            assertEquals(false, query.evaluate(List.of("minecraft:chest_boat", 1F)));
        }
    }

    private static NativeActorMessage.Snapshot timedActor(final UUID uuid, final UUID lifetime, final Set<ActorFlags> flags, final int interval) {
        return new NativeActorMessage.Snapshot(uuid, lifetime, false, 1, "test:actor", "", 1F, flags,
                0, 0, null, Map.of(), -7L, 0L, Map.of(ActorDataIds.HEARTBEAT_INTERVAL_TICKS, interval));
    }

    @Test
    void replacementActorWithTheSameUuidStartsItsOwnAnimationClocks() {
        final var actor = mock(Entity.class);
        final var level = mock(Level.class);
        final var uuid = UUID.randomUUID();
        final var lifetime = UUID.randomUUID();
        final var flags = Set.of(ActorFlags.SNEEZING, ActorFlags.ROLLING);
        when(actor.getUUID()).thenReturn(uuid);
        when(actor.level()).thenReturn(level);
        when(level.getGameTime()).thenReturn(100L, 110L, 120L);
        BedrockActorQueries.actorState(actor, timedActor(uuid, lifetime, flags, 40));
        final var updated = BedrockActorQueries.actorState(actor, timedActor(uuid, lifetime, flags, 40));
        assertEquals(11F, updated.get("sneeze_counter"));
        assertEquals(.25F, updated.get("heartbeat_phase"));
        final var replacement = BedrockActorQueries.actorState(actor, timedActor(uuid, UUID.randomUUID(), flags, 40));
        assertAll(() -> assertEquals(1F, replacement.get("roll_counter")),
                () -> assertEquals(1F, replacement.get("sneeze_counter")),
                () -> assertEquals(0F, replacement.get("heartbeat_phase")));
    }

    @Test
    void countsPandaSneezeTicksWhileTheFlagStaysSetAndResetsAfterwards() {
        final var panda = mock(Entity.class);
        final var level = mock(Level.class);
        when(panda.level()).thenReturn(level);
        when(level.getGameTime()).thenReturn(10L, 10L, 13L, 14L, 20L);
        final var active = timedActor(UUID.randomUUID(), UUID.randomUUID(), Set.of(ActorFlags.SNEEZING), 0);
        final var idle = timedActor(active.uuid(), active.lifetime(), Set.of(), 0);
        assertEquals(1F, BedrockActorQueries.actorState(panda, active).get("sneeze_counter"));
        assertEquals(1F, BedrockActorQueries.actorState(panda, active).get("sneeze_counter"));
        assertEquals(4F, BedrockActorQueries.actorState(panda, active).get("sneeze_counter"));
        assertEquals(0F, BedrockActorQueries.actorState(panda, idle).get("sneeze_counter"));
        assertEquals(1F, BedrockActorQueries.actorState(panda, active).get("sneeze_counter"));
    }

    @Test
    void wolfQueriesStartAfterTheFirstTickAndExposeThePreviousShakeAngle() {
        final var wolf = mock(Wolf.class);
        wolf.isShaking = true;
        assertEquals(false, BedrockActorQueries.actorMotion(wolf, 1F).get("is_shaking_wetness"));

        wolf.shakeAnimO = 0.6F;
        wolf.shakeAnim = 0.65F;
        final var queries = BedrockActorQueries.actorMotion(wolf, 1F);
        assertEquals(true, queries.get("is_shaking_wetness"));
        assertEquals(0.6F, queries.get("shake_angle"));
    }

    @Test
    void raisesTheWolfTailLikeNativeForAngryTamedAndWildWolves() {
        assertEquals(1.5393804F, BedrockActorQueries.wolfTailAngle(Set.of(ActorFlags.ANGRY, ActorFlags.TAMED), 4F, 40F));
        assertEquals(.55F * (float) Math.PI, BedrockActorQueries.wolfTailAngle(Set.of(ActorFlags.TAMED), 40F, 40F), 1.0E-6F);
        assertEquals((float) Math.PI / 5F, BedrockActorQueries.wolfTailAngle(Set.of(), 8F, 8F));
    }

    @Test
    void turnsTheGuardianEyeTowardItsTargetAndDropsItForTargetsBelow() {
        final float[] ahead = BedrockActorQueries.guardianEye(new Vec3(0, 1, 0), new Vec3(0, 0, 1), new Vec3(0, 3, 5));
        assertEquals(0F, ahead[0], 1.0E-6F);
        assertEquals(0F, ahead[1]);
        final float[] side = BedrockActorQueries.guardianEye(new Vec3(0, 1, 0), new Vec3(0, 0, 1), new Vec3(5, 0, 0));
        assertEquals(2F, Math.abs(side[0]), 1.0E-5F);
        assertEquals(1F, side[1]);
    }

    @Test
    void roundsNativeHealthUpToWholePoints() {
        assertEquals(0F, BedrockActorQueries.nativeHealth(-1F));
        assertEquals(1F, BedrockActorQueries.nativeHealth(.2F));
        assertEquals(100F, BedrockActorQueries.nativeHealth(100F));
    }

    @Test
    void vibrationTimeContinuesPastTheTendrilAnimationAndResetsOnReplacement() {
        final var actor = mock(Entity.class);
        final var level = mock(Level.class);
        when(actor.level()).thenReturn(level);
        when(level.getGameTime()).thenReturn(100L, 100L, 100L, 130L, 134L, 135L, 136L);
        final var state = timedActor(UUID.randomUUID(), UUID.randomUUID(), Set.of(), 0);
        final String query = "time_since_last_vibration_detection";
        assertFalse(BedrockActorQueries.actorState(actor, state).containsKey(query));
        BedrockActorQueries.vibrationDetected(actor, state);
        assertEquals(0F, BedrockActorQueries.actorState(actor, state).get(query));
        assertEquals(1.5F, BedrockActorQueries.actorState(actor, state).get(query));
        BedrockActorQueries.vibrationDetected(actor, state);
        assertEquals(0.05F, BedrockActorQueries.actorState(actor, state).get(query));
        final var replacement = timedActor(state.uuid(), UUID.randomUUID(), Set.of(), 0);
        assertFalse(BedrockActorQueries.actorState(actor, replacement).containsKey(query));
    }

    @Test
    void advancesTheHeartbeatPhaseOverTheSyncedIntervalAndRestartsAfterIt() {
        final var warden = mock(Entity.class);
        final var level = mock(Level.class);
        when(warden.level()).thenReturn(level);
        when(level.getGameTime()).thenReturn(100L, 120L, 140L, 141L, 150L);
        final var active = timedActor(UUID.randomUUID(), UUID.randomUUID(), Set.of(), 40);
        final var idle = timedActor(active.uuid(), active.lifetime(), Set.of(), 0);
        assertEquals(0F, BedrockActorQueries.actorState(warden, active).get("heartbeat_phase"));
        assertEquals(.5F, BedrockActorQueries.actorState(warden, active).get("heartbeat_phase"));
        assertEquals(1F, BedrockActorQueries.actorState(warden, active).get("heartbeat_phase"));
        assertEquals(0F, BedrockActorQueries.actorState(warden, active).get("heartbeat_phase"));
        assertEquals(0F, BedrockActorQueries.actorState(warden, idle).get("heartbeat_phase"));
    }

    @Test
    void terrainParticlesUseTheSelectedSpriteBoundsAndOpaqueBlockTint() throws Exception {
        final var sprite = mock(TextureAtlasSprite.class);
        when(sprite.getU0()).thenReturn(.25F);
        when(sprite.getV0()).thenReturn(.5F);
        when(sprite.getU1()).thenReturn(.375F);
        when(sprite.getV1()).thenReturn(.5625F);
        final var surface = BedrockParticleSurface.from(sprite, 0x00FF00);
        final var environment = new BedrockMolang();
        surface.bind(environment);
        final var expression = BedrockMolang.Program.parse(JsonParser.parseString(
                "\"v.emitter_texture_coordinate.u + v.emitter_texture_size.v + v.color.g + v.color.a\""), 0);
        assertEquals(2.3125F, environment.evaluate(expression, 0));
    }

    @Test
    void exposesSurfaceParticleTextureMembersToPackExpressions() throws Exception {
        final var environment = new BedrockMolang();
        environment.resetQueries(Map.of("surface_particle_texture_size", new MolangUv(2F, 3F)));
        final var expression = BedrockMolang.Program.parse(JsonParser.parseString(
                "\"v.size = q.surface_particle_texture_size; return v.size.u * 10 + v.size.v;\""), 0);
        assertEquals(23F, environment.evaluate(expression, 0));
        assertTrue(environment.hasCompleteQueries());
    }

}

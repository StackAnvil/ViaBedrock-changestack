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
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.core.Direction;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BedrockActorQuerySnapshotTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!Items.DIAMOND_HELMET.builtInRegistryHolder().areComponentsBound()) {
            Items.DIAMOND_HELMET.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
    }

    @Test
    void ownersWithoutBedrockSkinGeometryHaveNoArmorLocatorOffsets() {
        // Vanilla armor attachables animate with get_root_locator_offset('armor_offset.*', axis). InPVP players
        // without a Bedrock skin geometry lost every armor attachable because the query was missing.
        final var state = new AvatarRenderState();
        final var query = (BedrockActorAnimation.Query) BedrockPlayerSkins.geometryQueries(state).get("get_root_locator_offset");
        assertNotNull(query);
        assertEquals(0F, ((Number) query.evaluate(List.of("armor_offset.chestplate", 1F))).floatValue());
    }

    @Test
    void retainsFrameValuesAndActorIdentityWithoutKeepingTheAvatarAlive() throws Exception {
        final var avatar = mock(Avatar.class);
        final UUID uuid = UUID.randomUUID();
        when(avatar.getUUID()).thenReturn(uuid);
        when(avatar.getMainArm()).thenReturn(HumanoidArm.RIGHT);
        when(avatar.getMainHandItem()).thenReturn(ItemStack.EMPTY);
        when(avatar.getOffhandItem()).thenReturn(ItemStack.EMPTY);
        when(avatar.getUseItem()).thenReturn(ItemStack.EMPTY);
        when(avatar.getItemBySlot(any(EquipmentSlot.class))).thenReturn(ItemStack.EMPTY);
        when(avatar.getItemBySlot(EquipmentSlot.HEAD)).thenReturn(new ItemStack(Items.DIAMOND_HELMET));
        when(avatar.isInWater()).thenReturn(true);
        when(avatar.getDeltaMovement()).thenReturn(new Vec3(.3, -.4, 0));
        when(avatar.getX()).thenReturn(11.25);
        when(avatar.getY()).thenReturn(-2.5);
        when(avatar.getZ()).thenReturn(7.75);
        avatar.xo = 10;
        avatar.yo = -3;
        avatar.zo = 8;
        final var state = new AvatarRenderState();
        state.rightHandItemStack = ItemStack.EMPTY;
        state.leftHandItemStack = ItemStack.EMPTY;
        state.ageInTicks = 40;
        state.bedOrientation = Direction.SOUTH;
        final var queries = BedrockPlayerSkins.actorQueries(avatar, state, .25F);
        when(avatar.isInWater()).thenReturn(false);
        when(avatar.getItemBySlot(EquipmentSlot.HEAD)).thenReturn(ItemStack.EMPTY);
        when(avatar.getDeltaMovement()).thenReturn(Vec3.ZERO);
        when(avatar.getX()).thenReturn(300D);
        avatar.xo = 0;
        assertEquals(true, queries.get("is_in_water"));
        // Native ground_speed reads the per-tick position change, (1.25, .5, -.25) here.
        assertEquals(BedrockActorQueries.groundSpeed(new Vec3(1.25, .5, -.25)), queries.get("ground_speed"));
        assertEquals(2F, queries.get("life_time"));
        assertEquals(.25F, queries.get("frame_alpha"));
        // Target 1.26.60.5 sleep_rotation maps a south-facing bed to 90 degrees.
        assertEquals(90F, queries.get("sleep_rotation"));
        assertEquals(false, ((BedrockActorAnimation.Query) queries.get("is_item_equipped")).evaluate(List.of()));
        assertEquals(true, queries.get("has_head_gear"));
        assertEquals(false, ((BedrockActorAnimation.Query) queries.get("is_riding_any_entity_of_type"))
                .evaluate(List.of("minecraft:horse")));
        final var delta = (BedrockActorAnimation.Query) queries.get("position_delta");
        assertEquals(0D, delta.evaluate(List.of()));
        assertEquals(1.25, delta.evaluate(List.of(0)));
        assertEquals(.5, delta.evaluate(List.of(1)));
        assertEquals(-.25, delta.evaluate(List.of(2)));
        assertEquals(0D, delta.evaluate(List.of(3)));
        assertEquals(BedrockActorState.spellColor(uuid, null),
                ((BedrockActorAnimation.Query) queries.get("spellcolor")).evaluate(List.of()));
        assertNoAvatarReference(queries, Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    @Test
    void wrapsAndBoundsWorldPlayerHeadTargetsBeforeAnimationEvaluation() {
        final var avatar = mock(Avatar.class);
        when(avatar.getUUID()).thenReturn(UUID.randomUUID());
        when(avatar.getMainArm()).thenReturn(HumanoidArm.RIGHT);
        when(avatar.getMainHandItem()).thenReturn(ItemStack.EMPTY);
        when(avatar.getUseItem()).thenReturn(ItemStack.EMPTY);
        when(avatar.getItemBySlot(any(EquipmentSlot.class))).thenReturn(ItemStack.EMPTY);
        when(avatar.getDeltaMovement()).thenReturn(Vec3.ZERO);
        final var state = new AvatarRenderState();
        state.rightHandItemStack = ItemStack.EMPTY;
        state.leftHandItemStack = ItemStack.EMPTY;
        // Current native target_y_rotation, including the head/body angles from the reset fixture.
        final float[][] controls = {{-119.5F, -85F}, {-89.5F, -85F}, {-85F, -85F}, {-84.75F, -84.75F},
            {-0F, 0F}, {.000001F, 0F}, {-.000001F, 0F}, {0F, 0F}, {84.75F, 84.75F}, {85F, 85F}, {119.5F, 85F}, {Float.NaN, -85F}, {Float.POSITIVE_INFINITY, -85F}};
        for (final float[] control : controls) {
            state.yRot = control[0];
            final var queries = BedrockPlayerSkins.actorQueries(avatar, state, .5F);
            assertEquals(control[1], queries.get("target_y_rotation"));
        }
    }

    @Test
    void samplesNativePitchAcrossTheWrapBeforePublishingAnimationQueries() {
        final var avatar = mock(Avatar.class);
        final UUID uuid = UUID.randomUUID();
        when(avatar.getUUID()).thenReturn(uuid);
        when(avatar.getMainArm()).thenReturn(HumanoidArm.RIGHT);
        when(avatar.getMainHandItem()).thenReturn(ItemStack.EMPTY);
        when(avatar.getUseItem()).thenReturn(ItemStack.EMPTY);
        when(avatar.getItemBySlot(any(EquipmentSlot.class))).thenReturn(ItemStack.EMPTY);
        when(avatar.getDeltaMovement()).thenReturn(Vec3.ZERO);
        final var state = new AvatarRenderState();
        state.rightHandItemStack = ItemStack.EMPTY;
        state.leftHandItemStack = ItemStack.EMPTY;
        // Original 1.26.60.5 target_x_rotation and head_x_rotation callbacks, including alpha one.
        final float[][] controls = {{179F, -179F, .5F, 180F}, {-179F, 179F, .5F, -180F},
            {179F, -179F, 1F, 181F}, {-179F, 179F, .25F, -179.5F}, {11.25F, -22.75F, .5F, -5.75F}};
        for (final float[] control : controls) {
            avatar.xRotO = control[0];
            when(avatar.getXRot()).thenReturn(control[1]);
            state.xRot = 0F;
            try (var actors = mockStatic(BedrockActorState.class)) {
                actors.when(() -> BedrockActorState.state(uuid)).thenReturn(mock(NativeActorMessage.Snapshot.class));
                BedrockPlayerSkins.extractPitch(avatar, state, control[2]);
            }
            assertEquals(control[3], BedrockPlayerSkins.actorQueries(avatar, state, control[2]).get("target_x_rotation"));
        }
        state.xRot = 44F;
        try (var _ = mockStatic(BedrockActorState.class)) {
            BedrockPlayerSkins.extractPitch(avatar, state, .5F);
        }
        assertEquals(44F, state.xRot, "Ordinary Java avatars retain the host sample");

        final var interpolation = mock(InterpolationHandler.class, withSettings().extraInterfaces(BedrockPlayerPitch.class));
        when(avatar.getInterpolation()).thenReturn(interpolation);
        when(((BedrockPlayerPitch) interpolation).previousPitch()).thenReturn(179.66669F);
        avatar.xRotO = -180.33331F;
        when(avatar.getXRot()).thenReturn(-179.66666F);
        try (var actors = mockStatic(BedrockActorState.class)) {
            actors.when(() -> BedrockActorState.state(uuid)).thenReturn(mock(NativeActorMessage.Snapshot.class));
            BedrockPlayerSkins.extractPitch(avatar, state, .5F);
        }
        assertEquals(180.00002F, BedrockPlayerSkins.actorQueries(avatar, state, .5F).get("target_x_rotation"),
                "Java's adjusted previous angle must not replace native interpolation history");
    }

    /** Inspect captured values directly; collection through System.gc() would make this lifecycle test flaky. */
    private static void assertNoAvatarReference(final Object value, final Set<Object> visited) throws Exception {
        if (value == null || !visited.add(value)) {
            return;
        }
        assertFalse(value instanceof Avatar, "Cached queries must not retain their weak avatar key");
        if (value instanceof Map<?, ?> map) {
            for (final Object element : map.values()) {
                assertNoAvatarReference(element, visited);
            }
        } else if (value instanceof Iterable<?> values) {
            for (final Object element : values) {
                assertNoAvatarReference(element, visited);
            }
        } else if (value.getClass().isSynthetic()) {
            for (final var field : value.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) {
                    continue;
                }
                field.setAccessible(true);
                assertNoAvatarReference(field.get(value), visited);
            }
        }
    }

}

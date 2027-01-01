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

import net.raphimc.viabedrock.api.model.NativeActorBoundsMessage;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.WalkAnimationState;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.decoration.ArmorStand;
import com.google.gson.JsonParser;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockCatAnimation;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockCatAnimation;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BedrockWorldActorQueryTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void capturesCatVariablesFromNativeFlagsAndSleepingPlayersWithinNativeBounds() {
        final var cat = mock(Cat.class,
                withSettings().extraInterfaces(IBedrockCatAnimation.class));
        final var level = mock(Level.class);
        final var player = mock(Player.class);
        final var bounds = new AABB(-2, 5, 7, -1, 6, 8);
        final var animation = new BedrockCatAnimation();
        when(((IBedrockCatAnimation) cat).viaFabricPlusBedrock$catAnimation()).thenReturn(animation);
        when(cat.level()).thenReturn(level);
        when(cat.getBoundingBox()).thenThrow(new AssertionError("Picking dimensions must not supply cat variables"));
        when(cat.getX()).thenReturn(-1.5D);
        when(cat.getY()).thenReturn(5D);
        when(cat.getZ()).thenReturn(7.5D);
        when(level.getEntitiesOfClass(Player.class, bounds.inflate(2))).thenReturn(List.of(player));
        when(player.isSleeping()).thenReturn(true);
        final var state = new NativeActorMessage.Snapshot(UUID.randomUUID(), UUID.randomUUID(), false, 1,
                "minecraft:cat", "", 1F, Set.of(ActorFlags.RESTING), 0, 0, null, Map.of());
        when(cat.getUUID()).thenReturn(state.uuid());
        animation.tick(state);
        try (var actors = mockStatic(BedrockActorState.class)) {
            actors.when(() -> BedrockActorState.bounds(state.uuid())).thenReturn(new NativeActorBoundsMessage(
                    state.uuid(), state.lifetime(), false, 1F, 1F));
            final var variables = WorldActorQueries.actorVariables(cat, state, .5F);
            assertEquals(4F, variables.get("state"));
            assertEquals(.075F, variables.get("liedownamount"));
            assertEquals(1F, variables.get("lieonplayer"));
            when(player.isSleeping()).thenReturn(false);
            assertEquals(0F, WorldActorQueries.actorVariables(cat, state, .5F).get("lieonplayer"));
            assertTrue(WorldActorQueries.actorVariables(cat, null, .5F).isEmpty());
            assertEquals(1F, variables.get("lieonplayer"));
            actors.when(() -> BedrockActorState.bounds(state.uuid())).thenReturn(null);
            assertThrows(IllegalArgumentException.class, () -> WorldActorQueries.actorVariables(cat, state, .5F));
        }
    }

    @Test
    void mapsEquineBodyArmorToTheNativeArmorTextureSlot() {
        final var horse = mock(Horse.class);
        final var body = mock(ItemStack.class);
        when(horse.getItemBySlot(EquipmentSlot.BODY)).thenReturn(body);
        when(body.isEmpty()).thenReturn(false);
        when(body.is(Items.COPPER_HORSE_ARMOR)).thenReturn(true);
        assertEquals(Map.of("armor_texture_slot", 5F), WorldActorQueries.actorVariables(horse, null, 0));
    }

    @Test
    void capturesMotionAndFluidQueriesWithoutRetainingMutableEntityInputs() {
        final var entity = mock(Entity.class);
        when(entity.getDeltaMovement()).thenReturn(new Vec3(2, -0D, -3));
        when(entity.getY()).thenReturn(-0D);
        when(entity.isInLava()).thenReturn(true);
        final var actor = actor(EnumSet.of(ActorFlags.SITTING, ActorFlags.HAS_DASH_COOLDOWN, ActorFlags.SADDLED));
        final var input = new BedrockActorFrame(0, 0, 0, 0, 0).input(actor);
        final var queries = WorldActorQueries.actorQueries(entity, actor, 0, 0, input.queries());
        when(entity.getDeltaMovement()).thenReturn(new Vec3(0, 1, 0));
        when(entity.getY()).thenReturn(1D);
        when(entity.isInLava()).thenReturn(false);
        assertEquals(0x80000000, Float.floatToRawIntBits((Float) queries.get("vertical_speed")));
        assertEquals(true, queries.get("is_in_lava"));
        assertEquals(true, queries.get("is_sitting"));
        assertEquals(true, queries.get("has_dash_cooldown"));
        assertEquals(true, queries.get("is_saddled"));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_ACTOR_QUERIES", matches = ".+")
    void matchesNativeMotionAndStatusQueriesForLiveActorContexts() throws Exception {
        final var fixture = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_NATIVE_ACTOR_QUERIES"))))
                .getAsJsonObject();
        final var entity = mock(Entity.class);
        for (final var value : fixture.getAsJsonArray("cases")) {
            final var row = value.getAsJsonObject();
            if (!row.get("bound").getAsBoolean() || row.get("generation").getAsString().equals("stale")) {
                continue;
            }
            final var flags = EnumSet.noneOf(ActorFlags.class);
            if (row.get("sitting").getAsBoolean()) {
                flags.add(ActorFlags.SITTING);
            }
            if (row.get("dashCooldown").getAsBoolean()) {
                flags.add(ActorFlags.HAS_DASH_COOLDOWN);
            }
            if (row.get("saddled").getAsBoolean()) {
                flags.add(ActorFlags.SADDLED);
            }
            final var actor = actor(flags);
            final var motion = row.getAsJsonArray("motion");
            when(entity.getDeltaMovement()).thenReturn(new Vec3(motion.get(0).getAsFloat(), motion.get(1).getAsFloat(), motion.get(2).getAsFloat()));
            when(entity.isInLava()).thenReturn(row.get("inLava").getAsBoolean());
            final var input = new BedrockActorFrame(0, 0, 0, 0, 0).input(actor);
            final var queries = WorldActorQueries.actorQueries(entity, actor, 0, 0, input.queries());
            for (final var expected : row.getAsJsonObject("queries").entrySet()) {
                final Object result = queries.get(expected.getKey());
                final float actual = result instanceof Boolean state ? state ? 1F : 0F : ((Number) result).floatValue();
                assertEquals(Float.floatToRawIntBits(expected.getValue().getAsFloat()), Float.floatToRawIntBits(actual));
            }
        }
    }

    @Test
    void feedsNativeCreeperSwellFromTheInterpolatedJavaSwell() throws Exception {
        final var creeper = mock(Creeper.class);
        final var walk = LivingEntity.class.getDeclaredField("walkAnimation");
        walk.setAccessible(true);
        walk.set(creeper, new WalkAnimationState());
        when(creeper.getDeltaMovement()).thenReturn(Vec3.ZERO);
        when(creeper.getItemBySlot(any())).thenReturn(ItemStack.EMPTY);
        when(creeper.getSwelling(.25F)).thenReturn(.5F);
        final var queries = WorldActorQueries.actorQueries(creeper, actor(Set.of(ActorFlags.IGNITED)), .25F, 0, Map.of());
        assertEquals(.5F, queries.get("swell_amount"));
        assertFalse(WorldActorQueries.actorQueries(mock(Entity.class, RETURNS_DEEP_STUBS), actor(Set.of()), .25F, 0, Map.of())
                .containsKey("swell_amount"));
    }

    @Test
    void interpolatesPandaSitAndLieAmountsBetweenClampedNativeFloats() {
        assertEquals(.75F, WorldActorQueries.pandaAmount(Map.of(ActorDataIds.SITTING_AMOUNT_PREVIOUS, .5F,
                ActorDataIds.SITTING_AMOUNT, 3F), ActorDataIds.SITTING_AMOUNT, ActorDataIds.SITTING_AMOUNT_PREVIOUS, .5F));
        assertEquals(0F, WorldActorQueries.pandaAmount(Map.of(ActorDataIds.LAYING_AMOUNT, -1F),
                ActorDataIds.LAYING_AMOUNT, ActorDataIds.LAYING_AMOUNT_PREVIOUS, 1F));
        assertEquals(0F, WorldActorQueries.pandaAmount(null, ActorDataIds.SITTING_AMOUNT, ActorDataIds.SITTING_AMOUNT_PREVIOUS, 1F));
    }

    @Test
    void swellsTheWitherOnlyDuringItsDeathAnimation() {
        assertEquals(0F, WorldActorQueries.witherSwell(0, .5F));
        assertEquals(.5F / 28F, WorldActorQueries.witherSwell(1, .5F));
        assertEquals(1F, WorldActorQueries.witherSwell(28, 1F));
    }

    private static NativeActorMessage.Snapshot actor(final Set<ActorFlags> flags) {
        return new NativeActorMessage.Snapshot(UUID.randomUUID(), UUID.randomUUID(), false, 1,
                "minecraft:camel", "", 1, flags, 0, 0, null, Map.of());
    }

    @Test
    void capturesFrameDeltasWithoutRetainingTheWeakEntityKey() throws Exception {
        final var entity = mock(Entity.class);
        when(entity.getX()).thenReturn(11.25);
        when(entity.getY()).thenReturn(-2.5);
        when(entity.getZ()).thenReturn(7.75);
        entity.xo = 10;
        entity.yo = -3;
        entity.zo = 8;
        final var delta = WorldActorQueries.positionDeltaQuery(entity);
        when(entity.getX()).thenReturn(500D);
        entity.xo = 0;
        assertEquals(1.25, delta.evaluate(List.of(0)));
        assertEquals(.5, delta.evaluate(List.of(1)));
        assertEquals(-.25, delta.evaluate(List.of(2)));
        assertEquals(0D, ((Number) delta.evaluate(List.of(3))).doubleValue());
        for (final var field : delta.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) {
                continue;
            }
            field.setAccessible(true);
            assertFalse(field.get(delta) instanceof Entity);
        }
    }

    @Test
    void bindsArmorStandPoseAndHurtTimeFromNativeMetadata() {
        final var stand = mock(ArmorStand.class);
        final var posed = new NativeActorMessage.Snapshot(UUID.randomUUID(), UUID.randomUUID(), false, 1,
                "minecraft:armor_stand", "", 1, Set.of(), 0, 0, null, Map.of(), null, null,
                Map.of(ActorDataIds.POSE_INDEX, 6, ActorDataIds.HURT, 7), null);
        final var variables = WorldActorQueries.actorVariables(stand, posed, 0);
        assertEquals(6F, variables.get("armor_stand.pose_index"));
        assertEquals(7F, variables.get("armor_stand.hurt_time"));
        // The vanilla client entity initializes both variables to zero before the server sends actor data.
        assertEquals(Map.of("armor_stand.pose_index", 0F, "armor_stand.hurt_time", 0F),
                WorldActorQueries.actorVariables(stand, null, 0));
    }

    @Test
    void suppliesFrameAlphaAndHurtQueriesFromThePartialTickAndNativeMetadata() {
        final var entity = mock(Entity.class);
        when(entity.getDeltaMovement()).thenReturn(Vec3.ZERO);
        final var hurt = new NativeActorMessage.Snapshot(UUID.randomUUID(), UUID.randomUUID(), false, 1,
                "minecraft:minecart", "", 1, Set.of(), 0, 0, null, Map.of(), null, null,
                Map.of(ActorDataIds.HURT, 9, ActorDataIds.HURT_DIR, -1), null);
        final var queries = WorldActorQueries.actorQueries(entity, hurt, .375F, 0, Map.of());
        assertEquals(.375F, queries.get("frame_alpha"));
        assertEquals(9F, queries.get("hurt_time"));
        assertEquals(-1F, queries.get("hurt_direction"));
        // Snapshots from older revisions carry no integer metadata, and native reads absent data as zero.
        final var unhurt = WorldActorQueries.actorQueries(entity, actor(Set.of()), 0, 0, Map.of());
        assertEquals(0F, unhurt.get("hurt_time"));
        assertEquals(0F, unhurt.get("hurt_direction"));
    }

    @Test
    void bindsShulkerVariablesToInterpolatedPeekAndAttachmentMetadata() {
        final var shulker = mock(Shulker.class);
        when(shulker.getClientPeekAmount(.25F)).thenReturn(.375F);
        for (final var face : Direction.values()) {
            when(shulker.getAttachFace()).thenReturn(face);
            final var variables = WorldActorQueries.actorVariables(shulker, null, .25F);
            assertEquals(.375F, variables.get("shulker.peekamount"));
            assertEquals((float) face.get3DDataValue(), variables.get("shulker.facingdirection"));
        }
        assertTrue(WorldActorQueries.actorVariables(mock(Entity.class), null, 0).isEmpty());
    }

}

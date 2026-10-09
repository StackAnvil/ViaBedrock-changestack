/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_3;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class NativeActorEntityTest {

    @Test
    void retainsPhysicalDimensionsSeparatelyFromScaleAndSparseActorInputs() {
        final Entity actor = new Entity(null, 1, 2, "minecraft:npc", 3, UUID.randomUUID(), EntityTypes26_3.INTERACTION);
        assertNull(actor.nativeActorBounds().width());
        assertNull(actor.nativeActorBounds().height());
        actor.entityData().put(ActorDataIds.RESERVED_053, new EntityData(53, EntityDataTypesBedrock.FLOAT, .6F));
        actor.entityData().put(ActorDataIds.RESERVED_054, new EntityData(54, EntityDataTypesBedrock.FLOAT, 2.1F));
        final var before = actor.nativeActorBounds();
        actor.entityData().put(ActorDataIds.RESERVED_054, new EntityData(54, EntityDataTypesBedrock.FLOAT, 3F));
        actor.entityData().put(ActorDataIds.RESERVED_038, new EntityData(38, EntityDataTypesBedrock.FLOAT, 2F));
        final var after = actor.nativeActorBounds();
        assertEquals(.6F, after.width());
        assertEquals(2.1F, before.height());
        assertEquals(3F, after.height());
        assertEquals(actor.nativeActorSnapshot().lifetime(), after.lifetime());
        assertEquals(6F, NativeActorBoundsMessage.scaledDimension(after.height(), actor.nativeActorSnapshot().scale()));
        actor.entityData().put(ActorDataIds.RESERVED_053, new EntityData(53, EntityDataTypesBedrock.INT, 1));
        assertNull(actor.nativeActorBounds().width());
        assertNotEquals(before.lifetime(), new Entity(null, 1, 2, "minecraft:npc", 3, actor.javaUuid(), EntityTypes26_3.INTERACTION).nativeActorBounds().lifetime());
    }

    @Test
    void snapshotsSparseRetainedInputsAndKeepsTheActorLifetimeStable() {
        final UUID uuid = UUID.randomUUID();
        final Entity actor = new Entity(null, 1, 2, "minecraft:pig", 3, uuid, EntityTypes26_3.PIG);
        actor.retainEntityProperties(Map.of("fixture:mode", "a", "fixture:enabled", true));
        actor.entityData().put(ActorDataIds.RESERVED_0, new EntityData(ActorDataIds.RESERVED_0.getValue(), EntityDataTypesBedrock.LONG,
                Long.MIN_VALUE | (1L << ActorFlags.CHARGING.getValue())));
        actor.entityData().put(ActorDataIds.VARIANT, new EntityData(ActorDataIds.VARIANT.getValue(), EntityDataTypesBedrock.INT, 17));
        actor.entityData().put(ActorDataIds.DATA_SPELL_CASTING_COLOR,
                new EntityData(ActorDataIds.DATA_SPELL_CASTING_COLOR.getValue(), EntityDataTypesBedrock.INT, 0x89123456));
        actor.entityData().put(ActorDataIds.NAME,
                new EntityData(ActorDataIds.NAME.getValue(), EntityDataTypesBedrock.STRING, "§aDinnerbone"));
        final var before = actor.nativeActorSnapshot();
        actor.retainEntityProperties(Map.of("fixture:mode", "b"));
        final var after = actor.nativeActorSnapshot();
        assertEquals(before.lifetime(), after.lifetime());
        assertEquals("a", before.properties().get("fixture:mode"));
        assertEquals("b", after.properties().get("fixture:mode"));
        assertEquals(true, after.properties().get("fixture:enabled"));
        assertEquals(17, after.variant());
        assertEquals(0x89123456, after.spellColor());
        assertTrue(after.flags().contains(ActorFlags.CHARGING));
        final Entity replacement = new Entity(null, 1, 2, "minecraft:pig", 3, uuid, EntityTypes26_3.PIG);
        assertNotEquals(before.lifetime(), replacement.nativeActorSnapshot().lifetime());
        actor.entityData().put(ActorDataIds.DATA_SPELL_CASTING_COLOR,
                new EntityData(ActorDataIds.DATA_SPELL_CASTING_COLOR.getValue(), EntityDataTypesBedrock.FLOAT, 42F));
        assertNull(actor.nativeActorSnapshot().spellColor());
        assertEquals(1F, after.scale());
        assertEquals("§aDinnerbone", after.name());
        actor.entityData().put(ActorDataIds.NAME,
                new EntityData(ActorDataIds.NAME.getValue(), EntityDataTypesBedrock.STRING, ""));
        assertEquals("", actor.nativeActorSnapshot().name());
        actor.entityData().put(ActorDataIds.NAME,
                new EntityData(ActorDataIds.NAME.getValue(), EntityDataTypesBedrock.INT, 17));
        assertEquals("", actor.nativeActorSnapshot().name());
    }

}

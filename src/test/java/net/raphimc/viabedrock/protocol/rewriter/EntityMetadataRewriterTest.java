/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.nbt.tag.ByteArrayTag;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.viaversion.api.minecraft.data.StructuredData;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.minecraft.item.data.Fireworks;
import com.viaversion.viaversion.libs.fastutil.ints.Int2IntOpenHashMap;
import com.viaversion.viaversion.libs.fastutil.ints.Int2ObjectOpenHashMap;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.model.entity.properties.EntityProperty;
import net.raphimc.viabedrock.api.model.entity.properties.EntityPropertyList;
import net.raphimc.viabedrock.protocol.model.EntityProperties;
import net.raphimc.viabedrock.protocol.storage.EntityPropertyTracker;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.model.FireworkData;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class EntityMetadataRewriterTest {

    @Test
    void thrownEggChangesItsDisplayedItemWithTheClimatePropertyAndCanReturnToTemperate() throws Exception {
        final var tracker = new EntityPropertyTracker(null);
        tracker.addEntity("minecraft:egg", new EntityPropertyList(List.of(
                new EntityProperty.EnumProperty("minecraft:climate_variant", List.of("temperate", "warm", "cold")))));
        final var user = mock(UserConnection.class);
        final var items = mock(ItemRewriter.class);
        when(user.get(EntityPropertyTracker.class)).thenReturn(tracker);
        when(user.get(ItemRewriter.class)).thenReturn(items);
        final var itemIds = Map.of("minecraft:egg", 23, "minecraft:brown_egg", 35, "minecraft:blue_egg", 14);
        when(items.javaItemStack(any(CompoundTag.class))).thenAnswer(call -> {
            final CompoundTag stack = call.getArgument(0);
            return new StructuredItem(itemIds.get(stack.getString("Name")), stack.getByte("Count"), new StructuredDataContainer());
        });
        try (var mappings = new MappingOverrides()) {
            mappings.set("javaEntityDataFields", Map.of(EntityTypes26_4.EGG, List.of(EntityDataFields.ITEM_STACK)));
            final Entity egg = new Entity(user, 1, 1, "minecraft:egg", 1, null, EntityTypes26_4.EGG);
            final List<EntityData> translated = new ArrayList<>();
            for (final int climate : new int[]{1, 2, 0}) {
                final var properties = new Int2IntOpenHashMap();
                properties.put(0, climate);
                egg.translateEntityProperties(new EntityProperties(properties, new Int2ObjectOpenHashMap<>()), translated);
            }
            assertEquals(List.of(35, 14, 23), translated.stream().map(data -> data.<Item>value().identifier()).toList());
        }
    }

    @Test
    void convertsRocketUserDataThroughTheSharedItemPathWithoutMutatingMetadata() {
        final CompoundTag explosion = new CompoundTag();
        explosion.putByte("FireworkType", (byte) 3);
        explosion.put("FireworkColor", new ByteArrayTag(new byte[]{1}));
        explosion.put("FireworkFade", new ByteArrayTag(new byte[]{4}));
        explosion.putByte("FireworkTrail", (byte) 1);
        final ListTag<CompoundTag> explosions = new ListTag<>(CompoundTag.class);
        explosions.add(explosion);
        final CompoundTag fireworks = new CompoundTag();
        fireworks.putByte("Flight", (byte) 3);
        fireworks.put("Explosions", explosions);
        final CompoundTag metadata = new CompoundTag();
        metadata.put("Fireworks", fireworks);
        final CompoundTag before = metadata.copy();
        final Item result = EntityMetadataRewriter.fireworkDisplayItem(
                new EntityData(16, EntityDataTypesBedrock.TAG, metadata), stack -> {
                    assertEquals("minecraft:firework_rocket", stack.getString("Name"));
                    assertEquals(1, stack.getByte("Count"));
                    assertEquals(metadata, stack.getCompoundTag("tag"));
                    final Item item = convertedRocket(stack);
                    stack.getCompoundTag("tag").clear();
                    return item;
                });
        final Fireworks component = result.dataContainer().getData(StructuredDataKey.FIREWORKS).value();
        assertEquals(3, component.flightDuration());
        assertEquals(1, component.explosions().length);
        assertEquals(3, component.explosions()[0].shape());
        assertArrayEquals(new int[]{11546150}, component.explosions()[0].colors());
        assertArrayEquals(new int[]{3949738}, component.explosions()[0].fadeColors());
        assertTrue(component.explosions()[0].hasTrail());
        assertEquals(before, metadata);
    }

    @Test
    void emptyRocketMetadataClearsFlightAndExplosions() {
        final Item result = EntityMetadataRewriter.fireworkDisplayItem(
                new EntityData(16, EntityDataTypesBedrock.TAG, new CompoundTag()), EntityMetadataRewriterTest::convertedRocket);
        final Fireworks component = result.dataContainer().getData(StructuredDataKey.FIREWORKS).value();
        assertEquals(0, component.flightDuration());
        assertEquals(0, component.explosions().length);
    }

    @Test
    void numericMinecartDisplayDataDoesNotReachRocketItemConversion() {
        assertNull(EntityMetadataRewriter.fireworkDisplayItem(new EntityData(16, EntityDataTypesBedrock.INT, 42), stack -> {
            fail("The overloaded field must retain its native type");
            return null;
        }));
    }

    private static Item convertedRocket(final CompoundTag stack) {
        final Fireworks fireworks = FireworkData.fireworks(stack.getCompoundTag("tag").getCompoundTag("Fireworks"));
        return new StructuredItem(1, 1, new StructuredDataContainer(new StructuredData<?>[]{
            StructuredData.of(StructuredDataKey.FIREWORKS, fireworks, 1)
        }));
    }

    @Test
    void omitsBedrockItemProjectileAndExperienceOrbLabelsFromJavaCustomNames() {
        for (final EntityTypes26_4 type : new EntityTypes26_4[] {
            EntityTypes26_4.ITEM, EntityTypes26_4.EGG, EntityTypes26_4.ARROW,
            EntityTypes26_4.FIREBALL, EntityTypes26_4.SMALL_FIREBALL,
            EntityTypes26_4.EYE_OF_ENDER, EntityTypes26_4.EXPERIENCE_ORB
        }) {
            final Entity entity = new Entity(null, 1, 1, type.identifier(), 1, null, type);
            assertFalse(EntityMetadataRewriter.shouldTranslateName(entity), type.name());
        }

        for (final EntityTypes26_4 type : new EntityTypes26_4[] {EntityTypes26_4.PLAYER, EntityTypes26_4.SHEEP, EntityTypes26_4.CUSHION}) {
            final Entity entity = new Entity(null, 1, 1, type.identifier(), 1, null, type);
            assertTrue(EntityMetadataRewriter.shouldTranslateName(entity), type.name());
        }
    }

    @Test
    void reversesBedrockCushionVariantsForJavaDyeColors() {
        for (int bedrockVariant = 0; bedrockVariant < 16; bedrockVariant++) {
            assertEquals(15 - bedrockVariant, EntityMetadataRewriter.cushionColor(bedrockVariant));
        }
        assertEquals(-1, EntityMetadataRewriter.cushionColor(-1));
        assertEquals(-1, EntityMetadataRewriter.cushionColor(16));
    }

    @ParameterizedTest
    @CsvSource({"FROSTBITE,DROWNED_CONVERSION,true", "ZOMBIE_VILLAGER,CONVERTING,true",
                "SKELETON,STRAY_CONVERSION,false", "PIGLIN_BRUTE,IMMUNE_TO_ZOMBIFICATION,false", "HOGLIN,IMMUNE_TO_ZOMBIFICATION,false"})
    void startsAndStopsTheMatchingMobConversionWithoutLosingAge(final EntityTypes26_4 type, final String field, final boolean transforming) throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final List<String> fields = List.of(EntityDataFields.SHARED_FLAGS, EntityDataFields.LIVING_ENTITY_FLAGS,
                EntityDataFields.SILENT, EntityDataFields.NO_GRAVITY, EntityDataFields.MOB_FLAGS, EntityDataFields.BABY,
                EntityDataFields.DROWNED_CONVERSION, EntityDataFields.FROSTBITE_CONVERSION, EntityDataFields.CONVERTING,
                EntityDataFields.STRAY_CONVERSION, EntityDataFields.IMMUNE_TO_ZOMBIFICATION);
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> null);
        try (var mappings = new MappingOverrides()) {
            mappings.set("javaEntityDataFields", Map.of(type, fields));
            final Entity mob = new Entity(user, 1, 1, type.identifier(), 1, null, type);
            for (final boolean shaking : new boolean[]{false, true, false}) {
                long flags = transforming ? 1L << ActorFlags.BABY.getValue() : 0L;
                if (shaking) {
                    flags |= 1L << ActorFlags.SHAKING.getValue();
                    if (transforming) {
                        flags |= 1L << ActorFlags.IS_TRANSFORMING.getValue();
                    }
                }
                final var mask = new EntityData(0, EntityDataTypesBedrock.LONG, flags);
                mob.entityData().put(ActorDataIds.RESERVED_0, mask);
                final List<EntityData> translated = new ArrayList<>();
                EntityMetadataRewriter.rewrite(user, mob, ActorDataIds.RESERVED_0, mask, translated);
                if (transforming) {
                    assertTrue(translated.stream().anyMatch(data -> data.id() == fields.indexOf(EntityDataFields.BABY) && (boolean) data.value()));
                }
                final boolean expected = field.equals(EntityDataFields.IMMUNE_TO_ZOMBIFICATION) ? !shaking : shaking;
                assertTrue(translated.stream().anyMatch(data -> data.id() == fields.indexOf(field) && (boolean) data.value() == expected));
            }
        }
    }

    @ParameterizedTest
    @CsvSource({"PILLAGER", "PIGLIN"})
    void drawsTheCrossbowOnlyWhileTheSignedChargeIsPositiveAndTheBoltIsNotLoaded(final EntityTypes26_4 type) throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final List<String> fields = List.of(EntityDataFields.SHARED_FLAGS, EntityDataFields.LIVING_ENTITY_FLAGS,
                EntityDataFields.SILENT, EntityDataFields.NO_GRAVITY, EntityDataFields.MOB_FLAGS, EntityDataFields.BABY,
                EntityDataFields.IS_CELEBRATING, EntityDataFields.IMMUNE_TO_ZOMBIFICATION, EntityDataFields.IS_DANCING,
                EntityDataFields.IS_CHARGING_CROSSBOW);
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> null);
        try (var mappings = new MappingOverrides()) {
            mappings.set("bedrockEntityDataTypes", Map.of());
            mappings.set("javaEntityDataFields", Map.of(type, fields));
            final Entity mob = new Entity(user, 1, 1, type.identifier(), 1, null, type);
            final int charge = fields.indexOf(EntityDataFields.IS_CHARGING_CROSSBOW);
            final long using = 1L << ActorFlags.USINGITEM.getValue();
            final long loaded = 1L << ActorFlags.CHARGED.getValue();

            assertBooleanUpdate(mob, charge, true, new EntityData(0, EntityDataTypesBedrock.LONG, using),
                    new EntityData(22, EntityDataTypesBedrock.BYTE, (byte) 5));
            assertBooleanUpdate(mob, charge, false, new EntityData(22, EntityDataTypesBedrock.BYTE, (byte) 127),
                    new EntityData(0, EntityDataTypesBedrock.LONG, using | loaded));
            assertBooleanUpdate(mob, charge, false, new EntityData(22, EntityDataTypesBedrock.BYTE, (byte) 0));
            assertBooleanUpdate(mob, charge, true, new EntityData(22, EntityDataTypesBedrock.BYTE, (byte) 64),
                    new EntityData(0, EntityDataTypesBedrock.LONG, using));
            if (type == EntityTypes26_4.PIGLIN) {
                assertBooleanUpdate(mob, charge, false, new EntityData(2, EntityDataTypesBedrock.INT, 1));
                assertBooleanUpdate(mob, charge, true, new EntityData(2, EntityDataTypesBedrock.INT, 0));
            }
            assertBooleanUpdate(mob, charge, false, new EntityData(22, EntityDataTypesBedrock.BYTE, (byte) -1));
        }
    }

    @Test
    void witchesStopDrinkingWhenTheyResumeAiming() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final List<String> fields = List.of(EntityDataFields.SHARED_FLAGS, EntityDataFields.LIVING_ENTITY_FLAGS,
                EntityDataFields.SILENT, EntityDataFields.NO_GRAVITY, EntityDataFields.MOB_FLAGS, EntityDataFields.IS_CELEBRATING,
                EntityDataFields.USING_ITEM);
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> null);
        try (var mappings = new MappingOverrides()) {
            mappings.set("bedrockEntityDataTypes", Map.of());
            mappings.set("javaEntityDataFields", Map.of(EntityTypes26_4.WITCH, fields));
            final Entity witch = new Entity(user, 1, 1, "minecraft:witch", 1, null, EntityTypes26_4.WITCH);
            final int drinking = fields.indexOf(EntityDataFields.USING_ITEM);
            assertBooleanUpdate(witch, drinking, true, new EntityData(0, EntityDataTypesBedrock.LONG, 1L << ActorFlags.USINGITEM.getValue()),
                    new EntityData(92, EntityDataTypesBedrock.LONG, 0L));
            assertBooleanUpdate(witch, drinking, false, new EntityData(92, EntityDataTypesBedrock.LONG,
                    1L << (ActorFlags.FACING_TARGET_TO_RANGE_ATTACK.getValue() - Long.SIZE)), new EntityData(0, EntityDataTypesBedrock.LONG, 0L));
        }
    }

    private static void assertBooleanUpdate(final Entity entity, final int index, final boolean expected, final EntityData... update) {
        final List<EntityData> translated = new ArrayList<>();
        entity.updateEntityData(update, translated);
        assertEquals(List.of(expected), translated.stream().filter(data -> data.id() == index).map(data -> (boolean) data.value()).toList());
    }

    @Test
    void combinedAndSparseFlagWordsPublishOnlyTheFinalActiveHand() throws Exception {
        try (var mappings = new MappingOverrides()) {
            mappings.set("javaEntityDataFields", Map.of(EntityTypes26_4.PLAYER, List.of(EntityDataFields.LIVING_ENTITY_FLAGS,
                    EntityDataFields.SHARED_FLAGS, EntityDataFields.SILENT, EntityDataFields.NO_GRAVITY)));
            final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                    new Class<?>[]{UserConnection.class}, (proxy, method, args) -> null);
            final Entity player = new Entity(user, 1, 1, "minecraft:player", 1, null, EntityTypes26_4.PLAYER);
            final var using = new EntityData(0, EntityDataTypesBedrock.LONG, 1L << ActorFlags.USINGITEM.getValue());
            final var offhand = new EntityData(139, EntityDataTypesBedrock.LONG, 8L);
            final List<EntityData> combined = new ArrayList<>();
            player.entityData().put(ActorDataIds.RESERVED_0, using);
            EntityMetadataRewriter.rewrite(user, player, ActorDataIds.RESERVED_0, using, combined);
            player.entityData().put(ActorDataIds.RESERVED_139, offhand);
            EntityMetadataRewriter.rewrite(user, player, ActorDataIds.RESERVED_139, offhand, combined);
            assertEquals(List.of((byte) 3), combined.stream().filter(data -> data.id() == 0).map(EntityData::value).toList());

            for (final int expected : new int[]{0, 3, 1}) {
                player.entityData().put(ActorDataIds.RESERVED_0, new EntityData(0, EntityDataTypesBedrock.LONG,
                        expected == 0 ? 0L : 1L << ActorFlags.USINGITEM.getValue()));
                final var mask = new EntityData(139, EntityDataTypesBedrock.LONG, expected == 1 ? 0L : 8L);
                player.entityData().put(ActorDataIds.RESERVED_139, mask);
                final List<EntityData> translated = new ArrayList<>();
                EntityMetadataRewriter.rewrite(user, player, ActorDataIds.RESERVED_139, mask, translated);
                assertEquals(1, translated.size());
                assertEquals((byte) expected, (byte) translated.getFirst().value());
            }
        }
    }

    @Test
    void mapsBlockingAndItemUseToJavaActiveHandFlags() {
        assertEquals((byte) 0, EntityMetadataRewriter.livingUseFlags(Set.of(), false, true, false));
        assertEquals((byte) 1, EntityMetadataRewriter.livingUseFlags(Set.of(ActorFlags.USINGITEM), false, true, false));
        assertEquals((byte) 1, EntityMetadataRewriter.livingUseFlags(Set.of(ActorFlags.BLOCKING), false, false, true));
        assertEquals((byte) 3, EntityMetadataRewriter.livingUseFlags(Set.of(ActorFlags.BLOCKING), false, true, false));
        // The server sets BLOCKING when a player starts sneaking; without a shield the player is not using an item.
        assertEquals((byte) 0, EntityMetadataRewriter.livingUseFlags(Set.of(ActorFlags.BLOCKING, ActorFlags.TRANSITION_BLOCKING), false, false, false));
    }

    @Test
    void translatesSnowGolemPumpkinAcrossShearingAndSparseFlagUpdates() throws Exception {
        Class.forName("com.viaversion.viaversion.api.minecraft.data.StructuredDataKey");
        final List<String> fields = List.of(EntityDataFields.SHARED_FLAGS, EntityDataFields.LIVING_ENTITY_FLAGS,
                EntityDataFields.SILENT, EntityDataFields.NO_GRAVITY, EntityDataFields.MOB_FLAGS, EntityDataFields.PUMPKIN);
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> {
                    if (method.getName().equals("get")) {
                        return null;
                    }
                    throw new AssertionError("Unexpected connection operation: " + method.getName());
                });
        try (var mappings = new MappingOverrides()) {
            mappings.set("javaEntityDataFields", Map.of(EntityTypes26_4.SNOW_GOLEM, fields));
            final Entity golem = new Entity(user, 1, 1, "minecraft:snow_golem", 1, null, EntityTypes26_4.SNOW_GOLEM);
            for (final boolean sheared : new boolean[]{false, true, false}) {
                final List<EntityData> translated = new ArrayList<>();
                final long flags = sheared ? 1L << ActorFlags.SHEARED.getValue() : 0;
                golem.entityData().put(ActorDataIds.RESERVED_0,
                        new EntityData(0, EntityDataTypesBedrock.LONG, flags));
                EntityMetadataRewriter.rewrite(user, golem, ActorDataIds.RESERVED_0,
                        golem.entityData().get(ActorDataIds.RESERVED_0), translated);
                final EntityData pumpkin = translated.stream()
                        .filter(data -> data.id() == fields.indexOf(EntityDataFields.PUMPKIN)).findFirst().orElseThrow();
                assertEquals(VersionedTypes.V26_4.entityDataTypes().byteType, pumpkin.dataType());
                assertEquals((byte) (sheared ? 0 : 0x10), (byte) pumpkin.value());
                translated.clear();
                EntityMetadataRewriter.rewrite(user, golem, ActorDataIds.RESERVED_092,
                        new EntityData(92, EntityDataTypesBedrock.LONG, 0L), translated);
                assertEquals(pumpkin, translated.stream()
                        .filter(data -> data.id() == pumpkin.id()).findFirst().orElseThrow());
            }
        }
    }

    @Test
    void drawsNativeFoxSittingStalkingInterestedAndSleepingPosesOnJava() {
        assertEquals((byte) 0x00, EntityMetadataRewriter.foxFlags(Set.of()));
        assertEquals((byte) 0x0D, EntityMetadataRewriter.foxFlags(Set.of(ActorFlags.SITTING, ActorFlags.STALKING, ActorFlags.INTERESTED)));
        assertEquals((byte) 0x20, EntityMetadataRewriter.foxFlags(Set.of(ActorFlags.SLEEPING, ActorFlags.BABY)));
    }

    @Test
    void selectsTheJavaSpellWhoseParticleColorMatchesTheNativeEvokerSpell() {
        assertEquals((byte) 1, EntityMetadataRewriter.javaSpell(0xFFB3B3CC));
        assertEquals((byte) 2, EntityMetadataRewriter.javaSpell(0xFF664D59));
        assertEquals((byte) 3, EntityMetadataRewriter.javaSpell(0xFFB38033));
    }

    @Test
    void drawsNativePandaSneezeRollSitAndLyingPosesOnJava() {
        assertEquals((byte) 0x1E, EntityMetadataRewriter.pandaFlags(Set.of(ActorFlags.SNEEZING, ActorFlags.ROLLING, ActorFlags.SITTING, ActorFlags.LAYING_DOWN)));
        assertEquals((byte) 0x00, EntityMetadataRewriter.pandaFlags(Set.of(ActorFlags.EATING)));
    }

    @Test
    void beeAngerUpdatesLeaveRollingAndNectarFlagsAlone() throws Exception {
        final List<String> fields = List.of(EntityDataFields.FLAGS, EntityDataFields.ANGER_END_TIME, EntityDataFields.SHARED_FLAGS, EntityDataFields.SILENT,
                EntityDataFields.NO_GRAVITY, EntityDataFields.LIVING_ENTITY_FLAGS, EntityDataFields.MOB_FLAGS, EntityDataFields.BABY);
        final var tracker = new EntityPropertyTracker(null);
        tracker.addEntity("minecraft:bee", new EntityPropertyList(List.of(new EntityProperty.BooleanProperty("minecraft:has_nectar"))));
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> method.getName().equals("get") && args[0] == EntityPropertyTracker.class ? tracker : null);
        try (var mappings = new MappingOverrides()) {
            mappings.set("javaEntityDataFields", Map.of(EntityTypes26_4.BEE, fields));
            final Entity bee = new Entity(user, 1, 1, "minecraft:bee", 1, null, EntityTypes26_4.BEE);
            final List<EntityData> translated = new ArrayList<>();
            final var angry = new EntityData(0, EntityDataTypesBedrock.LONG, 1L << ActorFlags.ANGRY.getValue());
            bee.entityData().put(ActorDataIds.RESERVED_0, angry);
            EntityMetadataRewriter.rewrite(user, bee, ActorDataIds.RESERVED_0, angry, translated);
            final var properties = new Int2IntOpenHashMap();
            properties.put(0, 1);
            bee.translateEntityProperties(new EntityProperties(properties, new Int2ObjectOpenHashMap<>()), translated);
            assertEquals(List.of(Long.MAX_VALUE), translated.stream().filter(data -> data.id() == 1).map(EntityData::value).toList());
            assertEquals(List.of((byte) 0x08), translated.stream().filter(data -> data.id() == 0).map(EntityData::value).toList());

            translated.clear();
            final var calm = new EntityData(0, EntityDataTypesBedrock.LONG, 0L);
            bee.entityData().put(ActorDataIds.RESERVED_0, calm);
            EntityMetadataRewriter.rewrite(user, bee, ActorDataIds.RESERVED_0, calm, translated);
            EntityMetadataRewriter.rewrite(user, bee, ActorDataIds.RESERVED_092, new EntityData(92, EntityDataTypesBedrock.LONG, 0L), translated);
            assertTrue(translated.stream().noneMatch(data -> data.id() == 0));
            assertEquals(List.of(0L), translated.stream().filter(data -> data.id() == 1).map(EntityData::value).toList());
        }
    }

    @Test
    void keepsSheepColorAndShearedStateAcrossPartialUpdates() {
        final Entity sheep = new Entity(null, 1, 1, EntityTypes26_4.SHEEP.identifier(), 1, null, EntityTypes26_4.SHEEP);
        sheep.entityData().put(ActorDataIds.COLOR_INDEX, new EntityData(ActorDataIds.COLOR_INDEX.getValue(), EntityDataTypesBedrock.INT, 14));
        assertEquals((byte) 14, EntityMetadataRewriter.sheepWool(sheep));

        sheep.entityData().put(ActorDataIds.RESERVED_0, new EntityData(ActorDataIds.RESERVED_0.getValue(), EntityDataTypesBedrock.LONG, 1L << ActorFlags.SHEARED.getValue()));
        assertEquals((byte) 30, EntityMetadataRewriter.sheepWool(sheep));

        sheep.entityData().put(ActorDataIds.COLOR_INDEX, new EntityData(ActorDataIds.COLOR_INDEX.getValue(), EntityDataTypesBedrock.INT, 3));
        assertEquals((byte) 19, EntityMetadataRewriter.sheepWool(sheep));
    }

    @Test
    void usesSalmonModelSizeWithoutScalingItTwice() {
        final Entity salmon = new Entity(null, 1, 1, EntityTypes26_4.SALMON.identifier(), 1, null, EntityTypes26_4.SALMON);

        assertEquals(0, EntityMetadataRewriter.salmonType(0.5f));
        assertEquals(1, EntityMetadataRewriter.salmonType(1f));
        assertEquals(2, EntityMetadataRewriter.salmonType(1.5f));
        assertEquals(1f, EntityMetadataRewriter.javaScale(salmon, 0.5f));
        assertEquals(1f, EntityMetadataRewriter.javaScale(salmon, 1.5f));
        assertEquals(0.8f, EntityMetadataRewriter.javaScale(salmon, 0.8f));
    }

    @Test
    void compensatesForGoatBabyModelScaleWhenAgeChanges() {
        final Entity goat = new Entity(null, 1, 1, EntityTypes26_4.GOAT.identifier(), 1, null, EntityTypes26_4.GOAT);
        goat.entityData().put(ActorDataIds.RESERVED_0, new EntityData(ActorDataIds.RESERVED_0.getValue(), EntityDataTypesBedrock.LONG, 1L << ActorFlags.BABY.getValue()));
        assertEquals(1f, EntityMetadataRewriter.javaScale(goat, 0.5f));

        goat.entityData().put(ActorDataIds.RESERVED_0, new EntityData(ActorDataIds.RESERVED_0.getValue(), EntityDataTypesBedrock.LONG, 0L));
        assertEquals(0.5f, EntityMetadataRewriter.javaScale(goat, 0.5f));
    }

    @Test
    void usesJavaBabyModelsWithoutApplyingBedrockRenderScaleTwice() {
        for (final EntityTypes26_4 type : new EntityTypes26_4[] {
            EntityTypes26_4.CHICKEN, EntityTypes26_4.COW, EntityTypes26_4.SHEEP,
            EntityTypes26_4.WOLF, EntityTypes26_4.AXOLOTL
        }) {
            final Entity baby = new Entity(null, 1, 1, type.identifier(), 1, null, type);
            baby.entityData().put(ActorDataIds.RESERVED_0, new EntityData(
                    ActorDataIds.RESERVED_0.getValue(), EntityDataTypesBedrock.LONG,
                    1L << ActorFlags.BABY.getValue()));
            assertEquals(1f, EntityMetadataRewriter.javaScale(baby, 0.5f), type.name());

            baby.entityData().put(ActorDataIds.RESERVED_0, new EntityData(
                    ActorDataIds.RESERVED_0.getValue(), EntityDataTypesBedrock.LONG, 0L));
            assertEquals(0.5f, EntityMetadataRewriter.javaScale(baby, 0.5f), type.name());
        }
    }

    @Test
    void combinesTropicalFishPatternAndColorsAcrossPartialUpdates() {
        final Entity fish = new Entity(null, 1, 1, EntityTypes26_4.TROPICAL_FISH.identifier(), 1, null, EntityTypes26_4.TROPICAL_FISH);
        fish.entityData().put(ActorDataIds.VARIANT, new EntityData(ActorDataIds.VARIANT.getValue(), EntityDataTypesBedrock.INT, 1));
        fish.entityData().put(ActorDataIds.MARK_VARIANT, new EntityData(ActorDataIds.MARK_VARIANT.getValue(), EntityDataTypesBedrock.INT, 4));
        fish.entityData().put(ActorDataIds.COLOR_INDEX, new EntityData(ActorDataIds.COLOR_INDEX.getValue(), EntityDataTypesBedrock.INT, 3));
        fish.entityData().put(ActorDataIds.COLOR_2_INDEX, new EntityData(ActorDataIds.COLOR_2_INDEX.getValue(), EntityDataTypesBedrock.INT, 14));

        assertEquals(0x0E030401, EntityMetadataRewriter.tropicalFishVariant(fish));

        fish.entityData().put(ActorDataIds.MARK_VARIANT, new EntityData(ActorDataIds.MARK_VARIANT.getValue(), EntityDataTypesBedrock.INT, 2));
        assertEquals(0x0E030201, EntityMetadataRewriter.tropicalFishVariant(fish));
    }

    @Test
    void translatesBoatPaddleTimesToTurningFlags() {
        final Entity boat = new Entity(null, 1, 1, EntityTypes26_4.OAK_BOAT.identifier(), 1, null, EntityTypes26_4.OAK_BOAT);
        assertFalse(EntityMetadataRewriter.boatPaddleTurning(boat, ActorDataIds.ROW_TIME_LEFT));

        boat.entityData().put(ActorDataIds.ROW_TIME_LEFT,
                new EntityData(ActorDataIds.ROW_TIME_LEFT.getValue(), EntityDataTypesBedrock.FLOAT, 0.4f));
        assertTrue(EntityMetadataRewriter.boatPaddleTurning(boat, ActorDataIds.ROW_TIME_LEFT));
        assertFalse(EntityMetadataRewriter.boatPaddleTurning(boat, ActorDataIds.ROW_TIME_RIGHT));
    }

    @Test
    void disablingCustomDisplayRestoresHopperHeightAndRetainsTheOffset() {
        final Entity cart = new Entity(null, 1, 1, "minecraft:hopper_minecart", 1, null, EntityTypes26_4.HOPPER_MINECART);
        cart.entityData().put(ActorDataIds.DISPLAY_OFFSET, new EntityData(17, EntityDataTypesBedrock.INT, -3));
        assertEquals(1, EntityMetadataRewriter.minecartDisplayOffset(cart));
        final EntityData enabled = new EntityData(18, EntityDataTypesBedrock.BYTE, (byte) 1);
        cart.entityData().put(ActorDataIds.CUSTOM_DISPLAY, enabled);
        assertEquals(-3, EntityMetadataRewriter.minecartDisplayOffset(cart));
        enabled.setValue((byte) 0);
        assertEquals(1, EntityMetadataRewriter.minecartDisplayOffset(cart));
        enabled.setValue((byte) 1);
        assertEquals(-3, EntityMetadataRewriter.minecartDisplayOffset(cart));
    }

    @Test
    void onlyDisplaysMinecartBlockWhenBedrockEnablesIt() {
        final Entity minecart = new Entity(null, 1, 1, EntityTypes26_4.MINECART.identifier(), 1, null, EntityTypes26_4.MINECART);
        minecart.entityData().put(ActorDataIds.DISPLAY_TILE_RUNTIME_ID,
                new EntityData(ActorDataIds.DISPLAY_TILE_RUNTIME_ID.getValue(), EntityDataTypesBedrock.INT, 42));
        assertEquals(0, EntityMetadataRewriter.minecartDisplayBlockState(minecart, id -> id + 100));

        minecart.entityData().put(ActorDataIds.CUSTOM_DISPLAY,
                new EntityData(ActorDataIds.CUSTOM_DISPLAY.getValue(), EntityDataTypesBedrock.BYTE, (byte) 1));
        assertEquals(142, EntityMetadataRewriter.minecartDisplayBlockState(minecart, id -> id + 100));
        assertEquals(0, EntityMetadataRewriter.minecartDisplayBlockState(minecart, id -> -1));
    }

    @Test
    void hitVehiclesWobbleWithNativeHurtDirectionAndLostIntegrity() throws Exception {
        final List<String> fields = List.of(EntityDataFields.HURT, EntityDataFields.HURTDIR, EntityDataFields.DAMAGE);
        try (var mappings = new MappingOverrides()) {
            mappings.set("javaEntityDataFields", Map.of(EntityTypes26_4.MINECART, fields, EntityTypes26_4.OAK_BOAT, fields,
                    EntityTypes26_4.ARMOR_STAND, fields));
            final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                    new Class<?>[]{UserConnection.class}, (proxy, method, args) -> null);
            for (final var type : List.of(EntityTypes26_4.MINECART, EntityTypes26_4.OAK_BOAT)) {
                final Entity vehicle = new Entity(user, 1, 1, type.identifier(), 1, null, type);
                final List<EntityData> translated = new ArrayList<>();
                EntityMetadataRewriter.rewrite(user, vehicle, ActorDataIds.HURT,
                        new EntityData(ActorDataIds.HURT.getValue(), EntityDataTypesBedrock.INT, 10), translated);
                EntityMetadataRewriter.rewrite(user, vehicle, ActorDataIds.HURT_DIR,
                        new EntityData(ActorDataIds.HURT_DIR.getValue(), EntityDataTypesBedrock.INT, -1), translated);
                EntityMetadataRewriter.rewrite(user, vehicle, ActorDataIds.STRUCTURAL_INTEGRITY,
                        new EntityData(ActorDataIds.STRUCTURAL_INTEGRITY.getValue(), EntityDataTypesBedrock.INT, 30), translated);
                EntityMetadataRewriter.rewrite(user, vehicle, ActorDataIds.STRUCTURAL_INTEGRITY,
                        new EntityData(ActorDataIds.STRUCTURAL_INTEGRITY.getValue(), EntityDataTypesBedrock.INT, 45), translated);

                assertEquals(List.of(0, 1, 2, 2), translated.stream().map(EntityData::id).toList());
                assertEquals(VersionedTypes.V26_4.entityDataTypes().varIntType, translated.get(0).dataType());
                assertEquals(10, (int) translated.get(0).value());
                assertEquals(-1, (int) translated.get(1).value());
                assertEquals(VersionedTypes.V26_4.entityDataTypes().floatType, translated.get(2).dataType());
                assertEquals(10F, (float) translated.get(2).value());
                assertEquals(0F, (float) translated.get(3).value());
            }

            final Entity armorStand = new Entity(user, 1, 1, "minecraft:armor_stand", 1, null, EntityTypes26_4.ARMOR_STAND);
            final List<EntityData> translated = new ArrayList<>();
            EntityMetadataRewriter.rewrite(user, armorStand, ActorDataIds.HURT,
                    new EntityData(ActorDataIds.HURT.getValue(), EntityDataTypesBedrock.INT, 10), translated);
            assertTrue(translated.isEmpty());
        }
    }

    @Test
    void reversesNativeShulkerDyesAndKeepsTheUndyedVariant() throws Exception {
        Class.forName("com.viaversion.viaversion.api.minecraft.data.StructuredDataKey");
        try (var mappings = new MappingOverrides()) {
            mappings.set("javaEntityDataFields", Map.of(EntityTypes26_4.SHULKER, List.of(EntityDataFields.COLOR)));
            final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                    new Class<?>[]{UserConnection.class}, (proxy, method, args) -> null);
            final Entity shulker = new Entity(user, 1, 1, "minecraft:shulker", 1, null, EntityTypes26_4.SHULKER);
            for (int nativeColor = 0; nativeColor <= 16; nativeColor++) {
                final List<EntityData> translated = new ArrayList<>();
                EntityMetadataRewriter.rewrite(user, shulker, ActorDataIds.VARIANT,
                        new EntityData(ActorDataIds.VARIANT.getValue(), EntityDataTypesBedrock.INT, nativeColor), translated);
                assertEquals(1, translated.size());
                assertEquals((byte) (nativeColor == 16 ? 16 : 15 - nativeColor), (byte) translated.getFirst().value());
                assertEquals(VersionedTypes.V26_4.entityDataTypes().byteType, translated.getFirst().dataType());
            }
        }
    }

    @Test
    void arcticFoxesUseTheJavaSnowType() throws Exception {
        Class.forName("com.viaversion.viaversion.api.minecraft.data.StructuredDataKey");
        try (var mappings = new MappingOverrides()) {
            mappings.set("javaEntityDataFields", Map.of(EntityTypes26_4.FOX, List.of(EntityDataFields.TYPE)));
            final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                    new Class<?>[]{UserConnection.class}, (proxy, method, args) -> null);
            final Entity fox = new Entity(user, 1, 1, "minecraft:fox", 1, null, EntityTypes26_4.FOX);
            for (final int[] variant : new int[][]{{0, 0}, {1, 1}}) {
                final List<EntityData> translated = new ArrayList<>();
                EntityMetadataRewriter.rewrite(user, fox, ActorDataIds.VARIANT,
                        new EntityData(ActorDataIds.VARIANT.getValue(), EntityDataTypesBedrock.INT, variant[0]), translated);
                assertEquals(1, translated.size());
                assertEquals(variant[1], (int) translated.getFirst().value());
                assertEquals(VersionedTypes.V26_4.entityDataTypes().varIntType, translated.getFirst().dataType());
            }
        }
    }

}

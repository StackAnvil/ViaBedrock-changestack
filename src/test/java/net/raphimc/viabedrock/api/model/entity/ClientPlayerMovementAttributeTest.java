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
package net.raphimc.viabedrock.api.model.entity;

import com.google.common.collect.HashBiMap;
import com.viaversion.viaversion.api.ViaManager;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.ProtocolManager;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.ViaManagerOverride;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.AttributeModifierOperation;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.AttributeOperands;
import net.raphimc.viabedrock.protocol.model.EntityAttribute;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ClientPlayerMovementAttributeTest {

    private final List<PacketWrapper> sent = new ArrayList<>();
    private ViaManagerOverride viaManager;
    private Field attributesField;
    private Object previousAttributes;
    private ClientPlayerEntity player;

    @BeforeAll
    static void initializeStructuredDataKeys() throws Exception {
        Class.forName("com.viaversion.viaversion.api.minecraft.data.StructuredDataKey");
    }

    @BeforeEach
    void installPacketCapture() throws Exception {
        this.attributesField = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("javaEntityAttributes");
        this.attributesField.setAccessible(true);
        this.previousAttributes = this.attributesField.get(BedrockProtocol.MAPPINGS);
        this.attributesField.set(BedrockProtocol.MAPPINGS, HashBiMap.create(Map.of("minecraft:movement_speed", 0, "minecraft:step_height", 1, "minecraft:jump_strength", 2)));
        final ProtocolManager protocols = proxy(ProtocolManager.class, (ignored, method, arguments) -> {
            if (method.getName().equals("createPacketWrapper")) {
                return new PacketWrapperImpl(ClientboundPackets26_4.UPDATE_ATTRIBUTES, null, null) {
                    @Override
                    public void send(final Class<? extends Protocol> protocol, final boolean skipCurrentPipeline) {
                        ClientPlayerMovementAttributeTest.this.sent.add(this);
                    }
                };
            }
            throw new AssertionError(method.getName());
        });
        this.viaManager = new ViaManagerOverride(proxy(ViaManager.class, (ignored, method, arguments) -> {
            if (method.getName().equals("getProtocolManager")) {
                return protocols;
            }
            throw new AssertionError(method.getName());
        }));
        final UserConnection user = proxy(UserConnection.class, (ignored, method, arguments) -> null);
        this.player = new ClientPlayerEntity(user, 1, UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0));
        this.player.attributes().put("minecraft:movement", movement(0.1F, 0.1F, 0F, Float.MAX_VALUE));
    }

    @AfterEach
    void restoreGlobals() throws Exception {
        if (this.viaManager != null) {
            this.viaManager.close();
        }
        this.attributesField.set(BedrockProtocol.MAPPINGS, this.previousAttributes);
    }

    @Test
    void playerJumpStrengthUpdatesRetainTheServerValueWithoutChangingGroundJumps() {
        final PlayerEntity remote = new PlayerEntity(this.player.user(), 2, 7, UUID.randomUUID(), new PlayerAbilities(2, (byte) 0, (byte) 0));
        final EntityAttribute.Modifier modifier = new EntityAttribute.Modifier("custom", "custom", 0.1F,
                AttributeModifierOperation.OPERATION_ADDITION, AttributeOperands.OPERAND_CURRENT, true);
        final EntityAttribute jump = new EntityAttribute("minecraft:horse.jump_strength", 0.52F, 0F, 0.7F, 0.42F, 0F, 32F,
                new EntityAttribute.Modifier[]{modifier});
        for (final PlayerEntity player : List.of(this.player, remote)) {
            player.updateAttributes(jump);
            final PacketWrapper packet = this.lastPacket();
            assertEquals(player.javaId(), packet.get(Types.VAR_INT, 0));
            assertEquals(0, packet.get(Types.VAR_INT, 1));
            assertEquals(jump, player.attributes().get(jump.name()));
            player.updateAttributes(jump.withValue(1F));
            assertEquals(0, this.lastPacket().get(Types.VAR_INT, 1));
            assertEquals(1F, player.attributes().get(jump.name()).currentValue());
        }
    }

    @Test
    void resendsNativeStepHeightWithoutChangingNativeAttributes() {
        final Map<String, EntityAttribute> nativeAttributes = Map.copyOf(this.player.attributes());
        for (int lifecycle = 0; lifecycle < 3; lifecycle++) {
            this.player.sendStepHeight();
            final PacketWrapper packet = this.lastPacket();
            assertEquals(this.player.javaId(), packet.get(Types.VAR_INT, 0));
            assertEquals(1, packet.get(Types.VAR_INT, 1));
            assertEquals(1, packet.get(Types.VAR_INT, 2));
            assertEquals(0, packet.get(Types.VAR_INT, 3));
            assertEquals(0.5625D, packet.get(Types.DOUBLE, 0));
            assertEquals(nativeAttributes, this.player.attributes());
        }
    }

    @Test
    void sprintTogglesSendAnUnboostedBaseAndTheJavaSprintModifier() throws Exception {
        this.player.setSprinting(true);
        final PacketWrapper sprint = this.lastPacket();
        assertEquals(0.1D, sprint.get(Types.DOUBLE, 0), 0.000001D);
        assertSprint(sprint, 0.13D);
        for (int repeat = 0; repeat < 5; repeat++) {
            this.player.setSprinting(true);
            assertSprint(this.lastPacket(), 0.13D);
            assertEquals(sprint.get(Types.DOUBLE, 0), this.lastPacket().get(Types.DOUBLE, 0));
        }
        this.player.setSprinting(false);
        assertEquals(0, this.lastPacket().get(Types.VAR_INT, 3));
        assertEquals(0.1D, this.lastPacket().get(Types.DOUBLE, 0), 0.000001D);
    }

    @Test
    void sprintEntryRespectsTheServerBoostAndReleaseOnlyRemovesTheCurrentOperand() throws Exception {
        final String id = "d208fc00-42aa-4aad-9276-d5446530de43";
        final String name = "Sprinting speed boost";
        final var boost = new EntityAttribute.Modifier(id, name, 0.6F, AttributeModifierOperation.OPERATION_MULTIPLY_TOTAL, AttributeOperands.OPERAND_CURRENT, true);
        final var limit = new EntityAttribute.Modifier(id, name, 0.5F, AttributeModifierOperation.OPERATION_MULTIPLY_TOTAL, AttributeOperands.OPERAND_MAX, false);
        this.player.updateAttributes(new EntityAttribute[]{movement(0.16F, 0.1F, 0F, 1F).withModifiers(new EntityAttribute.Modifier[]{boost, limit})});
        this.player.setSprinting(true);
        assertSprint(this.lastPacket(), 0.16D);
        this.player.setSprinting(false);
        assertEquals(0.1D, this.lastPacket().get(Types.DOUBLE, 0), 0.000001D);
        assertArrayEquals(new EntityAttribute.Modifier[]{limit}, this.player.attributes().get("minecraft:movement").modifiers());
        this.player.setSprinting(true);
        assertSprint(this.lastPacket(), 0.13D);
    }

    @Test
    void serverUpdatesPreserveCustomEffectiveSpeedsWithoutMutatingNativeAttributes() throws Exception {
        this.player.setSprinting(true);
        for (final float speed : new float[]{0F, 0.065F, 0.26F}) {
            final EntityAttribute server = movement(speed, 0.1F, 0F, Float.MAX_VALUE);
            this.player.updateAttributes(new EntityAttribute[]{server});
            assertSprint(this.lastPacket(), speed);
            assertSame(server, this.player.attributes().get(server.name()));
        }
        this.player.setSprinting(false);
        final EntityAttribute walking = movement(0.2F, 0.1F, 0F, Float.MAX_VALUE);
        this.player.updateAttributes(new EntityAttribute[]{walking});
        assertEquals(0, this.lastPacket().get(Types.VAR_INT, 3));
        assertEquals((double) walking.currentValue(), this.lastPacket().get(Types.DOUBLE, 0));
    }

    @Test
    void sprintChangesKeepDistinctBoostsWithTheSameNameAndIgnoreRepeatedIdentities() throws Exception {
        final var first = new EntityAttribute.Modifier("00000000-0000-0000-0000-000000000001", "boost", 0.02F,
                AttributeModifierOperation.OPERATION_ADDITION, AttributeOperands.OPERAND_CURRENT, false);
        final var second = new EntityAttribute.Modifier("00000000-0000-0000-0000-000000000002", "boost", 0.03F,
                AttributeModifierOperation.OPERATION_ADDITION, AttributeOperands.OPERAND_CURRENT, false);
        final var repeated = new EntityAttribute.Modifier(first.id(), first.name(), 0.7F,
                AttributeModifierOperation.OPERATION_ADDITION, AttributeOperands.OPERAND_CURRENT, true);
        final var server = movement(0.15F, 0.1F, 0F, 1F).withModifiers(new EntityAttribute.Modifier[]{first, second, repeated});
        this.player.updateAttributes(new EntityAttribute[]{server});
        this.player.setSprinting(true);
        assertSprint(this.lastPacket(), 0.195F);
        this.player.setSprinting(false);
        assertEquals(0.15D, this.lastPacket().get(Types.DOUBLE, 0), 0.000001D);
    }

    @Test
    void movementDoesNotApplyRangeModifiersTwiceAndSprintsFromTheBoundedDefault() throws Exception {
        final var minimum = new EntityAttribute.Modifier("a", "floor", 0.02F,
                AttributeModifierOperation.OPERATION_ADDITION, AttributeOperands.OPERAND_MIN, false);
        final var maximum = new EntityAttribute.Modifier("b", "ceiling", -0.03F,
                AttributeModifierOperation.OPERATION_ADDITION, AttributeOperands.OPERAND_MAX, false);
        for (final float speed : new float[]{0.02F, 0.07F}) {
            final var server = new EntityAttribute("minecraft:movement", speed, 0.02F, 0.07F, 0.05F, 0F, 0.1F,
                    new EntityAttribute.Modifier[]{minimum, maximum});
            this.player.updateAttributes(new EntityAttribute[]{server});
            assertEquals((double) speed, this.lastPacket().get(Types.DOUBLE, 0));
        }

        final var corrected = new EntityAttribute("minecraft:movement", 0.1F, 0F, 1F, 0.5F, 0F, 0.1F, new EntityAttribute.Modifier[0]);
        this.player.updateAttributes(new EntityAttribute[]{corrected});
        this.player.setSprinting(true);
        assertSprint(this.lastPacket(), 0.13F);
    }

    @Test
    void movementPacketUsesTheLowestCapRegardlessOfOperandOrSprintState() throws Exception {
        final var cap = new EntityAttribute.Modifier("a", "limit", 0.09F,
                AttributeModifierOperation.OPERATION_CAP, AttributeOperands.OPERAND_MIN, false);
        final var lower = new EntityAttribute.Modifier("b", "slow", 0.05F,
                AttributeModifierOperation.OPERATION_CAP, AttributeOperands.OPERAND_CURRENT, false);
        final var walking = movement(0.1F, 0.1F, 0F, 1F).withModifiers(new EntityAttribute.Modifier[]{cap});
        this.player.updateAttributes(new EntityAttribute[]{walking});
        assertEquals((double) 0.09F, this.lastPacket().get(Types.DOUBLE, 0));
        this.player.updateAttributes(new EntityAttribute[]{walking.withModifiers(new EntityAttribute.Modifier[]{cap, lower})});
        assertEquals((double) 0.05F, this.lastPacket().get(Types.DOUBLE, 0));
        this.player.setSprinting(true);
        assertSprint(this.lastPacket(), 0.05F);
        this.player.updateAttributes(new EntityAttribute[]{movement(0.13F, 0.1F, 0F, 1F)});
        assertSprint(this.lastPacket(), 0.13F);
    }

    @Test
    void normalizesAfterNativeLimitsAndRetainsOtherNativeModifiers() throws Exception {
        final EntityAttribute.Modifier custom = new EntityAttribute.Modifier("custom", "custom", 0.5F,
                AttributeModifierOperation.OPERATION_MULTIPLY_TOTAL, AttributeOperands.OPERAND_CURRENT, false);
        this.player.attributes().put("minecraft:movement", movement(0.1F, 0.1F, 0F, Float.MAX_VALUE).withModifiers(new EntityAttribute.Modifier[]{custom}));
        this.player.setSprinting(true);
        assertSprint(this.lastPacket(), 0.195D);
        this.player.updateAttributes(new EntityAttribute[]{movement(0.13F, 0.1F, 0.12F, 0.125F)});
        assertSprint(this.lastPacket(), 0.125D);
        this.player.updateAttributes(new EntityAttribute[]{movement(0.05F, 0.1F, 0.12F, 0.125F)});
        assertSprint(this.lastPacket(), 0.12D);
    }

    private PacketWrapper lastPacket() {
        return this.sent.get(this.sent.size() - 1);
    }

    private static void assertSprint(final PacketWrapper packet, final double effectiveSpeed) throws Exception {
        assertEquals(1, packet.get(Types.VAR_INT, 1)); // attribute count
        assertEquals(1, packet.get(Types.VAR_INT, 3)); // modifier count
        assertEquals("minecraft:sprinting", packet.get(Types.STRING, 0));
        assertEquals((double) 0.3F, packet.get(Types.DOUBLE, 1));
        assertEquals((byte) 2, packet.get(Types.BYTE, 0));
        assertEquals(effectiveSpeed, packet.get(Types.DOUBLE, 0) * (1D + packet.get(Types.DOUBLE, 1)), 0.000001D);
    }

    private static EntityAttribute movement(final float current, final float defaultValue, final float min, final float max) {
        return new EntityAttribute("minecraft:movement", current, min, max, defaultValue, min, max, new EntityAttribute.Modifier[0]);
    }

    private static <T> T proxy(final Class<T> type, final InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

}

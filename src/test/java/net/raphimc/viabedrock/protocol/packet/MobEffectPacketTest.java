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
package net.raphimc.viabedrock.protocol.packet;

import com.google.common.collect.HashBiMap;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.entity.LivingEntity;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MobEffectPacketTest {

    @Test
    void unsupportedEffectsLeaveSpeedActiveUntilItsOwnRemoval() throws Exception {
        try (var fixture = new Fixture();
             var via = mockStatic(ViaBedrock.class)) {
            final var platform = mock(ViaBedrockPlatform.class);
            via.when(ViaBedrock::getPlatform).thenReturn(platform);
            when(platform.getLogger()).thenReturn(mock(Logger.class));
            fixture.mapping("bedrockEffects", HashBiMap.create(Map.of("minecraft:speed", 1, "test:unmapped", 2, "test:missing", 3)));
            fixture.mapping("bedrockToJavaEffects", Map.of("minecraft:speed", "minecraft:speed", "test:missing", "test:absent"));
            final var added = fixture.receive(1, 1);
            assertFalse(added.isCancelled());
            final var speed = fixture.entity.effects().get("minecraft:speed");
            assertNotNull(speed);
            for (final int id : new int[]{99, 2, 3}) {
                for (final int event : new int[]{1, 2, 3}) {
                    assertTrue(fixture.receive(event, id).isCancelled());
                    assertEquals(1, fixture.entity.effects().size());
                    assertSame(speed, fixture.entity.effects().get("minecraft:speed"));
                }
            }
            final var removed = fixture.receive(3, 1);
            assertEquals(ClientboundPackets26_4.REMOVE_MOB_EFFECT, removed.getPacketType());
            assertEquals(3, removed.get(Types.VAR_INT, 0));
            assertEquals(0, removed.get(Types.VAR_INT, 1));
            assertTrue(fixture.entity.effects().isEmpty());
        }
    }

    @Test
    void bdsTrialEffectsAndFreezingReachTheirJavaRegistryEntries() throws Exception {
        try (var fixture = new Fixture()) {
            // BDS 1.26.71.1 /effect commands, in Bedrock wire order starting at 32.
            final String[] names = {"wind_charged", "weaving", "oozing", "infested", "raid_omen", "breath_of_the_nautilus", "freezing"};
            for (int i = 0; i < names.length; i++) {
                final var packet = fixture.receive(1, 32 + i);
                assertFalse(packet.isCancelled());
                assertEquals("minecraft:" + names[i], BedrockProtocol.MAPPINGS.getJavaEffects().inverse().get(packet.get(Types.VAR_INT, 1)));
            }
        }
    }

    private static final class Fixture implements AutoCloseable {
        private final Map<Field, Object> original = new LinkedHashMap<>();
        private final UserConnection user = mock(UserConnection.class);
        private final LivingEntity entity = new LivingEntity(this.user, 1, 2, "minecraft:player", 3, null, EntityTypes26_4.PLAYER);
        private final PacketHandler handler;

        private Fixture() throws Exception {
            this.mapping("bedrockEffects", registry("bedrock", 1));
            this.mapping("javaEffects", registry("java", 0));
            final Map<String, String> translations = new LinkedHashMap<>();
            try (var reader = resource("custom/effect_mappings.json")) {
                JsonParser.parseReader(reader).getAsJsonObject().entrySet().forEach(entry -> translations.put(entry.getKey(), entry.getValue().getAsString()));
            }
            this.mapping("bedrockToJavaEffects", translations);
            final var tracker = mock(EntityTracker.class);
            when(this.user.get(EntityTracker.class)).thenReturn(tracker);
            when(tracker.getEntityByRid(2)).thenReturn(this.entity);
            final var protocol = mock(BedrockProtocol.class);
            EntityPackets.register(protocol);
            final var handler = ArgumentCaptor.forClass(PacketHandler.class);
            verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.MOB_EFFECT),
                    eq(ClientboundPackets26_4.UPDATE_MOB_EFFECT), handler.capture());
            this.handler = handler.getValue();
        }

        private static InputStreamReader resource(final String name) {
            return new InputStreamReader(Fixture.class.getResourceAsStream("/assets/viabedrock/data/" + name), StandardCharsets.UTF_8);
        }

        private static HashBiMap<String, Integer> registry(final String edition, final int firstId) throws Exception {
            final HashBiMap<String, Integer> effects = HashBiMap.create();
            try (var reader = resource(edition + "/effects.json")) {
                for (final var effect : JsonParser.parseReader(reader).getAsJsonArray()) {
                    effects.put(effect.getAsString(), firstId + effects.size());
                }
            }
            return effects;
        }

        private void mapping(final String name, final Object value) throws ReflectiveOperationException {
            final var field = BedrockProtocol.MAPPINGS.getClass().getDeclaredField(name);
            field.setAccessible(true);
            if (!this.original.containsKey(field)) {
                this.original.put(field, field.get(BedrockProtocol.MAPPINGS));
            }
            field.set(BedrockProtocol.MAPPINGS, value);
        }

        private PacketWrapper receive(final int event, final int effect) throws Exception {
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_LONG.writePrimitive(input, 2);
                input.writeByte(event);
                BedrockTypes.VAR_INT.writePrimitive(input, effect);
                BedrockTypes.VAR_INT.writePrimitive(input, 1);
                input.writeBoolean(false);
                BedrockTypes.VAR_INT.writePrimitive(input, 1200);
                BedrockTypes.UNSIGNED_VAR_LONG.writePrimitive(input, 0);
                input.writeBoolean(false);
                final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.MOB_EFFECT, input, this.user);
                this.handler.handle(packet);
                assertFalse(input.isReadable());
                return packet;
            } finally {
                input.release();
            }
        }

        @Override
        public void close() throws IllegalAccessException {
            for (final var entry : this.original.entrySet()) {
                entry.getKey().set(BedrockProtocol.MAPPINGS, entry.getValue());
            }
        }
    }

}

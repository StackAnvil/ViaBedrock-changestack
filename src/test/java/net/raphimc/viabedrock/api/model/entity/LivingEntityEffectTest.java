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
package net.raphimc.viabedrock.api.model.entity;

import com.google.common.collect.HashBiMap;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.model.EntityEffect;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LivingEntityEffectTest {

    @Test
    void effectIconsRemainVisibleAndOnlyAddedEffectsBlendIn() throws ReflectiveOperationException {
        final var effects = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("javaEffects");
        final var translation = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("bedrockToJavaEffects");
        effects.setAccessible(true);
        translation.setAccessible(true);
        final Object oldEffects = effects.get(BedrockProtocol.MAPPINGS);
        final Object oldTranslation = translation.get(BedrockProtocol.MAPPINGS);
        try {
            effects.set(BedrockProtocol.MAPPINGS, HashBiMap.create(Map.of("minecraft:speed", 1)));
            translation.set(BedrockProtocol.MAPPINGS, Map.of("minecraft:speed", "minecraft:speed"));
            final var entity = new LivingEntity(null, 1, 2, "minecraft:player", 3, null, EntityTypes26_4.PLAYER);
            for (final boolean particles : new boolean[]{false, true}) {
                for (final boolean ambient : new boolean[]{false, true}) {
                    for (final boolean added : new boolean[]{false, true}) {
                        final var effect = new EntityEffect("minecraft:speed", 2, -1, particles, ambient);
                        final var packet = new PacketWrapperImpl(ClientboundPackets26_4.UPDATE_MOB_EFFECT, null, null);
                        entity.updateEffect(effect, packet, added);
                        // Only an added effect fades in (BLEND, 8); updates and replayed snapshots apply at once.
                        assertEquals((byte) (4 | (particles ? 2 : 0) | (ambient ? 1 : 0) | (added ? 8 : 0)), packet.get(Types.BYTE, 0));
                        assertEquals(-1, packet.get(Types.VAR_INT, 3));
                        assertSame(effect, entity.effects().get(effect.identifier()));
                    }
                }
            }
        } finally {
            effects.set(BedrockProtocol.MAPPINGS, oldEffects);
            translation.set(BedrockProtocol.MAPPINGS, oldTranslation);
        }
    }

}

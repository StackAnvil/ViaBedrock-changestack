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

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.generated.java.Attributes;
import net.raphimc.viabedrock.protocol.model.EntityAttribute;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

public class AbstractHorseEntity extends MobEntity {

    private static final Set<EntityTypes26_4> HORSE_FLAG_TYPES = EnumSet.of(EntityTypes26_4.HORSE, EntityTypes26_4.DONKEY,
            EntityTypes26_4.MULE, EntityTypes26_4.SKELETON_HORSE, EntityTypes26_4.ZOMBIE_HORSE);

    public AbstractHorseEntity(final UserConnection user, final long uniqueId, final long runtimeId, final String type, final int javaId, final UUID javaUuid, final EntityTypes26_4 javaType) {
        super(user, uniqueId, runtimeId, type, javaId, javaUuid, javaType);
    }

    /**
     * Bedrock predicts ridden movement only for actors with HorseFlag, and only while they are tamed and saddled.
     * Camels and llamas share the Java horse hierarchy but stay server-authoritative.
     */
    public boolean isClientPredicted() {
        final Set<ActorFlags> flags = this.entityFlags();
        return HORSE_FLAG_TYPES.contains(this.javaType()) && flags.contains(ActorFlags.TAMED) && flags.contains(ActorFlags.SADDLED);
    }

    @Override
    protected boolean translateAttribute(final EntityAttribute attribute, final PacketWrapper javaAttributes, final AtomicInteger attributeCount, final List<EntityData> javaEntityData) {
        if (attribute.name().equals("minecraft:horse.jump_strength")) {
            javaAttributes.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaEntityAttributes().get(Attributes.JUMP_STRENGTH)); // attribute id
            javaAttributes.write(Types.DOUBLE, (double) attribute.computeClampedValue()); // base value
            javaAttributes.write(Types.VAR_INT, 0); // modifier count
            attributeCount.incrementAndGet();
            return true;
        } else {
            return super.translateAttribute(attribute, javaAttributes, attributeCount, javaEntityData);
        }
    }

}

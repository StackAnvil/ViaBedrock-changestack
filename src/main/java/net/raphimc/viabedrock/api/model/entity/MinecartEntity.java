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
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;

import java.util.UUID;

/** Any minecart. Bedrock positions minecarts 0.35 blocks above their base, while Java uses the base. */
public final class MinecartEntity extends Entity {

    public MinecartEntity(final UserConnection user, final long uniqueId, final long runtimeId, final String type,
                          final int javaId, final UUID javaUuid, final EntityTypes26_4 javaType) {
        super(user, uniqueId, runtimeId, type, javaId, javaUuid, javaType);
    }

    public void prime() {
        if (!"minecraft:tnt_minecart".equals(this.type()) || this.entityFlags().contains(ActorFlags.IGNITED)) {
            return;
        }
        final EntityData fuse = this.entityData().get(ActorDataIds.FUSE_TIME);
        if (fuse != null && fuse.<Integer>value() >= 0) {
            return;
        }
        // Vanilla minecraft:on_prime activates minecraft:primed_tnt for four seconds.
        this.entityData().put(ActorDataIds.FUSE_TIME, new EntityData(ActorDataIds.FUSE_TIME.getValue(), EntityDataTypesBedrock.INT, 80));
        this.sendNativeActorSnapshot();
    }

    @Override
    public void tick() {
        super.tick();
        if (!"minecraft:tnt_minecart".equals(this.type())) {
            return;
        }
        final EntityData fuse = this.entityData().get(ActorDataIds.FUSE_TIME);
        // Keep late joins and other metadata updates current without sending a snapshot every tick.
        if (fuse != null && fuse.<Integer>value() > 0) {
            fuse.setValue(fuse.<Integer>value() - 1);
        }
    }

    @Override
    public float eyeOffset() {
        return 0.35F;
    }

}

/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.api.model.entity;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_3;

import java.util.UUID;

/** Any minecart. Bedrock positions minecarts 0.35 blocks above their base, while Java uses the base. */
public final class MinecartEntity extends Entity {

    public MinecartEntity(final UserConnection user, final long uniqueId, final long runtimeId, final String type,
                          final int javaId, final UUID javaUuid, final EntityTypes26_3 javaType) {
        super(user, uniqueId, runtimeId, type, javaId, javaUuid, javaType);
    }

    @Override
    public float eyeOffset() {
        return 0.35F;
    }

}

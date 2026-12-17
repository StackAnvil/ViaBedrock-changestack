/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock;

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.ViaManager;

import java.lang.reflect.Field;

public final class ViaManagerOverride implements AutoCloseable {

    private final Field manager;
    private final Object original;

    public ViaManagerOverride(final ViaManager replacement) throws ReflectiveOperationException {
        this.manager = Via.class.getDeclaredField("manager");
        this.manager.setAccessible(true);
        this.original = this.manager.get(null);
        this.manager.set(null, replacement);
    }

    @Override
    public void close() throws IllegalAccessException {
        this.manager.set(null, this.original);
    }

}

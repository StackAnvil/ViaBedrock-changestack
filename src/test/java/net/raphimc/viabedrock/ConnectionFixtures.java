/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock;

import com.viaversion.viaversion.api.connection.UserConnection;

import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public final class ConnectionFixtures {

    private ConnectionFixtures() {
    }

    public static void bindStorage(final UserConnection user, final Map<Class<?>, ?> storage) {
        when(user.get(any())).thenAnswer(call -> storage.get(call.getArgument(0)));
    }

    public static void mockMissingStorage(final UserConnection user, final Map<Class<?>, Object> storage) {
        when(user.get(any())).thenAnswer(call -> storage.computeIfAbsent(call.getArgument(0), key -> mock(key)));
    }

}

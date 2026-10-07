/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import net.raphimc.viabedrock.api.model.NativeContainerMessage;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;

/** Connection-local presentation sequencing, separate from inventory requests and revisions. */
public final class NativeContainerUiState implements StorableObject {

    private long sequence;

    public NativeContainerMessage prepare(final int menuId, final ContainerUi.Kind kind, final String conditionTitle,
                                         final ContainerUi ui) {
        if (kind == null || this.sequence == Long.MAX_VALUE) {
            return null;
        }
        final var program = ui.exportProgram(kind, conditionTitle);
        if (program == null) {
            return null;
        }
        try {
            final var message = new NativeContainerMessage(menuId, this.sequence + 1, kind, conditionTitle, program.toString());
            this.sequence++;
            return message;
        } catch (final IllegalArgumentException unsupported) {
            return null;
        }
    }

}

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
package net.raphimc.viabedrock.api.model.container;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;

/** Returns temporary inputs and the cursor before acknowledging a screen close. */
public abstract class InputContainer extends Container {

    private boolean closing;
    private boolean closeQueued;
    private Integer closingRequestId;

    protected InputContainer(final UserConnection user, final byte containerId, final ContainerType type,
                             final TextComponent title, final BlockPosition position, final int size,
                             final String... validBlockTags) {
        super(user, containerId, type, title, position, size, validBlockTags);
    }

    protected abstract int[] inputSlots();

    public boolean handleResponse(final int requestId, final boolean success) {
        if (this.closingRequestId != null && this.closingRequestId == requestId) {
            this.closingRequestId = null;
            if (success) {
                this.queueClose();
            } else {
                BedrockProtocol.kickForIllegalState(this.user, "Container items could not be returned. Reconnect to synchronize your inventory.");
            }
            return false;
        }
        if (this.closing && !success) {
            this.closeQueued = false; // A rejected request clears the interaction queue.
            this.queueClose();
        }
        return false;
    }

    public void beginClose() {
        // A close the interaction queue refused, such as one forced during a deferred drag close, resumes here.
        if (this.closing && (this.closeQueued || this.closingRequestId != null
                || this.user.get(InventoryTracker.class).getCurrentContainer() != this)) {
            return;
        }
        this.closing = true;
        final InventoryRequestTracker requests = this.user.get(InventoryRequestTracker.class);
        requests.clearQueuedScreenInteractions();
        if (requests.hasPending() || requests.isWaitingForLegacyOffhand()) {
            this.queueClose();
        } else {
            this.handleClose();
        }
    }

    private void queueClose() {
        if (!this.closeQueued) {
            this.closeQueued = this.user.get(InventoryRequestTracker.class).queueContainerClose(this);
        }
    }

    public boolean handleClose() {
        this.closeQueued = false;
        final InventoryTracker inventory = this.user.get(InventoryTracker.class);
        final int[] inputs = this.inputSlots();
        for (int index = 0; index <= inputs.length; index++) {
            final Container source = index == inputs.length ? inventory.getHudContainer() : this;
            final int slot = index == inputs.length ? 0 : inputs[index];
            final BedrockItem item = source.getItem(slot);
            if (item.isEmpty()) {
                continue;
            }
            final ItemStackRequestInfo request = this.returnToInventory(source, slot);
            if (request != null) {
                this.closingRequestId = request.requestId();
            }
            return true;
        }
        inventory.markPendingClose(this);
        PacketFactory.sendBedrockContainerClose(this.user, this.containerId, ContainerType.NONE);
        return true;
    }

    public boolean isClosing() {
        return this.closing;
    }

}

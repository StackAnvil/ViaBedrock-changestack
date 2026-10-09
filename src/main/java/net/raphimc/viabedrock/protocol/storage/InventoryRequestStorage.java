/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2025 RK_01/RaphiMC and contributors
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
package net.raphimc.viabedrock.protocol.storage;

import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerID;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;

import java.util.ArrayList;
import java.util.List;

public final class InventoryRequestStorage {

    private final ItemStackRequestInfo requestInfo;
    private final int javaRevision;
    private final Container prevCursorContainer;
    private final List<Container> prevContainers;
    private Prediction prediction;

    public InventoryRequestStorage(final ItemStackRequestInfo requestInfo, final int javaRevision,
                                   final Container prevCursorContainer, final List<Container> prevContainers) {
        this.requestInfo = requestInfo;
        this.javaRevision = javaRevision;
        this.prevCursorContainer = prevCursorContainer;
        this.prevContainers = List.copyOf(prevContainers);
    }

    public ItemStackRequestInfo requestInfo() {
        return this.requestInfo;
    }

    public int javaRevision() {
        return this.javaRevision;
    }

    public Container prevCursorContainer() {
        return this.prevCursorContainer;
    }

    public List<Container> prevContainers() {
        return this.prevContainers;
    }

    public void capturePrediction(final InventoryTracker tracker) {
        if (this.prediction != null) {
            throw new IllegalStateException("Inventory request prediction was already captured");
        }
        final List<Container> containers = new ArrayList<>(this.prevContainers.size());
        for (final Container previous : this.prevContainers) {
            Container current = resolveSnapshotContainer(tracker, previous);
            if (current == null) {
                throw new IllegalStateException("Inventory request container is no longer available");
            }
            // Open player windows share the permanent inventory, which receives named responses.
            if (current instanceof InventoryContainer) {
                current = tracker.getInventoryContainer();
            }
            containers.add(current.copy());
        }
        this.prediction = new Prediction(tracker.getHudContainer().copy(), List.copyOf(containers));
    }

    public BedrockItem predictedItem(final Container target, final int slot) {
        if (this.prediction == null) {
            throw new IllegalStateException("Inventory request prediction has not been captured");
        }
        if (this.prediction.cursor().containerId() == target.containerId()) {
            return this.prediction.cursor().getItem(slot);
        }
        for (final Container container : this.prediction.containers()) {
            if (container.containerId() == target.containerId()
                    && container.getFullContainerName(slot).equals(target.getFullContainerName(slot))) {
                return container.getItem(slot);
            }
        }
        return null;
    }

    static Container resolveSnapshotContainer(final InventoryTracker tracker, final Container snapshot) {
        Container current = tracker.getContainerClientbound(snapshot.containerId(), null, null);
        if (current == null && snapshot.containerId() == ContainerID.CONTAINER_ID_REGISTRY.getValue()) {
            current = tracker.getContainerFromName(snapshot.getFullContainerName(0), 0);
        }
        return current;
    }

    private record Prediction(Container cursor, List<Container> containers) { }

}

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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import net.raphimc.viabedrock.api.resourcepack.http.ConvertedResourcePackCache;

import java.util.UUID;

/**
 * The converted packs that Java applies when the join starts. Java's pack manager reloads once for all packs whose
 * downloads finished before it starts, so the base waits for the block supplement, which needs START_GAME, and for the
 * native payload that is still being prepared.
 */
public final class JavaResourcePackBatch implements StorableObject {

    private final ResourcePackStorage storage;
    private final Push base;
    private boolean payloadPending;
    private Push payload;
    private boolean supplementKnown;
    private Push supplement;
    private boolean published;

    public JavaResourcePackBatch(final ResourcePackStorage storage, final Push base) {
        this.storage = storage;
        this.base = base;
    }

    public ResourcePackStorage storage() {
        return this.storage;
    }

    public Push base() {
        return this.base;
    }

    public void expectNativePayload() {
        this.payloadPending = !this.published;
    }

    /** Adds the prepared payload, or null after a failed preparation. Returns false once the batch was published. */
    public boolean addNativePayload(final Push payload) {
        if (this.published) {
            return false;
        }
        this.payloadPending = false;
        this.payload = payload;
        return true;
    }

    /** Sets the block supplement once START_GAME defined the blocks, or null when no block needs one. */
    public void setSupplement(final Push supplement) {
        this.supplementKnown = true;
        this.supplement = supplement;
    }

    /** Returns the base, supplement and payload to push together, or null while one of them is still pending. */
    public Packs takeReady() {
        if (this.published || !this.supplementKnown || this.payloadPending) {
            return null;
        }
        this.published = true;
        return new Packs(this.base, this.supplement, this.payload);
    }

    public record Push(ConvertedResourcePackCache.Pack pack, UUID token) {
    }

    public record Packs(Push base, Push supplement, Push nativePayload) {
    }

}

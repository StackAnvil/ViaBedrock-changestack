/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.rewriter.resourcepack;

import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.rewriter.ResourcePackRewriter;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class NativeEffectsResourceRewriter implements ResourcePackRewriter.Rewriter {

    @Override
    public void submitTasks(final ResourcePackStorage storage, final Consumer<Supplier<Content>> submitter) {
        // The archive depends only on the accepted stack, so the custom-block conversion reuses the first result.
        submitter.accept(() -> storage.getConversionStages().get(NativeActorLibrary.PATH,
                () -> archive(NativeActorLibrary.PATH, () -> NativeActorLibrary.encode(storage.getBaseGameVersion(), storage.getPackStackBottomToTop(), storage::isServerPack))));
    }

    private static Content archive(final String path, final Encoder encoder) {
        final Content result = new InMemoryContent();
        try {
            result.putStored(path, encoder.encode());
        } catch (final IOException invalid) {
            throw new UncheckedIOException(invalid);
        }
        return result;
    }

    @FunctionalInterface
    private interface Encoder {
        byte[] encode() throws IOException;
    }

}

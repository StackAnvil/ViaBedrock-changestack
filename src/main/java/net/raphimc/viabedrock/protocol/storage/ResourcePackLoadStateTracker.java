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

import net.pistonmaster.stackanvil.packs.PackSession;

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.StoredObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import net.pistonmaster.cubeconverter.resource.PackManifest;
import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.pistonmaster.stackanvil.packconversion.ResourcePackExecutor;
import net.raphimc.viabedrock.api.resourcepack.content.ZipContent;
import net.raphimc.viabedrock.api.resourcepack.http.BedrockPackDownloader;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PackType;
import net.raphimc.viabedrock.protocol.packet.ResourcePackClientResponse;
import net.raphimc.viabedrock.protocol.provider.BuiltinResourcePackProvider;
import net.raphimc.viabedrock.protocol.provider.ResourcePackDownloadProvider;
import net.raphimc.viabedrock.protocol.provider.ResourcePackProvider;

import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.Level;
import java.util.function.Supplier;
import java.util.function.BiConsumer;

public class ResourcePackLoadStateTracker extends StoredObject {

    private final Map<PackManifest.Id, Info> requests = new HashMap<>();
    private final Map<PackManifest.Id, ResourcePack> resourcePacks = new ConcurrentHashMap<>();
    private final Set<PackManifest.Id> remoteResourcePacks = ConcurrentHashMap.newKeySet();
    private final Set<PackManifest.Id> nonResourceDownloads = ConcurrentHashMap.newKeySet();
    private final PackSession<PackManifest.Id> session;
    private final ExecutorService executor = new ForkJoinPool(Runtime.getRuntime().availableProcessors(), pool -> {
        final ForkJoinWorkerThread thread = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);
        thread.setName("ViaBedrock ResourcePack Executor");
        return thread;
    }, null, true);
    private volatile boolean builtinRequested;
    private ResourcePackExecutor downloadPreparationExecutor;
    private ResourcePackExecutor preparationExecutor;

    public ResourcePackLoadStateTracker(final UserConnection user, final ResourcePackLoadStateTracker.Info[] infos) {
        super(user);
        for (Info info : infos) {
            this.requests.put(info.key(), info);
        }
        this.session = new PackSession<>(this.requests.keySet());
    }

    public Info getRequest(final PackManifest.Id key) {
        return this.requests.get(key);
    }

    public void acceptDownload(final PackType type, final ResourcePack resourcePack) {
        if (type == PackType.Resources) {
            this.addRemoteResourcePack(resourcePack);
        } else if (this.requests.containsKey(resourcePack.key())) {
            // A completed transfer can satisfy INFO without providing a resource for STACK.
            this.nonResourceDownloads.add(resourcePack.key());
            this.finishRequest(resourcePack.key());
        }
    }

    public void addRemoteResourcePack(final ResourcePack resourcePack) {
        // Persist all downloads during stack preparation, away from the event loop.
        this.remoteResourcePacks.add(resourcePack.key());
        this.addLocalResourcePack(resourcePack);
    }

    /** Preserve source-cache coverage for downloaded INFO packs even when STACK does not select them. */
    public void saveRemoteResourcePacks() {
        final List<ResourcePack> downloaded = this.remoteResourcePacks.stream().map(this.resourcePacks::get).filter(Objects::nonNull).toList();
        saveRemoteResourcePacks(downloaded, this.requests, Via.getManager().getProviders().get(ResourcePackProvider.class),
                (pack, error) -> ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to save resource pack: " + pack.key(), error));
    }

    static void saveRemoteResourcePacks(final Collection<ResourcePack> downloaded, final Map<PackManifest.Id, Info> requests,
                                        final ResourcePackProvider provider, final BiConsumer<ResourcePack, Throwable> failed) {
        for (final ResourcePack pack : downloaded) {
            try {
                final Info info = requests.get(pack.key());
                provider.save(pack, info != null ? info.cacheIdentity() : null);
            } catch (final Throwable error) {
                failed.accept(pack, error);
            }
        }
    }

    public void addLocalResourcePack(final ResourcePack resourcePack) {
        this.resourcePacks.put(resourcePack.key(), resourcePack);
        this.finishRequest(resourcePack.key());
    }

    private void finishRequest(final PackManifest.Id key) {
        if (this.session.accept(key)) {
            ViaBedrock.getPlatform().getLogger().log(Level.INFO, "Finished processing requested resource packs");
            this.session.finish();
        }
    }

    /** Lists the offered packs that a download would fetch, leaving out built-in and cached packs. */
    public ResourcePackDownloadProvider.Offer downloadOffer(final boolean serverRequired, final ResourcePackDownloadProvider.Pack[] offered) {
        final ResourcePackProvider cache = Via.getManager().getProviders().get(ResourcePackProvider.class);
        final List<ResourcePackDownloadProvider.Pack> downloads = new ArrayList<>();
        for (final ResourcePackDownloadProvider.Pack pack : offered) {
            final Info info = this.requests.get(pack.key());
            if (info != null && !BedrockProtocol.MAPPINGS.getBedrockResourcePacks().containsKey(pack.key()) && !cache.has(pack.key(), info.cacheIdentity())) {
                downloads.add(pack);
            }
        }
        return new ResourcePackDownloadProvider.Offer(serverRequired, downloads);
    }

    /** Drops requests before loading starts. STACK may still select them, which loads only a cached copy. */
    public void skipRequests(final Collection<PackManifest.Id> keys) {
        if (this.builtinRequested) {
            throw new IllegalStateException("Resource pack loading already started");
        }
        for (final PackManifest.Id key : keys) {
            if (this.requests.remove(key) != null) {
                this.session.skip(key);
            }
        }
    }

    public ResourcePack getResourcePack(final PackManifest.Id key) {
        return this.resourcePacks.get(key);
    }

    public CompletableFuture<Void> loadRequestedResourcePacks() {
        this.builtinRequested = true;
        if (this.requests.isEmpty()) {
            this.session.finish();
            return this.loadedFuture();
        }
        final List<Callable<Void>> asyncTasks = new ArrayList<>();
        final List<PackManifest.Id> downloadList = Collections.synchronizedList(new ArrayList<>());
        for (Info info : this.requests.values()) {
            if (BedrockProtocol.MAPPINGS.getBedrockResourcePacks().containsKey(info.key())) {
                this.addLocalResourcePack(BedrockProtocol.MAPPINGS.getBedrockResourcePacks().get(info.key()));
            } else if (Via.getManager().getProviders().get(ResourcePackProvider.class).has(info.key(), info.cacheIdentity())) {
                asyncTasks.add(() -> {
                    try {
                        this.addLocalResourcePack(Via.getManager().getProviders().get(ResourcePackProvider.class).load(info.key(), info.cacheIdentity()));
                    } catch (final Throwable e) {
                        if (!(e.getCause() instanceof InterruptedException)) {
                            ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to load resource pack: " + info.key(), e);
                            downloadList.add(info.key());
                        }
                    }
                    return null;
                });
            } else if (info.httpUrl() != null) {
                asyncTasks.add(() -> {
                    try {
                        final BedrockPackDownloader downloader = new BedrockPackDownloader(info.httpUrl());
                        final ResourcePackDownloadTracker downloads = this.user().get(ResourcePackDownloadTracker.class);
                        try (var reservation = downloads.new HttpReservation()) {
                            final byte[] data = downloader.download(reservation::reserve);
                            this.addRemoteResourcePack(new ResourcePack(new ZipContent(data)));
                            reservation.commit();
                        }
                    } catch (final Throwable e) {
                        if (!(e.getCause() instanceof InterruptedException)) {
                            ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to download resource pack: " + info.key(), e);
                            downloadList.add(info.key());
                        }
                    }
                    return null;
                });
            } else {
                downloadList.add(info.key());
            }
        }
        CompletableFuture.runAsync(() -> {
            try {
                for (Future<Void> future : this.executor.invokeAll(asyncTasks, 2, TimeUnit.MINUTES)) {
                    future.get();
                }
            } catch (final InterruptedException ignored) {
            } catch (final ExecutionException e) {
                throw new RuntimeException(e);
            }
        }, this.executor).thenRun(() -> {
            if (this.hasEmptyStack()) {
                return;
            }
            if (!downloadList.isEmpty()) {
                ViaBedrock.getPlatform().getLogger().log(Level.INFO, "Downloading " + downloadList.size() + " resource packs over the game protocol");
                final PacketWrapper resourcePackClientResponse = PacketWrapper.create(ServerboundBedrockPackets.RESOURCE_PACK_CLIENT_RESPONSE, this.user());
                ResourcePackClientResponse.writeDownloading(resourcePackClientResponse, downloadList.stream().map(PackManifest.Id::toString).toArray(String[]::new));
                resourcePackClientResponse.scheduleSendToServer(BedrockProtocol.class);
            } else {
                this.session.finish();
            }
        }).exceptionally(e -> {
            this.session.fail(e);
            return null;
        });
        return this.loadedFuture();
    }

    public boolean selectsNonResourceDownload(final PackManifest.Id[] keys) {
        for (PackManifest.Id key : keys) {
            if (this.nonResourceDownloads.contains(key) && !this.resourcePacks.containsKey(key)) {
                return true;
            }
        }
        return false;
    }

    public void loadUnrequestedResourcePacks(final PackManifest.Id[] keys) {
        for (PackManifest.Id key : keys) {
            if (this.resourcePacks.containsKey(key)) {
                continue;
            }
            if (BedrockProtocol.MAPPINGS.getBedrockResourcePacks().containsKey(key)) {
                this.resourcePacks.put(key, BedrockProtocol.MAPPINGS.getBedrockResourcePacks().get(key));
            } else {
                try {
                    this.resourcePacks.put(key, Via.getManager().getProviders().get(ResourcePackProvider.class).loadAny(key));
                } catch (final Throwable e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.FINE, "No cached resource pack for: " + key, e);
                }
            }
        }
    }

    public void failLoading(final Throwable error) {
        this.session.fail(error);
    }

    public CompletableFuture<Void> loadedFuture() {
        return this.session.loadedFuture();
    }

    public List<ResourcePack> loadBuiltinResourcePacks(final BaseGameVersion version) {
        if (!this.builtinRequested) {
            return List.of();
        }
        try {
            return Via.getManager().getProviders().get(BuiltinResourcePackProvider.class).load(this.user(), version);
        } catch (final Exception error) {
            throw new CompletionException("Failed to load built-in resources", error);
        }
    }

    public void markStackReceived(final boolean hasSelectedPacks) {
        this.session.markStackReceived(hasSelectedPacks);
    }

    public boolean hasReceivedStack() {
        return this.session.hasReceivedStack();
    }

    public boolean hasEmptyStack() {
        return this.session.hasEmptyStack();
    }

    /** Used when resource-pack translation has no HTTP server to own preparation workers. */
    public CompletableFuture<ResourcePack> prepareDownload(final Supplier<ResourcePack> work) {
        if (this.downloadPreparationExecutor == null) {
            this.downloadPreparationExecutor = new ResourcePackExecutor(1, 1, "ViaBedrock Resource Pack Download Preparation");
        }
        return this.downloadPreparationExecutor.submit(work);
    }

    public <T> CompletableFuture<T> prepareStack(final Supplier<T> work) {
        if (this.preparationExecutor == null) {
            this.preparationExecutor = new ResourcePackExecutor(1, 1, "ViaBedrock Resource Pack Preparation");
        }
        return this.preparationExecutor.submit(work);
    }

    @Override
    public void onRemove() {
        this.executor.shutdownNow();
        if (this.downloadPreparationExecutor != null) {
            this.downloadPreparationExecutor.stop();
        }
        if (this.preparationExecutor != null) {
            this.preparationExecutor.stop();
        }
    }

    public record Info(PackManifest.Id key, byte[] contentKey, String contentId, URL httpUrl) {

        public String cacheIdentity() {
            if (this.contentId.isEmpty()) {
                return null;
            }
            try {
                final MessageDigest digest = MessageDigest.getInstance("SHA-256");
                return this.contentId + ':' + HexFormat.of().formatHex(digest.digest(this.contentKey));
            } catch (final NoSuchAlgorithmException e) {
                throw new IllegalStateException("SHA-256 is not available", e);
            }
        }

    }

}

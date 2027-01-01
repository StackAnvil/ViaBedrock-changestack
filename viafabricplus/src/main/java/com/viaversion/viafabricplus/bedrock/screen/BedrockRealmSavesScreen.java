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
package com.viaversion.viafabricplus.bedrock.screen;

import static net.pistonmaster.stackanvil.realms.BedrockRealmData.*;

import net.pistonmaster.stackanvil.realms.BedrockRealmData;
import net.pistonmaster.stackanvil.realms.BedrockRealmHubService;
import com.viaversion.viafabricplus.bedrock.features.realms.BedrockRealmsError;

import net.minecraft.client.Minecraft;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

final class BedrockRealmSavesScreen extends BedrockRealmPanelScreen {

    private final BedrockRealmHubService service;
    private final Predicate<String> can;
    private final int slot;
    private final Runnable changed;
    @Nullable
    private Long currentSize;
    private boolean sizeLoading;
    private BedrockRealmData.Saves saves = new BedrockRealmData.Saves(List.of(), 0, 0);

    BedrockRealmSavesScreen(
            final BedrockRealmHubService service,
            final int slot,
            final Predicate<String> can,
            final Runnable changed) {
        super("World saves");
        this.service = service;
        this.slot = slot;
        this.can = can;
        this.changed = changed;
        this.global(new Control("Save current world", false, () -> this.save(null)));
    }

    @Override
    protected CompletableFuture<List<Row>> fetch() {
        this.loadCurrentSize();
        return this.service
                .backups(this.slot)
                .thenApply(
                        response -> {
                            this.saves = saves(response);
                            final List<Row> rows = new ArrayList<>();
                            rows.add(
                                    this.row(
                                            "storage",
                                            "Save storage",
                                            size(this.saves.used())
                                                    + " of "
                                                    + size(this.saves.total())));
                            for (final var backup : this.saves.backups()) {
                                rows.add(
                                        this.row(
                                                backup.id(),
                                                backup.name().isBlank()
                                                        ? (backup.automatic()
                                                                ? "Automatic save"
                                                                : "Manual save")
                                                        : backup.name(),
                                                backup.date()
                                                        + " · "
                                                        + size(backup.size())
                                                        + " expanded · "
                                                        + size(backup.compressedSize())
                                                        + " stored"
                                                        + (backup.automatic()
                                                                ? " · Automatic"
                                                                : " · Manual"),
                                                new Control(
                                                        "Restore",
                                                        this.can.test("world:restore"),
                                                        () ->
                                                                this.confirm(
                                                                        "Restore this save?",
                                                                        "The active Realm world will be replaced with this save.",
                                                                        () ->
                                                                                this.service
                                                                                        .restoreBackup(
                                                                                                this
                                                                                                        .slot,
                                                                                                backup
                                                                                                        .id()),
                                                                        this.changed)),
                                                new Control(
                                                        backup.automatic()
                                                                ? "Save a copy"
                                                                : "Rename",
                                                        this.can.test("world:save_backup"),
                                                        () -> {
                                                            if (backup.automatic()) {
                                                                this.save(backup);
                                                            } else {
                                                                this.rename(backup);
                                                            }
                                                        }),
                                                new Control(
                                                        "Manage",
                                                        this.can.test("world:list_backups"),
                                                        () ->
                                                                new BackupScreen(backup)
                                                                        .open(this))));
                            }
                            return List.copyOf(rows);
                        });
    }

    private void loadCurrentSize() {
        if (this.sizeLoading || !this.can.test("world:save_backup")) {
            return;
        }
        this.sizeLoading = true;
        this.global(new Control("Checking world size...", false, () -> this.save(null)));
        this.service
                .currentWorldSize(this.slot)
                .whenComplete(
                        (size, error) ->
                                Minecraft.getInstance()
                                        .execute(
                                                () -> {
                                                    this.sizeLoading = false;
                                                    this.currentSize = error == null ? size : null;
                                                    if (error != null) {
                                                        showToast(
                                                                BedrockRealmsError.describe(error));
                                                    }
                                                    this.global(
                                                            new Control(
                                                                    "Save current world"
                                                                            + (size == null
                                                                                    ? ""
                                                                                    : " ("
                                                                                            + BedrockRealmData
                                                                                                    .size(
                                                                                                            size)
                                                                                            + ")"),
                                                                    this.currentSize != null
                                                                            && this.can.test(
                                                                                    "world:save_backup"),
                                                                    () -> this.save(null)));
                                                }));
    }

    private void rename(final BedrockRealmData.Backup backup) {
        new BedrockRealmValueScreen(
                        "Rename save",
                        backup.name(),
                        "Enter a save name",
                        32,
                        name -> !name.isBlank(),
                        name -> this.service.renameBackup(this.slot, backup.id(), name),
                        () -> {
                            this.changed.run();
                            this.reload();
                        })
                .open(this);
    }

    private void save(final BedrockRealmData.Backup source) {
        new ReplaceSavesScreen(source).open(this);
    }

    private final class BackupScreen extends BedrockRealmPanelScreen {
        private final BedrockRealmData.Backup backup;

        BackupScreen(final BedrockRealmData.Backup backup) {
            super("Manage save");
            this.backup = backup;
        }

        @Override
        protected CompletableFuture<List<Row>> fetch() {
            return CompletableFuture.completedFuture(
                    List.of(
                            this.row(
                                    "download",
                                    "Download save",
                                    this.backup.date(),
                                    new Control(
                                            "Download",
                                            BedrockRealmSavesScreen.this.can.test("world:download"),
                                            () ->
                                                    BedrockRealmWorldScreen.download(
                                                            this,
                                                            () ->
                                                                    BedrockRealmSavesScreen.this
                                                                            .service.downloadBackup(
                                                                            BedrockRealmSavesScreen
                                                                                    .this
                                                                                    .slot,
                                                                            this.backup.id()),
                                                            BedrockRealmSavesScreen.this.slot))),
                            this.row(
                                    "delete",
                                    "Delete save",
                                    "This save will be permanently removed.",
                                    new Control(
                                            "Delete",
                                            BedrockRealmSavesScreen.this.can.test(
                                                    "world:delete_backup"),
                                            () ->
                                                    this.confirm(
                                                            "Delete this save?",
                                                            "This save will be permanently removed.",
                                                            () ->
                                                                    BedrockRealmSavesScreen.this
                                                                            .service.deleteBackup(
                                                                            BedrockRealmSavesScreen
                                                                                    .this
                                                                                    .slot,
                                                                            this.backup.id()),
                                                            () -> {
                                                                BedrockRealmSavesScreen.this.changed
                                                                        .run();
                                                                this.onClose();
                                                                BedrockRealmSavesScreen.this
                                                                        .reload();
                                                            })))));
        }
    }

    private final class ReplaceSavesScreen extends BedrockRealmPanelScreen {
        private final Set<String> replacements = new HashSet<>();
        private final BedrockRealmData.Backup source;

        ReplaceSavesScreen(final BedrockRealmData.Backup source) {
            super("Save world");
            this.source = source;
            this.global(new Control("Continue", false, this::name));
        }

        @Override
        protected CompletableFuture<List<Row>> fetch() {
            final List<Row> rows = new ArrayList<>();
            final long size = this.saveSize();
            final boolean fits = BedrockRealmSavesScreen.this.saves.fits(size, this.replacements);
            this.global(new Control("Continue", fits, this::name));
            rows.add(
                    this.row(
                            "info",
                            "Save size: " + BedrockRealmData.size(size),
                            fits
                                    ? "There is enough space. Continue to name your save."
                                    : "Select manual saves to replace to free enough storage."));
            for (final var backup : BedrockRealmSavesScreen.this.saves.backups()) {
                if (backup.automatic()
                        || this.source != null && this.source.id().equals(backup.id())) {
                    continue;
                }
                rows.add(
                        this.row(
                                backup.id(),
                                backup.name().isBlank() ? backup.date() : backup.name(),
                                this.replacements.contains(backup.id())
                                        ? "Will be replaced"
                                        : "Keep save",
                                new Control(
                                        "Select or keep",
                                        true,
                                        () -> {
                                            if (!this.replacements.remove(backup.id())) {
                                                this.replacements.add(backup.id());
                                            }
                                            this.reload();
                                        })));
            }
            return CompletableFuture.completedFuture(List.copyOf(rows));
        }

        private long saveSize() {
            return this.source != null
                    ? this.source.size()
                    : BedrockRealmSavesScreen.this.currentSize == null
                            ? -1
                            : BedrockRealmSavesScreen.this.currentSize;
        }

        private void name() {
            if (!BedrockRealmSavesScreen.this.saves.fits(this.saveSize(), this.replacements)) {
                return;
            }
            new BedrockRealmValueScreen(
                            "Save world",
                            this.source == null ? "" : this.source.name(),
                            "Enter a name for this save",
                            32,
                            name -> !name.isBlank(),
                            name ->
                                    this.source == null
                                            ? BedrockRealmSavesScreen.this.service.saveBackup(
                                                    BedrockRealmSavesScreen.this.slot,
                                                    name,
                                                    Set.copyOf(this.replacements))
                                            : BedrockRealmSavesScreen.this.service
                                                    .saveAutomaticBackup(
                                                            BedrockRealmSavesScreen.this.slot,
                                                            this.source.id(),
                                                            name,
                                                            Set.copyOf(this.replacements)),
                            () -> {
                                BedrockRealmSavesScreen.this.changed.run();
                                BedrockRealmSavesScreen.this.reload();
                                this.onClose();
                            })
                    .open(this);
        }
    }

}

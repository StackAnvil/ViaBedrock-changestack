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
package com.viaversion.viafabricplus.bedrock.diagnostics;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.sun.management.OperatingSystemMXBean;
import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

/**
 * Saves the last minute of client performance to a local file that a player can attach to a bug report. Recording
 * reads timers and JVM counters once per frame. Nothing is uploaded, and the report holds no chat, account names,
 * server addresses or packets.
 */
public final class PerformanceReports {

    public static final KeyMapping KEY = new KeyMapping("key.viafabricplus-bedrock.performance_report",
        InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC);
    private static final int WINDOW_SECONDS = 60;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss");
    private static final OperatingSystemMXBean OS = (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
    private static final MemoryMXBean MEMORY = ManagementFactory.getMemoryMXBean();
    private static final PerformanceHistory HISTORY = new PerformanceHistory(WINDOW_SECONDS);
    private static Class<?> screen;
    private static Class<?> overlay;
    private static long overlayStarted;
    private static String lastSaved;

    private PerformanceReports() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (KEY.consumeClick()) {
                save(client, false);
            }
        });
        ClientPlayConnectionEvents.INIT.register((_, _) -> event("connection", "connecting"));
        ClientPlayConnectionEvents.JOIN.register((_, _, _) -> event("connection", "joined"));
        ClientPlayConnectionEvents.DISCONNECT.register((_, _) -> event("connection", "disconnected"));
    }

    /** Called on the render thread after each frame. */
    public static void frame(final Minecraft client) {
        final long now = System.currentTimeMillis();
        HISTORY.frame(System.nanoTime(), now, PerformanceReports::counters);
        final var currentScreen = client.gui.screen() == null ? null : client.gui.screen().getClass();
        if (currentScreen != screen) {
            screen = currentScreen;
            HISTORY.event(now, "screen", name(currentScreen));
        }
        final var currentOverlay = client.gui.overlay() == null ? null : client.gui.overlay().getClass();
        if (currentOverlay != overlay) {
            if (overlay != null) {
                HISTORY.event(now, "overlay_closed", name(overlay) + " after " + (now - overlayStarted) + " ms");
            }
            if (currentOverlay != null) {
                HISTORY.event(now, "overlay", name(currentOverlay));
            }
            overlay = currentOverlay;
            overlayStarted = now;
        }
    }

    /** The settings entry text: the last saved file, or the action. */
    public static Component settingValue() {
        return lastSaved == null ? Component.translatable("bedrock_settings.viafabricplus.performance_report.save")
            : Component.literal(lastSaved);
    }

    /** Saves a report; from the settings screen, also opens its folder so the file is easy to attach. */
    public static void save(final Minecraft client, final boolean openFolder) {
        final Path directory = client.gameDirectory.toPath().resolve("performance-reports");
        final String fileName = "performance-" + LocalDateTime.now().format(FILE_TIME) + ".json";
        try {
            Files.createDirectories(directory);
            Files.writeString(directory.resolve(fileName), GSON.toJson(report(client)), StandardCharsets.UTF_8);
            lastSaved = fileName;
            SystemToast.addOrUpdate(client.gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                Component.translatable("bedrock_settings.viafabricplus.performance_report.saved"), Component.literal(fileName));
            if (openFolder) {
                Blaze3D.openPath(directory);
            }
        } catch (final IOException | RuntimeException error) {
            ViaFabricPlusBedrock.impl().logger().warn("Could not save the performance report", error);
            SystemToast.addOrUpdate(client.gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                Component.translatable("bedrock_settings.viafabricplus.performance_report.failed"), Component.literal(error.getClass().getSimpleName()));
        }
    }

    private static void event(final String kind, final String detail) {
        Minecraft.getInstance().execute(() -> HISTORY.event(System.currentTimeMillis(), kind, detail));
    }

    private static JsonObject report(final Minecraft client) {
        final JsonObject report = new JsonObject();
        report.addProperty("format", 1);
        report.addProperty("savedAt", Instant.now().toString());
        report.addProperty("windowSeconds", WINDOW_SECONDS);
        report.add("environment", environment(client));
        report.add("seconds", GSON.toJsonTree(HISTORY.seconds()));
        report.add("slowFrames", GSON.toJsonTree(HISTORY.slowFrames()));
        report.add("events", GSON.toJsonTree(HISTORY.events()));
        return report;
    }

    private static JsonObject environment(final Minecraft client) {
        final JsonObject environment = new JsonObject();
        environment.addProperty("minecraft", SharedConstants.getCurrentVersion().name());
        environment.addProperty("targetVersion", ViaFabricPlus.api().targetVersion().getName());
        environment.addProperty("inWorld", client.level != null);
        environment.addProperty("java", System.getProperty("java.vendor") + " " + System.getProperty("java.version"));
        environment.addProperty("os", System.getProperty("os.name") + " " + System.getProperty("os.version") + " " + System.getProperty("os.arch"));
        environment.addProperty("cpuThreads", Runtime.getRuntime().availableProcessors());
        environment.addProperty("systemMemoryMb", OS.getTotalMemorySize() >> 20);
        environment.addProperty("maxHeapMb", Runtime.getRuntime().maxMemory() >> 20);
        final var device = RenderSystem.tryGetDevice();
        if (device != null) {
            final var info = device.getDeviceInfo();
            environment.addProperty("gpu", info.vendorName() + " " + info.name());
            environment.addProperty("gpuDriver", info.driverInfo());
            environment.addProperty("graphicsBackend", info.backendName());
        }
        final var window = client.getWindow();
        environment.addProperty("window", window.getWidth() + "x" + window.getHeight());
        environment.addProperty("guiScale", window.getGuiScale());
        environment.addProperty("renderDistance", client.options.renderDistance().get());
        environment.addProperty("framerateLimit", client.options.framerateLimit().get());
        environment.addProperty("vsync", client.options.enableVsync().get());
        environment.addProperty("graphicsPreset", String.valueOf(client.options.graphicsPreset().get()));
        final JsonArray mods = new JsonArray();
        FabricLoader.getInstance().getAllMods().stream()
            .filter(mod -> mod.getContainingMod().isEmpty())
            .map(mod -> mod.getMetadata().getId() + " " + mod.getMetadata().getVersion().getFriendlyString())
            .sorted(Comparator.naturalOrder())
            .forEach(mods::add);
        environment.add("mods", mods);
        return environment;
    }

    private static PerformanceHistory.Counters counters() {
        long collections = 0;
        long millis = 0;
        for (final GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
            collections += Math.max(0, bean.getCollectionCount());
            millis += Math.max(0, bean.getCollectionTime());
        }
        final var heap = MEMORY.getHeapMemoryUsage();
        return new PerformanceHistory.Counters(OS.getProcessCpuTime(), collections, millis, heap.getUsed(), heap.getCommitted());
    }

    private static String name(final Class<?> type) {
        return type == null ? "none" : type.getSimpleName();
    }

}

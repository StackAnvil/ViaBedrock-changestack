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
package com.viaversion.viafabricplus.bedrock.appearance;

import net.pistonmaster.stackanvil.persona.AppearanceFiles;

import net.pistonmaster.stackanvil.persona.PersonaModel;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.function.Function;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import net.raphimc.viabedrock.protocol.model.SkinData;
import net.raphimc.viabedrock.protocol.model.SkinData.AnimationData;

/** Stores the selected classic appearance separately for each Bedrock account. */
public final class BedrockAppearanceStore {

    private static final String METADATA = "appearance.json";
    private static final String CUSTOM_SKIN = "skin.png";
    private static final String CLASSIC_APPEARANCE = "classic-model.json";
    private static final String CLASSIC_CAPE = "classic-cape.png";
    private static final String PERSONA_ATLAS = "persona-atlas.png";
    private static final String PERSONA_MODEL = "persona-model.json";
    private static final String CAPE = "cape.png";
    private static final String SAVED_SKINS = "saved";
    private static final String SAVED_SKIN = "saved.json";
    /** Files that make up the custom skin slot. A saved skin keeps a copy of each present file. */
    private static final List<String> CUSTOM_FILES = List.of(CUSTOM_SKIN, CLASSIC_APPEARANCE, CLASSIC_CAPE);
    private static final int MAX_FILE_BYTES = 8 * 1024 * 1024;
    private static final int MAX_SAVED_NAME = 64;

    private final Path root;
    private final Function<Selection, BufferedImage> presets;

    public BedrockAppearanceStore(final Path root) {
        this(root, selection -> BedrockVanillaSkins.image(selection == Selection.ALEX));
    }

    BedrockAppearanceStore(final Path root, final Function<Selection, BufferedImage> presets) {
        this.root = root;
        this.presets = presets;
    }

    public static String accountId(final BedrockAuthManager account) {
        if (account == null || !account.getMinecraftMultiplayerToken().hasValue()) {
            return "offline";
        }
        final String xuid = account.getMinecraftMultiplayerToken().getCached().getXuid();
        return xuid != null && xuid.matches("[0-9]+") ? xuid : "offline";
    }

    public synchronized Appearance load(final String accountId) throws IOException {
        return this.load(this.directory(accountId));
    }

    private Appearance load(final Path directory) throws IOException {
        Selection selection = Selection.STEVE;
        boolean slim = false;
        String skinId = "";
        String capeId = "";
        Persona persona = null;
        final Path metadata = directory.resolve(METADATA);
        if (Files.isRegularFile(metadata)) {
            try {
                final JsonObject object = JsonParser.parseString(Files.readString(metadata)).getAsJsonObject();
                selection = Selection.valueOf(object.get("selection").getAsString());
                slim = object.get("slim").getAsBoolean();
                skinId = object.get("skinId").getAsString();
                capeId = object.get("capeId").getAsString();
            } catch (final RuntimeException e) {
                throw new IOException("The saved Bedrock appearance is invalid", e);
            }
        }

        BedrockClassicModel classicModel = null;
        BedrockClassicOptions classicOptions = BedrockClassicOptions.EMPTY;
        String classicCapeId = "";
        final Path modelPath = directory.resolve(CLASSIC_APPEARANCE);
        if (selection == Selection.CUSTOM && Files.isRegularFile(modelPath)) {
            if (Files.size(modelPath) > MAX_FILE_BYTES) {
                throw new IOException("The saved skin geometry is too large");
            }
            try {
                final JsonObject model = JsonParser.parseString(Files.readString(modelPath)).getAsJsonObject();
                if (model.has("geometry")) {
                    classicModel = BedrockClassicModel.read(model.get("geometry").getAsString(), model.get("identifier").getAsString());
                }
                classicOptions = BedrockClassicOptions.read(model.has("options") ? model.getAsJsonObject("options") : new JsonObject(), classicModel);
                if (model.has("capeId")) {
                    classicCapeId = model.get("capeId").getAsString();
                }
                if (model.has("skinId") && model.has("slim") && model.get("slim").getAsBoolean() == slim) {
                    skinId = model.get("skinId").getAsString();
                }
            } catch (final RuntimeException e) {
                throw new IOException("The saved skin geometry is invalid", e);
            }
        }
        BufferedImage skin = switch (selection) {
            case STEVE -> this.presets.apply(Selection.STEVE);
            case ALEX -> this.presets.apply(Selection.ALEX);
            case CUSTOM -> Files.isRegularFile(directory.resolve(CUSTOM_SKIN))
                ? readPng(directory.resolve(CUSTOM_SKIN), classicModel == null ? TextureKind.SKIN : TextureKind.MODEL) : null;
            case PERSONA -> {
                if (!Files.isRegularFile(directory.resolve(PERSONA_ATLAS))
                    || !Files.isRegularFile(directory.resolve(PERSONA_MODEL))) {
                    yield null;
                }
                final BufferedImage atlas = readPng(directory.resolve(PERSONA_ATLAS), TextureKind.SKIN);
                if (Files.size(directory.resolve(PERSONA_MODEL)) > MAX_FILE_BYTES) {
                    throw new IOException("The saved Bedrock character model is too large");
                }
                final JsonObject model;
                try {
                    model = JsonParser.parseString(Files.readString(directory.resolve(PERSONA_MODEL))).getAsJsonObject();
                    persona = new Persona(model.get("geometry").getAsString(), model.get("resourcePatch").getAsString(),
                        model.get("profileHash").getAsString(), model.get("armSize").getAsString(),
                        model.get("skinColor").getAsString(), model.has("profile")
                            ? BedrockPersonaProfile.fromJson(model.getAsJsonObject("profile"))
                            : new BedrockPersonaProfile(List.of(), List.of()),
                        BedrockPersonaAnimations.read(model.getAsJsonArray("animations")));
                } catch (final RuntimeException e) {
                    throw new IOException("The saved Bedrock character model is invalid", e);
                }
                yield atlas;
            }
        };
        if (skin == null) {
            selection = Selection.STEVE;
            skin = this.presets.apply(Selection.STEVE);
            classicModel = null;
            classicOptions = BedrockClassicOptions.EMPTY;
            persona = null;
        }
        final Path capePath = directory.resolve(CAPE);
        BufferedImage cape = Files.isRegularFile(capePath) ? readPng(capePath, TextureKind.CAPE) : null;
        if (cape == null && selection == Selection.CUSTOM && !classicCapeId.isBlank()
                && Files.isRegularFile(directory.resolve(CLASSIC_CAPE))) {
            cape = readPng(directory.resolve(CLASSIC_CAPE), TextureKind.CAPE);
            capeId = classicCapeId;
        }
        return new Appearance(selection, slim,
            skin, cape, skinId.isBlank() ? UUID.randomUUID().toString() : skinId,
            cape != null && capeId.isBlank() ? UUID.randomUUID().toString() : capeId, classicModel, classicOptions, persona);
    }

    public boolean hasCustomSkin(final String accountId) {
        return Files.isRegularFile(this.directory(accountId).resolve(CUSTOM_SKIN));
    }

    public synchronized boolean hasSavedAppearance(final String accountId) {
        return Files.isRegularFile(this.directory(accountId).resolve(METADATA));
    }

    public synchronized Optional<Appearance> initializeAccountCharacter(final String accountId,
            final BedrockCharacterProfiles.PreparedCharacter character) throws IOException {
        // A local choice made while the account download was pending takes precedence.
        if (this.hasSavedAppearance(accountId)) {
            return Optional.empty();
        }
        return Optional.of(character.importInto(this, accountId));
    }

    public synchronized Appearance select(final String accountId, final Selection selection) throws IOException {
        final Appearance current = this.load(accountId);
        if (selection == Selection.CUSTOM && !Files.isRegularFile(this.directory(accountId).resolve(CUSTOM_SKIN))) {
            throw new IOException("Import a custom skin first");
        }
        if (selection == Selection.PERSONA && current.persona() == null) {
            throw new IOException("Load your account character first");
        }
        final Appearance updated = new Appearance(selection, current.slim(), current.skin(), current.cape(),
            UUID.randomUUID().toString(), current.capeId(), current.classicModel(), current.classicOptions(), selection == Selection.PERSONA ? current.persona() : null);
        this.saveMetadata(accountId, updated);
        return this.load(accountId);
    }

    public synchronized Appearance setSlim(final String accountId, final boolean slim) throws IOException {
        final Appearance current = this.load(accountId);
        if (current.classicModel() != null) {
            throw new IOException("This skin pack defines its own model");
        }
        if (current.selection() == Selection.PERSONA) {
            throw new IOException("Change character arms in Character Creator");
        }
        final Appearance updated = new Appearance(current.selection(), slim, current.skin(), current.cape(),
            UUID.randomUUID().toString(), current.capeId(), current.classicModel(), current.classicOptions(), current.persona());
        this.saveMetadata(accountId, updated);
        return this.load(accountId);
    }

    public synchronized Appearance importSkin(final String accountId, final Path source) throws IOException {
        return this.importSkinImage(accountId, readPng(source, TextureKind.SKIN), this.load(accountId).slim());
    }

    public synchronized Appearance importSkinImage(final String accountId, final BufferedImage image, final boolean slim) throws IOException {
        return this.importSkinImage(accountId, image, slim, null, BedrockClassicOptions.EMPTY);
    }

    public synchronized Appearance importSkinImage(final String accountId, final BufferedImage image,
                                                   final boolean slim, final BedrockClassicModel model, final BedrockClassicOptions options) throws IOException {
        return this.importSkinImage(accountId, image, slim, model, options, null, "", "");
    }

    public synchronized Appearance importPackSkin(final String accountId, final BedrockClassicSkinPack pack,
                                                  final BedrockClassicSkinPack.Skin selected, final boolean slim) throws IOException {
        return this.importSkinImage(accountId, pack.image(selected), slim, selected.model(), selected.options(),
            pack.cape(selected), selected.skinId(), selected.recipeId());
    }

    private Appearance importSkinImage(final String accountId, final BufferedImage image, final boolean slim,
                                       final BedrockClassicModel model, final BedrockClassicOptions options,
                                       final BufferedImage cape, final String skinId, final String recipeId) throws IOException {
        validateDimensions(image.getWidth(), image.getHeight(), model == null ? TextureKind.SKIN : TextureKind.MODEL);
        if (cape != null) {
            validateDimensions(cape.getWidth(), cape.getHeight(), TextureKind.CAPE);
        }
        final BedrockClassicModel validatedModel = model == null ? null : BedrockClassicModel.read(model.geometry(), model.identifier());
        final BedrockClassicOptions validatedOptions = BedrockClassicOptions.read(options.write(), validatedModel);
        final BufferedImage skin = model == null ? BedrockLegacySkin.convert(image) : image;
        final Appearance current = this.load(accountId);
        final Path directory = this.directory(accountId);
        Files.createDirectories(directory);
        writePng(skin, directory.resolve(CUSTOM_SKIN));
        final String classicCapeId = cape == null ? "" : UUID.randomUUID().toString();
        if (cape == null) {
            Files.deleteIfExists(directory.resolve(CLASSIC_CAPE));
        } else {
            writePng(cape, directory.resolve(CLASSIC_CAPE));
        }
        if (validatedModel == null && validatedOptions.equals(BedrockClassicOptions.EMPTY) && cape == null && skinId.isBlank()) {
            Files.deleteIfExists(directory.resolve(CLASSIC_APPEARANCE));
        } else {
            final JsonObject json = new JsonObject();
            if (validatedModel != null) {
                json.addProperty("geometry", validatedModel.geometry());
                json.addProperty("identifier", validatedModel.identifier());
            }
            json.add("options", validatedOptions.write());
            if (!skinId.isBlank()) {
                json.addProperty("skinId", skinId);
                json.addProperty("slim", slim);
                json.addProperty("recipeId", recipeId);
            }
            if (cape != null) {
                json.addProperty("capeId", classicCapeId);
            }
            final Path temporary = Files.createTempFile(directory, "classic-", ".json");
            try {
                Files.writeString(temporary, json.toString());
                moveIntoPlace(temporary, directory.resolve(CLASSIC_APPEARANCE));
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
        final Appearance updated = new Appearance(Selection.CUSTOM, slim, skin, current.cape(),
            UUID.randomUUID().toString(), current.capeId(), validatedModel, validatedOptions, null);
        this.saveMetadata(accountId, updated);
        return this.load(accountId);
    }

    public synchronized boolean usesAccountCharacter(final String accountId, final BedrockCharacterProfiles.Slot slot) throws IOException {
        final Appearance current = this.load(accountId);
        if (!slot.classic()) {
            return current.selection() == Selection.PERSONA && current.persona().profileHash().equals(slot.profileHash());
        }
        if (current.selection() != Selection.CUSTOM || current.effectiveSlim() != slot.classicSlim()) {
            return false;
        }
        final Path path = this.directory(accountId).resolve(CLASSIC_APPEARANCE);
        if (!Files.isRegularFile(path)) {
            return false;
        }
        try {
            final JsonObject metadata = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            return metadata.has("recipeId") && slot.pieceIds().contains(metadata.get("recipeId").getAsString())
                && metadata.has("skinId") && current.skinId().equals(metadata.get("skinId").getAsString());
        } catch (final RuntimeException e) {
            throw new IOException("The saved classic identity is invalid", e);
        }
    }

    public synchronized Appearance importCape(final String accountId, final Path source) throws IOException {
        final BufferedImage image = readPng(source, TextureKind.CAPE);
        final Appearance current = this.load(accountId);
        final Path directory = this.directory(accountId);
        Files.createDirectories(directory);
        writePng(image, directory.resolve(CAPE));
        final Appearance updated = new Appearance(current.selection(), current.slim(), current.skin(), image,
            current.skinId(), UUID.randomUUID().toString(), current.classicModel(), current.classicOptions(), current.persona());
        this.saveMetadata(accountId, updated);
        return updated;
    }

    public synchronized Appearance removeCape(final String accountId) throws IOException {
        Files.deleteIfExists(this.directory(accountId).resolve(CAPE));
        Files.deleteIfExists(this.directory(accountId).resolve(CLASSIC_CAPE));
        final Appearance current = this.load(accountId);
        final Appearance updated = new Appearance(current.selection(), current.slim(), current.skin(), null,
            current.skinId(), "", current.classicModel(), current.classicOptions(), current.persona());
        this.saveMetadata(accountId, updated);
        return updated;
    }

    public synchronized Appearance importPersona(final String accountId, final PersonaModel.Converted converted,
                                                 final String profileHash, final String armSize,
                                                 final String skinColor, final BedrockPersonaProfile profile) throws IOException {
        if (converted == null || profile == null || !List.of("wide", "slim").contains(armSize)
            || profileHash == null || profileHash.isBlank() || profileHash.length() > 128
            || skinColor == null || !skinColor.matches("#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})")) {
            throw new IOException("The Bedrock character profile is incomplete");
        }
        final BufferedImage atlas = converted.atlas();
        validateDimensions(atlas.getWidth(), atlas.getHeight(), TextureKind.SKIN);
        if (converted.geometry().length() > MAX_FILE_BYTES || converted.resourcePatch().length() > 512) {
            throw new IOException("The Bedrock character model is too large");
        }
        final Appearance current = this.load(accountId);
        final Path directory = this.directory(accountId);
        Files.createDirectories(directory);
        final JsonObject model = new JsonObject();
        model.addProperty("geometry", converted.geometry());
        model.addProperty("resourcePatch", converted.resourcePatch());
        model.addProperty("profileHash", profileHash);
        model.addProperty("armSize", armSize);
        model.addProperty("skinColor", skinColor);
        model.add("profile", profile.toJson());
        final var animations = BedrockPersonaAnimations.toSkin(converted.animations());
        model.add("animations", BedrockPersonaAnimations.write(animations));
        if (model.toString().getBytes(StandardCharsets.UTF_8).length > MAX_FILE_BYTES) {
            throw new IOException("The assembled character exceeds the saved model size limit");
        }
        writePng(atlas, directory.resolve(PERSONA_ATLAS));
        final Path temporary = Files.createTempFile(directory, "persona-", ".json");
        try {
            Files.writeString(temporary, model.toString(), StandardCharsets.UTF_8);
            moveIntoPlace(temporary, directory.resolve(PERSONA_MODEL));
        } finally {
            Files.deleteIfExists(temporary);
        }
        final Persona persona = new Persona(converted.geometry(), converted.resourcePatch(), profileHash, armSize, skinColor, profile, animations);
        final Appearance updated = new Appearance(Selection.PERSONA, "slim".equals(armSize), atlas, current.cape(),
            UUID.randomUUID().toString(), current.capeId(), null, BedrockClassicOptions.EMPTY, persona);
        this.saveMetadata(accountId, updated);
        return updated;
    }

    /**
     * Keeps a copy of the current custom skin so the player can wear it again after importing
     * another one. Identical skins share one entry because the entry name is a content hash.
     */
    public synchronized void saveCustomSkin(final String accountId, final String name) throws IOException {
        final Path directory = this.directory(accountId);
        final Appearance current = this.load(accountId);
        if (current.selection() != Selection.CUSTOM) {
            throw new IOException("Import a custom skin first");
        }
        final MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (final NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 is unavailable", e);
        }
        for (final String file : CUSTOM_FILES) {
            digest.update(file.getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            if (Files.isRegularFile(directory.resolve(file))) {
                digest.update(Files.readAllBytes(directory.resolve(file)));
            }
            digest.update((byte) 0);
        }
        digest.update((byte) (current.slim() ? 1 : 0));
        final String id = HexFormat.of().formatHex(digest.digest(), 0, 16);
        final Path saved = directory.resolve(SAVED_SKINS);
        if (Files.isDirectory(saved.resolve(id))) {
            return;
        }
        Files.createDirectories(saved);
        final Path temporary = Files.createTempDirectory(saved, "saving-");
        try {
            for (final String file : CUSTOM_FILES) {
                if (Files.isRegularFile(directory.resolve(file))) {
                    Files.copy(directory.resolve(file), temporary.resolve(file));
                }
            }
            final JsonObject metadata = new JsonObject();
            metadata.addProperty("selection", Selection.CUSTOM.name());
            metadata.addProperty("slim", current.slim());
            metadata.addProperty("skinId", "");
            metadata.addProperty("capeId", "");
            Files.writeString(temporary.resolve(METADATA), metadata.toString(), StandardCharsets.UTF_8);
            final JsonObject entry = new JsonObject();
            entry.addProperty("name", savedName(name));
            entry.addProperty("savedAt", System.currentTimeMillis());
            Files.writeString(temporary.resolve(SAVED_SKIN), entry.toString(), StandardCharsets.UTF_8);
            Files.move(temporary, saved.resolve(id), StandardCopyOption.ATOMIC_MOVE);
        } finally {
            deleteDirectory(temporary);
        }
    }

    /** Lists saved custom skins, newest first. */
    public synchronized List<SavedSkin> savedSkins(final String accountId) throws IOException {
        final Path saved = this.directory(accountId).resolve(SAVED_SKINS);
        if (!Files.isDirectory(saved)) {
            return List.of();
        }
        final List<SavedSkin> skins = new ArrayList<>();
        try (Stream<Path> entries = Files.list(saved)) {
            for (final Path entry : entries.toList()) {
                final String id = entry.getFileName().toString();
                if (!SavedSkin.ID.matcher(id).matches() || !Files.isRegularFile(entry.resolve(SAVED_SKIN))) {
                    continue;
                }
                try {
                    final JsonObject metadata = JsonParser.parseString(Files.readString(entry.resolve(SAVED_SKIN))).getAsJsonObject();
                    skins.add(new SavedSkin(id, savedName(metadata.get("name").getAsString()), metadata.get("savedAt").getAsLong()));
                } catch (final RuntimeException e) {
                    throw new IOException("A saved skin is invalid", e);
                }
            }
        }
        skins.sort(Comparator.comparingLong(SavedSkin::savedAt).reversed().thenComparing(SavedSkin::id));
        return List.copyOf(skins);
    }

    /** Reads a saved skin for a preview without changing the selected appearance. */
    public synchronized Appearance savedAppearance(final String accountId, final String id) throws IOException {
        return this.load(this.savedDirectory(accountId, id));
    }

    public synchronized Appearance wearSavedSkin(final String accountId, final String id) throws IOException {
        final Path source = this.savedDirectory(accountId, id);
        final Appearance saved = this.load(source);
        if (saved.selection() != Selection.CUSTOM) {
            throw new IOException("The saved skin is incomplete");
        }
        final Appearance current = this.load(accountId);
        final Path directory = this.directory(accountId);
        for (final String file : CUSTOM_FILES) {
            if (!Files.isRegularFile(source.resolve(file))) {
                Files.deleteIfExists(directory.resolve(file));
                continue;
            }
            final Path temporary = Files.createTempFile(directory, "saved-", ".tmp");
            try {
                Files.copy(source.resolve(file), temporary, StandardCopyOption.REPLACE_EXISTING);
                moveIntoPlace(temporary, directory.resolve(file));
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
        this.saveMetadata(accountId, new Appearance(Selection.CUSTOM, saved.slim(), saved.skin(), current.cape(),
            UUID.randomUUID().toString(), current.capeId(), saved.classicModel(), saved.classicOptions(), null));
        return this.load(accountId);
    }

    public synchronized void removeSavedSkin(final String accountId, final String id) throws IOException {
        deleteDirectory(this.savedDirectory(accountId, id));
    }

    private Path savedDirectory(final String accountId, final String id) throws IOException {
        if (id == null || !SavedSkin.ID.matcher(id).matches()) {
            throw new IOException("Unknown saved skin");
        }
        final Path directory = this.directory(accountId).resolve(SAVED_SKINS).resolve(id);
        if (!Files.isRegularFile(directory.resolve(SAVED_SKIN))) {
            throw new IOException("Unknown saved skin");
        }
        return directory;
    }

    private static String savedName(final String name) {
        final String cleaned = name == null ? "" : name.replaceAll("\\p{Cntrl}", "").strip();
        if (cleaned.isEmpty()) {
            return "Custom skin";
        }
        return cleaned.length() > MAX_SAVED_NAME ? cleaned.substring(0, MAX_SAVED_NAME) : cleaned;
    }

    private static void deleteDirectory(final Path directory) throws IOException {
        if (!Files.isDirectory(directory)) {
            return;
        }
        try (Stream<Path> files = Files.list(directory)) {
            for (final Path file : files.toList()) {
                Files.delete(file);
            }
        }
        Files.delete(directory);
    }

    private Path directory(final String accountId) {
        return this.root.resolve(accountId != null && accountId.matches("[0-9]+") ? accountId : "offline");
    }

    private void saveMetadata(final String accountId, final Appearance appearance) throws IOException {
        final JsonObject object = new JsonObject();
        object.addProperty("selection", appearance.selection().name());
        object.addProperty("slim", appearance.slim());
        object.addProperty("skinId", appearance.skinId());
        object.addProperty("capeId", appearance.capeId());
        final Path directory = this.directory(accountId);
        Files.createDirectories(directory);
        final Path temporary = Files.createTempFile(directory, "appearance-", ".json");
        try {
            Files.writeString(temporary, object.toString(), StandardCharsets.UTF_8);
            moveIntoPlace(temporary, directory.resolve(METADATA));
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static BufferedImage readPng(final Path path, final TextureKind kind) throws IOException {
        if (!Files.isRegularFile(path) || Files.size(path) > MAX_FILE_BYTES) {
            throw new IOException("The PNG file is missing or too large");
        }
        try (ImageInputStream input = ImageIO.createImageInputStream(path.toFile())) {
            return decodePng(input, kind);
        }
    }

    static BufferedImage readSkin(final byte[] bytes) throws IOException {
        if (bytes.length > MAX_FILE_BYTES) {
            throw new IOException("The skin PNG is too large");
        }
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            return decodePng(input, TextureKind.SKIN);
        }
    }

    static BufferedImage readTexture(final byte[] bytes) throws IOException {
        if (bytes.length > MAX_FILE_BYTES) {
            throw new IOException("The skin texture is too large");
        }
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            return decodePng(input, TextureKind.MODEL);
        }
    }

    static BufferedImage readCape(final byte[] bytes) throws IOException {
        if (bytes.length > MAX_FILE_BYTES) {
            throw new IOException("The cape PNG is too large");
        }
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            return decodePng(input, TextureKind.CAPE);
        }
    }

    private static BufferedImage decodePng(final ImageInputStream input, final TextureKind kind) throws IOException {
        if (input == null) {
            throw new IOException("Could not read the PNG file");
        }
        final var readers = ImageIO.getImageReaders(input);
        if (!readers.hasNext()) {
            throw new IOException("The file is not a PNG image");
        }
        final ImageReader reader = readers.next();
        try {
            if (!"png".equalsIgnoreCase(reader.getFormatName())) {
                throw new IOException("The file is not a PNG image");
            }
            reader.setInput(input);
            final int width = reader.getWidth(0);
            final int height = reader.getHeight(0);
            validateDimensions(width, height, kind);
            final BufferedImage image = reader.read(0);
            return kind == TextureKind.SKIN ? BedrockLegacySkin.convert(image) : image;
        } finally {
            reader.dispose();
        }
    }

    private static void validateDimensions(final int width, final int height, final TextureKind kind) throws IOException {
        final boolean valid = switch (kind) {
            case CAPE -> width == height * 2 && height >= 32 && height <= 512 && Integer.bitCount(width) == 1;
            case SKIN -> ((width == height && width >= 64 && width <= 1024) || (width == 64 && height == 32)) && Integer.bitCount(width) == 1;
            case MODEL -> width >= 1 && height >= 1 && width <= 1024 && height <= 1024;
        };
        if (!valid) {
            throw new IOException(switch (kind) {
                    case CAPE -> "Capes must be 64x32 through 1024x512 PNGs";
                    case SKIN -> "Skins must be 64x32 or square 64x64 through 1024x1024 PNGs";
                    case MODEL -> "Custom geometry textures must fit within 1024x1024 pixels";
                });
        }
    }

    private static void writePng(final BufferedImage image, final Path destination) throws IOException {
        AppearanceFiles.writePng(image, destination);
    }

    private static void moveIntoPlace(final Path source, final Path destination) throws IOException {
        AppearanceFiles.moveIntoPlace(source, destination);
    }

    private enum TextureKind {

        SKIN, CAPE, MODEL

    }

    public enum Selection {
        STEVE, ALEX, CUSTOM, PERSONA
    }

    public record SavedSkin(String id, String name, long savedAt) {
        static final Pattern ID = Pattern.compile("[0-9a-f]{32}");
    }

    public record Appearance(Selection selection, boolean slim, BufferedImage skin, BufferedImage cape,
                             String skinId, String capeId, BedrockClassicModel classicModel, BedrockClassicOptions classicOptions, Persona persona) {

        public SkinData skinData(final String standardGeometry) {
            if (this.persona != null) {
                return new SkinData(this.skinId, this.persona.resourcePatch(), this.skin,
                    this.persona.animations(), this.cape, this.persona.geometry(), "1.14.0", "", false, true, false, false,
                    this.cape == null ? "" : this.capeId, "", this.persona.armSize(), this.persona.skinColor(),
                    this.persona.profile().pieces(), this.persona.profile().tints(), false, "False", this.persona.profileHash());
            }
            final String patch = this.classicModel == null ? "{\"geometry\":{\"default\":\"geometry.humanoid.custom" + (this.effectiveSlim() ? "Slim" : "") + "\"}}" : this.classicModel.resourcePatch();
            return new SkinData(this.skinId, this.classicOptions.resourcePatch(patch), this.skin, List.of(),
                this.cape, this.classicModel == null ? standardGeometry : this.classicModel.geometry(), this.classicModel == null ? "0.0.0" : "1.14.0",
                "", false, false, this.cape != null, false, this.cape == null ? "" : this.capeId, "", this.effectiveSlim() ? "slim" : "wide", "#0",
                List.of(), List.of(), false, "False", "");
        }

        public boolean effectiveSlim() {
            return this.selection == Selection.CUSTOM || this.selection == Selection.PERSONA
                ? this.slim : this.selection == Selection.ALEX;
        }
    }

    public record Persona(String geometry, String resourcePatch, String profileHash, String armSize, String skinColor, BedrockPersonaProfile profile,
                          List<AnimationData> animations) {
        public Persona {
            animations = List.copyOf(animations);
        }
    }

}

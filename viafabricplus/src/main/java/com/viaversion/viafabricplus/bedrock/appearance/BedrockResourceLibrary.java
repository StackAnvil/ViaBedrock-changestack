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

import net.pistonmaster.stackanvil.assets.VanillaPacks;

import net.pistonmaster.stackanvil.assets.BedrockAssets;

import net.pistonmaster.cubeconverter.resource.EntityCatalog;
import net.pistonmaster.cubeconverter.resource.GeometryCatalog;
import net.pistonmaster.cubeconverter.resource.ActorDefinitions.Definition;
import net.pistonmaster.cubeconverter.resource.ActorDefinitions;
import net.pistonmaster.cubeconverter.resource.BedrockNames;
import net.pistonmaster.cubeconverter.particle.ParticleDocument;
import net.pistonmaster.cubeconverter.resource.PackFiles;
import net.pistonmaster.cubeconverter.resource.PackResources;
import net.pistonmaster.cubeconverter.resource.ResourceLibrary;
import net.pistonmaster.cubeconverter.resource.PackJson;
import com.viaversion.viafabricplus.bedrock.json.GsonTrees;

import com.viaversion.viafabricplus.bedrock.render.BedrockActorMaterialDefinitions;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.SoundTranslations;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import java.awt.image.BufferedImage;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntUnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;

/** Vanilla resources in pack order, with identifier overrides and per-resource format versions. */
final class BedrockResourceLibrary {

    private static final int MAX_VERSION_VIEWS = 4;
    private static final Pattern MODEL_IDENTIFIER =
            Pattern.compile("(?:[a-z0-9_.-]{1,64}:)?geometry\\.[a-zA-Z0-9_.'-]{1,128}");

    private final BaseGameVersion baseGameVersion;
    private final BedrockResourceLibrary vanillaSource;
    private final VanillaPacks.Cache<BaseGameVersion, BedrockResourceLibrary> versions = new VanillaPacks.Cache<>(MAX_VERSION_VIEWS);
    private final List<Pack> packs;
    private final BedrockResourceLibrary inherited;
    private final Map<ActorDefinitions, Map<String, Definition<JsonObject>>> definitions = new HashMap<>();
    private EntityCatalog entitySources;
    private final Map<String, JsonObject> entities = new ConcurrentHashMap<>();
    private final Map<byte[], JsonObject> documents = new IdentityHashMap<>();
    private List<ResourcePack> resourcePacks;
    private List<NativeActorLibrary.Layer> actorLayers;
    // Model identifiers index their source bytes, and only models an actor reads stay parsed. Keeping every parsed
    // geometry held about 300 MB per library on Mineville, whose packs ship 48 MB of model JSON.
    private final PackResources resources;
    private final GeometryCatalog models;
    private final Map<String, JsonObject> parsedModels = new ConcurrentHashMap<>();
    private final Map<String, BedrockSoundEvent> sounds;
    private final SoundTranslations translations;
    private final Map<String, BedrockLevelSounds.Configured> levelSounds;
    private BedrockActorMaterialDefinitions materials;
    // Actors share the indexes for this exact pack stack and base version, but keep their own playback state.
    private BedrockActorAnimation.ServerResources animationResources;
    private BedrockActorAnimation.RenderControllers renderControllers;

    private BedrockResourceLibrary(final List<Pack> packs) throws IOException {
        this(packs, null);
    }

    private BedrockResourceLibrary(final List<Pack> packs, final BedrockResourceLibrary builtin) throws IOException {
        this(packs, builtin, builtin == null ? BaseGameVersion.CURRENT : builtin.baseGameVersion,
                builtin == null ? null : builtin.vanillaSource);
    }

    private BedrockResourceLibrary(final List<Pack> packs, final BedrockResourceLibrary builtin,
                                  final BaseGameVersion version, final BedrockResourceLibrary source) throws IOException {
        this.baseGameVersion = version;
        this.vanillaSource = source == null ? this : source;
        this.packs = List.copyOf(packs);
        this.resources = new PackResources(packs.stream()
                .map(pack -> new PackResources.Layer(pack.name, PackFiles.of(pack.files))).toList(),
                BaseGameVersion.CURRENT.toString(), problem -> {
                    // Built-in layers use their directory version and can contain only a manifest stub.
                    if (packName(problem.pack()) && problem.path().equals("manifest.json")) {
                        return;
                    }
                    throw problem.cause();
                });
        this.inherited = builtin;
        final List<Pack> added = packs.subList(builtin == null ? 0 : builtin.packs.size(), packs.size());
        final var layers = added.stream().map(pack -> PackFiles.of(pack.files)).toList();
        try {
            this.models = new GeometryCatalog(builtin == null ? null : builtin.models, layers);
            for (final String name : this.models.names()) {
                if (!MODEL_IDENTIFIER.matcher(name).matches()) {
                    throw new IOException("Invalid built-in model identifier");
                }
            }
            this.sounds = ResourceLibrary.overlaySounds(builtin == null ? Map.of() : builtin.sounds, layers,
                    BedrockSoundEvent::from, (name, invalid) -> Logger.getLogger(BedrockResourceLibrary.class.getName())
                            .log(Level.WARNING, "Skipping invalid Bedrock sound event " + name, invalid));
        } catch (final RuntimeException invalid) {
            throw new IOException("Invalid model or sound catalog", invalid);
        }
        final var languagePacks = added.stream().map(Pack::files).toList();
        this.translations = builtin == null
                ? new SoundTranslations(languagePacks)
                : builtin.translations.withOverrides(languagePacks);
        final Map<String, BedrockLevelSounds.Configured> levelSounds = new LinkedHashMap<>();
        if (builtin != null) {
            levelSounds.putAll(builtin.levelSounds);
        }
        for (final Pack pack : added) {
            final byte[] bytes = pack.files.get("sounds.json");
            if (bytes != null) {
                levelSounds.putAll(BedrockLevelSounds.read(json(bytes)));
            }
        }
        this.levelSounds = Map.copyOf(levelSounds);
    }

    /** Actor references inherit the verified native library before accepted pack overrides. */
    static BedrockResourceLibrary serverActors(final BedrockResourceLibrary builtin,
            final ResourcePackStorage stack) throws IOException {
        return withServerPacks(builtin == null ? null : builtin.forVersion(stack.getBaseGameVersion()), NativeActorLibrary
                .resources(stack.getPackStackBottomToTop(), stack::isServerPack).stream()
                .map(NativeActorLibrary.Layer::resources).toList());
    }

    synchronized BedrockActorAnimation.ServerResources animationResources() throws IOException {
        if (this.animationResources == null) {
            this.animationResources = BedrockActorAnimation.loadAnimations(this);
        }
        return this.animationResources;
    }

    synchronized BedrockActorAnimation.RenderControllers renderControllers() throws IOException {
        if (this.renderControllers == null) {
            this.renderControllers = BedrockActorAnimation.RenderControllers.load(this);
        }
        return this.renderControllers;
    }

    static BedrockResourceLibrary read(final Map<String, byte[]> files) throws IOException {
        try {
            final Map<String, Map<String, byte[]>> grouped = new LinkedHashMap<>();
            for (final var entry : files.entrySet()) {
                if (!entry.getKey().startsWith("library/")) {
                    continue;
                }
                BedrockAssets.validPath(entry.getKey());
                final String path = entry.getKey().substring("library/".length());
                final int separator = path.indexOf('/');
                if (separator < 0 || !packName(path.substring(0, separator))) {
                    throw new IOException("Invalid vanilla resource pack");
                }
                grouped.computeIfAbsent(path.substring(0, separator), _ -> new LinkedHashMap<>())
                        .put(path.substring(separator + 1), entry.getValue());
            }
            final List<Pack> packs = new ArrayList<>();
            for (final String name : grouped.keySet().stream().sorted(VanillaPacks.PACK_ORDER).toList()) {
                if (!packs.isEmpty() && VanillaPacks.PACK_ORDER.compare(packs.getLast().name, name) == 0) {
                    throw new IOException("Ambiguous vanilla overlay version");
                }
                packs.add(new Pack(name, Collections.unmodifiableMap(grouped.get(name))));
            }
            return new BedrockResourceLibrary(packs);
        } catch (final RuntimeException invalid) {
            throw new IOException("Invalid vanilla resource library", invalid);
        }
    }

    BaseGameVersion baseGameVersion() {
        return this.baseGameVersion;
    }

    static BedrockResourceLibrary empty(final BaseGameVersion version) throws IOException {
        return new BedrockResourceLibrary(List.of(), null, version, null);
    }

    /** Select before merging server packs, whose resources remain independent of the vanilla cutoff. */
    synchronized BedrockResourceLibrary forVersion(final BaseGameVersion version) throws IOException {
        if (this.inherited != null) {
            throw new IllegalStateException("Select vanilla resources before server overrides");
        }
        if (this.vanillaSource != this) {
            return this.vanillaSource.forVersion(version);
        }
        if (this.baseGameVersion.equals(version)) {
            return this;
        }
        final var cached = this.versions.get(version);
        if (cached != null) {
            return cached;
        }
        final var selected = new BedrockResourceLibrary(this.packs.stream()
                .filter(pack -> BaseGameVersion.vanillaLayer(pack.name).compareTo(version) <= 0).toList(), null, version, this);
        this.versions.put(version, selected);
        return selected;
    }

    static BedrockResourceLibrary withServerPacks(final BedrockResourceLibrary builtin, final List<Map<String, byte[]>> serverPacks) throws IOException {
        final List<Pack> packs = new ArrayList<>();
        if (builtin != null) {
            packs.addAll(builtin.packs);
        }
        for (int index = 0; index < serverPacks.size(); index++) {
            final Pack pack = new Pack(Integer.toString(index), serverPacks.get(index));
            final String minimum = new PackResources.Layer(pack.name, PackFiles.of(pack.files)).minimumEngineVersion();
            if (minimum == null || BaseGameVersion.parse(minimum).compareTo(BaseGameVersion.CURRENT) <= 0) {
                packs.add(pack);
            }
        }
        return new BedrockResourceLibrary(packs, builtin);
    }

    static boolean packName(final String name) {
        return VanillaPacks.packName(name);
    }

    List<String> packNames() {
        return this.packs.stream().map(Pack::name).toList();
    }

    /** Native visual and actor dependencies in pack order, below core metadata and server overrides. */
    synchronized List<ResourcePack> resourcePacks() {
        if (this.resourcePacks != null) {
            return this.resourcePacks;
        }
        final List<ResourcePack> result = new ArrayList<>();
        for (final Pack pack : this.packs) {
            final var content = new InMemoryContent();
            for (final var entry : pack.files.entrySet()) {
                final String path = entry.getKey();
                if (path.equals("textures/item_texture.json") || path.equals("textures/terrain_texture.json")
                        || path.equals("textures/flipbook_textures.json")
                        || path.startsWith("materials/") && path.endsWith(".material")
                        || path.endsWith(".json") && List.of("attachables/", "models/", "animations/",
                            "animation_controllers/", "render_controllers/").stream().anyMatch(path::startsWith)
                        || path.startsWith("ui/") && path.endsWith(".json")
                        || path.startsWith("font/") && (path.endsWith(".ttf") || path.endsWith(".png") || path.endsWith(".json"))
                        || path.startsWith("textures/")
                        && (path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") || path.endsWith(".tga")
                            || path.endsWith(".json") && PackFiles.TEXTURE_EXTENSIONS.stream()
                                .anyMatch(extension -> pack.files.containsKey(path.substring(0, path.length() - 4) + extension)))) {
                    content.put(path, entry.getValue());
                }
            }
            if (content.size() == 0) {
                continue;
            }
            final JsonObject manifest = new JsonObject();
            final JsonObject header = new JsonObject();
            manifest.addProperty("format_version", 2);
            header.addProperty("name", "Licensed Bedrock resources: " + pack.name);
            header.addProperty("uuid", UUID.nameUUIDFromBytes(
                    ("viafabricplus-bedrock/builtin-images/" + pack.name).getBytes(StandardCharsets.UTF_8)).toString());
            final JsonArray version = new JsonArray();
            version.add(1);
            version.add(0);
            version.add(0);
            header.add("version", version);
            if (packName(pack.name)) {
                final var cutoff = BaseGameVersion.vanillaLayer(pack.name);
                final var minimum = new JsonArray();
                minimum.add(cutoff.major());
                minimum.add(cutoff.minor());
                minimum.add(cutoff.patch());
                header.add("min_engine_version", minimum);
            }
            manifest.add("header", header);
            content.putString("manifest.json", manifest.toString());
            result.add(new ResourcePack(content));
        }
        this.resourcePacks = List.copyOf(result);
        return this.resourcePacks;
    }

    /** Select the immutable bundled actor payload once, sharing bytes with the licensed library. */
    synchronized List<NativeActorLibrary.Layer> actorLayers() throws IOException {
        if (this.actorLayers == null) {
            this.actorLayers = NativeActorLibrary
                .resources(this.resourcePacks(), _ -> false);
        }
        return this.actorLayers;
    }

    byte[] file(final String path) throws IOException {
        BedrockAssets.validPath(path);
        return VanillaPacks.resolve(this.packs, path, (pack, key) -> pack.files.get(key));
    }

    /** Resolve a short texture name within the highest matching pack before considering its format. */
    BufferedImage image(final String path) throws IOException {
        BedrockAssets.validPath(path);
        var resource = this.textureSetColor(path);
        if (resource == null) {
            final var texture = this.resources.texture(path);
            if (texture == null) {
                throw new IOException("Missing native actor texture " + path);
            }
            resource = Content.of(texture.layer().files()).getImage(texture.path());
        }
        if (resource == null) {
            throw new IOException("Invalid native actor texture " + path);
        }
        final var image = resource.getTexture();
        if (image == null || image.getWidth() < 1 || image.getHeight() < 1
                || image.getWidth() > 4096 || image.getHeight() > 4096) {
            throw new IOException("Invalid native actor texture dimensions " + path);
        }
        return image;
    }

    BedrockActorMaterialDefinitions materials() throws IOException {
        if (this.materials != null) {
            return this.materials;
        }
        final List<com.viaversion.viaversion.libs.gson.JsonObject> documents = new ArrayList<>();
        for (final Pack pack : this.packs) {
            for (final var entry : pack.files.entrySet()) {
                if (!entry.getKey().startsWith("materials/") || !entry.getKey().endsWith(".material")) {
                    continue;
                }
                final var document = PackJson.object(entry.getValue());
                documents.add(packName(pack.name) ? BedrockActorMaterialDefinitions.nativeDefinitions(document) : document);
            }
        }
        this.materials = BedrockActorMaterialDefinitions.read(documents);
        return this.materials;
    }

    JsonObject particle(final String identifier) throws IOException {
        JsonObject selected = null;
        for (final Pack pack : this.packs) {
            final Map<String, JsonObject> local = new LinkedHashMap<>();
            for (final var entry : pack.files.entrySet()) {
                if (!entry.getKey().startsWith("particles/") || !entry.getKey().endsWith(".json")) {
                    continue;
                }
                final var definition = ParticleDocument.read(entry.getValue());
                final String name = ResourceLibrary.identifier(definition, "particle_effect");
                final JsonObject document = GsonTrees.toMinecraft(definition).getAsJsonObject();
                final JsonObject previous = local.putIfAbsent(name, document);
                if (previous != null && !previous.equals(document)) {
                    throw new IOException("Conflicting particle identifiers");
                }
            }
            if (local.containsKey(identifier)) {
                selected = local.get(identifier);
            }
        }
        return selected;
    }

    private Content.LazyImage textureSetColor(final String path) throws IOException {
        // Built-in subsets can omit the referenced image. A present but corrupt color still wins.
        if (this.resources.textureSet(path) == null) {
            return null;
        }
        final var color = Content.textureSetColor(this.resources, path);
        if (color == null) {
            throw new IOException("Invalid material color " + path);
        }
        return color;
    }

    byte[] particleTexture(final String path) throws IOException {
        BedrockAssets.validPath(path);
        final var color = this.textureSetColor(path);
        if (color != null) {
            return color.getPngBytes();
        }
        final var texture = this.resources.texture(path);
        return texture == null ? null : texture.bytes();
    }

    byte[] sound(final String path) throws IOException {
        BedrockAssets.validPath(path);
        if (!path.startsWith("sounds/")) {
            throw new IOException("Invalid built-in sound path");
        }
        final boolean explicit = path.endsWith(".fsb") || path.endsWith(".ogg") || path.endsWith(".wav");
        final var file = this.resources.soundFile(path, explicit ? List.of("") : List.of("fsb", "ogg", "wav"));
        return file == null ? null : file.bytes();
    }

    BedrockSoundEvent soundDefinition(final String event) {
        return this.sounds.get(event);
    }

    String translate(final String key, final String locale) {
        return this.translations.translate(key, locale);
    }

    BedrockBuiltinAssets.Contents.ResolvedSound soundEvent(
            final String name, final IntUnaryOperator random,
            final float volume, final float pitch, final boolean forceNonpositional) throws IOException {
        final BedrockSoundEvent event = this.sounds.get(name);
        if (event == null) {
            return null;
        }
        final BedrockSoundEvent.Selection selection = event.select(random, volume, pitch, forceNonpositional);
        if (selection == null) {
            return null;
        }
        return new BedrockBuiltinAssets.Contents.ResolvedSound(
                event, selection, BedrockSoundFile.read(this.sound(selection.sample().name())));
    }

    LevelSound levelSound(
            final String name, final RandomGenerator random) {
        final String canonical = BedrockLevelSounds.name(name);
        if (canonical == null) {
            return null;
        }
        final BedrockLevelSounds.Configured configured = this.levelSounds.get(canonical);
        if (configured == null || configured.sound().isEmpty()) {
            return null;
        }
        final float pitch = configured.pitch().sample(random);
        final float volume = BedrockLevelSounds.volume(configured.volume().sample(random));
        if (volume <= 0) {
            return null;
        }
        return new LevelSound(configured.sound(), volume, pitch);
    }

    JsonObject model(final String identifier) throws IOException {
        if (this.inherited != null && this.models.shares(identifier, this.inherited.models)) {
            return this.inherited.model(identifier);
        }
        try {
            return this.parsedModels.computeIfAbsent(BedrockNames.lowercase(identifier), name -> {
                final var model = this.models.model(name);
                return model == null ? null : GsonTrees.toMinecraft(model).getAsJsonObject();
            });
        } catch (final RuntimeException invalid) {
            throw new IOException("Cannot resolve model " + identifier, invalid);
        }
    }

    /**
     * Shares parsed native documents even after an independent actor view copies their byte buffers.
     * Accepted documents that differ remain local to that resource generation. */
    synchronized JsonObject document(final String path, final byte[] bytes) throws IOException {
        for (final Pack pack : this.packs) {
            final byte[] nativeBytes = pack.files.get(path);
            if (nativeBytes != null && Arrays.equals(nativeBytes, bytes)) {
                final var cached = this.documents.get(nativeBytes);
                if (cached != null) {
                    return cached;
                }
                final var document = json(nativeBytes);
                this.documents.put(nativeBytes, document);
                return document;
            }
        }
        return json(bytes);
    }

    ActorDefinitions.Section<JsonObject> section(final String path, final byte[] bytes, final String field) throws IOException {
        final JsonObject document = this.document(path, bytes);
        final JsonObject values = document.getAsJsonObject(field);
        if (values == null) {
            return null;
        }
        final String version = document.has("format_version") ? document.get("format_version").getAsString() : null;
        return new ActorDefinitions.Section<>(version, values.keySet(), values::getAsJsonObject);
    }

    synchronized Map<String, Definition<JsonObject>> definitions(final ActorDefinitions type) throws IOException {
        final var cached = this.definitions.get(type);
        if (cached != null) {
            return cached;
        }
        try {
            final Map<String, Definition<JsonObject>> resolved = new LinkedHashMap<>();
            if (this.inherited != null) {
                resolved.putAll(this.inherited.definitions(type));
            }
            for (int index = this.inherited == null ? 0 : this.inherited.packs.size(); index < this.packs.size(); index++) {
                type.layer(PackFiles.of(this.packs.get(index).files), this::section, true).forEach((name, entry) -> {
                    // A third pack can restore the first spelling after a case-only override.
                    resolved.remove(name);
                    resolved.put(name, entry);
                });
            }
            final var result = BedrockNames.index(resolved);
            this.definitions.put(type, result);
            return result;
        } catch (final RuntimeException invalid) {
            throw new IOException("Invalid actor animation resource", invalid);
        }
    }

    private synchronized EntityCatalog entitySources() {
        if (this.entitySources == null) {
            this.entitySources = new EntityCatalog(this.packs.stream().map(pack -> PackFiles.of(pack.files)).toList(),
                    ProtocolConstants.BEDROCK_VERSION_NAME);
        }
        return this.entitySources;
    }

    JsonObject entity(final String identifier) throws IOException {
        final JsonObject cached = this.entities.get(identifier);
        if (cached != null) {
            return cached.deepCopy();
        }
        final JsonObject resolved = this.resolveEntity(identifier);
        this.entities.put(identifier, resolved);
        return resolved.deepCopy();
    }

    private JsonObject resolveEntity(final String identifier) throws IOException {
        try {
            final var result = this.entitySources().resolve(identifier);
            final JsonObject resolved = result == null ? null : GsonTrees.toMinecraft(result).getAsJsonObject();
            if (resolved == null) {
                throw new IOException("The client entity resource is missing: " + identifier);
            }
            return resolved;
        } catch (final RuntimeException invalid) {
            throw new IOException("Invalid client entity resource", invalid);
        }
    }

    Map<String, BedrockSoundEvent> soundDefinitions() {
        return this.sounds;
    }

    // The bytes are already in memory, so a size cap only drops content. SunRealms ships a 16 MB
    // models/blocks/merged_geometries.json that native loads, and one rejected file disables every pack.
    private static JsonObject json(final byte[] bytes) throws IOException {
        if (bytes == null) {
            throw new IOException("Missing vanilla resource");
        }
        try {
            return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        } catch (final RuntimeException invalid) {
            throw new IOException("Invalid vanilla resource", invalid);
        }
    }

    record LevelSound(String name, float volume, float pitch) {
    }

    private record Pack(String name, Map<String, byte[]> files) {
    }

}

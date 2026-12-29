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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import net.pistonmaster.cubeconverter.resource.ClientItem;
import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.pistonmaster.cubeconverter.resource.PackManifest;
import net.pistonmaster.cubeconverter.resource.PackResources;
import net.raphimc.viabedrock.ViaBedrock;
import net.pistonmaster.stackanvil.blocks.CustomBlockVisual;
import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.api.resourcepack.definition.*;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.resourcepack.ui.CookingUi;
import net.raphimc.viabedrock.api.resourcepack.ui.DataDrivenScreenUi;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.api.resourcepack.ui.NativeUiContext;
import net.raphimc.viabedrock.api.resourcepack.ui.ServerFormUi;
import net.raphimc.viabedrock.platform.ViaBedrockConfig.Presentation;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class ResourcePackStorage implements StorableObject {

    private final Set<ResourcePack> packStackBottomToTop = Collections.newSetFromMap(new LinkedHashMap<>(128, 0.75F, true));
    private final Set<ResourcePack> packStackTopToBottom = Collections.newSetFromMap(new LinkedHashMap<>(128, 0.75F, false));
    private final Set<ResourcePack> serverPacks = new HashSet<>();

    private boolean offeredToJavaClient;
    private boolean loadedOnJavaClient;
    private volatile String uiContextToken;
    private volatile int uiContextGeneration;
    private volatile Map<Integer, CustomBlockVisual> customBlockVisuals = Map.of();
    private volatile Map<String, Integer> customBlockStateMappings = Map.of();
    private final Map<String, Object> converterData = new ConcurrentHashMap<>();

    private final PackResources resources;
    private final TextFormattingDefinitions textFormatting;
    private final ScoreboardUiDefinitions scoreboardUi;
    private JsonUiProgram jsonUiProgram;
    private ServerFormUi serverFormUi;
    private DataDrivenScreenUi dataDrivenScreenUi;
    private ContainerUi containerUi;
    private CookingUi cookingUi;
    private final BlockCullingDefinitions blockCulling;
    private VoxelShapeRegistry.Snapshot voxelShapes = new VoxelShapeRegistry.Snapshot(List.of(), Map.of(), 0);
    private Map<String, ClientItem> registeredItems;
    private final AttachableDefinitions attachables;
    private final TextureDefinitions textures;
    private final StockSounds sounds;
    private final ParticleDefinitions particles;
    private final ModelDefinitions models;
    private final FogDefinitions fogs;
    private final BiomeDefinitions biomes;
    private final RenderControllerDefinitions renderControllers;

    private final BaseGameVersion baseGameVersion;
    private final Presentation presentation;

    public static ResourcePackStorage empty(final Presentation presentation) {
        return new ResourcePackStorage(List.of(), List.of(), BaseGameVersion.CURRENT, presentation);
    }

    public Presentation getPresentation() {
        return this.presentation;
    }

    public ResourcePackStorage(final List<ResourcePack> resourcePacksTopToBottom) {
        this(resourcePacksTopToBottom, List.of());
    }

    public ResourcePackStorage(final List<ResourcePack> resourcePacksTopToBottom, final List<ResourcePack> builtinImagesBottomToTop) {
        this(resourcePacksTopToBottom, builtinImagesBottomToTop, BaseGameVersion.CURRENT);
    }

    public ResourcePackStorage(final List<ResourcePack> resourcePacksTopToBottom, final List<ResourcePack> builtinImagesBottomToTop,
                               final BaseGameVersion baseGameVersion) {
        this(resourcePacksTopToBottom, builtinImagesBottomToTop, baseGameVersion, Presentation.NATIVE);
    }

    public ResourcePackStorage(final List<ResourcePack> resourcePacksTopToBottom, final List<ResourcePack> builtinImagesBottomToTop,
                               final BaseGameVersion baseGameVersion, final Presentation presentation) {
        this(resourcePacksTopToBottom, builtinImagesBottomToTop, baseGameVersion, null, presentation);
    }

    private ResourcePackStorage(final List<ResourcePack> resourcePacksTopToBottom, final List<ResourcePack> builtinImagesBottomToTop,
                                final BaseGameVersion baseGameVersion, final Set<ResourcePack> sourceServers, final Presentation presentation) {
        this.presentation = Objects.requireNonNull(presentation);
        this.baseGameVersion = Objects.requireNonNull(baseGameVersion);
        final List<ResourcePack> selectedBuiltins = builtinImagesBottomToTop.stream().filter(baseGameVersion::includes).toList();
        for (ResourcePack builtinImages : selectedBuiltins) {
            for (String path : builtinImages.content().files()) {
                if (!path.equals("manifest.json") && !path.equals("textures/item_texture.json") && !path.equals("textures/terrain_texture.json")
                        && !path.equals("textures/flipbook_textures.json") && !(path.startsWith("textures/")
                        && (path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") || path.endsWith(".tga")
                        || (path.startsWith("textures/ui/") && path.endsWith(".json")
                        && builtinImages.content().contains(path.substring(0, path.length() - 5) + ".png"))))
                        && !(path.startsWith("ui/") && path.endsWith(".json"))
                        && !(path.startsWith("font/") && (path.endsWith(".png") || path.endsWith(".json") || path.endsWith(".ttf")))
                        && !(path.startsWith("materials/") && path.endsWith(".material"))
                        && !(path.endsWith(".json") && List.of("attachables/", "models/", "animations/",
                                "animation_controllers/", "render_controllers/").stream().anyMatch(path::startsWith))) {
                    throw new IllegalArgumentException("Built-in resource pack contains an unsupported resource: " + path);
                }
            }
            this.packStackBottomToTop.add(builtinImages);
        }
        final List<ResourcePack> orderedPacks = sourceServers == null ? PackManifest.orderTopToBottom(resourcePacksTopToBottom, ResourcePack::manifest) : resourcePacksTopToBottom;
        this.serverPacks.addAll(sourceServers == null ? orderedPacks : sourceServers);
        final List<ResourcePack> vanilla = sourceServers == null && BedrockProtocol.MAPPINGS.getBedrockVanillaResourcePacks() != null
                ? BedrockProtocol.MAPPINGS.getBedrockVanillaResourcePacks().stream().filter(baseGameVersion::includes).toList() : List.of();
        this.packStackBottomToTop.addAll(vanilla);
        for (int i = orderedPacks.size() - 1; i >= 0; i--) {
            this.packStackBottomToTop.add(orderedPacks.get(i));
        }
        this.packStackTopToBottom.addAll(orderedPacks);
        this.packStackTopToBottom.addAll(vanilla.reversed());

        for (int i = selectedBuiltins.size() - 1; i >= 0; i--) {
            this.packStackTopToBottom.add(selectedBuiltins.get(i));
        }

        this.resources = new PackResources(this.packStackBottomToTop.stream()
                .map(pack -> new PackResources.Layer(pack.key().toString(), pack.content())).toList(),
                ProtocolConstants.BEDROCK_VERSION_NAME, problem -> ViaBedrock.getPlatform().getLogger().log(Level.WARNING,
                "Failed to read " + problem.path() + " in pack " + problem.pack(), problem.cause()));
        this.textFormatting = new TextFormattingDefinitions(this);
        this.scoreboardUi = new ScoreboardUiDefinitions(this);
        this.blockCulling = new BlockCullingDefinitions(this);
        this.attachables = new AttachableDefinitions(this);
        this.textures = new TextureDefinitions(this);
        this.sounds = new StockSounds(this);
        this.particles = new ParticleDefinitions(this);
        this.models = new ModelDefinitions(this);
        this.fogs = new FogDefinitions(this);
        this.biomes = new BiomeDefinitions(this);
        this.renderControllers = new RenderControllerDefinitions(this);
    }

    /**
     * Reconstructs actor dependencies only. Complete source context remains available on the archive layers.
     * The storage shares the layers' file bytes, which callers must not modify.
     */
    public static ResourcePackStorage nativeActors(final List<NativeActorLibrary.Layer> layers, final BaseGameVersion baseGameVersion) throws IOException {
        final List<ResourcePack> topToBottom = new ArrayList<>();
        final Set<ResourcePack> servers = new HashSet<>();
        try {
            for (int index = layers.size() - 1; index >= 0; index--) {
                final NativeActorLibrary.Layer layer = layers.get(index);
                final InMemoryContent content = new InMemoryContent();
                // Each actor type builds its own storage over the same layers. Sharing the immutable file bytes
                // keeps one copy of every animation and controller instead of one per actor type.
                layer.resources().forEach(content::put);
                final ResourcePack pack = new ResourcePack(content);
                topToBottom.add(pack);
                if (layer.server()) {
                    servers.add(pack);
                }
            }
            final ResourcePackStorage storage = new ResourcePackStorage(topToBottom, List.of(), baseGameVersion, servers, Presentation.NATIVE);
            storage.setLoadedOnJavaClient();
            return storage;
        } catch (final RuntimeException invalid) {
            throw new IOException("Invalid native actor resource pack", invalid);
        }
    }

    public BaseGameVersion getBaseGameVersion() {
        return this.baseGameVersion;
    }

    public boolean isServerPack(final ResourcePack pack) {
        return this.serverPacks.contains(pack);
    }

    public Collection<ResourcePack> getPackStackBottomToTop() {
        return this.packStackBottomToTop;
    }

    public Collection<ResourcePack> getPackStackTopToBottom() {
        return this.packStackTopToBottom;
    }

    /**
     * Whether the converted stack goes to the Java client. START_GAME reads this before Java applies the pack, because
     * the pack waits for the block supplement that START_GAME defines.
     */
    public boolean isOfferedToJavaClient() {
        return this.offeredToJavaClient;
    }

    public void offerToJavaClient() {
        this.offeredToJavaClient = true;
    }

    public boolean isLoadedOnJavaClient() {
        return this.loadedOnJavaClient;
    }

    public Map<Integer, CustomBlockVisual> getCustomBlockVisuals() {
        return this.customBlockVisuals;
    }

    public void setCustomBlockVisuals(final Map<Integer, CustomBlockVisual> visuals) {
        this.customBlockVisuals = Map.copyOf(visuals);
    }

    public Map<String, Integer> getCustomBlockStateMappings() {
        return this.customBlockStateMappings;
    }

    public void setCustomBlockStateMappings(final Map<String, Integer> states) {
        this.customBlockStateMappings = Map.copyOf(states);
    }

    /** The frontend program token for the Java pack advertised for this stack. */
    public void setUiContextToken(final String token) {
        this.uiContextToken = token;
        this.uiContextGeneration = 0;
    }

    /** Accepts a frontend program only for this stack's advertised pack; another token withdraws native UI inputs. */
    public boolean confirmUiContext(final NativeUiContext.Confirmation confirmation) {
        final boolean matches = this.uiContextToken != null && this.uiContextToken.equals(confirmation.token());
        this.uiContextGeneration = matches ? confirmation.generation() : 0;
        return matches;
    }

    /**
     * The confirmed frontend generation for native UI inputs on a negotiated channel, or 0. Without one, the backend
     * keeps the vanilla presentation of that UI.
     */
    public static int nativeUiContext(final UserConnection user, final String channel) {
        final ResourcePackStorage resources = user.get(ResourcePackStorage.class);
        final ChannelStorage channels = user.get(ChannelStorage.class);
        return resources == null || channels == null || !channels.hasChannel(channel) ? 0 : resources.getUiContextGeneration();
    }

    /** The confirmed frontend generation that resolves native UI inputs for this stack, or 0. */
    public int getUiContextGeneration() {
        return this.isLoadedOnJavaClient() ? this.uiContextGeneration : 0;
    }

    public void setLoadedOnJavaClient() {
        this.loadedOnJavaClient = true;
    }

    public Map<String, Object> getConverterData() {
        return this.converterData;
    }

    public Content.LazyImage texture(final String path) {
        if (this.resources.textureSets().get(path) != null) {
            return Content.textureSetColor(this.resources, path);
        }
        return this.resources.texture(path, (layer, file) -> Content.of(layer.files()).readableImage(file));
    }

    public TextFormattingDefinitions getTextFormatting() {
        return this.textFormatting;
    }

    public synchronized JsonUiProgram getJsonUiProgram() {
        if (this.jsonUiProgram == null) {
            this.jsonUiProgram = new JsonUiProgram(this);
        }
        return this.jsonUiProgram;
    }

    public synchronized CookingUi getCookingUi() {
        if (this.cookingUi == null) {
            this.cookingUi = new CookingUi(this.getJsonUiProgram());
        }
        return this.cookingUi;
    }

    public synchronized ContainerUi getContainerUi() {
        if (this.containerUi == null) {
            this.containerUi = new ContainerUi(this.getJsonUiProgram());
        }
        return this.containerUi;
    }

    public synchronized ServerFormUi getServerFormUi() {
        if (this.serverFormUi == null) {
            this.serverFormUi = new ServerFormUi(this.getJsonUiProgram());
        }
        return this.serverFormUi;
    }

    public synchronized DataDrivenScreenUi getDataDrivenScreenUi() {
        if (this.dataDrivenScreenUi == null) {
            this.dataDrivenScreenUi = DataDrivenScreenUi.of(this.getPackStackBottomToTop());
        }
        return this.dataDrivenScreenUi;
    }

    /** A data-driven UI reload reads the definitions again on the next screen. */
    public synchronized void reloadDataDrivenScreenUi() {
        this.dataDrivenScreenUi = null;
    }

    public ScoreboardUiDefinitions getScoreboardUi() {
        return this.scoreboardUi;
    }

    public PackResources resources() {
        return this.resources;
    }

    public LanguageTable getTexts() {
        return this.resources.language("en_US");
    }

    public BlockCullingDefinitions getBlockCulling() {
        return this.blockCulling;
    }

    public VoxelShapeRegistry.Snapshot getVoxelShapes() {
        return this.voxelShapes;
    }

    public void setVoxelShapes(final VoxelShapeRegistry.Snapshot shapes) {
        this.voxelShapes = shapes;
    }

    public Map<String, ClientItem> getItems() {
        return this.registeredItems != null ? this.registeredItems : this.resources.items();
    }

    public void setRegisteredItems(final Map<String, ClientItem> items) {
        this.registeredItems = items;
    }

    public AttachableDefinitions getAttachables() {
        return this.attachables;
    }

    public TextureDefinitions getTextures() {
        return this.textures;
    }

    public StockSounds stockSounds() {
        return this.sounds;
    }

    public ParticleDefinitions getParticles() {
        return this.particles;
    }

    public ModelDefinitions getModels() {
        return this.models;
    }

    public FogDefinitions getFogs() {
        return this.fogs;
    }

    public BiomeDefinitions getBiomes() {
        return this.biomes;
    }

    public RenderControllerDefinitions getRenderControllers() {
        return this.renderControllers;
    }

}

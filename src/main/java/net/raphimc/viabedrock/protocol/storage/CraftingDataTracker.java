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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.StoredObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.HolderSet;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;

import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.block.CrafterContainer;
import net.raphimc.viabedrock.api.model.container.block.CraftingGridRecipes;
import net.raphimc.viabedrock.api.model.container.NativeRecipeDescriptor;
import net.raphimc.viabedrock.api.model.container.NativeRecipeCounter;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.util.Fnv1;
import net.raphimc.viabedrock.api.util.NativeStringMap;
import net.raphimc.viabedrock.api.util.NativeSort;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.JavaRecipeBook;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.AbilitiesIndex;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.pistonmaster.stackanvil.crafting.NativeRecipeSearch;
import net.raphimc.viabedrock.api.io.NbtUtf8;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.ItemRegistry;
import net.raphimc.viabedrock.protocol.model.PlayerRecipeContext;
import net.raphimc.viabedrock.protocol.model.NativeRecipeRegistry;
import net.raphimc.viabedrock.protocol.model.NativeCraftingContext;
import net.raphimc.viabedrock.protocol.model.recipe.*;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.rewriter.GameTypeRewriter;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.IdentityHashMap;
import java.util.Collections;
import java.util.Collection;
import java.util.Comparator;
import java.util.Arrays;
import java.util.TreeSet;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.function.Supplier;

public final class CraftingDataTracker extends StoredObject {

    private static final Set<String> EXCLUDED_UNLOCK_STATIONS = Set.of(
            "cartography_table", "smithing_table", "stonecutter", "deprecated", "campfire", "soul_campfire");

    private List<CraftingDataStorage> recipes = List.of();
    private List<BedrockItem> brewingReagents = List.of();
    private Map<CraftingDataStorage, List<NativeRecipeDescriptor>> recipeIngredients = new IdentityHashMap<>();
    private final Map<CraftingDataStorage, Integer> displayIds = new IdentityHashMap<>();
    private long catalogRevision;
    private RecipeCatalog displayedCatalog;
    private boolean displayedAllRecipes;
    private final Set<String> unlockedRecipeIds = new HashSet<>();
    private Map<Integer, RecipeDisplay> displayedRecipes = Map.of();
    private int nextDisplayId;
    private OutputCatalog outputCatalog;
    private PlayerSources playerSources;

    public CraftingDataTracker(final UserConnection user) {
        super(user);
    }

    public long catalogRevision() {
        return this.catalogRevision;
    }

    public List<CraftingDataStorage> getCraftingDataList() {
        return this.recipes;
    }

    public RecipeCatalog recipeCatalog(final Predicate<CraftingDataStorage> supported) {
        final boolean allVisible = this.recipeUnlocksDisabled();
        final List<CatalogEntry> entries = new ArrayList<>();
        for (final CraftingDataStorage data : this.recipes) {
            if (supported.test(data)) {
                entries.add(new CatalogEntry(this.displayIdFor(data), data, allVisible || this.isRecipeUnlocked(data)));
            }
        }
        return new RecipeCatalog(this, this.catalogRevision, entries);
    }

    public CraftingDataStorage getDisplayedRecipe(final int displayId) {
        final RecipeDisplay display = this.displayedRecipes.get(displayId);
        return display == null || this.displayedCatalog == null ? null : this.displayedCatalog.recipe(displayId);
    }

    /** Query the current native output index without depending on displayed recipes or placement capacity. */
    public boolean isOutputUnlocked(final BedrockItem query, final List<String> contexts) {
        return this.isOutputUnlocked(query, () -> contexts);
    }

    private boolean isOutputUnlocked(final BedrockItem query, final Supplier<List<String>> contexts) {
        return this.outputUnlocked(() -> this.outputCandidates(query, contexts.get()));
    }

    /** The player model's unlock query, through its prepared output lookup. */
    public boolean isPlayerOutputUnlocked(final BedrockItem query, final PlayerRecipeContext owner) {
        return this.outputUnlocked(() -> this.playerOutputCandidates(query, owner));
    }

    private boolean outputUnlocked(final Supplier<List<CraftingDataStorage>> candidates) {
        final var rules = this.user().get(GameRulesStorage.class);
        if (rules == null || !Boolean.TRUE.equals(rules.getGameRule("recipesUnlock"))) {
            return true;
        }
        return candidates.get().stream().anyMatch(this::isRecipeUnlocked);
    }

    /** {@link #outputCandidates} for the owner's recipe tags, read once per output during a preparation. */
    public List<CraftingDataStorage> playerOutputCandidates(final BedrockItem query, final PlayerRecipeContext owner) {
        final var preparation = owner.preparation();
        if (preparation == null) {
            return this.outputCandidates(query, owner.recipeTags(this));
        }
        List<CraftingDataStorage> candidates = preparation.candidates().get(query);
        if (candidates == null) {
            candidates = this.outputCandidates(query, owner.recipeTags(this));
            preparation.candidates().put(query, candidates);
        }
        return candidates;
    }

    /** Retain native output-index order, context order and recipe-ID deduplication before caller filtering. */
    public List<CraftingDataStorage> outputCandidates(final BedrockItem query, final List<String> contexts) {
        final var items = this.user().get(ItemRewriter.class);
        final RecipeOutputKey key = items.recipeOutputKey(query);
        if (key == null) {
            return List.of();
        }
        final var blocks = this.user().get(BlockStateRewriter.class);
        if (this.outputCatalog == null || this.outputCatalog.revision != this.catalogRevision
                || this.outputCatalog.items != items || this.outputCatalog.blocks != blocks) {
            final Map<RecipeOutputKey, NativeStringMap<OutputRecipe>> outputs = new HashMap<>();
            for (final CraftingDataStorage data : this.recipes) {
                final BedrockItem output = firstOutput(data.recipe());
                final RecipeOutputKey registered = items.recipeOutputRegistrationKey(output);
                if (registered != null) {
                    // The native per-output map replaces the recipe pointer by ID, even across station tags.
                    outputs.computeIfAbsent(registered, ignored -> new NativeStringMap<>(Fnv1::fnv1a_64))
                            .put(data.recipe().getUniqueId(), new OutputRecipe(data, output));
                }
            }
            final Map<RecipeOutputKey, List<OutputRecipe>> ordered = new HashMap<>();
            outputs.forEach((bucket, recipes) -> ordered.put(bucket, recipes.values()));
            this.outputCatalog = new OutputCatalog(this.catalogRevision, items, blocks, Map.copyOf(ordered));
        }
        final List<CraftingDataStorage> result = new ArrayList<>();
        final Set<String> identities = new HashSet<>();
        for (final String context : contexts) {
            for (final OutputRecipe recipe : this.outputCatalog.outputs.getOrDefault(key, List.of())) {
                if (context.equals(recipe.data.recipe().getRecipeTag())
                        && items.matchesStackIdentity(query, recipe.output)
                        && identities.add(recipe.data.recipe().getUniqueId())) {
                    result.add(recipe.data);
                }
            }
        }
        return List.copyOf(result);
    }

    /**
     * Count retained output recipes against the current native source collections.
     * Search, unlock and Instabuild policies belong to the owning player collection.
     */
    public int playerRecipeAvailability(final BedrockItem output, final BedrockItem selectedOutput,
                                        final Container owner, final boolean filtering, final boolean includeCursor) {
        return this.playerRecipeAvailability(output, selectedOutput, PlayerRecipeContext.forContainer(this.user(), owner), filtering, includeCursor);
    }

    public int playerRecipeAvailability(final BedrockItem output, final BedrockItem selectedOutput,
                                        final PlayerRecipeContext owner, final boolean filtering, final boolean includeCursor) {
        final var items = this.user().get(ItemRewriter.class);
        if (!items.isValidRecipeOutput(output)) {
            return 3;
        }
        return NativeRecipeCounter.availability(true, owner.workbench(), filtering,
                this.playerRecipeCandidates(output, owner), () -> this.playerInventory(owner, includeCursor, false),
                () -> items.matchesStackQuery(selectedOutput, output));
    }

    /** Evaluate a player category using current abilities, unlocks and every output candidate's grid requirement. */
    public int playerRecipeCategoryAvailability(final BedrockItem output, final BedrockItem selectedOutput,
                                                final Container owner, final boolean filtering, final boolean includeCursor) {
        return this.playerRecipeCategoryAvailability(output, selectedOutput, PlayerRecipeContext.forContainer(this.user(), owner), filtering, includeCursor);
    }

    public int playerRecipeCategoryAvailability(final BedrockItem output, final BedrockItem selectedOutput,
                                                final PlayerRecipeContext owner, final boolean filtering, final boolean includeCursor) {
        if (!this.isInstabuild()) {
            if (!this.isPlayerOutputUnlocked(output, owner)) {
                return 3;
            }
            if (!filtering && !this.playerRecipeCandidatesFit(output, owner)) {
                return 3;
            }
        }
        final int state = this.playerRecipeAvailability(output, selectedOutput, owner, filtering, includeCursor);
        return !filtering && state == 3 ? 2 : state;
    }

    /** Install the search policy with the player's current Instabuild ability. */
    public PlayerRecipeSearch playerRecipeSearch(final String query) {
        return this.playerRecipeSearch(NbtUtf8.encode(query));
    }

    public PlayerRecipeSearch playerRecipeSearch(final byte[] query) {
        return new PlayerRecipeSearch(query);
    }

    private boolean isInstabuild() {
        return this.user().get(EntityTracker.class).getClientPlayer().abilities().getBooleanValue(AbilitiesIndex.Instabuild);
    }

    private boolean playerRecipeCandidatesFit(final BedrockItem output, final PlayerRecipeContext owner) {
        final List<CraftingDataStorage> candidates = this.playerOutputCandidates(output, owner);
        return !candidates.isEmpty() && (owner.workbench() || candidates.stream().noneMatch(this::requiresCraftingTable));
    }

    private boolean requiresCraftingTable(final CraftingDataStorage data) {
        return data.recipe() instanceof ShapedRecipe shaped
                ? shaped.getWidth() >= 3 || shaped.getHeight() >= 3 : this.recipeIngredients(data).size() >= 5;
    }

    /** Display quantity is independent of availability and of the chosen bulk-craft candidate. */
    public int playerRecipeOutputCount(final BedrockItem output, final PlayerRecipeContext owner, final boolean includeCursor) {
        final var items = this.user().get(ItemRewriter.class);
        if (!items.isValidRecipeOutput(output)) {
            return 0;
        }
        owner.requireCurrent();
        final var player = this.user().get(EntityTracker.class).getClientPlayer();
        if (GameTypeRewriter.isCreativeMode(player.gameType(), this.user().get(GameSessionStorage.class).getLevelGameType())) {
            return output.amount();
        }
        final List<NativeRecipeCounter.Production> candidates = new ArrayList<>();
        for (final CraftingDataStorage data : this.playerOutputCandidates(output, owner)) {
            final BedrockItem result = firstOutput(data.recipe());
            if (result != null && result.amount() != 0) {
                candidates.add(new NativeRecipeCounter.Production(this.preparedRecipeCandidate(data), result.amount()));
            }
        }
        return NativeRecipeCounter.quantity(candidates, this.playerInventory(owner, includeCursor, true)).outputCount();
    }

    private List<NativeRecipeCounter.Candidate> playerRecipeCandidates(final BedrockItem output, final PlayerRecipeContext owner) {
        return this.playerOutputCandidates(output, owner).stream().map(this::preparedRecipeCandidate).toList();
    }

    /**
     * Retains one source capture per collection order across preparations and openings. An equal capture of the same
     * recipe revision and registries counts the same way, so its matches and counts carry over until a source,
     * recipe or registry changes.
     */
    private NativeRecipeCounter.Inventory playerInventory(final PlayerRecipeContext owner, final boolean includeCursor,
                                                          final boolean quantityOrder) {
        final int slot = (includeCursor ? 1 : 0) | (quantityOrder ? 2 : 0);
        final var preparation = owner.preparation();
        if (preparation != null && preparation.inventories()[slot] != null) {
            return preparation.inventories()[slot];
        }
        List<NativeRecipeCounter.Source> sources = owner.sources(includeCursor);
        if (quantityOrder) {
            sources = sources.stream().sorted(Comparator.comparingInt(source -> switch (source.collection()) {
                case CraftingInputContainer -> 0;
                case CursorContainer -> 1;
                case HotbarContainer -> 2;
                case InventoryContainer -> 3;
                default -> throw new IllegalArgumentException("Unsupported player count source");
            })).toList();
        }
        final var items = this.user().get(ItemRewriter.class);
        final var blocks = this.user().get(BlockStateRewriter.class);
        if (this.playerSources == null || !this.playerSources.current(this.catalogRevision, items, blocks)) {
            this.playerSources = new PlayerSources(this.catalogRevision, items, items.getItemRegistry(), blocks);
        }
        final NativeRecipeCounter.Inventory inventory = this.playerSources.inventory(slot, sources);
        if (preparation != null) {
            preparation.inventories()[slot] = inventory;
        }
        return inventory;
    }

    /** Select and snapshot a recipe without moving any source or granting it a request identity. */
    public RecipePreview playerRecipePreview(final BedrockItem output, final PlayerRecipeContext owner) {
        owner.requireCurrent();
        final var candidates = NativeSort.sorted(this.outputCandidates(output, owner.recipeTags(this)).stream()
                .filter(data -> data.recipe() instanceof ShapedRecipe || data.recipe() instanceof ShapelessRecipe)
                .toList(), Comparator.comparingInt(data -> data.recipe().getPriority()));
        final var items = this.user().get(ItemRewriter.class);
        final var sources = owner.sources(true);
        final int selected = NativeRecipeCounter.select(candidates.stream().map(this::playerRecipeCandidate).toList(),
                owner.workbench(), sources, item -> {
                    final var key = items.recipeKey(item);
                    return key == null ? 0 : key.descriptorHash();
                });
        if (selected < 0) {
            return null;
        }
        final var data = candidates.get(selected);
        final var descriptors = this.recipeIngredients(data);
        final List<ItemDescriptor> ingredients = data.recipe() instanceof ShapedRecipe shaped
                ? shaped.getIngredients() : ((ShapelessRecipe) data.recipe()).getIngredients();
        final int size = owner.workbench() ? 3 : 2;
        final int width = data.recipe() instanceof ShapedRecipe shaped ? shaped.getWidth() : size;
        final String preferred = this.preferredRecipeFamily(sources);
        final var registry = this.recipeRegistry();
        final Map<Integer, BedrockItem> slots = new HashMap<>();
        slots.put(0, Objects.requireNonNull(firstOutput(data.recipe())).copy());
        for (int index = 0; index < descriptors.size(); index++) {
            final var descriptor = descriptors.get(index);
            if (descriptor.isEmpty(registry)) {
                continue;
            }
            final var preview = descriptor.preview(registry, preferred, ingredients.get(index).amount());
            if (preview == null) {
                continue;
            }
            final var stack = items.createRecipePreview(preview.descriptor(), preview.amount());
            if (!stack.isEmpty()) {
                slots.put(1 + index / width * size + index % width, stack);
            }
        }
        return new RecipePreview(data, slots);
    }

    private String preferredRecipeFamily(final List<NativeRecipeCounter.Source> sources) {
        final var items = this.user().get(ItemRewriter.class).getItemRegistry();
        final Set<String> tags = Set.of("minecraft:logs", "minecraft:planks", "minecraft:wooden_slabs");
        final var prefixes = new TreeSet<String>((first, second) -> Arrays.compareUnsigned(NbtUtf8.encode(first), NbtUtf8.encode(second)));
        for (final var source : sources) {
            if (source.collection() != ContainerEnumName.InventoryContainer && source.collection() != ContainerEnumName.HotbarContainer) {
                continue;
            }
            for (final var stack : source.items()) {
                final var definition = items.definition(stack);
                if (stack.isEmpty() || definition == null) {
                    continue;
                }
                final String prefix = NativeRecipeDescriptor.familyPrefix(definition.identifier());
                if (!prefix.isEmpty() && ("minecraft:bamboo_block".equals(items.associatedBlock(definition))
                        || items.tags(definition).stream().anyMatch(tags::contains))) {
                    prefixes.add(prefix);
                }
            }
        }
        return prefixes.isEmpty() ? "oak" : prefixes.first();
    }

    public NativeRecipeCounter.Candidate playerRecipeCandidate(final CraftingDataStorage data) {
        final List<NativeRecipeDescriptor> positions = this.recipeIngredients(data);
        final List<ItemDescriptor> ingredients = switch (data.recipe()) {
            case ShapedRecipe shaped -> shaped.getIngredients();
            case ShapelessRecipe shapeless -> shapeless.getIngredients();
            case SmithingRecipe smithing -> List.of(smithing.getTemplate(), smithing.getBaseIngredient(), smithing.getAdditionIngredient());
            default -> throw new IllegalArgumentException("Unsupported player recipe");
        };
        return new NativeRecipeCounter.Candidate(data.recipe().getPriority(), this.requiresCraftingTable(data), new NativeRecipeCounter.Recipe() {
            @Override
            public int ingredientCount() {
                return positions.size();
            }

            @Override
            public boolean emptyIngredient(final int index) {
                return positions.get(index).isEmpty(CraftingDataTracker.this.recipeRegistry());
            }

            @Override
            public boolean matchesIngredient(final int index, final BedrockItem item) {
                return CraftingDataTracker.this.matchesRetainedIngredient(positions.get(index), item);
            }

            @Override
            public int ingredientAmount(final int index) {
                return ingredients.get(index).amount();
            }
        });
    }

    /**
     * {@link #playerRecipeCandidate} for a retained source capture. It shares counts by recipe and matches by resolved
     * descriptor value, and reads each captured stack's descriptor once.
     */
    private NativeRecipeCounter.Candidate preparedRecipeCandidate(final CraftingDataStorage data) {
        final NativeRecipeCounter.Candidate candidate = this.playerRecipeCandidate(data);
        final List<NativeRecipeDescriptor> positions = this.recipeIngredients(data);
        final NativeRecipeCounter.Recipe recipe = candidate.recipe();
        return new NativeRecipeCounter.Candidate(candidate.priority(), candidate.requiresCraftingTable(), new NativeRecipeCounter.Recipe() {
            @Override
            public int ingredientCount() {
                return recipe.ingredientCount();
            }

            @Override
            public boolean emptyIngredient(final int index) {
                return recipe.emptyIngredient(index);
            }

            @Override
            public boolean matchesIngredient(final int index, final BedrockItem item) {
                final PlayerSources sources = CraftingDataTracker.this.playerSources;
                return positions.get(index).matchesSource(item, sources.registry, sources::descriptor);
            }

            @Override
            public int ingredientAmount(final int index) {
                return recipe.ingredientAmount(index);
            }

            @Override
            public Object identity() {
                return data;
            }

            @Override
            public Object ingredientKey(final int index) {
                return positions.get(index).resolved(CraftingDataTracker.this.playerSources.registry);
            }
        });
    }

    public ItemRecipeDescriptor craftDescriptor(final CraftingDataStorage data, final int index,
                                                final ItemRecipeDescriptor source) {
        return this.recipeIngredients(data).get(index).craftDescriptor(source, this.recipeRegistry());
    }

    private static BedrockItem firstOutput(final Recipe recipe) {
        final List<BedrockItem> outputs = switch (recipe) {
            case ShapedRecipe shaped -> shaped.getResults();
            case ShapelessRecipe shapeless -> shapeless.getResults();
            case SmithingRecipe smithing -> List.of(smithing.getResult());
            default -> List.of();
        };
        return outputs.isEmpty() ? null : outputs.getFirst();
    }

    public void sendJavaGhostRecipe(final UserConnection user,
            final int containerId, final int displayId) {
        final RecipeDisplay display = this.displayedRecipes.get(displayId);
        if (display == null || this.getDisplayedRecipe(displayId) != display.data()) {
            return;
        }
        final PacketWrapper packet = PacketWrapper.create(
                ClientboundPackets26_4.PLACE_GHOST_RECIPE, user);
        packet.write(Types.VAR_INT, containerId);
        this.writeRecipeDisplay(packet, display);
        packet.send(BedrockProtocol.class);
    }

    public void updateCraftingDataList(final List<CraftingDataStorage> recipes, final boolean clear) {
        final long revision = Math.incrementExact(this.catalogRevision);
        final List<CraftingDataStorage> registered = new ArrayList<>();
        final Set<RecipeRegistrationKey> identities = new HashSet<>();
        final Set<Integer> networkIds = new HashSet<>();
        final Map<CraftingDataStorage, List<NativeRecipeDescriptor>> ingredients = new IdentityHashMap<>();
        if (!clear) {
            ingredients.putAll(this.recipeIngredients);
            for (final CraftingDataStorage data : this.recipes) {
                registered.add(data);
                identities.add(registrationKey(data));
                networkIds.add(data.networkId());
            }
        }
        for (final CraftingDataStorage data : recipes) {
            final RecipeRegistrationKey identity = registrationKey(data);
            // Native network registration rejects either conflict before inserting
            // either key. Rejected entries cannot claim an otherwise unused key.
            if (data.networkId() == 0 || identities.contains(identity) || networkIds.contains(data.networkId())) {
                continue;
            }
            final List<ItemDescriptor> inputs = switch (data.recipe()) {
                case ShapedRecipe recipe -> recipe.getIngredients();
                case ShapelessRecipe recipe -> recipe.getIngredients();
                case SmithingRecipe recipe -> List.of(recipe.getTemplate(), recipe.getBaseIngredient(), recipe.getAdditionIngredient());
                default -> null;
            };
            if (inputs != null) {
                ingredients.put(data, inputs.stream()
                        .map(input -> NativeRecipeDescriptor.resolve(input, this::recipeRegistry)).toList());
            }
            identities.add(identity);
            networkIds.add(data.networkId());
            registered.add(data);
        }
        this.recipes = List.copyOf(registered);
        this.recipeIngredients = ingredients;
        final Set<CraftingDataStorage> retained = Collections.newSetFromMap(new IdentityHashMap<>());
        retained.addAll(registered);
        this.displayIds.keySet().retainAll(retained);
        this.catalogRevision = revision;
    }

    /** Return this registration's owned ingredient positions, including retained lazy name resolution. */
    public List<NativeRecipeDescriptor> recipeIngredients(final CraftingDataStorage data) {
        final List<NativeRecipeDescriptor> ingredients = this.recipeIngredients.get(data);
        if (ingredients == null) {
            throw new IllegalArgumentException("Recipe does not own registered crafting ingredients");
        }
        return ingredients;
    }

    private NativeRecipeRegistry recipeRegistry() {
        return new NativeRecipeRegistry(this.user().get(ItemRewriter.class).getItemRegistry(),
                this.user().get(BlockStateRewriter.class));
    }

    private static RecipeRegistrationKey registrationKey(final CraftingDataStorage data) {
        return new RecipeRegistrationKey(data.recipe().getUniqueId(), data.recipe().getRecipeTag());
    }

    public void updateUnlockedRecipes(final int type, final List<String> ids) {
        if (type < 1 || type > 4) {
            return;
        }
        final long revision = Math.incrementExact(this.catalogRevision);
        switch (type) {
            // Initial and newly unlocked batches both add IDs. Only the latter shows a toast.
            case 1, 2 -> {
                // A missing ID must not unlock a future registration with the same name.
                final Set<String> requested = new HashSet<>(ids);
                for (final CraftingDataStorage data : this.recipes) {
                    final String id = data.recipe().getUniqueId();
                    if (!EXCLUDED_UNLOCK_STATIONS.contains(data.recipe().getRecipeTag()) && requested.remove(id)) {
                        this.unlockedRecipeIds.add(id);
                    }
                    if (requested.isEmpty()) {
                        break;
                    }
                }
            }
            case 3 -> this.unlockedRecipeIds.removeAll(ids);
            case 4 -> this.unlockedRecipeIds.clear();
            default -> { }
        }
        this.catalogRevision = revision;
    }

    int displayIdFor(final CraftingDataStorage data) {
        return this.displayIds.computeIfAbsent(data, ignored -> {
            if (this.nextDisplayId == Integer.MAX_VALUE) {
                throw new IllegalStateException("Recipe identities are exhausted");
            }
            return this.nextDisplayId++;
        });
    }

    private boolean recipeUnlocksDisabled() {
        final GameRulesStorage rules = this.user().get(GameRulesStorage.class);
        return rules != null && Boolean.FALSE.equals(rules.getGameRule("recipesUnlock"));
    }

    void refreshRecipeUnlocks() {
        // Bedrock keeps the open book stable across rule changes and reevaluates it on open.
        if (this.displayedCatalog != null && this.displayedAllRecipes != this.recipeUnlocksDisabled()) {
            this.catalogRevision = Math.incrementExact(this.catalogRevision);
            this.sendJavaRecipeBook(this.user(), this.user().get(ItemRewriter.class), Set.of());
        }
    }

    boolean isRecipeUnlocked(final CraftingDataStorage data) {
        return data.alwaysUnlocked()
                || this.unlockedRecipeIds.contains(data.recipe().getUniqueId());
    }

    public void updateBrewingReagents(final List<BedrockItem> reagents, final boolean clear) {
        if (clear) {
            this.brewingReagents = List.copyOf(reagents);
        } else {
            final List<BedrockItem> combined = new ArrayList<>(this.brewingReagents);
            combined.addAll(reagents);
            this.brewingReagents = List.copyOf(combined);
        }
    }

    public boolean isBrewingReagent(final BedrockItem item) {
        return this.brewingReagents.stream().anyMatch(reagent -> reagent.identifier() == item.identifier());
    }

    public CraftingDataStorage getRecipeData(final Container container, final String tag) {
        if (!"smithing_table".equals(tag)) {
            final RecipeMatch craft = "crafting_table".equals(tag) ? this.getRecipeMatch(container)
                    : this.getRecipeMatch(container, List.of(tag));
            return craft == null ? null : craft.data();
        }
        for (final CraftingDataStorage data : this.recipes) {
            if (data.recipe().getRecipeTag().equals(tag)
                    && (data.type() == RecipeType.SMITHING_TRIM
                            || data.type() == RecipeType.SMITHING_TRANSFORM)
                    && this.matchesSmithing(container, (SmithingRecipe) data.recipe())) {
                return data;
            }
        }
        return null;
    }

    /** Query the current block at the owning screen's position, rather than deriving tags from its Java type. */
    public List<String> recipeContexts(final Container container) {
        if (container.position() == null) {
            return NativeCraftingContext.DEFAULT_TAGS;
        }
        final int state = this.user().get(ChunkTracker.class).getBlockState(container.position());
        final var components = this.user().get(BlockStateRewriter.class).blockComponents(state);
        return components != null && components.get("minecraft:crafting_table") instanceof CompoundTag crafting
                ? NativeCraftingContext.read(crafting).tags() : NativeCraftingContext.DEFAULT_TAGS;
    }

    public RecipeMatch getRecipeMatch(final Container container) {
        return this.getRecipeMatch(container, this.recipeContexts(container));
    }

    private RecipeMatch getRecipeMatch(final Container container, final List<String> contexts) {
        final int gridWidth = container instanceof InventoryContainer ? 2 : 3;
        final BedrockItem[] inputs = new BedrockItem[gridWidth * gridWidth];
        for (int slot = 0; slot < inputs.length; slot++) {
            inputs[slot] = this.input(container, slot);
        }
        final var items = this.user().get(ItemRewriter.class);
        final var maps = this.user().get(MapTracker.class);
        RecipeMatch selected = null;
        for (final CraftingDataStorage data : this.recipes) {
            if (!contexts.contains(data.recipe().getRecipeTag())) {
                continue;
            }
            if (selected != null) {
                final int priority = Integer.compare(data.recipe().getPriority(), selected.data().recipe().getPriority());
                // A matching dynamic recipe wins a tie with a static declaration, as for the compass map upgrade.
                final boolean preferDynamic = data.type() == RecipeType.MULTI && selected.data().type() != RecipeType.MULTI;
                if (priority > 0 || (priority == 0 && !preferDynamic)) {
                    continue;
                }
            }
            if (data.type() == RecipeType.MULTI) {
                final RecipeMatch dynamic = CraftingGridRecipes.match(data, inputs, items, maps);
                if (dynamic != null) {
                    selected = dynamic;
                }
                continue;
            }
            final int[] amounts = switch (data.type()) {
                case SHAPELESS, USER_DATA_SHAPELESS -> matchShapeless(
                        ((ShapelessRecipe) data.recipe()).getIngredients(), inputs,
                        (index, descriptor, item) -> this.matchesRegisteredIngredient(data, index, descriptor, item));
                case SHAPED -> matchShaped(
                        (ShapedRecipe) data.recipe(), inputs, gridWidth,
                        (index, descriptor, item) -> this.matchesRegisteredIngredient(data, index, descriptor, item));
                default -> null;
            };
            if (amounts != null) {
                selected = new RecipeMatch(data, amounts);
            }
        }
        return selected;
    }

    private boolean matchesSmithing(final Container container, final SmithingRecipe recipe) {
        return this.matches(recipe.getTemplate(), container.getItem(53))
                && this.matches(recipe.getBaseIngredient(), container.getItem(51))
                && this.matches(recipe.getAdditionIngredient(), container.getItem(52));
    }

    static int[] matchShapeless(final List<ItemDescriptor> ingredients,
            final BedrockItem[] inputs,
            final IngredientMatcher matches) {
        if (ingredients.size() > inputs.length) {
            return null;
        }
        final int[] amounts = new int[inputs.length];
        return assignIngredient(ingredients, inputs, matches, amounts, 0) ? amounts : null;
    }

    private static boolean assignIngredient(final List<ItemDescriptor> ingredients,
            final BedrockItem[] inputs,
            final IngredientMatcher matches,
            final int[] amounts,
            final int index) {
        if (index == ingredients.size()) {
            for (int slot = 0; slot < inputs.length; slot++) {
                if (amounts[slot] == 0 && !inputs[slot].isEmpty()) {
                    return false;
                }
            }
            return true;
        }
        final ItemDescriptor ingredient = ingredients.get(index);
        for (int slot = 0; slot < inputs.length; slot++) {
            if (amounts[slot] == 0 && !inputs[slot].isEmpty()
                    && ingredient.amount() > 0 && matches.matches(index, ingredient, inputs[slot])) {
                amounts[slot] = ingredient.amount();
                if (assignIngredient(ingredients, inputs, matches, amounts, index + 1)) {
                    return true;
                }
                amounts[slot] = 0;
            }
        }
        return false;
    }

    static int[] matchShaped(final ShapedRecipe recipe,
            final BedrockItem[] inputs,
            final IngredientMatcher matches) {
        return matchShaped(recipe, inputs, 3, matches);
    }

    static int[] matchShaped(final ShapedRecipe recipe,
            final BedrockItem[] inputs, final int gridWidth,
            final IngredientMatcher matches) {
        final int height = recipe.getHeight();
        final int width = recipe.getWidth();
        if (width == 0 || height == 0 || width > gridWidth || height > gridWidth) {
            return null;
        }
        for (int startY = 0; startY <= gridWidth - height; startY++) {
            for (int startX = 0; startX <= gridWidth - width; startX++) {
                final int[] amounts = matchPattern(inputs, recipe, startX, startY, false, gridWidth, matches);
                if (amounts != null) {
                    return amounts;
                }
                if (recipe.isMirrored()) {
                    final int[] mirrored = matchPattern(inputs, recipe, startX, startY, true, gridWidth, matches);
                    if (mirrored != null) {
                        return mirrored;
                    }
                }
            }
        }
        return null;
    }

    private static int[] matchPattern(
            final BedrockItem[] inputs,
            final ShapedRecipe recipe,
            final int startX,
            final int startY,
            final boolean mirror,
            final int gridWidth,
            final IngredientMatcher matches) {
        final int[] amounts = new int[inputs.length];
        for (int y = 0; y < gridWidth; y++) {
            for (int x = 0; x < gridWidth; x++) {
                final int py = y - startY;
                final int px = x - startX;
                final int slot = y * gridWidth + x;
                final BedrockItem item = inputs[slot];
                if (py < 0 || py >= recipe.getHeight() || px < 0 || px >= recipe.getWidth()) {
                    if (!item.isEmpty()) {
                        return null;
                    }
                } else {
                    final int column = mirror ? recipe.getWidth() - 1 - px : px;
                    final int index = py * recipe.getWidth() + column;
                    final ItemDescriptor ingredient = recipe.getIngredients().get(index);
                    if (!matches.matches(index, ingredient, item)) {
                        return null;
                    }
                    amounts[slot] = item.isEmpty() ? 0 : ingredient.amount();
                }
            }
        }
        return amounts;
    }

    private BedrockItem input(final Container container, final int index) {
        if (container instanceof InventoryContainer) {
            return this.user().get(InventoryTracker.class).getHudContainer().getItem(28 + index);
        }
        if (container instanceof CrafterContainer) {
            // The crafter grid has no result slot before it.
            return container.getItem(index);
        }
        return container.getItem(container.bedrockSlot(index + 1));
    }

    private boolean matchesRegisteredIngredient(final CraftingDataStorage data, final int index,
                                                final ItemDescriptor descriptor, final BedrockItem item) {
        return this.matchesRetainedIngredient(this.recipeIngredients(data).get(index), item)
                && (item.isEmpty() || item.amount() >= descriptor.amount());
    }

    private boolean matchesRetainedIngredient(final NativeRecipeDescriptor descriptor, final BedrockItem item) {
        final var items = this.user().get(ItemRewriter.class);
        final var registry = new NativeRecipeRegistry(items.getItemRegistry(), this.user().get(BlockStateRewriter.class));
        return descriptor.matchesSource(item, registry, items::recipeDescriptor);
    }

    private boolean matches(final ItemDescriptor descriptor, final BedrockItem item) {
        return descriptor.matchesItem(this.user(), item)
                && (item.isEmpty() || item.amount() >= descriptor.amount());
    }

    public List<NativeToastQueue.RecipeEntry> recipeToastItems(final Map<CraftingDataStorage, BedrockItem> results) {
        final ItemRewriter rewriter = this.user().get(ItemRewriter.class);
        final List<NativeToastQueue.RecipeEntry> items = new ArrayList<>();
        results.forEach((data, result) -> {
            final Item item = rewriter.javaItem(result);
            final String identifier = item.isEmpty() ? null : BedrockProtocol.MAPPINGS.getJavaItems().inverse().get(item.identifier());
            if (identifier != null) {
                final RecipeBookStation station = RecipeBookStation.fromTag(data.recipe().getRecipeTag());
                items.add(new NativeToastQueue.RecipeEntry(identifier, station.descriptionKey));
            }
        });
        return items;
    }

    /** Resolve each name in grant order, preferring the crafting table over the three cooking stations. */
    public Map<CraftingDataStorage, BedrockItem> recipeToasts(final int type, final List<String> ids, final boolean creative,
                                                             final boolean recipesUnlock, final boolean showRecipeMessages) {
        if (type != 2 || creative || !recipesUnlock || !showRecipeMessages || ids.isEmpty()) {
            return Map.of();
        }
        final Set<String> requested = new HashSet<>(ids);
        final Map<RecipeRegistrationKey, OutputRecipe> results = new HashMap<>();
        for (final CraftingDataStorage data : this.recipes) {
            if (!requested.contains(data.recipe().getUniqueId())) {
                continue;
            }
            final List<BedrockItem> outputs = switch (data.recipe()) {
                case ShapedRecipe shaped -> shaped.getResults();
                case ShapelessRecipe shapeless -> shapeless.getResults();
                default -> List.of();
            };
            if (!outputs.isEmpty()) {
                results.put(registrationKey(data), new OutputRecipe(data, outputs.getFirst()));
            }
        }
        final Set<Long> listed = new HashSet<>();
        final Map<CraftingDataStorage, BedrockItem> entries = new LinkedHashMap<>();
        for (final String id : ids) {
            for (final RecipeBookStation station : RecipeBookStation.values()) {
                final OutputRecipe match = results.get(new RecipeRegistrationKey(id, station.tag()));
                if (match == null) {
                    continue;
                }
                final BedrockItem result = match.output();
                if (listed.add((long) result.identifier() << 16 | result.data() & 0xFFFF)) {
                    entries.put(match.data(), result);
                }
                if (station == RecipeBookStation.CRAFTING_TABLE) {
                    break;
                }
            }
        }
        return entries;
    }

    public void sendJavaUpdateRecipes(final UserConnection user) {
        this.sendJavaUpdateRecipes(user, Set.of());
    }

    /** Java shows its recipe toast for book entries with the notification flag. */
    public void sendJavaUpdateRecipes(final UserConnection user, final Set<CraftingDataStorage> toastRecipes) {
        final ItemRewriter rewriter = user.get(ItemRewriter.class);
        final List<StonecutterEntry> entries = new ArrayList<>();
        for (final CraftingDataStorage data : this.recipes) {
            if (!(data.recipe() instanceof ShapelessRecipe recipe)
                    || !"stonecutter".equals(recipe.getRecipeTag())
                    || recipe.getIngredients().size() != 1
                    || recipe.getResults().isEmpty()) {
                continue;
            }
            final ItemDescriptor descriptor = recipe.getIngredients().get(0);
            final HolderSet inputs = javaIngredient(rewriter, descriptor);
            if (inputs == null || inputs.ids().length == 0) {
                continue;
            }
            final Item javaOutput = rewriter.javaItem(recipe.getResults().get(0));
            if (javaOutput.isEmpty()) {
                continue;
            }
            for (final int inputId : inputs.ids()) {
                entries.add(new StonecutterEntry(inputId, javaOutput));
            }
        }

        final PacketWrapper packet =
                PacketWrapper.create(ClientboundPackets26_4.UPDATE_RECIPES, user);
        final Map<String, int[]> propertySets = this.smithingPropertySets(rewriter);
        final int[] reagents = this.brewingReagentIds(rewriter);
        if (reagents.length > 0) {
            propertySets.put("minecraft:brewing_reagent", reagents);
        }
        packet.write(Types.VAR_INT, propertySets.size()); // property sets
        for (final Map.Entry<String, int[]> set : propertySets.entrySet()) {
            packet.write(Types.STRING, set.getKey());
            packet.write(Types.VAR_INT_ARRAY_PRIMITIVE, set.getValue());
        }
        packet.write(Types.VAR_INT, entries.size());
        for (final StonecutterEntry entry : entries) {
            writeStonecutterRecipe(packet, entry.inputId(),
                    BedrockProtocol.MAPPINGS.getJavaSlotDisplayId("minecraft:item_stack"), entry.output());
        }
        packet.send(BedrockProtocol.class);
        this.sendJavaRecipeBook(user, rewriter, toastRecipes);
    }

    private void sendJavaRecipeBook(final UserConnection user, final ItemRewriter rewriter, final Set<CraftingDataStorage> toastRecipes) {
        final Map<Integer, RecipeDisplay> current = this.prepareJavaRecipeBook(rewriter);

        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.RECIPE_BOOK_ADD, user);
        packet.write(Types.VAR_INT, current.size());
        for (final Map.Entry<Integer, RecipeDisplay> entry : current.entrySet()) {
            final RecipeDisplay display = entry.getValue();
            packet.write(Types.VAR_INT, entry.getKey());
            this.writeRecipeDisplay(packet, display);
            packet.write(Types.OPTIONAL_VAR_INT, display.bookEntry().group());
            packet.write(Types.VAR_INT, display.bookEntry().category());
            packet.write(Types.BOOLEAN, true);
            packet.write(Types.VAR_INT, (int) display.ingredients().stream()
                    .filter(holder -> holder.ids().length > 0).count());
            for (final HolderSet ingredient : display.ingredients()) {
                if (ingredient.ids().length > 0) {
                    packet.write(Types.HOLDER_SET, ingredient);
                }
            }
            packet.write(Types.BYTE, (byte) (toastRecipes.contains(display.data()) ? 1 : 0)); // notification flag
        }
        packet.write(Types.BOOLEAN, true); // Replace the previous recipe book
        packet.send(BedrockProtocol.class);
    }

    Map<Integer, RecipeDisplay> prepareJavaRecipeBook(final ItemRewriter rewriter) {
        final List<RecipeDisplay> displays = this.recipeBookDisplays(rewriter);
        final RecipeCatalog catalog = this.recipeCatalog(data -> true);
        final Map<Integer, RecipeDisplay> current = new LinkedHashMap<>();
        for (final RecipeDisplay display : displays) {
            current.put(this.displayIdFor(display.data()), display);
        }
        this.displayedCatalog = catalog;
        this.displayedAllRecipes = this.recipeUnlocksDisabled();
        this.displayedRecipes = Collections.unmodifiableMap(current);
        return this.displayedRecipes;
    }

    List<RecipeDisplay> recipeBookDisplays(final ItemRewriter rewriter) {
        return this.recipeBookDisplays(rewriter, BedrockProtocol.MAPPINGS.getJavaRecipeBook());
    }

    List<RecipeDisplay> recipeBookDisplays(final ItemRewriter rewriter, final JavaRecipeBook book) {
        final Map<RecipeBookStation, Integer> stationItems = new EnumMap<>(RecipeBookStation.class);
        for (final RecipeBookStation station : RecipeBookStation.values()) {
            final Integer stationId = rewriter.getItems().get("minecraft:" + station.tag());
            if (stationId != null) {
                final Item javaStation = rewriter.javaItem(new BedrockItem(stationId));
                if (!javaStation.isEmpty()) {
                    stationItems.put(station, javaStation.identifier());
                }
            }
        }
        final List<RecipeDisplay> displays = new ArrayList<>();
        final Map<Integer, RecipeGroup> groups = new HashMap<>();
        final boolean allVisible = this.recipeUnlocksDisabled();
        for (final CraftingDataStorage data : this.recipes) {
            final RecipeBookStation station = RecipeBookStation.fromTag(data.recipe().getRecipeTag());
            if (station == null || !allVisible && !this.isRecipeUnlocked(data)) {
                continue;
            }
            final Integer javaStationId = stationItems.get(station);
            if (javaStationId == null) {
                continue;
            }
            final List<ItemDescriptor> ingredients;
            final BedrockItem output;
            final int width;
            final int height;
            if (station == RecipeBookStation.CRAFTING_TABLE && data.recipe() instanceof ShapedRecipe shaped) {
                if (shaped.getResults().isEmpty()) {
                    continue;
                }
                width = shaped.getWidth();
                height = shaped.getHeight();
                if (width == 0 || height == 0 || width > 3 || height > 3) {
                    continue;
                }
                ingredients = shaped.getIngredients();
                output = shaped.getResults().get(0);
            } else if (data.recipe() instanceof ShapelessRecipe shapeless) {
                if (shapeless.getResults().isEmpty() || shapeless.getIngredients().isEmpty()
                        || (station == RecipeBookStation.CRAFTING_TABLE
                            ? shapeless.getIngredients().size() > 9 : shapeless.getIngredients().size() != 1)) {
                    continue;
                }
                width = 0;
                height = 0;
                ingredients = shapeless.getIngredients();
                output = shapeless.getResults().get(0);
            } else {
                continue;
            }
            final Item javaOutput = rewriter.javaItem(output);
            if (javaOutput.isEmpty()) {
                continue;
            }
            final List<HolderSet> holders = new ArrayList<>(ingredients.size());
            boolean representable = true;
            for (final ItemDescriptor ingredient : ingredients) {
                final HolderSet holder = javaIngredient(rewriter, ingredient);
                if (holder == null || (station != RecipeBookStation.CRAFTING_TABLE && holder.ids().length == 0)) {
                    representable = false;
                    break;
                }
                holders.add(holder);
            }
            if (representable) {
                final String identifier = rewriter.itemIdentifier(output);
                JavaRecipeBook.Entry entry = identifier != null && identifier.startsWith("minecraft:")
                        ? book.lookup(station.tag(), javaOutput.identifier(), width == 0) : null;
                if (entry != null && entry.group() != null) {
                    entry = groups.computeIfAbsent(entry.group(), ignored -> new RecipeGroup()).add(entry.category(), displays.size());
                }
                displays.add(new RecipeDisplay(data, width, height, holders,
                        javaOutput, station, javaStationId, entry != null ? entry : station.fallback()));
            }
        }
        return List.copyOf(displays);
    }

    private void writeRecipeDisplay(final PacketWrapper packet, final RecipeDisplay display) {
        writeRecipeDisplay(packet, display, BedrockProtocol.MAPPINGS::getJavaSlotDisplayId);
    }

    static void writeRecipeDisplay(final PacketWrapper packet, final RecipeDisplay display,
            final ToIntFunction<String> slotDisplayId) {
        final boolean cooking = display.station() != RecipeBookStation.CRAFTING_TABLE;
        packet.write(Types.VAR_INT, cooking ? 2 : display.width() == 0 ? 0 : 1);
        if (!cooking) {
            if (display.width() != 0) {
                packet.write(Types.VAR_INT, display.width());
                packet.write(Types.VAR_INT, display.height());
            }
            packet.write(Types.VAR_INT, display.ingredients().size());
        }
        for (final HolderSet ingredient : display.ingredients()) {
            writeIngredientDisplay(packet, ingredient, slotDisplayId);
        }
        if (cooking) {
            packet.write(Types.VAR_INT, slotDisplayId.applyAsInt("minecraft:any_fuel"));
        }
        packet.write(Types.VAR_INT, slotDisplayId.applyAsInt("minecraft:item_stack"));
        packet.write(VersionedTypes.V26_4.itemTemplate, display.output());
        packet.write(Types.VAR_INT, slotDisplayId.applyAsInt("minecraft:item"));
        packet.write(Types.VAR_INT, display.craftingStationId());
        if (cooking) {
            // CraftingData does not transmit cooking time or experience. These Java display
            // fields do not drive cooking: ContainerSetData and the server own that state.
            packet.write(Types.VAR_INT, 0);
            packet.write(Types.FLOAT, 0F);
        }
    }

    static short javaDisplayAuxValue(final int auxValue) {
        return auxValue >= 0 && auxValue < Short.MAX_VALUE ? (short) auxValue : 0;
    }

    static HolderSet javaIngredient(final ItemRewriter rewriter,
            final ItemDescriptor ingredient) {
        if (ingredient instanceof ItemDescriptor.InvalidDescriptor) {
            return HolderSet.of(new int[0]);
        }
        if (ingredient instanceof ItemDescriptor.ItemNameDescriptor named) {
            // Servers also spell names as "minecraft:stone:0"; the native lookup parses that auxiliary suffix.
            final var lookup = rewriter.getItemRegistry().lookup(named.fullName(), named.auxValue());
            if (lookup.definition() == null) {
                return null;
            }
            final Item javaItem = rewriter.javaItem(new BedrockItem(lookup.definition().id(), javaDisplayAuxValue(lookup.auxiliary()), (byte) 1));
            return javaItem.isEmpty() ? null : HolderSet.of(new int[] {javaItem.identifier()});
        }
        final Predicate<Collection<String>> tagMatcher;
        if (ingredient instanceof ItemDescriptor.ItemTagDescriptor tagged) {
            tagMatcher = tags -> tags.contains(tagged.itemTag());
        } else if (ingredient instanceof ItemDescriptor.MolangDescriptor molang) {
            final RecipeMolangExpression query = RecipeMolangExpression.compile(molang.tagExpression()).orElse(null);
            if (query == null) {
                return null;
            }
            tagMatcher = query::matches;
        } else {
            return null;
        }
        final var registry = rewriter.getItemRegistry();
        final int[] ids = registry.definitions().stream()
                .filter(definition -> tagMatcher.test(registry.tags(definition)))
                .map(definition -> rewriter.createDefinitionItem(definition, 0, 1))
                .filter(item -> !item.isEmpty())
                .mapToInt(item -> rewriter.javaItem(item).identifier())
                .filter(id -> id > 0)
                .distinct()
                .sorted()
                .toArray();
        return ids.length == 0 ? null : HolderSet.of(ids);
    }

    private static void writeIngredientDisplay(final PacketWrapper packet, final HolderSet ingredient,
            final ToIntFunction<String> slotDisplayId) {
        final int[] ids = ingredient.ids();
        if (ids.length == 0) {
            packet.write(Types.VAR_INT,
                    slotDisplayId.applyAsInt("minecraft:empty"));
        } else if (ids.length == 1) {
            packet.write(Types.VAR_INT,
                    slotDisplayId.applyAsInt("minecraft:item"));
            packet.write(Types.VAR_INT, ids[0]);
        } else {
            packet.write(Types.VAR_INT,
                    slotDisplayId.applyAsInt("minecraft:tag"));
            packet.write(Types.HOLDER_SET, ingredient);
        }
    }

    /**
     * Java's brewing stand admits an item into its ingredient slot only if it is in the brewing_reagent property set.
     * Bedrock lists its reagents in the potion and container mixes of CRAFTING_DATA.
     */
    int[] brewingReagentIds(final ItemRewriter rewriter) {
        final Set<Integer> javaIds = new LinkedHashSet<>();
        for (final BedrockItem reagent : this.brewingReagents) {
            final Item javaItem = rewriter.javaItem(reagent);
            if (!javaItem.isEmpty()) {
                javaIds.add(javaItem.identifier());
            }
        }
        return javaIds.stream().mapToInt(Integer::intValue).toArray();
    }

    /**
     * Java's smithing menu admits a template, base or addition only if the item is in the matching recipe property set,
     * so without these sets no item can be placed in a smithing table. Build them from the Bedrock smithing recipes.
     */
    Map<String, int[]> smithingPropertySets(final ItemRewriter rewriter) {
        final Map<String, Set<ItemDescriptor>> descriptors = new LinkedHashMap<>();
        for (final String key : List.of("minecraft:smithing_template", "minecraft:smithing_base", "minecraft:smithing_addition")) {
            descriptors.put(key, new LinkedHashSet<>());
        }
        for (final CraftingDataStorage data : this.recipes) {
            if (data.recipe() instanceof SmithingRecipe recipe) {
                descriptors.get("minecraft:smithing_template").add(recipe.getTemplate());
                descriptors.get("minecraft:smithing_base").add(recipe.getBaseIngredient());
                descriptors.get("minecraft:smithing_addition").add(recipe.getAdditionIngredient());
            }
        }
        final Map<String, int[]> sets = new LinkedHashMap<>();
        if (descriptors.values().stream().allMatch(Set::isEmpty)) {
            return sets;
        }
        for (final Map.Entry<String, Set<ItemDescriptor>> entry : descriptors.entrySet()) {
            final Set<Integer> javaIds = new LinkedHashSet<>();
            for (final int bedrockId : rewriter.getItems().values()) {
                final BedrockItem item = new BedrockItem(bedrockId);
                if (entry.getValue().stream().anyMatch(descriptor -> descriptor.matchesItem(this.user(), item))) {
                    final Item javaItem = rewriter.javaItem(item);
                    if (!javaItem.isEmpty()) {
                        javaIds.add(javaItem.identifier());
                    }
                }
            }
            sets.put(entry.getKey(), javaIds.stream().mapToInt(Integer::intValue).toArray());
        }
        return sets;
    }

    static void writeStonecutterRecipe(final PacketWrapper packet, final int inputId,
            final int outputDisplayId, final Item output) {
        packet.write(Types.HOLDER_SET, HolderSet.of(new int[]{inputId}));
        packet.write(Types.VAR_INT, outputDisplayId);
        packet.write(VersionedTypes.V26_4.itemTemplate, output);
    }

    private record StonecutterEntry(int inputId, Item output) { }

    private static final class RecipeGroup {

        // The largest Java 26.4.1 alternative grid has 32 recipes. Bedrock expands some dyes to hundreds.
        private static final int MAX_ALTERNATIVES = 32;
        private int size;
        private JavaRecipeBook.Entry page;

        private JavaRecipeBook.Entry add(final int category, final int displayIndex) {
            if (this.size++ % MAX_ALTERNATIVES == 0) {
                this.page = new JavaRecipeBook.Entry(category, displayIndex);
            }
            return this.page;
        }

    }

    record RecipeDisplay(CraftingDataStorage data, int width, int height,
            List<HolderSet> ingredients, Item output, RecipeBookStation station, int craftingStationId,
            JavaRecipeBook.Entry bookEntry) { }

    enum RecipeBookStation {
        CRAFTING_TABLE("crafting_table", 3, "CraftingTable"),
        FURNACE("furnace", 6, "Furnace"),
        BLAST_FURNACE("blast_furnace", 8, "BlastFurnace"),
        SMOKER("smoker", 9, "Smoker");

        private final String tag;
        private final JavaRecipeBook.Entry fallback;
        private final String descriptionKey;

        RecipeBookStation(final String tag, final int category, final String description) {
            this.descriptionKey = "recipeToast.newUnlock.description" + description;
            this.tag = tag;
            this.fallback = new JavaRecipeBook.Entry(category, null);
        }

        String tag() {
            return this.tag;
        }

        JavaRecipeBook.Entry fallback() {
            return this.fallback;
        }

        static RecipeBookStation fromTag(final String tag) {
            for (final RecipeBookStation station : values()) {
                if (station.tag.equals(tag)) {
                    return station;
                }
            }
            return null;
        }
    }

    private record OutputRecipe(CraftingDataStorage data, BedrockItem output) { }

    private record OutputCatalog(long revision, ItemRewriter items, BlockStateRewriter blocks,
                                 Map<RecipeOutputKey, List<OutputRecipe>> outputs) { }

    public record CatalogEntry(int id, CraftingDataStorage data, boolean unlocked) { }

    /** An action can use this snapshot only on its original connection and catalog revision. */
    public static final class RecipeCatalog {

        private final CraftingDataTracker owner;
        private final long revision;
        private final List<CatalogEntry> entries;
        private final Map<Integer, CatalogEntry> byId;

        private RecipeCatalog(final CraftingDataTracker owner, final long revision, final List<CatalogEntry> entries) {
            this.owner = owner;
            this.revision = revision;
            this.entries = List.copyOf(entries);
            final Map<Integer, CatalogEntry> byId = new HashMap<>();
            for (final CatalogEntry entry : entries) {
                if (byId.put(entry.id, entry) != null) {
                    throw new IllegalArgumentException("Ambiguous recipe catalog identity");
                }
            }
            this.byId = Map.copyOf(byId);
        }

        public List<CatalogEntry> entries() {
            return this.entries;
        }

        public long revision() {
            return this.revision;
        }

        public boolean current(final CraftingDataTracker tracker) {
            return this.owner == tracker && this.revision == tracker.catalogRevision;
        }

        public CraftingDataStorage recipe(final int id) {
            final CatalogEntry entry = this.byId.get(id);
            return this.current(this.owner) && entry != null && entry.unlocked ? entry.data : null;
        }

    }

    /** Retain the installed search mode while reading current rules, recipes and ingredients at evaluation. */
    public final class PlayerRecipeSearch {
        private final boolean instabuild;
        private NativeRecipeSearch query;

        private PlayerRecipeSearch(final byte[] query) {
            this.instabuild = CraftingDataTracker.this.isInstabuild();
            this.updateQuery(query);
        }

        /** Editing the live model query does not reinstall its captured search policy. */
        public void updateQuery(final String query) {
            this.updateQuery(NbtUtf8.encode(query));
        }

        public void updateQuery(final byte[] query) {
            this.query = new NativeRecipeSearch(query, this.instabuild
                    ? NativeRecipeSearch.Mode.PLAYER_SUBSTRING : NativeRecipeSearch.Mode.PLAYER_WORD_PREFIX);
        }

        /** Bind both real item producers; the search preserves their native short-circuit order. */
        public int availability(final BedrockItem output, final BedrockItem selectedOutput, final Container owner,
                                final boolean filtering, final boolean includeCursor) {
            return this.availability(output, selectedOutput, PlayerRecipeContext.forContainer(CraftingDataTracker.this.user(), owner), filtering, includeCursor);
        }

        public int availability(final BedrockItem output, final BedrockItem selectedOutput, final PlayerRecipeContext owner,
                                final boolean filtering, final boolean includeCursor) {
            return this.availability(output, selectedOutput, owner, filtering, includeCursor,
                    () -> NbtUtf8.encode(CraftingDataTracker.this.user().get(ItemRewriter.class).itemSecondaryDescription(output)));
        }

        /** Bind the connection's selected-definition name while leaving secondary description production lazy. */
        public int availability(final BedrockItem output, final BedrockItem selectedOutput, final Container owner,
                                final boolean filtering, final boolean includeCursor, final Supplier<byte[]> secondaryDescription) {
            return this.availability(output, selectedOutput, PlayerRecipeContext.forContainer(CraftingDataTracker.this.user(), owner), filtering, includeCursor, secondaryDescription);
        }

        public int availability(final BedrockItem output, final BedrockItem selectedOutput, final PlayerRecipeContext owner,
                                final boolean filtering, final boolean includeCursor, final Supplier<byte[]> secondaryDescription) {
            return this.availability(output, selectedOutput, owner, filtering, includeCursor,
                    () -> NbtUtf8.encode(CraftingDataTracker.this.user().get(ItemRewriter.class).itemPrimaryName(output)), secondaryDescription);
        }

        /** The item definition supplies its primary name and secondary description lazily. */
        public int availability(final BedrockItem output, final BedrockItem selectedOutput, final Container owner,
                                final boolean filtering, final boolean includeCursor,
                                final Supplier<byte[]> primaryName, final Supplier<byte[]> secondaryDescription) {
            return this.availability(output, selectedOutput, PlayerRecipeContext.forContainer(CraftingDataTracker.this.user(), owner), filtering, includeCursor, primaryName, secondaryDescription);
        }

        public int availability(final BedrockItem output, final BedrockItem selectedOutput, final PlayerRecipeContext owner,
                                final boolean filtering, final boolean includeCursor,
                                final Supplier<byte[]> primaryName, final Supplier<byte[]> secondaryDescription) {
            if (!this.instabuild && !this.unlocked(output, owner)) {
                final var rules = CraftingDataTracker.this.user().get(GameRulesStorage.class);
                if (rules != null && Boolean.TRUE.equals(rules.getGameRule("recipesUnlock"))
                        && (Boolean.TRUE.equals(rules.getGameRule("doLimitedCrafting")) || this.query.isEmpty())) {
                    return 3;
                }
            }
            final int searchState;
            if (this.query.isEmpty()) {
                searchState = 1;
            } else if (!CraftingDataTracker.this.user().get(ItemRewriter.class).isValidRecipeOutput(output)
                    || !this.query.matches(primaryName, secondaryDescription)) {
                searchState = 3;
            } else {
                searchState = !this.instabuild && this.unlocked(output, owner) ? 0 : 1;
            }
            // The native callbacks count even after a search miss.
            final int countState = CraftingDataTracker.this.playerRecipeAvailability(output, selectedOutput, owner, filtering, includeCursor);
            if (searchState == 3 || countState == 3 && filtering) {
                return 3;
            }
            if (countState == 2 || countState == 3) {
                return this.instabuild || CraftingDataTracker.this.playerRecipeCandidatesFit(output, owner) ? 2 : 3;
            }
            return searchState == 0 || countState == 0 ? 0 : 1;
        }

        private boolean unlocked(final BedrockItem output, final PlayerRecipeContext owner) {
            return CraftingDataTracker.this.isPlayerOutputUnlocked(output, owner);
        }
    }

    /** Source captures counted against one recipe revision and one pair of item and block registries. */
    private static final class PlayerSources {
        private final long revision;
        private final ItemRewriter items;
        private final ItemRegistry itemRegistry;
        private final BlockStateRewriter blocks;
        private final NativeRecipeRegistry registry;
        private final NativeRecipeCounter.Inventory[] inventories = new NativeRecipeCounter.Inventory[4];
        // Keys are the captured copies inside retained inventories, which nothing else can reach or change.
        private final Map<BedrockItem, ItemRecipeDescriptor> descriptors = new IdentityHashMap<>();

        private PlayerSources(final long revision, final ItemRewriter items, final ItemRegistry itemRegistry,
                              final BlockStateRewriter blocks) {
            this.revision = revision;
            this.items = items;
            this.itemRegistry = itemRegistry;
            this.blocks = blocks;
            this.registry = new NativeRecipeRegistry(itemRegistry, blocks);
        }

        private boolean current(final long revision, final ItemRewriter items, final BlockStateRewriter blocks) {
            return this.revision == revision && this.items == items && this.itemRegistry == items.getItemRegistry()
                    && this.blocks == blocks;
        }

        private NativeRecipeCounter.Inventory inventory(final int slot, final List<NativeRecipeCounter.Source> sources) {
            final NativeRecipeCounter.Inventory retained = this.inventories[slot];
            if (retained != null && retained.sources().equals(sources)) {
                return retained;
            }
            if (retained != null) {
                // Other captures read their descriptors again on demand.
                this.descriptors.clear();
            }
            final NativeRecipeCounter.Inventory inventory = NativeRecipeCounter.Inventory.of(sources, item -> {
                final ItemRecipeDescriptor descriptor = this.descriptor(item);
                return descriptor != null ? descriptor.key().descriptorHash() : 0;
            });
            this.inventories[slot] = inventory;
            return inventory;
        }

        private ItemRecipeDescriptor descriptor(final BedrockItem item) {
            if (this.descriptors.containsKey(item)) {
                return this.descriptors.get(item);
            }
            final ItemRecipeDescriptor descriptor = this.items.recipeDescriptor(item);
            this.descriptors.put(item, descriptor);
            return descriptor;
        }
    }

    private record RecipeRegistrationKey(String name, String tag) { }

    @FunctionalInterface
    interface IngredientMatcher {
        boolean matches(int index, ItemDescriptor descriptor, BedrockItem item);
    }

    public record RecipeMatch(CraftingDataStorage data, int[] amounts, List<BedrockItem> results) {

        public RecipeMatch(final CraftingDataStorage data, final int[] amounts) {
            this(data, amounts, switch (data.recipe()) {
                case ShapedRecipe shaped -> shaped.getResults();
                case ShapelessRecipe shapeless -> shapeless.getResults();
                default -> List.of();
            });
        }

        public BedrockItem preview() {
            return this.results.isEmpty() ? BedrockItem.empty() : this.results.getFirst();
        }

    }

    public record RecipePreview(CraftingDataStorage recipe, Map<Integer, BedrockItem> slots) {
        public RecipePreview {
            Objects.requireNonNull(recipe);
            final Map<Integer, BedrockItem> owned = new HashMap<>();
            slots.forEach((slot, item) -> owned.put(slot, item.copy()));
            slots = Map.copyOf(owned);
        }

        @Override
        public Map<Integer, BedrockItem> slots() {
            final Map<Integer, BedrockItem> copy = new HashMap<>();
            this.slots.forEach((slot, item) -> copy.put(slot, item.copy()));
            return Map.copyOf(copy);
        }
    }

}

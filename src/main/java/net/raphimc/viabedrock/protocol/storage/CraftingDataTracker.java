/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StoredObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.HolderSet;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;

import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.recipe.*;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.IdentityHashMap;
import java.util.Collections;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

public final class CraftingDataTracker extends StoredObject {

    private List<CraftingDataStorage> recipes = List.of();
    private final Map<CraftingDataStorage, Integer> displayIds = new IdentityHashMap<>();
    private long catalogRevision;
    private RecipeCatalog displayedCatalog;
    private final Set<String> unlockedRecipeIds = new HashSet<>();
    private Map<Integer, RecipeDisplay> displayedRecipes = Map.of();
    private int nextDisplayId;
    private OutputCatalog outputCatalog;

    public CraftingDataTracker(final UserConnection user) {
        super(user);
    }

    public List<CraftingDataStorage> getCraftingDataList() {
        return this.recipes;
    }

    public RecipeCatalog recipeCatalog(final Predicate<CraftingDataStorage> supported) {
        final List<CatalogEntry> entries = new ArrayList<>();
        for (final CraftingDataStorage data : this.recipes) {
            if (supported.test(data)) {
                entries.add(new CatalogEntry(this.displayIdFor(data), data, this.isRecipeUnlocked(data)));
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
        final var rules = this.user().get(GameRulesStorage.class);
        if (rules == null || !Boolean.TRUE.equals(rules.getGameRule("recipesUnlock"))) {
            return true;
        }
        final var items = this.user().get(ItemRewriter.class);
        final RecipeOutputKey key = items.recipeOutputKey(query);
        if (key == null) {
            return false;
        }
        final var blocks = this.user().get(BlockStateRewriter.class);
        if (this.outputCatalog == null || this.outputCatalog.revision != this.catalogRevision
                || this.outputCatalog.items != items || this.outputCatalog.blocks != blocks) {
            final Map<RecipeOutputKey, Map<String, OutputRecipe>> outputs = new HashMap<>();
            for (final CraftingDataStorage data : this.recipes) {
                final BedrockItem output = firstOutput(data.recipe());
                final RecipeOutputKey registered = items.recipeOutputRegistrationKey(output);
                if (registered != null) {
                    // The native per-output map replaces the recipe pointer by ID, even across station tags.
                    outputs.computeIfAbsent(registered, ignored -> new HashMap<>())
                            .put(data.recipe().getUniqueId(), new OutputRecipe(data, output));
                }
            }
            outputs.replaceAll((ignored, recipes) -> Map.copyOf(recipes));
            this.outputCatalog = new OutputCatalog(this.catalogRevision, items, blocks, Map.copyOf(outputs));
        }
        for (final OutputRecipe recipe : this.outputCatalog.outputs.getOrDefault(key, Map.of()).values()) {
            if (contexts.contains(recipe.data.recipe().getRecipeTag())
                    && items.matchesStackIdentity(query, recipe.output) && this.isRecipeUnlocked(recipe.data)) {
                return true;
            }
        }
        return false;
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
                ClientboundPackets26_3.PLACE_GHOST_RECIPE, user);
        packet.write(Types.VAR_INT, containerId);
        this.writeRecipeDisplay(packet, display);
        packet.send(BedrockProtocol.class);
    }

    public void updateCraftingDataList(final List<CraftingDataStorage> recipes, final boolean clear) {
        final long revision = Math.incrementExact(this.catalogRevision);
        final List<CraftingDataStorage> registered = new ArrayList<>();
        final Set<RecipeRegistrationKey> identities = new HashSet<>();
        final Set<Integer> networkIds = new HashSet<>();
        if (!clear) {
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
            identities.add(identity);
            networkIds.add(data.networkId());
            registered.add(data);
        }
        this.recipes = List.copyOf(registered);
        final Set<CraftingDataStorage> retained = Collections.newSetFromMap(new IdentityHashMap<>());
        retained.addAll(registered);
        this.displayIds.keySet().retainAll(retained);
        this.catalogRevision = revision;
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
            case 1 -> {
                this.unlockedRecipeIds.clear();
                this.unlockedRecipeIds.addAll(ids);
            }
            case 2 -> this.unlockedRecipeIds.addAll(ids);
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

    boolean isRecipeUnlocked(final CraftingDataStorage data) {
        return data.alwaysUnlocked()
                || this.unlockedRecipeIds.contains(data.recipe().getUniqueId());
    }

    public CraftingDataStorage getRecipeData(final Container container, final String tag) {
        if (!"smithing_table".equals(tag)) {
            final RecipeMatch craft = this.getRecipeMatch(container, tag);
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

    public RecipeMatch getRecipeMatch(final Container container, final String tag) {
        final int gridWidth = container instanceof InventoryContainer ? 2 : 3;
        final BedrockItem[] inputs = new BedrockItem[gridWidth * gridWidth];
        for (int slot = 0; slot < inputs.length; slot++) {
            inputs[slot] = this.input(container, slot);
        }
        RecipeMatch selected = null;
        for (final CraftingDataStorage data : this.recipes) {
            if (!data.recipe().getRecipeTag().equals(tag)) {
                continue;
            }
            final int[] amounts = switch (data.type()) {
                case SHAPELESS, USER_DATA_SHAPELESS -> matchShapeless(
                        ((ShapelessRecipe) data.recipe()).getIngredients(), inputs, this::matches);
                case SHAPED -> matchShaped(
                        (ShapedRecipe) data.recipe(), inputs, gridWidth, this::matches);
                default -> null;
            };
            if (amounts != null && (selected == null
                    || data.recipe().getPriority() < selected.data().recipe().getPriority())) {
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
            final BiPredicate<ItemDescriptor, BedrockItem> matches) {
        if (ingredients.size() > inputs.length) {
            return null;
        }
        final int[] amounts = new int[inputs.length];
        return assignIngredient(ingredients, inputs, matches, amounts, 0) ? amounts : null;
    }

    private static boolean assignIngredient(final List<ItemDescriptor> ingredients,
            final BedrockItem[] inputs,
            final BiPredicate<ItemDescriptor, BedrockItem> matches,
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
                    && ingredient.amount() > 0 && matches.test(ingredient, inputs[slot])) {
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
            final BiPredicate<ItemDescriptor, BedrockItem> matches) {
        return matchShaped(recipe, inputs, 3, matches);
    }

    static int[] matchShaped(final ShapedRecipe recipe,
            final BedrockItem[] inputs, final int gridWidth,
            final BiPredicate<ItemDescriptor, BedrockItem> matches) {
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
            final BiPredicate<ItemDescriptor, BedrockItem> matches) {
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
                    final ItemDescriptor ingredient = recipe.getIngredients().get(py * recipe.getWidth() + column);
                    if (!matches.test(ingredient, item)) {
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
        return container.getItem(container.bedrockSlot(index + 1));
    }

    private boolean matches(final ItemDescriptor descriptor, final BedrockItem item) {
        return descriptor.matchesItem(this.user(), item)
                && (item.isEmpty() || item.amount() >= descriptor.amount());
    }

    public void sendJavaUpdateRecipes(final UserConnection user) {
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
            final HolderSet inputs = this.javaIngredient(rewriter, descriptor);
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
                PacketWrapper.create(ClientboundPackets26_3.UPDATE_RECIPES, user);
        packet.write(Types.VAR_INT, 0); // property sets
        packet.write(Types.VAR_INT, entries.size());
        for (final StonecutterEntry entry : entries) {
            writeStonecutterRecipe(packet, entry.inputId(),
                    BedrockProtocol.MAPPINGS.getJavaSlotDisplayId("minecraft:item_stack"), entry.output());
        }
        packet.send(BedrockProtocol.class);
        this.sendJavaRecipeBook(user, rewriter);
    }

    private void sendJavaRecipeBook(final UserConnection user, final ItemRewriter rewriter) {
        final Map<Integer, RecipeDisplay> current = this.prepareJavaRecipeBook(rewriter);

        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_3.RECIPE_BOOK_ADD, user);
        packet.write(Types.VAR_INT, current.size());
        for (final Map.Entry<Integer, RecipeDisplay> entry : current.entrySet()) {
            final RecipeDisplay display = entry.getValue();
            packet.write(Types.VAR_INT, entry.getKey());
            this.writeRecipeDisplay(packet, display);
            packet.write(Types.OPTIONAL_VAR_INT, null);
            packet.write(Types.VAR_INT, display.station().category());
            packet.write(Types.BOOLEAN, true);
            packet.write(Types.VAR_INT, (int) display.ingredients().stream()
                    .filter(holder -> holder.ids().length > 0).count());
            for (final HolderSet ingredient : display.ingredients()) {
                if (ingredient.ids().length > 0) {
                    packet.write(Types.HOLDER_SET, ingredient);
                }
            }
            packet.write(Types.BYTE, (byte) 0);
        }
        packet.write(Types.BOOLEAN, true); // Replace the previous recipe book
        packet.send(BedrockProtocol.class);
    }

    Map<Integer, RecipeDisplay> prepareJavaRecipeBook(final ItemRewriter rewriter) {
        final List<RecipeDisplay> displays = this.recipeBookDisplays(rewriter);
        final RecipeCatalog catalog = this.recipeCatalog(data -> true);
        final Map<Integer, RecipeDisplay> current = new HashMap<>();
        for (final RecipeDisplay display : displays) {
            current.put(this.displayIdFor(display.data()), display);
        }
        this.displayedCatalog = catalog;
        this.displayedRecipes = Map.copyOf(current);
        return this.displayedRecipes;
    }

    List<RecipeDisplay> recipeBookDisplays(final ItemRewriter rewriter) {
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
        for (final CraftingDataStorage data : this.recipes) {
            final RecipeBookStation station = RecipeBookStation.fromTag(data.recipe().getRecipeTag());
            if (station == null || !this.isRecipeUnlocked(data)) {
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
            if (rewriter.javaItem(output).isEmpty()) {
                continue;
            }
            final List<HolderSet> holders = new ArrayList<>(ingredients.size());
            boolean representable = true;
            for (final ItemDescriptor ingredient : ingredients) {
                final HolderSet holder = this.javaIngredient(rewriter, ingredient);
                if (holder == null || (station != RecipeBookStation.CRAFTING_TABLE && holder.ids().length == 0)) {
                    representable = false;
                    break;
                }
                holders.add(holder);
            }
            if (representable) {
                displays.add(new RecipeDisplay(data, width, height, holders,
                        rewriter.javaItem(output), station, javaStationId));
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
        packet.write(VersionedTypes.V26_3.itemTemplate, display.output());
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

    private HolderSet javaIngredient(final ItemRewriter rewriter,
            final ItemDescriptor ingredient) {
        if (ingredient instanceof ItemDescriptor.InvalidDescriptor) {
            return HolderSet.of(new int[0]);
        }
        if (ingredient instanceof ItemDescriptor.ItemNameDescriptor named) {
            final Integer id = rewriter.getItems().get(named.fullName());
            if (id == null) {
                return null;
            }
            final short data = javaDisplayAuxValue(named.auxValue());
            final Item javaItem = rewriter.javaItem(new BedrockItem(id, data, (byte) 1));
            return javaItem.isEmpty() ? null : HolderSet.of(new int[] {javaItem.identifier()});
        }
        final Predicate<Set<String>> tagMatcher;
        if (ingredient instanceof ItemDescriptor.ItemTagDescriptor tagged) {
            tagMatcher = tags -> tags.contains(tagged.itemTag());
        } else if (ingredient instanceof ItemDescriptor.MolangDescriptor molang) {
            final MolangTagQuery query = MolangTagQuery.parse(molang.tagExpression()).orElse(null);
            if (query == null) {
                return null;
            }
            tagMatcher = query::matches;
        } else {
            return null;
        }
        final int[] ids = rewriter.getItems().entrySet().stream()
                .filter(entry -> {
                    final Set<String> tags = BedrockProtocol.MAPPINGS
                            .getBedrockItemTags().get(entry.getKey());
                    return tags != null && tagMatcher.test(tags);
                })
                .map(Map.Entry::getValue)
                .mapToInt(id -> rewriter.javaItem(new BedrockItem(id)).identifier())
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

    static void writeStonecutterRecipe(final PacketWrapper packet, final int inputId,
            final int outputDisplayId, final Item output) {
        packet.write(Types.HOLDER_SET, HolderSet.of(new int[]{inputId}));
        packet.write(Types.VAR_INT, outputDisplayId);
        packet.write(VersionedTypes.V26_3.itemTemplate, output);
    }

    private record StonecutterEntry(int inputId, Item output) { }

    record RecipeDisplay(CraftingDataStorage data, int width, int height,
            List<HolderSet> ingredients, Item output, RecipeBookStation station, int craftingStationId) { }

    enum RecipeBookStation {
        CRAFTING_TABLE("crafting_table", 3), FURNACE("furnace", 6),
        BLAST_FURNACE("blast_furnace", 8), SMOKER("smoker", 9);

        private final String tag;
        private final int category;

        RecipeBookStation(final String tag, final int category) {
            this.tag = tag;
            this.category = category;
        }

        String tag() {
            return this.tag;
        }

        int category() {
            return this.category;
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
                                 Map<RecipeOutputKey, Map<String, OutputRecipe>> outputs) { }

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

    private record RecipeRegistrationKey(String name, String tag) { }

    public record RecipeMatch(CraftingDataStorage data, int[] amounts) { }

}

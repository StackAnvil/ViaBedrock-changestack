// THIS FILE IS AUTO-GENERATED. DO NOT EDIT!
package net.raphimc.viabedrock.protocol.data.enums.bedrock.generated;

import com.viaversion.viaversion.libs.fastutil.ints.Int2ObjectMap;
import com.viaversion.viaversion.libs.fastutil.ints.Int2ObjectOpenHashMap;

public enum ContainerEnumName {

    AnvilInputContainer(0),
    AnvilMaterialContainer(1),
    AnvilResultPreviewContainer(2),
    SmithingTableInputContainer(3),
    SmithingTableMaterialContainer(4),
    SmithingTableResultPreviewContainer(5),
    ArmorContainer(6),
    LevelEntityContainer(7),
    BeaconPaymentContainer(8),
    BrewingStandInputContainer(9),
    BrewingStandResultContainer(10),
    BrewingStandFuelContainer(11),
    CombinedHotbarAndInventoryContainer(12),
    CraftingInputContainer(13),
    CraftingOutputPreviewContainer(14),
    RecipeConstructionContainer(15),
    RecipeNatureContainer(16),
    RecipeItemsContainer(17),
    RecipeFoodContainer(18),
    RecipeBlocksContainer(19),
    RecipeFurnaceItemsContainer(20),
    RecipeSearchContainer(21),
    RecipeSearchBarContainer(22),
    RecipeEquipmentContainer(23),
    RecipeBookContainer(24),
    EnchantingInputContainer(25),
    EnchantingMaterialContainer(26),
    FurnaceFuelContainer(27),
    FurnaceIngredientContainer(28),
    FurnaceResultContainer(29),
    HorseEquipContainer(30),
    HotbarContainer(31),
    InventoryContainer(32),
    ShulkerBoxContainer(33),
    TradeIngredient1Container(34),
    TradeIngredient2Container(35),
    TradeResultPreviewContainer(36),
    OffhandContainer(37),
    CompoundCreatorInput(38),
    CompoundCreatorOutputPreview(39),
    ElementConstructorOutputPreview(40),
    MaterialReducerInput(41),
    MaterialReducerOutput(42),
    LabTableInput(43),
    LoomInputContainer(44),
    LoomDyeContainer(45),
    LoomMaterialContainer(46),
    LoomResultPreviewContainer(47),
    BlastFurnaceIngredientContainer(48),
    SmokerIngredientContainer(49),
    Trade2Ingredient1Container(50),
    Trade2Ingredient2Container(51),
    Trade2ResultPreviewContainer(52),
    GrindstoneInputContainer(53),
    GrindstoneAdditionalContainer(54),
    GrindstoneResultPreviewContainer(55),
    StonecutterInputContainer(56),
    StonecutterResultPreviewContainer(57),
    CartographyInputContainer(58),
    CartographyAdditionalContainer(59),
    CartographyResultPreviewContainer(60),
    BarrelContainer(61),
    CursorContainer(62),
    CreatedOutputContainer(63),
    SmithingTableTemplateContainer(64),
    CrafterLevelEntityContainer(65),
    DynamicContainer(66),
    ;

    private static final Int2ObjectMap<ContainerEnumName> BY_VALUE = new Int2ObjectOpenHashMap<>();

    static {
        for (ContainerEnumName value : values()) {
            if (!BY_VALUE.containsKey(value.value)) {
                BY_VALUE.put(value.value, value);
            }
        }
    }

    public static ContainerEnumName getByValue(final int value) {
        return BY_VALUE.get(value);
    }

    public static ContainerEnumName getByValue(final int value, final ContainerEnumName fallback) {
        return BY_VALUE.getOrDefault(value, fallback);
    }

    public static ContainerEnumName getByName(final String name) {
        for (ContainerEnumName value : values()) {
            if (value.name().equalsIgnoreCase(name)) {
                return value;
            }
        }
        return null;
    }

    public static ContainerEnumName getByName(final String name, final ContainerEnumName fallback) {
        for (ContainerEnumName value : values()) {
            if (value.name().equalsIgnoreCase(name)) {
                return value;
            }
        }
        return fallback;
    }

    private final int value;

    ContainerEnumName(final ContainerEnumName value) {
        this(value.value);
    }

    ContainerEnumName(final int value) {
        this.value = value;
    }

    public int getValue() {
        return this.value;
    }

}

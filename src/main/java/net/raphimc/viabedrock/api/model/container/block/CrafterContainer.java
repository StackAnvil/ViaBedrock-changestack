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
package net.raphimc.viabedrock.api.model.container.block;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ShortTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;

import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.CraftingDataTracker;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.recipe.ShapedRecipe;
import net.raphimc.viabedrock.protocol.model.recipe.ShapelessRecipe;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;

public class CrafterContainer extends Container {

    /** Java's crafter menu shows its result in slot 45 after the grid and the player inventory. */
    public static final int JAVA_RESULT_SLOT = 45;

    private BedrockItem preview = BedrockItem.empty();

    public CrafterContainer(
            final UserConnection user, final byte containerId, final TextComponent title, final BlockPosition position) {
        super(
                user,
                containerId,
                ContainerType.CRAFTER,
                title,
                position,
                9,
                CustomBlockTags.CRAFTER);

        final boolean[] disabledSlots = this.getCrafterMetadata();
        for (short i = 0; i < 9; i++) {
            final boolean disabled = disabledSlots[i];

            final PacketWrapper setData =
                    PacketWrapper.create(ClientboundPackets26_4.CONTAINER_SET_DATA, user);
            setData.write(Types.VAR_INT, (int) this.javaContainerId());
            setData.write(Types.SHORT, i);
            setData.write(Types.SHORT, (short) (disabled ? 1 : 0));
            setData.scheduleSend(BedrockProtocol.class);
        }
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        // The native 1.26.60.5 client names the crafter grid LevelEntityContainer in its requests, and BDS rejects
        // CrafterLevelEntityContainer for them.
        return new FullContainerName(ContainerEnumName.LevelEntityContainer, null);
    }

    private boolean[] getCrafterMetadata() {
        final ChunkTracker ct = this.user.get(ChunkTracker.class);

        if (ct.getBlockEntity(position) == null) {
            return new boolean[9];
        }
        final CompoundTag tag = ct.getBlockEntity(position).tag();
        if (tag == null || !tag.contains("disabled_slots")) {
            return new boolean[9];
        }

        final boolean[] disabledSlots = new boolean[9];
        final int mask = ((ShortTag) tag.get("disabled_slots")).asInt();
        for (int i = 0; i < 9; i++) {
            disabledSlots[i] = (mask & (1 << i)) != 0;
        }

        return disabledSlots;
    }

    /**
     * Bedrock's client fills the crafter's output preview from its recipes; Java computes it from recipes it does not
     * have on a Bedrock connection. Match the grid against the Bedrock crafting recipes and send the result instead.
     */
    @Override
    protected void onSlotChanged(final int slot, final BedrockItem oldItem, final BedrockItem newItem) {
        final CraftingDataTracker recipes = this.user.get(CraftingDataTracker.class);
        if (recipes == null || slot >= 9) {
            return;
        }
        final CraftingDataTracker.RecipeMatch match = recipes.getRecipeMatch(this);
        final BedrockItem result = match == null ? BedrockItem.empty() : match.data().recipe() instanceof ShapedRecipe shaped
                ? shaped.getResults().get(0) : match.data().recipe() instanceof ShapelessRecipe shapeless
                ? shapeless.getResults().get(0) : BedrockItem.empty();
        if (!result.isDifferent(this.preview) && result.amount() == this.preview.amount()) {
            return;
        }
        this.preview = result.copy();
        final PacketWrapper setSlot = PacketWrapper.create(ClientboundPackets26_4.CONTAINER_SET_SLOT, this.user);
        setSlot.write(Types.VAR_INT, (int) this.javaContainerId());
        setSlot.write(Types.VAR_INT, 0);
        setSlot.write(Types.SHORT, (short) JAVA_RESULT_SLOT);
        setSlot.write(VersionedTypes.V26_4.item, this.user.get(ItemRewriter.class).javaItem(result));
        setSlot.scheduleSend(BedrockProtocol.class);
    }

    public BedrockItem preview() {
        return this.preview.copy();
    }

}

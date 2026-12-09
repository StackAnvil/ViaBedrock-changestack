package net.raphimc.viabedrock.generator.mixin;

import net.minecraft.client.multiplayer.ClientConfigurationPacketListenerImpl;
import net.minecraft.client.multiplayer.KnownPacksManager;
import net.minecraft.server.packs.repository.KnownPack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/**
 * Makes the server send the full contents of every registry entry.
 * <p>
 * The server leaves out the data of entries that come from a pack the client reports as known. A vanilla client knows
 * the vanilla pack, so without this mixin every dumped registry would be empty.
 */
@Mixin(ClientConfigurationPacketListenerImpl.class)
public class DeclineKnownPacks {

    @Redirect(method = "handleSelectKnownPacks", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/KnownPacksManager;trySelectingPacks(Ljava/util/List;)Ljava/util/List;"))
    private List<KnownPack> declineKnownPacks(final KnownPacksManager manager, final List<KnownPack> requestedPacks) {
        return List.of();
    }
}

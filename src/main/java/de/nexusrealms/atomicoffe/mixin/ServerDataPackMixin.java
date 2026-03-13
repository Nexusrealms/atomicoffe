package de.nexusrealms.atomicoffe.mixin;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resource.*;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Injects the Atomicoffe script-data directory ({@code <gameDir>/atomicoffe/})
 * into the resource-pack manager as a built-in, always-enabled SERVER_DATA pack.
 *
 * <p>This enables tag JSON files written by {@link de.nexusrealms.atomicoffe.api.TagAPI}
 * under {@code <gameDir>/atomicoffe/data/} to be picked up automatically as part of
 * every data-pack reload (including the initial world load and {@code /reload}).
 *
 * <p>This mixin intentionally has NO {@code @Environment(EnvType.CLIENT)} restriction
 * — it runs on both the integrated server (single-player) and a dedicated server.
 * The {@link PackManagerMixin} handles the CLIENT_RESOURCES side separately.
 */
@Mixin(ResourcePackManager.class)
public class ServerDataPackMixin {

    private static final String DATA_PACK_ID = "atomicoffe_data";

    @Inject(method = "providePackProfiles", at = @At("RETURN"), cancellable = true)
    private void atomicoffe$injectDataPack(
            CallbackInfoReturnable<Map<String, ResourcePackProfile>> cir) {

        Map<String, ResourcePackProfile> original = cir.getReturnValue();
        // Only inject into the SERVER_DATA manager, not the CLIENT_RESOURCES one
        // (PackManagerMixin already covers CLIENT_RESOURCES on the client side).
        if (original.containsKey(DATA_PACK_ID) || original.containsKey("atomicoffe_scripts")) {
            return; // already injected (client-side PackManagerMixin) or data pack present
        }

        Path packRoot = FabricLoader.getInstance().getGameDir().resolve("atomicoffe");
        ensureServerPackMeta(packRoot);
        ensureDataDir(packRoot);

        ResourcePackInfo info = new ResourcePackInfo(
                DATA_PACK_ID,
                Text.literal("Atomicoffe Script Data"),
                ResourcePackSource.BUILTIN,
                Optional.empty()
        );

        ResourcePackProfile.PackFactory factory = new ResourcePackProfile.PackFactory() {
            @Override
            public ResourcePack open(ResourcePackInfo packInfo) {
                return new DirectoryResourcePack(packInfo, packRoot);
            }

            @Override
            public ResourcePack openWithOverlays(ResourcePackInfo packInfo,
                                                  ResourcePackProfile.Metadata metadata) {
                return new DirectoryResourcePack(packInfo, packRoot);
            }
        };

        ResourcePackProfile profile = ResourcePackProfile.create(
                info,
                factory,
                ResourceType.SERVER_DATA,
                new ResourcePackPosition(true, ResourcePackProfile.InsertionPosition.TOP, true)
        );

        if (profile == null) return;

        Map<String, ResourcePackProfile> modified = new LinkedHashMap<>(original);
        modified.put(DATA_PACK_ID, profile);
        cir.setReturnValue(modified);
    }

    private static void ensureServerPackMeta(Path packRoot) {
        Path meta = packRoot.resolve("pack.mcmeta");
        if (Files.exists(meta)) return;
        try {
            Files.createDirectories(packRoot);
            Files.writeString(meta,
                    "{\"pack\":{\"pack_format\":34,\"description\":\"Atomicoffe script assets & data\"}}");
        } catch (IOException e) {
            // non-fatal; the pack may still load without a meta file
        }
    }

    private static void ensureDataDir(Path packRoot) {
        Path dataDir = packRoot.resolve("data");
        if (!Files.exists(dataDir)) {
            try {
                Files.createDirectories(dataDir);
            } catch (IOException ignored) {}
        }
    }
}

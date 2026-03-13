package de.nexusrealms.atomicoffe.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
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
 * Injects the Atomicoffe script-asset directory ({@code <gameDir>/atomicoffe/})
 * into the resource-pack manager as a built-in, always-enabled CLIENT_RESOURCES pack.
 *
 * <p>Hooking into {@code providePackProfiles()} (rather than {@code scanPacks()})
 * ensures our profile is visible inside {@code buildEnabledProfiles()}, so the pack
 * ends up in the <em>enabled</em> set without needing a second shadow or re-sort pass.
 *
 * <p>Generated model / blockstate JSON files written by {@link de.nexusrealms.atomicoffe.api.BlockRegistryAPI}
 * and {@link de.nexusrealms.atomicoffe.api.ItemRegistryAPI} under
 * {@code <gameDir>/atomicoffe/assets/} are immediately picked up after the first
 * run (or F3+T).
 */
@Mixin(ResourcePackManager.class)
@Environment(EnvType.CLIENT)
public class PackManagerMixin {

    private static final String PACK_ID = "atomicoffe_scripts";

    /**
     * Intercept the map returned by {@code providePackProfiles()} and add our
     * directory-backed profile before it is assigned to {@code this.profiles}.
     */
    @Inject(method = "providePackProfiles", at = @At("RETURN"), cancellable = true)
    private void atomicoffe$injectScriptPack(
            CallbackInfoReturnable<Map<String, ResourcePackProfile>> cir) {

        Map<String, ResourcePackProfile> original = cir.getReturnValue();
        if (original.containsKey(PACK_ID)) return; // already present (e.g. double-scan)

        Path packRoot = FabricLoader.getInstance().getGameDir().resolve("atomicoffe");
        ensureClientPackMeta(packRoot);

        ResourcePackInfo info = new ResourcePackInfo(
                PACK_ID,
                Text.literal("Atomicoffe Script Assets"),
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
                ResourceType.CLIENT_RESOURCES,
                // required=true, position=TOP, fixedPosition=true → always loaded first
                new ResourcePackPosition(true, ResourcePackProfile.InsertionPosition.TOP, true)
        );

        if (profile != null) {
            Map<String, ResourcePackProfile> augmented = new LinkedHashMap<>(original);
            augmented.put(PACK_ID, profile);
            cir.setReturnValue(augmented);
        }
    }

    /**
     * Write a {@code pack.mcmeta} at the pack root if one does not exist yet.
     * Without this file, {@link ResourcePackProfile#loadMetadata} cannot parse the pack
     * and will silently return {@code null} for the profile.
     */
    private static void ensureClientPackMeta(Path packRoot) {
        Path meta = packRoot.resolve("pack.mcmeta");
        if (Files.exists(meta)) return;
        try {
            Files.createDirectories(packRoot);
            Files.writeString(meta,
                    "{\n" +
                    "  \"pack\": {\n" +
                    "    \"pack_format\": 34,\n" +
                    "    \"description\": \"Atomicoffe Script Assets\"\n" +
                    "  }\n" +
                    "}\n");
        } catch (IOException e) {
            // Suppress — the pack simply won't load until the file is created
        }
    }
}

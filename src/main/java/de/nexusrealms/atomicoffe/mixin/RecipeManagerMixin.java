package de.nexusrealms.atomicoffe.mixin;

import de.nexusrealms.atomicoffe.api.RecipeAPI;
import de.nexusrealms.atomicoffe.event.LuaEventBus;
import de.nexusrealms.atomicoffe.script.ScriptManager;
import net.minecraft.recipe.PreparedRecipes;
import net.minecraft.recipe.Recipe;
import net.minecraft.recipe.RecipeEntry;
import net.minecraft.recipe.ServerRecipeManager;
import net.minecraft.registry.RegistryKey;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.profiler.Profiler;
import org.luaj.vm2.LuaTable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Hooks into {@link ServerRecipeManager#apply} so that Lua scripts registered
 * for the {@code "recipes"} event can add and remove crafting recipes.
 *
 * <p>The injection fires using {@link ModifyVariable} to intercept the
 * {@link PreparedRecipes} parameter.  Scripts receive context functions
 * ({@code addShaped}, {@code addShapeless}, {@code remove}) via a Lua table;
 * this mixin then builds a modified {@link PreparedRecipes} that reflects
 * all queued changes.
 */
@Mixin(ServerRecipeManager.class)
public class RecipeManagerMixin {

    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/recipe-mixin");

    /**
     * Intercept the {@link PreparedRecipes} argument before
     * {@code ServerRecipeManager.apply()} processes it, run the Lua
     * {@code "recipes"} event, then return a modified instance that
     * incorporates script additions and removals.
     */
    @ModifyVariable(
            method = "apply(Lnet/minecraft/recipe/PreparedRecipes;Lnet/minecraft/resource/ResourceManager;Lnet/minecraft/util/profiler/Profiler;)V",
            at = @At("HEAD"),
            argsOnly = true
    )
    private PreparedRecipes atomicoffe$modifyPreparedRecipes(PreparedRecipes prepared) {
        try {
            RecipeAPI api = ScriptManager.INSTANCE.getRecipeAPI();

            // Build the Lua context and fire the event so scripts can queue changes.
            LuaTable ctx = api.buildLuaTable();
            LuaEventBus.INSTANCE.fire("recipes", ctx);

            List<RecipeEntry<?>> additions = api.drainAdditions();
            List<RecipeAPI.RecipeFilter> removals = api.drainRemovals();

            if (additions.isEmpty() && removals.isEmpty()) {
                return prepared; // No modifications — return unchanged
            }

            // Build the modified recipe list
            List<RecipeEntry<?>> recipes = new ArrayList<>(prepared.recipes());

            // Apply removals
            for (RecipeAPI.RecipeFilter filter : removals) {
                recipes.removeIf(entry -> {
                    if (filter.byId() != null) {
                        String entryId = entry.id().getValue().toString();
                        if (entryId.equals(filter.byId())) return true;
                    }
                    if (filter.byOutput() != null) {
                        String outputId = RecipeAPI.parseItemStack(filter.byOutput())
                                .getItem().toString();
                        // Match by output item type
                        try {
                            net.minecraft.item.ItemStack craftingResult =
                                    entry.value().craft(null, null);
                            if (!craftingResult.isEmpty() &&
                                    craftingResult.getItem().toString().equals(outputId)) {
                                return true;
                            }
                        } catch (Exception ignored) {}
                    }
                    return false;
                });
            }

            // Apply additions
            recipes.addAll(additions);

            LOGGER.info("[Lua] Recipe event done — +{} additions, -{} removals applied",
                    additions.size(), removals.size());

            return PreparedRecipes.of(recipes);
        } catch (Exception e) {
            LOGGER.error("[Lua] Error during recipe mixin: {}", e.getMessage(), e);
            return prepared;
        }
    }
}

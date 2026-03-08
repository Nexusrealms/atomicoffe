package de.nexusrealms.atomicoffe.api;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.*;
import net.minecraft.recipe.book.CookingRecipeCategory;
import net.minecraft.recipe.book.CraftingRecipeCategory;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.Identifier;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.Varargs;
import org.luaj.vm2.lib.OneArgFunction;
import org.luaj.vm2.lib.VarArgFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Provides Lua scripts with the ability to add and remove crafting recipes.
 *
 * <p>Scripts interact with this API via the context table passed to the
 * {@code "recipes"} event:
 * <pre>
 *   onEvent("recipes", function(e)
 *     -- Add a shaped recipe (2x2 diamond from stone)
 *     e.addShaped("mymod:example", "minecraft:diamond 2",
 *       {"SS", "SS"}, {S = "minecraft:stone"})
 *
 *     -- Add a shapeless recipe
 *     e.addShapeless("mymod:gravel_from_flint", "minecraft:gravel 1",
 *       {"minecraft:flint", "minecraft:flint"})
 *
 *     -- Remove all recipes that produce diamonds
 *     e.remove({output = "minecraft:diamond"})
 *
 *     -- Remove a specific recipe by ID
 *     e.remove({id = "minecraft:diamond"})
 *   end)
 * </pre>
 */
public class RecipeAPI {

    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/recipes");

    /**
     * Root registry key used to create {@link RegistryKey}{@code <Recipe<?>>} values.
     * Individual recipes are identified as {@code namespace:name} under
     * the {@code minecraft:recipe} registry root.
     */
    @SuppressWarnings("unchecked")
    private static final RegistryKey<net.minecraft.registry.Registry<Recipe<?>>> RECIPE_ROOT =
            (RegistryKey<net.minecraft.registry.Registry<Recipe<?>>>) (Object)
                    RegistryKey.ofRegistry(Identifier.of("minecraft", "recipe"));

    /** Recipes to add during the current loading window. */
    private final List<RecipeEntry<?>> pendingAdditions = new ArrayList<>();

    /** Recipe identifiers/output-ids to remove. */
    private final List<RecipeFilter> pendingRemovals = new ArrayList<>();

    // -----------------------------------------------------------------------
    // Public API for the mixin / event registration
    // -----------------------------------------------------------------------

    /** Returns true if there are any queued additions or removals waiting to be applied. */
    public boolean hasPending() {
        return !pendingAdditions.isEmpty() || !pendingRemovals.isEmpty();
    }

    /** Called by the mixin/event listener to drain and return additions. */
    public List<RecipeEntry<?>> drainAdditions() {
        List<RecipeEntry<?>> copy = new ArrayList<>(pendingAdditions);
        pendingAdditions.clear();
        return copy;
    }

    /** Called by the mixin/event listener to drain and return removal filters. */
    public List<RecipeFilter> drainRemovals() {
        List<RecipeFilter> copy = new ArrayList<>(pendingRemovals);
        pendingRemovals.clear();
        return copy;
    }

    /** Filter descriptor for recipe removal. */
    public record RecipeFilter(String byId, String byOutput) {}

    // -----------------------------------------------------------------------
    // Lua table builder (injected as global "Recipes" or as event context "e")
    // -----------------------------------------------------------------------

    /**
     * Build the Lua table that is passed as the context argument to
     * {@code onEvent("recipes", fn)}.
     */
    public LuaTable buildLuaTable() {
        RecipeAPI self = this;
        LuaTable t = new LuaTable();

        // e.addShaped(id, output, pattern, keys)
        t.set("addShaped", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                try {
                    String id = args.checkjstring(1);
                    String outputStr = args.checkjstring(2);
                    LuaTable pattern = args.checktable(3);
                    LuaTable keys = args.checktable(4);

                    ItemStack result = parseItemStack(outputStr);
                    if (result == null || result.isEmpty()) {
                        LOGGER.warn("[Lua] addShaped: unknown output item '{}'", outputStr);
                        return LuaValue.NIL;
                    }

                    // Collect pattern rows
                    List<String> rows = new ArrayList<>();
                    for (int i = 1; i <= pattern.length(); i++) {
                        rows.add(pattern.get(i).tojstring());
                    }

                    // Build key → Ingredient map
                    Map<Character, Ingredient> keyMap = new HashMap<>();
                    LuaValue k = LuaValue.NIL;
                    while (true) {
                        Varargs n = keys.next(k);
                        if (n.arg1().isnil()) break;
                        k = n.arg1();
                        LuaValue v = n.arg(2);
                        char c = k.tojstring().charAt(0);
                        Identifier itemId = Identifier.tryParse(v.tojstring());
                        if (itemId != null) {
                            Item item = Registries.ITEM.get(itemId);
                            if (item != Items.AIR) {
                                keyMap.put(c, Ingredient.ofItems(item));
                            }
                        }
                    }

                    int width = rows.stream().mapToInt(String::length).max().orElse(0);
                    int height = rows.size();

                    // Build ingredient list in row-major order
                    List<Optional<Ingredient>> ingredientList = new ArrayList<>();
                    for (String row : rows) {
                        for (int col = 0; col < width; col++) {
                            if (col < row.length() && row.charAt(col) != ' ') {
                                Ingredient ing = keyMap.get(row.charAt(col));
                                ingredientList.add(ing != null ? Optional.of(ing) : Optional.empty());
                            } else {
                                ingredientList.add(Optional.empty());
                            }
                        }
                    }

                    RawShapedRecipe raw = new RawShapedRecipe(width, height, ingredientList, Optional.empty());
                    ShapedRecipe recipe = new ShapedRecipe("", CraftingRecipeCategory.MISC, raw, result);
                    Identifier recipeId = Identifier.tryParse(id);
                    if (recipeId != null) {
                        RegistryKey<Recipe<?>> key = RegistryKey.of(RECIPE_ROOT, recipeId);
                        pendingAdditions.add(new RecipeEntry<>(key, recipe));
                        LOGGER.info("[Lua] Queued shaped recipe: {}", id);
                    }
                } catch (Exception e) {
                    LOGGER.error("[Lua] addShaped error: {}", e.getMessage(), e);
                }
                return LuaValue.NIL;
            }
        });

        // e.addShapeless(id, output, ingredients)
        t.set("addShapeless", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                try {
                    String id = args.checkjstring(1);
                    String outputStr = args.checkjstring(2);
                    LuaTable ingredientTable = args.checktable(3);

                    ItemStack result = parseItemStack(outputStr);
                    if (result == null || result.isEmpty()) {
                        LOGGER.warn("[Lua] addShapeless: unknown output item '{}'", outputStr);
                        return LuaValue.NIL;
                    }

                    List<Ingredient> ingredients = new ArrayList<>();
                    for (int i = 1; i <= ingredientTable.length(); i++) {
                        Identifier itemId = Identifier.tryParse(ingredientTable.get(i).tojstring());
                        if (itemId != null) {
                            Item item = Registries.ITEM.get(itemId);
                            if (item != Items.AIR) {
                                ingredients.add(Ingredient.ofItems(item));
                            }
                        }
                    }

                    ShapelessRecipe recipe = new ShapelessRecipe("", CraftingRecipeCategory.MISC, result, ingredients);
                    Identifier recipeId = Identifier.tryParse(id);
                    if (recipeId != null) {
                        RegistryKey<Recipe<?>> key = RegistryKey.of(RECIPE_ROOT, recipeId);
                        pendingAdditions.add(new RecipeEntry<>(key, recipe));
                        LOGGER.info("[Lua] Queued shapeless recipe: {}", id);
                    }
                } catch (Exception e) {
                    LOGGER.error("[Lua] addShapeless error: {}", e.getMessage(), e);
                }
                return LuaValue.NIL;
            }
        });

        // ── Cooking recipes ─────────────────────────────────────────────────
        // e.addSmelting(id, output, input [, experience [, cookTime]])
        t.set("addSmelting", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                return buildCookingRecipe(args, "smelting");
            }
        });

        // e.addBlasting(id, output, input [, experience [, cookTime]])
        t.set("addBlasting", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                return buildCookingRecipe(args, "blasting");
            }
        });

        // e.addSmoking(id, output, input [, experience [, cookTime]])
        t.set("addSmoking", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                return buildCookingRecipe(args, "smoking");
            }
        });

        // e.addCampfire(id, output, input [, experience [, cookTime]])
        t.set("addCampfire", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                return buildCookingRecipe(args, "campfire");
            }
        });

        // e.addStonecutting(id, output, input [, count])
        t.set("addStonecutting", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                try {
                    String id        = args.checkjstring(1);
                    String outputStr = args.checkjstring(2);
                    String inputStr  = args.checkjstring(3);
                    int    count     = args.optint(4, 1);

                    Identifier inputId = Identifier.tryParse(inputStr);
                    if (inputId == null) { LOGGER.warn("[Lua] addStonecutting: bad input id '{}'", inputStr); return LuaValue.NIL; }
                    Item inputItem = Registries.ITEM.get(inputId);
                    if (inputItem == Items.AIR)  { LOGGER.warn("[Lua] addStonecutting: unknown input '{}'", inputStr); return LuaValue.NIL; }

                    // Allow output with or without explicit count
                    String fullOutput = outputStr.contains(" ") ? outputStr : (outputStr + " " + count);
                    ItemStack result  = parseItemStack(fullOutput);
                    if (result == null || result.isEmpty()) { LOGGER.warn("[Lua] addStonecutting: unknown output '{}'", outputStr); return LuaValue.NIL; }

                    StonecuttingRecipe recipe = new StonecuttingRecipe("", Ingredient.ofItems(inputItem), result);
                    Identifier recipeId = Identifier.tryParse(id);
                    if (recipeId != null) {
                        RegistryKey<Recipe<?>> key = RegistryKey.of(RECIPE_ROOT, recipeId);
                        pendingAdditions.add(new RecipeEntry<>(key, recipe));
                        LOGGER.info("[Lua] Queued stonecutting recipe: {}", id);
                    }
                } catch (Exception e) {
                    LOGGER.error("[Lua] addStonecutting error: {}", e.getMessage(), e);
                }
                return LuaValue.NIL;
            }
        });

        // e.remove({id=..., output=...})
        t.set("remove", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue filter) {
                if (!filter.istable()) {
                    LOGGER.warn("[Lua] remove: expected a table filter argument");
                    return LuaValue.NIL;
                }
                LuaTable ft = (LuaTable) filter;
                String byId = ft.get("id").isnil() ? null : ft.get("id").tojstring();
                String byOutput = ft.get("output").isnil() ? null : ft.get("output").tojstring();
                pendingRemovals.add(new RecipeFilter(byId, byOutput));
                LOGGER.info("[Lua] Queued recipe removal: id={}, output={}", byId, byOutput);
                return LuaValue.NIL;
            }
        });

        return t;
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    // -----------------------------------------------------------------------
    // Cooking recipe helper
    // -----------------------------------------------------------------------

    /**
     * Shared builder for all four furnace-style cooking recipes.
     *
     * @param args Lua varargs: id, output, input [, experience [, cookTime]]
     * @param type one of "smelting" | "blasting" | "smoking" | "campfire"
     */
    private LuaValue buildCookingRecipe(org.luaj.vm2.Varargs args, String type) {
        try {
            String id        = args.checkjstring(1);
            String outputStr = args.checkjstring(2);
            String inputStr  = args.checkjstring(3);
            float  exp       = (float) args.optdouble(4, 0.1);
            int    cookTime  = args.optint(5, defaultCookTime(type));

            Identifier inputId = Identifier.tryParse(inputStr);
            if (inputId == null) { LOGGER.warn("[Lua] {}: bad input id '{}'", type, inputStr); return LuaValue.NIL; }
            Item inputItem = Registries.ITEM.get(inputId);
            if (inputItem == Items.AIR) { LOGGER.warn("[Lua] {}: unknown input '{}'", type, inputStr); return LuaValue.NIL; }

            ItemStack result = parseItemStack(outputStr);
            if (result == null || result.isEmpty()) { LOGGER.warn("[Lua] {}: unknown output '{}'", type, outputStr); return LuaValue.NIL; }

            Ingredient ingredient = Ingredient.ofItems(inputItem);
            Recipe<?> recipe = switch (type) {
                case "blasting" -> new BlastingRecipe("", CookingRecipeCategory.MISC, ingredient, result, exp, cookTime);
                case "smoking"  -> new SmokingRecipe("", CookingRecipeCategory.MISC, ingredient, result, exp, cookTime);
                case "campfire" -> new CampfireCookingRecipe("", CookingRecipeCategory.MISC, ingredient, result, exp, cookTime);
                default         -> new SmeltingRecipe("", CookingRecipeCategory.MISC, ingredient, result, exp, cookTime);
            };

            Identifier recipeId = Identifier.tryParse(id);
            if (recipeId != null) {
                RegistryKey<Recipe<?>> key = RegistryKey.of(RECIPE_ROOT, recipeId);
                pendingAdditions.add(new RecipeEntry<>(key, recipe));
                LOGGER.info("[Lua] Queued {} recipe: {}", type, id);
            }
        } catch (Exception e) {
            LOGGER.error("[Lua] {} error: {}", type, e.getMessage(), e);
        }
        return LuaValue.NIL;
    }

    private static int defaultCookTime(String type) {
        return switch (type) {
            case "blasting", "smoking" -> 100; // 2× faster than smelting
            case "campfire" -> 600;
            default -> 200; // smelting
        };
    }

    /**
     * Parse a string like {@code "minecraft:diamond 4"} or {@code "minecraft:diamond"}
     * into an {@link ItemStack}.
     */
    public static ItemStack parseItemStack(String str) {
        String[] parts = str.trim().split("\\s+");
        Identifier id = Identifier.tryParse(parts[0]);
        if (id == null) return ItemStack.EMPTY;
        Item item = Registries.ITEM.get(id);
        if (item == Items.AIR) return ItemStack.EMPTY;
        int count = parts.length > 1 ? Integer.parseInt(parts[1]) : 1;
        return new ItemStack(item, count);
    }
}

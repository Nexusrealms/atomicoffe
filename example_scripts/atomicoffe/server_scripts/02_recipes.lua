-- server_scripts/02_recipes.lua
-- Add and remove crafting recipes.

-- Uncraft a diamond block back into 9 diamonds (shapeless)
Recipes.addShapeless("atomicoffe:diamond_from_block", "minecraft:diamond 9", {
    "minecraft:diamond_block",
})

-- Custom torch recipe: 1 coal + 1 stick = 8 torches
-- Remove the vanilla torch recipe first so ours takes priority
Recipes.remove({ id = "minecraft:torch" })
Recipes.addShaped("atomicoffe:custom_torch", "minecraft:torch 8", {
    "C",
    "S",
}, {
    C = "minecraft:coal",
    S = "minecraft:stick",
})

print("[atomicoffe] Custom recipes registered.")

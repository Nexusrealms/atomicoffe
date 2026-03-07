-- server_scripts/02_recipes.lua
-- Add and remove crafting recipes.

-- Craft 4 diamonds from a 2x2 of diamond blocks (shapeless)
Recipes.addShapeless("atomicoffe:diamond_from_blocks", "minecraft:diamond 4", {
    "minecraft:diamond_block",
    "minecraft:diamond_block",
})

-- Craft a torch from a coal and a stick in a vertical pattern (shaped)
Recipes.addShaped("atomicoffe:custom_torch", "minecraft:torch 8", {
    "C",
    "S",
}, {
    C = "minecraft:coal",
    S = "minecraft:stick",
})

-- Remove the vanilla rabbit stew recipe (just as a test)
-- Recipes.remove({ id = "minecraft:rabbit_stew" })

print("[atomicoffe] Custom recipes registered.")

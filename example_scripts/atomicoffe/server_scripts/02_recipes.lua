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

-- Smelt sand into glass (custom experience & cook time)
Recipes.addSmelting("atomicoffe:glass_from_sand", "minecraft:glass 1", "minecraft:sand", 0.3, 100)

-- Blast cobblestone into smooth stone faster
Recipes.addBlasting("atomicoffe:blast_cobblestone", "minecraft:smooth_stone 1", "minecraft:cobblestone", 0.1, 100)

-- Smoke a potato into a baked potato
Recipes.addSmoking("atomicoffe:smoke_potato", "minecraft:baked_potato 1", "minecraft:potato", 0.35, 100)

-- Cook a potato over a campfire
Recipes.addCampfire("atomicoffe:campfire_potato", "minecraft:baked_potato 1", "minecraft:potato", 0.35, 600)

-- Stonecutter: cut stone into stone bricks 1:1
Recipes.addStonecutting("atomicoffe:stone_to_bricks", "minecraft:stone_bricks 1", "minecraft:stone")

print("[atomicoffe] Custom recipes registered.")

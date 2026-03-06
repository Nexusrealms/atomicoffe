-- server_scripts/recipes.lua
-- Runs every time the server (re-)starts and during /atomicoffe reload.

onEvent("recipes", function(e)
    -- Add a shaped recipe: 2x2 stone → diamond
    e.addShaped("atomicoffe:diamond_from_stone", "minecraft:diamond 1", {
        "SS",
        "SS"
    }, { S = "minecraft:stone" })

    -- Add a shapeless recipe: 2 flint → gravel
    e.addShapeless("atomicoffe:gravel_from_flint", "minecraft:gravel 1", {
        "minecraft:flint",
        "minecraft:flint"
    })

    -- Remove all vanilla recipes that output a golden sword
    e.remove({ output = "minecraft:golden_sword" })

    print("Custom recipes registered!")
end)

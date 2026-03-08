-- startup_scripts/07_creative_tabs.lua
-- Custom creative inventory tabs (runs once at startup)
--
-- CreativeTab.create(id, settings)   → create a new tab
-- CreativeTab.addToTab(tabId, items) → insert items into any existing tab

-- Create a brand-new "AtomicOffe Brews" tab
CreativeTab.create("atomicoffe:brews", {
    label = "AtomicOffe Brews",
    icon  = "minecraft:potion",      -- item used as the tab icon
    items = {
        "minecraft:potion",
        "minecraft:splash_potion",
        "minecraft:brewing_stand",
    },
})

-- Add our custom items to an existing vanilla tab
CreativeTab.addToTab("minecraft:food_and_drinks", {
    "minecraft:honey_bottle",
})

print("[atomicoffe] Custom creative tabs registered.")

-- startup_scripts/04_tags.lua
-- Modify vanilla tags so that custom items behave like vanilla equivalents.
-- Tag file changes are written to atomicoffe/data/ and take effect after
-- the data-pack system loads (world startup, or /reload).

-- Add items to vanilla tool-material tags so recipes pick them up
-- (example: a custom ore that should be treated as iron for tag-based recipes)
-- Tags.add("minecraft:items/iron_ores", "atomicoffe:custom_iron_ore")
-- Tags.add("minecraft:blocks/mineable/pickaxe", "atomicoffe:custom_iron_ore")

-- Add custom sword to the swords tag (affects enchanting tables, etc.)
-- Tags.add("minecraft:items/swords", "atomicoffe:crystal_sword")

-- Replace all log types a custom mod considers "logs" with just oak logs
-- (use Tags.replace to fully override a tag, erasing vanilla entries)
-- Tags.replace("atomicoffe:items/special_logs", "minecraft:oak_log")

-- Remove a vanilla item from a tag (replace mode — keeps the rest of the file)
-- Tags.remove can only drop entries your scripts previously Tags.add-ed.
-- For real removal of vanilla entries, use Tags.replace with an explicit list.
-- Tags.remove("minecraft:items/planks", "minecraft:oak_planks")

print("[atomicoffe] Startup tag modifications written to data/.")

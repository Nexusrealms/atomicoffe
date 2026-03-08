package de.nexusrealms.atomicoffe.api;

import de.nexusrealms.atomicoffe.resource.ScriptResourceLoader;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.FluidBlock;
import net.minecraft.fluid.FlowableFluid;
import net.minecraft.fluid.Fluid;
import net.minecraft.fluid.FluidState;
import net.minecraft.item.BucketItem;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.WorldView;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.TwoArgFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Lua global {@code FluidRegistry} (STARTUP phase) — register custom fluids.
 *
 * <pre>
 *   onEvent("fluid.registry", function(e)
 *     e.create("mymod:acid", {
 *       color    = 0x5500FF00,  -- ARGB bucket/texture tint (optional)
 *       flowing  = "mymod:flowing_acid",  -- custom ID for the flowing state (optional)
 *     })
 *   end)
 * </pre>
 *
 * <p>Registers a still + flowing {@link FlowableFluid} pair, a {@link FluidBlock},
 * and a {@link BucketItem}.  Auto-generates placeholder fluid texture JSON.
 * <p>Cannot be hot-reloaded — requires a full game restart.
 */
public class FluidRegistryAPI {

    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/fluids");

    private FluidRegistryAPI() {}

    public static LuaTable buildLuaTable() {
        LuaTable t = new LuaTable();

        t.set("create", new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue idVal, LuaValue settingsVal) {
                String idStr = idVal.isstring() ? idVal.tojstring() : null;
                if (idStr == null) {
                    LOGGER.warn("[Lua] fluid.create: first arg must be a string identifier");
                    return LuaValue.NIL;
                }
                Identifier stillId = Identifier.tryParse(idStr);
                if (stillId == null) {
                    LOGGER.warn("[Lua] fluid.create: invalid identifier '{}'", idStr);
                    return LuaValue.NIL;
                }

                // Derive the flowing ID from settings or default to "<ns>:flowing_<path>"
                String flowingStr = idStr; // default overridden below
                if (settingsVal.istable()) {
                    LuaValue flowingVal = ((LuaTable) settingsVal).get("flowing");
                    if (!flowingVal.isnil()) flowingStr = flowingVal.tojstring();
                    else flowingStr = stillId.getNamespace() + ":flowing_" + stillId.getPath();
                } else {
                    flowingStr = stillId.getNamespace() + ":flowing_" + stillId.getPath();
                }
                Identifier flowingId = Identifier.tryParse(flowingStr);
                if (flowingId == null) flowingId = Identifier.of(
                        stillId.getNamespace(), "flowing_" + stillId.getPath());

                try {
                    // Guard: intrusive holders are permanent once instantiated.
                    // If the IDs are already registered (e.g. duplicate script call),
                    // skip entirely to avoid orphaned holders causing freeze() to crash.
                    if (Registries.FLUID.containsId(stillId)) {
                        LOGGER.warn("[Lua] Fluid '{}' is already registered — skipping.", stillId);
                        return LuaValue.NIL;
                    }
                    final Identifier fFlowingId = flowingId;

                    // Create and cross-link the Still/Flowing pair.
                    // Do this INSIDE its own try so any constructor failure is caught
                    // before we attempt registration.
                    ScriptStillFluid   stillFluid = new ScriptStillFluid();
                    ScriptFlowingFluid flowFluid  = new ScriptFlowingFluid();
                    stillFluid.flowing  = flowFluid;
                    stillFluid.still    = stillFluid;
                    flowFluid.still     = stillFluid;
                    flowFluid.flowing   = flowFluid;

                    // Register the FLUID intrusive holders first — if this throws
                    // the holders are orphaned and we cannot recover, so let it propagate.
                    Registry.register(Registries.FLUID, stillId,   stillFluid);
                    Registry.register(Registries.FLUID, fFlowingId, flowFluid);

                    // Register the FluidBlock and BucketItem in a nested try so a
                    // failure here does NOT leave unregistered fluid intrusive holders.
                    try {
                        Identifier blockId = Identifier.of(stillId.getNamespace(), stillId.getPath() + "_fluid");
                        RegistryKey<Block> blockKey = RegistryKey.of(Registries.BLOCK.getKey(), blockId);
                        FluidBlock fluidBlock = new FluidBlock(
                                stillFluid,
                                AbstractBlock.Settings.create()
                                        .registryKey(blockKey)
                                        .noCollision()
                                        .strength(100f)
                                        .dropsNothing());
                        stillFluid.block = fluidBlock;
                        flowFluid.block  = fluidBlock;
                        Registry.register(Registries.BLOCK, blockId, fluidBlock);

                        Identifier bucketId = Identifier.of(stillId.getNamespace(), stillId.getPath() + "_bucket");
                        RegistryKey<Item> bucketKey = RegistryKey.of(Registries.ITEM.getKey(), bucketId);
                        BucketItem bucket = new BucketItem(stillFluid,
                                new Item.Settings()
                                        .registryKey(bucketKey)
                                        .maxCount(1)
                                        .recipeRemainder(Items.BUCKET));
                        stillFluid.bucket = bucket;
                        flowFluid.bucket  = bucket;
                        Registry.register(Registries.ITEM, bucketId, bucket);

                        LOGGER.info("[Lua] Registered fluid: {} / {} (block: {}, bucket: {})",
                                stillId, fFlowingId, blockId, bucketId);

                        generateFluidAssets(stillId);
                    } catch (Exception blockEx) {
                        LOGGER.error("[Lua] Fluid '{}' registered but block/bucket failed: {}",
                                idStr, blockEx.getMessage(), blockEx);
                    }
                } catch (Exception e) {
                    LOGGER.error("[Lua] Failed to register fluid '{}': {}", idStr, e.getMessage(), e);
                }
                return LuaValue.NIL;
            }
        });

        return t;
    }

    // -----------------------------------------------------------------------
    // Custom fluid implementation
    // -----------------------------------------------------------------------

    /** Shared state for a script-registered still/flowing fluid pair. */
    static abstract class ScriptFluid extends FlowableFluid {
        ScriptStillFluid   still;
        ScriptFlowingFluid flowing;
        FluidBlock         block;
        BucketItem         bucket;

        @Override public Fluid getFlowing()    { return flowing; }
        @Override public Fluid getStill()      { return still; }
        @Override public Item  getBucketItem() { return bucket; }

        // MC 1.21: isInfinite takes ServerWorld
        @Override protected boolean isInfinite(ServerWorld world) { return false; }

        // MC 1.21: canBeReplacedWith uses BlockView
        @Override protected boolean canBeReplacedWith(FluidState state, BlockView world,
                BlockPos pos, Fluid fluid, Direction direction) {
            return direction == Direction.DOWN && fluid != flowing && fluid != still;
        }

        @Override protected int getMaxFlowDistance(WorldView world) { return 4; }
        @Override protected int getLevelDecreasePerBlock(WorldView world) { return 1; }
        @Override public int getTickRate(WorldView world) { return 5; }
        @Override protected float getBlastResistance() { return 100f; }

        @Override
        protected net.minecraft.block.BlockState toBlockState(FluidState state) {
            // FALLING is a fluid-state property; FluidBlock only tracks LEVEL (0-8)
            return block.getDefaultState()
                    .with(FluidBlock.LEVEL, getBlockStateLevel(state));
        }

        @Override
        protected void beforeBreakingBlock(WorldAccess world, BlockPos pos,
                                            net.minecraft.block.BlockState state) {
            net.minecraft.block.entity.BlockEntity be = state.hasBlockEntity()
                    ? world.getBlockEntity(pos) : null;
            Block.dropStacks(state, world, pos, be);
        }
    }

    static class ScriptStillFluid extends ScriptFluid {
        @Override public boolean isStill(FluidState s) { return true; }
        @Override public int getLevel(FluidState s)    { return 8; }
        // Still fluid only needs FALLING (inherited from FlowableFluid.appendProperties via super)
        // Do NOT override appendProperties here — calling super is sufficient.
    }

    static class ScriptFlowingFluid extends ScriptFluid {
        @Override public boolean isStill(FluidState s) { return false; }
        @Override public int getLevel(FluidState s)    { return s.get(LEVEL); }
        @Override protected void appendProperties(StateManager.Builder<Fluid, FluidState> b) {
            super.appendProperties(b); // adds FALLING from FlowableFluid
            b.add(LEVEL);             // flowing also tracks LEVEL (0–8)
        }
    }

    // -----------------------------------------------------------------------
    // Asset generation
    // -----------------------------------------------------------------------

    private static void generateFluidAssets(Identifier id) {
        Path assets = ScriptResourceLoader.getAssetsRoot().resolve(id.getNamespace());
        String ns   = id.getNamespace();
        String name = id.getPath();

        // Bucket item: models/item/<name>_bucket.json
        writeIfAbsent(assets.resolve("models").resolve("item").resolve(name + "_bucket.json"),
                """
                {
                  "parent": "forge:item/bucket",
                  "textures": {
                    "base": "minecraft:item/bucket",
                    "fluid": "%s:fluid/%s"
                  }
                }
                """.formatted(ns, name));

        // Fallback: simplest possible bucket model
        writeIfAbsent(assets.resolve("items").resolve(name + "_bucket.json"),
                """
                {
                  "model": {
                    "type": "minecraft:model",
                    "model": "minecraft:item/bucket"
                  }
                }
                """);

        LOGGER.info("[Lua] Generated fluid assets for {}", id);
    }

    private static void writeIfAbsent(Path file, String content) {
        if (Files.exists(file)) return;
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, content);
        } catch (IOException e) {
            LOGGER.warn("[Lua] Could not write asset '{}': {}", file.getFileName(), e.getMessage());
        }
    }
}

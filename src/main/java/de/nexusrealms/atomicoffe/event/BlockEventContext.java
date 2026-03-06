package de.nexusrealms.atomicoffe.event;

import net.minecraft.block.BlockState;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;

/**
 * Builds the context table for block-related events (break, place, interact).
 *
 * <p>Exposed fields inside the Lua context:
 * <pre>
 *   block.id        → string (e.g. "minecraft:stone")
 *   block.pos       → {x, y, z}
 *   block.player    → player sub-table (same shape as PlayerEventContext)
 * </pre>
 */
public class BlockEventContext {

    private BlockEventContext() {}

    /**
     * Build the context table for a block event involving a player.
     *
     * @param player the player who triggered the event (may be null for non-player events)
     * @param state  the block state at event time
     * @param pos    the block position
     */
    public static LuaTable buildContext(ServerPlayerEntity player, BlockState state, BlockPos pos) {
        LuaTable ctx = new LuaTable();

        LuaTable blockTable = new LuaTable();
        String blockId = Registries.BLOCK.getId(state.getBlock()).toString();
        blockTable.set("id", LuaValue.valueOf(blockId));

        LuaTable posTable = new LuaTable();
        posTable.set("x", LuaValue.valueOf((double) pos.getX()));
        posTable.set("y", LuaValue.valueOf((double) pos.getY()));
        posTable.set("z", LuaValue.valueOf((double) pos.getZ()));
        blockTable.set("pos", posTable);

        ctx.set("block", blockTable);

        if (player != null) {
            LuaTable playerCtx = PlayerEventContext.buildContext(player);
            ctx.set("player", playerCtx.get("player"));
        }

        return ctx;
    }
}

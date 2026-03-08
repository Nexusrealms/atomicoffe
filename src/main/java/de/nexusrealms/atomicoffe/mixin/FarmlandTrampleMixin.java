package de.nexusrealms.atomicoffe.mixin;

import de.nexusrealms.atomicoffe.event.LuaEventBus;
import de.nexusrealms.atomicoffe.event.PlayerEventContext;
import net.minecraft.block.BlockState;
import net.minecraft.block.FarmlandBlock;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fires the cancellable Lua {@code "block.farmland_trampled"} event when an
 * entity lands on farmland and would convert it to dirt.
 *
 * <p>If any script handler returns {@code false}, the trampling is cancelled
 * (the farmland state is preserved).
 */
@Mixin(FarmlandBlock.class)
public class FarmlandTrampleMixin {

    @Inject(method = "onLandedUpon", at = @At("HEAD"), cancellable = true)
    private void atomicoffe$onFarmlandTrampled(
            World world, BlockState state, BlockPos pos, Entity entity, double fallDistance,
            CallbackInfo ci) {
        if (!(world instanceof ServerWorld)) return;

        LuaTable ctx = new LuaTable();
        LuaTable blockTable = new LuaTable();
        blockTable.set("id", LuaValue.valueOf(
                net.minecraft.registry.Registries.BLOCK.getId(state.getBlock()).toString()));
        LuaTable posTable = new LuaTable();
        posTable.set("x", LuaValue.valueOf(pos.getX()));
        posTable.set("y", LuaValue.valueOf(pos.getY()));
        posTable.set("z", LuaValue.valueOf(pos.getZ()));
        blockTable.set("pos", posTable);
        ctx.set("block", blockTable);

        // Expose entity type
        ctx.set("entityType", LuaValue.valueOf(
                net.minecraft.registry.Registries.ENTITY_TYPE.getId(entity.getType()).toString()));

        // If the trampler is a player, also expose the player context
        if (entity instanceof ServerPlayerEntity sp) {
            ctx.set("player", PlayerEventContext.buildContext(sp).get("player"));
        }

        boolean allowed = LuaEventBus.INSTANCE.fireCancellable("block.farmland_trampled", ctx);
        if (!allowed) {
            ci.cancel(); // block the trampling
        }
    }
}

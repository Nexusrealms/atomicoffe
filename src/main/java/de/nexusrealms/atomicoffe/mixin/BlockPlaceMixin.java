package de.nexusrealms.atomicoffe.mixin;

import de.nexusrealms.atomicoffe.event.BlockEventContext;
import de.nexusrealms.atomicoffe.event.LuaEventBus;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import org.luaj.vm2.LuaTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fires the Lua {@code "block.placed"} event whenever a {@link BlockItem} is
 * successfully placed by a player.
 *
 * <p>Injected at the {@code RETURN} of {@code BlockItem.place()} so we only
 * fire after vanilla placement logic has succeeded.
 */
@Mixin(BlockItem.class)
public class BlockPlaceMixin {

    @Inject(method = "place", at = @At("RETURN"))
    private void atomicoffe$onBlockPlace(
            ItemPlacementContext context, CallbackInfoReturnable<ActionResult> cir) {
        if (!cir.getReturnValue().isAccepted()) return;
        if (!(context.getPlayer() instanceof ServerPlayerEntity player)) return;

        BlockPos pos = context.getBlockPos();
        LuaTable ctx = BlockEventContext.buildContext(
                player, context.getWorld().getBlockState(pos), pos);
        LuaEventBus.INSTANCE.fire("block.placed", ctx);
    }
}

package de.nexusrealms.atomicoffe.mixin;

import de.nexusrealms.atomicoffe.event.LuaEventBus;
import de.nexusrealms.atomicoffe.event.PlayerEventContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.CraftingResultSlot;
import net.minecraft.server.network.ServerPlayerEntity;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fires the Lua {@code "item.crafted"} event when a player takes the output
 * from a crafting grid (both 2×2 and 3×3 crafting tables).
 *
 * <p>Injected at the HEAD of {@code CraftingResultSlot.onTakeItem} so the
 * stack still has its original count before it is consumed.
 */
@Mixin(CraftingResultSlot.class)
public class CraftingMixin {

    @Inject(method = "onTakeItem", at = @At("HEAD"))
    private void atomicoffe$onCraft(PlayerEntity player, ItemStack stack, CallbackInfo ci) {
        if (!(player instanceof ServerPlayerEntity sp)) return;
        if (stack.isEmpty()) return;

        LuaTable ctx = PlayerEventContext.buildContext(sp);
        ctx.set("item",  LuaValue.valueOf(Registries.ITEM.getId(stack.getItem()).toString()));
        ctx.set("count", LuaValue.valueOf(stack.getCount()));
        LuaEventBus.INSTANCE.fire("item.crafted", ctx);
    }
}

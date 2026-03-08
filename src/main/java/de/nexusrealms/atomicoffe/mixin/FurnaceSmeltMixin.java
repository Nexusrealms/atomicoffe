package de.nexusrealms.atomicoffe.mixin;

import de.nexusrealms.atomicoffe.event.LuaEventBus;
import net.minecraft.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.RecipeEntry;
import net.minecraft.recipe.input.SingleStackRecipeInput;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.Registries;
import net.minecraft.util.collection.DefaultedList;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fires the Lua {@code "item.smelted"} event after a furnace/blast-furnace/
 * smoker successfully completes a recipe and moves the result to the output slot.
 *
 * <p>Injected at TAIL of {@code AbstractFurnaceBlockEntity.craftRecipe} so the
 * output slot already contains the finished item.
 */
@Mixin(AbstractFurnaceBlockEntity.class)
public class FurnaceSmeltMixin {

    @Inject(method = "craftRecipe", at = @At("TAIL"))
    private static void atomicoffe$onSmelt(
            DynamicRegistryManager registryManager,
            RecipeEntry<?> recipe,
            SingleStackRecipeInput input,
            DefaultedList<ItemStack> slots,
            int count,
            CallbackInfoReturnable<Boolean> cir) {
        if (recipe == null) return;
        // Slot 2 is the output slot of any furnace-type block entity.
        // At TAIL the smelted item has already been placed/stacked there.
        if (slots.size() <= 2) return;
        ItemStack output = slots.get(2);
        if (output.isEmpty()) return;

        LuaTable ctx = new LuaTable();
        ctx.set("item",  LuaValue.valueOf(Registries.ITEM.getId(output.getItem()).toString()));
        ctx.set("count", LuaValue.valueOf(output.getCount()));
        LuaEventBus.INSTANCE.fire("item.smelted", ctx);
    }
}

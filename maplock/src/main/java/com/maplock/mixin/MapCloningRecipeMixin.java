package com.maplock.mixin;

import com.maplock.LockStorage;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.MapCloningRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Копирование в верстаке и крафтере: заполненная карта + пустые карты. */
@Mixin(MapCloningRecipe.class)
public class MapCloningRecipeMixin {
    @Inject(method = "assemble", at = @At("RETURN"), cancellable = true)
    private void maplock$blockCopy(CallbackInfoReturnable<ItemStack> cir) {
        if (LockStorage.isLocked(cir.getReturnValue())) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }
}

package com.maplock.mixin;

import com.maplock.LockStorage;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Копирование в столе картографа: слот 0 — карта, слот 1 — пустая карта, слот 2 — результат. */
@Mixin(CartographyTableMenu.class)
public class CartographyTableMenuMixin {
    @Inject(method = "slotsChanged", at = @At("TAIL"))
    private void maplock$blockCopy(Container container, CallbackInfo ci) {
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        ItemStack map = menu.getSlot(0).getItem();
        ItemStack extra = menu.getSlot(1).getItem();
        if (extra.is(Items.MAP) && LockStorage.isLocked(map)) {
            menu.getSlot(2).set(ItemStack.EMPTY);
        }
    }
}

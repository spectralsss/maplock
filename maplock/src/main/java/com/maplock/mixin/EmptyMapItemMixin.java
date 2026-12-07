package com.maplock.mixin;

import com.maplock.LockStorage;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.EmptyMapItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/** Запрет заполнять чистую карту (ПКМ) в защищённой зоне. Владельцу зоны можно. */
@Mixin(EmptyMapItem.class)
public class EmptyMapItemMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void maplock$blockArea(Level level, Player player, InteractionHand hand,
                                   CallbackInfoReturnable<InteractionResult> cir) {
        if (!(player instanceof ServerPlayer sp)) return;
        UUID owner = LockStorage.areaOwner(LockStorage.areaKey(level, player.getBlockX(), player.getBlockZ()));
        if (owner != null && !owner.equals(player.getUUID())) {
            sp.sendSystemMessage(Component.literal("Здесь нельзя заполнять карты: эта зона защищена."));
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}

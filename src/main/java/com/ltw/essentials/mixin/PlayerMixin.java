package com.ltw.essentials.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.ltw.essentials.elytra.ElytraSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** When a player tries to start gliding the game checks the chest slot for wings. This offers it the elytra slot's item too. */
@Mixin(Player.class)
public abstract class PlayerMixin {
    @ModifyExpressionValue(method = "tryToStartFallFlying", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/player/Player;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack ltwessentials$wingsToStartGliding(ItemStack chest) {
        return ElytraSlot.flightStack((Player) (Object) this, chest);
    }
}

package com.ltw.essentials.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.ltw.essentials.elytra.ElytraSlot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The client makes the same chest-slot check before it asks the server to start a glide. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/player/LocalPlayer;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack ltwessentials$wingsToStartGliding(ItemStack chest) {
        return ElytraSlot.flightStack((LocalPlayer) (Object) this, chest);
    }
}

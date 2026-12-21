package com.ltw.essentials.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.ltw.essentials.elytra.ElytraSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Each tick of a glide the game checks the chest slot for wings. This offers it the elytra slot's item too. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @ModifyExpressionValue(method = "updateFallFlying", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/LivingEntity;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack ltwessentials$wingsWhileGliding(ItemStack chest) {
        return ElytraSlot.flightStack((LivingEntity) (Object) this, chest);
    }
}

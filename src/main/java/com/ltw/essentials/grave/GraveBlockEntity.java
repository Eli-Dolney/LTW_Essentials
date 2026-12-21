package com.ltw.essentials.grave;

import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.ArmorItem;
import com.ltw.essentials.elytra.ElytraSlot;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** What a gravestone holds: the dead player's items, their name, and the day they died. */
public class GraveBlockEntity extends BlockEntity {
    private final List<ItemStack> items = new ArrayList<>();
    @Nullable private UUID ownerId;
    private String ownerName = "";
    private long day;
    /** Experience points kept for whoever opens the grave. */
    private int experience;

    public GraveBlockEntity(BlockPos pos, BlockState state) {
        super(Graves.BLOCK_ENTITY.get(), pos, state);
    }

    void fill(UUID ownerId, String ownerName, List<ItemStack> stacks, long day, int experience) {
        this.ownerId = ownerId;
        this.ownerName = ownerName;
        this.day = day;
        this.experience = Math.max(0, experience);
        items.clear();
        items.addAll(stacks);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    public String ownerName() {
        return ownerName;
    }

    public long day() {
        return day;
    }

    public int itemCount() {
        return items.size();
    }

    public int experience() {
        return experience;
    }

    /** Empties the grave of its experience and returns how much there was. */
    int takeExperience() {
        int taken = experience;
        experience = 0;
        setChanged();
        return taken;
    }

    boolean isOwner(Player player) {
        return ownerId == null || ownerId.equals(player.getUUID());
    }

    /** Empties the grave and returns what was in it. */
    List<ItemStack> takeAll() {
        List<ItemStack> taken = new ArrayList<>(items);
        items.clear();
        setChanged();
        return taken;
    }

    /** Hands everything to {@code player}: armour goes back on if that slot is free, the rest into the inventory. */
    void giveTo(Player player) {
        int points = takeExperience();
        if (points > 0) player.giveExperiencePoints(points);
        List<ItemStack> taken = takeAll();
        // Worn armour is dropped after the main inventory, so going backwards meets what was worn
        // before any spare piece that was only being carried.
        for (int i = taken.size() - 1; i >= 0; i--) {
            ItemStack stack = taken.get(i);
            if (!wearable(stack)) continue;
            EquipmentSlot slot = player.getEquipmentSlotForItem(stack);
            if (slot.isArmor() && player.getItemBySlot(slot).isEmpty()) {
                player.setItemSlot(slot, stack);
                taken.set(i, ItemStack.EMPTY);
            }
        }
        for (ItemStack stack : taken) {
            if (stack.isEmpty() || ElytraSlot.tryEquip(player, stack)) continue;
            // A creative player's full inventory "accepts" a stack by deleting it, so that case is dropped instead.
            boolean room = player.getInventory().getFreeSlot() >= 0 || player.getInventory().getSlotWithRemainingSpace(stack) >= 0;
            if (!room || !player.getInventory().add(stack)) player.drop(stack, false);
        }
    }

    /**
     * Armour goes straight back on. Pumpkins, heads and anything cursed to stay on are left for
     * the player to decide, and an elytra is left for its own slot.
     */
    private static boolean wearable(ItemStack stack) {
        return stack.getCount() == 1 && stack.getItem() instanceof ArmorItem
            && !EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) list.add(stack.save(registries));
        }
        tag.put("items", list);
        writeInscription(tag);
        if (ownerId != null) tag.putUUID("owner", ownerId);
        tag.putInt("experience", experience);
    }

    private void writeInscription(CompoundTag tag) {
        tag.putString("owner_name", ownerName);
        tag.putLong("day", day);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items.clear();
        for (Tag entry : tag.getList("items", Tag.TAG_COMPOUND)) {
            ItemStack.parse(registries, entry).ifPresent(items::add);
        }
        ownerId = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
        ownerName = tag.getString("owner_name");
        experience = tag.getInt("experience");
        day = tag.getLong("day");
    }

    /** Clients only draw the inscription, so they are never sent the contents. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        writeInscription(tag);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}

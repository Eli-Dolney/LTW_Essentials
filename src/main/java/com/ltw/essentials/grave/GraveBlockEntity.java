package com.ltw.essentials.grave;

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

    public GraveBlockEntity(BlockPos pos, BlockState state) {
        super(Graves.BLOCK_ENTITY.get(), pos, state);
    }

    void fill(UUID ownerId, String ownerName, List<ItemStack> stacks, long day) {
        this.ownerId = ownerId;
        this.ownerName = ownerName;
        this.day = day;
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
        for (ItemStack stack : takeAll()) {
            EquipmentSlot slot = player.getEquipmentSlotForItem(stack);
            if (slot.isArmor() && player.getItemBySlot(slot).isEmpty()) {
                player.setItemSlot(slot, stack);
            } else if (!ElytraSlot.tryEquip(player, stack) && !player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
        }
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

package stevesaddons.components;

import java.util.Iterator;
import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import stevesaddons.api.IHiddenInventory;
import vswe.stevesfactory.components.ItemBufferElement;
import vswe.stevesfactory.components.ItemSetting;
import vswe.stevesfactory.components.Setting;
import vswe.stevesfactory.components.SlotInventoryHolder;

public class AdvancedOutputItemCounter {

    private Setting setting;
    private boolean useWhiteList;
    private long currentInventoryStackSize;
    private long currentBufferStackSize;

    public AdvancedOutputItemCounter(List<ItemBufferElement> itemBuffer, List<SlotInventoryHolder> inventories,
            SlotInventoryHolder inventoryHolder, Setting setting, boolean useWhiteList) {
        this.setting = setting;
        this.useWhiteList = useWhiteList;
        if (setting != null && ((ItemSetting) setting).getItem() != null && setting.isLimitedByAmount()) {
            Iterator itr;
            ItemBufferElement itemBufferElement1;
            if (useWhiteList) {
                if ((inventories.get(0)).isShared()) {
                    itr = inventories.iterator();

                    while (itr.hasNext()) {
                        this.addInventory((SlotInventoryHolder) itr.next());
                    }
                } else {
                    this.addInventory(inventoryHolder);
                }
            } else {
                for (itr = itemBuffer.iterator(); itr
                        .hasNext(); this.currentBufferStackSize += itemBufferElement1.getBufferSize(setting)) {
                    itemBufferElement1 = (ItemBufferElement) itr.next();
                }
            }
        }
    }

    private void addInventory(SlotInventoryHolder inventoryHolder) {
        if (inventoryHolder.getTile() instanceof IHiddenInventory) {
            this.addInventory((IHiddenInventory) inventoryHolder.getTile());
        } else {
            this.addInventory(inventoryHolder.getInventory());
        }
    }

    private void addInventory(IHiddenInventory inventory) {
        this.currentInventoryStackSize += inventory.getExistingStackSize((ItemSetting) this.setting);
    }

    private void addInventory(IInventory inventory) {
        for (int i = 0; i < inventory.getSizeInventory(); ++i) {
            ItemStack item = inventory.getStackInSlot(i);
            if (((ItemSetting) this.setting).isEqualForCommandExecutor(item)) {
                this.currentInventoryStackSize += item.stackSize;
            }
        }
    }

    public boolean areSettingsSame(Setting setting) {
        return this.setting == null && setting == null
                || this.setting != null && setting != null && this.setting.getId() == setting.getId();
    }

    public int retrieveItemCount(int desiredItemCount) {
        if (this.setting != null && this.setting.isLimitedByAmount()) {
            long itemsAllowedToBeMoved;
            if (this.useWhiteList) {
                itemsAllowedToBeMoved = ((ItemSetting) this.setting).getItem().stackSize
                        - this.currentInventoryStackSize;
            } else {
                itemsAllowedToBeMoved = this.currentBufferStackSize - ((ItemSetting) this.setting).getItem().stackSize;
            }

            return (int) Math.max(Math.min(itemsAllowedToBeMoved, desiredItemCount), 0);
        } else {
            return desiredItemCount;
        }
    }

    /** @param taken how much left the buffer, more than what was inserted if some of it had to be dropped */
    public void modifyStackSize(int inserted, int taken) {
        if (this.useWhiteList) {
            this.currentInventoryStackSize += inserted;
        } else {
            this.currentBufferStackSize -= taken;
        }
    }
}

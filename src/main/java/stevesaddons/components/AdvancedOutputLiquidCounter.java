package stevesaddons.components;

import java.util.List;

import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;

import stevesaddons.api.IHiddenTank;
import vswe.stevesfactory.components.CommandExecutorRF;
import vswe.stevesfactory.components.LiquidBufferElement;
import vswe.stevesfactory.components.LiquidSetting;
import vswe.stevesfactory.components.Setting;
import vswe.stevesfactory.components.SlotInventoryHolder;
import vswe.stevesfactory.components.SlotSideTarget;

/**
 * {@link vswe.stevesfactory.components.OutputLiquidCounter} only looks at the first fluid of a tank, a hidden tank can
 * hold any number of them.
 */
public class AdvancedOutputLiquidCounter {

    private final Setting setting;
    private final boolean useWhiteList;
    private long currentTankTransferSize;
    private long currentBufferTransferSize;

    public AdvancedOutputLiquidCounter(List<LiquidBufferElement> liquidBuffer, List<SlotInventoryHolder> tanks,
            SlotInventoryHolder tank, Setting setting, boolean useWhiteList) {
        this.setting = setting;
        this.useWhiteList = useWhiteList;

        if (setting != null && setting.isValid() && setting.isLimitedByAmount()) {
            if (useWhiteList) {
                if (tanks.get(0).isShared()) {
                    for (SlotInventoryHolder tankHolder : tanks) addTank(tankHolder);
                } else {
                    addTank(tank);
                }
            } else {
                for (LiquidBufferElement element : liquidBuffer) {
                    currentBufferTransferSize += element.getBufferSize(setting);
                }
            }
        }
    }

    private void addTank(SlotInventoryHolder tankHolder) {
        int liquidId = ((LiquidSetting) setting).getLiquidId();
        if (tankHolder.getTile() instanceof IHiddenTank) {
            for (FluidTankInfo info : tankHolder.getTank().getTankInfo(ForgeDirection.UNKNOWN)) {
                if (info.fluid != null && info.fluid.getFluidID() == liquidId) {
                    currentTankTransferSize += info.fluid.amount;
                }
            }
            return;
        }

        int max = 0;
        for (SlotSideTarget slot : tankHolder.getValidSlots().values()) {
            for (int side : slot.getSides()) {
                FluidStack content = tankHolder.getTank()
                        .drain(ForgeDirection.VALID_DIRECTIONS[side], CommandExecutorRF.MAX_FLUID_TRANSFER, false);
                if (content != null && content.getFluidID() == liquidId) max = Math.max(max, content.amount);
            }
        }
        currentTankTransferSize += max;
    }

    public boolean areSettingsSame(Setting setting) {
        return this.setting == null && setting == null
                || this.setting != null && setting != null && this.setting.getId() == setting.getId();
    }

    public int retrieveItemCount(int desiredItemCount) {
        if (setting == null || !setting.isLimitedByAmount()) return desiredItemCount;
        long allowed = useWhiteList ? setting.getAmount() - currentTankTransferSize
                : currentBufferTransferSize - setting.getAmount();
        return (int) Math.max(Math.min(allowed, desiredItemCount), 0);
    }

    /** @param taken how much left the buffer, more than what was inserted if some of it had to be dropped */
    public void modifyStackSize(int inserted, int taken) {
        if (useWhiteList) {
            currentTankTransferSize += inserted;
        } else {
            currentBufferTransferSize -= taken;
        }
    }
}

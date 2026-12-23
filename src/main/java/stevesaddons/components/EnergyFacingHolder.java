package stevesaddons.components;

import net.minecraftforge.common.util.ForgeDirection;

import cofh.api.energy.IEnergyProvider;
import cofh.api.energy.IEnergyReceiver;

public class EnergyFacingHolder {

    private IEnergyProvider energyHandler;
    private ForgeDirection accessibleFace;

    public EnergyFacingHolder(IEnergyProvider energyHandler, ForgeDirection direction) {
        this.energyHandler = energyHandler;
        this.accessibleFace = direction;
    }

    public IEnergyProvider getEnergyProvider() {
        return energyHandler;
    }

    public ForgeDirection getAccessibleFace() {
        return accessibleFace;
    }

    public int extract(int amount, boolean simulate) {
        return energyHandler.extractEnergy(accessibleFace, amount, simulate);
    }

    public int giveBack(int amount) {
        return energyHandler instanceof IEnergyReceiver
                ? ((IEnergyReceiver) energyHandler).receiveEnergy(accessibleFace, amount, false)
                : 0;
    }
}

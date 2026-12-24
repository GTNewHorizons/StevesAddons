package stevesaddons.tileentities;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.Packet;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import cofh.api.energy.IEnergyProvider;
import cofh.api.energy.IEnergyReceiver;
import stevesaddons.components.ComponentMenuRF;
import stevesaddons.components.ComponentMenuRFInput;
import stevesaddons.components.ComponentMenuTargetRF;
import stevesaddons.helpers.StevesEnum;
import stevesaddons.network.MessageHandler;
import stevesaddons.network.message.RFNodeUpdateMessage;
import vswe.stevesfactory.blocks.ClusterMethodRegistration;
import vswe.stevesfactory.blocks.ISystemListener;
import vswe.stevesfactory.blocks.TileEntityClusterElement;
import vswe.stevesfactory.blocks.TileEntityManager;
import vswe.stevesfactory.components.ComponentMenu;
import vswe.stevesfactory.components.FlowComponent;

public class TileEntityRFNode extends TileEntityClusterElement
        implements IEnergyProvider, IEnergyReceiver, ISystemListener {

    public static final int MAX_BUFFER = 96000;
    private static final int REFRESH_INTERVAL = 20;
    private boolean[] inputSides = new boolean[6];
    private boolean[] outputSides = new boolean[6];
    private Set<TileEntityManager> managers = new HashSet<TileEntityManager>();
    private boolean refresh;
    private int ticks;
    private static final String STORED = "Stored";
    private boolean updated = true;
    private int stored;

    @Override
    public void updateEntity() {
        super.updateEntity();
        if (!worldObj.isRemote) {
            // Nothing tells the node about a deleted command, so it has to look for itself now and then
            if (refresh || !managers.isEmpty() && ++ticks % REFRESH_INTERVAL == 0) {
                refresh = false;
                updateConnections();
            }
            if (!this.isPartOfCluster() && updated) sendUpdatePacket();
            for (int i = 0; i < inputSides.length; i++) {
                if (!inputSides[i] && !outputSides[i]) continue;
                ForgeDirection dir = ForgeDirection.getOrientation(i);
                TileEntity te = getTileEntity(dir);
                if (inputSides[i] && te instanceof IEnergyProvider) {
                    int amount = ((IEnergyProvider) te).extractEnergy(dir.getOpposite(), MAX_BUFFER - stored, false);
                    this.receiveEnergy(dir, amount, false);
                }
                if (outputSides[i] && te instanceof IEnergyReceiver) {
                    int amount = ((IEnergyReceiver) te).receiveEnergy(dir.getOpposite(), stored, false);
                    this.extractEnergy(dir, amount, false);
                }
            }
        }
    }

    private TileEntity getTileEntity(ForgeDirection dir) {
        return worldObj.getTileEntity(xCoord + dir.offsetX, yCoord + dir.offsetY, zCoord + dir.offsetZ);
    }

    private void sendUpdatePacket() {
        MessageHandler.INSTANCE.sendToAll(new RFNodeUpdateMessage(this));
        updated = false;
    }

    @Override
    public void writeContentToNBT(NBTTagCompound tagCompound) {
        tagCompound.setInteger(STORED, stored);
    }

    @Override
    public void readContentFromNBT(NBTTagCompound tagCompound) {
        stored = tagCompound.getInteger(STORED);
    }

    @Override
    public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
        if (inputSides[from.ordinal()]) {
            int toReceive = Math.min(maxReceive, MAX_BUFFER - stored);
            if (!simulate) stored += toReceive;
            return toReceive;
        }
        return 0;
    }

    @Override
    public int extractEnergy(ForgeDirection from, int maxExtract, boolean simulate) {
        if (outputSides[from.ordinal()]) {
            int toExtract = Math.min(maxExtract, stored);
            if (!simulate) stored -= toExtract;
            return toExtract;
        }
        return 0;
    }

    @Override
    public int getEnergyStored(ForgeDirection from) {
        return stored;
    }

    @Override
    public int getMaxEnergyStored(ForgeDirection from) {
        return MAX_BUFFER;
    }

    @Override
    public boolean canConnectEnergy(ForgeDirection from) {
        return outputSides[from.ordinal()] || inputSides[from.ordinal()];
    }

    @Override
    public void added(TileEntityManager tileEntityManager) {
        managers.add(tileEntityManager);
        refresh = true;
    }

    @Override
    public void removed(TileEntityManager tileEntityManager) {
        managers.remove(tileEntityManager);
        refresh = true;
    }

    @Override
    protected EnumSet<ClusterMethodRegistration> getRegistrations() {
        return EnumSet.of(StevesEnum.CONNECT_ENERGY, StevesEnum.EXTRACT_ENERGY, StevesEnum.RECEIVE_ENERGY);
    }

    public boolean isInput(int side) {
        return inputSides[side];
    }

    public boolean isOutput(int side) {
        return outputSides[side];
    }

    public void setOutputSides(boolean[] outputSides) {
        this.outputSides = outputSides;
    }

    public void setInputSides(boolean[] inputSides) {
        this.inputSides = inputSides;
    }

    public boolean[] getOutputs() {
        return outputSides;
    }

    public boolean[] getInputs() {
        return inputSides;
    }

    @Override
    public Packet getDescriptionPacket() {
        writeToNBT(new NBTTagCompound());
        return MessageHandler.INSTANCE.getPacketFrom(new RFNodeUpdateMessage(this));
    }

    /** Call this when a command that can use this node has changed */
    public void refreshConnections() {
        refresh = true;
    }

    /** Collects the sides from all the commands that use this node right now, so none can stay behind. */
    private void updateConnections() {
        boolean[] inputs = new boolean[6];
        boolean[] outputs = new boolean[6];
        for (Iterator<TileEntityManager> itr = managers.iterator(); itr.hasNext();) {
            TileEntityManager manager = itr.next();
            if (isGone(manager)) {
                itr.remove();
                continue;
            }
            for (FlowComponent component : manager.getFlowItems()) {
                ComponentMenu menu = component.getMenus().get(0);
                if (!(menu instanceof ComponentMenuRF) || !((ComponentMenuRF) menu).isSelected(this)) continue;
                boolean[] sides = menu instanceof ComponentMenuRFInput ? inputs : outputs;
                ComponentMenuTargetRF target = (ComponentMenuTargetRF) component.getMenus().get(1);
                for (int i = 0; i < sides.length; i++) sides[i] |= target.isActive(i);
            }
        }
        if (!Arrays.equals(inputs, inputSides) || !Arrays.equals(outputs, outputSides)) updated = true;
        inputSides = inputs;
        outputSides = outputs;
    }

    /** Broken, or replaced by a new one when its chunk was loaded again. It still counts while it is unloaded. */
    private boolean isGone(TileEntityManager manager) {
        int x = manager.xCoord, y = manager.yCoord, z = manager.zCoord;
        return manager.isInvalid() || worldObj.blockExists(x, y, z) && worldObj.getTileEntity(x, y, z) != manager;
    }
}

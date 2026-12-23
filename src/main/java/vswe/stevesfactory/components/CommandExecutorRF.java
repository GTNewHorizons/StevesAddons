package vswe.stevesfactory.components;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import cofh.api.energy.IEnergyConnection;
import cofh.api.energy.IEnergyProvider;
import cofh.api.energy.IEnergyReceiver;
import powercrystals.minefactoryreloaded.api.IDeepStorageUnit;
import stevesaddons.api.IHiddenInventory;
import stevesaddons.api.IHiddenTank;
import stevesaddons.api.INetworkTank;
import stevesaddons.api.IReservable;
import stevesaddons.components.AdvancedConditionSettingChecker;
import stevesaddons.components.AdvancedOutputItemCounter;
import stevesaddons.components.AdvancedOutputLiquidCounter;
import stevesaddons.components.AdvancedSlotInventoryHolder;
import stevesaddons.components.ComponentMenuRFCondition;
import stevesaddons.components.ComponentMenuTargetRF;
import stevesaddons.components.ComponentMenuTriggered;
import stevesaddons.components.EnergyFacingHolder;
import stevesaddons.components.RFBufferElement;
import stevesaddons.helpers.StevesEnum;
import vswe.stevesfactory.blocks.ConnectionBlock;
import vswe.stevesfactory.blocks.ConnectionBlockType;
import vswe.stevesfactory.blocks.TileEntityCreative;
import vswe.stevesfactory.blocks.TileEntityManager;
import vswe.stevesfactory.components.ComponentMenuListOrder.LoopOrder;
import vswe.stevesfactory.components.ComponentMenuVariable.VariableMode;

public class CommandExecutorRF extends CommandExecutor {

    private static final int BATCH_STACKS = 64;
    private static final int MAX_BATCHES = 64;
    private static final int MAX_BUSES = 8;
    private TileEntityManager manager;
    private List<RFBufferElement> rfBuffer;
    private List<CraftingBufferFluidElement> craftingBufferHigh;
    private List<CraftingBufferFluidElement> craftingBufferLow;
    private List<Integer> usedCommands;
    public static final int MAX_FLUID_TRANSFER = 10000000;

    public CommandExecutorRF(TileEntityManager manager) {
        super(manager);
        this.manager = manager;
        this.itemBuffer = new ArrayList<ItemBufferElement>();
        this.craftingBufferHigh = new ArrayList<CraftingBufferFluidElement>();
        this.craftingBufferLow = new ArrayList<CraftingBufferFluidElement>();
        this.rfBuffer = new ArrayList<RFBufferElement>();
        this.liquidBuffer = new ArrayList<LiquidBufferElement>();
        this.usedCommands = new ArrayList<Integer>();
    }

    private CommandExecutorRF(TileEntityManager manager, List<ItemBufferElement> itemBufferSplit,
            List<CraftingBufferFluidElement> craftingBufferHighSplit,
            List<CraftingBufferFluidElement> craftingBufferLowSplit, List<LiquidBufferElement> liquidBufferSplit,
            List<RFBufferElement> rfBuffer, List<Integer> usedCommandCopy) {
        super(manager);
        this.manager = manager;
        this.itemBuffer = itemBufferSplit;
        this.craftingBufferHigh = craftingBufferHighSplit;
        this.craftingBufferLow = craftingBufferLowSplit;
        this.usedCommands = usedCommandCopy;
        this.rfBuffer = rfBuffer;
        this.liquidBuffer = liquidBufferSplit;
    }

    public void executeTriggerCommand(FlowComponent command, EnumSet<ConnectionOption> validTriggerOutputs) {
        for (Variable variable : this.manager.getVariables()) {
            if (variable.isValid() && (!variable.hasBeenExecuted()
                    || ((ComponentMenuVariable) variable.getDeclaration().getMenus().get(0)).getVariableMode()
                            == VariableMode.LOCAL)) {
                this.executeCommand(variable.getDeclaration(), 0);
                variable.setExecuted(true);
            }
        }
        this.executeChildCommands(command, validTriggerOutputs);
    }

    private void executeChildCommands(FlowComponent command, EnumSet<ConnectionOption> validTriggerOutputs) {
        for (int i = 0; i < command.getConnectionSet().getConnections().length; ++i) {
            Connection connection = command.getConnection(i);
            ConnectionOption option = command.getConnectionSet().getConnections()[i];
            if (connection != null && !option.isInput() && validTriggerOutputs.contains(option)) {
                this.executeCommand(
                        this.manager.getFlowItems().get(connection.getComponentId()),
                        connection.getConnectionId());
            }
        }
    }

    private void executeCommand(FlowComponent command, int connectionId) {
        if (!this.usedCommands.contains(Integer.valueOf(command.getId()))) {
            try {
                this.usedCommands.add(command.getId());
                switch (command.getType().ordinal()) {
                    case 0:
                        ComponentMenuTriggered trigger = (ComponentMenuTriggered) command.getMenus().get(6);
                        trigger.setCountdown();
                        return;
                    case 1:
                        List<SlotInventoryHolder> inputInventory = this.getInventories(command.getMenus().get(0));
                        if (inputInventory != null) {
                            this.getValidSlots(command.getMenus().get(1), inputInventory, true);
                            this.getItems(command.getMenus().get(2), inputInventory);
                        }
                        break;
                    case 2:
                        List<SlotInventoryHolder> outputInventory = this.getInventories(command.getMenus().get(0));
                        if (outputInventory != null) {
                            this.getValidSlots(command.getMenus().get(1), outputInventory, true);
                            this.insertItems(command.getMenus().get(2), outputInventory);
                        }
                        break;
                    case 3:
                        List<SlotInventoryHolder> conditionInventory = this.getInventories(command.getMenus().get(0));
                        if (conditionInventory != null) {
                            this.getValidSlots(command.getMenus().get(1), conditionInventory, false);
                            if (this.searchForStuff(command.getMenus().get(2), conditionInventory, false)) {
                                this.executeChildCommands(command, EnumSet.of(ConnectionOption.CONDITION_TRUE));
                            } else {
                                this.executeChildCommands(command, EnumSet.of(ConnectionOption.CONDITION_FALSE));
                            }

                            return;
                        }

                        return;
                    case 4:
                        if (ComponentMenuSplit.isSplitConnection(command)
                                && this.splitFlow(command.getMenus().get(0))) {
                            return;
                        }
                        break;
                    case 5:
                        List<SlotInventoryHolder> inputTank = this.getTanks(command.getMenus().get(0));
                        if (inputTank != null) {
                            this.getValidTanks(command.getMenus().get(1), inputTank);
                            this.getLiquids(command.getMenus().get(2), inputTank);
                        }
                        break;
                    case 6:
                        List<SlotInventoryHolder> outputTank = this.getTanks(command.getMenus().get(0));
                        if (outputTank != null) {
                            this.getValidTanks(command.getMenus().get(1), outputTank);
                            this.insertLiquids(command.getMenus().get(2), outputTank);
                        }
                        break;
                    case 7:
                        List<SlotInventoryHolder> conditionTank = this.getTanks(command.getMenus().get(0));
                        if (conditionTank != null) {
                            this.getValidTanks(command.getMenus().get(1), conditionTank);
                            if (this.searchForStuff(command.getMenus().get(2), conditionTank, true)) {
                                this.executeChildCommands(command, EnumSet.of(ConnectionOption.CONDITION_TRUE));
                            } else {
                                this.executeChildCommands(command, EnumSet.of(ConnectionOption.CONDITION_FALSE));
                            }

                            return;
                        }

                        return;
                    case 8:
                        List<SlotInventoryHolder> emitters = this.getEmitters(command.getMenus().get(0));
                        if (emitters != null) {
                            for (SlotInventoryHolder emitter : emitters) {
                                emitter.getEmitter().updateState(
                                        (ComponentMenuRedstoneSidesEmitter) command.getMenus().get(1),
                                        (ComponentMenuRedstoneOutput) command.getMenus().get(2),
                                        (ComponentMenuPulse) command.getMenus().get(3));
                            }
                        }
                        break;
                    case 9:
                        List<SlotInventoryHolder> nodes = this.getNodes(command.getMenus().get(0));
                        if (nodes != null) {
                            if (this.evaluateRedstoneCondition(nodes, command)) {
                                this.executeChildCommands(command, EnumSet.of(ConnectionOption.CONDITION_TRUE));
                            } else {
                                this.executeChildCommands(command, EnumSet.of(ConnectionOption.CONDITION_FALSE));
                            }

                            return;
                        }

                        return;
                    case 10:
                        List<SlotInventoryHolder> tiles = this.getTiles(command.getMenus().get(2));
                        if (tiles != null) {
                            this.updateVariable(
                                    tiles,
                                    (ComponentMenuVariable) command.getMenus().get(0),
                                    (ComponentMenuListOrder) command.getMenus().get(3));
                        }
                        break;
                    case 11:
                        this.updateForLoop(
                                command,
                                (ComponentMenuVariableLoop) command.getMenus().get(0),
                                (ComponentMenuContainerTypes) command.getMenus().get(1),
                                (ComponentMenuListOrder) command.getMenus().get(2));
                        this.executeChildCommands(command, EnumSet.of(ConnectionOption.STANDARD_OUTPUT));
                        return;
                    case 12:
                        CraftingBufferFluidElement element = new CraftingBufferFluidElement(
                                this,
                                (ComponentMenuCrafting) command.getMenus().get(0),
                                (ComponentMenuContainerScrap) command.getMenus().get(2));
                        if (((ComponentMenuCraftingPriority) command.getMenus().get(1)).shouldPrioritizeCrafting()) {
                            this.craftingBufferHigh.add(element);
                        } else {
                            this.craftingBufferLow.add(element);
                        }
                        break;
                    case 13:
                        if (connectionId < command.getChildrenInputNodes().size()) {
                            this.executeChildCommands(
                                    command.getChildrenInputNodes().get(connectionId),
                                    EnumSet.allOf(ConnectionOption.class));
                        }
                        return;
                    case 14:
                        FlowComponent parent = command.getParent();
                        if (parent != null) {
                            for (int var28 = 0; var28 < parent.getChildrenOutputNodes().size(); ++var28) {
                                if (command.equals(parent.getChildrenOutputNodes().get(var28))) {
                                    Connection var30 = parent
                                            .getConnection(parent.getConnectionSet().getInputCount() + var28);
                                    if (var30 != null) {
                                        this.executeCommand(
                                                this.manager.getFlowItems().get(var30.getComponentId()),
                                                var30.getConnectionId());
                                    }

                                    return;
                                }
                            }
                        }
                        return;
                    case 15:
                        List<SlotInventoryHolder> camouflage = this.getCamouflage(command.getMenus().get(0));
                        if (camouflage != null) {
                            ComponentMenuCamouflageShape var29 = (ComponentMenuCamouflageShape) command.getMenus()
                                    .get(1);
                            ComponentMenuCamouflageInside var31 = (ComponentMenuCamouflageInside) command.getMenus()
                                    .get(2);
                            ComponentMenuCamouflageSides var32 = (ComponentMenuCamouflageSides) command.getMenus()
                                    .get(3);
                            ComponentMenuCamouflageItems items = (ComponentMenuCamouflageItems) command.getMenus()
                                    .get(4);
                            if (items.isFirstRadioButtonSelected() || items.getSettings().get(0).isValid()) {
                                ItemStack itemStack = items.isFirstRadioButtonSelected() ? null
                                        : ((ItemSetting) items.getSettings().get(0)).getItem();

                                for (SlotInventoryHolder slotInventoryHolder : camouflage) {
                                    slotInventoryHolder.getCamouflage().setBounds(var29);

                                    for (int i = 0; i < ForgeDirection.VALID_DIRECTIONS.length; ++i) {
                                        if (var32.isSideRequired(i)) {
                                            slotInventoryHolder.getCamouflage()
                                                    .setItem(itemStack, i, var31.getCurrentType());
                                        }
                                    }
                                }
                            }
                        }
                        break;
                    case 16:
                        List<SlotInventoryHolder> sign = this.getSign(command.getMenus().get(0));
                        if (sign != null) {
                            for (SlotInventoryHolder slotInventoryHolder : sign) {
                                slotInventoryHolder.getSign()
                                        .updateSign((ComponentMenuSignText) command.getMenus().get(1));
                            }
                        }
                        break;
                    case 17:
                        List<SlotInventoryHolder> inputStorage = this.getRFInput(command.getMenus().get(0));
                        if (inputStorage != null) {
                            this.getInputRF(command.getMenus().get(1), inputStorage);
                        }
                        break;
                    case 18:
                        List<SlotInventoryHolder> outputStorage = this.getRFOutput(command.getMenus().get(0));
                        if (outputStorage != null) {
                            this.insertRF(command.getMenus().get(1), outputStorage);
                        }
                        break;
                    case 19:
                        List<SlotInventoryHolder> conditionStorage = this.getRFStorage(command.getMenus().get(0));
                        if (conditionStorage != null) {
                            if (this.searchForPower(
                                    (ComponentMenuTargetRF) command.getMenus().get(1),
                                    (ComponentMenuRFCondition) command.getMenus().get(2),
                                    conditionStorage)) {
                                this.executeChildCommands(command, EnumSet.of(ConnectionOption.CONDITION_TRUE));
                            } else {
                                this.executeChildCommands(command, EnumSet.of(ConnectionOption.CONDITION_FALSE));
                            }
                            return;
                        }
                }

                this.executeChildCommands(command, EnumSet.allOf(ConnectionOption.class));
            } finally {
                this.usedCommands.remove(Integer.valueOf(command.getId()));
            }
        }
    }

    private List<SlotInventoryHolder> getEmitters(ComponentMenu componentMenu) {
        return getContainers(this.manager, componentMenu, ConnectionBlockType.EMITTER);
    }

    private List<SlotInventoryHolder> getInventories(ComponentMenu componentMenu) {
        return getContainers(this.manager, componentMenu, ConnectionBlockType.INVENTORY);
    }

    private List<SlotInventoryHolder> getTanks(ComponentMenu componentMenu) {
        return getContainers(this.manager, componentMenu, ConnectionBlockType.TANK);
    }

    private List<SlotInventoryHolder> getRFInput(ComponentMenu componentMenu) {
        return getContainers(this.manager, componentMenu, StevesEnum.RF_PROVIDER);
    }

    private List<SlotInventoryHolder> getRFOutput(ComponentMenu componentMenu) {
        return getContainers(this.manager, componentMenu, StevesEnum.RF_RECEIVER);
    }

    private List<SlotInventoryHolder> getRFStorage(ComponentMenu componentMenu) {
        return getContainers(this.manager, componentMenu, StevesEnum.RF_CONNECTION);
    }

    private List<SlotInventoryHolder> getNodes(ComponentMenu componentMenu) {
        return getContainers(this.manager, componentMenu, ConnectionBlockType.NODE);
    }

    private List<SlotInventoryHolder> getCamouflage(ComponentMenu componentMenu) {
        return getContainers(this.manager, componentMenu, ConnectionBlockType.CAMOUFLAGE);
    }

    private List<SlotInventoryHolder> getSign(ComponentMenu componentMenu) {
        return getContainers(this.manager, componentMenu, ConnectionBlockType.SIGN);
    }

    private List<SlotInventoryHolder> getTiles(ComponentMenu componentMenu) {
        return getContainers(this.manager, componentMenu, null);
    }

    public static List<SlotInventoryHolder> getContainers(TileEntityManager manager, ComponentMenu componentMenu,
            ConnectionBlockType type) {
        if (!(componentMenu instanceof ComponentMenuContainer)) return null;
        ComponentMenuContainer menuContainer = (ComponentMenuContainer) componentMenu;
        if (menuContainer.getSelectedInventories().size() == 0) {
            return null;
        } else {
            ArrayList<SlotInventoryHolder> ret = new ArrayList<SlotInventoryHolder>();
            List<ConnectionBlock> inventories = manager.getConnectedInventories();
            Variable[] variables = manager.getVariables();

            int i;
            label50: for (i = 0; i < variables.length; ++i) {
                Variable selected = variables[i];
                if (selected.isValid()) {

                    for (int val : menuContainer.getSelectedInventories()) {
                        if (val == i) {
                            List<Integer> selection = selected.getContainers();
                            EnumSet<ConnectionBlockType> validTypes = ((ComponentMenuContainerTypes) selected
                                    .getDeclaration().getMenus().get(1)).getValidTypes();
                            Iterator<Integer> i$1 = selection.iterator();

                            while (true) {
                                if (!i$1.hasNext()) {
                                    continue label50;
                                }

                                int selected1 = i$1.next();
                                addContainer(inventories, ret, selected1, menuContainer, type, validTypes);
                            }
                        }
                    }
                }
            }

            EnumSet<ConnectionBlockType> allTypes = EnumSet.allOf(ConnectionBlockType.class);
            for (i = 0; i < menuContainer.getSelectedInventories().size(); ++i) {
                int var14 = menuContainer.getSelectedInventories().get(i) - VariableColor.values().length;
                addContainer(inventories, ret, var14, menuContainer, type, allTypes);
            }

            if (ret.isEmpty()) {
                return null;
            } else {
                return ret;
            }
        }
    }

    private static void addContainer(List<ConnectionBlock> inventories, List<SlotInventoryHolder> ret, int selected,
            ComponentMenuContainer menuContainer, ConnectionBlockType requestType,
            EnumSet<ConnectionBlockType> variableType) {
        if (selected >= 0 && selected < inventories.size()) {
            ConnectionBlock connection = inventories.get(selected);
            if (connection.isOfType(requestType) && connection.isOfAnyType(variableType)
                    && !connection.getTileEntity().isInvalid()
                    && !containsTe(ret, connection.getTileEntity())) {
                ret.add(
                        new AdvancedSlotInventoryHolder(
                                selected,
                                connection.getTileEntity(),
                                menuContainer.getOption()));
            }
        }
    }

    private static boolean containsTe(List<SlotInventoryHolder> lst, TileEntity te) {
        Iterator<SlotInventoryHolder> i$ = lst.iterator();

        SlotInventoryHolder slotInventoryHolder;
        do {
            if (!i$.hasNext()) {
                return false;
            }

            slotInventoryHolder = i$.next();
        } while (slotInventoryHolder.getTile().xCoord != te.xCoord || slotInventoryHolder.getTile().yCoord != te.yCoord
                || slotInventoryHolder.getTile().zCoord != te.zCoord
                || !slotInventoryHolder.getTile().getClass().equals(te.getClass()));

        return true;
    }

    private void getValidSlots(ComponentMenu componentMenu, List<SlotInventoryHolder> inventories, boolean sided) {
        ComponentMenuTargetInventory menuTarget = (ComponentMenuTargetInventory) componentMenu;

        for (SlotInventoryHolder slotInventoryHolder : inventories) {
            if (!(slotInventoryHolder.getTile() instanceof IHiddenInventory)) {
                IInventory inventory = slotInventoryHolder.getInventory();
                Map<Integer, SlotSideTarget> validSlots = slotInventoryHolder.getValidSlots();

                for (int side = 0; side < ComponentMenuTarget.directions.length; ++side) {
                    if (menuTarget.isActive(side)) {
                        int[] inventoryValidSlots;
                        int start;
                        if (sided && inventory instanceof ISidedInventory) {
                            inventoryValidSlots = ((ISidedInventory) inventory).getAccessibleSlotsFromSide(side);
                        } else {
                            inventoryValidSlots = new int[inventory.getSizeInventory()];

                            for (start = 0; start < inventoryValidSlots.length; inventoryValidSlots[start] = start++);
                        }

                        int end;
                        if (menuTarget.useAdvancedSetting(side)) {
                            start = menuTarget.getStart(side);
                            end = menuTarget.getEnd(side);
                        } else {
                            start = 0;
                            end = inventory.getSizeInventory();
                        }

                        if (start <= end) {
                            for (int inventoryValidSlot : inventoryValidSlots) {
                                if (inventoryValidSlot >= start && inventoryValidSlot <= end) {
                                    SlotSideTarget target = validSlots.get(inventoryValidSlot);
                                    if (target == null) {
                                        validSlots
                                                .put(inventoryValidSlot, new SlotSideTarget(inventoryValidSlot, side));
                                    } else {
                                        target.addSide(side);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private boolean searchForPower(ComponentMenuTargetRF menuTarget, ComponentMenuRFCondition componentMenu,
            List<SlotInventoryHolder> cells) {
        List<Integer> validSides = getValidSides(menuTarget);
        long total = 0;
        for (SlotInventoryHolder cell : cells) total += getStoredRF(cell.getTile(), validSides);
        return (total < componentMenu.getAmount()) == componentMenu.isLessThan();
    }

    /**
     * Every side can show the same energy, so only the first valid one that has some is used. Without any selected side
     * all of them are valid, whether they connect or not: the menu starts like that.
     */
    private static int getStoredRF(TileEntity tile, List<Integer> validSides) {
        if (!(tile instanceof IEnergyConnection)) return 0;
        for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
            boolean valid = validSides.contains(dir.ordinal()) && ((IEnergyConnection) tile).canConnectEnergy(dir);
            if (!valid && !validSides.isEmpty()) continue;
            int stored = 0;
            if (tile instanceof IEnergyReceiver) stored = ((IEnergyReceiver) tile).getEnergyStored(dir);
            else if (tile instanceof IEnergyProvider) stored = ((IEnergyProvider) tile).getEnergyStored(dir);
            if (stored > 0) return stored;
        }
        return 0;
    }

    private void getInputRF(ComponentMenu componentMenu, List<SlotInventoryHolder> inputStorage) {
        ComponentMenuTargetRF menuTarget = (ComponentMenuTargetRF) componentMenu;
        List<Integer> validSides = getValidSides(menuTarget);
        for (SlotInventoryHolder anInputStorage : inputStorage) {
            IEnergyProvider cell = (IEnergyProvider) anInputStorage.getTile();
            if (cell == null) continue;
            // if (cell instanceof TileEntityRFNode)
            // ((TileEntityRFNode)cell).setInputSides(validSides.toArray(new
            // Integer[validSides.size()]));
            for (int side : validSides) {
                ForgeDirection dir = ForgeDirection.getOrientation(side);
                int extractEnergy = cell.extractEnergy(dir, Integer.MAX_VALUE, true);
                if (extractEnergy > 0) {
                    rfBuffer.add(
                            new RFBufferElement(
                                    componentMenu.getParent(),
                                    anInputStorage,
                                    new EnergyFacingHolder(cell, dir)));
                    break;
                }
            }
        }
    }

    private List<Integer> getValidSides(ComponentMenuTargetRF menuTarget) {
        List<Integer> validDirections = new ArrayList<Integer>();
        for (int side = 0; side < ComponentMenuTarget.directions.length; ++side) {
            if (menuTarget.isActive(side)) {
                validDirections.add(side);
            }
        }
        return validDirections;
    }

    private void insertRF(ComponentMenu componentMenu, List<SlotInventoryHolder> outputStorage) {
        ComponentMenuTargetRF menuTarget = (ComponentMenuTargetRF) componentMenu;
        long bufferSize = 0;
        for (RFBufferElement rfElement : rfBuffer) bufferSize += rfElement.getMaxExtract();
        List<Integer> validSides = getValidSides(menuTarget);
        List<IEnergyReceiver> validOutputs = new ArrayList<IEnergyReceiver>();
        for (SlotInventoryHolder holder : outputStorage) {
            IEnergyReceiver cell = (IEnergyReceiver) holder.getTile();
            if (cell == null) continue;
            // if (cell instanceof TileEntityRFNode)
            // ((TileEntityRFNode)cell).setOutputSides(validSides.toArray(new
            // Integer[validSides.size()]));
            for (int side : validSides) {
                int maxReceive = cell.receiveEnergy(ForgeDirection.getOrientation(side), Integer.MAX_VALUE, true);
                if (maxReceive > 0) {
                    validOutputs.add(cell);
                    break;
                }
            }
        }
        insertRF(validSides.toArray(new Integer[validSides.size()]), validOutputs, bufferSize);
    }

    /**
     * Shares the buffered RF evenly between the outputs. An output that takes less than its share is full or limited,
     * so it is dropped and the rest goes to the others.
     */
    private void insertRF(Integer[] directions, List<IEnergyReceiver> validOutputs, long bufferSize) {
        while (bufferSize > 0 && !validOutputs.isEmpty() && !rfBuffer.isEmpty()) {
            int outputsLeft = validOutputs.size();
            for (Iterator<IEnergyReceiver> itr = validOutputs.iterator(); itr.hasNext() && bufferSize > 0
                    && !rfBuffer.isEmpty(); outputsLeft--) {
                IEnergyReceiver cell = itr.next();
                int share = (int) Math.min(Integer.MAX_VALUE, (bufferSize - 1) / outputsLeft + 1);
                int inserted = transferRF(cell, directions, share);
                if (inserted < share) itr.remove();
                bufferSize -= inserted;
            }
        }
    }

    /**
     * Moves up to amount RF into the receiver. The energy is taken out of the storages before it is inserted: what they
     * report can count the same energy twice, so only what really came out may be given to the receiver.
     */
    private int transferRF(IEnergyReceiver receiver, Integer[] directions, int amount) {
        for (int side : directions) {
            ForgeDirection dir = ForgeDirection.getOrientation(side);
            int accepted = Math.min(amount, receiver.receiveEnergy(dir, amount, true));
            if (accepted > 0) {
                Map<RFBufferElement, Integer> extracted = new LinkedHashMap<RFBufferElement, Integer>();
                int total = extractRF(accepted, extracted);
                if (total <= 0) return 0;
                int inserted = receiver.receiveEnergy(dir, total, false);
                if (inserted < total) refundRF(extracted, total - inserted);
                return inserted;
            }
        }
        return 0;
    }

    /** Takes RF evenly from the buffered storages, dropping the ones that can't give any more. */
    private int extractRF(int amount, Map<RFBufferElement, Integer> extracted) {
        int left = amount;
        while (left > 0 && !rfBuffer.isEmpty()) {
            int share = (left - 1) / rfBuffer.size() + 1;
            for (Iterator<RFBufferElement> itr = rfBuffer.iterator(); itr.hasNext() && left > 0;) {
                RFBufferElement element = itr.next();
                int wanted = Math.min(share, left);
                int removed = element.removeRF(wanted);
                if (removed < wanted) itr.remove();
                if (removed > 0) {
                    Integer previous = extracted.get(element);
                    extracted.put(element, previous == null ? removed : previous + removed);
                    left -= removed;
                }
            }
        }
        return amount - left;
    }

    /** Gives back what a receiver refused after having accepted it in the simulation. */
    private void refundRF(Map<RFBufferElement, Integer> extracted, int amount) {
        for (Map.Entry<RFBufferElement, Integer> entry : extracted.entrySet()) {
            if (amount <= 0) return;
            amount -= entry.getKey().returnRF(Math.min(amount, entry.getValue()));
        }
    }

    private boolean isSlotValid(IInventory inventory, ItemStack item, SlotSideTarget slot, boolean isInput) {
        if (item == null) {
            return false;
        } else {
            if (inventory instanceof ISidedInventory) {
                boolean hasValidSide = false;

                for (int side : slot.getSides()) {
                    if (isInput && ((ISidedInventory) inventory).canExtractItem(slot.getSlot(), item, side)) {
                        hasValidSide = true;
                        break;
                    }

                    if (!isInput && ((ISidedInventory) inventory).canInsertItem(slot.getSlot(), item, side)) {
                        hasValidSide = true;
                        break;
                    }
                }

                if (!hasValidSide) {
                    return false;
                }
            }
            return isInput || inventory.isItemValidForSlot(slot.getSlot(), item);
        }
    }

    private boolean isSlotValid(IInventory inventory, ItemStack item, SlotSideTarget slot) {
        if (item == null) {
            return false;
        } else {
            if (inventory instanceof ISidedInventory) {
                for (int side : slot.getSides()) {
                    if (((ISidedInventory) inventory).canExtractItem(slot.getSlot(), item, side)
                            || ((ISidedInventory) inventory).canInsertItem(slot.getSlot(), item, side)) {
                        return true;
                    }
                }

                return false;
            }
            return true;
        }
    }

    private void getItems(ComponentMenu componentMenu, List<SlotInventoryHolder> inventories) {
        ComponentMenuStuff menuItem = (ComponentMenuStuff) componentMenu;
        for (SlotInventoryHolder inventory : inventories) {
            if (inventory.getTile() instanceof IHiddenInventory) {
                IHiddenInventory node = (IHiddenInventory) inventory.getTile();
                node.addItemsToBuffer(menuItem, inventory, itemBuffer, this);
            } else {
                Iterator<SlotSideTarget> itr;
                SlotSideTarget slot;
                Setting setting;
                if (inventory.getInventory() instanceof TileEntityCreative) {
                    if (menuItem.useWhiteList()) {
                        itr = inventory.getValidSlots().values().iterator();

                        while (itr.hasNext()) {
                            slot = itr.next();

                            for (Setting setting1 : menuItem.getSettings()) {
                                setting = setting1;
                                ItemStack item = ((ItemSetting) setting).getItem();
                                if (item != null) {
                                    item = item.copy();
                                    item.stackSize = setting.isLimitedByAmount() ? setting.getAmount()
                                            : setting.getDefaultAmount();
                                    this.addItemToBuffer(menuItem, inventory, setting, item, slot);
                                }
                            }
                        }
                    }
                } else {
                    itr = inventory.getValidSlots().values().iterator();

                    while (itr.hasNext()) {
                        slot = itr.next();
                        ItemStack itemStack = inventory.getInventory().getStackInSlot(slot.getSlot());
                        if (this.isSlotValid(inventory.getInventory(), itemStack, slot, true)) {
                            setting = this.isItemValid(((ComponentMenuStuff) componentMenu).getSettings(), itemStack);
                            this.addItemToBuffer(menuItem, inventory, setting, itemStack, slot);
                        }
                    }
                }
            }
        }
    }

    private void addItemToBuffer(ComponentMenuStuff menuItem, SlotInventoryHolder inventory, Setting setting,
            ItemStack itemStack, SlotSideTarget slot) {
        if (menuItem.useWhiteList() == (setting != null) || setting != null && setting.isLimitedByAmount()) {
            FlowComponent owner = menuItem.getParent();
            SlotStackInventoryHolder target = new SlotStackInventoryHolder(
                    itemStack,
                    inventory.getInventory(),
                    slot.getSlot());
            boolean added = false;

            for (ItemBufferElement itemBufferElement : this.itemBuffer) {
                if (itemBufferElement.addTarget(owner, setting, inventory, target)) {
                    added = true;
                    break;
                }
            }

            if (!added) {
                this.itemBuffer.add(new ItemBufferElement(owner, setting, inventory, menuItem.useWhiteList(), target));
            }
        }
    }

    private void getValidTanks(ComponentMenu componentMenu, List<SlotInventoryHolder> tanks) {
        ComponentMenuTargetTank menuTarget = (ComponentMenuTargetTank) componentMenu;

        for (SlotInventoryHolder slotHolder : tanks) {
            Map<Integer, SlotSideTarget> validTanks = slotHolder.getValidSlots();
            if (slotHolder.getTile() instanceof IHiddenTank) {
                SlotSideTarget var13 = validTanks.get(0);
                if (var13 == null) {
                    validTanks.put(0, new SlotSideTarget(0, 0));
                } else {
                    var13.addSide(0);
                }
            } else {
                IFluidHandler tank = slotHolder.getTank();
                if (tank == null) continue;
                for (int side = 0; side < ComponentMenuTarget.directions.length; ++side) {
                    if (menuTarget.isActive(side)) {
                        if (menuTarget.useAdvancedSetting(side)) {
                            boolean target = true;

                            FluidTankInfo[] infos = tank.getTankInfo(ComponentMenuTarget.directions[side]);
                            if (infos == null) continue;
                            for (FluidTankInfo fluidTankInfo : infos) {
                                if (fluidTankInfo.fluid != null && fluidTankInfo.fluid.amount > 0) {
                                    target = false;
                                    break;
                                }
                            }

                            if (target != menuTarget.requireEmpty(side)) {
                                continue;
                            }
                        }

                        SlotSideTarget var13 = validTanks.get(0);
                        if (var13 == null) {
                            validTanks.put(0, new SlotSideTarget(0, side));
                        } else {
                            var13.addSide(side);
                        }
                    }
                }
            }
        }
    }

    private void getLiquids(ComponentMenu componentMenu, List<SlotInventoryHolder> tanks) {
        // Neighbouring tanks mostly hold the same fluid, so remember the last lookup
        Fluid lastFluid = null;
        Setting lastSetting = null;

        for (SlotInventoryHolder tank : tanks) {
            ComponentMenuStuff menuItem = (ComponentMenuStuff) componentMenu;
            if (tank.getTile() instanceof IHiddenTank) {
                IHiddenTank node = (IHiddenTank) tank.getTile();
                node.addFluidsToBuffer(menuItem, tank, liquidBuffer, this);
            } else if (tank.getTank() instanceof TileEntityCreative) {
                Iterator<SlotSideTarget> itr;
                if (menuItem.useWhiteList()) {
                    itr = tank.getValidSlots().values().iterator();

                    while (itr.hasNext()) {
                        itr.next();

                        for (Setting setting : menuItem.getSettings()) {
                            Fluid fluid = ((LiquidSetting) setting).getFluid();
                            if (fluid != null) {
                                FluidStack stack = new FluidStack(
                                        fluid,
                                        setting.isLimitedByAmount() ? setting.getAmount() : setting.getDefaultAmount());
                                this.addLiquidToBuffer(menuItem, tank, setting, stack, 0);
                            }
                        }
                    }
                }
            } else {
                for (SlotSideTarget slot : tank.getValidSlots().values()) {
                    ArrayList<FluidTankInfo> tankInfos = new ArrayList<FluidTankInfo>();

                    for (Integer side : slot.getSides()) {
                        FluidTankInfo[] currentTankInfos = tank.getTank()
                                .getTankInfo(ForgeDirection.VALID_DIRECTIONS[side]);
                        if (currentTankInfos != null) {
                            FluidTankInfo[] arr$ = currentTankInfos;
                            int len$ = currentTankInfos.length;

                            int i$3;
                            FluidTankInfo fluidTankInfo;
                            for (i$3 = 0; i$3 < len$; ++i$3) {
                                fluidTankInfo = arr$[i$3];
                                if (fluidTankInfo != null) {
                                    boolean alreadyUsed = false;

                                    for (FluidTankInfo setting : tankInfos) {
                                        if (isSameTank(setting, fluidTankInfo)) {
                                            alreadyUsed = true;
                                        }
                                    }

                                    if (!alreadyUsed) {
                                        FluidStack var23 = fluidTankInfo.fluid;
                                        if (var23 != null) {
                                            var23 = var23.copy();
                                            if (var23.getFluid() != lastFluid) {
                                                lastFluid = var23.getFluid();
                                                lastSetting = this.isLiquidValid(componentMenu, var23);
                                            }
                                            this.addLiquidToBuffer(menuItem, tank, lastSetting, var23, side);
                                        }
                                    }
                                }
                            }

                            for (i$3 = 0; i$3 < len$; ++i$3) {
                                fluidTankInfo = arr$[i$3];
                                if (fluidTankInfo != null) {
                                    tankInfos.add(fluidTankInfo);
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** Whether two sides show the same tank, so that it is only counted once. */
    private static boolean isSameTank(FluidTankInfo first, FluidTankInfo second) {
        if (first.capacity != second.capacity) return false;
        return first.fluid == null ? second.fluid == null : first.fluid.isFluidStackIdentical(second.fluid);
    }

    private void addLiquidToBuffer(ComponentMenuStuff menuItem, SlotInventoryHolder tank, Setting setting,
            FluidStack fluidStack, int side) {
        if (menuItem.useWhiteList() == (setting != null) || setting != null && setting.isLimitedByAmount()) {
            FlowComponent owner = menuItem.getParent();
            StackTankHolder target = new StackTankHolder(
                    fluidStack,
                    tank.getTank(),
                    ForgeDirection.VALID_DIRECTIONS[side]);
            boolean added = false;

            for (LiquidBufferElement liquidBufferElement : this.liquidBuffer) {
                if (liquidBufferElement.addTarget(owner, setting, tank, target)) {
                    added = true;
                    break;
                }
            }

            if (!added) {
                LiquidBufferElement itemBufferElement1 = new LiquidBufferElement(
                        owner,
                        setting,
                        tank,
                        menuItem.useWhiteList(),
                        target);
                this.liquidBuffer.add(itemBufferElement1);
            }
        }
    }

    public Setting isItemValid(List<Setting> settings, ItemStack itemStack) {
        Iterator<Setting> itr = settings.iterator();
        Setting setting;
        do {
            if (!itr.hasNext()) {
                return null;
            }

            setting = itr.next();
        } while (!((ItemSetting) setting).isEqualForCommandExecutor(itemStack));

        return setting;
    }

    public Setting isLiquidValid(ComponentMenu componentMenu, FluidStack fluidStack) {
        ComponentMenuStuff menuItem = (ComponentMenuStuff) componentMenu;
        if (fluidStack != null) {
            int fluidId = fluidStack.getFluidID();

            for (Setting setting : menuItem.getSettings()) {
                if (setting.isValid() && ((LiquidSetting) setting).getLiquidId() == fluidId) {
                    return setting;
                }
            }
        }
        return null;
    }

    private void insertItems(ComponentMenu componentMenu, List<SlotInventoryHolder> inventories) {
        ComponentMenuStuff menuItem = (ComponentMenuStuff) componentMenu;
        ArrayList<AdvancedOutputItemCounter> outputCounters = new ArrayList<AdvancedOutputItemCounter>();

        for (SlotInventoryHolder inventoryHolder : inventories) {
            if (!inventoryHolder.isShared()) {
                outputCounters.clear();
            }

            for (CraftingBufferFluidElement craftingBufferElement : craftingBufferHigh) {
                this.insertItemsFromInputBufferElement(
                        menuItem,
                        inventories,
                        outputCounters,
                        inventoryHolder,
                        craftingBufferElement);
            }

            for (ItemBufferElement itemBufferElement : itemBuffer) {
                this.insertItemsFromInputBufferElement(
                        menuItem,
                        inventories,
                        outputCounters,
                        inventoryHolder,
                        itemBufferElement);
            }

            for (CraftingBufferFluidElement craftingBufferElement : craftingBufferLow) {
                this.insertItemsFromInputBufferElement(
                        menuItem,
                        inventories,
                        outputCounters,
                        inventoryHolder,
                        craftingBufferElement);
            }
        }
    }

    private void insertItemsFromInputBufferElement(ComponentMenuStuff menuItem, List<SlotInventoryHolder> inventories,
            List<AdvancedOutputItemCounter> outputCounters, SlotInventoryHolder inventoryHolder,
            IItemBufferElement itemBufferElement) {
        itemBufferElement.prepareSubElements();

        IInventory inventory = inventoryHolder.getInventory();
        IItemBufferSubElement subElement;
        while ((subElement = itemBufferElement.getSubElement()) != null) {
            ItemStack itemStack = subElement.getItemStack();
            Setting setting = this.isItemValid(menuItem.getSettings(), itemStack);
            if (menuItem.useWhiteList() != (setting == null) || setting != null && setting.isLimitedByAmount()) {
                AdvancedOutputItemCounter outputItemCounter = null;

                for (AdvancedOutputItemCounter slot : outputCounters) {
                    if (slot.areSettingsSame(setting)) {
                        outputItemCounter = slot;
                        break;
                    }
                }

                if (outputItemCounter == null) {
                    outputItemCounter = new AdvancedOutputItemCounter(
                            this.itemBuffer,
                            inventories,
                            inventoryHolder,
                            setting,
                            menuItem.useWhiteList());
                    outputCounters.add(outputItemCounter);
                }

                if (inventoryHolder.getTile() instanceof IHiddenInventory) {
                    IHiddenInventory hidden = (IHiddenInventory) inventoryHolder.getTile();
                    for (int i = 0; i < MAX_BATCHES; i++) {
                        if (!insertBatch(hidden, itemBufferElement, subElement, outputItemCounter)) break;
                    }
                } else {

                    for (SlotSideTarget slot : inventoryHolder.getValidSlots().values()) {
                        if (this.isSlotValid(inventory, itemStack, slot, false)) {
                            ItemStack itemInSlot = inventory.getStackInSlot(slot.getSlot());
                            boolean newItem = itemInSlot == null;
                            if (newItem || itemInSlot.isItemEqual(itemStack)
                                    && ItemStack.areItemStackTagsEqual(itemStack, itemInSlot)
                                    && itemStack.isStackable()) {
                                int itemCountInSlot = newItem ? 0 : itemInSlot.stackSize;
                                int moveCount = Math.min(
                                        subElement.getSizeLeft(),
                                        Math.min(inventory.getInventoryStackLimit(), itemStack.getMaxStackSize())
                                                - itemCountInSlot);
                                moveCount = outputItemCounter.retrieveItemCount(moveCount);
                                moveCount = itemBufferElement.retrieveItemCount(moveCount);
                                moveCount = reserve(subElement, moveCount);
                                if (moveCount > 0) {
                                    // The items can have come out of this very slot, it may be empty now
                                    itemInSlot = inventory.getStackInSlot(slot.getSlot());
                                    newItem = itemInSlot == null;
                                    if (newItem) {
                                        itemInSlot = itemStack.copy();
                                        itemInSlot.stackSize = 0;
                                    }

                                    itemBufferElement.decreaseStackSize(moveCount);
                                    outputItemCounter.modifyStackSize(moveCount, moveCount);
                                    itemInSlot.stackSize += moveCount;
                                    subElement.reduceAmount(moveCount);
                                    if (newItem) {
                                        inventory.setInventorySlotContents(slot.getSlot(), itemInSlot);
                                    }

                                    boolean done = false;
                                    if (subElement.getSizeLeft() == 0) {
                                        subElement.remove();
                                        itemBufferElement.removeSubElement();
                                        done = true;
                                    }

                                    inventory.markDirty();
                                    subElement.onUpdate();
                                    if (done) {
                                        break;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        itemBufferElement.releaseSubElements();
    }

    /**
     * Two networks can both promise too much, then some items fit nowhere and have to be dropped. Going in batches
     * keeps that to a few stacks.
     *
     * @return whether there can be more to move
     */
    private boolean insertBatch(IHiddenInventory network, IItemBufferElement element, IItemBufferSubElement subElement,
            AdvancedOutputItemCounter outputCounter) {
        ItemStack itemStack = subElement.getItemStack();
        int batch = subElement instanceof IReservable ? BATCH_STACKS * itemStack.getMaxStackSize() : Integer.MAX_VALUE;
        int moveCount = Math.min(network.getInsertable(itemStack), Math.min(itemStack.stackSize, batch));
        if (moveCount <= 0) return false;
        moveCount = Math.min(subElement.getSizeLeft(), moveCount);
        moveCount = outputCounter.retrieveItemCount(moveCount);
        moveCount = element.retrieveItemCount(moveCount);
        moveCount = reserve(subElement, moveCount);
        if (moveCount <= 0) return false;

        ItemStack toInsert = itemStack.copy();
        toInsert.stackSize = moveCount;
        ItemStack rest = network.insertItemStack(toInsert);
        int taken = moveCount;
        if (rest != null) {
            moveCount -= rest.stackSize;
            taken = moveCount + release(subElement, rest);
            if (taken <= 0) return false;
        }

        element.decreaseStackSize(taken);
        outputCounter.modifyStackSize(moveCount, taken);
        subElement.reduceAmount(taken);
        boolean done = subElement.getSizeLeft() == 0;
        if (done) {
            subElement.remove();
            element.removeSubElement();
        }
        subElement.onUpdate();
        return !done && moveCount == batch;
    }

    /** @return how many items were not taken back and had to be dropped */
    private int release(IItemBufferSubElement subElement, ItemStack rest) {
        if (!(subElement instanceof IReservable)) return 0;
        ItemStack refused = rest.copy();
        refused.stackSize = ((IReservable) subElement).release(rest.stackSize);
        int dropped = refused.stackSize;
        CraftingBufferFluidElement.dropItems(this.manager, refused);
        return dropped;
    }

    private static int reserve(IItemBufferSubElement subElement, int amount) {
        if (amount <= 0) return amount;
        if (subElement instanceof IReservable) return ((IReservable) subElement).reserve(amount);
        if (!(subElement instanceof SlotStackInventoryHolder)) return amount;
        if (isTaken((SlotStackInventoryHolder) subElement)) return 0;
        // Drawers only update the stack once somebody looks at the slot, so there can be less in it now
        return Math.min(amount, subElement.getSizeLeft());
    }

    /**
     * A network can use the same inventory as storage and take a stack that is in the buffer too. The buffer still
     * holds that stack then, but the slot doesn't.
     */
    static boolean isTaken(SlotStackInventoryHolder holder) {
        IInventory inventory = holder.getInventory();
        // It never has anything in its slot, the items come from the settings of the command
        if (inventory instanceof TileEntityCreative) return false;
        ItemStack inSlot = inventory.getStackInSlot(holder.getSlot());
        // Some inventories return a new copy every time, that says nothing
        return inSlot != holder.getItemStack()
                && (inSlot == null || inSlot == inventory.getStackInSlot(holder.getSlot()));
    }

    /** @return how much was moved */
    private int moveLiquid(StackTankHolder source, IFluidHandler target, ForgeDirection side, int amount) {
        FluidStack resource = source.getFluidStack().copy();
        resource.amount = amount;
        if (target instanceof INetworkTank && !(source.getTank() instanceof INetworkTank)) {
            // The network can take less than it promised and not every tank takes fluid back, so fill first
            resource = source.getTank().drain(source.getSide(), resource, false);
            if (resource == null || resource.amount <= 0) return 0;
            resource.amount = target.fill(side, resource.copy(), true);
            if (resource.amount > 0) source.getTank().drain(source.getSide(), resource, true);
            return resource.amount;
        }
        if (target instanceof INetworkTank
                && source.getTank().fill(source.getSide(), resource.copy(), false) < amount) {
            return moveLiquidOneWay(source, target, side, amount);
        }
        return drainInto(source, target, side, amount);
    }

    /**
     * For a source that takes nothing back. A network promises the room of a tank once for every storage bus on it, so
     * this only moves what fits even if there are {@link #MAX_BUSES} of them, and then asks again.
     *
     * @return how much was moved
     */
    private int moveLiquidOneWay(StackTankHolder source, IFluidHandler target, ForgeDirection side, int amount) {
        int moved = 0;
        for (int i = 0; i < MAX_BATCHES && moved < amount; i++) {
            FluidStack resource = source.getFluidStack().copy();
            resource.amount = (int) Math.min((long) (amount - moved) * MAX_BUSES, Integer.MAX_VALUE);
            int promised = target.fill(side, resource, false);
            if (promised <= 0) break;
            int batch = Math.min(amount - moved, Math.max(promised / MAX_BUSES, 1));
            int filled = drainInto(source, target, side, batch);
            moved += filled;
            if (filled < batch) break;
        }
        return moved;
    }

    /**
     * Fluid that fits nowhere is dropped and taken off the source.
     *
     * @return how much was moved
     */
    private int drainInto(StackTankHolder source, IFluidHandler target, ForgeDirection side, int amount) {
        FluidStack resource = source.getFluidStack().copy();
        resource.amount = amount;
        resource = source.getTank().drain(source.getSide(), resource, true);
        if (resource == null || resource.amount <= 0) return 0;
        int drained = resource.amount;
        int filled = target.fill(side, resource, true);
        if (filled >= drained || !(target instanceof INetworkTank)) return drained;
        FluidStack rest = source.getFluidStack().copy();
        rest.amount = drained - filled;
        rest.amount -= source.getTank().fill(source.getSide(), rest.copy(), true);
        if (rest.amount > 0) {
            source.reduceAmount(rest.amount);
            ItemStack packet = CraftingBufferFluidElement.toPacket(rest);
            if (packet != null) CraftingBufferFluidElement.dropItems(this.manager, packet);
        }
        return filled;
    }

    private void insertLiquids(ComponentMenu componentMenu, List<SlotInventoryHolder> tanks) {
        ComponentMenuStuff menuItem = (ComponentMenuStuff) componentMenu;
        ArrayList<AdvancedOutputLiquidCounter> outputCounters = new ArrayList<AdvancedOutputLiquidCounter>();
        // The buffer mostly holds runs of the same fluid, so remember the last lookup
        Fluid lastFluid = null;
        Setting setting = null;

        for (SlotInventoryHolder tankHolder : tanks) {
            if (!tankHolder.isShared()) {
                outputCounters.clear();
            }

            IFluidHandler tank = tankHolder.getTank();

            for (LiquidBufferElement liquidBufferElement : this.liquidBuffer) {
                Iterator<StackTankHolder> liquidIterator = liquidBufferElement.getHolders().iterator();

                while (liquidIterator.hasNext()) {
                    StackTankHolder holder = liquidIterator.next();
                    FluidStack fluidStack = holder.getFluidStack();
                    if (fluidStack.getFluid() != lastFluid) {
                        lastFluid = fluidStack.getFluid();
                        setting = this.isLiquidValid(componentMenu, fluidStack);
                    }
                    if (menuItem.useWhiteList() != (setting == null)
                            || setting != null && setting.isLimitedByAmount()) {
                        AdvancedOutputLiquidCounter outputLiquidCounter = null;

                        for (AdvancedOutputLiquidCounter slot : outputCounters) {
                            if (slot.areSettingsSame(setting)) {
                                outputLiquidCounter = slot;
                                break;
                            }
                        }

                        if (outputLiquidCounter == null) {
                            outputLiquidCounter = new AdvancedOutputLiquidCounter(
                                    this.liquidBuffer,
                                    tanks,
                                    tankHolder,
                                    setting,
                                    menuItem.useWhiteList());
                            outputCounters.add(outputLiquidCounter);
                        }

                        for (SlotSideTarget slot : tankHolder.getValidSlots().values()) {

                            for (int side : slot.getSides()) {
                                // Amount limit reached, no need to try filling
                                if (liquidBufferElement.retrieveItemCount(1) <= 0
                                        || outputLiquidCounter.retrieveItemCount(1) <= 0) {
                                    break;
                                }
                                FluidStack temp = fluidStack.copy();
                                temp.amount = holder.getSizeLeft();
                                int amount = tank.fill(ForgeDirection.VALID_DIRECTIONS[side], temp, false);
                                amount = liquidBufferElement.retrieveItemCount(amount);
                                amount = outputLiquidCounter.retrieveItemCount(amount);
                                if (amount > 0) {
                                    int sizeLeft = holder.getSizeLeft();
                                    amount = moveLiquid(holder, tank, ForgeDirection.VALID_DIRECTIONS[side], amount);
                                    int taken = amount + sizeLeft - holder.getSizeLeft();
                                    if (taken > 0) {
                                        liquidBufferElement.decreaseStackSize(taken);
                                        outputLiquidCounter.modifyStackSize(amount, taken);
                                        holder.reduceAmount(amount);
                                        if (holder.getSizeLeft() == 0) {
                                            liquidIterator.remove();
                                            break;
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private boolean searchForStuff(ComponentMenu componentMenu, List<SlotInventoryHolder> inventories,
            boolean useLiquids) {
        int i;
        if (!inventories.get(0).isShared()) {
            boolean var7 = inventories.get(0).getSharedOption() == 1;

            for (i = 0; i < inventories.size(); ++i) {
                HashMap<Integer, ConditionSettingChecker> conditionSettingCheckerMap = new HashMap<Integer, ConditionSettingChecker>();
                this.calculateConditionData(componentMenu, inventories.get(i), conditionSettingCheckerMap, useLiquids);
                if (this.checkConditionResult(componentMenu, conditionSettingCheckerMap)) {
                    if (!var7) {
                        return true;
                    }
                } else if (var7) {
                    return false;
                }
            }

            return var7;
        } else {
            HashMap<Integer, ConditionSettingChecker> useAnd = new HashMap<Integer, ConditionSettingChecker>();

            for (i = 0; i < inventories.size(); ++i) {
                this.calculateConditionData(componentMenu, inventories.get(i), useAnd, useLiquids);
            }

            return this.checkConditionResult(componentMenu, useAnd);
        }
    }

    private void calculateConditionData(ComponentMenu componentMenu, SlotInventoryHolder inventoryHolder,
            Map<Integer, ConditionSettingChecker> conditionSettingCheckerMap, boolean useLiquid) {
        if (useLiquid) {
            this.calculateConditionDataLiquid(componentMenu, inventoryHolder, conditionSettingCheckerMap);
        } else {
            this.calculateConditionDataItem(componentMenu, inventoryHolder, conditionSettingCheckerMap);
        }
    }

    private void calculateConditionDataItem(ComponentMenu componentMenu, SlotInventoryHolder inventoryHolder,
            Map<Integer, ConditionSettingChecker> conditionSettingCheckerMap) {
        if (inventoryHolder.getTile() instanceof IHiddenInventory) {
            ((IHiddenInventory) inventoryHolder.getTile())
                    .isItemValid(((ComponentMenuStuff) componentMenu).getSettings(), conditionSettingCheckerMap);
        } else {
            for (SlotSideTarget slot : inventoryHolder.getValidSlots().values()) {
                ItemStack itemStack = inventoryHolder.getInventory().getStackInSlot(slot.getSlot());
                if (this.isSlotValid(inventoryHolder.getInventory(), itemStack, slot)) {
                    if (inventoryHolder.getInventory() instanceof IDeepStorageUnit)
                        itemStack = ((IDeepStorageUnit) inventoryHolder.getInventory()).getStoredItemType();
                    Setting setting = this.isItemValid(((ComponentMenuStuff) componentMenu).getSettings(), itemStack);
                    if (setting != null) {
                        ConditionSettingChecker conditionSettingChecker = conditionSettingCheckerMap
                                .get(setting.getId());
                        if (conditionSettingChecker == null) {
                            conditionSettingCheckerMap.put(
                                    setting.getId(),
                                    conditionSettingChecker = new AdvancedConditionSettingChecker(setting));
                        }

                        conditionSettingChecker.addCount(itemStack.stackSize);
                    }
                }
            }
        }
    }

    private void calculateConditionDataLiquid(ComponentMenu componentMenu, SlotInventoryHolder tank,
            Map<Integer, ConditionSettingChecker> conditionSettingCheckerMap) {

        for (SlotSideTarget slot : tank.getValidSlots().values()) {
            ArrayList<FluidTankInfo> tankInfos = new ArrayList<FluidTankInfo>();

            for (int side : slot.getSides()) {
                FluidTankInfo[] currentTankInfos = tank.getTile() instanceof IHiddenTank
                        ? ((IHiddenTank) tank.getTile()).getTank().getTankInfo(null)
                        : tank.getTank().getTankInfo(ForgeDirection.VALID_DIRECTIONS[side]);
                if (currentTankInfos != null) {
                    for (FluidTankInfo fluidTankInfo : currentTankInfos) {
                        if (fluidTankInfo != null) {
                            boolean alreadyUsed = false;

                            for (FluidTankInfo setting : tankInfos) {
                                if (isSameTank(setting, fluidTankInfo)) {
                                    alreadyUsed = true;
                                }
                            }

                            if (!alreadyUsed) {
                                FluidStack var18 = fluidTankInfo.fluid;
                                Setting setting = this.isLiquidValid(componentMenu, var18);
                                if (setting != null) {
                                    ConditionSettingChecker conditionSettingChecker = conditionSettingCheckerMap
                                            .get(setting.getId());
                                    if (conditionSettingChecker == null) {
                                        conditionSettingCheckerMap.put(
                                                setting.getId(),
                                                conditionSettingChecker = new AdvancedConditionSettingChecker(setting));
                                    }

                                    conditionSettingChecker.addCount(var18.amount);
                                }
                            }
                        }
                    }

                    for (FluidTankInfo fluidTankInfo : currentTankInfos) {
                        if (fluidTankInfo != null) {
                            tankInfos.add(fluidTankInfo);
                        }
                    }
                }
            }
        }
    }

    private boolean checkConditionResult(ComponentMenu componentMenu,
            Map<Integer, ConditionSettingChecker> conditionSettingCheckerMap) {
        ComponentMenuStuff menuItem = (ComponentMenuStuff) componentMenu;
        IConditionStuffMenu menuCondition = (IConditionStuffMenu) componentMenu;

        for (Setting setting : menuItem.getSettings()) {
            if (setting.isValid()) {
                ConditionSettingChecker conditionSettingChecker = conditionSettingCheckerMap.get(setting.getId());
                if (conditionSettingChecker != null && conditionSettingChecker.isTrue()) {
                    if (!menuCondition.requiresAll()) {
                        return true;
                    }
                } else if (menuCondition.requiresAll()) {
                    return false;
                }
            }
        }
        return menuCondition.requiresAll();
    }

    private boolean splitFlow(ComponentMenu componentMenu) {
        ComponentMenuSplit split = (ComponentMenuSplit) componentMenu;
        if (!split.useSplit()) {
            return false;
        } else {
            int amount = componentMenu.getParent().getConnectionSet().getOutputCount();
            if (!split.useEmpty()) {
                ConnectionOption[] usedId = componentMenu.getParent().getConnectionSet().getConnections();

                for (int connections = 0; connections < usedId.length; ++connections) {
                    ConnectionOption i = usedId[connections];
                    if (!i.isInput() && componentMenu.getParent().getConnection(connections) == null) {
                        --amount;
                    }
                }
            }

            int var14 = 0;
            ConnectionOption[] var15 = componentMenu.getParent().getConnectionSet().getConnections();

            for (int var16 = 0; var16 < var15.length; ++var16) {
                ConnectionOption connectionOption = var15[var16];
                Connection connection = componentMenu.getParent().getConnection(var16);
                if (!connectionOption.isInput() && connection != null) {
                    ArrayList<ItemBufferElement> itemBufferSplit = new ArrayList<ItemBufferElement>();
                    ArrayList<LiquidBufferElement> liquidBufferSplit = new ArrayList<LiquidBufferElement>();
                    Iterator usedCommandCopy = this.itemBuffer.iterator();

                    while (usedCommandCopy.hasNext()) {
                        ItemBufferElement newExecutor = (ItemBufferElement) usedCommandCopy.next();
                        itemBufferSplit.add(newExecutor.getSplitElement(amount, var14, split.useFair()));
                    }

                    usedCommandCopy = this.liquidBuffer.iterator();

                    while (usedCommandCopy.hasNext()) {
                        LiquidBufferElement var18 = (LiquidBufferElement) usedCommandCopy.next();
                        liquidBufferSplit.add(var18.getSplitElement(amount, var14, split.useFair()));
                    }

                    ArrayList<Integer> var17 = new ArrayList<Integer>();

                    for (int usedCommand : this.usedCommands) {
                        var17.add(usedCommand);
                    }

                    CommandExecutorRF var20 = new CommandExecutorRF(
                            this.manager,
                            itemBufferSplit,
                            new ArrayList<CraftingBufferFluidElement>(this.craftingBufferHigh),
                            new ArrayList<CraftingBufferFluidElement>(this.craftingBufferLow),
                            liquidBufferSplit,
                            rfBuffer,
                            var17);
                    var20.executeCommand(
                            this.manager.getFlowItems().get(connection.getComponentId()),
                            connection.getConnectionId());
                    ++var14;
                }
            }
            return true;
        }
    }

    private boolean evaluateRedstoneCondition(List<SlotInventoryHolder> nodes, FlowComponent component) {
        return TileEntityManager.redstoneCondition.isTriggerPowered(nodes, component, true);
    }

    private void updateVariable(List<SlotInventoryHolder> tiles, ComponentMenuVariable menuVariable,
            ComponentMenuListOrder menuOrder) {
        VariableMode mode = menuVariable.getVariableMode();
        Variable variable = this.manager.getVariables()[menuVariable.getSelectedVariable()];
        if (variable.isValid()) {
            boolean remove = mode == VariableMode.REMOVE;
            if (!remove && mode != VariableMode.ADD) {
                variable.clearContainers();
            }

            List<Integer> idList = new ArrayList<Integer>();

            for (SlotInventoryHolder validTypes : tiles) {
                idList.add(validTypes.getId());
            }

            if (!menuVariable.isDeclaration()) {
                idList = this.applyOrder(idList, menuOrder);
            }

            List<ConnectionBlock> inventories1 = this.manager.getConnectedInventories();
            EnumSet<ConnectionBlockType> validTypes1 = ((ComponentMenuContainerTypes) variable.getDeclaration()
                    .getMenus().get(1)).getValidTypes();

            for (int id : idList) {
                if (remove) {
                    variable.remove(id);
                } else if (id >= 0 && id < inventories1.size() && (inventories1.get(id)).isOfAnyType(validTypes1)) {
                    variable.add(id);
                }
            }
        }
    }

    private void updateForLoop(FlowComponent command, ComponentMenuVariableLoop variableMenu,
            ComponentMenuContainerTypes typesMenu, ComponentMenuListOrder orderMenu) {
        Variable list = variableMenu.getListVariable();
        Variable element = variableMenu.getElementVariable();
        if (list.isValid() && element.isValid()) {
            List<Integer> selection = this.applyOrder(list.getContainers(), orderMenu);
            EnumSet<ConnectionBlockType> validTypes = typesMenu.getValidTypes();
            validTypes
                    .addAll(((ComponentMenuContainerTypes) element.getDeclaration().getMenus().get(1)).getValidTypes());
            List<ConnectionBlock> inventories = this.manager.getConnectedInventories();

            for (int selected : selection) {
                if (selected >= 0 && selected < inventories.size()) {
                    ConnectionBlock inventory = inventories.get(selected);
                    if (inventory.isOfAnyType(validTypes)) {
                        element.clearContainers();
                        element.add(selected);
                        this.executeChildCommands(command, EnumSet.of(ConnectionOption.FOR_EACH));
                    }
                }
            }
        }
    }

    private List<Integer> applyOrder(List<Integer> original, ComponentMenuListOrder orderMenu) {
        ArrayList<Integer> ret = new ArrayList<Integer>(original);
        if (orderMenu.getOrder() == LoopOrder.RANDOM) {
            Collections.shuffle(ret);
        } else if (orderMenu.getOrder() == LoopOrder.NORMAL) {
            if (!orderMenu.isReversed()) {
                Collections.reverse(ret);
            }
        } else {
            Collections.sort(ret, orderMenu.getComparator());
        }

        if (!orderMenu.useAll()) {
            int len = orderMenu.getAmount();

            while (ret.size() > len) {
                ret.remove(ret.size() - 1);
            }
        }

        return ret;
    }
}

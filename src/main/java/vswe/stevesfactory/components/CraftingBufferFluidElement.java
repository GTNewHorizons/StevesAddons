package vswe.stevesfactory.components;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.glodblock.github.common.item.ItemFluidPacket;

import cpw.mods.fml.common.Loader;
import stevesaddons.api.IHiddenInventory;
import stevesaddons.api.IReservable;
import vswe.stevesfactory.blocks.ConnectionBlockType;
import vswe.stevesfactory.blocks.TileEntityManager;

public class CraftingBufferFluidElement implements IItemBufferElement, IItemBufferSubElement {

    private static final ItemStack DUMMY_ITEM = new ItemStack(Item.getItemById(1), 0, 0);
    private CommandExecutor executor;
    private ComponentMenuCrafting craftingMenu;
    private ComponentMenuContainerScrap scrapMenu;
    private IRecipe recipe;
    private ItemStack result;
    private boolean isCrafting;
    private boolean justRemoved;
    private int overflowBuffer;
    private List<ItemStack> containerItems;
    private List<ItemIngredient> itemsToTake = new ArrayList<ItemIngredient>();
    private static final double SPEED_MULTIPLIER = 0.05000000074505806D;
    private static final Random rand = new Random();
    private List<IInventory> inventories = new ArrayList<IInventory>();

    public CraftingBufferFluidElement(CommandExecutor executor, ComponentMenuCrafting craftingMenu,
            ComponentMenuContainerScrap scrapMenu) {
        this.executor = executor;
        this.craftingMenu = craftingMenu;
        this.scrapMenu = scrapMenu;
        this.recipe = craftingMenu.getDummy().getRecipe();
        this.result = this.recipe == null ? null : this.recipe.getCraftingResult(craftingMenu.getDummy());
        this.containerItems = new ArrayList<ItemStack>();
    }

    @Override
    public void prepareSubElements() {
        this.isCrafting = true;
        this.justRemoved = false;
    }

    @Override
    public IItemBufferSubElement getSubElement() {
        if (this.isCrafting && this.result != null) {
            this.isCrafting = false;
            return this;
        } else {
            return null;
        }
    }

    @Override
    public void removeSubElement() {}

    @Override
    public void releaseSubElements() {
        if (this.result != null) {
            // Only left here if the craft was made but its result could not be inserted
            this.takeItems();
            if (this.overflowBuffer > 0) {
                ItemStack stack = this.result.copy();
                stack.stackSize = this.overflowBuffer;
                this.disposeOfExtraItem(stack);
                this.overflowBuffer = 0;
            }

            for (ItemStack containerItem : this.containerItems) {
                this.disposeOfExtraItem(containerItem);
            }

            this.containerItems.clear();
        }
    }

    private void disposeOfExtraItem(ItemStack itemStack) {
        TileEntityManager manager = this.craftingMenu.getParent().getManager();
        List<SlotInventoryHolder> inventories = CommandExecutor
                .getContainers(manager, this.scrapMenu, ConnectionBlockType.INVENTORY);
        // null when no overflow inventory is selected, everything is dropped at the manager then
        if (inventories == null) inventories = Collections.emptyList();

        for (SlotInventoryHolder inventoryHolder : inventories) {
            if (inventoryHolder.getTile() instanceof IHiddenInventory) {
                IHiddenInventory hidden = (IHiddenInventory) inventoryHolder.getTile();
                int moveCount = Math.min(hidden.getInsertable(itemStack), itemStack.stackSize);
                if (moveCount > 0) {
                    ItemStack toInsert = itemStack.copy();
                    toInsert.stackSize = moveCount;
                    ItemStack rest = hidden.insertItemStack(toInsert);
                    itemStack.stackSize -= rest == null ? moveCount : moveCount - rest.stackSize;
                    if (itemStack.stackSize == 0) {
                        return;
                    }
                }
            } else {
                IInventory inventory = inventoryHolder.getInventory();

                for (int i = 0; i < inventory.getSizeInventory(); ++i) {
                    if (inventory.isItemValidForSlot(i, itemStack)) {
                        ItemStack stack = inventory.getStackInSlot(i);
                        if (stack == null
                                || stack.isItemEqual(itemStack) && ItemStack.areItemStackTagsEqual(itemStack, stack)
                                        && itemStack.isStackable()) {
                            int itemCountInSlot = stack == null ? 0 : stack.stackSize;
                            int stackSize = Math.min(
                                    itemStack.stackSize,
                                    Math.min(inventory.getInventoryStackLimit(), itemStack.getMaxStackSize())
                                            - itemCountInSlot);
                            if (stackSize > 0) {
                                if (stack == null) {
                                    stack = itemStack.copy();
                                    stack.stackSize = 0;
                                    inventory.setInventorySlotContents(i, stack);
                                }

                                stack.stackSize += stackSize;
                                itemStack.stackSize -= stackSize;
                                inventory.markDirty();
                                if (itemStack.stackSize == 0) {
                                    return;
                                }
                            }
                        }
                    }
                }
            }
        }

        dropItems(manager, itemStack);
    }

    static void dropItems(TileEntityManager manager, ItemStack itemStack) {
        while (itemStack.stackSize > 0) {
            ItemStack dropped = itemStack.splitStack(Math.min(itemStack.stackSize, itemStack.getMaxStackSize()));
            double x = (double) manager.xCoord + rand.nextDouble() * 0.8D + 0.1D;
            double y = (double) manager.yCoord + rand.nextDouble() * 0.3D + 1.1D;
            double z = (double) manager.zCoord + rand.nextDouble() * 0.8D + 0.1D;
            EntityItem item = new EntityItem(manager.getWorldObj(), x, y, z, dropped);
            item.motionX = rand.nextGaussian() * SPEED_MULTIPLIER;
            item.motionY = (rand.nextGaussian() + 4) * SPEED_MULTIPLIER;
            item.motionZ = rand.nextGaussian() * SPEED_MULTIPLIER;
            manager.getWorldObj().spawnEntityInWorld(item);
        }
    }

    /** Fluid can't be dropped, but AE can turn a packet back into fluid. Null without AE's fluids. */
    static ItemStack toPacket(FluidStack fluid) {
        return Loader.isModLoaded("ae2fc") ? ItemFluidPacket.newStack(fluid) : null;
    }

    @Override
    public int retrieveItemCount(int moveCount) {
        if (moveCount <= 0) return moveCount;
        // Drain before the result is handed out, the tanks may turn out to hold less than they reported
        if (this.overflowBuffer == 0) {
            if (!this.findItems(true)) return 0;
            this.overflowBuffer = this.result.stackSize;
        }
        return Math.min(moveCount, this.overflowBuffer);
    }

    @Override
    public void decreaseStackSize(int moveCount) {}

    @Override
    public void remove() {}

    @Override
    public void onUpdate() {
        for (IInventory inventory : this.inventories) {
            if (inventory != null) inventory.markDirty();
        }
        this.inventories.clear();
    }

    @Override
    public int getSizeLeft() {
        if (!this.justRemoved) {
            return this.overflowBuffer > 0 ? this.overflowBuffer : (this.findItems(false) ? this.result.stackSize : 0);
        } else {
            this.justRemoved = false;
            return 0;
        }
    }

    @Override
    public void reduceAmount(int amount) {
        this.justRemoved = true;
        this.takeItems();
        this.overflowBuffer -= amount;
        this.isCrafting = true;
    }

    @Override
    public ItemStack getItemStack() {
        return this.result;
    }

    /**
     * Looks for the ingredients in the buffers. With reserve set the fluids are drained too, if all of them are there,
     * and the items are taken by the next {@link #reduceAmount(int)}.
     */
    private boolean findItems(boolean reserve) {
        List<CraftingSetting> settings = new ArrayList<CraftingSetting>();
        for (Setting setting : this.craftingMenu.getSettings()) settings.add((CraftingSetting) setting);

        HashMap<Integer, ItemStack> foundItems = new HashMap<Integer, ItemStack>();
        Set<ItemStack> usedStacks = new HashSet<ItemStack>();
        List<ItemIngredient> items = new ArrayList<ItemIngredient>();
        List<FluidIngredient> fluids = new ArrayList<FluidIngredient>();

        for (ItemBufferElement itemBufferElement : this.executor.itemBuffer) {
            int count = itemBufferElement.retrieveItemCount(9);

            for (SlotStackInventoryHolder itemBufferSubElement : itemBufferElement.getSubElements()) {
                ItemStack itemstack = itemBufferSubElement.getItemStack();
                if (usedStacks.contains(itemstack)) continue;
                int subCount = Math.min(count, itemBufferSubElement.getSizeLeft());

                for (int i = 0; i < 9; ++i) {
                    CraftingSetting setting = settings.get(i);
                    if (foundItems.get(i) == null) {
                        if (!setting.isValid()) {
                            foundItems.put(i, DUMMY_ITEM);
                        } else if (subCount > 0 && setting.isEqualForCommandExecutor(itemstack)
                                && isAvailable(itemBufferSubElement)) {
                                    foundItems.put(i, itemstack.copy());
                                    if (this.craftingMenu.getDummy().isItemValidForRecipe(
                                            this.recipe,
                                            this.craftingMenu.getResultItem(),
                                            foundItems)) {
                                        usedStacks.add(itemstack);
                                        --subCount;
                                        --count;
                                        items.add(new ItemIngredient(itemBufferElement, itemBufferSubElement));
                                    } else {
                                        foundItems.remove(Integer.valueOf(i));
                                    }
                                }
                    }
                }
            }
        }

        if (foundItems.size() < 9) this.findFluids(settings, foundItems, fluids);
        if (foundItems.size() < 9) return false;

        if (reserve) {
            if (!reserveItems(items)) return false;
            if (!canDrainFluids(fluids) || !drainFluids(fluids)) {
                releaseItems(items, items.size());
                return false;
            }
            this.itemsToTake = items;
        }

        this.result = this.craftingMenu.getDummy().getResult(foundItems, recipe);
        this.result = this.result != null ? this.result.copy() : null;
        return true;
    }

    /** Fills the slots that need a filled bucket from the tanks in the buffer. */
    private void findFluids(List<CraftingSetting> settings, Map<Integer, ItemStack> foundItems,
            List<FluidIngredient> ingredients) {
        List<FluidElement> fluids = new ArrayList<FluidElement>();
        for (int i = 0; i < 9; i++) {
            CraftingSetting setting = settings.get(i);
            if (foundItems.get(i) == null && isFilledBucket(setting)) {
                boolean newFluid = true;
                for (FluidElement fluidElement : fluids) {
                    if (fluidElement.bucket.isItemEqual(setting.getItem())) {
                        fluidElement.amountToFind += fluidElement.fluid.amount;
                        fluidElement.slots.add(i);
                        newFluid = false;
                    }
                }
                if (newFluid) fluids.add(new FluidElement(setting.getItem().copy(), i));
            }
        }

        for (LiquidBufferElement liquidBufferElement : this.executor.liquidBuffer) {
            if (fluids.isEmpty()) break;
            Iterator<StackTankHolder> itr = liquidBufferElement.getHolders().iterator();
            while (itr.hasNext()) {
                StackTankHolder tank = itr.next();
                for (Iterator<FluidElement> fluidItr = fluids.iterator(); fluidItr.hasNext();) {
                    FluidElement fluidElement = fluidItr.next();
                    if (tank.getFluidStack().isFluidEqual(fluidElement.fluid)) {
                        int maxAmount = getAllowed(liquidBufferElement, ingredients, fluidElement.amountToFind);
                        maxAmount = getDrainable(tank, Math.min(maxAmount, tank.getSizeLeft()));
                        if (maxAmount <= 0) continue;
                        fluidElement.amountToFind -= maxAmount;
                        ingredients.add(new FluidIngredient(liquidBufferElement, tank, maxAmount));
                        if (fluidElement.amountToFind == 0) {
                            fluidItr.remove();
                            for (int i : fluidElement.slots) foundItems.put(i, fluidElement.bucket);
                            break;
                        }
                    }
                }
                if (tank.getSizeLeft() == 0) itr.remove();
            }
        }
    }

    /** The limit of an input counts for all of its tanks, so what this craft already takes from them is included. */
    private static int getAllowed(LiquidBufferElement element, List<FluidIngredient> ingredients, int amount) {
        int taken = 0;
        for (FluidIngredient ingredient : ingredients) {
            if (ingredient.element == element) taken += ingredient.amount;
        }
        return element.retrieveItemCount(taken + amount) - taken;
    }

    /** A tank can show a fluid that it doesn't let out, for example the input of a machine. */
    private static int getDrainable(StackTankHolder tank, int amount) {
        if (amount <= 0) return amount;
        FluidStack drained = drain(tank, amount, false);
        return drained == null ? 0 : Math.min(amount, drained.amount);
    }

    private static FluidStack drain(StackTankHolder tank, int amount, boolean doDrain) {
        FluidStack resource = tank.getFluidStack().copy();
        resource.amount = amount;
        return tank.getTank().drain(tank.getSide(), resource, doDrain);
    }

    private boolean reserveItems(List<ItemIngredient> items) {
        for (int i = 0; i < items.size(); i++) {
            SlotStackInventoryHolder holder = items.get(i).holder;
            if (holder instanceof IReservable && ((IReservable) holder).reserve(1) < 1) {
                releaseItems(items, i);
                return false;
            }
        }

        // The network can have taken its items out of the slots that the others are in
        for (ItemIngredient item : items) {
            int amount = 0;
            for (ItemIngredient other : items) {
                if (other.holder == item.holder) amount++;
            }
            if (!isAvailable(item.holder)
                    || !(item.holder instanceof IReservable) && item.holder.getSizeLeft() < amount) {
                releaseItems(items, items.size());
                return false;
            }
        }
        return true;
    }

    private static boolean isAvailable(SlotStackInventoryHolder holder) {
        return holder instanceof IReservable || !CommandExecutorRF.isTaken(holder);
    }

    private void releaseItems(List<ItemIngredient> items, int count) {
        for (int i = 0; i < count; i++) {
            SlotStackInventoryHolder holder = items.get(i).holder;
            if (holder instanceof IReservable && ((IReservable) holder).release(1) > 0) {
                ItemStack refused = holder.getItemStack().copy();
                refused.stackSize = 1;
                removeFromBuffer(items.get(i));
                this.disposeOfExtraItem(refused);
            }
        }
    }

    /** Several inputs can show the same tank, it has to hold enough for everything that is taken from it. */
    private static boolean canDrainFluids(List<FluidIngredient> fluids) {
        for (FluidIngredient fluid : fluids) {
            int total = 0;
            for (FluidIngredient other : fluids) {
                if (other.tank.getTank() == fluid.tank.getTank()
                        && other.tank.getFluidStack().isFluidEqual(fluid.tank.getFluidStack())) {
                    total += other.amount;
                }
            }
            if (getDrainable(fluid.tank, total) < total) return false;
        }
        return true;
    }

    /** Drains all the fluids or none: tanks that share their content can each have promised the same fluid. */
    private boolean drainFluids(List<FluidIngredient> fluids) {
        List<FluidStack> drained = new ArrayList<FluidStack>();
        boolean complete = true;
        for (FluidIngredient fluid : fluids) {
            FluidStack stack = drain(fluid.tank, fluid.amount, true);
            drained.add(stack);
            if (stack == null || stack.amount < fluid.amount) {
                complete = false;
                break;
            }
        }

        for (int i = 0; i < drained.size(); i++) {
            FluidIngredient fluid = fluids.get(i);
            if (complete) {
                fluid.element.decreaseStackSize(fluid.amount);
                fluid.tank.reduceAmount(fluid.amount);
            } else if (drained.get(i) != null) {
                refund(fluid, drained.get(i));
            }
        }
        return complete;
    }

    private void refund(FluidIngredient ingredient, FluidStack fluid) {
        StackTankHolder tank = ingredient.tank;
        fluid.amount -= tank.getTank().fill(tank.getSide(), fluid.copy(), true);
        if (fluid.amount <= 0) return;
        ingredient.element.decreaseStackSize(fluid.amount);
        tank.reduceAmount(fluid.amount);
        ItemStack packet = toPacket(fluid);
        if (packet != null) this.disposeOfExtraItem(packet);
    }

    private void takeItems() {
        for (ItemIngredient item : this.itemsToTake) {
            ItemStack itemstack = item.holder.getItemStack();
            if (itemstack.getItem().hasContainerItem(itemstack)) {
                this.containerItems.add(itemstack.getItem().getContainerItem(itemstack));
            }

            removeFromBuffer(item);
            this.inventories.add(item.holder.getInventory());
        }
        this.itemsToTake.clear();
    }

    private static void removeFromBuffer(ItemIngredient item) {
        item.element.decreaseStackSize(1);
        item.holder.reduceAmount(1);
        if (item.holder.getSizeLeft() <= 0) {
            item.holder.remove();
            item.element.getSubElements().remove(item.holder);
        }
    }

    private static boolean isFilledBucket(CraftingSetting setting) {
        // An empty bucket is a bucket too, but there is no fluid to find for it
        return FluidContainerRegistry.isBucket(setting.getItem())
                && FluidContainerRegistry.getFluidForFilledItem(setting.getItem()) != null;
    }

    private static class ItemIngredient {

        private final ItemBufferElement element;
        private final SlotStackInventoryHolder holder;

        private ItemIngredient(ItemBufferElement element, SlotStackInventoryHolder holder) {
            this.element = element;
            this.holder = holder;
        }
    }

    private static class FluidIngredient {

        private final LiquidBufferElement element;
        private final StackTankHolder tank;
        private final int amount;

        private FluidIngredient(LiquidBufferElement element, StackTankHolder tank, int amount) {
            this.element = element;
            this.tank = tank;
            this.amount = amount;
        }
    }

    private static class FluidElement {

        public FluidStack fluid;
        public ItemStack bucket;
        public int amountToFind;
        List<Integer> slots = new ArrayList<Integer>();

        private FluidElement(ItemStack bucket, int i) {
            this.bucket = bucket;
            this.fluid = FluidContainerRegistry.getFluidForFilledItem(bucket);
            amountToFind = this.fluid.amount;
            slots.add(i);
        }
    }
}

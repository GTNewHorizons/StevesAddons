package stevesaddons.components;

import net.minecraft.item.ItemStack;

import appeng.api.storage.data.IAEItemStack;
import stevesaddons.api.IReservable;
import stevesaddons.helpers.AEHelper;
import stevesaddons.reference.Null;
import stevesaddons.tileentities.TileEntityAENode;
import vswe.stevesfactory.components.SlotStackInventoryHolder;

public class AEItemBufferElement extends SlotStackInventoryHolder implements IReservable {

    private final IAEItemStack item;
    private final TileEntityAENode node;
    private int sizeLeft;

    public AEItemBufferElement(IAEItemStack item, TileEntityAENode node) {
        this(item, item.getItemStack(), node);
    }

    private AEItemBufferElement(IAEItemStack item, ItemStack itemStack, TileEntityAENode node) {
        super(itemStack, Null.NULL_INVENTORY, 0);
        this.item = item;
        this.node = node;
        this.sizeLeft = itemStack.stackSize;
    }

    @Override
    public int reserve(int amount) {
        IAEItemStack extracted = AEHelper.extract(node.getNode(), item.copy().setStackSize(amount), node);
        int reserved = extracted == null ? 0 : (int) extracted.getStackSize();
        // The network has less than it showed, don't ask again
        if (reserved < amount) sizeLeft = reserved;
        return reserved;
    }

    @Override
    public int release(int amount) {
        ItemStack stack = getItemStack().copy();
        stack.stackSize = amount;
        IAEItemStack rest = AEHelper.insert(node.getNode(), stack, node, false);
        return rest == null ? 0 : (int) rest.getStackSize();
    }

    @Override
    public int getSizeLeft() {
        return Math.min(getItemStack().stackSize, sizeLeft);
    }

    @Override
    public void reduceAmount(int val) {
        getItemStack().stackSize -= val;
        sizeLeft -= val;
    }

    @Override
    public SlotStackInventoryHolder getSplitElement(int elementAmount, int id, boolean fair) {
        AEItemBufferElement element = new AEItemBufferElement(this.item, this.getItemStack(), this.node);
        int oldAmount = this.getSizeLeft();
        int amount = oldAmount / elementAmount;
        if (!fair) {
            int amountLeft = oldAmount % elementAmount;
            if (id < amountLeft) {
                ++amount;
            }
        }
        element.sizeLeft = amount;
        return element;
    }
}

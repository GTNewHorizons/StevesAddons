package stevesaddons.components;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import vswe.stevesfactory.components.FlowComponent;
import vswe.stevesfactory.components.SlotInventoryHolder;

public class RFBufferElement {

    private FlowComponent component;
    private SlotInventoryHolder inventoryHolder;
    private List<EnergyFacingHolder> holders;
    private Iterator<EnergyFacingHolder> iterator;

    public RFBufferElement(FlowComponent owner, SlotInventoryHolder inventoryHolder, EnergyFacingHolder target) {
        this(owner, inventoryHolder);
        this.addTarget(target);
    }

    private RFBufferElement(FlowComponent owner, SlotInventoryHolder inventoryHolder) {
        this.component = owner;
        this.inventoryHolder = inventoryHolder;
        this.holders = new ArrayList();
    }

    private void addTarget(EnergyFacingHolder energyHolder) {
        this.holders.add(energyHolder);
    }

    public List<EnergyFacingHolder> getSubElements() {
        return holders;
    }

    public EnergyFacingHolder getSubElement() {
        return this.iterator.hasNext() ? this.iterator.next() : null;
    }

    public void removeSubElement() {
        this.iterator.remove();
    }

    public void releaseSubElements() {
        this.iterator = null;
    }

    public int getMaxExtract() {
        int result = 0;
        for (EnergyFacingHolder holder : holders) {
            result += holder.extract(Integer.MAX_VALUE, true);
        }
        return result;
    }

    public int removeRF(int amount) {
        int left = amount;
        for (EnergyFacingHolder holder : holders) {
            if (left <= 0) break;
            left -= holder.extract(left, false);
        }
        return amount - left;
    }

    public int returnRF(int amount) {
        int left = amount;
        for (EnergyFacingHolder holder : holders) {
            if (left <= 0) break;
            left -= holder.giveBack(left);
        }
        return amount - left;
    }
}

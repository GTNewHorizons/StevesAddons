package stevesaddons.api;

import net.minecraftforge.fluids.IFluidHandler;

/**
 * The fluids of a whole network. Its storage can show the same tank more than once, so it can promise more than it holds
 * or has room for.
 */
public interface INetworkTank extends IFluidHandler {
}

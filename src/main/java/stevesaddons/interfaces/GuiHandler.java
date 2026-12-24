package stevesaddons.interfaces;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.IGuiHandler;

public class GuiHandler implements IGuiHandler {

    @Override
    public Object getServerGuiElement(int ID, EntityPlayer player, World world, int x, int y, int z) {
        return null;
    }

    @Override
    public Object getClientGuiElement(int ID, EntityPlayer player, World world, int x, int y, int z) {
        return switch (ID) {
            case 0 -> new GuiLabeler(player.getCurrentEquippedItem());
            case 1 -> new GuiSFMDrive(player.getCurrentEquippedItem(), player.getDisplayName());
            default -> null;
        };
    }
}

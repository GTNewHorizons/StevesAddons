package stevesaddons.items;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.util.EnumChatFormatting;
    
import stevesaddons.StevesAddons;
import stevesaddons.reference.Names;
import vswe.stevesfactory.blocks.ModBlocks;
import vswe.stevesfactory.blocks.TileEntityManager;

public class ItemSFMDrive extends Item {

    public ItemSFMDrive() {
        this.setCreativeTab(ModBlocks.creativeTab);
        this.setUnlocalizedName(Names.DRIVE);
        this.setTextureName(StevesAddons.ID.toLowerCase() + ":" + Names.DRIVE);
        this.setMaxStackSize(1);
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean p_77624_4_) {
        list.add(EnumChatFormatting.BOLD + "Copy and Paste by Shift-Right Clicking a Manager");
        list.add(EnumChatFormatting.BOLD + "Right Click to open GUI");
        if (stack.hasTagCompound() && validateNBT(stack)) {
            if (stack.getTagCompound().hasKey("Author")) {
                list.add("Manager setup authored by:");
                list.add(stack.getTagCompound().getString("Author"));
            } else {
                int x = stack.getTagCompound().getInteger("x");
                int y = stack.getTagCompound().getInteger("y");
                int z = stack.getTagCompound().getInteger("z");
                list.add("Data stored from Manager at:");
                list.add("x: " + x + " y: " + y + " z: " + z);
            }
        }
    }

    public static boolean validateNBT(ItemStack stack) {
        if (stack.hasTagCompound() && (stack.getTagCompound().getString("id").equals("TileEntityMachineManagerName")
                || stack.getTagCompound().getString("id").equals("TileEntityRFManager")))
            return true;
        stack.setTagCompound(null);
        return false;
    }

    @Override
    public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
            float hitX, float hitY, float hitZ) {
        if (!world.isRemote && player.isSneaking()) {
            TileEntity te = world.getTileEntity(x, y, z);
            if (te instanceof TileEntityManager) {
                if (stack.hasTagCompound() && validateNBT(stack)) {
                    te.readFromNBT(correctNBT((TileEntityManager) te, (NBTTagCompound) stack.getTagCompound().copy()));
                } else {
                    NBTTagCompound tagCompound = new NBTTagCompound();
                    te.writeToNBT(tagCompound);
                    tagCompound.setTag("ench", new NBTTagList());
                    stack.setTagCompound(tagCompound);
                }
                return true;
            }
        }
        validateNBT(stack);
        return false;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world.isRemote && !player.isSneaking()) {
            player.openGui(StevesAddons.INSTANCE, 1, world, player.chunkCoordX, player.chunkCoordY, player.chunkCoordZ);
        }
        return super.onItemRightClick(stack, world, player);
    }

    public static boolean isValidDriveData(NBTTagCompound data) {
        if (data == null) return false;

        String id = data.getString("id");
        return id.equals("TileEntityMachineManagerName") || id.equals("TileEntityRFManager");
    }

    public static boolean canRunProgram(NBTTagCompound data) {
        try {
            TileEntityManager manager = new TileEntityManager();
            manager.readFromNBT((NBTTagCompound) data.copy());
            manager.updateVariables();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void setComponents(ItemStack stack, NBTTagList components) {
        stack.getTagCompound().setTag("Components", components);
    }

    public static void setVariables(ItemStack stack, NBTTagList variables) {
        stack.getTagCompound().setTag("Variables", variables);
    }

    public static void setTimer(ItemStack stack, byte timer) {
        stack.getTagCompound().setByte("Timer", timer);
    }

    public static void setAuthor(ItemStack stack, String author) {
        if (!author.isEmpty()) {
            stack.getTagCompound().setString("Author", author);
        }
    }

    public static void setId(ItemStack stack, String id) {
        stack.getTagCompound().setString("id", id);
    }

    public static void setProtocolVersion(ItemStack stack, byte protocolVersion) {
        stack.getTagCompound().setByte("ProtocolVersion", protocolVersion);
    }

    private static NBTTagCompound correctNBT(TileEntityManager manager, NBTTagCompound tagCompound) {
        tagCompound.setInteger("x", manager.xCoord);
        tagCompound.setInteger("y", manager.yCoord);
        tagCompound.setInteger("z", manager.zCoord);
        int currentFlow = manager.getFlowItems().size();
        if (currentFlow > 0) {
            byte version = tagCompound.getByte("ProtocolVersion");
            NBTTagList components = tagCompound.getTagList("Components", 10);
            NBTTagList newComponents = new NBTTagList();
            for (int variablesTag = 0; variablesTag < components.tagCount(); ++variablesTag) {
                NBTTagCompound flowComponent = components.getCompoundTagAt(variablesTag);
                NBTTagList connections = flowComponent.getTagList("Connection", 10);
                NBTTagList newConnections = new NBTTagList();
                for (int i = 0; i < connections.tagCount(); ++i) {
                    NBTTagCompound connection = connections.getCompoundTagAt(i);
                    if (connection.hasKey("ConnectionComponent")) {
                        if (version < 9) {
                            connection.setByte(
                                    "ConnectionComponent",
                                    (byte) (connection.getByte("ConnectionComponent") + currentFlow));
                        } else {
                            connection.setShort(
                                    "ConnectionComponent",
                                    (short) (connection.getShort("ConnectionComponent") + currentFlow));
                        }
                    }
                    newConnections.appendTag(connection);
                }
                flowComponent.setTag("Connection", newConnections);
                newComponents.appendTag(flowComponent);
            }
            tagCompound.setTag("Components", newComponents);
        }
        return tagCompound;
    }
}

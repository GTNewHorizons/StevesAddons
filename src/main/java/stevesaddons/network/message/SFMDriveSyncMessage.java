package stevesaddons.network.message;

import com.google.common.base.Throwables;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.C01PacketChatMessage;
import net.minecraft.util.ChatComponentText;
import stevesaddons.helpers.Config;
import stevesaddons.items.ItemSFMDrive;
import stevesaddons.registry.ItemRegistry;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

public class SFMDriveSyncMessage implements IMessage, IMessageHandler<SFMDriveSyncMessage, IMessage> {

    private NBTTagCompound driveData;
    private boolean clear;

    public SFMDriveSyncMessage() {}

    public SFMDriveSyncMessage(NBTTagCompound driveData, boolean clear) {
        this.driveData = driveData;
        this.clear = clear;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        clear =  buf.readBoolean();
        PacketBuffer pb = new PacketBuffer(buf);
        try {
            driveData = pb.readNBTTagCompoundFromBuffer();
        } catch (IOException e) {
            throw Throwables.propagate(e);
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        PacketBuffer pb = new PacketBuffer(buf);
        pb.writeBoolean(clear);
        try {
            pb.writeNBTTagCompoundToBuffer(driveData);
        } catch (IOException e) {
            throw Throwables.propagate(e);
        }
    }

    @Override
    public IMessage onMessage(SFMDriveSyncMessage message, MessageContext ctx) {
        EntityPlayerMP player = ctx.getServerHandler().playerEntity;
        if (player != null) {
            player.addChatMessage(new ChatComponentText("Player Found"));
            ItemStack current = player.inventory.getCurrentItem();
            if (current != null && current.getItem() == ItemRegistry.duplicator) {
                player.addChatMessage(new ChatComponentText("Duplicator Found"));
                if (message.clear) {
                    current.setTagCompound(null);
                    player.inventory.setInventorySlotContents(player.inventory.currentItem, current);
                    player.addChatMessage(new ChatComponentText("Cleared"));
                }
                else if (isValidData(message.driveData)) {
                    current.setTagCompound((NBTTagCompound) message.driveData.copy());
                    player.inventory.setInventorySlotContents(player.inventory.currentItem, current);
                    player.addChatMessage(new ChatComponentText("Validated"));
                }
                else {
                    player.addChatMessage(new ChatComponentText("Drive import rejected : invalid or oversized data"));
                }

                player.addChatMessage(new ChatComponentText("Finished"));
            }
        }

        return null;
    }

    //Check this for AI Issues
    private static boolean isValidData(NBTTagCompound data) {
        if (!ItemSFMDrive.isValidDriveData(data)) {
            return false;
        }

        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            CompressedStreamTools.writeCompressed(data, output);
            return output.size() <= Config.max_import_size;
        } catch (IOException e) {
            return false;
        }
    }
}

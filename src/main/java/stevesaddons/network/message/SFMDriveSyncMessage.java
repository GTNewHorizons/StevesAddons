package stevesaddons.network.message;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ChatComponentText;

import com.google.common.base.Throwables;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;
import stevesaddons.helpers.Config;
import stevesaddons.items.ItemSFMDrive;
import stevesaddons.registry.ItemRegistry;

public class SFMDriveSyncMessage implements IMessage, IMessageHandler<SFMDriveSyncMessage, IMessage> {

    NBTTagList components;
    NBTTagList variables;
    Byte timer;
    String author;
    String id;
    Byte protocolVersion;

    private NBTTagCompound driveData;
    private boolean clear;

    public SFMDriveSyncMessage() {}

    public SFMDriveSyncMessage(NBTTagCompound driveData, boolean clear) {
        this.driveData = driveData;
        this.clear = clear;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        clear = buf.readBoolean();
        PacketBuffer pb = new PacketBuffer(buf);
        try {
            driveData = pb.readNBTTagCompoundFromBuffer();
        } catch (IOException e) {
            throw Throwables.propagate(e);
        }

        if (driveData != null) {
            components = driveData.getTagList("Components", 10);
            variables = driveData.getTagList("Variables", 10);
            timer = driveData.getByte("Timer");
            author = driveData.getString("Author");
            id = driveData.getString("id");
            protocolVersion = driveData.getByte("ProtocolVersion");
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
            ItemStack current = player.inventory.getCurrentItem();

            if (current != null && current.getItem() == ItemRegistry.duplicator) {

                if (message.clear) {
                    current.setTagCompound(null);
                    player.inventory.setInventorySlotContents(player.inventory.currentItem, current);
                } else if (isValidData(message.driveData)) {
                    current.setTagCompound(new NBTTagCompound());
                    current.getTagCompound().setTag("ench", new NBTTagList());

                    ItemSFMDrive.setComponents(current, message.components);
                    ItemSFMDrive.setVariables(current, message.variables);
                    ItemSFMDrive.setTimer(current, message.timer);
                    ItemSFMDrive.setAuthor(current, message.author);
                    ItemSFMDrive.setId(current, message.id);
                    ItemSFMDrive.setProtocolVersion(current, message.protocolVersion);
                    player.inventory.setInventorySlotContents(player.inventory.currentItem, current);
                } else {
                    player.addChatMessage(new ChatComponentText("Drive import rejected : invalid or oversized data"));
                }
            }
        }

        return null;
    }

    private static boolean isValidData(NBTTagCompound data) {
        if (!ItemSFMDrive.isValidDriveData(data)) {
            return false;
        }

        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            CompressedStreamTools.writeCompressed(data, output);

            return output.size() <= Config.max_import_size && ItemSFMDrive.canRunProgram(data);
        } catch (IOException e) {
            return false;
        }
    }
}

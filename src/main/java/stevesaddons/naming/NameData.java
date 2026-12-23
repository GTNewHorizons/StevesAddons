package stevesaddons.naming;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.WorldSavedData;

import cpw.mods.fml.common.network.ByteBufUtils;
import io.netty.buffer.ByteBuf;

public class NameData extends WorldSavedData {

    public static final String KEY = "stevesaddons.namedata";
    /** Every player gets all the labels when they log in, a few huge ones would make that packet too big */
    public static final int MAX_LABEL_LENGTH = 100;

    public Map<BlockCoord, String> names;

    public NameData() {
        this(KEY);
    }

    public NameData(String string) {
        super(string);
        names = new HashMap<BlockCoord, String>();
    }

    public static String limitLength(String label) {
        return label.length() > MAX_LABEL_LENGTH ? label.substring(0, MAX_LABEL_LENGTH) : label;
    }

    @Override
    public void readFromNBT(NBTTagCompound tagCompound) {
        NBTTagList list = tagCompound.getTagList("l", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            put(new BlockCoord(list.getCompoundTagAt(i)));
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tagCompound) {
        NBTTagList list = new NBTTagList();
        for (BlockCoord coord : names.keySet()) {
            list.appendTag(coord.writeToNBT());
        }
        tagCompound.setTag("l", list);
    }

    /** Not as NBT, a packet can only hold 32 kB of it and a few thousand labels need more. */
    public void writeTo(ByteBuf buf) {
        buf.writeInt(names.size());
        for (Map.Entry<BlockCoord, String> entry : names.entrySet()) {
            BlockCoord coord = entry.getKey();
            buf.writeInt(coord.x);
            buf.writeInt(coord.y);
            buf.writeInt(coord.z);
            ByteBufUtils.writeUTF8String(buf, entry.getValue());
        }
    }

    public void readFrom(ByteBuf buf) {
        int size = buf.readInt();
        for (int i = 0; i < size; i++) {
            put(new BlockCoord(buf.readInt(), buf.readInt(), buf.readInt(), ByteBufUtils.readUTF8String(buf)));
        }
    }

    public String get(BlockCoord blockCoord) {
        return names.get(blockCoord);
    }

    public void put(BlockCoord blockCoord) {
        blockCoord.name = limitLength(blockCoord.name);
        // The map would keep the old coordinate with its old name, and that is the one that gets saved
        names.remove(blockCoord);
        names.put(blockCoord, blockCoord.name);
    }

    public void remove(BlockCoord blockCoord) {
        names.remove(blockCoord);
    }
}

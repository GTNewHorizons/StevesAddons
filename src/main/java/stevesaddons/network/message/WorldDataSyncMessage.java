package stevesaddons.network.message;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;
import stevesaddons.naming.NameData;
import stevesaddons.naming.NameRegistry;

public class WorldDataSyncMessage implements IMessage, IMessageHandler<WorldDataSyncMessage, IMessage> {

    public int dimId;
    public NameData nameData;

    public WorldDataSyncMessage() {
        this.nameData = new NameData();
    }

    public WorldDataSyncMessage(int dimId, NameData data) {
        this.dimId = dimId;
        this.nameData = data;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.dimId = buf.readInt();
        this.nameData.readFrom(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(dimId);
        nameData.writeTo(buf);
    }

    @Override
    public IMessage onMessage(WorldDataSyncMessage message, MessageContext ctx) {
        NameRegistry.setWorldData(message);
        return null;
    }
}

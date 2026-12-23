package stevesaddons.network.message;

import java.util.HashMap;
import java.util.Map;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;
import stevesaddons.naming.NameData;
import stevesaddons.naming.NameRegistry;

public class FullDataSyncMessage implements IMessage, IMessageHandler<FullDataSyncMessage, IMessage> {

    Map<Integer, NameData> nameMapping;

    public FullDataSyncMessage() {
        this.nameMapping = new HashMap<Integer, NameData>();
    }

    public FullDataSyncMessage(Map<Integer, NameData> nameMapping) {
        this.nameMapping = nameMapping;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int length = buf.readInt();
        for (int i = 0; i < length; i++) {
            int dim = buf.readInt();
            NameData nameData = new NameData();
            nameData.readFrom(buf);
            nameMapping.put(dim, nameData);
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(nameMapping.size());
        for (Map.Entry<Integer, NameData> entry : nameMapping.entrySet()) {
            buf.writeInt(entry.getKey());
            entry.getValue().writeTo(buf);
        }
    }

    @Override
    public IMessage onMessage(FullDataSyncMessage message, MessageContext ctx) {
        NameRegistry.setNameData(message.nameMapping);
        return null;
    }
}

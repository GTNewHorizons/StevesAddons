package stevesaddons.asm;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;
import java.util.regex.Pattern;

import com.gtnewhorizon.gtnhlib.chat.customcomponents.ChatComponentNumber;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;

import cofh.api.energy.IEnergyConnection;
import cofh.api.energy.IEnergyProvider;
import cofh.api.energy.IEnergyReceiver;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import powercrystals.minefactoryreloaded.api.IDeepStorageUnit;
import stevesaddons.StevesAddons;
import stevesaddons.api.IHiddenInventory;
import stevesaddons.api.IHiddenTank;
import stevesaddons.components.ComponentMenuTriggered;
import stevesaddons.helpers.StevesEnum;
import stevesaddons.interfaces.GuiRFManager;
import stevesaddons.naming.BlockCoord;
import stevesaddons.naming.NameRegistry;
import stevesaddons.reference.Null;
import stevesaddons.threading.SearchItems;
import vswe.stevesfactory.Localization;
import vswe.stevesfactory.blocks.ConnectionBlock;
import vswe.stevesfactory.blocks.TileEntityCluster;
import vswe.stevesfactory.blocks.TileEntityManager;
import vswe.stevesfactory.blocks.TileEntityRFCluster;
import vswe.stevesfactory.compat.Hooks;
import vswe.stevesfactory.components.CommandExecutorRF;
import vswe.stevesfactory.components.ComponentHelper;
import vswe.stevesfactory.components.ComponentMenuItem;
import vswe.stevesfactory.components.ComponentType;
import vswe.stevesfactory.components.Connection;
import vswe.stevesfactory.components.ConnectionOption;
import vswe.stevesfactory.components.ConnectionSet;
import vswe.stevesfactory.components.FlowComponent;
import vswe.stevesfactory.components.ScrollController;
import vswe.stevesfactory.network.DataReader;
import vswe.stevesfactory.network.DataWriter;
import vswe.stevesfactory.settings.Settings;

import javax.naming.SizeLimitExceededException;

import static stevesaddons.helpers.Config.max_import_size;
import static vswe.stevesfactory.SFMLogging.LOGGER;
import static vswe.stevesfactory.blocks.TileEntityManager.MAX_COMPONENT_AMOUNT;

public class StevesHooks implements Hooks {

    public static final Multimap<TileEntityManager, FlowComponent> delayedRegistry = HashMultimap.create();

    @Override
    public void addCopyButton(final TileEntityManager manager) {
        int index = getAfterDelete(manager.buttons);
        manager.buttons.add(index, manager.new Button(StevesEnum.COPY_COMMAND) {

            @Override
            protected void onClick(DataReader dataReader) {
                if (Settings.isLimitless(manager) || manager.getFlowItems().size() < 511) {
                    int id = dataReader.readComponentId();
                    Iterator<FlowComponent> itr = manager.getFlowItems().iterator();
                    FlowComponent item;
                    do {
                        if (!itr.hasNext()) return;
                        item = itr.next();
                    } while (item.getId() != id);
                    Collection<FlowComponent> added = copyConnectionsWithChildren(
                            manager.getFlowItems(),
                            item,
                            Settings.isLimitless(manager));
                    manager.getFlowItems().addAll(added);
                }
            }

            @Override
            public boolean activateOnRelease() {
                return true;
            }

            @Override
            public boolean onClick(DataWriter dataWriter) {
                Iterator<FlowComponent> itr = manager.getFlowItems().iterator();
                FlowComponent item;
                do {
                    if (!itr.hasNext()) return false;
                    item = itr.next();
                } while (!item.isBeingMoved());
                dataWriter.writeComponentId(manager, item.getId());
                return true;
            }

            @Override
            public String getMouseOver() {
                return !Settings.isLimitless(manager) && manager.getFlowItems().size() == 511
                        ? Localization.MAXIMUM_COMPONENT_ERROR.toString()
                        : super.getMouseOver();
            }
        });

        manager.buttons.add(index + 1, manager.new Button(StevesEnum.IMPORT_COMMAND){

            @Override
            protected void onClick(DataReader dr) { // Clients gets full trust on NBT => Limit NBT Size?
                NBTTagCompound nbt = dr.readNBT();
                if (nbt == null) {
                    LOGGER.info("Import had no NBT Data");
                    return;
                }

                NBTTagList items = nbt.getTagList("Components", 10);

                if(!Settings.isLimitless(manager) && items.tagCount() > MAX_COMPONENT_AMOUNT) return;

                NBTTagCompound backup = new NBTTagCompound();
                manager.writeContentToNBT(backup, false);

                clearManagerList(manager, "items");
                clearManagerList(manager, "zLevelRenderingList");
                try {
                    manager.readContentFromNBT(nbt, false);
                    manager.updateVariables();
                    manager.markDirty();
                }
                catch (Exception e){
                    LOGGER.error(e);
                    manager.readContentFromNBT(backup, false);
                    manager.updateVariables();
                }
            }

            @Override
            public boolean onClick(DataWriter dw) {

                String clipboard = GuiScreen.getClipboardString().trim();
                NBTTagCompound nbt = null;

                try {
                    byte[] data = Base64.getDecoder().decode(clipboard);
                    if (data.length > max_import_size) throw new SizeLimitExceededException();
                    nbt = CompressedStreamTools.readCompressed(new ByteArrayInputStream(data));
                }
                catch (SizeLimitExceededException e) {
                    Minecraft.getMinecraft().thePlayer.addChatMessage(new ChatComponentText("Import of Program Failed - Contents too Large"));
                    return false;
                }
                catch (Exception e) {
                    Minecraft.getMinecraft().thePlayer.addChatMessage(new ChatComponentText("Import of Program Failed - Contents could not be Processed"));
                    LOGGER.error(e);
                    return false;
                }
                if(nbt == null) {
                    LOGGER.warn("Nothing to Update");
                    return false;
                }

                dw.writeNBT(nbt);
                return true;
            }

            @Override
            public boolean isVisible() {
                return true;
            }

            @Override
            public boolean activateOnRelease() {
                return true;
            }
        });

        manager.buttons.add(index + 2, manager.new Button(StevesEnum.EXPORT_COMMAND)  {

            @Override
            protected void onClick(DataReader dr) {
            }

            @Override
            public boolean onClick(DataWriter dw) {
                try {
                    NBTTagCompound tagCompound = new NBTTagCompound();
                    manager.writeContentToNBT(tagCompound, false);
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    CompressedStreamTools.writeCompressed(tagCompound, baos);
                    String export = Base64.getEncoder().encodeToString(baos.toByteArray());
                    GuiScreen.setClipboardString(export);
                } catch (Exception e) {
                    Minecraft.getMinecraft().thePlayer.addChatMessage(new ChatComponentText("Export Failed"));
                    LOGGER.error(e);
                }

                return false;
            }

            @Override
            public boolean isVisible() {
                return true;
            }

            @Override
            public boolean activateOnRelease() {
                return true;
            }
        });
    }

    //Sketchy but should avoid a random crash i can't replicate reliably, and allows replacing programs
    private static void clearManagerList(TileEntityManager manager, String fieldName) {
        try {
            java.lang.reflect.Field field = TileEntityManager.class.getDeclaredField(fieldName);
            field.setAccessible(true);
            ((List<?>) field.get(manager)).clear();
        } catch (ReflectiveOperationException e) {
            LOGGER.error(e);
        }
    }

    private static int getAfterDelete(List<TileEntityManager.Button> buttons) {
        return ComponentType.values().length + 1;
    }

    private static Collection<FlowComponent> copyConnectionsWithChildren(List<FlowComponent> existing,
            FlowComponent toCopy, boolean limitless) {
        Map<FlowComponent, FlowComponent> added = new LinkedHashMap<FlowComponent, FlowComponent>();
        copyConnectionsWithChildren(added, existing, toCopy, toCopy.getParent(), true);
        if (added.size() + existing.size() >= 511 && !limitless) {
            Iterator<Map.Entry<FlowComponent, FlowComponent>> itr = added.entrySet().iterator();
            for (int index = 0; itr.hasNext(); index++) {
                itr.next();
                if (index >= 511 - existing.size()) itr.remove();
            }
        }
        reconnect(added);
        return added.values();
    }

    private static void copyConnectionsWithChildren(Map<FlowComponent, FlowComponent> added,
            List<FlowComponent> existing, FlowComponent toCopy, FlowComponent newParent, boolean reset) {
        FlowComponent newComponent = toCopy.copy();
        newComponent.setId(existing.size() + added.size());
        newComponent.clearConnections();
        newComponent.setParent(newParent);
        if (reset) {
            newComponent.resetPosition();
            newComponent.setX(50);
            newComponent.setY(50);
        }
        added.put(toCopy, newComponent);
        for (FlowComponent component : existing) {
            if (component.getParent() == toCopy) {
                copyConnectionsWithChildren(added, existing, component, newComponent, false);
            }
        }
    }

    private static void reconnect(Map<FlowComponent, FlowComponent> added) {
        Map<Integer, FlowComponent> oldComponents = new HashMap<Integer, FlowComponent>();
        for (FlowComponent component : added.keySet()) {
            oldComponents.put(component.getId(), component);
        }

        for (FlowComponent component : added.keySet()) {
            for (Map.Entry<Integer, Connection> entry : component.getConnections().entrySet()) {
                try {
                    FlowComponent connectTo = added.get(oldComponents.get(entry.getValue().getComponentId()));
                    if (connectTo != null) {
                        Connection newConnection = new Connection(
                                connectTo.getId(),
                                entry.getValue().getConnectionId());
                        added.get(component).setConnection(entry.getKey(), newConnection);
                    }
                } catch (NullPointerException ignored) {
                    break;
                }
            }
        }
    }

    @Override
    public ItemStack fixLoadingStack(ItemStack stack) {
        if (stack != null && stack.getItem() == null) return null;
        return stack;
    }

    @Override
    public void executeTriggerCommand(TileEntityManager thiz, FlowComponent component,
            EnumSet<ConnectionOption> validTriggerOutputs) {
        new CommandExecutorRF(thiz).executeTriggerCommand(component, validTriggerOutputs);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public GuiScreen getGui(TileEntity te, InventoryPlayer inv) {
        return new GuiRFManager((TileEntityManager) te, inv);
    }

    @Override
    public boolean isNotDelayed(ConnectionSet s) {
        return s != StevesEnum.DELAYED;
    }

    public String fixToolTip(String string, TileEntity tileEntity) {
        if (tileEntity != null && tileEntity.hasWorldObj()) {
            String label = getLabel(tileEntity);
            if (label != null) string = "§3" + label;
            string += getContentString(tileEntity);
        }
        return string;
    }

    @Override
    public TileEntityCluster getTERFC() {
        return new TileEntityRFCluster();
    }

    public static void removeFlowComponent(TileEntityManager manager, int idToRemove, List<FlowComponent> components) {
        boolean isManagerList = manager.getFlowItems() == components;
        List<Integer> ids = getIdsToRemove(idToRemove, components);
        List<FlowComponent> removed = new ArrayList<FlowComponent>();
        for (int id : ids) {
            for (int i = components.size() - 1; i >= 0; --i) {
                FlowComponent component = components.get(i);
                if (i == id) {
                    component.setParent(null);
                    removed.add(component);
                    components.remove(i);
                } else {
                    component.updateConnectionIdsAtRemoval(id);
                }
            }

            if (manager.getSelectedComponent() != null && manager.getSelectedComponent().getId() == id) {
                manager.setSelectedComponent(null);
            }

            for (int i = id; i < components.size(); ++i) {
                components.get(i).decreaseId();
            }
        }

        if (isManagerList && manager.getWorldObj().isRemote) {
            for (FlowComponent remove : removed) manager.getZLevelRenderingList().remove(remove);
            // for (Iterator<FlowComponent> itr = manager.getZLevelRenderingList().iterator();
            // itr.hasNext();)
            // {
            // if (removed.contains(itr.next()))
            // {
            // itr.remove();
            // }
            // }
        }
    }

    public static List<Integer> getIdsToRemove(int idToRemove, List<FlowComponent> items) {
        List<Integer> ids = new ArrayList<Integer>();
        getIdsToRemove(ids, idToRemove, items);
        Collections.sort(ids);
        Collections.reverse(ids);
        return ids;
    }

    private static void getIdsToRemove(List<Integer> ids, int idToRemove, List<FlowComponent> items) {
        for (FlowComponent component : items) {
            if (component.getParent() != null && component.getParent().getId() == idToRemove)
                getIdsToRemove(ids, component.getId(), items);
        }
        ids.add(idToRemove);
    }

    @Override
    public boolean instanceOf(Class clazz, TileEntity entity) {
        return clazz.isInstance(entity) || entity instanceof IHiddenTank && clazz == IFluidHandler.class
                || entity instanceof IHiddenInventory && clazz == IInventory.class
                || clazz == IEnergyConnection.class
                        && (entity instanceof IEnergyProvider || entity instanceof IEnergyReceiver);
    }

    public static String getContentString(TileEntity tileEntity) {
        String result = "";
        if (StevesAddons.isMFRLoaded && tileEntity instanceof IDeepStorageUnit) {
            ItemStack stack = ((IDeepStorageUnit) tileEntity).getStoredItemType();
            String contains = "\n";
            if (stack == null || stack.isItemEqual(Null.NULL_STACK))
                contains += StatCollector.translateToLocal("stevesaddons.idsucompat.isEmpty");
            else contains += StatCollector
                    .translateToLocalFormatted("stevesaddons.idsucompat.contains", stack.getDisplayName());
            result += contains;
        } else if (tileEntity instanceof IFluidHandler) {
            String tankInfo = "";
            int i = 1;
            FluidTankInfo[] fluidTankInfo = ((IFluidHandler) tileEntity).getTankInfo(ForgeDirection.UNKNOWN);
            if (fluidTankInfo != null) {
                for (FluidTankInfo info : fluidTankInfo) {
                    if (info.fluid == null || info.fluid.getFluid() == null) return result;
                    tankInfo += info.fluid.getLocalizedName() + (i++ < fluidTankInfo.length ? ", " : "");
                }
            }
            if (tankInfo.isEmpty()) result += "\n" + StatCollector.translateToLocal("stevesaddons.idsucompat.isEmpty");
            else result += "\n" + StatCollector.translateToLocalFormatted("stevesaddons.idsucompat.contains", tankInfo);
        }
        return result;
    }

    private static String getLabel(TileEntity tileEntity) {
        BlockCoord coord = new BlockCoord(tileEntity.xCoord, tileEntity.yCoord, tileEntity.zCoord);
        return NameRegistry.getSavedName(tileEntity.getWorldObj().provider.dimensionId, coord);
    }

    @Override
    public List updateItemSearch(ComponentMenuItem menu, String search, boolean showAll) {
        ScrollController searchController = ComponentHelper.getController(menu);
        Thread thread = new Thread(new SearchItems(search, searchController, showAll));
        thread.start();
        return searchController.getResult();
    }

    @Override
    public boolean containerAdvancedSearch(ConnectionBlock block, String search) {
        TileEntity tileEntity = block.getTileEntity();
        String toSearch = getLabel(tileEntity);
        Pattern pattern = Pattern.compile(Pattern.quote(search), Pattern.CASE_INSENSITIVE);
        return (toSearch != null && pattern.matcher(toSearch).find())
                || pattern.matcher(getContentString(tileEntity)).find();
    }

    public static void registerTicker(FlowComponent component, ComponentMenuTriggered menu) {
        if (!getRegistry(menu).containsEntry(component.getManager(), component)) {
            getRegistry(menu).put(component.getManager(), component);
        }
    }

    @Override
    public void tickTriggers(TileEntityManager manager) {
        tick(delayedRegistry.get(manager));
    }

    private static void tick(Collection<FlowComponent> triggers) {
        if (triggers == null) return;
        List<FlowComponent> toRemove = new ArrayList<>(triggers.size());
        for (FlowComponent component : triggers) {
            ComponentMenuTriggered toTrigger = (ComponentMenuTriggered) component.getMenus().get(6);
            if (toTrigger.isVisible()) {
                toTrigger.tick();
                if (toTrigger.remove()) toRemove.add(component);
            } else {
                toRemove.add(component);
            }
        }

        if (!toRemove.isEmpty()) {
            triggers.removeAll(toRemove);
        }
    }

    private static Multimap<TileEntityManager, FlowComponent> getRegistry(ComponentMenuTriggered menu) {
        return delayedRegistry;
    }
}

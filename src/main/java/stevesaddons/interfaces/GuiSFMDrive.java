package stevesaddons.interfaces;

import cpw.mods.fml.common.Mod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import stevesaddons.helpers.Config;
import stevesaddons.helpers.LocalizationHelper;
import stevesaddons.items.ItemSFMDrive;
import stevesaddons.network.MessageHandler;
import stevesaddons.network.message.SFMDriveSyncMessage;
import vswe.stevesfactory.CollisionHelper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;

public class GuiSFMDrive extends GuiScreen {

    public static final ResourceLocation TEXTURE = new ResourceLocation("stevesaddons", "textures/gui/GuiDrive.png");
    private static final int GUI_WIDTH = 256;
    private static final int GUI_HEIGHT = 128;

    private static final int BUTTON_SIZE = 48;

    private static final int BUTTON_BASE_X = 24;
    private static final int BUTTON_BASE_Y = 40;
    private static final int BUTTON_GAP = 32;

    private static final int ICON_BASE_X = 1;
    private static final int ICON_BASE_Y = 128;
    private static final int ICON_SIZE = 48;

    private static final int BUTTON_IMPORT_INDEX = 0;
    private static final int BUTTON_EXPORT_INDEX = 1;
    private static final int BUTTON_CLEAR_INDEX = 2;

    private final FontRenderer fontRenderer;

    public int mouseX = 0;
    public int mouseY = 0;
    private int guiLeft, guiTop;

    private String status = "";
    private ItemStack stack;

    public GuiSFMDrive(ItemStack stack) {
        this.stack = stack;
        this.fontRenderer = Minecraft.getMinecraft().fontRenderer;
    }

    @Override
    public void initGui() {
        super.initGui();
        this.guiLeft = (this.width - GUI_WIDTH) / 2;
        this.guiTop = (this.height - GUI_HEIGHT) / 2;
    }

    @Override
    public void drawScreen(int p_73863_1_, int p_73863_2_, float p_73863_3_) {
        this.drawDefaultBackground();
        this.drawGuiContainerBackgroundLayer(p_73863_3_, p_73863_1_, p_73863_2_);
    }

    protected void drawGuiContainerBackgroundLayer(float p_146976_1_, int p_146976_2_, int p_146976_3_) {
        GL11.glPushMatrix();
        int x = this.guiLeft;
        int y = this.guiTop;
        GL11.glTranslatef(x, y, 0);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        bindTexture(TEXTURE);

        drawTexturedModalRect(0, 0, 0, 0, GUI_WIDTH, GUI_HEIGHT);

        drawButtons();
        drawStatus();
        GL11.glPopMatrix();
    }

    private void drawButtons() {
        buttonHelper(BUTTON_IMPORT_INDEX);
        buttonHelper(BUTTON_EXPORT_INDEX);
        buttonHelper(BUTTON_CLEAR_INDEX);

        drawButtonLabel(BUTTON_IMPORT_INDEX, LocalizationHelper.translate("stevesaddons.gui.drive.info.import"));
        drawButtonLabel(BUTTON_EXPORT_INDEX, LocalizationHelper.translate("stevesaddons.gui.drive.info.export"));
        drawButtonLabel(BUTTON_CLEAR_INDEX, LocalizationHelper.translate("stevesaddons.gui.drive.info.clear"));
    }

    private void drawStatus() {
        int x = (GUI_WIDTH - fontRenderer.getStringWidth(status)) / 2;
        fontRenderer.drawString(status, x, 16, 0x000000);
    }

    private void buttonHelper(int index)
    {
        int x = BUTTON_BASE_X + (BUTTON_SIZE + BUTTON_GAP) * index;
        boolean hovered = indexedInBounds(index, mouseX, mouseY);

        drawRect(
            x,
            BUTTON_BASE_Y,
            x+BUTTON_SIZE,
            BUTTON_BASE_Y+BUTTON_SIZE,
            hovered?0xff575757:0xff676767);

        drawRect(
            x+1,
            BUTTON_BASE_Y+1,
            x+BUTTON_SIZE-1,
            BUTTON_BASE_Y+BUTTON_SIZE-1,
            hovered?0xff8d8d8d:0xff9d9d9d);

        drawTexturedModalRect(
            x,
            BUTTON_BASE_Y,
            ICON_BASE_X+ICON_SIZE*index,
            ICON_BASE_Y,
            ICON_SIZE,
            ICON_SIZE
        );
    }

    private static final int LABEL_GAP = 3;
    private void drawButtonLabel(int index, String label) {
        int centerX = BUTTON_BASE_X + (BUTTON_SIZE + BUTTON_GAP) * index + BUTTON_SIZE / 2;
        int y = BUTTON_BASE_Y + BUTTON_SIZE + LABEL_GAP;
        int maxWidth = BUTTON_SIZE + BUTTON_GAP - 2;

        for (String line : fontRenderer.listFormattedStringToWidth(label, maxWidth)) {
            fontRenderer.drawString(line, centerX - fontRenderer.getStringWidth(line) / 2, y, 0x000000);
            y += fontRenderer.FONT_HEIGHT;
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int i = Mouse.getEventX() * this.width / this.mc.displayWidth;
        int j = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
        mouseX = i - (width - GUI_WIDTH) / 2;
        mouseY = j - (height - GUI_HEIGHT) / 2;

        if (Mouse.getEventButtonState() && Mouse.getEventButton() == 0)
        {
            if(indexedInBounds(BUTTON_IMPORT_INDEX, mouseX, mouseY)) {
                handleImportFromClipboard();
            }
            else if (indexedInBounds(BUTTON_EXPORT_INDEX, mouseX, mouseY)) {
                handleExportToClipboard();
            }
            else if (indexedInBounds(BUTTON_CLEAR_INDEX, mouseX, mouseY)) {
                handleClearData();
            }
        }
    }

    private boolean indexedInBounds(int index, int mouseX, int mouseY)
    {
        int x = BUTTON_BASE_X + (BUTTON_SIZE + BUTTON_GAP) * index;

        return CollisionHelper.inBounds(
            x,
            BUTTON_BASE_Y,
            BUTTON_SIZE,
            BUTTON_SIZE,
            mouseX,
            mouseY);
    }

    private void handleImportFromClipboard() {
        try {
            byte[] data = Base64.getDecoder().decode(GuiScreen.getClipboardString().trim());
            if (data.length > Config.max_import_size) {
                status = LocalizationHelper.translate("stevesaddons.gui.drive.status.importTooBig");
                return;
            }

            NBTTagCompound driveData = createDriveData(CompressedStreamTools.readCompressed(new ByteArrayInputStream(data)));

            stack.setTagCompound(driveData);
            MessageHandler.INSTANCE.sendToServer(new SFMDriveSyncMessage(driveData, false));
            status = LocalizationHelper.translate("stevesaddons.gui.drive.status.importSuccess");
        } catch (IOException | IllegalArgumentException e) {
            status = LocalizationHelper.translate("stevesaddons.gui.drive.status.importFailed");
        }
    }

    private void handleExportToClipboard() {
        if(!ItemSFMDrive.validateNBT(stack)) {
            status = LocalizationHelper.translate("stevesaddons.gui.drive.status.emptyOrCorrupted");
            return;
        }

        try {
            NBTTagCompound program = getProgramData();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            CompressedStreamTools.writeCompressed(program, output);
            GuiScreen.setClipboardString(Base64.getEncoder().encodeToString(output.toByteArray()));
            status = LocalizationHelper.translate("stevesaddons.gui.drive.status.exportSuccess");
        } catch (IOException e) {
            status = LocalizationHelper.translate("stevesaddons.gui.drive.status.exportFailed");
        }
    }

    private void handleClearData() {
        stack.setTagCompound(null);
        MessageHandler.INSTANCE.sendToServer(new SFMDriveSyncMessage(null, true));
        status = LocalizationHelper.translate("stevesaddons.gui.drive.status.driveCleared");
    }

    public  NBTTagCompound getProgramData(){
        if (!ItemSFMDrive.isValidDriveData(stack.getTagCompound())) {
            throw new IllegalArgumentException("Invalid SFM drive data");
        }

        NBTTagCompound programData = (NBTTagCompound) stack.getTagCompound().copy();

        programData.removeTag("id");
        programData.removeTag("x");
        programData.removeTag("y");
        programData.removeTag("z");
        programData.removeTag("ench");

        return programData;
    }

    public static NBTTagCompound createDriveData(NBTTagCompound programData) {
        NBTTagCompound driveData = (NBTTagCompound) programData.copy();

        String id = driveData.getString("id");

        if (id == null) {
            driveData.setString("id", "TileEntityMachineManagerName");
        }
        else {
            driveData.setString("id",id);
        }

        driveData.setTag("ench", new NBTTagList());

        return driveData;
    }


    @Override
    public void onGuiClosed() {
        MessageHandler.INSTANCE.sendToServer(new SFMDriveSyncMessage(stack.getTagCompound(), false));
    }

    public static void bindTexture(ResourceLocation resource) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(resource);
    }
}

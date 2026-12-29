package stevesaddons.helpers;

import java.io.File;
import java.util.Arrays;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

import cpw.mods.fml.common.Loader;
import stevesaddons.commands.CommandPastebin;

public class Config {

    public static boolean wailaIntegration = true;
    public static boolean aeIntegration = Loader.isModLoaded("appliedenergistics2");
    public static boolean buildIndexEagerly;
    public static boolean persistentLabels = false;
    public static int max_import_size = 4096;
    public static long max_decompressed_size = 2097152L;

    public static void init(File file) {
        Configuration config = new Configuration(file);

        Property whitelist = config.get("General", "pastebin_whitelist", new String[] { "hilburn" });
        whitelist.comment = "Add player names permitted to use Pastebin";
        CommandPastebin.usernameWhitelist.addAll(Arrays.asList(whitelist.getStringList()));

        buildIndexEagerly = config.getBoolean(
                "build_index_eagerly",
                "General",
                false,
                "Whether react to server's hint at building item search index eagerly on log in. When enabled, can drastically slow down log in. When disabled, can cause drastic lag on first search usage");

        Property waila = config.get("General", "waila_integration", wailaIntegration);
        waila.comment = "Show labels in WAILA tags";
        wailaIntegration = waila.getBoolean();

        if (aeIntegration) {
            Property ae = config.get("General", "applied_energistics_2", aeIntegration);
            ae.comment = "Enable Energistics Connector";
            aeIntegration = ae.getBoolean();
        }

        Property persistent = config.get("General", "persistent_labels", persistentLabels);
        persistent.comment = "Whether labels persist at coordinates when blocks are broken (true) or get cleared automatically (false, default)";
        persistentLabels = persistent.getBoolean();

        Property import_export = config.get("IO", "max_import_size", max_import_size);
        import_export.comment = "The maximum data size for program imports in bytes (4096, default)";
        max_import_size = import_export.getInt(4096);

        Property decompressed_size = config.get("IO", "max_decompressed_size", max_decompressed_size);
        decompressed_size.comment = "The maximum decompressed data size for program imports in bytes (2097152L, default)";
        String max_decompressed_string = decompressed_size.getString();
        try {
            max_decompressed_size = Long.parseLong(max_decompressed_string);
        } catch (NumberFormatException e) {
            max_decompressed_size = 2097152L;
        }

        config.save();
    }
}

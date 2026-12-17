package at.esoren.vystormquests;

import Vystorm.vystorm_core.CoreApi;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Bukkit entry point of Vystorm Quests (plugin.yml main): checks the Core version and starts {@link QuestsRuntime},
 * so an old Core gives one clear line instead of a class loading error. Server thread only.
 */
public final class QuestsPlugin extends JavaPlugin {
    private QuestsRuntime runtime;

    @Override public void onEnable() {
        if (!CoreApi.atLeast("0.88.0") || !CoreApi.has("quest-stages")) {
            getLogger().severe("VystormQuests requires Vystorm Core with staged quest support (0.88.0 or newer).");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        runtime = new QuestsRuntime(this);
        runtime.enable();
    }

    @Override public void onDisable() {
        if (runtime != null) runtime.disable();
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        return runtime != null && runtime.command(sender, command, label, args);
    }
}

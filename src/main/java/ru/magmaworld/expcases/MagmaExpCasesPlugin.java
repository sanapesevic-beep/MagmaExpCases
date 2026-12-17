package ru.magmaworld.expcases;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.NamespacedKey;
import org.bukkit.plugin.java.JavaPlugin;

public class MagmaExpCasesPlugin extends JavaPlugin {

    private CaseStorage storage;
    private CaseGuiManager guiManager;
    private NamespacedKey keyTag;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.keyTag = new NamespacedKey(this, "magma_exp_case_key");
        this.storage = new CaseStorage(this);
        this.guiManager = new CaseGuiManager(this, storage);

        getServer().getPluginManager().registerEvents(guiManager, this);
        getServer().getPluginManager().registerEvents(new CaseListener(this, storage, guiManager), this);

        CaseCommand cmd = new CaseCommand(this, storage, guiManager);
        if (getCommand("expcase") != null) {
            getCommand("expcase").setExecutor(cmd);
            getCommand("expcase").setTabCompleter(cmd);
        }
    }

    @Override
    public void onDisable() {
        if (guiManager != null) {
            guiManager.flushAllOnShutdown();
        }
        if (storage != null) {
            storage.saveAll();
        }
    }

    public Component color(String text) {
        if (text == null) return Component.empty();
        return LegacyComponentSerializer.legacyAmpersand().deserialize(text);
    }

    public Component msg(String path) {
        String prefix = getConfig().getString("messages.prefix", "");
        String text = getConfig().getString("messages." + path, "");
        return color(prefix + text);
    }

    public NamespacedKey getKeyTag() {
        return keyTag;
    }

    public CaseStorage getStorage() {
        return storage;
    }
}

package ru.magmaworld.expcases;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

public class MagmaExpCasesPlugin extends JavaPlugin implements Listener {

    private CaseStorage storage;
    private CaseGuiManager guiManager;
    private CoinCaseStorage coinStorage;
    private CoinCaseManager coinCaseManager;
    private Economy economy;
    private NamespacedKey keyTag;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        setupEconomy();

        this.keyTag = new NamespacedKey(this, "magma_exp_case_key");
        this.storage = new CaseStorage(this);
        this.guiManager = new CaseGuiManager(this, storage);

        this.coinStorage = new CoinCaseStorage(this);
        this.coinCaseManager = new CoinCaseManager(this, coinStorage);

        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(guiManager, this);
        getServer().getPluginManager().registerEvents(new CaseListener(this, storage, guiManager), this);
        getServer().getPluginManager().registerEvents(new CoinCaseListener(this, coinCaseManager), this);

        CaseCommand cmd = new CaseCommand(this, storage, guiManager);
        if (getCommand("expcase") != null) {
            getCommand("expcase").setExecutor(cmd);
            getCommand("expcase").setTabCompleter(cmd);
        }

        CoinCaseCommand coinCmd = new CoinCaseCommand(this, coinCaseManager);
        if (getCommand("coincase") != null) {
            getCommand("coincase").setExecutor(coinCmd);
            getCommand("coincase").setTabCompleter(coinCmd);
        }

        coinCaseManager.respawnAllHolograms();
        Bukkit.getScheduler().runTaskLater(this, this::respawnExpCaseHolograms, 40L);
    }

    @Override
    public void onDisable() {
        if (guiManager != null) {
            guiManager.flushAllOnShutdown();
        }
        if (coinCaseManager != null) {
            coinCaseManager.removeAllHolograms();
            coinCaseManager.saveAll();
        }
        if (storage != null) {
            storage.removeAllHolograms();
            storage.saveAll();
        }
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        respawnExpCaseHolograms();
    }

    private void respawnExpCaseHolograms() {
        if (storage != null) {
            storage.respawnAllHolograms();
        }
    }

    private void setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) {
            return;
        }
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp != null) {
            this.economy = rsp.getProvider();
        }
    }

    public boolean hasEconomy() {
        return economy != null;
    }

    public Economy getEconomy() {
        return economy;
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

    public CoinCaseStorage getCoinStorage() {
        return coinStorage;
    }

    public CoinCaseManager getCoinCaseManager() {
        return coinCaseManager;
    }
}

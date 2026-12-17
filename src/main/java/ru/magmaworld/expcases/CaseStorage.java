package ru.magmaworld.expcases;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class CaseStorage {

    private final MagmaExpCasesPlugin plugin;
    private final File dataFile;
    private FileConfiguration data;

    private final Map<String, String> blockLocations = new HashMap<>();
    private final Map<String, List<ItemStack>> caseLoot = new HashMap<>();

    public CaseStorage(MagmaExpCasesPlugin plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "data.yml");
        load();
    }

    public void load() {
        if (!dataFile.exists()) {
            try {
                plugin.getDataFolder().mkdirs();
                dataFile.createNewFile();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        data = YamlConfiguration.loadConfiguration(dataFile);
        blockLocations.clear();
        caseLoot.clear();

        if (data.isConfigurationSection("blocks")) {
            for (String locKey : data.getConfigurationSection("blocks").getKeys(false)) {
                blockLocations.put(locKey, data.getString("blocks." + locKey));
            }
        }

        if (plugin.getConfig().isConfigurationSection("cases")) {
            for (String caseId : plugin.getConfig().getConfigurationSection("cases").getKeys(false)) {
                List<ItemStack> items = new ArrayList<>();
                List<String> encodedList = data.getStringList("loot." + caseId);
                for (String base64 : encodedList) {
                    try {
                        byte[] bytes = Base64.getDecoder().decode(base64);
                        items.add(ItemStack.deserializeBytes(bytes));
                    } catch (Exception ignored) {}
                }
                caseLoot.put(caseId, items);
            }
        }
    }

    public void saveAll() {
        data.set("blocks", null);
        for (Map.Entry<String, String> entry : blockLocations.entrySet()) {
            data.set("blocks." + entry.getKey(), entry.getValue());
        }

        data.set("loot", null);
        for (Map.Entry<String, List<ItemStack>> entry : caseLoot.entrySet()) {
            List<String> encodedList = new ArrayList<>();
            for (ItemStack item : entry.getValue()) {
                if (item != null && item.getType() != Material.AIR) {
                    encodedList.add(Base64.getEncoder().encodeToString(item.serializeBytes()));
                }
            }
            data.set("loot." + entry.getKey(), encodedList);
        }

        try {
            data.save(dataFile);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
      private String locToString(Location loc) {
        return loc.getWorld().getName() + ";" + loc.getBlockX() + ";" + loc.getBlockY() + ";" + loc.getBlockZ();
    }

    public void setCaseBlock(Location loc, String caseId) {
        blockLocations.put(locToString(loc), caseId);
        saveAll();
    }

    public boolean removeCaseBlock(Location loc) {
        boolean removed = blockLocations.remove(locToString(loc)) != null;
        if (removed) saveAll();
        return removed;
    }

    public String getCaseAtBlock(Location loc) {
        if (loc == null || loc.getWorld() == null) return null;
        return blockLocations.get(locToString(loc));
    }

    public int getVirtualKeys(UUID uuid, String caseId) {
        return data.getInt("players." + uuid + "." + caseId, 0);
    }

    public void setVirtualKeys(UUID uuid, String caseId, int amount) {
        data.set("players." + uuid + "." + caseId, Math.max(0, amount));
        saveAll();
    }

    public void addVirtualKeys(UUID uuid, String caseId, int amount) {
        setVirtualKeys(uuid, caseId, getVirtualKeys(uuid, caseId) + amount);
    }

    public List<ItemStack> getLoot(String caseId) {
        return caseLoot.computeIfAbsent(caseId, k -> new ArrayList<>());
    }

    public void setLoot(String caseId, List<ItemStack> items) {
        caseLoot.put(caseId, items);
        saveAll();
    }

    public ItemStack createPhysicalKey(String caseId, int amount) {
        ItemStack hook = new ItemStack(Material.TRIPWIRE_HOOK, amount);
        ItemMeta meta = hook.getItemMeta();
        if (meta != null) {
            String keyName = plugin.getConfig().getString("cases." + caseId + ".key-name", "&eКлюч от кейса");
            meta.displayName(plugin.color(keyName));
            meta.lore(List.of(
                    plugin.color("&7Нажмите &eПКМ &7по блоку кейса на спавне,"),
                    plugin.color("&7чтобы открыть без траты опыта.")
            ));
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            meta.getPersistentDataContainer().set(plugin.getKeyTag(), PersistentDataType.STRING, caseId);
            hook.setItemMeta(meta);
        }
        return hook;
    }

    public String getPhysicalKeyCaseId(ItemStack item) {
        if (item == null || item.getType() != Material.TRIPWIRE_HOOK || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(plugin.getKeyTag(), PersistentDataType.STRING);
    }
}

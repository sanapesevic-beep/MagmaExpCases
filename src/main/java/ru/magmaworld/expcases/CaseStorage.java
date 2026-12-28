package ru.magmaworld.expcases;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class CaseStorage {

    public static class LootEntry {
        private ItemStack item;
        private int weight;

        public LootEntry(ItemStack item, int weight) {
            this.item = item;
            this.weight = Math.max(1, weight);
        }

        public ItemStack getItem() { return item; }
        public int getWeight() { return weight; }
        public void setWeight(int weight) { this.weight = Math.max(1, weight); }
    }

    private final MagmaExpCasesPlugin plugin;
    private final File dataFile;
    private FileConfiguration data;

    private final Map<String, String> blockLocations = new HashMap<>();
    private final Map<String, List<LootEntry>> caseLoot = new HashMap<>();

    public CaseStorage(MagmaExpCasesPlugin plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "data.yml");
        load();
    }

    public void load() {
        if (!dataFile.exists()) {
            try {
                if (dataFile.getParentFile() != null) {
                    dataFile.getParentFile().mkdirs();
                }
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
                String caseId = data.getString("blocks." + locKey);
                if (caseId != null) {
                    blockLocations.put(locKey, caseId);
                }
            }
        }

        if (plugin.getConfig().isConfigurationSection("cases")) {
            for (String caseId : plugin.getConfig().getConfigurationSection("cases").getKeys(false)) {
                List<LootEntry> entries = new ArrayList<>();
                ConfigurationSection sec = data.getConfigurationSection("weighted-loot." + caseId);
                if (sec != null) {
                    for (String idx : sec.getKeys(false)) {
                        ItemStack item = sec.getItemStack(idx + ".item");
                        int weight = sec.getInt(idx + ".weight", 10);
                        if (item != null && item.getType() != Material.AIR) {
                            entries.add(new LootEntry(item, weight));
                        }
                    }
                } else {
                    List<?> oldList = data.getList("loot." + caseId);
                    if (oldList != null) {
                        for (Object obj : oldList) {
                            if (obj instanceof ItemStack item && item.getType() != Material.AIR) {
                                entries.add(new LootEntry(item, 10));
                            }
                        }
                    }
                }
                caseLoot.put(caseId, entries);
            }
        }
    }

    public void saveAll() {
        data.set("blocks", null);
        for (Map.Entry<String, String> entry : blockLocations.entrySet()) {
            data.set("blocks." + entry.getKey(), entry.getValue());
        }

        data.set("weighted-loot", null);
        for (Map.Entry<String, List<LootEntry>> entry : caseLoot.entrySet()) {
            int i = 0;
            for (LootEntry lootEntry : entry.getValue()) {
                if (lootEntry.getItem() != null && lootEntry.getItem().getType() != Material.AIR) {
                    data.set("weighted-loot." + entry.getKey() + "." + i + ".item", lootEntry.getItem());
                    data.set("weighted-loot." + entry.getKey() + "." + i + ".weight", lootEntry.getWeight());
                    i++;
                }
            }
        }

        try {
            data.save(dataFile);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private String locToString(Location loc) {
        if (loc == null || loc.getWorld() == null) return null;
        return loc.getWorld().getName() + ";" + loc.getBlockX() + ";" + loc.getBlockY() + ";" + loc.getBlockZ();
    }

    private Location stringToLoc(String str) {
        if (str == null) return null;
        String[] parts = str.split(";");
        if (parts.length != 4) return null;
        World world = Bukkit.getWorld(parts[0]);
        if (world == null) return null;
        try {
            int x = Integer.parseInt(parts[1]);
            int y = Integer.parseInt(parts[2]);
            int z = Integer.parseInt(parts[3]);
            return new Location(world, x, y, z);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public void respawnAllHolograms() {
        for (Map.Entry<String, String> entry : blockLocations.entrySet()) {
            Location loc = stringToLoc(entry.getKey());
            if (loc != null && loc.getWorld() != null) {
                loc.getWorld().getChunkAtAsync(loc).thenRun(() ->
                        Bukkit.getScheduler().runTask(plugin, () -> spawnHologram(loc, entry.getValue()))
                );
            }
        }
    }

    public void removeAllHolograms() {
        for (String locKey : blockLocations.keySet()) {
            Location loc = stringToLoc(locKey);
            if (loc != null) {
                removeHologram(loc);
            }
        }
    }

    public void spawnHologram(Location blockLoc, String caseId) {
        if (blockLoc == null || blockLoc.getWorld() == null || caseId == null) return;
        removeHologram(blockLoc);

        Location holoLoc = blockLoc.clone().add(0.5, 1.25, 0.5);
        String title = plugin.getConfig().getString("cases." + caseId + ".gui-title", caseId.toUpperCase());
        int cost = plugin.getConfig().getInt("cases." + caseId + ".exp-cost", 15);

        String rawText = "&f" + title + "\n&7Нажмите, чтобы открыть &8(&a" + cost + " ур.&8)";
        Component text = plugin.color(rawText).decoration(TextDecoration.ITALIC, false);

        blockLoc.getWorld().spawn(holoLoc, TextDisplay.class, td -> {
            td.text(text);
            td.setBillboard(Display.Billboard.CENTER);
            td.setSeeThrough(false);
            td.setShadowed(true);
            td.setPersistent(true);
            Transformation tr = td.getTransformation();
            tr.getScale().set(0.65f, 0.65f, 0.65f);
            td.setTransformation(tr);
            td.addScoreboardTag("magma_exp_case_holo");
        });
    }

    public void removeHologram(Location blockLoc) {
        if (blockLoc == null || blockLoc.getWorld() == null) return;
        Location center = blockLoc.clone().add(0.5, 1.25, 0.5);
        for (Entity entity : center.getWorld().getNearbyEntities(center, 1.2, 1.8, 1.2)) {
            if (entity instanceof TextDisplay && entity.getScoreboardTags().contains("magma_exp_case_holo")) {
                entity.remove();
            }
        }
    }

    public void setCaseBlock(Location loc, String caseId) {
        String key = locToString(loc);
        if (key == null) return;
        blockLocations.put(key, caseId);
        spawnHologram(loc, caseId);
        saveAll();
    }

    public boolean removeCaseBlock(Location loc) {
        String key = locToString(loc);
        if (key == null) return false;
        boolean removed = blockLocations.remove(key) != null;
        if (removed) {
            removeHologram(loc);
            saveAll();
        }
        return removed;
    }

    public String getCaseAtBlock(Location loc) {
        String key = locToString(loc);
        return key != null ? blockLocations.get(key) : null;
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

    public List<LootEntry> getLootEntries(String caseId) {
        return caseLoot.computeIfAbsent(caseId, k -> new ArrayList<>());
    }

    public void setLootEntries(String caseId, List<LootEntry> entries) {
        caseLoot.put(caseId, entries);
        saveAll();
    }

    public ItemStack rollWeightedReward(String caseId) {
        List<LootEntry> list = getLootEntries(caseId);
        if (list.isEmpty()) return null;
        int totalWeight = 0;
        for (LootEntry e : list) totalWeight += e.getWeight();
        if (totalWeight <= 0) return list.get(0).getItem().clone();
        int r = ThreadLocalRandom.current().nextInt(totalWeight);
        int current = 0;
        for (LootEntry e : list) {
            current += e.getWeight();
            if (r < current) return e.getItem().clone();
        }
        return list.get(0).getItem().clone();
    }

    public ItemStack createPhysicalKey(String caseId, int amount) {
        ItemStack hook = new ItemStack(Material.TRIPWIRE_HOOK, amount);
        ItemMeta meta = hook.getItemMeta();
        if (meta != null) {
            String keyName = plugin.getConfig().getString("cases." + caseId + ".key-name", "&eКлюч от кейса");
            meta.displayName(plugin.color(keyName).decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    plugin.color("&7Нажмите &eПКМ &7по блоку кейса на спавне,").decoration(TextDecoration.ITALIC, false),
                    plugin.color("&7чтобы открыть без траты опыта.").decoration(TextDecoration.ITALIC, false)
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

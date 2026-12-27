package ru.magmaworld.expcases;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class CoinCaseStorage {

    public static class LootEntry {
        private ItemStack item;
        private int weight;

        public LootEntry(ItemStack item, int weight) {
            this.item = item.clone();
            this.weight = Math.max(1, weight);
        }

        public ItemStack getItem() {
            return item.clone();
        }

        public void setItem(ItemStack item) {
            this.item = item.clone();
        }

        public int getWeight() {
            return weight;
        }

        public void setWeight(int weight) {
            this.weight = Math.max(1, weight);
        }
    }

    public static class CoinCaseData {
        private final String id;
        private String displayName;
        private double price;
        private Material icon;
        private final List<LootEntry> loot = new ArrayList<>();

        public CoinCaseData(String id, String displayName, double price, Material icon) {
            this.id = id;
            this.displayName = displayName;
            this.price = price;
            this.icon = icon;
        }

        public String getId() {
            return id;
        }

        public String getDisplayName() {
            return displayName;
        }

        public void setDisplayName(String displayName) {
            this.displayName = displayName;
        }

        public double getPrice() {
            return price;
        }

        public void setPrice(double price) {
            this.price = price;
        }

        public Material getIcon() {
            return icon;
        }

        public void setIcon(Material icon) {
            this.icon = icon;
        }

        public List<LootEntry> getLoot() {
            return loot;
        }

        public int getTotalWeight() {
            int total = 0;
            for (LootEntry entry : loot) {
                total += entry.getWeight();
            }
            return total;
        }

        public double getChancePercent(LootEntry entry) {
            int total = getTotalWeight();
            if (total <= 0) return 0.0;
            return (entry.getWeight() * 100.0) / total;
        }
    }

    private final MagmaExpCasesPlugin plugin;
    private final File file;
    private YamlConfiguration config;

    private final Map<String, CoinCaseData> cases = new LinkedHashMap<>();
    private final Set<String> boundBlockKeys = new LinkedHashSet<>();

    public CoinCaseStorage(MagmaExpCasesPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "coincases.yml");
        load();
    }

    public void load() {
        if (!file.exists()) {
            if (file.getParentFile() != null) {
                file.getParentFile().mkdirs();
            }
            this.config = new YamlConfiguration();
            createDefaults();
            saveAll();
            return;
        }

        this.config = YamlConfiguration.loadConfiguration(file);
        cases.clear();
        boundBlockKeys.clear();

        List<String> blocks = config.getStringList("bound-blocks");
        boundBlockKeys.addAll(blocks);

        ConfigurationSection casesSec = config.getConfigurationSection("cases");
        if (casesSec == null) {
            createDefaults();
            saveAll();
            return;
        }

        for (String id : casesSec.getKeys(false)) {
            ConfigurationSection cs = casesSec.getConfigurationSection(id);
            if (cs == null) continue;

            String name = cs.getString("name", id);
            double price = cs.getDouble("price", 10000);
            Material icon = Material.matchMaterial(cs.getString("icon", "CHEST"));
            if (icon == null) icon = Material.CHEST;

            CoinCaseData data = new CoinCaseData(id.toLowerCase(), name, price, icon);

            List> lootList = cs.getMapList("loot");
            for (Map<?, ?> map : lootList) {
                Object itemObj = map.get("item");
                Object weightObj = map.get("weight");
                if (itemObj instanceof ItemStack stack && !stack.getType().isAir()) {
                    int weight = 10;
                    if (weightObj instanceof Number n) {
                        weight = n.intValue();
                    }
                    data.getLoot().add(new LootEntry(stack, weight));
                }
            }
            cases.put(id.toLowerCase(), data);
        }

        if (cases.isEmpty()) {
            createDefaults();
            saveAll();
        }
    }

    private void createDefaults() {
        cases.clear();
        cases.put("base", new CoinCaseData("base", "Защита базы", 10000, Material.OBSIDIAN));
        cases.put("tools", new CoinCaseData("tools", "Инструменты", 17500, Material.DIAMOND_PICKAXE));
        cases.put("armor", new CoinCaseData("armor", "Броня", 19500, Material.NETHERITE_CHESTPLATE));
        cases.put("books", new CoinCaseData("books", "Книги", 25000, Material.ENCHANTED_BOOK));
        cases.put("eggs", new CoinCaseData("eggs", "Яйца призыва", 25000, Material.VILLAGER_SPAWN_EGG));
        cases.put("raid", new CoinCaseData("raid", "Рейдер", 30000, Material.TNT));
        cases.put("spawners", new CoinCaseData("spawners", "Спавнеры", 100000, Material.SPAWNER));
    }

    public void saveAll() {
        if (config == null) {
            config = new YamlConfiguration();
        }

        config.set("bound-blocks", new ArrayList<>(boundBlockKeys));
        config.set("cases", null);

        for (CoinCaseData data : cases.values()) {
            String path = "cases." + data.getId();
            config.set(path + ".name", data.getDisplayName());
            config.set(path + ".price", data.getPrice());
            config.set(path + ".icon", data.getIcon().name());

            List> serializedLoot = new ArrayList<>();
            for (LootEntry entry : data.getLoot()) {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("item", entry.getItem());
                map.put("weight", entry.getWeight());
                serializedLoot.add(map);
            }
            config.set(path + ".loot", serializedLoot);
        }

        try {
            config.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Не удалось сохранить coincases.yml: " + e.getMessage());
        }
    }

    public Map<String, CoinCaseData> getCases() {
        return cases;
    }

    public CoinCaseData getCase(String id) {
        if (id == null) return null;
        return cases.get(id.toLowerCase());
    }

    public Set<String> getBoundBlockKeys() {
        return boundBlockKeys;
    }

    public String toBlockKey(Location loc) {
        if (loc == null || loc.getWorld() == null) return null;
        return loc.getWorld().getName() + ";" + loc.getBlockX() + ";" + loc.getBlockY() + ";" + loc.getBlockZ();
    }

    public Location fromBlockKey(String key) {
        if (key == null) return null;
        String[] parts = key.split(";");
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

    public boolean isBoundBlock(Location loc) {
        String key = toBlockKey(loc);
        return key != null && boundBlockKeys.contains(key);
    }

    public boolean bindBlock(Location loc) {
        String key = toBlockKey(loc);
        if (key == null) return false;
        boolean added = boundBlockKeys.add(key);
        saveAll();
        return added;
    }

    public boolean unbindBlock(Location loc) {
        String key = toBlockKey(loc);
        if (key == null) return false;
        boolean removed = boundBlockKeys.remove(key);
        saveAll();
        return removed;
    }
}

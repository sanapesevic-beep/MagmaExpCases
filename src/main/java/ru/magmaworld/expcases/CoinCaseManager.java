package ru.magmaworld.expcases;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class CoinCaseManager {

    public enum MenuType {
        MAIN,
        VIEW_LOOT,
        EDIT_LOOT,
        ROLLING
    }

    public static class CoinMenuHolder implements InventoryHolder {
        private final MenuType type;
        private final String caseId;
        private Inventory inventory;

        public CoinMenuHolder(MenuType type, String caseId) {
            this.type = type;
            this.caseId = caseId;
        }

        public MenuType getType() {
            return type;
        }

        public String getCaseId() {
            return caseId;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final List<String> CASE_ORDER = List.of(
            "base", "tools", "armor", "books", "eggs", "raid", "spawners"
    );

    private static final Map<String, Integer> CASE_SLOTS = Map.of(
            "base", 10,
            "tools", 11,
            "armor", 12,
            "books", 13,
            "eggs", 14,
            "raid", 15,
            "spawners", 16
    );

    private final MagmaExpCasesPlugin plugin;
    private final CoinCaseStorage storage;
    private final NamespacedKey hologramKey;
    private final Map<String, UUID> holograms = new HashMap<>();
    private final Set<UUID> rollingPlayers = new HashSet<>();
    private final Random random = new Random();

    public CoinCaseManager(MagmaExpCasesPlugin plugin, CoinCaseStorage storage) {
        this.plugin = plugin;
        this.storage = storage;
        this.hologramKey = new NamespacedKey(plugin, "coin_case_holo");
    }

    public CoinCaseStorage getStorage() {
        return storage;
    }

    public boolean isRolling(UUID playerId) {
        return rollingPlayers.contains(playerId);
    }

    public void saveAll() {
        storage.saveAll();
    }

    public boolean bindBlock(Location loc) {
        boolean added = storage.bindBlock(loc);
        spawnHologram(loc);
        return added;
    }

    public boolean unbindBlock(Location loc) {
        removeHologram(loc);
        return storage.unbindBlock(loc);
    }

    public void respawnAllHolograms() {
        removeAllHolograms();
        for (String key : storage.getBoundBlockKeys()) {
            Location loc = storage.fromBlockKey(key);
            if (loc != null) {
                spawnHologram(loc);
            }
        }
    }

    public void spawnHologram(Location blockLoc) {
        if (blockLoc == null || blockLoc.getWorld() == null) return;
        String key = storage.toBlockKey(blockLoc);
        removeHologram(blockLoc);

        double heightOffset = plugin.getConfig().getDouble("coin-cases.hologram.height-offset", 1.55);
        String title = plugin.getConfig().getString("coin-cases.hologram.title", "&#C800FFКейсы за монетки");
        String subtitle = plugin.getConfig().getString("coin-cases.hologram.subtitle", "&#E100FFЛКМ / ПКМ &7— открыть меню");

        Location holoLoc = blockLoc.clone().add(0.5, heightOffset, 0.5);
        TextDisplay display = blockLoc.getWorld().spawn(holoLoc, TextDisplay.class, td -> {
            td.setBillboard(Display.Billboard.CENTER);
            td.setShadowed(true);
            td.setSeeThrough(false);
            td.setBackgroundColor(Color.fromARGB(140, 20, 8, 35));
            td.getPersistentDataContainer().set(hologramKey, PersistentDataType.BYTE, (byte) 1);

            Component text = Component.text()
                    .append(legacy(title))
                    .append(Component.newline())
                    .append(legacy(subtitle))
                    .build();
            td.text(text);
        });

        holograms.put(key, display.getUniqueId());
    }

    public void removeHologram(Location blockLoc) {
        if (blockLoc == null) return;
        String key = storage.toBlockKey(blockLoc);
        UUID uuid = holograms.remove(key);
        if (uuid != null) {
            Entity e = Bukkit.getEntity(uuid);
            if (e != null) {
                e.remove();
            }
        }
        if (blockLoc.getWorld() != null) {
            for (Entity e : blockLoc.getWorld().getNearbyEntities(blockLoc.clone().add(0.5, 1.55, 0.5), 1.5, 2.0, 1.5)) {
                if (e instanceof TextDisplay td && td.getPersistentDataContainer().has(hologramKey, PersistentDataType.BYTE)) {
                    td.remove();
                }
            }
        }
    }

    public void removeAllHolograms() {
        for (UUID uuid : new ArrayList<>(holograms.values())) {
            Entity e = Bukkit.getEntity(uuid);
            if (e != null) {
                e.remove();
            }
        }
        holograms.clear();

        for (World world : Bukkit.getWorlds()) {
            for (TextDisplay td : world.getEntitiesByClass(TextDisplay.class)) {
                if (td.getPersistentDataContainer().has(hologramKey, PersistentDataType.BYTE)) {
                    td.remove();
                }
            }
        }
    }

    public void openMainMenu(Player player) {
        if (rollingPlayers.contains(player.getUniqueId())) {
            player.sendMessage(plugin.msg("already-rolling"));
            return;
        }

        CoinMenuHolder holder = new CoinMenuHolder(MenuType.MAIN, null);
        Inventory inv = Bukkit.createInventory(holder, 27, legacy("&#9D00FFКейсы за монетки"));
        holder.setInventory(inv);

        ItemStack glass = makeGlass(Material.PURPLE_STAINED_GLASS_PANE);
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, glass);
        }

        for (String id : CASE_ORDER) {
            CoinCaseStorage.CoinCaseData data = storage.getCase(id);
            Integer slot = CASE_SLOTS.get(id);
            if (data == null || slot == null) continue;

            ItemStack item = new ItemStack(data.getIcon());
            ItemMeta meta = item.getItemMeta();
            meta.displayName(legacy("&#E100FF" + data.getDisplayName()));

            List<Component> lore = new ArrayList<>();
            lore.add(legacy("&#9D00FFЦена: &f" + formatMoney(data.getPrice()) + " монеток"));
            lore.add(legacy("&7Предметов в пуле: &f" + data.getLoot().size()));
            lore.add(Component.empty());
            lore.add(legacy("&#C800FFЛКМ &7— купить и открыть"));
            lore.add(legacy("&#9D00FFПКМ &7— просмотр наград и шансов"));
            meta.lore(lore);
            item.setItemMeta(meta);

            inv.setItem(slot, item);
        }

        player.openInventory(inv);
    }

    public void openViewLootMenu(Player player, String caseId) {
        CoinCaseStorage.CoinCaseData data = storage.getCase(caseId);
        if (data == null) return;

        CoinMenuHolder holder = new CoinMenuHolder(MenuType.VIEW_LOOT, data.getId());
        Inventory inv = Bukkit.createInventory(holder, 54, legacy("&#9D00FFНаграды: " + data.getDisplayName()));
        holder.setInventory(inv);

        List<CoinCaseStorage.LootEntry> loot = data.getLoot();
        int totalWeight = data.getTotalWeight();

        for (int i = 0; i < Math.min(loot.size(), 45); i++) {
            CoinCaseStorage.LootEntry entry = loot.get(i);
            ItemStack view = entry.getItem().clone();
            ItemMeta meta = view.getItemMeta();
            List<Component> lore = meta.hasLore() && meta.lore() != null ? new ArrayList<>(meta.lore()) : new ArrayList<>();

            double percent = totalWeight > 0 ? (entry.getWeight() * 100.0) / totalWeight : 0.0;
            lore.add(Component.empty());
            lore.add(legacy("&#E100FFШанс: &f" + String.format(Locale.US, "%.1f%%", percent) + " &7(вес " + entry.getWeight() + ")"));
            meta.lore(lore);
            view.setItemMeta(meta);
            inv.setItem(i, view);
        }

        ItemStack back = new ItemStack(Material.ARROW);
        ItemMeta backMeta = back.getItemMeta();
        backMeta.displayName(legacy("&#C800FFНазад к кейсам"));
        back.setItemMeta(backMeta);
        inv.setItem(49, back);

        player.openInventory(inv);
    }

    public void openEditLootMenu(Player player, String caseId) {
        CoinCaseStorage.CoinCaseData data = storage.getCase(caseId);
        if (data == null) return;

        CoinMenuHolder holder = new CoinMenuHolder(MenuType.EDIT_LOOT, data.getId());
        Inventory inv = Bukkit.createInventory(holder, 54, legacy("&#9D00FFРедактор: " + data.getDisplayName()));
        holder.setInventory(inv);

        List<CoinCaseStorage.LootEntry> loot = data.getLoot();
        int totalWeight = data.getTotalWeight();

        for (int i = 0; i < Math.min(loot.size(), 45); i++) {
            CoinCaseStorage.LootEntry entry = loot.get(i);
            ItemStack view = entry.getItem().clone();
            ItemMeta meta = view.getItemMeta();
            List<Component> lore = meta.hasLore() && meta.lore() != null ? new ArrayList<>(meta.lore()) : new ArrayList<>();

            double percent = totalWeight > 0 ? (entry.getWeight() * 100.0) / totalWeight : 0.0;
            lore.add(Component.empty());
            lore.add(legacy("&#E100FFШанс: &f" + String.format(Locale.US, "%.1f%%", percent) + " &7(вес " + entry.getWeight() + ")"));
            lore.add(legacy("&#C800FFПКМ &7— +5 к весу/шансу"));
            lore.add(legacy("&#9D00FFЛКМ &7— -5 к весу/шансу"));
            lore.add(legacy("&cShift + Клик &7— удалить предмет"));
            meta.lore(lore);
            view.setItemMeta(meta);
            inv.setItem(i, view);
        }

        ItemStack info = new ItemStack(Material.BOOK);
        ItemMeta infoMeta = info.getItemMeta();
        infoMeta.displayName(legacy("&#E100FFКак добавлять лут"));
        infoMeta.lore(List.of(
                legacy("&7Кликни предметом из инвентаря,"),
                legacy("&7чтобы добавить его в кейс.")
        ));
        info.setItemMeta(infoMeta);
        inv.setItem(49, info);

        player.openInventory(inv);
    }

    public void buyAndOpenCase(Player player, String caseId) {
        UUID uuid = player.getUniqueId();
        if (rollingPlayers.contains(uuid)) {
            player.sendMessage(plugin.msg("already-rolling"));
            return;
        }

        CoinCaseStorage.CoinCaseData data = storage.getCase(caseId);
        if (data == null) return;

        if (!plugin.hasEconomy()) {
            player.sendMessage(legacy("&#E100FFVault экономика не найдена."));
            return;
        }

        if (data.getLoot().isEmpty()) {
            player.sendMessage(legacy("&#E100FFВ этом кейсе пока нет наград."));
            return;
        }

        double price = data.getPrice();
        if (!plugin.getEconomy().has(player, price)) {
            player.sendMessage(legacy("&#E100FFНедостаточно монеток. Нужно: &f" + formatMoney(price)));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        if (!plugin.getEconomy().withdrawPlayer(player, price).transactionSuccess()) {
            player.sendMessage(legacy("&#E100FFОшибка списания монеток."));
            return;
        }

        CoinCaseStorage.LootEntry chosen = rollLoot(data);
        if (chosen == null) return;

        startRollAnimation(player, data, chosen);
    }

    private void startRollAnimation(Player player, CoinCaseStorage.CoinCaseData data, CoinCaseStorage.LootEntry chosen) {
        UUID uuid = player.getUniqueId();
        rollingPlayers.add(uuid);

        CoinMenuHolder holder = new CoinMenuHolder(MenuType.ROLLING, data.getId());
        Inventory inv = Bukkit.createInventory(holder, 27, legacy("&#9D00FFОткрытие: " + data.getDisplayName()));
        holder.setInventory(inv);

        ItemStack glass = makeGlass(Material.PURPLE_STAINED_GLASS_PANE);
        ItemStack marker = makeGlass(Material.MAGENTA_STAINED_GLASS_PANE);
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, glass);
        }
        inv.setItem(4, marker);
        inv.setItem(22, marker);

        player.openInventory(inv);

        List<CoinCaseStorage.LootEntry> pool = data.getLoot();
        ItemStack finalReward = chosen.getItem().clone();

        new BukkitRunnable() {
            int tick = 0;
            final int totalTicks = 28;
            int slowStep = 0;
            int nextChangeTick = 0;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    giveReward(player, data, finalReward);
                    rollingPlayers.remove(uuid);
                    cancel();
                    return;
                }

                if (player.getOpenInventory().getTopInventory().getHolder() != holder) {
                    player.openInventory(inv);
                }

                if (tick >= nextChangeTick) {
                    if (tick >= totalTicks) {
                        for (int slot = 9; slot <= 17; slot++) {
                            inv.setItem(slot, glass);
                        }
                        inv.setItem(13, finalReward);
                        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.15f);
                        giveReward(player, data, finalReward);
                        rollingPlayers.remove(uuid);
                        cancel();
                        return;
                    }

                    for (int slot = 9; slot <= 17; slot++) {
                        if (slot == 13 && tick >= totalTicks - 3) {
                            inv.setItem(slot, finalReward);
                        } else {
                            CoinCaseStorage.LootEntry randomEntry = pool.get(random.nextInt(pool.size()));
                            inv.setItem(slot, randomEntry.getItem().clone());
                        }
                    }

                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
                    slowStep++;
                    int interval = slowStep < 10 ? 1 : (slowStep < 16 ? 2 : 3);
                    nextChangeTick = tick + interval;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void giveReward(Player player, CoinCaseStorage.CoinCaseData data, ItemStack reward) {
        HashMap<Integer, ItemStack> left = player.getInventory().addItem(reward.clone());
        for (ItemStack drop : left.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), drop);
        }

        String itemName = getItemDisplayName(reward);
        String msg = plugin.getConfig().getString("messages.won-item", "&aВы выиграли: &f%item% &7(x%amount%)")
                .replace("%item%", itemName)
                .replace("%amount%", String.valueOf(reward.getAmount()));
        player.sendMessage(plugin.color(plugin.getConfig().getString("messages.prefix", "") + msg));
    }

    private String getItemDisplayName(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName() && meta.displayName() != null) {
            return LegacyComponentSerializer.legacyAmpersand().serialize(meta.displayName());
        }
        String raw = item.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return raw;
    }

    private CoinCaseStorage.LootEntry rollLoot(CoinCaseStorage.CoinCaseData data) {
        int total = data.getTotalWeight();
        if (total <= 0) return null;
        int roll = random.nextInt(total) + 1;
        int acc = 0;
        for (CoinCaseStorage.LootEntry entry : data.getLoot()) {
            acc += entry.getWeight();
            if (roll <= acc) {
                return entry;
            }
        }
        return data.getLoot().get(data.getLoot().size() - 1);
    }

    private ItemStack makeGlass(Material mat) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.empty());
        stack.setItemMeta(meta);
        return stack;
    }

    private String formatMoney(double val) {
        if (val == Math.rint(val)) {
            return String.valueOf((long) val);
        }
        return String.format(Locale.US, "%.2f", val);
    }

    private Component legacy(String text) {
        String converted = text.replaceAll("&#([A-Fa-f0-9]{6})", "&x&$1")
                .replaceAll("&x&([A-Fa-f0-9])([A-Fa-f0-9])([A-Fa-f0-9])([A-Fa-f0-9])([A-Fa-f0-9])([A-Fa-f0-9])", "§x§$1§$2§$3§$4§$5§$6");
        return LegacyComponentSerializer.legacySection().deserialize(converted)
                .decoration(TextDecoration.ITALIC, false);
    }
}

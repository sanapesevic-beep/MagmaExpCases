package ru.magmaworld.expcases;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class CaseGuiManager implements Listener {

    private final MagmaExpCasesPlugin plugin;
    private final CaseStorage storage;
    private final Map<UUID, ActiveRoll> activeRolls = new ConcurrentHashMap<>();

    public CaseGuiManager(MagmaExpCasesPlugin plugin, CaseStorage storage) {
        this.plugin = plugin;
        this.storage = storage;
    }

    public static class MenuHolder implements InventoryHolder {
        final String caseId;
        final String type;

        MenuHolder(String caseId, String type) {
            this.caseId = caseId;
            this.type = type;
        }

        @Override
        public Inventory getInventory() { return null; }
    }

    private static class ActiveRoll {
        final ItemStack reward;
        BukkitTask task;
        boolean claimed = false;

        ActiveRoll(ItemStack reward) { this.reward = reward; }
    }

    private Component cleanText(String raw) {
        return plugin.color(raw).decoration(TextDecoration.ITALIC, false);
    }
        public void openPreview(Player player, String caseId) {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("cases." + caseId);
        if (sec == null) return;

        Component title = cleanText(sec.getString("gui-title", "КЕЙС"));
        Inventory inv = Bukkit.createInventory(new MenuHolder(caseId, "PREVIEW"), 54, title);

        Material paneMat = Material.matchMaterial(sec.getString("pane-material", "LIGHT_BLUE_STAINED_GLASS_PANE"));
        ItemStack pane = makeDecor(paneMat != null ? paneMat : Material.LIGHT_BLUE_STAINED_GLASS_PANE);
        for (int i = 0; i < 54; i++) inv.setItem(i, pane);

        ItemStack bars = makeDecor(Material.IRON_BARS);
        for (int s : new int[]{13, 21, 23, 31}) {
            inv.setItem(s, bars);
        }

        Material dyeMat = Material.matchMaterial(sec.getString("dye-material", "LIGHT_BLUE_DYE"));
        ItemStack dye = new ItemStack(dyeMat != null ? dyeMat : Material.LIGHT_BLUE_DYE);
        ItemMeta meta = dye.getItemMeta();
        if (meta != null) {
            meta.displayName(cleanText(sec.getString("name", "&b| Кейс")));
            List<Component> lore = new ArrayList<>();
            for (String line : sec.getStringList("lore")) {
                lore.add(cleanText(line));
            }
            int keys = storage.getVirtualKeys(player.getUniqueId(), caseId);
            int cost = sec.getInt("exp-cost", 15);
            lore.add(Component.empty());
            lore.add(cleanText("&7Доступно кейсов: &b" + keys));
            lore.add(cleanText("&eЛКМ &7- открыть за ключ"));
            lore.add(cleanText("&eПКМ &7- купить и открыть за &a" + cost + " уровней"));
            lore.add(Component.empty());
            lore.add(cleanText("&7Есть физический ключ? Нажмите им &eПКМ &7по блоку кейса."));
            meta.lore(lore);
            dye.setItemMeta(meta);
        }
        inv.setItem(22, dye);
        player.openInventory(inv);
    }

    public void openEditor(Player player, String caseId) {
        Inventory inv = Bukkit.createInventory(new MenuHolder(caseId, "EDITOR"), 54, cleanText("&8Редактор лута: " + caseId));
        renderEditor(inv, caseId);
        player.openInventory(inv);
    }

    private void renderEditor(Inventory inv, String caseId) {
        inv.clear();
        List<CaseStorage.LootEntry> entries = storage.getLootEntries(caseId);
        int totalWeight = 0;
        for (CaseStorage.LootEntry e : entries) totalWeight += e.getWeight();

        for (int i = 0; i < Math.min(entries.size(), 45); i++) {
            CaseStorage.LootEntry entry = entries.get(i);
            ItemStack display = entry.getItem().clone();
            ItemMeta meta = display.getItemMeta();
            if (meta != null) {
                List<Component> lore = meta.hasLore() && meta.lore() != null ? new ArrayList<>(meta.lore()) : new ArrayList<>();
                double realChance = totalWeight > 0 ? (entry.getWeight() * 100.0 / totalWeight) : 0;
                lore.add(Component.empty());
                lore.add(cleanText("&7Вес (шанс): &e" + entry.getWeight() + "% &8(реальный: &a" + String.format(Locale.US, "%.1f", realChance) + "%&8)"));
                lore.add(cleanText("&aЛКМ &7— прибавить &a+5%"));
                lore.add(cleanText("&cПКМ &7— убавить &c-5%"));
                lore.add(cleanText("&eShift + ЛКМ/ПКМ &7— забрать предмет"));
                meta.lore(lore);
                display.setItemMeta(meta);
            }
            inv.setItem(i, display);
        }

        ItemStack gray = makeDecor(Material.GRAY_STAINED_GLASS_PANE);
        for (int i = 45; i < 54; i++) inv.setItem(i, gray);

        ItemStack info = new ItemStack(Material.BOOK);
        ItemMeta infoMeta = info.getItemMeta();
        if (infoMeta != null) {
            infoMeta.displayName(cleanText("&6Подсказка по редактору"));
            infoMeta.lore(List.of(
                    cleanText("&7Нажмите по предмету в &eсвоём инвентаре&7,"),
                    cleanText("&7чтобы добавить его в кейс (шанс 10%).")
            ));
            info.setItemMeta(infoMeta);
        }
        inv.setItem(49, info);
    }

    public void startRoll(Player player, String caseId) {
        if (activeRolls.containsKey(player.getUniqueId())) {
            player.sendMessage(plugin.msg("already-rolling"));
            return;
        }
        List<CaseStorage.LootEntry> entries = storage.getLootEntries(caseId);
        if (entries.isEmpty()) {
            player.sendMessage(cleanText("&cВ этом кейсе пока не настроен лут! (/expcase editor " + caseId + ")"));
            return;
        }

        ItemStack wonItem = storage.rollWeightedReward(caseId);
        if (wonItem == null) return;

        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("cases." + caseId);
        Component title = cleanText(sec != null ? sec.getString("gui-title", "КЕЙС") : "КЕЙС");
        Inventory inv = Bukkit.createInventory(new MenuHolder(caseId, "ROLLING"), 54, title);

        Material paneMat = Material.matchMaterial(sec != null ? sec.getString("pane-material", "LIGHT_BLUE_STAINED_GLASS_PANE") : "LIGHT_BLUE_STAINED_GLASS_PANE");
        ItemStack pane = makeDecor(paneMat != null ? paneMat : Material.LIGHT_BLUE_STAINED_GLASS_PANE);
        for (int i = 0; i < 54; i++) inv.setItem(i, pane);

        ItemStack bars = makeDecor(Material.IRON_BARS);
        for (int s : new int[]{13, 21, 23, 31}) {
            inv.setItem(s, bars);
        }

        ActiveRoll roll = new ActiveRoll(wonItem);
        activeRolls.put(player.getUniqueId(), roll);
        player.openInventory(inv);

        roll.task = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            int step = 0;
            @Override
            public void run() {
                if (!player.isOnline() || roll.claimed) {
                    finishRoll(player);
                    return;
                }
                step++;
                if (step >= 25) {
                    inv.setItem(22, roll.reward.clone());
                    roll.task.cancel();
                    player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
                    finishRoll(player);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (player.getOpenInventory().getTopInventory().getHolder() instanceof MenuHolder) {
                            player.closeInventory();
                        }
                    }, 30L);
                } else {
                    ItemStack rnd = entries.get(ThreadLocalRandom.current().nextInt(entries.size())).getItem().clone();
                    inv.setItem(22, rnd);
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
                }
            }
        }, 0L, 3L);
                                    }
        private ItemStack makeDecor(Material mat) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.empty());
            item.setItemMeta(meta);
        }
        return item;
    }

    private synchronized void finishRoll(Player player) {
        ActiveRoll roll = activeRolls.remove(player.getUniqueId());
        if (roll == null || roll.claimed) return;
        roll.claimed = true;
        if (roll.task != null && !roll.task.isCancelled()) roll.task.cancel();

        ItemStack prize = roll.reward.clone();
        HashMap<Integer, ItemStack> left = player.getInventory().addItem(prize);
        for (ItemStack drop : left.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), drop);
        }

        Component itemComp = (prize.hasItemMeta() && prize.getItemMeta().hasDisplayName())
                ? prize.getItemMeta().displayName()
                : Component.translatable(prize.translationKey());

        String raw = plugin.getConfig().getString("messages.prefix", "") + plugin.getConfig().getString("messages.won-item", "");
        Component finalMsg = cleanText(raw.replace("%amount%", String.valueOf(prize.getAmount())))
                .replaceText(TextReplacementConfig.builder()
                        .matchLiteral("%item%")
                        .replacement(itemComp)
                        .build());

        player.sendMessage(finalMsg);
    }

    public void flushAllOnShutdown() {
        for (UUID uuid : new ArrayList<>(activeRolls.keySet())) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) finishRoll(p);
        }
        activeRolls.clear();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;

        event.setCancelled(true);

        if ("EDITOR".equals(holder.type)) {
            handleEditorClick(event, player, holder.caseId);
            return;
        }

        if (!"PREVIEW".equals(holder.type) || event.getRawSlot() != 22) return;

        String caseId = holder.caseId;
        if (event.getClick() == ClickType.LEFT) {
            int keys = storage.getVirtualKeys(player.getUniqueId(), caseId);
            if (keys <= 0) {
                player.sendMessage(plugin.msg("no-keys"));
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                return;
            }
            storage.setVirtualKeys(player.getUniqueId(), caseId, keys - 1);
            startRoll(player, caseId);
        } else if (event.getClick() == ClickType.RIGHT) {
            int cost = plugin.getConfig().getInt("cases." + caseId + ".exp-cost", 15);
            if (player.getLevel() < cost) {
                String raw = plugin.getConfig().getString("messages.prefix", "") + plugin.getConfig().getString("messages.no-exp", "");
                player.sendMessage(cleanText(raw.replace("%cost%", String.valueOf(cost))));
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                return;
            }
            player.setLevel(player.getLevel() - cost);
            startRoll(player, caseId);
        }
    }

    private void handleEditorClick(InventoryClickEvent event, Player player, String caseId) {
        int rawSlot = event.getRawSlot();
        List<CaseStorage.LootEntry> entries = storage.getLootEntries(caseId);

        // Клик по нижнему инвентарю игрока -> добавить предмет в кейс (шанс 10%)
        if (rawSlot >= 54) {
            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || clicked.getType() == Material.AIR) return;
            if (entries.size() >= 45) {
                player.sendMessage(cleanText("&cВ кейсе максимум 45 слотов для лута!"));
                return;
            }
            entries.add(new CaseStorage.LootEntry(clicked.clone(), 10));
            storage.setLootEntries(caseId, entries);
            renderEditor(event.getInventory(), caseId);
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
            return;
        }

        // Клик по предмету в редакторе (слоты 0..44)
        if (rawSlot < 0 || rawSlot >= entries.size()) return;
        CaseStorage.LootEntry entry = entries.get(rawSlot);
        ClickType click = event.getClick();

        if (click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT) {
            ItemStack removed = entries.remove(rawSlot).getItem().clone();
            HashMap<Integer, ItemStack> left = player.getInventory().addItem(removed);
            for (ItemStack drop : left.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), drop);
            }
            storage.setLootEntries(caseId, entries);
            renderEditor(event.getInventory(), caseId);
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.8f, 1f);
        } else if (click == ClickType.LEFT) {
            entry.setWeight(entry.getWeight() + 5);
            storage.setLootEntries(caseId, entries);
            renderEditor(event.getInventory(), caseId);
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.3f);
        } else if (click == ClickType.RIGHT) {
            int next = entry.getWeight() - 5;
            entry.setWeight(Math.max(1, next));
            storage.setLootEntries(caseId, entries);
            renderEditor(event.getInventory(), caseId);
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 0.8f);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof MenuHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)) return;
        if (!(event.getPlayer() instanceof Player player)) return;

        if ("ROLLING".equals(holder.type)) {
            finishRoll(player);
        } else if ("EDITOR".equals(holder.type)) {
            storage.saveAll();
            player.sendMessage(cleanText("&aЛут и шансы для кейса &e" + holder.caseId + " &aсохранены!"));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        finishRoll(event.getPlayer());
    }
}

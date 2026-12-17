package ru.magmaworld.expcases;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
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
        final String type; // PREVIEW, ROLLING, EDITOR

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
      public void openPreview(Player player, String caseId) {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("cases." + caseId);
        if (sec == null) return;

        Component title = plugin.color(sec.getString("gui-title", "КЕЙС"));
        Inventory inv = Bukkit.createInventory(new MenuHolder(caseId, "PREVIEW"), 54, title);

        Material paneMat = Material.matchMaterial(sec.getString("pane-material", "LIGHT_BLUE_STAINED_GLASS_PANE"));
        ItemStack pane = makeDecor(paneMat != null ? paneMat : Material.LIGHT_BLUE_STAINED_GLASS_PANE);
        for (int i = 0; i < 54; i++) inv.setItem(i, pane);

        ItemStack gray = makeDecor(Material.GRAY_STAINED_GLASS_PANE);
        for (int s : new int[]{12, 14, 21, 23, 30, 32}) inv.setItem(s, gray);

        ItemStack bars = makeDecor(Material.IRON_BARS);
        inv.setItem(13, bars);
        inv.setItem(22, bars);
        inv.setItem(31, bars);

        Material dyeMat = Material.matchMaterial(sec.getString("dye-material", "LIGHT_BLUE_DYE"));
        ItemStack dye = new ItemStack(dyeMat != null ? dyeMat : Material.LIGHT_BLUE_DYE);
        ItemMeta meta = dye.getItemMeta();
        if (meta != null) {
            meta.displayName(plugin.color(sec.getString("name", "&b| Кейс")));
            List<Component> lore = new ArrayList<>();
            for (String line : sec.getStringList("lore")) {
                lore.add(plugin.color(line));
            }
            int keys = storage.getVirtualKeys(player.getUniqueId(), caseId);
            int cost = sec.getInt("exp-cost", 15);
            lore.add(Component.empty());
            lore.add(plugin.color("&7Доступно кейсов: &b" + keys));
            lore.add(plugin.color("&eЛКМ &7- открыть за ключ"));
            lore.add(plugin.color("&eПКМ &7- купить и открыть за &a" + cost + " уровней"));
            lore.add(Component.empty());
            lore.add(plugin.color("&7Есть физический ключ? Нажмите им &eПКМ &7по блоку кейса."));
            meta.lore(lore);
            dye.setItemMeta(meta);
        }
        inv.setItem(40, dye);
        player.openInventory(inv);
    }

    public void openEditor(Player player, String caseId) {
        Inventory inv = Bukkit.createInventory(new MenuHolder(caseId, "EDITOR"), 54, plugin.color("&8Редактор лута: " + caseId));
        List<ItemStack> loot = storage.getLoot(caseId);
        for (int i = 0; i < Math.min(loot.size(), 54); i++) {
            inv.setItem(i, loot.get(i).clone());
        }
        player.openInventory(inv);
    }

    public void startRoll(Player player, String caseId) {
        if (activeRolls.containsKey(player.getUniqueId())) {
            player.sendMessage(plugin.msg("already-rolling"));
            return;
        }
        List<ItemStack> loot = storage.getLoot(caseId);
        if (loot.isEmpty()) {
            player.sendMessage(plugin.color("&cВ этом кейсе пока не настроен лут! (/expcase editor " + caseId + ")"));
            return;
        }

        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("cases." + caseId);
        Component title = plugin.color(sec != null ? sec.getString("gui-title", "КЕЙС") : "КЕЙС");
        Inventory inv = Bukkit.createInventory(new MenuHolder(caseId, "ROLLING"), 54, title);

        Material paneMat = Material.matchMaterial(sec != null ? sec.getString("pane-material", "LIGHT_BLUE_STAINED_GLASS_PANE") : "LIGHT_BLUE_STAINED_GLASS_PANE");
        ItemStack pane = makeDecor(paneMat != null ? paneMat : Material.LIGHT_BLUE_STAINED_GLASS_PANE);
        for (int i = 0; i < 54; i++) inv.setItem(i, pane);

        ItemStack gray = makeDecor(Material.GRAY_STAINED_GLASS_PANE);
        for (int s : new int[]{12, 14, 21, 23, 30, 32}) inv.setItem(s, gray);

        ItemStack bars = makeDecor(Material.IRON_BARS);
        inv.setItem(13, bars);
        inv.setItem(22, bars);
        inv.setItem(31, bars);

        ItemStack wonItem = loot.get(ThreadLocalRandom.current().nextInt(loot.size())).clone();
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
                inv.setItem(31, inv.getItem(22));
                inv.setItem(22, inv.getItem(13));
                if (step == 24) {
                    inv.setItem(13, roll.reward.clone());
                } else {
                    inv.setItem(13, loot.get(ThreadLocalRandom.current().nextInt(loot.size())).clone());
                }
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
                if (step >= 25) {
                    roll.task.cancel();
                    player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
                    finishRoll(player);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (player.getOpenInventory().getTopInventory().getHolder() instanceof MenuHolder) {
                            player.closeInventory();
                        }
                    }, 30L);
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

        String itemName = prize.hasItemMeta() && prize.getItemMeta().hasDisplayName()
                ? PlainTextComponentSerializer.plainText().serialize(prize.getItemMeta().displayName())
                : prize.getType().name();
        String raw = plugin.getConfig().getString("messages.prefix", "") + plugin.getConfig().getString("messages.won-item", "");
        player.sendMessage(plugin.color(raw.replace("%item%", itemName).replace("%amount%", String.valueOf(prize.getAmount()))));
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
        if ("EDITOR".equals(holder.type)) return; // В редакторе можно свободно складывать лут

        event.setCancelled(true);
        if (!"PREVIEW".equals(holder.type) || !(event.getWhoClicked() instanceof Player player)) return;
        if (event.getRawSlot() != 40) return;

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
                player.sendMessage(plugin.color(raw.replace("%cost%", String.valueOf(cost))));
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                return;
            }
            player.setLevel(player.getLevel() - cost);
            startRoll(player, caseId);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof MenuHolder holder && !"EDITOR".equals(holder.type)) {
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
            List<ItemStack> items = new ArrayList<>();
            for (ItemStack item : event.getInventory().getContents()) {
                if (item != null && item.getType() != Material.AIR) items.add(item.clone());
            }
            storage.setLoot(holder.caseId, items);
            player.sendMessage(plugin.color("&aЛут для кейса &e" + holder.caseId + " &aсохранён (" + items.size() + " шт.)!"));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        finishRoll(event.getPlayer());
    }
}


package ru.magmaworld.expcases;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public class CoinCaseListener implements Listener {

    private final MagmaExpCasesPlugin plugin;
    private final CoinCaseManager manager;

    public CoinCaseListener(MagmaExpCasesPlugin plugin, CoinCaseManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (manager.getStorage().isBoundBlock(block.getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.color("&#E100FFЭтот блок привязан к кейсам за монетки. Используйте /coincase unbind."));
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Block clicked = event.getClickedBlock();
        if (clicked == null) return;

        Location loc = clicked.getLocation();
        if (!manager.getStorage().isBoundBlock(loc)) return;

        Action action = event.getAction();
        if (action == Action.RIGHT_CLICK_BLOCK || action == Action.LEFT_CLICK_BLOCK) {
            event.setCancelled(true);
            manager.openMainMenu(event.getPlayer());
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof CoinCaseManager.CoinMenuHolder holder)) return;

        CoinCaseManager.MenuType type = holder.getType();
        if (type == CoinCaseManager.MenuType.ROLLING) {
            event.setCancelled(true);
            return;
        }

        String caseId = holder.getCaseId();

        if (type == CoinCaseManager.MenuType.MAIN) {
            event.setCancelled(true);
            if (event.getClickedInventory() != top) return;

            String clickedId = getCaseIdBySlot(event.getSlot());
            if (clickedId == null) return;

            if (event.isRightClick()) {
                manager.openViewLootMenu(player, clickedId);
            } else if (event.isLeftClick()) {
                manager.buyAndOpenCase(player, clickedId);
            }
            return;
        }

        if (type == CoinCaseManager.MenuType.VIEW_LOOT) {
            event.setCancelled(true);
            if (event.getClickedInventory() == top && event.getSlot() == 49) {
                manager.openMainMenu(player);
            }
            return;
        }

        if (type == CoinCaseManager.MenuType.EDIT_LOOT) {
            CoinCaseStorage.CoinCaseData data = manager.getStorage().getCase(caseId);
            if (data == null) {
                event.setCancelled(true);
                return;
            }

            int rawSlot = event.getRawSlot();
            if (rawSlot < top.getSize()) {
                event.setCancelled(true);

                List<CoinCaseStorage.LootEntry> loot = data.getLoot();
                if (rawSlot < 45 && rawSlot < loot.size()) {
                    CoinCaseStorage.LootEntry entry = loot.get(rawSlot);
                    ClickType click = event.getClick();

                    if (click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT) {
                        ItemStack removed = entry.getItem().clone();
                        loot.remove(rawSlot);
                        manager.saveAll();
                        player.getInventory().addItem(removed);
                        manager.openEditLootMenu(player, caseId);
                        return;
                    }

                    if (event.isRightClick()) {
                        entry.setWeight(entry.getWeight() + 5);
                        manager.saveAll();
                        manager.openEditLootMenu(player, caseId);
                        return;
                    }

                    if (event.isLeftClick()) {
                        entry.setWeight(Math.max(1, entry.getWeight() - 5));
                        manager.saveAll();
                        manager.openEditLootMenu(player, caseId);
                    }
                }
            } else {
                event.setCancelled(true);
                ItemStack cursor = event.getCurrentItem();
                if (cursor == null || cursor.getType().isAir() || cursor.getType() == Material.AIR) return;
                if (data.getLoot().size() >= 45) {
                    player.sendMessage(plugin.color("&#E100FFДостигнут лимит предметов (45)."));
                    return;
                }

                ItemStack toAdd = cursor.clone();
                cursor.setAmount(0);
                data.getLoot().add(new CoinCaseStorage.LootEntry(toAdd, 10));
                manager.saveAll();
                manager.openEditLootMenu(player, caseId);
            }
        }
    }

    private String getCaseIdBySlot(int slot) {
        return switch (slot) {
            case 10 -> "base";
            case 11 -> "tools";
            case 12 -> "armor";
            case 13 -> "books";
            case 14 -> "eggs";
            case 15 -> "raid";
            case 16 -> "spawners";
            default -> null;
        };
    }
}

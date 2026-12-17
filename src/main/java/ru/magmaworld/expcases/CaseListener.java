package ru.magmaworld.expcases;

import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public class CaseListener implements Listener {

    private final MagmaExpCasesPlugin plugin;
    private final CaseStorage storage;
    private final CaseGuiManager guiManager;

    public CaseListener(MagmaExpCasesPlugin plugin, CaseStorage storage, CaseGuiManager guiManager) {
        this.plugin = plugin;
        this.storage = storage;
        this.guiManager = guiManager;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItemInMainHand();
        String keyCaseId = storage.getPhysicalKeyCaseId(item);

        if (event.getAction() != Action.RIGHT_CLICK_BLOCK && event.getAction() != Action.LEFT_CLICK_BLOCK) {
            if (keyCaseId != null) event.setCancelled(true);
            return;
        }

        Block block = event.getClickedBlock();
        if (block == null) return;
        String blockCaseId = storage.getCaseAtBlock(block.getLocation());

        if (blockCaseId == null) {
            if (keyCaseId != null) event.setCancelled(true);
            return;
        }

        // Игрок нажал по блоку кейса на спавне
        event.setCancelled(true);

        if (keyCaseId != null) {
            if (!keyCaseId.equals(blockCaseId)) {
                player.sendMessage(plugin.msg("wrong-key"));
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                return;
            }
            item.setAmount(item.getAmount() - 1);
            guiManager.startRoll(player, blockCaseId);
        } else {
            guiManager.openPreview(player, blockCaseId);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onKeyPlace(BlockPlaceEvent event) {
        if (storage.getPhysicalKeyCaseId(event.getItemInHand()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCaseBreak(BlockBreakEvent event) {
        if (storage.getCaseAtBlock(event.getBlock().getLocation()) != null) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.color("&cСначала удалите привязку кейса командой &e/expcase delblock&c!"));
        }
    }
}

package ru.magmaworld.expcases;

import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.*;

public class CaseCommand implements CommandExecutor, TabCompleter {

    private final MagmaExpCasesPlugin plugin;
    private final CaseStorage storage;
    private final CaseGuiManager guiManager;

    public CaseCommand(MagmaExpCasesPlugin plugin, CaseStorage storage, CaseGuiManager guiManager) {
        this.plugin = plugin;
        this.storage = storage;
        this.guiManager = guiManager;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            sender.sendMessage(plugin.color("&6&lMagmaExpCases &8— &fКоманды:"));
            sender.sendMessage(plugin.color("&e/expcase setblock <кейс> &7— привязать кейс к блоку под прицелом"));
            sender.sendMessage(plugin.color("&e/expcase delblock &7— удалить кейс с блока под прицелом"));
            sender.sendMessage(plugin.color("&e/expcase editor <кейс> &7— открыть редактор лута в меню"));
            sender.sendMessage(plugin.color("&e/expcase give <ник> <кейс> <кол-во> &7— выдать виртуальные кейсы"));
            sender.sendMessage(plugin.color("&e/expcase take <ник> <кейс> <кол-во> &7— забрать виртуальные кейсы"));
            sender.sendMessage(plugin.color("&e/expcase givekey <ник> <кейс> <кол-во> &7— выдать физический ключ"));
            sender.sendMessage(plugin.color("&e/expcase reload &7— перезагрузить конфиг"));
            return true;
        }

        String sub = args[0].toLowerCase();

        if (sub.equals("reload")) {
            plugin.reloadConfig();
            storage.load();
            sender.sendMessage(plugin.msg("reload"));
            return true;
        }

        if (sub.equals("setblock")) {
            if (!(sender instanceof Player player)) return true;
            if (args.length < 2 || !isValidCase(args[1])) {
                player.sendMessage(plugin.color("&cУкажите кейс: resources, tools, talismans, armor, weapon"));
                return true;
            }
            Block target = player.getTargetBlockExact(6);
            if (target == null) {
                player.sendMessage(plugin.color("&cПосмотрите на блок (не дальше 6 блоков)!"));
                return true;
            }
            storage.setCaseBlock(target.getLocation(), args[1].toLowerCase());
            String msg = plugin.getConfig().getString("messages.prefix", "") + plugin.getConfig().getString("messages.case-bound", "");
            player.sendMessage(plugin.color(msg.replace("%case%", args[1].toLowerCase())));
            return true;
        }

        if (sub.equals("delblock")) {
            if (!(sender instanceof Player player)) return true;
            Block target = player.getTargetBlockExact(6);
            if (target != null && storage.removeCaseBlock(target.getLocation())) {
                player.sendMessage(plugin.msg("case-unbound"));
            } else {
                player.sendMessage(plugin.color("&cНа этом блоке нет привязанного кейса."));
            }
            return true;
        }
              if (sub.equals("editor")) {
            if (!(sender instanceof Player player)) return true;
            if (args.length < 2 || !isValidCase(args[1])) {
                player.sendMessage(plugin.color("&cУкажите кейс: resources, tools, talismans, armor, weapon"));
                return true;
            }
            guiManager.openEditor(player, args[1].toLowerCase());
            return true;
        }

        if (sub.equals("give") || sub.equals("take") || sub.equals("givekey")) {
            if (args.length < 4) {
                sender.sendMessage(plugin.color("&cИспользование: /expcase " + sub + " <ник> <кейс> <кол-во>"));
                return true;
            }
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(plugin.color("&cИгрок не в сети!"));
                return true;
            }
            String caseId = args[2].toLowerCase();
            if (!isValidCase(caseId)) {
                sender.sendMessage(plugin.color("&cНеверный ID кейса!"));
                return true;
            }
            int amount;
            try {
                amount = Integer.parseInt(args[3]);
                if (amount <= 0) throw new NumberFormatException();
            } catch (NumberFormatException e) {
                sender.sendMessage(plugin.color("&cУкажите положительное число!"));
                return true;
            }

            if (sub.equals("give")) {
                storage.addVirtualKeys(target.getUniqueId(), caseId, amount);
                sender.sendMessage(plugin.color("&aВыдано &e" + amount + " &aвиртуальных кейсов &e" + caseId + " &aигроку &f" + target.getName()));
            } else if (sub.equals("take")) {
                int current = storage.getVirtualKeys(target.getUniqueId(), caseId);
                storage.setVirtualKeys(target.getUniqueId(), caseId, current - amount);
                sender.sendMessage(plugin.color("&cЗабрано &e" + amount + " &cкейсов &e" + caseId + " &cу игрока &f" + target.getName()));
            } else {
                ItemStack key = storage.createPhysicalKey(caseId, amount);
                HashMap<Integer, ItemStack> left = target.getInventory().addItem(key);
                for (ItemStack drop : left.values()) {
                    target.getWorld().dropItemNaturally(target.getLocation(), drop);
                }
                sender.sendMessage(plugin.color("&aВыдано &e" + amount + " &aфизических ключей &e" + caseId + " &aигроку &f" + target.getName()));
            }
            return true;
        }

        return true;
    }

    private boolean isValidCase(String id) {
        return plugin.getConfig().isConfigurationSection("cases." + id.toLowerCase());
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) {
            return List.of("setblock", "delblock", "editor", "give", "take", "givekey", "reload");
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("setblock") || args[0].equalsIgnoreCase("editor"))) {
            return List.of("resources", "tools", "talismans", "armor", "weapon");
        }
        if (args.length == 3 && (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("take") || args[0].equalsIgnoreCase("givekey"))) {
            return List.of("resources", "tools", "talismans", "armor", "weapon");
        }
        return Collections.emptyList();
    }
                  }

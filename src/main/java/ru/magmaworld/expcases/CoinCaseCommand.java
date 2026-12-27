package ru.magmaworld.expcases;

import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CoinCaseCommand implements CommandExecutor, TabCompleter {

    private static final List<String> CASE_IDS = List.of(
            "base", "tools", "armor", "books", "eggs", "raid", "spawners"
    );

    private final MagmaExpCasesPlugin plugin;
    private final CoinCaseManager manager;

    public CoinCaseCommand(MagmaExpCasesPlugin plugin, CoinCaseManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Команда доступна только игрокам.");
            return true;
        }

        if (args.length == 0) {
            manager.openMainMenu(player);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);

        switch (sub) {
            case "menu" -> {
                manager.openMainMenu(player);
                return true;
            }
            case "bind" -> {
                if (!player.hasPermission("magmaexpcases.admin")) {
                    player.sendMessage(plugin.color("&#E100FFНедостаточно прав."));
                    return true;
                }
                Block target = player.getTargetBlockExact(6);
                if (target == null || target.getType().isAir()) {
                    player.sendMessage(plugin.color("&#E100FFНаведитесь на блок в радиусе 6 блоков."));
                    return true;
                }
                manager.bindBlock(target.getLocation());
                player.sendMessage(plugin.color("&#C800FFБлок привязан к кейсам за монетки, голограмма создана."));
                return true;
            }
            case "unbind" -> {
                if (!player.hasPermission("magmaexpcases.admin")) {
                    player.sendMessage(plugin.color("&#E100FFНедостаточно прав."));
                    return true;
                }
                Block target = player.getTargetBlockExact(6);
                if (target == null || !manager.getStorage().isBoundBlock(target.getLocation())) {
                    player.sendMessage(plugin.color("&#E100FFНаведитесь на привязанный блок кейсов."));
                    return true;
                }
                manager.unbindBlock(target.getLocation());
                player.sendMessage(plugin.color("&#C800FFПривязка блока снята, голограмма удалена."));
                return true;
            }
            case "loot" -> {
                if (!player.hasPermission("magmaexpcases.admin")) {
                    player.sendMessage(plugin.color("&#E100FFНедостаточно прав."));
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage(plugin.color("&#E100FFИспользование: /coincase loot <base|tools|armor|books|eggs|raid|spawners>"));
                    return true;
                }
                String caseId = args[1].toLowerCase(Locale.ROOT);
                if (manager.getStorage().getCase(caseId) == null) {
                    player.sendMessage(plugin.color("&#E100FFНеизвестный кейс: §f" + caseId));
                    return true;
                }
                manager.openEditLootMenu(player, caseId);
                return true;
            }
            case "reload" -> {
                if (!player.hasPermission("magmaexpcases.admin")) {
                    player.sendMessage(plugin.color("&#E100FFНедостаточно прав."));
                    return true;
                }
                plugin.reloadConfig();
                manager.getStorage().load();
                manager.respawnAllHolograms();
                player.sendMessage(plugin.color("&#C800FFКонфиг и голограммы кейсов перезагружены."));
                return true;
            }
            default -> {
                player.sendMessage(plugin.color("&#E100FFКоманды: /coincase [menu|bind|unbind|loot <кейс>|reload]"));
                return true;
            }
        }
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) {
            return filter(List.of("menu", "bind", "unbind", "loot", "reload"), args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("loot")) {
            return filter(CASE_IDS, args[1]);
        }
        return List.of();
    }

    private List<String> filter(List<String> options, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String opt : options) {
            if (opt.startsWith(lower)) {
                out.add(opt);
            }
        }
        return out;
    }
}

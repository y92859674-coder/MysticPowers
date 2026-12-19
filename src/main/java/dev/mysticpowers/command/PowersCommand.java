package dev.mysticpowers.command;

import dev.mysticpowers.MysticPowersPlugin;
import dev.mysticpowers.ability.Ability;
import dev.mysticpowers.util.Messages;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** The single root command /powers with sub-commands, tab completion and usage hints. */
public final class PowersCommand implements TabExecutor {

    private static final String PERM_USE = "mysticpowers.use";
    private static final String PERM_GIVE = "mysticpowers.admin.give";
    private static final String PERM_REMOVE = "mysticpowers.admin.remove";
    private static final String PERM_RELOAD = "mysticpowers.admin.reload";

    private static final List<String> SUBCOMMANDS =
            List.of("help", "list", "select", "use", "give", "remove", "reload", "info");

    private final MysticPowersPlugin plugin;

    public PowersCommand(MysticPowersPlugin plugin) {
        this.plugin = plugin;
    }

    private static String permissionFor(String sub) {
        return switch (sub) {
            case "give" -> PERM_GIVE;
            case "remove" -> PERM_REMOVE;
            case "reload" -> PERM_RELOAD;
            case "help", "list", "select", "use", "info" -> PERM_USE;
            default -> null;
        };
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!sender.hasPermission(PERM_USE)) {
                plugin.messages().send(sender, "no-permission");
            } else if (sender instanceof Player player) {
                plugin.gui().open(player);
            } else {
                listAll(sender);
            }
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        String permission = permissionFor(sub);
        if (permission == null) {
            help(sender);
            return true;
        }
        if (!sender.hasPermission(permission)) {
            plugin.messages().send(sender, "no-permission");
            return true;
        }

        switch (sub) {
            case "help" -> help(sender);
            case "list" -> list(sender);
            case "select" -> select(sender, args);
            case "use" -> use(sender, args);
            case "give" -> give(sender, args);
            case "remove" -> remove(sender, args);
            case "reload" -> reload(sender);
            case "info" -> info(sender);
            default -> help(sender);
        }
        return true;
    }

    // ---------------------------------------------------------------- sub-commands

    private void help(CommandSender sender) {
        plugin.messages().send(sender, "help-header");
        helpLine(sender, PERM_USE, "/powers", "menu");
        helpLine(sender, PERM_USE, "/powers list", "list");
        helpLine(sender, PERM_USE, "/powers select <ability>", "select");
        helpLine(sender, PERM_USE, "/powers use <ability>", "use");
        helpLine(sender, PERM_GIVE, "/powers give <player> <ability>", "give");
        helpLine(sender, PERM_REMOVE, "/powers remove <player> <ability>", "remove");
        helpLine(sender, PERM_RELOAD, "/powers reload", "reload");
        helpLine(sender, PERM_USE, "/powers info", "info");
    }

    private void helpLine(CommandSender sender, String permission, String usage, String key) {
        if (!sender.hasPermission(permission)) {
            return;
        }
        String description = plugin.getConfig().getString("messages.help-desc." + key, "");
        plugin.messages().send(sender, "help-line",
                Messages.text("usage", usage),
                Messages.text("description", description));
    }

    private void list(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            listAll(sender);
            return;
        }
        UUID id = player.getUniqueId();
        String selected = plugin.playerData().selected(id);
        boolean any = false;
        for (Ability ability : plugin.abilities().all()) {
            if (!ability.isEnabled() || !plugin.playerData().owns(id, ability.id())) {
                continue;
            }
            if (!any) {
                plugin.messages().send(player, "list-header");
                any = true;
            }
            String status = ability.id().equals(selected) ? "status-selected" : "status-owned";
            plugin.messages().send(player, "list-entry",
                    Messages.component("ability", ability.displayName()),
                    Messages.component("status", plugin.messages().get(status)));
        }
        if (!any) {
            plugin.messages().send(player, "list-empty");
        }
    }

    /** Console view: every registered ability and whether it is enabled. */
    private void listAll(CommandSender sender) {
        plugin.messages().send(sender, "list-header");
        for (Ability ability : plugin.abilities().all()) {
            String status = ability.isEnabled() ? "status-enabled" : "status-disabled";
            plugin.messages().send(sender, "list-entry",
                    Messages.component("ability", ability.displayName()),
                    Messages.component("status", plugin.messages().get(status)));
        }
    }

    private void select(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.messages().send(sender, "player-only");
            return;
        }
        if (args.length != 2) {
            usage(sender, "/powers select <ability>");
            return;
        }
        Ability ability = findAbility(sender, args[1]);
        if (ability == null) {
            return;
        }
        if (!plugin.playerData().select(player.getUniqueId(), ability.id())) {
            plugin.messages().send(sender, "not-owned", Messages.component("ability", ability.displayName()));
            return;
        }
        plugin.messages().send(sender, "ability-selected", Messages.component("ability", ability.displayName()));
    }

    private void use(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.messages().send(sender, "player-only");
            return;
        }
        if (args.length != 2) {
            usage(sender, "/powers use <ability>");
            return;
        }
        Ability ability = findAbility(sender, args[1]);
        if (ability != null) {
            plugin.abilities().handle(player, ability);
        }
    }

    private void give(CommandSender sender, String[] args) {
        if (args.length != 3) {
            usage(sender, "/powers give <player> <ability>");
            return;
        }
        Player target = findPlayer(sender, args[1]);
        Ability ability = target == null ? null : findAbility(sender, args[2]);
        if (target == null || ability == null) {
            return;
        }
        if (plugin.playerData().grant(target.getUniqueId(), ability.id())) {
            plugin.messages().send(sender, "ability-given",
                    Messages.component("ability", ability.displayName()),
                    Messages.text("player", target.getName()));
            if (!target.equals(sender)) {
                plugin.messages().send(target, "ability-received",
                        Messages.component("ability", ability.displayName()));
            }
        } else {
            plugin.messages().send(sender, "already-owned",
                    Messages.component("ability", ability.displayName()),
                    Messages.text("player", target.getName()));
        }
    }

    private void remove(CommandSender sender, String[] args) {
        if (args.length != 3) {
            usage(sender, "/powers remove <player> <ability>");
            return;
        }
        Player target = findPlayer(sender, args[1]);
        Ability ability = target == null ? null : findAbility(sender, args[2]);
        if (target == null || ability == null) {
            return;
        }
        if (plugin.playerData().revoke(target.getUniqueId(), ability.id())) {
            ability.cleanup(target);
            plugin.messages().send(sender, "ability-removed",
                    Messages.component("ability", ability.displayName()),
                    Messages.text("player", target.getName()));
            if (!target.equals(sender)) {
                plugin.messages().send(target, "ability-lost",
                        Messages.component("ability", ability.displayName()));
            }
        } else {
            plugin.messages().send(sender, "not-had",
                    Messages.component("ability", ability.displayName()),
                    Messages.text("player", target.getName()));
        }
    }

    private void reload(CommandSender sender) {
        plugin.reloadAll();
        plugin.messages().send(sender, "reloaded");
    }

    private void info(CommandSender sender) {
        long enabled = plugin.abilities().all().stream().filter(Ability::isEnabled).count();
        plugin.messages().send(sender, "info-header");
        infoLine(sender, "Version", plugin.getPluginMeta().getVersion());
        infoLine(sender, "Server", plugin.getServer().getName() + " " + plugin.getServer().getMinecraftVersion());
        infoLine(sender, "Abilities", enabled + " enabled / " + plugin.abilities().all().size() + " total");
        if (sender instanceof Player player) {
            String selected = plugin.playerData().selected(player.getUniqueId());
            infoLine(sender, "Selected", selected == null ? "-" : selected);
        }
    }

    private void infoLine(CommandSender sender, String key, String value) {
        plugin.messages().send(sender, "info-line", Messages.text("key", key), Messages.text("value", value));
    }

    // ---------------------------------------------------------------- helpers

    private void usage(CommandSender sender, String usage) {
        plugin.messages().send(sender, "usage", Messages.text("usage", usage));
    }

    private Ability findAbility(CommandSender sender, String input) {
        Ability ability = plugin.abilities().get(input);
        if (ability == null) {
            plugin.messages().send(sender, "unknown-ability", Messages.text("input", input));
        }
        return ability;
    }

    private Player findPlayer(CommandSender sender, String input) {
        Player player = plugin.getServer().getPlayerExact(input);
        if (player == null) {
            plugin.messages().send(sender, "unknown-player", Messages.text("input", input));
        }
        return player;
    }

    // ---------------------------------------------------------------- tab completion

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();

        if (args.length == 1) {
            for (String sub : SUBCOMMANDS) {
                if (sender.hasPermission(permissionFor(sub))) {
                    options.add(sub);
                }
            }
        } else if (args.length == 2) {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "give" -> {
                    if (sender.hasPermission(PERM_GIVE)) {
                        addOnlinePlayers(options);
                    }
                }
                case "remove" -> {
                    if (sender.hasPermission(PERM_REMOVE)) {
                        addOnlinePlayers(options);
                    }
                }
                case "use", "select" -> {
                    if (sender instanceof Player player && sender.hasPermission(PERM_USE)) {
                        addOwned(options, player.getUniqueId());
                    }
                }
                default -> { }
            }
        } else if (args.length == 3) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("give") && sender.hasPermission(PERM_GIVE)) {
                options.addAll(plugin.abilities().ids());
            } else if (sub.equals("remove") && sender.hasPermission(PERM_REMOVE)) {
                Player target = plugin.getServer().getPlayerExact(args[1]);
                if (target != null) {
                    addOwned(options, target.getUniqueId());
                } else {
                    options.addAll(plugin.abilities().ids());
                }
            }
        }

        List<String> matches = StringUtil.copyPartialMatches(args[args.length - 1], options, new ArrayList<>());
        Collections.sort(matches);
        return matches;
    }

    private void addOnlinePlayers(List<String> options) {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            options.add(player.getName());
        }
    }

    private void addOwned(List<String> options, UUID player) {
        Set<String> owned = plugin.playerData().owned(player);
        for (String id : owned) {
            if (plugin.abilities().get(id) != null) {
                options.add(id);
            }
        }
    }
}

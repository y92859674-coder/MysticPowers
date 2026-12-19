package dev.mysticpowers.listener;

import dev.mysticpowers.MysticPowersPlugin;
import dev.mysticpowers.ability.Ability;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;

/** Triggers abilities and cleans up player state on quit, death and world change. */
public final class AbilityListener implements Listener {

    private final MysticPowersPlugin plugin;

    public AbilityListener(MysticPowersPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        if (!plugin.getConfig().getBoolean("settings.trigger.swap-hands", true)) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.hasPermission("mysticpowers.use")) {
            return;
        }
        if (plugin.getConfig().getBoolean("settings.trigger.require-sneak", false) && !player.isSneaking()) {
            return;
        }
        String selected = plugin.playerData().selected(player.getUniqueId());
        if (selected == null) {
            return;
        }
        Ability ability = plugin.abilities().get(selected);
        if (ability == null) {
            return;
        }
        event.setCancelled(true);
        plugin.abilities().handle(player, ability);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        plugin.playerData().ensure(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.abilities().cleanup(event.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        plugin.abilities().cleanup(event.getPlayer());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        plugin.abilities().cleanup(event.getPlayer());
    }
}

package dev.mysticpowers.gui;

import dev.mysticpowers.MysticPowersPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

/** Opens the abilities menu and keeps players from taking items out of it. */
public final class GuiManager implements Listener {

    private final MysticPowersPlugin plugin;

    public GuiManager(MysticPowersPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        player.openInventory(new PowersMenu(plugin, player).getInventory());
    }

    /** Closes every open menu (plugin disable). */
    public void closeAll() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof PowersMenu) {
                player.closeInventory();
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof PowersMenu menu)) {
            return;
        }
        // Cancel everything while the menu is open (also shift-clicks from the player inventory).
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || !top.equals(event.getClickedInventory())) {
            return;
        }
        menu.handleClick(player, event.getRawSlot(), event.getClick());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof PowersMenu) {
            event.setCancelled(true);
        }
    }
}

package dev.mysticpowers.gui;

import dev.mysticpowers.MysticPowersPlugin;
import dev.mysticpowers.ability.Ability;
import dev.mysticpowers.util.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The abilities menu. Layout: top and bottom rows are border, abilities sit in columns 1-7 of the
 * rows in between (centered), and the bottom row holds previous / close / next. The inventory
 * holder is this class, so clicks are recognised without comparing titles.
 */
public final class PowersMenu implements InventoryHolder {

    private static final int COLUMNS = 7;

    private final MysticPowersPlugin plugin;
    private final Player viewer;
    private final Inventory inventory;
    private final Map<Integer, String> abilitySlots = new HashMap<>();
    private final int size;
    private final int capacity;
    private final int closeSlot;
    private final int prevSlot;
    private final int nextSlot;
    private int page;
    private int pages = 1;

    public PowersMenu(MysticPowersPlugin plugin, Player viewer) {
        this.plugin = plugin;
        this.viewer = viewer;
        int rows = Math.max(3, Math.min(6, plugin.getConfig().getInt("gui.rows", 3)));
        this.size = rows * 9;
        this.capacity = COLUMNS * (rows - 2);
        this.closeSlot = size - 5;
        this.prevSlot = size - 6;
        this.nextSlot = size - 4;
        this.inventory = plugin.getServer().createInventory(this, size,
                plugin.messages().parse(plugin.getConfig().getString("gui.title", "Mystic Powers")));
        render();
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    // ---------------------------------------------------------------- rendering

    /** Rebuilds every slot. Cooldown values are a snapshot taken at this moment. */
    private void render() {
        abilitySlots.clear();
        inventory.clear();

        ItemStack filler = fillerItem();
        if (filler != null) {
            for (int slot = 0; slot < size; slot++) {
                inventory.setItem(slot, filler);
            }
        }

        List<Ability> visible = visibleAbilities();
        pages = Math.max(1, (visible.size() + capacity - 1) / capacity);
        page = Math.max(0, Math.min(page, pages - 1));

        int index = page * capacity;
        int end = Math.min(visible.size(), index + capacity);
        int row = 1;
        while (index < end) {
            int inRow = Math.min(COLUMNS, end - index);
            int startColumn = 1 + (COLUMNS - inRow) / 2;
            for (int i = 0; i < inRow; i++) {
                Ability ability = visible.get(index++);
                int slot = row * 9 + startColumn + i;
                inventory.setItem(slot, abilityItem(ability));
                abilitySlots.put(slot, ability.id());
            }
            row++;
        }

        inventory.setItem(closeSlot, item(Material.BARRIER, text("close-name"), List.of(), false));
        TagResolver[] pageInfo = {
                Messages.text("page", String.valueOf(page + 1)),
                Messages.text("pages", String.valueOf(pages))};
        if (page > 0) {
            inventory.setItem(prevSlot, item(Material.ARROW, text("prev-name"), List.of(text("page-lore", pageInfo)), false));
        }
        if (page < pages - 1) {
            inventory.setItem(nextSlot, item(Material.ARROW, text("next-name"), List.of(text("page-lore", pageInfo)), false));
        }
    }

    private List<Ability> visibleAbilities() {
        boolean showLocked = plugin.getConfig().getBoolean("gui.show-locked", true);
        UUID id = viewer.getUniqueId();
        List<Ability> list = new ArrayList<>();
        for (Ability ability : plugin.abilities().all()) {
            if (!ability.isEnabled()) {
                continue;
            }
            if (showLocked || plugin.playerData().owns(id, ability.id())) {
                list.add(ability);
            }
        }
        return list;
    }

    private ItemStack fillerItem() {
        Material material = Material.matchMaterial(plugin.getConfig().getString("gui.filler-material", "GRAY_STAINED_GLASS_PANE"));
        if (material == null || material.isAir() || !material.isItem()) {
            return null;
        }
        return item(material, Component.text(" "), List.of(), false);
    }

    private ItemStack abilityItem(Ability ability) {
        UUID id = viewer.getUniqueId();
        boolean owned = plugin.playerData().owns(id, ability.id());
        boolean selected = owned && ability.id().equals(plugin.playerData().selected(id));

        Material material = owned ? ability.icon() : lockedMaterial();
        List<Component> lore = new ArrayList<>(ability.description());
        lore.add(Component.empty());
        lore.add(text("cooldown-line", Messages.text("time", seconds(ability.cooldownMillis()))));
        lore.add(text("status-line", Messages.component("status", status(ability, owned))));
        if (selected) {
            lore.add(text("selected-line"));
        }
        lore.add(Component.empty());
        lore.add(text(owned ? "hint-owned" : "hint-locked"));

        boolean glow = selected && plugin.getConfig().getBoolean("gui.selected-glow", true);
        return item(material, ability.displayName(), lore, glow);
    }

    private Component status(Ability ability, boolean owned) {
        if (!owned) {
            return text("status-locked");
        }
        if (!viewer.hasPermission(ability.permission())) {
            return text("status-no-permission");
        }
        long left = plugin.cooldowns().remaining(viewer.getUniqueId(), ability.id());
        if (left > 0L) {
            return text("status-cooling", Messages.text("time", seconds(left)));
        }
        return text("status-ready");
    }

    private Material lockedMaterial() {
        Material material = Material.matchMaterial(plugin.getConfig().getString("gui.locked-material", "GRAY_DYE"));
        return material != null && material.isItem() && !material.isAir() ? material : Material.GRAY_DYE;
    }

    private ItemStack item(Material material, Component name, List<Component> lore, boolean glow) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return stack;
        }
        meta.displayName(noItalic(name));
        if (!lore.isEmpty()) {
            List<Component> lines = new ArrayList<>(lore.size());
            for (Component line : lore) {
                lines.add(noItalic(line));
            }
            meta.lore(lines);
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        if (glow) {
            meta.setEnchantmentGlintOverride(true);
        }
        stack.setItemMeta(meta);
        return stack;
    }

    private static Component noItalic(Component component) {
        return component.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private Component text(String key, TagResolver... resolvers) {
        String raw = plugin.getConfig().getString("gui.text." + key, "<red>missing gui.text." + key);
        return plugin.messages().parse(raw, resolvers);
    }

    private static String seconds(long millis) {
        return String.format(Locale.ROOT, "%.1f", millis / 1000.0);
    }

    // ---------------------------------------------------------------- clicks

    /** Handles a click on a slot of this menu's own (top) inventory. */
    public void handleClick(Player player, int slot, ClickType click) {
        if (slot == closeSlot) {
            clickSound(player);
            closeNextTick(player, null);
            return;
        }
        if (slot == prevSlot && page > 0) {
            page--;
            clickSound(player);
            render();
            return;
        }
        if (slot == nextSlot && page < pages - 1) {
            page++;
            clickSound(player);
            render();
            return;
        }

        String abilityId = abilitySlots.get(slot);
        Ability ability = abilityId == null ? null : plugin.abilities().get(abilityId);
        if (ability == null) {
            return;
        }
        clickSound(player);

        if (click.isRightClick()) {
            closeNextTick(player, ability);
        } else if (click.isLeftClick()) {
            select(player, ability);
        }
    }

    private void select(Player player, Ability ability) {
        if (!plugin.playerData().select(player.getUniqueId(), ability.id())) {
            plugin.messages().send(player, "not-owned", Messages.component("ability", ability.displayName()));
            return;
        }
        plugin.messages().send(player, "ability-selected", Messages.component("ability", ability.displayName()));
        render();
    }

    /** Closes the menu after the click event finishes, then optionally activates an ability. */
    private void closeNextTick(Player player, Ability toActivate) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            player.closeInventory();
            if (toActivate != null) {
                plugin.abilities().handle(player, toActivate);
            }
        });
    }

    private void clickSound(Player player) {
        String key = plugin.getConfig().getString("gui.click-sound", "ui.button.click");
        if (key == null || key.isBlank() || key.equalsIgnoreCase("none")) {
            return;
        }
        player.playSound(player.getLocation(), key.toLowerCase(Locale.ROOT), SoundCategory.MASTER, 0.6f, 1.2f);
    }
}

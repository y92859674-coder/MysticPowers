package dev.mysticpowers.manager;

import dev.mysticpowers.MysticPowersPlugin;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Owned and selected abilities per player, stored in data.yml. Reads/writes of the map happen
 * on the main thread; the file is written asynchronously from an immutable snapshot string.
 */
public final class PlayerDataManager {

    private static final class PlayerData {
        final Set<String> owned = new LinkedHashSet<>();
        String selected;
    }

    private final MysticPowersPlugin plugin;
    private final Map<UUID, PlayerData> data = new HashMap<>();
    private final Object fileLock = new Object();
    private final File file;
    private volatile boolean dirty;
    private BukkitTask autosave;

    public PlayerDataManager(MysticPowersPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml");
    }

    // ---------------------------------------------------------------- lifecycle

    public void load() {
        data.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection players = yaml.getConfigurationSection("players");
        if (players == null) {
            return;
        }
        for (String key : players.getKeys(false)) {
            UUID id;
            try {
                id = UUID.fromString(key);
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Ignoring invalid UUID in data.yml: " + key);
                continue;
            }
            PlayerData entry = new PlayerData();
            for (String ability : players.getStringList(key + ".owned")) {
                entry.owned.add(ability.toLowerCase(Locale.ROOT));
            }
            String selected = players.getString(key + ".selected");
            if (selected != null && entry.owned.contains(selected.toLowerCase(Locale.ROOT))) {
                entry.selected = selected.toLowerCase(Locale.ROOT);
            }
            data.put(id, entry);
        }
    }

    public void startAutoSave() {
        stopAutoSave();
        long seconds = Math.max(10L, plugin.getConfig().getLong("settings.autosave-seconds", 60L));
        long ticks = seconds * 20L;
        autosave = plugin.getServer().getScheduler().runTaskTimer(plugin, this::saveAsync, ticks, ticks);
    }

    private void stopAutoSave() {
        if (autosave != null) {
            autosave.cancel();
            autosave = null;
        }
    }

    /** Writes pending changes synchronously and stops the autosave task (plugin disable). */
    public void shutdown() {
        stopAutoSave();
        if (dirty) {
            dirty = false;
            write(snapshot());
        }
    }

    // ---------------------------------------------------------------- queries

    /** Makes sure the player has an entry (new players get settings.default-abilities). */
    public void ensure(UUID player) {
        entry(player);
    }

    public boolean owns(UUID player, String abilityId) {
        return entry(player).owned.contains(abilityId);
    }

    public Set<String> owned(UUID player) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(entry(player).owned));
    }

    /** The selected ability id, or null. */
    public String selected(UUID player) {
        return entry(player).selected;
    }

    // ---------------------------------------------------------------- changes

    /** @return true if the ability was newly added. The first ability is auto-selected. */
    public boolean grant(UUID player, String abilityId) {
        PlayerData entry = entry(player);
        if (!entry.owned.add(abilityId)) {
            return false;
        }
        if (entry.selected == null) {
            entry.selected = abilityId;
        }
        dirty = true;
        return true;
    }

    /** @return true if the player had the ability. */
    public boolean revoke(UUID player, String abilityId) {
        PlayerData entry = entry(player);
        if (!entry.owned.remove(abilityId)) {
            return false;
        }
        if (abilityId.equals(entry.selected)) {
            entry.selected = entry.owned.isEmpty() ? null : entry.owned.iterator().next();
        }
        dirty = true;
        return true;
    }

    /** @return false if the player does not own the ability. */
    public boolean select(UUID player, String abilityId) {
        PlayerData entry = entry(player);
        if (!entry.owned.contains(abilityId)) {
            return false;
        }
        if (!abilityId.equals(entry.selected)) {
            entry.selected = abilityId;
            dirty = true;
        }
        return true;
    }

    // ---------------------------------------------------------------- persistence

    private PlayerData entry(UUID player) {
        PlayerData entry = data.get(player);
        if (entry == null) {
            entry = new PlayerData();
            for (String ability : plugin.getConfig().getStringList("settings.default-abilities")) {
                String key = ability.toLowerCase(Locale.ROOT);
                entry.owned.add(key);
                if (entry.selected == null) {
                    entry.selected = key;
                }
            }
            data.put(player, entry);
            dirty = true;
        }
        return entry;
    }

    private void saveAsync() {
        if (!dirty) {
            return;
        }
        String content = snapshot();
        dirty = false;
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> write(content));
    }

    private String snapshot() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, PlayerData> e : data.entrySet()) {
            String base = "players." + e.getKey();
            yaml.set(base + ".owned", new ArrayList<>(e.getValue().owned));
            yaml.set(base + ".selected", e.getValue().selected);
        }
        return yaml.saveToString();
    }

    private void write(String content) {
        synchronized (fileLock) {
            try {
                Path target = file.toPath();
                Files.createDirectories(target.toAbsolutePath().getParent());
                Path temp = target.resolveSibling("data.yml.tmp");
                Files.writeString(temp, content, StandardCharsets.UTF_8);
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                dirty = true;
                plugin.getLogger().log(Level.SEVERE, "Could not save data.yml", e);
            }
        }
    }
}

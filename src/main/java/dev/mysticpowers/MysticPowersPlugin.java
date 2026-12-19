package dev.mysticpowers;

import dev.mysticpowers.command.PowersCommand;
import dev.mysticpowers.effect.ParticleService;
import dev.mysticpowers.gui.GuiManager;
import dev.mysticpowers.listener.AbilityListener;
import dev.mysticpowers.manager.AbilityManager;
import dev.mysticpowers.manager.CooldownManager;
import dev.mysticpowers.manager.PlayerDataManager;
import dev.mysticpowers.util.Messages;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class MysticPowersPlugin extends JavaPlugin {

    /** Bump when config.yml changes in a way that needs admin attention. */
    public static final int CONFIG_VERSION = 1;

    private Messages messages;
    private ParticleService particles;
    private CooldownManager cooldowns;
    private PlayerDataManager playerData;
    private AbilityManager abilities;
    private GuiManager gui;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        checkConfigVersion();

        messages = new Messages(this);
        particles = new ParticleService(this);
        cooldowns = new CooldownManager();
        playerData = new PlayerDataManager(this);
        abilities = new AbilityManager(this);
        gui = new GuiManager(this);

        playerData.load();
        abilities.registerDefaults();

        getServer().getPluginManager().registerEvents(new AbilityListener(this), this);
        getServer().getPluginManager().registerEvents(gui, this);

        PluginCommand command = getCommand("powers");
        if (command != null) {
            PowersCommand handler = new PowersCommand(this);
            command.setExecutor(handler);
            command.setTabCompleter(handler);
        } else {
            getLogger().severe("Command 'powers' is missing from plugin.yml");
        }

        playerData.startAutoSave();
        // Remove expired cooldown entries of players who left (every 5 minutes).
        getServer().getScheduler().runTaskTimer(this, cooldowns::purgeExpired, 6000L, 6000L);

        for (Player player : getServer().getOnlinePlayers()) {
            playerData.ensure(player.getUniqueId());
        }
        getLogger().info("MysticPowers enabled with " + abilities.all().size() + " abilities.");
    }

    @Override
    public void onDisable() {
        if (gui != null) {
            gui.closeAll();
        }
        if (abilities != null) {
            abilities.shutdown();
        }
        if (playerData != null) {
            playerData.shutdown();
        }
        getServer().getScheduler().cancelTasks(this);
    }

    /** Reloads config.yml and everything derived from it. */
    public void reloadAll() {
        reloadConfig();
        checkConfigVersion();
        messages.reload();
        particles.reload();
        abilities.reload();
        playerData.startAutoSave();
    }

    private void checkConfigVersion() {
        int version = getConfig().getInt("config-version", 0);
        if (version != CONFIG_VERSION) {
            getLogger().warning("config.yml has config-version " + version + " but this plugin expects "
                    + CONFIG_VERSION + ". Back it up, delete it and restart to regenerate it; missing keys fall back to defaults.");
        }
    }

    public Messages messages() {
        return messages;
    }

    public ParticleService particles() {
        return particles;
    }

    public CooldownManager cooldowns() {
        return cooldowns;
    }

    public PlayerDataManager playerData() {
        return playerData;
    }

    public AbilityManager abilities() {
        return abilities;
    }

    public GuiManager gui() {
        return gui;
    }
}

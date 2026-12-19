package dev.mysticpowers.ability;

import dev.mysticpowers.MysticPowersPlugin;
import dev.mysticpowers.effect.ParticleSpec;
import dev.mysticpowers.effect.SoundSpec;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;

import java.util.ArrayList;
import java.util.List;

/** Reads the common settings every ability has (name, icon, cooldown, permission...). */
public abstract class AbstractAbility implements Ability {

    protected final MysticPowersPlugin plugin;
    private final String id;

    /** This ability's config section; never null after {@link #reload()}. */
    protected ConfigurationSection section = new MemoryConfiguration();

    private boolean enabled = true;
    private Component displayName;
    private List<Component> description = List.of();
    private Material icon = Material.PAPER;
    private long cooldownMillis;
    private String permission;

    protected AbstractAbility(MysticPowersPlugin plugin, String id) {
        this.plugin = plugin;
        this.id = id;
        this.displayName = Component.text(id);
        this.permission = "mysticpowers.ability." + id;
    }

    @Override
    public final void reload() {
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("abilities." + id);
        if (s == null) {
            s = new MemoryConfiguration();
        }
        this.section = s;

        enabled = s.getBoolean("enabled", true);
        displayName = plugin.messages().parse(s.getString("display-name", id));

        List<Component> lines = new ArrayList<>();
        for (String line : s.getStringList("description")) {
            lines.add(plugin.messages().parse(line));
        }
        description = List.copyOf(lines);

        Material material = Material.matchMaterial(s.getString("icon", "PAPER"));
        icon = material != null && material.isItem() ? material : Material.PAPER;

        cooldownMillis = Math.max(0L, Math.round(s.getDouble("cooldown", 5.0) * 1000.0));
        permission = s.getString("permission", "mysticpowers.ability." + id);

        onReload(s);
    }

    /** Called at the end of {@link #reload()} so subclasses can read their own settings. */
    protected abstract void onReload(ConfigurationSection config);

    protected final SoundSpec sound(String name, String defaultKey, double volume, double pitch) {
        return SoundSpec.from(section.getConfigurationSection("sounds." + name), defaultKey, volume, pitch);
    }

    protected final ParticleSpec particle(String name, String defaultType, List<String> defaultColors, float defaultSize) {
        return plugin.particles().spec(section.getConfigurationSection("particles." + name),
                defaultType, defaultColors, defaultSize);
    }

    @Override
    public final String id() {
        return id;
    }

    @Override
    public final boolean isEnabled() {
        return enabled;
    }

    @Override
    public final Component displayName() {
        return displayName;
    }

    @Override
    public final List<Component> description() {
        return description;
    }

    @Override
    public final Material icon() {
        return icon;
    }

    @Override
    public final long cooldownMillis() {
        return cooldownMillis;
    }

    @Override
    public final String permission() {
        return permission;
    }
}

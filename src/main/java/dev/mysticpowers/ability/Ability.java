package dev.mysticpowers.ability;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/** A power a player can own, select and trigger. */
public interface Ability {

    /** Lowercase unique id, also the config key under "abilities". */
    String id();

    boolean isEnabled();

    Component displayName();

    List<Component> description();

    Material icon();

    long cooldownMillis();

    String permission();

    /** Re-reads this ability's settings from the plugin configuration. */
    void reload();

    /**
     * Runs the ability. Return false if it could not run (no cooldown is applied then);
     * the ability is responsible for telling the player why.
     */
    boolean activate(Player player);

    /** Cancels running tasks/effects for one player (quit, death, world change). */
    void cleanup(Player player);

    /** Cancels everything (plugin disable). */
    void cleanupAll();
}

package dev.mysticpowers.manager;

import dev.mysticpowers.MysticPowersPlugin;
import dev.mysticpowers.ability.Ability;
import dev.mysticpowers.ability.impl.BlinkAbility;
import dev.mysticpowers.ability.impl.DashAbility;
import dev.mysticpowers.ability.impl.EnergyShieldAbility;
import dev.mysticpowers.ability.impl.ShockwaveAbility;
import dev.mysticpowers.ability.impl.SpeedBurstAbility;
import dev.mysticpowers.util.Messages;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Registry of abilities plus the single place where activation rules are enforced. */
public final class AbilityManager {

    public enum Result { SUCCESS, DISABLED, INVALID_STATE, NO_PERMISSION, NOT_OWNED, ON_COOLDOWN, FAILED }

    private final MysticPowersPlugin plugin;
    private final Map<String, Ability> abilities = new LinkedHashMap<>();

    public AbilityManager(MysticPowersPlugin plugin) {
        this.plugin = plugin;
    }

    /** Registers the built-in abilities. Each ability class is added here as it is implemented. */
    public void registerDefaults() {
        DashAbility dash = new DashAbility(plugin);
        register(dash);
        plugin.getServer().getPluginManager().registerEvents(dash, plugin);

        register(new BlinkAbility(plugin));
        register(new ShockwaveAbility(plugin));
        register(new SpeedBurstAbility(plugin));

        EnergyShieldAbility shield = new EnergyShieldAbility(plugin);
        register(shield);
        plugin.getServer().getPluginManager().registerEvents(shield, plugin);
    }

    public void register(Ability ability) {
        ability.reload();
        abilities.put(ability.id(), ability);
    }

    public Ability get(String id) {
        return id == null ? null : abilities.get(id.toLowerCase(Locale.ROOT));
    }

    public Collection<Ability> all() {
        return Collections.unmodifiableCollection(abilities.values());
    }

    public List<String> ids() {
        return new ArrayList<>(abilities.keySet());
    }

    public void reload() {
        for (Ability ability : abilities.values()) {
            ability.reload();
        }
    }

    /** Checks every rule, runs the ability and starts its cooldown on success. */
    public Result activate(Player player, Ability ability) {
        if (!ability.isEnabled()) {
            return Result.DISABLED;
        }
        if (!player.isOnline() || player.isDead() || player.getGameMode() == GameMode.SPECTATOR) {
            return Result.INVALID_STATE;
        }
        if (!player.hasPermission(ability.permission())) {
            return Result.NO_PERMISSION;
        }
        if (!plugin.playerData().owns(player.getUniqueId(), ability.id())) {
            return Result.NOT_OWNED;
        }
        if (plugin.cooldowns().remaining(player.getUniqueId(), ability.id()) > 0L) {
            return Result.ON_COOLDOWN;
        }
        if (!ability.activate(player)) {
            return Result.FAILED;
        }
        plugin.cooldowns().start(player.getUniqueId(), ability.id(), ability.cooldownMillis());
        return Result.SUCCESS;
    }

    /** Same as {@link #activate} but tells the player why it did not work. */
    public Result handle(Player player, Ability ability) {
        Result result = activate(player, ability);
        Messages messages = plugin.messages();
        switch (result) {
            case DISABLED -> messages.send(player, "ability-disabled");
            case INVALID_STATE -> messages.send(player, "invalid-state");
            case NO_PERMISSION -> messages.send(player, "no-permission");
            case NOT_OWNED -> messages.send(player, "not-owned",
                    Messages.component("ability", ability.displayName()));
            case ON_COOLDOWN -> {
                long left = plugin.cooldowns().remaining(player.getUniqueId(), ability.id());
                messages.send(player, "on-cooldown",
                        Messages.component("ability", ability.displayName()),
                        Messages.text("time", String.format(Locale.ROOT, "%.1f", left / 1000.0)));
            }
            default -> { }
        }
        return result;
    }

    /** Stops any running effect of this player (quit, death, world change). */
    public void cleanup(Player player) {
        for (Ability ability : abilities.values()) {
            ability.cleanup(player);
        }
    }

    /** Stops everything (plugin disable). */
    public void shutdown() {
        for (Ability ability : abilities.values()) {
            ability.cleanupAll();
        }
    }
}

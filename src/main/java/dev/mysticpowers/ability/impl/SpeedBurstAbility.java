package dev.mysticpowers.ability.impl;

import dev.mysticpowers.MysticPowersPlugin;
import dev.mysticpowers.ability.AbstractAbility;
import dev.mysticpowers.effect.ParticleService;
import dev.mysticpowers.effect.ParticleSpec;
import dev.mysticpowers.effect.SoundSpec;
import dev.mysticpowers.util.Messages;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Temporary Speed potion effect with a spiral of particles around the player. */
public final class SpeedBurstAbility extends AbstractAbility {

    private final Map<UUID, BurstTask> active = new HashMap<>();

    private int durationTicks = 100;
    private int amplifier = 2;

    private ParticleSpec spiral;
    private ParticleSpec burst;
    private SoundSpec startSound;
    private SoundSpec endSound;

    public SpeedBurstAbility(MysticPowersPlugin plugin) {
        super(plugin, "speed-burst");
    }

    @Override
    protected void onReload(ConfigurationSection config) {
        double seconds = config.getDouble("duration-seconds", 5.0);
        if (!Double.isFinite(seconds)) {
            seconds = 5.0;
        }
        durationTicks = (int) Math.round(Math.max(0.5, Math.min(120.0, seconds)) * 20.0);
        amplifier = Math.max(0, Math.min(9, config.getInt("amplifier", 2)));

        spiral = particle("spiral", "dust", List.of("#00FFFF", "#FFFFFF"), 0.9f);
        burst = particle("burst", "cloud", List.of("#FFFFFF"), 1.0f);
        startSound = sound("start", "entity.firework_rocket.launch", 0.9, 1.4);
        endSound = sound("end", "block.respawn_anchor.deplete", 0.6, 1.6);
    }

    @Override
    public boolean activate(Player player) {
        UUID id = player.getUniqueId();
        if (active.containsKey(id)) {
            plugin.messages().send(player, "already-active", Messages.component("ability", displayName()));
            return false;
        }

        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, durationTicks, amplifier, false, false, true));

        Location base = player.getLocation();
        plugin.particles().burst(burst, base.clone().add(0.0, 0.5, 0.0), 20, 1.2);
        startSound.play(base);

        BurstTask task = new BurstTask(player);
        active.put(id, task);
        task.start();
        return true;
    }

    /** Stops the visuals and removes the speed effect this ability applied. */
    @Override
    public void cleanup(Player player) {
        BurstTask task = active.remove(player.getUniqueId());
        if (task != null) {
            task.cancel();
            player.removePotionEffect(PotionEffectType.SPEED);
        }
    }

    @Override
    public void cleanupAll() {
        for (BurstTask task : new ArrayList<>(active.values())) {
            task.cancel();
            task.player.removePotionEffect(PotionEffectType.SPEED);
        }
        active.clear();
    }

    private final class BurstTask implements Runnable {

        private final Player player;
        private int remaining = durationTicks;
        private double phase;
        private boolean finished;
        private BukkitTask handle;

        BurstTask(Player player) {
            this.player = player;
        }

        void start() {
            handle = plugin.getServer().getScheduler().runTaskTimer(plugin, this, 1L, 1L);
        }

        @Override
        public void run() {
            if (finished) {
                return;
            }
            if (!player.isOnline() || player.isDead() || player.getGameMode() == GameMode.SPECTATOR) {
                cancel();
                active.remove(player.getUniqueId(), this);
                return;
            }

            ParticleService particles = plugin.particles();
            Location base = player.getLocation();
            particles.spiral(spiral, base, 0.8, 1.9, 10, phase);
            particles.spawn(burst, base.clone().add(0.0, 0.1, 0.0), 2, 0.2);
            phase += 0.7;

            remaining--;
            if (remaining <= 0) {
                particles.burst(burst, base.clone().add(0.0, 0.9, 0.0), 16, 1.2);
                endSound.play(base);
                cancel();
                active.remove(player.getUniqueId(), this);
            }
        }

        void cancel() {
            finished = true;
            if (handle != null) {
                handle.cancel();
                handle = null;
            }
        }
    }
}

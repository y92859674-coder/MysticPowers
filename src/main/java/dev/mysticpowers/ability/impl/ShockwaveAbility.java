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
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Expanding energy ring. Targets are collected once on activation; each tick the ring grows and
 * pushes everything it has reached. The task only lives for {@code expand-ticks} ticks.
 */
public final class ShockwaveAbility extends AbstractAbility {

    /** How far above and below the player targets are still affected. */
    private static final double VERTICAL_REACH = 3.0;

    private final Map<UUID, WaveTask> active = new HashMap<>();

    private double radius = 7.0;
    private int expandTicks = 10;
    private double knockback = 1.4;
    private double verticalKnockback = 0.45;
    private double damage = 0.0;
    private boolean affectPlayers = true;
    private boolean affectMobs = true;

    private ParticleSpec ring;
    private ParticleSpec burst;
    private SoundSpec startSound;
    private SoundSpec pulseSound;

    public ShockwaveAbility(MysticPowersPlugin plugin) {
        super(plugin, "shockwave");
    }

    @Override
    protected void onReload(ConfigurationSection config) {
        radius = clamp(config.getDouble("radius", 7.0), 1.0, 32.0);
        expandTicks = (int) Math.round(clamp(config.getInt("expand-ticks", 10), 1, 60));
        knockback = clamp(config.getDouble("knockback-strength", 1.4), 0.0, 3.5);
        verticalKnockback = clamp(config.getDouble("vertical-knockback", 0.45), 0.0, 2.0);
        damage = clamp(config.getDouble("damage", 0.0), 0.0, 1000.0);
        affectPlayers = config.getBoolean("affect-players", true);
        affectMobs = config.getBoolean("affect-mobs", true);

        ring = particle("ring", "dust", List.of("#00FFFF", "#3A7BFF", "#FFFFFF"), 1.3f);
        burst = particle("burst", "firework", List.of("#FFFFFF"), 1.0f);
        startSound = sound("start", "entity.generic.explode", 0.8, 1.6);
        pulseSound = sound("pulse", "block.beacon.power_select", 0.8, 1.5);
    }

    @Override
    public boolean activate(Player player) {
        UUID id = player.getUniqueId();
        if (active.containsKey(id)) {
            plugin.messages().send(player, "already-active", Messages.component("ability", displayName()));
            return false;
        }

        Location center = player.getLocation();
        WaveTask task = new WaveTask(player, center, collectTargets(player, center));
        active.put(id, task);

        ParticleService particles = plugin.particles();
        particles.burst(burst, center.clone().add(0.0, 0.9, 0.0), 30, 2.0);
        startSound.play(center);

        task.start();
        return true;
    }

    private List<LivingEntity> collectTargets(Player source, Location center) {
        Collection<Entity> nearby = center.getWorld().getNearbyEntities(
                center, radius, VERTICAL_REACH, radius, entity -> isValidTarget(source, entity));
        List<LivingEntity> targets = new ArrayList<>(nearby.size());
        for (Entity entity : nearby) {
            if (entity instanceof LivingEntity living) {
                targets.add(living);
            }
        }
        return targets;
    }

    private boolean isValidTarget(Player source, Entity entity) {
        if (!(entity instanceof LivingEntity living) || entity.equals(source) || entity instanceof ArmorStand || living.isDead()) {
            return false;
        }
        if (entity instanceof Player other) {
            return affectPlayers && other.getGameMode() != GameMode.SPECTATOR;
        }
        return affectMobs;
    }

    @Override
    public void cleanup(Player player) {
        WaveTask task = active.remove(player.getUniqueId());
        if (task != null) {
            task.cancel();
        }
    }

    @Override
    public void cleanupAll() {
        for (WaveTask task : new ArrayList<>(active.values())) {
            task.cancel();
        }
        active.clear();
    }

    private static double clamp(double value, double min, double max) {
        if (!Double.isFinite(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    private final class WaveTask implements Runnable {

        private final Player source;
        private final Location center;
        private final List<LivingEntity> targets;
        private final Set<UUID> hit = new HashSet<>();
        private int tick;
        private boolean finished;
        private BukkitTask handle;

        WaveTask(Player source, Location center, List<LivingEntity> targets) {
            this.source = source;
            this.center = center;
            this.targets = targets;
        }

        void start() {
            handle = plugin.getServer().getScheduler().runTaskTimer(plugin, this, 1L, 1L);
        }

        @Override
        public void run() {
            if (finished) {
                return;
            }
            if (!source.isOnline()) {
                cancel();
                active.remove(source.getUniqueId(), this);
                return;
            }

            tick++;
            double current = radius * tick / expandTicks;
            int points = (int) Math.max(12, current * 10);
            ParticleService particles = plugin.particles();
            particles.ring(ring, center.clone().add(0.0, 0.2, 0.0), current, points);
            particles.ring(ring, center.clone().add(0.0, 0.7, 0.0), current * 0.85, points);

            pushTargetsReachedBy(current);

            if (tick >= expandTicks) {
                pulseSound.play(center);
                cancel();
                active.remove(source.getUniqueId(), this);
            }
        }

        private void pushTargetsReachedBy(double current) {
            for (LivingEntity target : targets) {
                if (hit.contains(target.getUniqueId()) || !target.isValid()
                        || !target.getWorld().equals(center.getWorld())) {
                    continue;
                }
                Location at = target.getLocation();
                double dx = at.getX() - center.getX();
                double dz = at.getZ() - center.getZ();
                double distance = Math.sqrt(dx * dx + dz * dz);
                if (distance > current || distance > radius) {
                    continue;
                }
                hit.add(target.getUniqueId());

                Vector push = new Vector(dx, 0.0, dz);
                if (push.lengthSquared() < 1.0E-4) {
                    push = source.getLocation().getDirection().setY(0.0);
                    if (push.lengthSquared() < 1.0E-4) {
                        push = new Vector(1.0, 0.0, 0.0);
                    }
                }
                push.normalize().multiply(knockback).setY(verticalKnockback);

                // damage() applies vanilla knockback too, so set our velocity afterwards.
                if (damage > 0.0) {
                    target.damage(damage, source);
                }
                target.setVelocity(push);
                plugin.particles().spawn(burst, target.getLocation().add(0.0, 1.0, 0.0), 6, 0.3);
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

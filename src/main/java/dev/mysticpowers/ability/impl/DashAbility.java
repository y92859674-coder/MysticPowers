package dev.mysticpowers.ability.impl;

import dev.mysticpowers.MysticPowersPlugin;
import dev.mysticpowers.ability.AbstractAbility;
import dev.mysticpowers.effect.ParticleService;
import dev.mysticpowers.effect.ParticleSpec;
import dev.mysticpowers.effect.SoundSpec;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Fast forward dash. Instead of one huge velocity, a short per-dash task re-applies a capped
 * velocity every tick, which stays smooth and avoids rubber-banding. The task only exists while
 * a dash is running and is always cancelled when it ends, or on quit, death or world change.
 */
public final class DashAbility extends AbstractAbility implements Listener {

    private final Map<UUID, DashTask> active = new HashMap<>();
    /** Player id -> millis timestamp until which fall damage is ignored. */
    private final Map<UUID, Long> fallProtection = new HashMap<>();

    private double distance = 9.0;
    private int durationTicks = 6;
    private double maxSpeed = 2.2;
    private double verticalMultiplier = 0.35;
    private boolean stopOnCollision = true;
    private int fallGraceTicks = 40;

    private ParticleSpec trail;
    private ParticleSpec spark;
    private ParticleSpec burst;
    private SoundSpec startSound;
    private SoundSpec endSound;

    public DashAbility(MysticPowersPlugin plugin) {
        super(plugin, "dash");
    }

    @Override
    protected void onReload(ConfigurationSection config) {
        distance = clamp(config.getDouble("distance", 9.0), 1.0, 64.0);
        durationTicks = (int) Math.round(clamp(config.getInt("duration-ticks", 6), 1, 40));
        // Velocities above ~3.9 blocks/tick cannot be sent to the client, so cap below that.
        maxSpeed = clamp(config.getDouble("max-speed", 2.2), 0.2, 3.5);
        verticalMultiplier = clamp(config.getDouble("vertical-multiplier", 0.35), 0.0, 1.0);
        stopOnCollision = config.getBoolean("stop-on-collision", true);
        fallGraceTicks = (int) Math.round(clamp(config.getInt("fall-damage-grace-ticks", 40), 0, 200));

        trail = particle("trail", "dust", List.of("#00FFFF", "#8A2BE2", "#FFFFFF", "#3A7BFF"), 1.1f);
        spark = particle("spark", "end_rod", List.of("#FFFFFF"), 1.0f);
        burst = particle("burst", "electric_spark", List.of("#FFFFFF"), 1.0f);
        startSound = sound("start", "entity.ender_dragon.flap", 1.0, 1.7);
        endSound = sound("end", "entity.player.attack.sweep", 0.8, 1.4);
    }

    @Override
    public boolean activate(Player player) {
        UUID id = player.getUniqueId();
        if (active.containsKey(id) || player.isGliding() || player.isInsideVehicle()) {
            plugin.messages().send(player, "invalid-state");
            return false;
        }

        Vector direction = player.getEyeLocation().getDirection();
        direction.setY(direction.getY() * verticalMultiplier);
        if (direction.lengthSquared() < 1.0E-6) {
            plugin.messages().send(player, "invalid-state");
            return false;
        }
        direction.normalize();

        double speed = Math.min(distance / durationTicks, maxSpeed);
        if (!Double.isFinite(speed) || speed <= 0.0) {
            plugin.messages().send(player, "invalid-state");
            return false;
        }

        if (stopOnCollision && blocked(player, direction, speed)) {
            plugin.messages().send(player, "dash-blocked");
            return false;
        }

        fallProtection.put(id, System.currentTimeMillis() + (durationTicks + fallGraceTicks) * 50L);
        playStartEffects(player, direction);

        DashTask task = new DashTask(player, direction, speed);
        active.put(id, task);
        task.start();
        return true;
    }

    @Override
    public void cleanup(Player player) {
        UUID id = player.getUniqueId();
        DashTask task = active.remove(id);
        if (task != null) {
            task.cancelSilently();
        }
        fallProtection.remove(id);
    }

    @Override
    public void cleanupAll() {
        for (DashTask task : new java.util.ArrayList<>(active.values())) {
            task.cancelSilently();
        }
        active.clear();
        fallProtection.clear();
    }

    /** Cancels fall damage while a dash runs and during the short grace period afterwards. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFallDamage(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player player)) {
            return;
        }
        Long until = fallProtection.get(player.getUniqueId());
        if (until == null) {
            return;
        }
        if (until >= System.currentTimeMillis()) {
            event.setCancelled(true);
        } else {
            fallProtection.remove(player.getUniqueId());
        }
    }

    // ---------------------------------------------------------------- effects

    private void playStartEffects(Player player, Vector direction) {
        ParticleService particles = plugin.particles();
        Location base = player.getLocation();
        Location center = base.clone().add(0.0, 0.9, 0.0);
        particles.burst(burst, center, 30, 2.0);
        particles.ring(trail, base.clone().add(0.0, 0.15, 0.0), 1.2, 24);
        Location tail = center.clone().subtract(direction.clone().multiply(3.5));
        particles.lightning(spark, center, tail, 5, 0.25);
        startSound.play(base);
    }

    private void playEndEffects(Player player) {
        ParticleService particles = plugin.particles();
        Location base = player.getLocation();
        particles.burst(burst, base.clone().add(0.0, 0.9, 0.0), 24, 1.6);
        particles.ring(trail, base.clone().add(0.0, 0.15, 0.0), 1.0, 20);
        endSound.play(base);
    }

    // ---------------------------------------------------------------- helpers

    private boolean blocked(Player player, Vector direction, double speed) {
        double reach = speed + 0.5;
        for (double height : new double[] {0.6, 1.5}) {
            Location origin = player.getLocation().add(0.0, height, 0.0);
            RayTraceResult hit = player.getWorld().rayTraceBlocks(
                    origin, direction, reach, FluidCollisionMode.NEVER, true);
            if (hit != null) {
                return true;
            }
        }
        return false;
    }

    private static double clamp(double value, double min, double max) {
        if (!Double.isFinite(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    // ---------------------------------------------------------------- the running dash

    private final class DashTask implements Runnable {

        private final Player player;
        private final Vector direction;
        private final double speed;
        private int tick;
        private boolean finished;
        private BukkitTask handle;

        DashTask(Player player, Vector direction, double speed) {
            this.player = player;
            this.direction = direction;
            this.speed = speed;
        }

        /** Applies the first tick immediately for a responsive feel, then repeats every tick. */
        void start() {
            step();
            if (!finished) {
                handle = plugin.getServer().getScheduler().runTaskTimer(plugin, this, 1L, 1L);
            }
        }

        @Override
        public void run() {
            step();
        }

        private void step() {
            if (finished) {
                return;
            }
            if (!stillValid()) {
                finish(false);
                return;
            }
            if (tick >= durationTicks) {
                finish(true);
                return;
            }
            if (stopOnCollision && tick > 0 && blocked(player, direction, speed)) {
                finish(true);
                return;
            }

            player.setVelocity(direction.clone().multiply(speed));
            player.setFallDistance(0.0f);
            playTrail();
            tick++;
        }

        private boolean stillValid() {
            return player.isOnline()
                    && !player.isDead()
                    && player.getGameMode() != GameMode.SPECTATOR
                    && !player.isGliding();
        }

        private void playTrail() {
            ParticleService particles = plugin.particles();
            Location base = player.getLocation();
            Location behind = base.clone().add(0.0, 0.9, 0.0).subtract(direction.clone().multiply(0.6));
            particles.spawn(trail, behind, 6, 0.25);
            particles.spawn(spark, behind, 2, 0.15);
            particles.spiral(trail, base, 0.7, 1.8, 14, tick * 0.9);
        }

        private void finish(boolean withEffects) {
            finished = true;
            if (handle != null) {
                handle.cancel();
                handle = null;
            }
            active.remove(player.getUniqueId(), this);
            if (!withEffects) {
                return;
            }
            // Keep a little forward momentum so the dash ends smoothly instead of stopping dead.
            Vector exit = direction.clone().multiply(speed * 0.3);
            exit.setY(Math.min(exit.getY(), 0.1));
            player.setVelocity(exit);
            player.setFallDistance(0.0f);
            fallProtection.put(player.getUniqueId(), System.currentTimeMillis() + fallGraceTicks * 50L);
            playEndEffects(player);
        }

        void cancelSilently() {
            finished = true;
            if (handle != null) {
                handle.cancel();
                handle = null;
            }
        }
    }
}

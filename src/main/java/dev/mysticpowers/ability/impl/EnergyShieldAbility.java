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
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Orbiting particle aura that reduces incoming damage for a limited time. */
public final class EnergyShieldAbility extends AbstractAbility implements Listener {

    /** Damage that a shield must never reduce. */
    private static final Set<DamageCause> IGNORED_CAUSES =
            EnumSet.of(DamageCause.VOID, DamageCause.KILL, DamageCause.SUICIDE, DamageCause.WORLD_BORDER);

    /** The aura is redrawn every 2 ticks to halve the particle traffic. */
    private static final long RENDER_PERIOD = 2L;

    private final Map<UUID, ShieldTask> active = new HashMap<>();

    private int durationTicks = 120;
    private double radius = 1.4;
    private double damageReduction = 0.5;

    private ParticleSpec aura;
    private ParticleSpec hit;
    private SoundSpec startSound;
    private SoundSpec blockSound;
    private SoundSpec endSound;

    public EnergyShieldAbility(MysticPowersPlugin plugin) {
        super(plugin, "energy-shield");
    }

    @Override
    protected void onReload(ConfigurationSection config) {
        double seconds = config.getDouble("duration-seconds", 6.0);
        if (!Double.isFinite(seconds)) {
            seconds = 6.0;
        }
        durationTicks = (int) Math.round(Math.max(0.5, Math.min(120.0, seconds)) * 20.0);
        double r = config.getDouble("radius", 1.4);
        radius = Double.isFinite(r) ? Math.max(0.5, Math.min(4.0, r)) : 1.4;
        double reduction = config.getDouble("damage-reduction", 0.5);
        damageReduction = Double.isFinite(reduction) ? Math.max(0.0, Math.min(0.95, reduction)) : 0.5;

        aura = particle("aura", "dust", List.of("#8A2BE2", "#00FFFF", "#FFFFFF"), 1.0f);
        hit = particle("hit", "electric_spark", List.of("#FFFFFF"), 1.0f);
        startSound = sound("start", "block.beacon.activate", 0.9, 1.6);
        blockSound = sound("block", "item.shield.block", 0.8, 1.5);
        endSound = sound("end", "block.beacon.deactivate", 0.8, 1.5);
    }

    @Override
    public boolean activate(Player player) {
        UUID id = player.getUniqueId();
        if (active.containsKey(id)) {
            plugin.messages().send(player, "already-active", Messages.component("ability", displayName()));
            return false;
        }

        Location base = player.getLocation();
        plugin.particles().ring(aura, base.clone().add(0.0, 0.2, 0.0), radius, 24);
        startSound.play(base);

        ShieldTask task = new ShieldTask(player);
        active.put(id, task);
        task.start();
        return true;
    }

    @Override
    public void cleanup(Player player) {
        ShieldTask task = active.remove(player.getUniqueId());
        if (task != null) {
            task.cancel();
        }
    }

    @Override
    public void cleanupAll() {
        for (ShieldTask task : new ArrayList<>(active.values())) {
            task.cancel();
        }
        active.clear();
    }

    /** Reduces damage taken by shielded players and shows a small hit effect. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || IGNORED_CAUSES.contains(event.getCause())) {
            return;
        }
        ShieldTask task = active.get(player.getUniqueId());
        if (task == null) {
            return;
        }
        event.setDamage(event.getDamage() * (1.0 - damageReduction));
        task.hitFeedback();
    }

    private final class ShieldTask implements Runnable {

        private final Player player;
        private int ticksLeft = durationTicks;
        private double phase;
        private long lastFeedback;
        private boolean finished;
        private BukkitTask handle;

        ShieldTask(Player player) {
            this.player = player;
        }

        void start() {
            handle = plugin.getServer().getScheduler().runTaskTimer(plugin, this, RENDER_PERIOD, RENDER_PERIOD);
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
            double[] heights = {0.2, 0.95, 1.7};
            for (int i = 0; i < heights.length; i++) {
                double direction = (i % 2 == 0) ? 1.0 : -1.0;
                particles.ring(aura, base.clone().add(0.0, heights[i], 0.0), radius, 8, phase * direction);
            }
            phase += 0.5;

            ticksLeft -= (int) RENDER_PERIOD;
            if (ticksLeft <= 0) {
                particles.burst(aura, base.clone().add(0.0, 0.9, 0.0), 20, radius);
                endSound.play(base);
                cancel();
                active.remove(player.getUniqueId(), this);
            }
        }

        /** At most one hit effect per 250 ms so rapid damage does not spam particles and sounds. */
        void hitFeedback() {
            long now = System.currentTimeMillis();
            if (now - lastFeedback < 250L) {
                return;
            }
            lastFeedback = now;
            Location center = player.getLocation().add(0.0, 1.0, 0.0);
            plugin.particles().burst(hit, center, 14, radius);
            blockSound.play(center);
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

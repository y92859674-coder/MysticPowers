package dev.mysticpowers.ability.impl;

import dev.mysticpowers.MysticPowersPlugin;
import dev.mysticpowers.ability.AbstractAbility;
import dev.mysticpowers.effect.ParticleService;
import dev.mysticpowers.effect.ParticleSpec;
import dev.mysticpowers.effect.SoundSpec;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.List;

/** Short-range teleport along the look direction that stops before walls and unsafe blocks. */
public final class BlinkAbility extends AbstractAbility {

    private double distance = 8.0;
    private ParticleSpec trail;
    private ParticleSpec burst;
    private SoundSpec startSound;
    private SoundSpec endSound;

    public BlinkAbility(MysticPowersPlugin plugin) {
        super(plugin, "blink");
    }

    @Override
    protected void onReload(ConfigurationSection config) {
        double value = config.getDouble("distance", 8.0);
        distance = Double.isFinite(value) ? Math.max(1.0, Math.min(64.0, value)) : 8.0;

        trail = particle("trail", "dust_color_transition", List.of("#9B5CFF", "#00FFFF", "#FFFFFF"), 1.0f);
        burst = particle("burst", "reverse_portal", List.of("#FFFFFF"), 1.0f);
        startSound = sound("start", "entity.enderman.teleport", 1.0, 1.3);
        endSound = sound("end", "entity.enderman.teleport", 0.7, 1.8);
    }

    @Override
    public boolean activate(Player player) {
        World world = player.getWorld();
        Location eye = player.getEyeLocation();
        Vector direction = eye.getDirection();

        double travel = distance;
        RayTraceResult hit = world.rayTraceBlocks(eye, direction, distance, FluidCollisionMode.NEVER, true);
        if (hit != null) {
            travel = Math.max(0.0, eye.toVector().distance(hit.getHitPosition()) - 0.6);
        }

        Location origin = player.getLocation();
        Location destination = findSafeSpot(origin, direction, travel);
        if (destination == null) {
            plugin.messages().send(player, "blink-blocked");
            return false;
        }
        destination.setYaw(origin.getYaw());
        destination.setPitch(origin.getPitch());

        if (!player.teleport(destination, PlayerTeleportEvent.TeleportCause.PLUGIN)) {
            return false;
        }
        player.setFallDistance(0.0f);

        ParticleService particles = plugin.particles();
        Location from = origin.clone().add(0.0, 0.9, 0.0);
        Location to = destination.clone().add(0.0, 0.9, 0.0);
        particles.burst(burst, from, 24, 1.4);
        particles.line(trail, from, to, 0.5);
        particles.burst(burst, to, 24, 1.4);
        particles.ring(trail, destination.clone().add(0.0, 0.15, 0.0), 1.0, 20);
        startSound.play(origin);
        endSound.play(destination);
        return true;
    }

    /** Walks back from the full distance until there is room for the player. */
    private Location findSafeSpot(Location origin, Vector direction, double travel) {
        for (double d = travel; d >= 1.0; d -= 0.5) {
            Location candidate = origin.clone().add(direction.clone().multiply(d));
            if (isSafe(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private boolean isSafe(Location location) {
        World world = location.getWorld();
        if (world == null || !location.isChunkLoaded()) {
            return false;
        }
        if (location.getY() <= world.getMinHeight() || location.getY() >= world.getMaxHeight() - 2) {
            return false;
        }
        Block feet = location.getBlock();
        Block head = feet.getRelative(BlockFace.UP);
        return isFree(feet) && isFree(head);
    }

    private static boolean isFree(Block block) {
        Material type = block.getType();
        return block.isPassable()
                && type != Material.LAVA
                && type != Material.FIRE
                && type != Material.SOUL_FIRE;
    }

    @Override
    public void cleanup(Player player) {
        // Blink keeps no per-player state.
    }

    @Override
    public void cleanupAll() {
        // Blink keeps no state.
    }
}

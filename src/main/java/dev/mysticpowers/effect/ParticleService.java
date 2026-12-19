package dev.mysticpowers.effect;

import dev.mysticpowers.MysticPowersPlugin;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Particle helpers (rings, spirals, bursts, lines, lightning). Every call is capped by
 * settings.performance.max-particles-per-effect. Main thread only.
 */
public final class ParticleService {

    private final MysticPowersPlugin plugin;
    private int maxPerEffect = 60;

    public ParticleService(MysticPowersPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        maxPerEffect = Math.max(1, plugin.getConfig().getInt("settings.performance.max-particles-per-effect", 60));
    }

    // ---------------------------------------------------------------- parsing

    public ParticleSpec spec(ConfigurationSection section, String defaultType, List<String> defaultColors, float defaultSize) {
        String typeName = section != null ? section.getString("type", defaultType) : defaultType;
        List<String> colorNames = section != null && section.isList("colors")
                ? section.getStringList("colors") : defaultColors;
        float size = section != null ? (float) section.getDouble("size", defaultSize) : defaultSize;

        Particle type = resolve(typeName);
        if (type == null) {
            plugin.getLogger().warning("Unknown or unsupported particle '" + typeName + "', using " + defaultType);
            type = resolve(defaultType);
        }
        if (type == null) {
            type = Particle.END_ROD;
        }

        List<Color> colors = new ArrayList<>();
        for (String name : colorNames) {
            Color color = parseColor(name);
            if (color == null) {
                plugin.getLogger().warning("Invalid particle color '" + name + "' (expected #RRGGBB)");
            } else {
                colors.add(color);
            }
        }
        if (colors.isEmpty()) {
            colors.add(Color.AQUA);
        }
        return new ParticleSpec(type, List.copyOf(colors), Math.max(0.1f, size));
    }

    private Particle resolve(String name) {
        if (name == null) {
            return null;
        }
        NamespacedKey key = NamespacedKey.fromString(name.toLowerCase(Locale.ROOT));
        if (key == null) {
            return null;
        }
        Particle particle = Registry.PARTICLE_TYPE.get(key);
        if (particle == null) {
            return null;
        }
        // Particles that need extra data (blocks, items, ...) are not supported except dust.
        if (!isDust(particle) && particle.getDataType() != Void.class) {
            return null;
        }
        return particle;
    }

    private static Color parseColor(String text) {
        if (text == null) {
            return null;
        }
        String hex = text.startsWith("#") ? text.substring(1) : text;
        if (hex.length() != 6) {
            return null;
        }
        try {
            return Color.fromRGB(Integer.parseInt(hex, 16));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean isDust(Particle type) {
        return type == Particle.DUST || type == Particle.DUST_COLOR_TRANSITION;
    }

    // ---------------------------------------------------------------- effects

    /** Spawns {@code count} particles around a point. */
    public void spawn(ParticleSpec spec, Location location, int count, double spread) {
        World world = location.getWorld();
        if (world == null) {
            return;
        }
        int amount = cap(count);
        if (isDust(spec.type())) {
            // New data per particle so each one picks a random palette color.
            for (int i = 0; i < amount; i++) {
                world.spawnParticle(spec.type(), location, 1, spread, spread, spread, 0.0, dataFor(spec));
            }
        } else {
            world.spawnParticle(spec.type(), location, amount, spread, spread, spread, 0.0, null);
        }
    }

    /** Horizontal ring of particles around {@code center}. */
    public void ring(ParticleSpec spec, Location center, double radius, int points) {
        ring(spec, center, radius, points, 0.0);
    }

    /** Ring rotated by {@code phase} radians; animate it by changing the phase each tick. */
    public void ring(ParticleSpec spec, Location center, double radius, int points, double phase) {
        int n = cap(points);
        for (int i = 0; i < n; i++) {
            double angle = phase + 2.0 * Math.PI * i / n;
            Location point = center.clone().add(Math.cos(angle) * radius, 0.0, Math.sin(angle) * radius);
            spawn(spec, point, 1, 0.0);
        }
    }

    /** Two-turn helix rising from {@code base}; animate by changing {@code phase} each tick. */
    public void spiral(ParticleSpec spec, Location base, double radius, double height, int points, double phase) {
        int n = cap(points);
        for (int i = 0; i < n; i++) {
            double t = (double) i / n;
            double angle = phase + t * Math.PI * 4.0;
            Location point = base.clone().add(Math.cos(angle) * radius, t * height, Math.sin(angle) * radius);
            spawn(spec, point, 1, 0.0);
        }
    }

    /** Omnidirectional explosion of particles expanding to roughly {@code radius}. */
    public void burst(ParticleSpec spec, Location center, int count, double radius) {
        World world = center.getWorld();
        if (world == null) {
            return;
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int n = cap(count);
        for (int i = 0; i < n; i++) {
            Vector direction = randomDirection(random);
            if (isDust(spec.type())) {
                Location point = center.clone().add(direction.clone().multiply(radius * random.nextDouble(0.3, 1.0)));
                spawn(spec, point, 1, 0.0);
            } else {
                // count = 0 makes the offset act as the movement direction and "extra" as the speed.
                world.spawnParticle(spec.type(), center, 0,
                        direction.getX(), direction.getY(), direction.getZ(), radius * 0.12, null);
            }
        }
    }

    /** Straight line of particles between two points in the same world. */
    public void line(ParticleSpec spec, Location from, Location to, double step) {
        Vector delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        if (length < 1.0E-4 || step <= 0.0) {
            return;
        }
        int n = cap((int) Math.ceil(length / step));
        Vector stepVector = delta.multiply(1.0 / n);
        Location point = from.clone();
        for (int i = 0; i <= n; i++) {
            spawn(spec, point, 1, 0.0);
            point.add(stepVector);
        }
    }

    /** Jagged lightning-style line between two points. */
    public void lightning(ParticleSpec spec, Location from, Location to, int segments, double jitter) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Vector delta = to.toVector().subtract(from.toVector());
        int parts = Math.max(1, segments);
        Location previous = from.clone();
        for (int i = 1; i <= parts; i++) {
            Location next = from.clone().add(delta.clone().multiply((double) i / parts));
            if (i < parts && jitter > 0.0) {
                next.add(random.nextDouble(-jitter, jitter), random.nextDouble(-jitter, jitter), random.nextDouble(-jitter, jitter));
            }
            line(spec, previous, next, 0.4);
            previous = next;
        }
    }

    // ---------------------------------------------------------------- internals

    private int cap(int amount) {
        return Math.max(0, Math.min(amount, maxPerEffect));
    }

    private static Vector randomDirection(ThreadLocalRandom random) {
        Vector v = new Vector(random.nextGaussian(), random.nextGaussian(), random.nextGaussian());
        if (v.lengthSquared() < 1.0E-6) {
            return new Vector(0, 1, 0);
        }
        return v.normalize();
    }

    private static Color randomColor(ParticleSpec spec) {
        List<Color> colors = spec.colors();
        return colors.get(ThreadLocalRandom.current().nextInt(colors.size()));
    }

    private static Object dataFor(ParticleSpec spec) {
        if (spec.type() == Particle.DUST) {
            return new Particle.DustOptions(randomColor(spec), spec.size());
        }
        if (spec.type() == Particle.DUST_COLOR_TRANSITION) {
            return new Particle.DustTransition(randomColor(spec), randomColor(spec), spec.size());
        }
        return null;
    }
}

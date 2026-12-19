package dev.mysticpowers.effect;

import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

import java.util.Locale;

/** A configurable sound: vanilla sound key, volume and pitch. */
public record SoundSpec(String key, float volume, float pitch) {

    public static SoundSpec from(ConfigurationSection section, String defaultKey, double defaultVolume, double defaultPitch) {
        if (section == null) {
            return new SoundSpec(defaultKey, (float) defaultVolume, (float) defaultPitch);
        }
        String key = section.getString("sound", defaultKey);
        return new SoundSpec(
                key.toLowerCase(Locale.ROOT),
                (float) section.getDouble("volume", defaultVolume),
                (float) section.getDouble("pitch", defaultPitch));
    }

    public void play(Location location) {
        World world = location.getWorld();
        if (world == null || key.isBlank() || key.equalsIgnoreCase("none")) {
            return;
        }
        world.playSound(location, key, SoundCategory.PLAYERS, volume, pitch);
    }
}

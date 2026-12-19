package dev.mysticpowers.effect;

import org.bukkit.Color;
import org.bukkit.Particle;

import java.util.List;

/** A configurable particle: type, palette (dust only) and size (dust only). */
public record ParticleSpec(Particle type, List<Color> colors, float size) {
}

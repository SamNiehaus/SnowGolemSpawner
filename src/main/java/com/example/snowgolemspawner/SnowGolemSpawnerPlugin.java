package com.example.snowgolemspawner;

import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowman;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

public final class SnowGolemSpawnerPlugin extends JavaPlugin {

    private double spawnChance;
    private double minDistance;
    private double maxDistance;
    private int maxNearby;
    private double nearbyRadius;
    private int maxPerWorld;
    private double noPumpkinChance;
    private final Set<String> biomes = new HashSet<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        spawnChance = clamp(getConfig().getDouble("spawn-chance", 0.03));
        minDistance = Math.max(8, getConfig().getDouble("min-distance", 24));
        maxDistance = Math.max(minDistance + 1, getConfig().getDouble("max-distance", 48));
        maxNearby = Math.max(0, getConfig().getInt("max-nearby", 2));
        nearbyRadius = Math.max(1, getConfig().getDouble("nearby-radius", 80));
        maxPerWorld = Math.max(0, getConfig().getInt("max-per-world", 20));
        noPumpkinChance = clamp(getConfig().getDouble("no-pumpkin-chance", 0.5));
        int interval = Math.max(20, getConfig().getInt("interval-ticks", 200));

        for (String name : getConfig().getStringList("allowed-biomes")) {
            String n = name.toLowerCase();
            if (n.startsWith("minecraft:")) n = n.substring("minecraft:".length());
            biomes.add(n);
        }

        Bukkit.getScheduler().runTaskTimer(this, this::tick, 200L, interval);
    }

    private static double clamp(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    private void tick() {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        for (World world : Bukkit.getWorlds()) {
            if (world.getEnvironment() != World.Environment.NORMAL) continue;
            List<Player> players = world.getPlayers();
            if (players.isEmpty()) continue;

            List<Snowman> golems = new ArrayList<>(world.getEntitiesByClass(Snowman.class));
            if (golems.size() >= maxPerWorld) continue;

            for (Player player : players) {
                if (golems.size() >= maxPerWorld) break;
                if (rnd.nextDouble() >= spawnChance) continue;
                Snowman spawned = trySpawn(world, player, golems, rnd);
                if (spawned != null) golems.add(spawned);
            }
        }
    }

    private Snowman trySpawn(World world, Player player, List<Snowman> golems, ThreadLocalRandom rnd) {
        double angle = rnd.nextDouble() * Math.PI * 2;
        double dist = minDistance + rnd.nextDouble() * (maxDistance - minDistance);
        Location pl = player.getLocation();
        int x = (int) Math.floor(pl.getX() + Math.cos(angle) * dist);
        int z = (int) Math.floor(pl.getZ() + Math.sin(angle) * dist);

        if (!world.isChunkLoaded(x >> 4, z >> 4)) return null;

        Block ground = world.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING);
        if (!biomes.contains(ground.getBiome().getKey().getKey())) return null;

        Material type = ground.getType();
        if (!type.isSolid() || Tag.LEAVES.isTagged(type)) return null;

        Block feet = ground.getRelative(BlockFace.UP);
        if (!(feet.isEmpty() || feet.getType() == Material.SNOW)) return null;
        if (!feet.getRelative(BlockFace.UP).isEmpty()) return null;

        // Too many golems nearby?
        double r2 = nearbyRadius * nearbyRadius;
        int near = 0;
        for (Snowman g : golems) {
            double dx = g.getLocation().getX() - x;
            double dz = g.getLocation().getZ() - z;
            if (dx * dx + dz * dz <= r2) near++;
        }
        if (near >= maxNearby) return null;

        Location loc = feet.getLocation().add(0.5, 0, 0.5);
        boolean noPumpkin = rnd.nextDouble() < noPumpkinChance;
        return world.spawn(loc, Snowman.class, g -> g.setDerp(noPumpkin));
    }
}

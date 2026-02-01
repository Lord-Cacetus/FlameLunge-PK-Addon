package me.kaketuz.flamelunge;

import com.projectkorra.projectkorra.GeneralMethods;
import com.projectkorra.projectkorra.ability.ElementalAbility;
import com.projectkorra.projectkorra.configuration.ConfigManager;
import com.projectkorra.projectkorra.util.DamageHandler;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Vector3d;

import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

public class FireStream {

    private Location location;
    private Vector3d direction, random;
    private boolean reflected;
    private final double damage;
    private final double knockback;
    private final long duration;
    private final double angle_rotation_power;
    private final double speed;
    private final double collision_radius;
    private final int fire_ticks;
    private final boolean blue;
    private boolean isRemoved;
    private final Player player;
    private final FlameLunge flameLunge;
    private final long start;

    public FireStream(Location start, Vector init_vector, boolean isBlue, FlameLunge flameLunge) {
        this.player = flameLunge.getPlayer();
        this.flameLunge = flameLunge;
        location = start;
        direction = init_vector.toVector3d();
        blue = isBlue;
        damage = ConfigManager.getConfig().getDouble("KaketuZ_Abilities.FlameLunge.Stream.Damage");
        knockback = ConfigManager.getConfig().getDouble("KaketuZ_Abilities.FlameLunge.Stream.Knockback");
        duration = ConfigManager.getConfig().getLong("KaketuZ_Abilities.FlameLunge.Stream.Duration");
        angle_rotation_power = ConfigManager.getConfig().getDouble("KaketuZ_Abilities.FlameLunge.Stream.AngleRotationPower");
        speed = ConfigManager.getConfig().getDouble("KaketuZ_Abilities.FlameLunge.Stream.Speed");
        collision_radius = ConfigManager.getConfig().getDouble("KaketuZ_Abilities.FlameLunge.Stream.CollisionRadius");
        fire_ticks = ConfigManager.getConfig().getInt("KaketuZ_Abilities.FlameLunge.Stream.FireTicks");
        this.start = System.currentTimeMillis();
        direction.normalize().mul(speed);
        random = new Vector3d(ThreadLocalRandom.current().nextDouble(-angle_rotation_power, angle_rotation_power), ThreadLocalRandom.current().nextDouble(-angle_rotation_power, angle_rotation_power), ThreadLocalRandom.current().nextDouble(-angle_rotation_power, angle_rotation_power));
    }

    public void progress() {
        for (int i = 0; i < 6; i++) {
            Vector rand = FlameLunge.getRandom().multiply(ThreadLocalRandom.current().nextDouble(0, collision_radius));
            if (blue) {
                location.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, location.clone().add(rand), 0, direction.x, direction.y, direction.z, speed / 2);
            }
            else {
                location.getWorld().spawnParticle(Particle.FLAME, location.clone().add(rand), 0, direction.x, direction.y, direction.z, speed / 2);
            }
        }

        location = location.add(Vector.fromJOML(direction));

        RayTraceResult result = location.getWorld().rayTrace(location, Vector.fromJOML(direction), direction.length(), FluidCollisionMode.ALWAYS, true, collision_radius, e -> e instanceof LivingEntity && !e.getUniqueId().equals(player.getUniqueId()));
        Optional.ofNullable(result)
                .ifPresent(res -> {
                    Optional.ofNullable(res.getHitEntity())
                            .map(e -> (LivingEntity)e)
                            .ifPresent(le -> {
                                le.setFireTicks(fire_ticks);
                                DamageHandler.damageEntity(le, player, damage, flameLunge);
                                GeneralMethods.setVelocity(flameLunge, le, Vector.fromJOML(direction).clone().normalize().multiply(knockback));
                                remove();
                            });
                    Optional.ofNullable(res.getHitBlock())
                            .ifPresent(b -> {
                                if (ElementalAbility.isWater(b)) {
                                    location.getWorld().playSound(location, Sound.ENTITY_GENERIC_EXTINGUISH_FIRE, 1, 1);
                                    location.getWorld().spawnParticle(Particle.CLOUD, res.getHitPosition().toLocation(location.getWorld()), 10, 0.5, 0, 0.5, 0.07);
                                    remove();
                                }
                                random = new Vector3d(ThreadLocalRandom.current().nextDouble(-angle_rotation_power, angle_rotation_power), ThreadLocalRandom.current().nextDouble(-angle_rotation_power, angle_rotation_power), ThreadLocalRandom.current().nextDouble(-angle_rotation_power, angle_rotation_power));
                                assert res.getHitBlockFace() != null;
                                direction = direction.reflect(res.getHitBlockFace().getDirection().toVector3d());
                            });
                });

        if (System.currentTimeMillis() > start + duration) remove();
        direction.add(random);
    }

    public void remove() {
        isRemoved = true;
    }

    public boolean isRemoved() {
        return isRemoved;
    }
}

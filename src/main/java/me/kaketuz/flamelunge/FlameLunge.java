package me.kaketuz.flamelunge;

import com.projectkorra.projectkorra.Element;
import com.projectkorra.projectkorra.GeneralMethods;
import com.projectkorra.projectkorra.ProjectKorra;
import com.projectkorra.projectkorra.ability.AddonAbility;
import com.projectkorra.projectkorra.ability.ComboAbility;
import com.projectkorra.projectkorra.ability.FireAbility;
import com.projectkorra.projectkorra.ability.util.ComboManager;
import com.projectkorra.projectkorra.ability.util.ComboUtil;
import com.projectkorra.projectkorra.configuration.ConfigManager;
import com.projectkorra.projectkorra.region.RegionProtection;
import com.projectkorra.projectkorra.util.DamageHandler;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class FlameLunge extends FireAbility implements AddonAbility, ComboAbility {

    private long lunge_duration;
    private double lunge_speed;
    private long start_delay, transition_before_lunge_delay, transition_after_lunge_delay;
    private double back_fajin_damage;
    private double back_fajin_knockback;
    private double back_fajin_collision;
    private int back_fajin_fireticks;
    private double lunge_push_power;
    private double lunge_collision;
    private double forward_fajin_self_knockback;
    private int streams_amount;
    private long cooldown;
    private final Set<FireStream> FAJIN_STREAMS = ConcurrentHashMap.newKeySet();

    public enum FlameLungeStates {
        START_DELAY, BACKWARDS_FAJIN, TRANSITION_BEFORE_LUNGE_DELAY, LUNGE, TRANSITION_AFTER_LUNGE_DELAY, FORWARD_FAJIN
    }

    private FlameLungeStates current;

    private boolean isY_ignoring_lunge;
    private long timing;
    private Vector lunge_vector;
    private double lunge_angle;
    public static final String current_version = "1.0.0-R";

    public FlameLunge(Player player) {
        super(player);
        if (!bPlayer.canBendIgnoreBinds(this) || hasAbility(player, FlameLunge.class)) return;

        lunge_duration = ConfigManager.getConfig().getLong("KaketuZ_Abilities.FlameLunge.LungeDuration");
        lunge_speed = ConfigManager.getConfig().getDouble("KaketuZ_Abilities.FlameLunge.LungeSpeed");
        start_delay = ConfigManager.getConfig().getLong("KaketuZ_Abilities.FlameLunge.Timings.StartDelay");
        transition_before_lunge_delay = ConfigManager.getConfig().getLong("KaketuZ_Abilities.FlameLunge.Timings.TransitionBeforeLungeDelay");
        transition_after_lunge_delay = ConfigManager.getConfig().getLong("KaketuZ_Abilities.FlameLunge.Timings.TransitionAfterLungeDelay");
        back_fajin_damage = ConfigManager.getConfig().getDouble("KaketuZ_Abilities.FlameLunge.BackFajinDamage");
        back_fajin_knockback = ConfigManager.getConfig().getDouble("KaketuZ_Abilities.FlameLunge.BackFajinKnockback");
        back_fajin_collision = ConfigManager.getConfig().getDouble("KaketuZ_Abilities.FlameLunge.BackFajinCollisionRadius");
        back_fajin_fireticks = ConfigManager.getConfig().getInt("KaketuZ_Abilities.FlameLunge.BackFajinFireTicks");
        cooldown = ConfigManager.getConfig().getLong("KaketuZ_Abilities.FlameLunge.Cooldown");
        streams_amount = ConfigManager.getConfig().getInt("KaketuZ_Abilities.FlameLunge.StreamsAmount");
        lunge_push_power = ConfigManager.getConfig().getDouble("KaketuZ_Abilities.FlameLunge.LungePushPower");
        lunge_collision = ConfigManager.getConfig().getDouble("KaketuZ_Abilities.FlameLunge.LungeCollision");
        forward_fajin_self_knockback = ConfigManager.getConfig().getDouble("KaketuZ_Abilities.FlameLunge.ForwardFajinPushPower");

        isY_ignoring_lunge = player.isOnGround();

        timing = System.currentTimeMillis();
        current = FlameLungeStates.START_DELAY;
        start();
    }

    @Override
    public void progress() {
        if (player.isDead() || !player.isOnline() || !bPlayer.canBendIgnoreBinds(this)) {
            bPlayer.addCooldown(this);
            remove();
            return;
        }
        if (RegionProtection.isRegionProtected(player, player.getLocation(), this)) {
            bPlayer.addCooldown(this);
            remove();
            return;
        }
        if (isWater(player.getLocation().getBlock()) && current != FlameLungeStates.FORWARD_FAJIN) {
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_GENERIC_EXTINGUISH_FIRE, 1, 1);
            player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation(), 10, 0.5, 0, 0.5, 0.07);
            player.setVelocity(player.getLocation().getDirection());
            bPlayer.addCooldown(this);
            remove();
            return;
        }

        FAJIN_STREAMS.forEach(FireStream::progress);
        FAJIN_STREAMS.removeIf(FireStream::isRemoved);

        switch (current) {
            case START_DELAY -> {
                if (System.currentTimeMillis() > timing + start_delay) {
                    player.getWorld().playSound(player.getEyeLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1, 1.5f);
                    player.getWorld().playSound(player.getEyeLocation(), Sound.ENTITY_BLAZE_SHOOT, 1, 0f);
                    player.getWorld().playSound(player.getEyeLocation(), Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1, 0f);
                    current = FlameLungeStates.BACKWARDS_FAJIN;
                }
            }
            case BACKWARDS_FAJIN -> {
                emitFirebendingLight(player.getEyeLocation());
                player.getWorld().playSound(player.getEyeLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1, 0f);
                player.getWorld().playSound(player.getEyeLocation(), Sound.BLOCK_FIRE_AMBIENT, 1, 1f);
                Location center = player.getLocation().add(0, 1, 0).subtract(player.getLocation().getDirection());
                //Vector3d fajin_affect_vector = player.getLocation().getDirection().toVector3d().negate();
                for (int i = -180; i < 180; i += 1) {
                    Vector3d orthogonal = GeneralMethods.getOrthogonalVector(player.getLocation().getDirection(), i, 0.25).toVector3d();
                    hasBlueFireOfElse(
                            () -> center.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, center, 0, orthogonal.x, orthogonal.y, orthogonal.z, ThreadLocalRandom.current().nextDouble(0.2, 1)),
                            () -> center.getWorld().spawnParticle(Particle.FLAME, center, 0, orthogonal.x, orthogonal.y, orthogonal.z, ThreadLocalRandom.current().nextDouble(0.2, 1)));
                }

                hasBlueFireOfElse(
                        () -> center.getWorld().spawnParticle(Particle.WARPED_SPORE, center, 10),
                        () -> center.getWorld().spawnParticle(Particle.CRIMSON_SPORE, center, 10));

                hasBlueFireOfElse(
                        () -> {
                            center.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, center, 5, 2, 2, 2, 0);
                            center.getWorld().spawnParticle(Particle.TRIAL_SPAWNER_DETECTION_OMINOUS, center, 5, 2, 2, 2, 0);
                        },
                        () -> {
                            center.getWorld().spawnParticle(Particle.FLAME, center, 5, 2, 2, 2, 0);
                            center.getWorld().spawnParticle(Particle.TRIAL_SPAWNER_DETECTION, center, 5, 2, 2, 2, 0);
                        });

                for (int i = 0; i < 20; i++) {
                    Vector rand = getRandom().multiply(ThreadLocalRandom.current().nextDouble(0.1, back_fajin_collision));
                    Vector3d vec_dest = GeneralMethods.getDirection(center, center.clone().add(rand)).toVector3d().normalize();
                    hasBlueFireOfElse(
                            () -> {
                                center.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, center.clone().add(rand), 0, vec_dest.x, vec_dest.y, vec_dest.z, back_fajin_knockback / 10);
                            },
                            () -> {
                                center.getWorld().spawnParticle(Particle.FLAME, center.clone().add(rand), 0, vec_dest.x, vec_dest.y, vec_dest.z, back_fajin_knockback / 10);
                            });
                }

                GeneralMethods.getEntitiesAroundPoint(center, back_fajin_collision, e -> e instanceof LivingEntity && !e.getUniqueId().equals(player.getUniqueId())).stream()
                        .map(e -> (LivingEntity)e)
                        .forEach(le -> {
                            DamageHandler.damageEntity(le, player, back_fajin_damage, this);
                            GeneralMethods.setVelocity(this, le, GeneralMethods.getDirection(center, le.getLocation()).normalize().multiply(back_fajin_knockback));
                            le.setFireTicks(back_fajin_fireticks);
                        });
                timing = System.currentTimeMillis();
                current = FlameLungeStates.TRANSITION_BEFORE_LUNGE_DELAY;
            }
            case TRANSITION_BEFORE_LUNGE_DELAY -> {
                emitFirebendingLight(player.getEyeLocation());
                player.getWorld().playSound(player.getEyeLocation(), Sound.ENTITY_BREEZE_CHARGE, 0.25f, 0f);
                for (int i = 0; i < 15; i++) {
                    Location pLoc = player.getLocation().add(0, 1, 0);
                    Vector rand = getRandom().multiply(2);
                    Vector3d cross = rand.getCrossProduct(new Vector(0, 1, 0))
                            .subtract(new Vector(0, 0.1, 0))
                            .toVector3d()
                            .normalize();
                    Vector3d absorb_vector = GeneralMethods.getDirection(pLoc.clone().add(rand), pLoc).toVector3d().normalize();
                    hasBlueFireOfElse(
                            () -> {
                                player.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, pLoc.clone().add(rand), 0, cross.x + absorb_vector.x, cross.y + absorb_vector.y, cross.z + absorb_vector.z, 0.3);
                            },
                            () -> {
                                player.getWorld().spawnParticle(Particle.FLAME, pLoc.clone().add(rand), 0, cross.x + absorb_vector.x, cross.y + absorb_vector.y, cross.z + absorb_vector.z, 0.3);
                            });
                }

                if (System.currentTimeMillis() > timing + transition_before_lunge_delay) {
                    if (isY_ignoring_lunge) {
                        lunge_vector = player.getLocation().getDirection().setY(0).normalize().multiply(lunge_speed);
                    }
                    else lunge_vector = player.getLocation().getDirection().multiply(lunge_speed);
                    timing = System.currentTimeMillis();
                    player.getWorld().playSound(player.getEyeLocation(), Sound.BLOCK_TRIAL_SPAWNER_ABOUT_TO_SPAWN_ITEM, 1, 1.5f);
                    current = FlameLungeStates.LUNGE;
                }
            }
            case LUNGE -> {
                emitFirebendingLight(player.getEyeLocation());
                player.getWorld().playSound(player.getEyeLocation(), Sound.ENTITY_CREEPER_DEATH, 0.5f, 0.5f);
                player.getWorld().playSound(player.getEyeLocation(), Sound.BLOCK_VAULT_AMBIENT, 1, 0.5f);
                player.getWorld().playSound(player.getEyeLocation(), Sound.BLOCK_BLASTFURNACE_FIRE_CRACKLE, 1, 1.5f);
                for (int i = -180; i < 180; i+=10) {
                    Vector3d orthogonal = GeneralMethods.getOrthogonalVector(lunge_vector, i, 0.2).toVector3d();
                    Location location = player.getEyeLocation().add(lunge_vector.clone().multiply(lunge_speed * 4));
                    hasBlueFireOfElse(
                            () -> {
                                location.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, location, 0, orthogonal.x, orthogonal.y, orthogonal.z, ThreadLocalRandom.current().nextDouble(0.4, 0.9));
                            },
                            () -> {
                                location.getWorld().spawnParticle(Particle.FLAME, location, 0, orthogonal.x, orthogonal.y, orthogonal.z, ThreadLocalRandom.current().nextDouble(0.4, 0.9));
                            });
                }

                lunge_angle = Math.min(360, lunge_angle + lunge_speed * 10);
                if (lunge_angle >= 360) lunge_angle = 0;

                Vector3d spiral = GeneralMethods.getOrthogonalVector(lunge_vector, lunge_angle, lunge_collision).toVector3d();
                Vector3d spiral_inverted = new Vector3d(spiral).negate();

                Location loc = player.getEyeLocation().add(lunge_vector.clone().multiply(lunge_speed * 3)).add(Vector.fromJOML(spiral));
                hasBlueFireOfElse(
                        () -> {
                            loc.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, loc, 6, 0.2, 0.2, 0.2, 0);
                            loc.getWorld().spawnParticle(Particle.TRAIL, loc, 6, 0.2, 0.2, 0.2, 0, new Particle.Trail(loc, Color.fromRGB(0x4A60D7), (int) (lunge_duration / 1000 * 20 / 2)));
                            loc.getWorld().spawnParticle(Particle.OMINOUS_SPAWNING, loc, 6, 0.2, 0.2, 0.2, 0);
                        },
                        () -> {
                            loc.getWorld().spawnParticle(Particle.FLAME, loc, 6, 0.2, 0.2, 0.2, 0);
                            loc.getWorld().spawnParticle(Particle.TRAIL, loc, 6, 0.2, 0.2, 0.2, 0, new Particle.Trail(loc, Color.fromRGB(0xFF7100), (int) (lunge_duration / 1000 * 20 / 2)));
                        });
                Location loc_inverted = player.getEyeLocation().add(lunge_vector.clone().multiply(lunge_speed * 3)).add(Vector.fromJOML(spiral_inverted));
                hasBlueFireOfElse(
                        () -> {
                            loc_inverted.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, loc_inverted, 6, 0.2, 0.2, 0.2, 0);
                            loc_inverted.getWorld().spawnParticle(Particle.TRAIL, loc_inverted, 6, 0.2, 0.2, 0.2, 0, new Particle.Trail(loc_inverted, Color.fromRGB(0x4A60D7), (int) (lunge_duration / 1000 * 20 / 2)));
                            loc_inverted.getWorld().spawnParticle(Particle.OMINOUS_SPAWNING, loc_inverted, 6, 0.2, 0.2, 0.2, 0);
                        },
                        () -> {
                            loc_inverted.getWorld().spawnParticle(Particle.FLAME, loc_inverted, 6, 0.2, 0.2, 0.2, 0);
                            loc_inverted.getWorld().spawnParticle(Particle.TRAIL, loc_inverted, 6, 0.2, 0.2, 0.2, 0, new Particle.Trail(loc_inverted, Color.fromRGB(0xFF7100), (int) (lunge_duration / 1000 * 20 / 2)));
                        });

                for (int i = 0; i < 8; i++) {
                    Vector rand = getRandom().multiply(ThreadLocalRandom.current().nextDouble(0, 1));
                    Location pLoc = player.getLocation().add(0, 1, 0).add(rand);
                    Vector3d lunge_vec3d = lunge_vector.toVector3d().negate();
                    hasBlueFireOfElse(
                            () -> {
                                player.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, pLoc, 0, lunge_vec3d.x, lunge_vec3d.y, lunge_vec3d.z, lunge_speed / 2);
                            },
                            () -> {
                                player.getWorld().spawnParticle(Particle.FLAME, pLoc, 0, lunge_vec3d.x, lunge_vec3d.y, lunge_vec3d.z, lunge_speed / 2);
                            });
                }

                hasBlueFireOfElse(
                        () -> {
                            player.getWorld().spawnParticle(Particle.TRIAL_SPAWNER_DETECTION_OMINOUS,  player.getLocation().add(0, 1, 0), 7, 2, 2, 2, 0);
                            player.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME,  player.getLocation().add(0, 1, 0), 7, 2, 2, 2, 0);
                        },
                        () -> {
                            player.getWorld().spawnParticle(Particle.TRIAL_SPAWNER_DETECTION,  player.getLocation().add(0, 1, 0), 7, 2, 2, 2, 0);
                            player.getWorld().spawnParticle(Particle.FLAME,  player.getLocation().add(0, 1, 0), 7, 2, 2, 2, 0);
                        });

                GeneralMethods.getEntitiesAroundPoint(player.getLocation().add(0, 1, 0), lunge_collision)
                        .forEach(e -> GeneralMethods.setVelocity(this, e, GeneralMethods.getDirection(player.getLocation(), e.getLocation().add(0, 1, 0)).normalize().multiply(lunge_push_power)));

                player.setFallDistance(0.0f);
                GeneralMethods.setVelocity(this, player, lunge_vector);
                if (System.currentTimeMillis() > timing + lunge_duration) {
                    player.getWorld().playSound(player.getEyeLocation(), Sound.ENTITY_PLAYER_HURT_ON_FIRE, 0.5f, 0f);
                    player.getWorld().playSound(player.getEyeLocation(), Sound.ENTITY_BREEZE_DEFLECT, 0.5f, 0f);
                    timing = System.currentTimeMillis();
                    current = FlameLungeStates.TRANSITION_AFTER_LUNGE_DELAY;
                }
            }
            case TRANSITION_AFTER_LUNGE_DELAY -> {

                player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 20, 0, true, false, false));

                if (!isY_ignoring_lunge) {
                    emitFirebendingLight(player.getLocation());
                    for (int i = 0; i < 12; i++) {
                        hasBlueFireOfElse(
                                () -> {
                                    player.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, player.getLocation(), 0, ThreadLocalRandom.current().nextDouble(-1, 1), -Math.random(),ThreadLocalRandom.current().nextDouble(-1, 1), Math.random() / 2);
                                },
                                () -> {
                                    player.getWorld().spawnParticle(Particle.FLAME, player.getLocation(), 0, ThreadLocalRandom.current().nextDouble(-1, 1), -Math.random(),ThreadLocalRandom.current().nextDouble(-1, 1), Math.random() / 2);
                                });
                    }
                }

                if (System.currentTimeMillis() > timing + transition_after_lunge_delay) {
                    GeneralMethods.setVelocity(this, player, player.getLocation().getDirection().multiply(-forward_fajin_self_knockback));
                    player.getWorld().playSound(player.getEyeLocation(), Sound.ENTITY_BREEZE_DEFLECT, 1, 1f);
                    player.getWorld().playSound(player.getEyeLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1, 0f);
                    player.getWorld().playSound(player.getEyeLocation(), Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1, 0f);
                    for (int i = 0; i < streams_amount; i++) {
                        FAJIN_STREAMS.add(new FireStream(player.getEyeLocation(), player.getLocation().getDirection(), bPlayer.hasSubElement(Element.BLUE_FIRE) && bPlayer.canUseSubElement(Element.BLUE_FIRE), this));
                    }
                    current = FlameLungeStates.FORWARD_FAJIN;
                }
            }
            case FORWARD_FAJIN -> {
                if (FAJIN_STREAMS.isEmpty()) {
                    bPlayer.addCooldown(this);
                    remove();
                }
            }
        }
    }

    private void hasBlueFireOfElse(Runnable if_yes, Runnable if_not) {
        if (bPlayer.hasSubElement(Element.BLUE_FIRE) && bPlayer.canUseSubElement(Element.BLUE_FIRE)) if_yes.run();
        else if_not.run();
    }

    @Override
    public boolean isSneakAbility() {
        return false;
    }

    @Override
    public boolean isHarmlessAbility() {
        return false;
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public String getName() {
        return "FlameLunge";
    }

    @Override
    public Location getLocation() {
        return null;
    }

    @Override
    public void load() {
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.LungeDuration", 250);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.LungeSpeed", 1.5);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.Timings.StartDelay", 150);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.Timings.TransitionBeforeLungeDelay", 250);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.Timings.TransitionAfterLungeDelay", 750);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.BackFajinDamage", 1);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.BackFajinKnockback", 2);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.BackFajinCollisionRadius", 3);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.BackFajinFireTicks", 20);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.Cooldown", 20000);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.LungePushPower", 0.3);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.ForwardFajinPushPower", 1);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.StreamsAmount", 40);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.Combination", List.of("FireBlast:LEFT_CLICK", "FireBlast:LEFT_CLICK", "FireBurst:SHIFT_DOWN", "FireBurst:LEFT_CLICK"));
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.Description", "This is a very powerful fire combo. You use it to perform a sequence of moves that allows you to deal a lot of damage and control your opponent. You first perform a fire blast that deals little damage but causes significant knockback, then lunge forward and finish with a large burst of fire.");
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.Instructions", "(FireBlast) Left Click twice -> (FireBurst) Hold Sneak and Left Click");
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.Stream.Damage", 2);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.Stream.Knockback", 3);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.Stream.Duration", 5000);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.Stream.AngleRotationPower", 0.05);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.Stream.Speed", 1);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.Stream.CollisionRadius", 0.2);
        ConfigManager.getConfig().addDefault("KaketuZ_Abilities.FlameLunge.Stream.FireTicks", 20);
        ConfigManager.defaultConfig.save();
    }

    @Override
    public void stop() {}

    @Override
    public String getAuthor() {
        final Component author = Component.text("🔥 KᴀᴋᴇᴛᴜZ", TextColor.color(0xFC766F));
        return LegacyComponentSerializer.legacySection().serialize(author);
    }

    @Override
    public String getVersion() {
        final Component version = Component.text("FlameLunge", TextColor.color(0xFF7893), TextDecoration.BOLD)
                .append(Component.text(" v" + current_version, NamedTextColor.GREEN));
        return LegacyComponentSerializer.legacySection().serialize(version);
    }

    @Override
    public Object createNewComboInstance(Player player) {
        return new FlameLunge(player);
    }

    @Override
    public ArrayList<ComboManager.AbilityInformation> getCombination() {
        return ComboUtil.generateCombinationFromList(this, ConfigManager.getConfig().getStringList("KaketuZ_Abilities.FlameLunge.Combination"));
    }

    @Override
    public String getDescription() {
        return ConfigManager.getConfig().getString("KaketuZ_Abilities.FlameLunge.Description");
    }

    @Override
    public String getInstructions() {
        return ConfigManager.getConfig().getString("KaketuZ_Abilities.FlameLunge.Instructions");
    }

    public static @NotNull Vector getRandom() {
        double pitch = ThreadLocalRandom.current().nextDouble(-90.0, 90.0);
        double yaw = ThreadLocalRandom.current().nextDouble(-180.0, 180.0);
        return new Vector(-Math.cos(pitch) * Math.sin(yaw), -Math.sin(pitch), Math.cos(pitch) * Math.cos(yaw));
    }
}

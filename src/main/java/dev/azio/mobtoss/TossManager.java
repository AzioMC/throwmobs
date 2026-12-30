package dev.azio.mobtoss;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** All the server-side rules of Mob Toss: grabbing, carrying, throwing and what a throw does. */
public final class TossManager {
	/** holder -> what they carry */
	private static final Map<UUID, Held> HELD = new HashMap<>();
	/** thrown creature -> flight state */
	private static final Map<UUID, Thrown> THROWN = new HashMap<>();
	private static final Map<UUID, Integer> COOLDOWN = new HashMap<>();

	private static final class Held {
		final UUID entity;
		final boolean hadNoAi;

		Held(UUID entity, boolean hadNoAi) {
			this.entity = entity;
			this.hadNoAi = hadNoAi;
		}
	}

	private static final class Thrown {
		final ServerLevel level;
		final UUID thrower;
		final Set<UUID> alreadyHit = new HashSet<>();
		int age = 0;
		int bounces = 0;
		boolean strikeDone = false;
		double lastSpeed;

		Thrown(ServerLevel level, UUID thrower, double speed) {
			this.level = level;
			this.thrower = thrower;
			this.lastSpeed = speed;
		}
	}

	// ------------------------------------------------------------------------------------------------ input

	public static void handle(ServerPlayer player, ActionPayload payload) {
		if (!player.isAlive() || player.isSpectator()) {
			return;
		}
		if (COOLDOWN.getOrDefault(player.getUUID(), 0) > 0) {
			return;
		}
		if (payload.action() == ActionPayload.TOGGLE) {
			if (HELD.containsKey(player.getUUID())) {
				release(player, true);
			} else {
				grab(player);
			}
		} else if (payload.action() == ActionPayload.THROW) {
			throwHeld(player, payload.charge());
		}
	}

	private static void grab(ServerPlayer player) {
		TossConfig c = TossConfig.get();
		ServerLevel level = (ServerLevel) player.level();
		Entity target = findTarget(player, level, c);
		if (target == null) {
			player.displayClientMessage(Component.literal("Nothing to grab"), true);
			return;
		}
		boolean hadNoAi = false;
		target.stopRiding();
		if (target instanceof Mob mob) {
			hadNoAi = mob.isNoAi();
			mob.setNoAi(true);
			mob.setTarget(null);
			mob.getNavigation().stop();
		}
		HELD.put(player.getUUID(), new Held(target.getUUID(), hadNoAi));
		THROWN.remove(target.getUUID());
		COOLDOWN.put(player.getUUID(), c.cooldownTicks);
		level.playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.8F, 0.7F);
		player.displayClientMessage(Component.literal("Holding ").append(target.getDisplayName())
				.append(Component.literal(" - hold right click for power, left click to throw")), true);
		tellHoldState(player, true);
	}

	/** Lets go of whatever the player holds (a gentle drop). */
	public static void release(ServerPlayer player, boolean notify) {
		Held held = HELD.remove(player.getUUID());
		if (held == null) {
			return;
		}
		ServerLevel level = (ServerLevel) player.level();
		Entity target = findHeld(held, level);
		if (target != null) {
			restore(target, held);
			target.setDeltaMovement(Vec3.ZERO);
			target.resetFallDistance();
		}
		COOLDOWN.put(player.getUUID(), TossConfig.get().cooldownTicks);
		if (notify) {
			player.displayClientMessage(Component.literal("Dropped"), true);
		}
		tellHoldState(player, false);
	}

	private static void throwHeld(ServerPlayer player, int charge) {
		Held held = HELD.remove(player.getUUID());
		if (held == null) {
			return;
		}
		TossConfig c = TossConfig.get();
		ServerLevel level = (ServerLevel) player.level();
		Entity target = findHeld(held, level);
		tellHoldState(player, false);
		if (target == null) {
			return;
		}
		restore(target, held);

		double fraction = Math.max(0.0, Math.min(1.0, charge / 100.0));
		double power = c.minPower + (c.maxPower - c.minPower) * fraction;
		Vec3 look = player.getLookAngle();
		Vec3 velocity = look.scale(power).add(0.0, 0.15 + 0.15 * fraction, 0.0);
		target.resetFallDistance();
		target.setDeltaMovement(velocity);
		target.hurtMarked = true;
		if (target instanceof ServerPlayer thrownPlayer) {
			thrownPlayer.connection.send(new ClientboundSetEntityMotionPacket(thrownPlayer));
		}
		THROWN.put(target.getUUID(), new Thrown(level, player.getUUID(), velocity.length()));
		COOLDOWN.put(player.getUUID(), c.cooldownTicks);

		level.playSound(null, player.blockPosition(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 1.0F, 0.6F + (float) fraction * 0.4F);
		level.sendParticles(ParticleTypes.CLOUD, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 6, 0.2, 0.2, 0.2, 0.02);
	}

	private static void restore(Entity target, Held held) {
		if (target instanceof Mob mob) {
			mob.setNoAi(held.hadNoAi);
		}
	}

	private static Entity findHeld(Held held, ServerLevel level) {
		Entity entity = level.getEntity(held.entity);
		return entity != null && !entity.isRemoved() ? entity : null;
	}

	private static void tellHoldState(ServerPlayer player, boolean holding) {
		if (ServerPlayNetworking.canSend(player, HoldStatePayload.TYPE)) {
			ServerPlayNetworking.send(player, new HoldStatePayload(holding));
		}
	}

	// -------------------------------------------------------------------------------------------- targeting

	/** The nearest grabbable mob or player inside the grab radius (and not behind a wall). */
	private static Entity findTarget(ServerPlayer player, ServerLevel level, TossConfig c) {
		AABB search = player.getBoundingBox().inflate(c.reach + 2.0);
		Entity best = null;
		double bestDistance = Double.MAX_VALUE;
		for (Entity candidate : level.getEntities(player, search, e -> canGrab(player, e, c))) {
			double distance = player.distanceTo(candidate);
			if (distance > c.reach + candidate.getBbWidth() * 0.5) {
				continue;
			}
			if (!player.hasLineOfSight(candidate)) {
				continue;
			}
			if (distance < bestDistance) {
				best = candidate;
				bestDistance = distance;
			}
		}
		return best;
	}

	private static boolean canGrab(ServerPlayer player, Entity e, TossConfig c) {
		if (!(e instanceof LivingEntity living) || e == player || !living.isAlive() || e.isRemoved() || e.isSpectator()) {
			return false;
		}
		if (e instanceof Player && !c.allowPlayers) {
			return false;
		}
		if (e.getBbWidth() > c.maxSize || e.getBbHeight() > c.maxSize) {
			return false;
		}
		String id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString();
		if (c.blockedEntities.contains(id)) {
			return false;
		}
		for (Held h : HELD.values()) {
			if (h.entity.equals(e.getUUID())) {
				return false; // somebody already carries it
			}
		}
		return true;
	}

	// ------------------------------------------------------------------------------------------------ ticks

	public static void tick(MinecraftServer server) {
		TossConfig c = TossConfig.get();
		for (Map.Entry<UUID, Integer> e : new ArrayList<>(COOLDOWN.entrySet())) {
			if (e.getValue() <= 1) {
				COOLDOWN.remove(e.getKey());
			} else {
				COOLDOWN.put(e.getKey(), e.getValue() - 1);
			}
		}

		// carried creatures follow the holder's view
		Iterator<Map.Entry<UUID, Held>> held = HELD.entrySet().iterator();
		while (held.hasNext()) {
			Map.Entry<UUID, Held> entry = held.next();
			ServerPlayer holder = server.getPlayerList().getPlayer(entry.getKey());
			Entity target = null;
			if (holder != null && holder.isAlive()) {
				target = findHeld(entry.getValue(), (ServerLevel) holder.level());
			}
			if (holder == null || target == null || !target.isAlive()) {
				if (target != null) {
					restore(target, entry.getValue());
				}
				if (holder != null) {
					tellHoldState(holder, false);
				}
				held.remove();
				continue;
			}
			carry(holder, target, c);
		}

		// flying creatures
		Iterator<Map.Entry<UUID, Thrown>> thrown = THROWN.entrySet().iterator();
		while (thrown.hasNext()) {
			Map.Entry<UUID, Thrown> entry = thrown.next();
			Thrown state = entry.getValue();
			Entity flying = state.level.getEntity(entry.getKey());
			if (flying == null || !flying.isAlive() || ++state.age > 200) {
				thrown.remove();
				continue;
			}
			if (flightTick(state, flying, c)) {
				thrown.remove();
			}
		}
	}

	private static void carry(ServerPlayer holder, Entity target, TossConfig c) {
		ServerLevel level = (ServerLevel) holder.level();
		Vec3 eye = holder.getEyePosition();
		Vec3 look = holder.getLookAngle();
		double distance = c.holdDistance + target.getBbWidth() * 0.5;
		Vec3 end = eye.add(look.scale(distance));
		BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, holder));
		if (hit.getType() != HitResult.Type.MISS) {
			end = hit.getLocation().subtract(look.scale(0.3 + target.getBbWidth() * 0.5));
		}
		Vec3 feet = end.subtract(0.0, target.getBbHeight() * 0.5, 0.0);
		float yaw = holder.getYRot() + 180.0F;
		if (target instanceof ServerPlayer carried) {
			carried.connection.teleport(feet.x, feet.y, feet.z, carried.getYRot(), carried.getXRot());
		} else {
			target.setPos(feet.x, feet.y, feet.z);
			target.setYRot(yaw);
			if (target instanceof LivingEntity living) {
				living.setYHeadRot(yaw);
			}
		}
		target.setDeltaMovement(Vec3.ZERO);
		target.resetFallDistance();
	}

	/** @return true when the flight is over */
	private static boolean flightTick(Thrown state, Entity flying, TossConfig c) {
		ServerLevel level = state.level;
		Vec3 velocity = flying.getDeltaMovement();
		double speed = velocity.length();
		level.sendParticles(ParticleTypes.CLOUD, flying.getX(), flying.getY() + flying.getBbHeight() * 0.5, flying.getZ(), 1, 0.05, 0.05, 0.05, 0.0);

		if (c.collisions && state.age > 2 && state.lastSpeed > 0.6) {
			ServerPlayer thrower = level.getServer().getPlayerList().getPlayer(state.thrower);
			AABB box = flying.getBoundingBox().inflate(0.25);
			for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class, box,
					x -> x != flying && x.isAlive() && !x.getUUID().equals(state.thrower) && !state.alreadyHit.contains(x.getUUID()))) {
				state.alreadyHit.add(other.getUUID());
				float damage = (float) Math.min(c.damageCap, state.lastSpeed * c.damageMultiplier);
				other.hurtServer(level, level.damageSources().thrown(flying, thrower), damage);
				other.setDeltaMovement(other.getDeltaMovement().add(velocity.scale(0.6).add(0.0, 0.2, 0.0)));
				other.hurtMarked = true;
				if (other instanceof ServerPlayer hitPlayer) {
					hitPlayer.connection.send(new ClientboundSetEntityMotionPacket(hitPlayer));
				}
				flying.setDeltaMovement(velocity.scale(0.5));
				level.playSound(null, other.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.0F, 0.8F);
			}
			if (state.alreadyHit.size() >= 3 && !state.strikeDone) {
				state.strikeDone = true;
				EasterEggs.strike(level, flying, thrower);
			}
		}

		boolean landed = flying.onGround() || flying.horizontalCollision || flying.verticalCollision;
		if (state.age >= 3 && landed) {
			ServerPlayer owner = level.getServer().getPlayerList().getPlayer(state.thrower);
			EasterEggs.Result egg = EasterEggs.onLanding(level, flying, owner, state.bounces < 3);
			if (egg == EasterEggs.Result.CONSUMED) {
				return true;
			}
			if (egg == EasterEggs.Result.BOUNCE) {
				state.bounces++;
				state.age = 1;
				state.lastSpeed = 0.5;
				return false;
			}
			double impactSpeed = state.lastSpeed;
			if (c.impactDamage && flying instanceof LivingEntity living && impactSpeed > 0.5) {
				float damage = (float) Math.min(c.damageCap, impactSpeed * c.damageMultiplier);
				living.hurtServer(level, level.damageSources().flyIntoWall(), damage);
			}
			SoundEvent bang = impactSpeed > 1.0 ? SoundEvents.PLAYER_BIG_FALL : SoundEvents.SLIME_SQUISH;
			level.playSound(null, flying.blockPosition(), bang, SoundSource.PLAYERS, 1.0F, 1.0F);
			level.sendParticles(ParticleTypes.CLOUD, flying.getX(), flying.getY() + 0.1, flying.getZ(), 10, 0.3, 0.1, 0.3, 0.05);
			return true;
		}
		state.lastSpeed = speed;
		return false;
	}

	// ----------------------------------------------------------------------------------------------- events

	/** The player left, died or changed world: they let go. */
	public static void forget(ServerPlayer player) {
		Held held = HELD.remove(player.getUUID());
		if (held != null) {
			Entity target = findHeld(held, (ServerLevel) player.level());
			if (target != null) {
				restore(target, held);
			}
		}
		COOLDOWN.remove(player.getUUID());
	}

	public static boolean holds(ServerPlayer player) {
		return HELD.containsKey(player.getUUID());
	}

	/** Used by the held creature's own death. */
	public static void onDeath(Entity dead) {
		List<UUID> holders = new ArrayList<>();
		for (Map.Entry<UUID, Held> e : HELD.entrySet()) {
			if (e.getValue().entity.equals(dead.getUUID())) {
				holders.add(e.getKey());
			}
		}
		// the tick loop lets go of anything that is no longer alive; nothing else to do here
		THROWN.remove(dead.getUUID());
	}

	private TossManager() {}
}

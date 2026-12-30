package dev.azio.mobtoss;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A bottle of champagne: right click pops the cork, you get a short speed and jump boost and everything nearby celebrates. */
public class ChampagneItem extends Item {
	public ChampagneItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (level instanceof ServerLevel server) {
			Vec3 mouth = player.getEyePosition().add(player.getLookAngle().scale(0.8));
			server.sendParticles(ParticleTypes.FIREWORK, mouth.x, mouth.y, mouth.z, 40, 0.15, 0.15, 0.15, 0.3);
			server.sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY() + 1.0, player.getZ(), 12, 0.5, 0.5, 0.5, 0.0);
			server.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 1.0F, 0.8F);
			server.playSound(null, player.blockPosition(), SoundEvents.CHICKEN_EGG, SoundSource.PLAYERS, 1.0F, 0.6F);

			player.addEffect(new MobEffectInstance(MobEffects.SPEED, 200, 1));
			player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 200, 0));

			// the toast: everything alive within 8 blocks jumps for joy
			for (LivingEntity other : server.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(8.0),
					x -> x != player && x.isAlive())) {
				other.setDeltaMovement(other.getDeltaMovement().add(0.0, 0.42, 0.0));
				other.hurtMarked = true;
				server.sendParticles(ParticleTypes.HEART, other.getX(), other.getY() + other.getBbHeight() + 0.3, other.getZ(), 3, 0.2, 0.2, 0.2, 0.0);
			}
			player.displayClientMessage(Component.literal("Cheers!"), true);
			stack.consume(1, player);
		}
		return InteractionResult.SUCCESS;
	}
}

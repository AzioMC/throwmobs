package dev.azio.mobtoss;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/**
 * Small surprises that happen when a thrown creature lands in the right place (all original):
 * <ul>
 * <li>Barbecue: an animal landing on a lit campfire, smoker or furnace is served as cooked food.</li>
 * <li>Lab accident: a creeper landing in a cauldron turns into gunpowder.</li>
 * <li>Bounce house: landing on a slime block or a bed bounces you, no damage.</li>
 * <li>Strike: one throw that knocks into three creatures or more.</li>
 * </ul>
 */
public final class EasterEggs {
	public enum Result { NONE, CONSUMED, BOUNCE }

	public static Result onLanding(ServerLevel level, Entity flying, ServerPlayer owner, boolean canBounce) {
		BlockPos feet = flying.blockPosition();
		BlockState here = level.getBlockState(feet);
		BlockState under = level.getBlockState(feet.below());

		// bounce house
		if (canBounce && (under.is(Blocks.SLIME_BLOCK) || under.is(BlockTags.BEDS) || here.is(BlockTags.BEDS))) {
			Vec3 v = flying.getDeltaMovement();
			flying.setDeltaMovement(v.x * 0.6, 0.75, v.z * 0.6);
			flying.hurtMarked = true;
			level.playSound(null, feet, SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.0F, 1.4F);
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, flying.getX(), flying.getY() + 0.2, flying.getZ(), 8, 0.3, 0.1, 0.3, 0.0);
			if (owner != null) {
				owner.displayClientMessage(Component.literal("Boing!"), true);
			}
			return Result.BOUNCE;
		}

		// barbecue
		if (flying instanceof Animal && (isHot(here) || isHot(under))) {
			Item food = cookedFood(flying.getType());
			drop(level, flying, new ItemStack(food, 2));
			level.sendParticles(ParticleTypes.FLAME, flying.getX(), flying.getY() + 0.3, flying.getZ(), 14, 0.3, 0.2, 0.3, 0.02);
			level.sendParticles(ParticleTypes.LARGE_SMOKE, flying.getX(), flying.getY() + 0.6, flying.getZ(), 10, 0.3, 0.3, 0.3, 0.02);
			level.playSound(null, feet, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.PLAYERS, 1.0F, 1.0F);
			title(owner, "Dinner is served.", "Medium rare, just like grandma made it");
			flying.discard();
			return Result.CONSUMED;
		}

		// lab accident
		if (flying.getType() == EntityType.CREEPER
				&& (here.getBlock() instanceof AbstractCauldronBlock || under.getBlock() instanceof AbstractCauldronBlock)) {
			drop(level, flying, new ItemStack(Items.GUNPOWDER, 3));
			level.sendParticles(ParticleTypes.LARGE_SMOKE, flying.getX(), flying.getY() + 0.8, flying.getZ(), 16, 0.3, 0.4, 0.3, 0.02);
			level.playSound(null, feet, SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 1.0F, 0.7F);
			title(owner, "Lab accident.", "There was no creeper. There never was.");
			flying.discard();
			return Result.CONSUMED;
		}
		return Result.NONE;
	}

	/** One throw that bowled over three creatures or more. */
	public static void strike(ServerLevel level, Entity flying, ServerPlayer owner) {
		level.sendParticles(ParticleTypes.FIREWORK, flying.getX(), flying.getY() + 1.0, flying.getZ(), 40, 0.5, 0.5, 0.5, 0.2);
		level.playSound(null, flying.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 0.6F);
		title(owner, "STRIKE!", "Nobody left standing");
	}

	private static boolean isHot(BlockState state) {
		boolean source = state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE) || state.is(Blocks.SMOKER)
				|| state.is(Blocks.FURNACE) || state.is(Blocks.BLAST_FURNACE);
		return source && state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT);
	}

	private static Item cookedFood(EntityType<?> type) {
		if (type == EntityType.SHEEP) {
			return Items.COOKED_MUTTON;
		}
		if (type == EntityType.PIG) {
			return Items.COOKED_PORKCHOP;
		}
		if (type == EntityType.CHICKEN) {
			return Items.COOKED_CHICKEN;
		}
		if (type == EntityType.RABBIT) {
			return Items.COOKED_RABBIT;
		}
		return Items.COOKED_BEEF;
	}

	private static void drop(ServerLevel level, Entity at, ItemStack stack) {
		level.addFreshEntity(new ItemEntity(level, at.getX(), at.getY() + 0.3, at.getZ(), stack));
	}

	private static void title(ServerPlayer player, String main, String sub) {
		if (player == null) {
			return;
		}
		player.connection.send(new ClientboundSetTitlesAnimationPacket(5, 40, 10));
		player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(main)));
		player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(sub)));
	}

	private EasterEggs() {}
}

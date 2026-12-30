package dev.azio.mobtoss;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Mob Toss: grab a creature, carry it, charge up and throw it. An original mod by Azio (MIT). */
public class MobTossMod implements ModInitializer {
	public static final String MODID = "mobtoss";
	public static final Logger LOGGER = LoggerFactory.getLogger(MODID);

	@Override
	public void onInitialize() {
		TossConfig.load();
		ModItems.init();

		PayloadTypeRegistry.playC2S().register(ActionPayload.TYPE, ActionPayload.STREAM_CODEC);
		PayloadTypeRegistry.playS2C().register(HoldStatePayload.TYPE, HoldStatePayload.STREAM_CODEC);
		ServerPlayNetworking.registerGlobalReceiver(ActionPayload.TYPE,
				(payload, context) -> TossManager.handle(context.player(), payload));

		ServerTickEvents.END_SERVER_TICK.register(TossManager::tick);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> TossManager.forget(handler.getPlayer()));
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer player) {
				TossManager.forget(player);
			}
			TossManager.onDeath(entity);
		});
	}
}

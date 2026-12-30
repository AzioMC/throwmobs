package dev.azio.mobtoss.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.azio.mobtoss.ActionPayload;
import dev.azio.mobtoss.HoldStatePayload;
import dev.azio.mobtoss.MobTossMod;
import dev.azio.mobtoss.TossConfig;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Controls: V grabs the nearest mob or player / drops it. While holding one: hold right click and the power bar goes
 * up and down, left click throws with the power the bar shows.
 */
public class MobTossClient implements ClientModInitializer {
	private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath(MobTossMod.MODID, "main"));
	private static final KeyMapping GRAB = new KeyMapping("key.mobtoss.grab", InputConstants.Type.KEYSYM, InputConstants.KEY_V, CATEGORY);

	private static boolean holding = false;
	/** 0 to 1, what the bar shows now */
	private static double power = -1.0;
	private static int barTicks = 0;

	@Override
	public void onInitializeClient() {
		KeyMapping.Category.register(CATEGORY.id());
		KeyBindingHelper.registerKeyBinding(GRAB);

		ClientPlayNetworking.registerGlobalReceiver(HoldStatePayload.TYPE, (payload, context) -> {
			holding = payload.holding();
			resetBar();
		});

		// at the start of the tick, before the game reads the mouse buttons
		ClientTickEvents.START_CLIENT_TICK.register(MobTossClient::tick);
	}

	private static void resetBar() {
		power = -1.0;
		barTicks = 0;
	}

	private static void tick(Minecraft client) {
		if (client.player == null) {
			holding = false;
			resetBar();
			return;
		}
		if (client.screen != null) {
			return;
		}
		while (GRAB.consumeClick()) {
			ClientPlayNetworking.send(new ActionPayload(ActionPayload.TOGGLE, 0));
		}
		if (!holding) {
			return;
		}

		// right click held: the bar goes up and down
		if (client.options.keyUse.isDown()) {
			int cycle = Math.max(4, TossConfig.get().barCycleTicks);
			barTicks = (barTicks + 1) % cycle;
			double phase = barTicks / (double) (cycle / 2.0);
			power = phase <= 1.0 ? phase : 2.0 - phase;
		}
		if (power >= 0.0) {
			client.player.displayClientMessage(Component.literal(bar(power)), true);
		}

		// the mouse buttons belong to the mod while something is held
		boolean throwNow = false;
		while (client.options.keyAttack.consumeClick()) {
			throwNow = true;
		}
		while (client.options.keyUse.consumeClick()) {
			// no placing or using items while holding
		}
		client.options.keyAttack.setDown(false);

		if (throwNow) {
			double use = power >= 0.0 ? power : TossConfig.get().defaultPower;
			ClientPlayNetworking.send(new ActionPayload(ActionPayload.THROW, (int) Math.round(use * 100.0)));
			resetBar();
		}
	}

	private static String bar(double power) {
		int filled = (int) Math.round(power * 10.0);
		StringBuilder s = new StringBuilder("Power [");
		for (int i = 0; i < 10; i++) {
			s.append(i < filled ? '#' : '-');
		}
		return s.append("] ").append(Math.round(power * 100.0)).append('%').toString();
	}
}

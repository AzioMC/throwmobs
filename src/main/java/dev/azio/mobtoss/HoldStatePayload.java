package dev.azio.mobtoss;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server -> client: whether the player is holding something right now (for the charge bar). */
public record HoldStatePayload(boolean holding) implements CustomPacketPayload {
	public static final Type<HoldStatePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(MobTossMod.MODID, "hold_state"));
	public static final StreamCodec<RegistryFriendlyByteBuf, HoldStatePayload> STREAM_CODEC =
			CustomPacketPayload.codec(HoldStatePayload::write, HoldStatePayload::read);

	private void write(FriendlyByteBuf buf) {
		buf.writeBoolean(this.holding);
	}

	private static HoldStatePayload read(FriendlyByteBuf buf) {
		return new HoldStatePayload(buf.readBoolean());
	}

	@Override
	public Type<HoldStatePayload> type() {
		return TYPE;
	}
}

package dev.azio.mobtoss;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client -> server: {@code action} 0 = grab or drop, 1 = throw with {@code charge} percent of the power bar (0 to 100). */
public record ActionPayload(int action, int charge) implements CustomPacketPayload {
	public static final int TOGGLE = 0;
	public static final int THROW = 1;

	public static final Type<ActionPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(MobTossMod.MODID, "action"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ActionPayload> STREAM_CODEC =
			CustomPacketPayload.codec(ActionPayload::write, ActionPayload::read);

	private void write(FriendlyByteBuf buf) {
		buf.writeByte(this.action);
		buf.writeVarInt(this.charge);
	}

	private static ActionPayload read(FriendlyByteBuf buf) {
		return new ActionPayload(buf.readByte(), buf.readVarInt());
	}

	@Override
	public Type<ActionPayload> type() {
		return TYPE;
	}
}

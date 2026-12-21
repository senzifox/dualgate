package dev.senzifox.dualgate.mixin;

import dev.senzifox.dualgate.dialog.DialogResponses;
import dev.senzifox.dualgate.login.ConnectionSource;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class ServerCommonPacketListenerImplMixin implements ConnectionSource {
	@Shadow
	@Final
	protected Connection connection;

	@Inject(
		method = "handleCustomClickAction",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;handleCustomClickAction(Lnet/minecraft/resources/Identifier;Ljava/util/Optional;)V"),
		cancellable = true
	)
	private void dualgate$handleDialogResponse(ServerboundCustomClickActionPacket packet, CallbackInfo callback) {
		if (DialogResponses.handle((ServerCommonPacketListenerImpl) (Object) this, packet.id(), packet.payload())) {
			callback.cancel();
		}
	}

	@Override
	public Connection dualgate$connection() {
		return connection;
	}
}

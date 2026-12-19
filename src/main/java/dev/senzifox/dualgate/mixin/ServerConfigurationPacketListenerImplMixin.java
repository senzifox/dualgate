package dev.senzifox.dualgate.mixin;

import dev.senzifox.dualgate.configuration.ClientInformationSource;
import java.util.Optional;
import net.minecraft.network.protocol.common.ServerboundClientInformationPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerConfigurationPacketListenerImpl.class)
public abstract class ServerConfigurationPacketListenerImplMixin implements ClientInformationSource {
	private ClientInformation dualgate$receivedClientInformation;

	@Inject(method = "handleClientInformation", at = @At("TAIL"))
	private void dualgate$rememberClientInformation(ServerboundClientInformationPacket packet, CallbackInfo callback) {
		dualgate$receivedClientInformation = packet.information();
	}

	@Override
	public Optional<ClientInformation> dualgate$receivedClientInformation() {
		return Optional.ofNullable(dualgate$receivedClientInformation);
	}
}

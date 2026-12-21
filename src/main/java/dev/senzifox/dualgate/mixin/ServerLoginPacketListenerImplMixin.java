package dev.senzifox.dualgate.mixin;

import dev.senzifox.dualgate.Dualgate;
import dev.senzifox.dualgate.DualgateRuntime;
import dev.senzifox.dualgate.login.LoginRoute;
import dev.senzifox.dualgate.login.UnlicensedRouteSource;
import dev.senzifox.dualgate.text.Message;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLoginPacketListenerImpl.class)
public abstract class ServerLoginPacketListenerImplMixin implements UnlicensedRouteSource {
	@Shadow
	@Final
	MinecraftServer server;

	@Shadow
	@Final
	Connection connection;

	@Unique
	private volatile LoginRoute dualgate$route;

	@Unique
	private volatile boolean dualgate$isRouting;

	@Shadow
	public abstract void disconnect(Component reason);

	@Shadow
	public abstract void handleHello(ServerboundHelloPacket packet);

	@Inject(method = "handleHello", at = @At("HEAD"), cancellable = true)
	private void dualgate$awaitLoginRoute(ServerboundHelloPacket packet, CallbackInfo callback) {
		if (dualgate$route != null || connection.isMemoryConnection() || !server.usesAuthentication()) {
			return;
		}
		if (dualgate$isRouting) {
			callback.cancel();
			return;
		}
		Optional<DualgateRuntime> runtime = Dualgate.runtime();
		if (runtime.isEmpty()) {
			return;
		}
		CompletableFuture<LoginRoute> route = runtime.get().loginGate().route(packet.name(), connection);
		if (route.isDone() && !route.isCompletedExceptionally()) {
			LoginRoute decided = route.join();
			if (decided instanceof LoginRoute.Rejected rejected) {
				callback.cancel();
				disconnect(rejected.reason());
			} else {
				dualgate$route = decided;
			}
			return;
		}
		callback.cancel();
		dualgate$isRouting = true;
		route.whenComplete((decided, error) -> dualgate$resumeHello(packet, decided, error, runtime.get()));
	}

	@ModifyArg(
		method = "handleHello",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/util/crypto/SessionKeyExchange$ServerSideFactory;createServerSide(Lio/netty/channel/ChannelId;Ljava/lang/String;IZ)Lnet/minecraft/util/crypto/SessionKeyExchange;"),
		index = 3
	)
	private boolean dualgate$skipAuthenticationRequestForUnlicensed(boolean isAuthenticationRequested) {
		return isAuthenticationRequested && !dualgate$isUnlicensedRoute();
	}

	@Override
	public boolean dualgate$isUnlicensedRoute() {
		return dualgate$route instanceof LoginRoute.Unlicensed;
	}

	@Unique
	private void dualgate$resumeHello(ServerboundHelloPacket packet, LoginRoute decided, Throwable error, DualgateRuntime runtime) {
		if (error != null) {
			Dualgate.LOGGER.error("Failed to route the login of {}", packet.name(), error);
			disconnect(Message.INTERNAL_ERROR.text(runtime.language()));
			return;
		}
		if (!connection.isConnected()) {
			return;
		}
		if (decided instanceof LoginRoute.Rejected rejected) {
			disconnect(rejected.reason());
			return;
		}
		dualgate$route = decided;
		try {
			handleHello(packet);
		} catch (RuntimeException exception) {
			Dualgate.LOGGER.error("Failed to continue the login of {}", packet.name(), exception);
			disconnect(Message.INTERNAL_ERROR.text(runtime.language()));
		}
	}
}

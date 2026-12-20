package dev.senzifox.dualgate.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.authlib.exceptions.AuthenticationUnavailableException;
import com.mojang.authlib.minecraft.SessionService;
import com.mojang.authlib.services.ProfileResult;
import dev.senzifox.dualgate.login.UnlicensedRouteSource;
import java.net.InetAddress;
import java.util.Set;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.server.network.ServerLoginPacketListenerImpl$1")
public abstract class ServerLoginAuthenticationThreadMixin {
	@Shadow
	@Final
	ServerLoginPacketListenerImpl this$0;

	@WrapOperation(
		method = "run",
		at = @At(value = "INVOKE", target = "Lcom/mojang/authlib/minecraft/SessionService;hasJoinedServer(Ljava/lang/String;Ljava/lang/String;Ljava/net/InetAddress;)Lcom/mojang/authlib/services/ProfileResult;")
	)
	private ProfileResult dualgate$skipSessionServerForUnlicensed(SessionService service, String name, String serverHash, InetAddress address, Operation<ProfileResult> original) throws AuthenticationUnavailableException {
		if (((UnlicensedRouteSource) this$0).dualgate$isUnlicensedRoute()) {
			return new ProfileResult(UUIDUtil.createOfflineProfile(name), Set.of());
		}
		return original.call(service, name, serverHash, address);
	}
}

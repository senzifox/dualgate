package dev.senzifox.dualgate.mixin;

import dev.senzifox.dualgate.marker.UnlicensedMarker;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
	@Inject(method = "getTabListDisplayName", at = @At("RETURN"), cancellable = true)
	private void dualgate$markUnlicensedInTabList(CallbackInfoReturnable<Component> callback) {
		ServerPlayer player = (ServerPlayer) (Object) this;
		Component existing = callback.getReturnValue();
		if (existing != null) {
			callback.setReturnValue(UnlicensedMarker.mark(player.getGameProfile(), existing));
			return;
		}
		if (UnlicensedMarker.isMarked(player.getGameProfile())) {
			callback.setReturnValue(player.getDisplayName());
		}
	}
}

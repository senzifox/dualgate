package dev.senzifox.dualgate.dialog;

import dev.senzifox.dualgate.Dualgate;
import dev.senzifox.dualgate.DualgateRuntime;
import dev.senzifox.dualgate.command.PasswordCommand;
import dev.senzifox.dualgate.login.UnlicensedLogin;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

public final class DialogResponses {
	private DialogResponses() {
	}

	public static boolean handle(ServerCommonPacketListenerImpl listener, Identifier id, Optional<Tag> payload) {
		if (!id.getNamespace().equals(Dualgate.MOD_ID)) {
			return false;
		}
		Optional<DualgateRuntime> runtime = Dualgate.runtime();
		if (runtime.isEmpty()) {
			return true;
		}
		CompoundTag inputs = payload.filter(CompoundTag.class::isInstance).map(CompoundTag.class::cast).orElseGet(CompoundTag::new);
		if (listener instanceof ServerConfigurationPacketListenerImpl configuration) {
			runtime.get().pendingLogins().find(configuration.getOwner().name())
				.flatMap(UnlicensedLogin::task)
				.filter(task -> task.isFor(configuration))
				.ifPresent(task -> {
					if (id.equals(PasswordDialogs.SUBMIT_LOGIN)) {
						task.submit(inputs);
					} else if (id.equals(PasswordDialogs.CANCEL_LOGIN)) {
						task.cancel();
					}
				});
		} else if (listener instanceof ServerGamePacketListenerImpl game && id.equals(PasswordDialogs.SUBMIT_PASSWORD_CHANGE)) {
			PasswordCommand.submitChange(runtime.get(), game.player, inputs);
		}
		return true;
	}
}

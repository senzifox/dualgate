package dev.senzifox.dualgate.configuration;

import java.util.Optional;
import net.minecraft.server.level.ClientInformation;

public interface ClientInformationSource {
	Optional<ClientInformation> dualgate$receivedClientInformation();
}

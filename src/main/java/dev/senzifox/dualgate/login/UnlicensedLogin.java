package dev.senzifox.dualgate.login;

import dev.senzifox.dualgate.configuration.PasswordConfigurationTask;
import java.net.InetAddress;
import java.util.Optional;
import net.minecraft.network.Connection;

public final class UnlicensedLogin {
	private final String name;
	private final InetAddress address;
	private final Connection connection;
	private volatile PasswordConfigurationTask task;

	public UnlicensedLogin(String name, InetAddress address, Connection connection) {
		this.name = name;
		this.address = address;
		this.connection = connection;
	}

	public String name() {
		return name;
	}

	public InetAddress address() {
		return address;
	}

	public boolean isConnected() {
		return connection.isConnected();
	}

	public Optional<PasswordConfigurationTask> task() {
		return Optional.ofNullable(task);
	}

	public void attach(PasswordConfigurationTask task) {
		this.task = task;
	}
}

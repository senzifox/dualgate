package dev.senzifox.dualgate;

import dev.senzifox.dualgate.config.ConfigFile;
import dev.senzifox.dualgate.config.DualgateConfig;
import dev.senzifox.dualgate.config.InvalidConfigException;
import dev.senzifox.dualgate.config.Language;
import dev.senzifox.dualgate.credential.LoginLockouts;
import dev.senzifox.dualgate.credential.PasswordHasher;
import dev.senzifox.dualgate.login.LoginGate;
import dev.senzifox.dualgate.login.PendingLogins;
import dev.senzifox.dualgate.session.IpSessions;
import dev.senzifox.dualgate.storage.AccountStore;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.server.MinecraftServer;

public final class DualgateRuntime implements AutoCloseable {
	private static final int HASHING_THREADS = 2;

	private final MinecraftServer server;
	private final ConfigFile configFile;
	private final AccountStore store;
	private final LoginLockouts lockouts = new LoginLockouts();
	private final PendingLogins pendingLogins = new PendingLogins();
	private final IpSessions ipSessions = new IpSessions();
	private final LoginGate loginGate = new LoginGate(this);
	private final ExecutorService hashingExecutor;
	private volatile DualgateConfig config;

	private DualgateRuntime(MinecraftServer server, ConfigFile configFile, DualgateConfig config, AccountStore store) {
		this.server = server;
		this.configFile = configFile;
		this.config = config;
		this.store = store;
		AtomicInteger threadNumber = new AtomicInteger();
		this.hashingExecutor = Executors.newFixedThreadPool(HASHING_THREADS, runnable -> {
			Thread thread = new Thread(runnable, "Dualgate hashing #" + threadNumber.incrementAndGet());
			thread.setDaemon(true);
			return thread;
		});
	}

	public static DualgateRuntime start(MinecraftServer server, ConfigFile configFile) throws InvalidConfigException, IOException {
		DualgateConfig config = configFile.load();
		AccountStore store = AccountStore.open(server.getServerDirectory().resolve("dualgate").resolve("accounts.json"));
		return new DualgateRuntime(server, configFile, config, store);
	}

	public MinecraftServer server() {
		return server;
	}

	public DualgateConfig config() {
		return config;
	}

	public Language language() {
		return config.language();
	}

	public void reloadConfig() throws InvalidConfigException {
		config = configFile.load();
	}

	public AccountStore store() {
		return store;
	}

	public LoginLockouts lockouts() {
		return lockouts;
	}

	public PendingLogins pendingLogins() {
		return pendingLogins;
	}

	public IpSessions ipSessions() {
		return ipSessions;
	}

	public LoginGate loginGate() {
		return loginGate;
	}

	public PasswordHasher passwordHasher() {
		return new PasswordHasher(config.hashIterations());
	}

	public ExecutorService hashingExecutor() {
		return hashingExecutor;
	}

	@Override
	public void close() throws InterruptedException {
		hashingExecutor.shutdown();
		store.close();
	}
}

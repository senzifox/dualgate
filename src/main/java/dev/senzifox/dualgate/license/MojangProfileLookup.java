package dev.senzifox.dualgate.license;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.util.UndashedUuid;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

public final class MojangProfileLookup {
	private static final String LOOKUP_URL = "https://api.minecraftservices.com/minecraft/profile/lookup/name/";
	private static final Duration TIMEOUT = Duration.ofSeconds(5);

	private final HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();

	public CompletableFuture<LicenseVerdict> lookup(String accountName) {
		HttpRequest request = HttpRequest.newBuilder(URI.create(LOOKUP_URL + accountName))
			.timeout(TIMEOUT)
			.header("User-Agent", "Dualgate")
			.header("Accept", "application/json")
			.GET()
			.build();
		return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
			.handle((response, error) -> error != null ? new LicenseVerdict.Unavailable(error.toString()) : verdictOf(response));
	}

	private static LicenseVerdict verdictOf(HttpResponse<String> response) {
		return switch (response.statusCode()) {
			case 200 -> parseProfile(response.body());
			case 204, 404 -> new LicenseVerdict.Unlicensed();
			default -> new LicenseVerdict.Unavailable("HTTP " + response.statusCode());
		};
	}

	private static LicenseVerdict parseProfile(String body) {
		try {
			JsonObject profile = JsonParser.parseString(body).getAsJsonObject();
			return new LicenseVerdict.Licensed(UndashedUuid.fromStringLenient(profile.get("id").getAsString()), profile.get("name").getAsString());
		} catch (RuntimeException exception) {
			return new LicenseVerdict.Unavailable("malformed profile: " + exception.getMessage());
		}
	}
}

package dev.senzifox.dualgate.text;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

public final class Languages {
	public static final String FALLBACK_CODE = "en";

	private static final List<String> BUNDLED_CODES = List.of("en", "ru");
	private static final String BUNDLED_PATH = "/assets/dualgate/lang/";
	private static final Type TEXTS_TYPE = new TypeToken<Map<String, String>>() { }.getType();
	private static final Gson GSON = new Gson();

	private final Map<String, Language> languagesByCode;
	private final Language defaultLanguage;

	private Languages(Map<String, Language> languagesByCode, Language defaultLanguage) {
		this.languagesByCode = languagesByCode;
		this.defaultLanguage = defaultLanguage;
	}

	public static Languages load(Path overrideDirectory, String defaultCode) throws IOException {
		Map<String, Map<String, String>> textsByCode = new HashMap<>();
		for (String code : BUNDLED_CODES) {
			textsByCode.put(code, readBundled(code));
		}
		if (Files.isDirectory(overrideDirectory)) {
			try (Stream<Path> files = Files.list(overrideDirectory)) {
				for (Path file : files.filter(path -> path.getFileName().toString().endsWith(".json")).toList()) {
					String fileName = file.getFileName().toString();
					String code = fileName.substring(0, fileName.length() - ".json".length()).toLowerCase(Locale.ROOT);
					textsByCode.computeIfAbsent(code, ignored -> new HashMap<>()).putAll(readFile(file));
				}
			}
		}
		Map<String, String> fallbackTexts = textsByCode.get(FALLBACK_CODE);
		Map<String, Language> languagesByCode = new HashMap<>();
		textsByCode.forEach((code, texts) -> {
			Map<String, String> complete = new HashMap<>(fallbackTexts);
			complete.putAll(texts);
			languagesByCode.put(code, new Language(code, complete));
		});
		Language defaultLanguage = languagesByCode.get(defaultCode.toLowerCase(Locale.ROOT));
		if (defaultLanguage == null) {
			throw new IOException("language " + defaultCode + " not found, available: " + String.join(", ", languagesByCode.keySet().stream().sorted().toList()));
		}
		return new Languages(languagesByCode, defaultLanguage);
	}

	public Language defaultLanguage() {
		return defaultLanguage;
	}

	public Language forClient(String clientLanguage) {
		String normalized = clientLanguage.toLowerCase(Locale.ROOT);
		Language exact = languagesByCode.get(normalized);
		if (exact != null) {
			return exact;
		}
		int separator = normalized.indexOf('_');
		if (separator > 0) {
			Language general = languagesByCode.get(normalized.substring(0, separator));
			if (general != null) {
				return general;
			}
		}
		return defaultLanguage;
	}

	private static Map<String, String> readBundled(String code) throws IOException {
		try (InputStream stream = Languages.class.getResourceAsStream(BUNDLED_PATH + code + ".json")) {
			if (stream == null) {
				throw new IOException("bundled language " + code + " is missing");
			}
			return read(new InputStreamReader(stream, StandardCharsets.UTF_8));
		}
	}

	private static Map<String, String> readFile(Path file) throws IOException {
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			return read(reader);
		} catch (RuntimeException exception) {
			throw new IOException(file + ": " + exception.getMessage(), exception);
		}
	}

	private static Map<String, String> read(Reader reader) {
		Map<String, String> texts = GSON.fromJson(reader, TEXTS_TYPE);
		return texts == null ? Map.of() : texts;
	}
}

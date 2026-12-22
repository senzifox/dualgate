package dev.senzifox.dualgate.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LanguagesTest {
	private static final Pattern PLACEHOLDER = Pattern.compile("%(\\d+\\$)?[a-z]");

	@TempDir
	Path directory;

	@Test
	void everyMessageHasABundledText() throws Exception {
		Languages languages = Languages.load(directory.resolve("missing"), "en");
		for (String code : new String[] {"en", "ru"}) {
			Language language = languages.forClient(code);
			for (Message message : Message.values()) {
				assertFalse(language.text(message).equals(message.key()), code + " lacks " + message.key());
			}
		}
	}

	@Test
	void everyBundledLanguageHasEveryKeyWithTheSamePlaceholders() throws Exception {
		JsonObject english = bundled("en");
		JsonObject russian = bundled("ru");
		for (Message message : Message.values()) {
			assertTrue(english.has(message.key()), "en lacks " + message.key());
			assertTrue(russian.has(message.key()), "ru lacks " + message.key());
			assertEquals(placeholders(english.get(message.key()).getAsString()), placeholders(russian.get(message.key()).getAsString()), message.key());
		}
		assertEquals(english.keySet(), russian.keySet());
	}

	@Test
	void picksTheClientLanguageByFullCodeThenByPrefix() throws Exception {
		Languages languages = Languages.load(directory.resolve("missing"), "en");
		assertEquals("ru", languages.forClient("ru_ru").code());
		assertEquals("ru", languages.forClient("RU_UA").code());
		assertEquals("en", languages.forClient("en_us").code());
	}

	@Test
	void fallsBackToTheDefaultForUnknownClientLanguages() throws Exception {
		Languages languages = Languages.load(directory.resolve("missing"), "ru");
		assertEquals("ru", languages.forClient("de_de").code());
	}

	@Test
	void overrideFileReplacesTextsAndAddsLanguages() throws Exception {
		Files.writeString(directory.resolve("ru.json"), "{\"cancel\": \"Выход\"}");
		Files.writeString(directory.resolve("de_de.json"), "{\"cancel\": \"Abbrechen\"}");
		Languages languages = Languages.load(directory, "en");
		assertEquals("Выход", languages.forClient("ru_ru").text(Message.CANCEL));
		assertEquals(Message.DISCONNECT.format(languages.forClient("ru_ru")), languages.forClient("ru_ru").text(Message.DISCONNECT));
		assertEquals("Abbrechen", languages.forClient("de_de").text(Message.CANCEL));
		assertEquals(languages.forClient("en").text(Message.SUBMIT), languages.forClient("de_de").text(Message.SUBMIT));
	}

	@Test
	void rejectsUnknownDefaultLanguage() {
		assertThrows(IOException.class, () -> Languages.load(directory.resolve("missing"), "xx"));
	}

	private static JsonObject bundled(String code) throws IOException {
		try (InputStream stream = LanguagesTest.class.getResourceAsStream("/assets/dualgate/lang/" + code + ".json")) {
			assertNotNull(stream, code + ".json is not bundled");
			return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	private static List<String> placeholders(String text) {
		Matcher matcher = PLACEHOLDER.matcher(text);
		return matcher.results().map(result -> result.group()).sorted().toList();
	}
}

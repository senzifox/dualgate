package dev.senzifox.dualgate.text;

import java.util.Map;

public record Language(String code, Map<String, String> texts) {
	public Language {
		texts = Map.copyOf(texts);
	}

	public String text(Message message) {
		return texts.getOrDefault(message.key(), message.key());
	}
}

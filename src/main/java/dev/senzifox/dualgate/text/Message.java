package dev.senzifox.dualgate.text;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public enum Message {
	INVALID_NAME,
	LICENSE_CHECK_UNAVAILABLE,
	UNLICENSED_DISABLED,
	NOT_ALLOWED,
	NAME_CASE_MISMATCH,
	ALREADY_ONLINE,
	ALREADY_LOGGING_IN,
	LOCKED_OUT,
	TOO_MANY_LOOKUPS,
	LOGIN_TIMEOUT,
	LOGIN_CANCELLED,
	INTERNAL_ERROR,
	LOGIN_TITLE,
	LOGIN_BODY,
	REGISTRATION_TITLE,
	REGISTRATION_BODY,
	PASSWORD_LABEL,
	CONFIRMATION_LABEL,
	CURRENT_PASSWORD_LABEL,
	NEW_PASSWORD_LABEL,
	SUBMIT,
	DISCONNECT,
	CANCEL,
	WRONG_PASSWORD,
	PASSWORD_TOO_SHORT,
	PASSWORD_TOO_LONG,
	PASSWORD_MISMATCH,
	PASSWORD_CHANGE_TITLE,
	PASSWORD_CHANGED,
	WRONG_CURRENT_PASSWORD,
	PASSWORD_CHANGE_FAILED,
	ONLY_UNLICENSED_HAVE_PASSWORDS,
	ALLOWED,
	ALREADY_ALLOWED,
	ALREADY_REGISTERED,
	LICENSED_NAME,
	DISALLOWED,
	NOT_ALLOWED_YET,
	PASSWORD_RESET,
	NO_ACCOUNT,
	LOGGED_OUT,
	SESSION_REVOKED,
	NO_SESSION,
	LICENSED_ID_UNKNOWN,
	MIGRATION_PLAYER_ONLINE,
	MIGRATION_TARGET_EXISTS,
	MIGRATED,
	LEDGER_MIGRATED,
	LEDGER_FAILED,
	ACCOUNT_LIST,
	ALLOWLIST,
	EMPTY_LIST,
	CONFIG_RELOADED,
	CONFIG_RELOAD_FAILED;

	public String key() {
		return name().toLowerCase(Locale.ROOT);
	}

	public String format(Language language, Object... arguments) {
		String template = language.text(this);
		return arguments.length == 0 ? template : template.formatted(arguments);
	}

	public MutableComponent text(Language language, Object... arguments) {
		return Component.literal(format(language, arguments));
	}
}

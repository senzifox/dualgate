package dev.senzifox.dualgate.text;

import dev.senzifox.dualgate.config.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public enum Message {
	INVALID_NAME(
		"Your name must be 3 to 16 Latin letters, digits or underscores.",
		"Ник должен состоять из 3–16 латинских букв, цифр или подчёркиваний."
	),
	LICENSE_CHECK_UNAVAILABLE(
		"Could not check your name with Mojang. Try again later.",
		"Не удалось проверить ник через Mojang. Попробуй позже."
	),
	UNLICENSED_DISABLED(
		"This server only accepts licensed accounts.",
		"Сервер принимает только лицензионные аккаунты."
	),
	NOT_ALLOWED(
		"The name %s is not allowed yet. Ask an admin to run /dualgate allow %s.",
		"Ник %s ещё не допущен. Попроси админа выполнить /dualgate allow %s."
	),
	NAME_CASE_MISMATCH(
		"Join as %s: letter case matters.",
		"Заходи под ником %s: регистр букв важен."
	),
	ALREADY_ONLINE(
		"A player with this name is already on the server.",
		"Игрок с таким ником уже на сервере."
	),
	ALREADY_LOGGING_IN(
		"Someone is already logging in with this name.",
		"С этим ником уже кто-то входит."
	),
	LOCKED_OUT(
		"Too many wrong passwords. Try again in %s s.",
		"Слишком много неверных паролей. Попробуй через %s с."
	),
	TOO_MANY_LOOKUPS(
		"Too many connections from your address. Try again in a minute.",
		"Слишком много подключений с твоего адреса. Попробуй через минуту."
	),
	LOGIN_TIMEOUT(
		"The password was not entered in time.",
		"Пароль не введён вовремя."
	),
	LOGIN_CANCELLED(
		"You left the login screen.",
		"Ты вышел с экрана входа."
	),
	INTERNAL_ERROR(
		"Login failed because of a server error.",
		"Вход не удался из-за ошибки сервера."
	),
	LOGIN_TITLE(
		"Login",
		"Вход"
	),
	LOGIN_BODY(
		"Enter the password for %s.",
		"Введи пароль для %s."
	),
	REGISTRATION_TITLE(
		"Registration",
		"Регистрация"
	),
	REGISTRATION_BODY(
		"The name %s has no password yet. Choose one: you will need it every time you join. The password is visible while you type, and it should not match your passwords elsewhere.",
		"У ника %s ещё нет пароля. Придумай его: он понадобится при каждом входе. Пароль виден при вводе и не должен совпадать с паролями от других сервисов."
	),
	PASSWORD_LABEL(
		"Password",
		"Пароль"
	),
	CONFIRMATION_LABEL(
		"Repeat the password",
		"Повтори пароль"
	),
	CURRENT_PASSWORD_LABEL(
		"Current password",
		"Текущий пароль"
	),
	NEW_PASSWORD_LABEL(
		"New password",
		"Новый пароль"
	),
	SUBMIT(
		"Continue",
		"Продолжить"
	),
	DISCONNECT(
		"Disconnect",
		"Отключиться"
	),
	CANCEL(
		"Cancel",
		"Отмена"
	),
	WRONG_PASSWORD(
		"Wrong password. Attempts left: %s.",
		"Неверный пароль. Осталось попыток: %s."
	),
	PASSWORD_TOO_SHORT(
		"The password must be at least %s characters long.",
		"Пароль должен быть не короче %s символов."
	),
	PASSWORD_TOO_LONG(
		"The password must be at most %s characters long.",
		"Пароль должен быть не длиннее %s символов."
	),
	PASSWORD_MISMATCH(
		"The passwords do not match.",
		"Пароли не совпадают."
	),
	PASSWORD_CHANGE_TITLE(
		"Change password",
		"Смена пароля"
	),
	PASSWORD_CHANGED(
		"Password changed.",
		"Пароль изменён."
	),
	WRONG_CURRENT_PASSWORD(
		"The current password is wrong.",
		"Текущий пароль неверный."
	),
	PASSWORD_CHANGE_FAILED(
		"Could not change the password because of a server error.",
		"Не удалось сменить пароль из-за ошибки сервера."
	),
	ONLY_UNLICENSED_HAVE_PASSWORDS(
		"Licensed accounts log in through Mojang and have no password here.",
		"Лицензионные аккаунты входят через Mojang, пароля здесь у них нет."
	),
	ALLOWED(
		"%s can now register.",
		"%s теперь может зарегистрироваться."
	),
	ALREADY_ALLOWED(
		"%s is already allowed to register.",
		"%s уже может зарегистрироваться."
	),
	ALREADY_REGISTERED(
		"%s already has a password.",
		"У %s уже есть пароль."
	),
	LICENSED_NAME(
		"%s is a licensed name: it joins through Mojang and needs no password.",
		"%s — лицензионный ник: он входит через Mojang, пароль ему не нужен."
	),
	DISALLOWED(
		"%s can no longer register.",
		"%s больше не может зарегистрироваться."
	),
	NOT_ALLOWED_YET(
		"%s is not on the allowlist.",
		"%s нет в списке допущенных."
	),
	PASSWORD_RESET(
		"The password of %s was reset. They will choose a new one on their next join.",
		"Пароль %s сброшен. Новый пароль игрок задаст при следующем входе."
	),
	NO_ACCOUNT(
		"%s has no password.",
		"У %s нет пароля."
	),
	LOGGED_OUT(
		"You are logged out. Enter your password on the next join.",
		"Вы вышли. При следующем входе нужно ввести пароль."
	),
	SESSION_REVOKED(
		"The session of %s was revoked.",
		"Сессия %s сброшена."
	),
	NO_SESSION(
		"%s has no open session.",
		"У %s нет открытой сессии."
	),
	LICENSED_ID_UNKNOWN(
		"The licensed uuid of %s is not known yet: pass it as the second argument.",
		"Лицензионный uuid %s пока неизвестен: передайте его вторым аргументом."
	),
	MIGRATION_PLAYER_ONLINE(
		"Both the unlicensed and the licensed accounts must be offline.",
		"Нелицензионный и лицензионный аккаунты должны быть вне сети."
	),
	MIGRATION_TARGET_EXISTS(
		"Nothing moved: %s already exists for the licensed account.",
		"Ничего не перенесено: у лицензионного аккаунта уже есть %s."
	),
	MIGRATED(
		"%s moved to %s: %s files. The password is deleted.",
		"%s перенесён на %s: файлов %s. Пароль удалён."
	),
	ACCOUNT_LIST(
		"Accounts (%s): %s",
		"Аккаунты (%s): %s"
	),
	ALLOWLIST(
		"Allowed to register (%s): %s",
		"Допущены к регистрации (%s): %s"
	),
	EMPTY_LIST(
		"none",
		"нет"
	),
	CONFIG_RELOADED(
		"Config reloaded.",
		"Конфиг перечитан."
	),
	CONFIG_RELOAD_FAILED(
		"Config not reloaded: %s",
		"Конфиг не перечитан: %s"
	);

	private final String english;
	private final String russian;

	Message(String english, String russian) {
		this.english = english;
		this.russian = russian;
	}

	public String format(Language language, Object... arguments) {
		String template = language == Language.RU ? russian : english;
		return arguments.length == 0 ? template : template.formatted(arguments);
	}

	public MutableComponent text(Language language, Object... arguments) {
		return Component.literal(format(language, arguments));
	}
}

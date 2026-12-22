package dev.senzifox.dualgate.dialog;

import dev.senzifox.dualgate.Dualgate;
import dev.senzifox.dualgate.config.DualgateConfig;
import dev.senzifox.dualgate.text.Language;
import dev.senzifox.dualgate.credential.PasswordRules.PasswordProblem;
import dev.senzifox.dualgate.text.Message;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.dialog.input.TextInput;

public final class PasswordDialogs {
	public static final Identifier SUBMIT_LOGIN = Identifier.fromNamespaceAndPath(Dualgate.MOD_ID, "submit_login");
	public static final Identifier CANCEL_LOGIN = Identifier.fromNamespaceAndPath(Dualgate.MOD_ID, "cancel_login");
	public static final Identifier SUBMIT_PASSWORD_CHANGE = Identifier.fromNamespaceAndPath(Dualgate.MOD_ID, "submit_password_change");
	public static final String PASSWORD_INPUT = "password";
	public static final String CONFIRMATION_INPUT = "confirmation";
	public static final String CURRENT_PASSWORD_INPUT = "current_password";

	private static final int BODY_WIDTH = 300;
	private static final int INPUT_WIDTH = 200;
	private static final int BUTTON_WIDTH = 150;

	private PasswordDialogs() {
	}

	public static Dialog login(Language language, String name, Optional<Component> problem) {
		return loginPhaseDialog(
			language,
			Message.LOGIN_TITLE,
			body(Message.LOGIN_BODY.text(language, name), problem),
			List.of(passwordInput(PASSWORD_INPUT, Message.PASSWORD_LABEL, language))
		);
	}

	public static Dialog registration(Language language, String name, Optional<Component> problem) {
		return loginPhaseDialog(
			language,
			Message.REGISTRATION_TITLE,
			List.of(problem.map(PasswordDialogs::problemBody).orElseGet(() -> new PlainMessage(Message.REGISTRATION_BODY.text(language, name), BODY_WIDTH))),
			List.of(
				passwordInput(PASSWORD_INPUT, Message.PASSWORD_LABEL, language),
				passwordInput(CONFIRMATION_INPUT, Message.CONFIRMATION_LABEL, language)
			)
		);
	}

	public static Dialog passwordChange(Language language, Optional<Component> problem) {
		CommonDialogData common = new CommonDialogData(
			Message.PASSWORD_CHANGE_TITLE.text(language),
			Optional.empty(),
			true,
			false,
			DialogAction.CLOSE,
			problem.map(PasswordDialogs::problemBody).map(List::of).orElse(List.of()),
			List.of(
				passwordInput(CURRENT_PASSWORD_INPUT, Message.CURRENT_PASSWORD_LABEL, language),
				passwordInput(PASSWORD_INPUT, Message.NEW_PASSWORD_LABEL, language),
				passwordInput(CONFIRMATION_INPUT, Message.CONFIRMATION_LABEL, language)
			)
		);
		ActionButton cancel = new ActionButton(new CommonButtonData(Message.CANCEL.text(language), BUTTON_WIDTH), Optional.empty());
		return new MultiActionDialog(common, List.of(customButton(Message.SUBMIT, language, SUBMIT_PASSWORD_CHANGE)), Optional.of(cancel), 1);
	}

	public static Component describe(PasswordProblem problem, DualgateConfig config, Language language) {
		return switch (problem) {
			case TOO_SHORT -> Message.PASSWORD_TOO_SHORT.text(language, config.passwordMinLength());
			case TOO_LONG -> Message.PASSWORD_TOO_LONG.text(language, DualgateConfig.PASSWORD_MAX_LENGTH);
			case MISMATCH -> Message.PASSWORD_MISMATCH.text(language);
		};
	}

	private static Dialog loginPhaseDialog(Language language, Message title, List<DialogBody> body, List<Input> inputs) {
		CommonDialogData common = new CommonDialogData(
			title.text(language),
			Optional.empty(),
			false,
			false,
			DialogAction.WAIT_FOR_RESPONSE,
			body,
			inputs
		);
		return new MultiActionDialog(
			common,
			List.of(customButton(Message.SUBMIT, language, SUBMIT_LOGIN)),
			Optional.of(customButton(Message.DISCONNECT, language, CANCEL_LOGIN)),
			1
		);
	}

	private static List<DialogBody> body(Component text, Optional<Component> problem) {
		List<DialogBody> body = new ArrayList<>();
		body.add(new PlainMessage(text, BODY_WIDTH));
		problem.map(PasswordDialogs::problemBody).ifPresent(body::add);
		return body;
	}

	private static DialogBody problemBody(Component problem) {
		return new PlainMessage(problem.copy().withStyle(ChatFormatting.RED), BODY_WIDTH);
	}

	private static Input passwordInput(String key, Message label, Language language) {
		return new Input(key, new TextInput(INPUT_WIDTH, label.text(language), true, "", DualgateConfig.PASSWORD_MAX_LENGTH, Optional.empty()));
	}

	private static ActionButton customButton(Message label, Language language, Identifier id) {
		return new ActionButton(new CommonButtonData(label.text(language), BUTTON_WIDTH), Optional.of(new CustomAll(id, Optional.empty())));
	}
}

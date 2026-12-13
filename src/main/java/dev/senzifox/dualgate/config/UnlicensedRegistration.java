package dev.senzifox.dualgate.config;

import com.google.gson.annotations.SerializedName;

public enum UnlicensedRegistration {
	@SerializedName("open")
	OPEN,
	@SerializedName("allowlist")
	ALLOWLIST
}

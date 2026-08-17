package com.dwarfcraft.client.screen;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * English, as the mod and the game actually ship it, installed into a test JVM.
 *
 * <p>A geometry test that ran on raw translation keys would be measuring the wrong strings — a key
 * is not the length of its sentence, and the readout block's height is the number of lines the
 * sentences wrap to. Both files are read from where they really live: vanilla's out of the client
 * jar on the classpath, ours off disk.
 */
final class ShippedLanguage extends Language {
	private static final String VANILLA = "assets/minecraft/lang/en_us.json";

	private static final Path MOD =
			Path.of("src/main/resources/assets/dwarfcraft/lang/en_us.json");

	private final Map<String, String> entries;

	private ShippedLanguage(Map<String, String> entries) {
		this.entries = entries;
	}

	/** Idempotent: the language is global state and every geometry test wants the same one. */
	static void install() {
		if (Language.getInstance() instanceof ShippedLanguage) {
			return;
		}

		Map<String, String> entries = new HashMap<>();

		try (InputStream vanilla =
				ShippedLanguage.class.getClassLoader().getResourceAsStream(VANILLA)) {
			if (vanilla == null) {
				throw new IllegalStateException(VANILLA + " is not on the test classpath");
			}

			Language.loadFromJson(vanilla, entries::put);

			try (InputStream mod = Files.newInputStream(MOD)) {
				Language.loadFromJson(mod, entries::put);
			}
		} catch (IOException failed) {
			throw new UncheckedIOException(failed);
		}

		Language.inject(new ShippedLanguage(entries));
	}

	@Override
	public String getOrDefault(String key, String fallback) {
		return entries.getOrDefault(key, fallback);
	}

	@Override
	public boolean has(String key) {
		return entries.containsKey(key);
	}

	@Override
	public boolean isDefaultRightToLeft() {
		return false;
	}

	@Override
	public FormattedCharSequence getVisualOrder(FormattedText text) {
		return Language.DEFAULT_INSTANCE.getVisualOrder(text);
	}
}

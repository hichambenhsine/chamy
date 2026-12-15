package io.github.hichambenhsine.chamy.cli.ui;

import org.jline.terminal.Terminal;

import java.nio.charset.StandardCharsets;
import java.util.Map;

public enum PaletteGlyphs {
    UNICODE("─", "▸", ">", "·"),
    ASCII("-", ">", ">", "|");

    public final String horizontal;
    public final String activePointer;
    public final String promptChevron;
    public final String separator;

    PaletteGlyphs(String horizontal, String activePointer, String promptChevron, String separator) {
        this.horizontal = horizontal;
        this.activePointer = activePointer;
        this.promptChevron = promptChevron;
        this.separator = separator;
    }

    public static PaletteGlyphs resolve(Terminal terminal) {
        return resolve(terminal, System.getenv());
    }

    public static PaletteGlyphs resolve(Terminal terminal, Map<String, String> env) {
        if (terminal == null) {
            return ASCII;
        }
        String type = terminal.getType();
        if (Terminal.TYPE_DUMB.equals(type) || Terminal.TYPE_DUMB_COLOR.equals(type)) {
            return ASCII;
        }
        if (StandardCharsets.UTF_8.equals(terminal.encoding())) {
            return UNICODE;
        }
        if (env != null && (hasText(env.get("WT_SESSION"))
                || hasText(env.get("TERM_PROGRAM"))
                || hasText(env.get("TERMINAL_EMULATOR")))) {
            return UNICODE;
        }
        return ASCII;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
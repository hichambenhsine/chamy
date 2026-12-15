package io.github.hichambenhsine.chamy.cli.ui.theme;

import io.github.hichambenhsine.chamy.cli.ui.PaletteTheme;
import io.github.hichambenhsine.chamy.domain.model.TechStack;
import org.jline.utils.AttributedStyle;

import java.util.List;

public class ChameleonAnsiTheme implements PaletteTheme {

    private static final List<Integer> FALLBACK_ANSI_COLORS = List.of(
            AttributedStyle.CYAN,
            AttributedStyle.YELLOW,
            AttributedStyle.GREEN,
            AttributedStyle.MAGENTA
    );

    @Override
    public String id() {
        return "chameleon";
    }

    @Override
    public AttributedStyle brandStyle() {
        return AttributedStyle.DEFAULT.foreground(AttributedStyle.CYAN).bold();
    }

    @Override
    public AttributedStyle branchStyle() {
        return AttributedStyle.DEFAULT.foreground(AttributedStyle.MAGENTA);
    }

    @Override
    public AttributedStyle stackStyle(TechStack stack) {
        if (stack == null) {
            return AttributedStyle.DEFAULT;
        }
        return switch (stack.id()) {
            case "GIT" -> AttributedStyle.DEFAULT.foreground(AttributedStyle.YELLOW);
            case "MAVEN" -> AttributedStyle.DEFAULT.foreground(AttributedStyle.MAGENTA);
            case "NODE" -> AttributedStyle.DEFAULT.foreground(AttributedStyle.GREEN);
            case "DOCKER" -> AttributedStyle.DEFAULT.foreground(AttributedStyle.CYAN);
            case "EXEC" -> AttributedStyle.DEFAULT.foreground(AttributedStyle.WHITE).faint();
            default -> {
                int idx = Math.floorMod(stack.id().hashCode(), FALLBACK_ANSI_COLORS.size());
                yield AttributedStyle.DEFAULT.foreground(FALLBACK_ANSI_COLORS.get(idx));
            }
        };
    }

    @Override
    public AttributedStyle activeStackTagStyle(TechStack stack) {
        if (stack == null || "EXEC".equals(stack.id())) {
            return AttributedStyle.DEFAULT.foreground(AttributedStyle.CYAN).bold().inverse();
        }
        return stackStyle(stack).bold().inverse();
    }

    @Override
    public AttributedStyle textPrimary() {
        return AttributedStyle.DEFAULT;
    }

    @Override
    public AttributedStyle textSelected() {
        return AttributedStyle.DEFAULT.foreground(AttributedStyle.WHITE).bold();
    }

    @Override
    public AttributedStyle textSecondary() {
        return AttributedStyle.DEFAULT.faint();
    }

    @Override
    public AttributedStyle textSelectedSecondary() {
        return AttributedStyle.DEFAULT.foreground(AttributedStyle.CYAN);
    }

    @Override
    public AttributedStyle placeholderStyle() {
        return AttributedStyle.DEFAULT.faint();
    }

    @Override
    public AttributedStyle matchHighlightStyle() {
        return AttributedStyle.DEFAULT.foreground(AttributedStyle.CYAN).bold();
    }

    @Override
    public AttributedStyle errorStyle() {
        return AttributedStyle.DEFAULT.foreground(AttributedStyle.RED);
    }

    @Override
    public AttributedStyle previewCommandStyle() {
        return AttributedStyle.DEFAULT.foreground(AttributedStyle.GREEN);
    }

    @Override
    public AttributedStyle previewDirectoryStyle() {
        return AttributedStyle.DEFAULT.faint();
    }
}
package io.github.hichambenhsine.chamy.cli.ui;

import io.github.hichambenhsine.chamy.domain.model.TechStack;
import org.jline.utils.AttributedStyle;

/**
 * SPI for Chamy TUI visual themes.
 * Additional themes can be plugged in via META-INF/services without modifying renderer or presenter code.
 */
public interface PaletteTheme {

    String id();

    AttributedStyle brandStyle();

    AttributedStyle branchStyle();

    AttributedStyle stackStyle(TechStack stack);

    AttributedStyle activeStackTagStyle(TechStack stack);

    AttributedStyle textPrimary();

    AttributedStyle textSelected();

    AttributedStyle textSecondary();

    AttributedStyle textSelectedSecondary();

    AttributedStyle placeholderStyle();

    AttributedStyle matchHighlightStyle();

    AttributedStyle errorStyle();

    AttributedStyle previewCommandStyle();

    AttributedStyle previewDirectoryStyle();

    default AttributedStyle chameleonAccent(TechStack hoveredStack) {
        if (hoveredStack == null || "EXEC".equals(hoveredStack.id())) {
            return brandStyle();
        }
        return stackStyle(hoveredStack).bold();
    }
}
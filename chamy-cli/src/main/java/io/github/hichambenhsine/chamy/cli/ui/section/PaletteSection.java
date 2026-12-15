package io.github.hichambenhsine.chamy.cli.ui.section;

import io.github.hichambenhsine.chamy.cli.ui.PaletteRenderContext;
import org.jline.utils.AttributedString;

import java.util.List;

/**
 * SPI for modular, ordered TUI palette sections.
 * New UI sections can be added via META-INF/services without modifying existing sections or renderer logic.
 */
public interface PaletteSection {

    int order();

    default int fixedChromeLines() {
        return 0;
    }

    List<AttributedString> render(PaletteRenderContext context);
}
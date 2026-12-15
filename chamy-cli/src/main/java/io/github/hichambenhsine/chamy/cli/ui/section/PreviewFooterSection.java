package io.github.hichambenhsine.chamy.cli.ui.section;

import io.github.hichambenhsine.chamy.cli.ui.*;
import io.github.hichambenhsine.chamy.domain.model.ContextualAction;
import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;

import java.util.List;
import java.util.Optional;

public class PreviewFooterSection implements PaletteSection {

    @Override
    public int order() {
        return 50;
    }

    @Override
    public int fixedChromeLines() {
        return 3;
    }

    @Override
    public List<AttributedString> render(PaletteRenderContext context) {
        PaletteTheme theme = context.theme();
        PaletteGlyphs glyphs = context.glyphs();
        int width = context.contentWidth();

        AttributedString spacer = AttributedString.EMPTY;
        AttributedString previewLine = buildPreviewLine(context.selectedAction(), width, theme);
        AttributedString hintsLine = new AttributedStringBuilder()
                .style(theme.textSecondary())
                .append("  Up/Down Navigate ")
                .append(glyphs.separator)
                .append(" Enter Run ")
                .append(glyphs.separator)
                .append(" Ctrl+U Clear ")
                .append(glyphs.separator)
                .append(" Esc Cancel")
                .toAttributedString();

        return List.of(spacer, previewLine, hintsLine);
    }

    private AttributedString buildPreviewLine(Optional<ContextualAction> selectedAction,
                                              int width,
                                              PaletteTheme theme) {
        if (selectedAction.isEmpty()) {
            return new AttributedStringBuilder()
                    .style(theme.textSecondary())
                    .append("  $ -")
                    .toAttributedString();
        }

        ContextualAction action = selectedAction.get();
        String cmd = UiTextUtils.sanitizeSingleLine(action.rawCommand());
        String dir = UiTextUtils.compactPath(action.executionDirectory(), 28);
        String dirPart = "  @ " + dir;

        int maxCmdLen = Math.max(12, width - 4 - dirPart.length());
        String clippedCmd = UiTextUtils.clipText(cmd, maxCmdLen);
        int gap = Math.max(2, width - 4 - clippedCmd.length() - dirPart.length());

        return new AttributedStringBuilder()
                .style(theme.previewCommandStyle()).append("  $ ").append(clippedCmd)
                .style(theme.previewDirectoryStyle()).append(" ".repeat(gap)).append("@ ").append(dir)
                .toAttributedString();
    }
}
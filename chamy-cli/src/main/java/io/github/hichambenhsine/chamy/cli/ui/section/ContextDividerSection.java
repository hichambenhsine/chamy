package io.github.hichambenhsine.chamy.cli.ui.section;

import io.github.hichambenhsine.chamy.cli.ui.*;
import io.github.hichambenhsine.chamy.domain.model.WorkspaceContext;
import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;

import java.util.List;

public class ContextDividerSection implements PaletteSection {

    @Override
    public int order() {
        return 30;
    }

    @Override
    public int fixedChromeLines() {
        return 1;
    }

    @Override
    public List<AttributedString> render(PaletteRenderContext context) {
        PaletteTheme theme = context.theme();
        PaletteGlyphs glyphs = context.glyphs();
        AttributedStyle accent = context.chameleonAccent();
        int width = context.contentWidth();

        AttributedStringBuilder left = new AttributedStringBuilder();
        WorkspaceContext ws = context.workspaceContext();
        String branch = (ws != null) ? ws.getMetadata("git.branch") : null;
        if (branch != null && !branch.isBlank()) {
            String safeBranch = UiTextUtils.clipText(UiTextUtils.sanitizeSingleLine(branch), Math.max(12, width / 3));
            left.style(accent).append(glyphs.horizontal.repeat(3))
                    .style(theme.textSecondary()).append(" branch: ")
                    .style(theme.branchStyle().bold()).append(safeBranch)
                    .append(' ');
        }

        String status = StackStyleResolver.formatStatusSummary(
                context.scrollOffset(),
                context.visibleCount(),
                context.displayedActions().size(),
                !context.query().isBlank()
        );
        AttributedStringBuilder right = new AttributedStringBuilder()
                .style(accent).append(' ').append(status).append(' ')
                .style(accent).append(glyphs.horizontal.repeat(3));

        int fill = width - left.columnLength() - right.columnLength();
        if (fill < 2) {
            String fallback = glyphs.horizontal.repeat(Math.max(1, width - status.length() - 2)) + " " + status + " ";
            return List.of(new AttributedStringBuilder()
                    .style(accent)
                    .append(UiTextUtils.clipText(fallback, width))
                    .toAttributedString());
        }

        return List.of(new AttributedStringBuilder()
                .append(left.toAttributedString())
                .style(accent).append(glyphs.horizontal.repeat(fill))
                .append(right.toAttributedString())
                .toAttributedString());
    }
}
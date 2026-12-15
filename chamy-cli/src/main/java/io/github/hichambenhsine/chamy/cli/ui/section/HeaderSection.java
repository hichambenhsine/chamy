package io.github.hichambenhsine.chamy.cli.ui.section;

import io.github.hichambenhsine.chamy.cli.ui.*;
import io.github.hichambenhsine.chamy.domain.model.TechStack;
import io.github.hichambenhsine.chamy.domain.model.WorkspaceContext;
import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;

import java.util.Comparator;
import java.util.List;

public class HeaderSection implements PaletteSection {

    @Override
    public int order() {
        return 10;
    }

    @Override
    public int fixedChromeLines() {
        return 1;
    }

    @Override
    public List<AttributedString> render(PaletteRenderContext context) {
        PaletteTheme theme = context.theme();
        PaletteGlyphs glyphs = context.glyphs();
        WorkspaceContext ws = context.workspaceContext();

        AttributedStringBuilder left = new AttributedStringBuilder()
                .style(theme.brandStyle()).append("chamy");

        if (ws != null && !ws.detectedStacks().isEmpty()) {
            List<TechStack> sortedStacks = ws.detectedStacks().stream()
                    .sorted(Comparator.comparing(TechStack::id))
                    .toList();

            left.append("  ");
            for (int i = 0; i < sortedStacks.size(); i++) {
                if (i > 0) {
                    left.style(theme.textSecondary()).append(' ').append(glyphs.separator).append(' ');
                }
                TechStack stack = sortedStacks.get(i);
                left.style(theme.stackStyle(stack).bold()).append(stack.id());
            }
        }

        if (ws != null) {
            String dirLabel = UiTextUtils.compactPath(ws.currentDirectory(), 34);
            int gap = context.contentWidth() - left.columnLength() - dirLabel.length();
            if (gap >= 2) {
                left.style(theme.textSecondary())
                        .append(" ".repeat(gap))
                        .append(dirLabel);
            }
        }

        return List.of(left.toAttributedString());
    }
}
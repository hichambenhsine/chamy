package io.github.hichambenhsine.chamy.cli.ui.section;

import io.github.hichambenhsine.chamy.cli.ui.*;
import io.github.hichambenhsine.chamy.domain.model.ContextualAction;
import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;

import java.util.ArrayList;
import java.util.List;

public class ActionListSection implements PaletteSection {

    private static final int TWO_COLUMN_MIN_WIDTH = 56;

    @Override
    public int order() {
        return 40;
    }

    @Override
    public List<AttributedString> render(PaletteRenderContext context) {
        PaletteTheme theme = context.theme();
        List<ContextualAction> actions = context.displayedActions();
        if (actions.isEmpty()) {
            return List.of(new AttributedStringBuilder()
                    .style(theme.errorStyle())
                    .append("  No matching actions. Press ESC to cancel or refine your query.")
                    .toAttributedString());
        }

        int maxStackLen = StackStyleResolver.computeMaxStackIdLength(actions);
        int end = Math.min(actions.size(), context.scrollOffset() + context.maxVisibleItems());
        String[] queryTerms = UiTextUtils.extractQueryTerms(context.query());
        AttributedStyle chameleonAccent = context.chameleonAccent();

        List<AttributedString> rows = new ArrayList<>(Math.max(1, end - context.scrollOffset()));
        for (int i = context.scrollOffset(); i < end; i++) {
            ContextualAction item = actions.get(i);
            boolean selected = (i == context.selectedIndex());
            rows.add(renderRow(item, selected, maxStackLen, context.contentWidth(), queryTerms, theme, context.glyphs(), chameleonAccent));
        }
        return rows;
    }

    private AttributedString renderRow(
            ContextualAction item,
            boolean selected,
            int maxStackLen,
            int contentWidth,
            String[] queryTerms,
            PaletteTheme theme,
            PaletteGlyphs glyphs,
            AttributedStyle chameleonAccent
    ) {
        AttributedStringBuilder row = new AttributedStringBuilder();

        if (selected) {
            row.style(chameleonAccent).append(glyphs.activePointer).append(' ');
        } else {
            row.style(AttributedStyle.DEFAULT).append("  ");
        }

        String tagText = selected
                ? StackStyleResolver.formatActiveTag(item.stack(), maxStackLen)
                : StackStyleResolver.formatPassiveTag(item.stack(), maxStackLen);
        AttributedStyle tagStyle = selected
                ? theme.activeStackTagStyle(item.stack())
                : theme.stackStyle(item.stack());

        row.style(tagStyle).append(tagText)
                .style(AttributedStyle.DEFAULT).append("  ");

        String description = UiTextUtils.sanitizeSingleLine(item.description());
        String rawCommand = UiTextUtils.sanitizeSingleLine(item.rawCommand());
        int prefixWidth = 2 + tagText.length() + 2;
        int remaining = Math.max(8, contentWidth - prefixWidth);

        AttributedStyle descBase = selected ? theme.textSelected() : theme.textPrimary();
        AttributedStyle matchStyle = theme.matchHighlightStyle();

        if (contentWidth < TWO_COLUMN_MIN_WIDTH) {
            String clippedDesc = UiTextUtils.clipText(description, remaining);
            UiTextUtils.appendHighlightedText(row, clippedDesc, queryTerms, descBase, matchStyle);
            return row.toAttributedString();
        }

        int cmdWidth = Math.min(38, Math.max(18, (remaining * 36) / 100));
        int descWidth = Math.max(10, remaining - cmdWidth - 3);

        String clippedDesc = UiTextUtils.clipText(description, descWidth);
        UiTextUtils.appendHighlightedText(row, clippedDesc, queryTerms, descBase, matchStyle);

        int pad = Math.max(0, descWidth - clippedDesc.length()) + 3;
        row.style(AttributedStyle.DEFAULT).append(" ".repeat(pad));

        String clippedCmd = UiTextUtils.clipText(rawCommand, cmdWidth);
        AttributedStyle cmdBase = selected ? theme.textSelectedSecondary() : theme.textSecondary();
        UiTextUtils.appendHighlightedText(row, clippedCmd, queryTerms, cmdBase, matchStyle);

        return row.toAttributedString();
    }
}
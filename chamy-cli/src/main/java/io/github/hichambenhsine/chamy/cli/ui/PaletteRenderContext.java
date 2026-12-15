package io.github.hichambenhsine.chamy.cli.ui;

import io.github.hichambenhsine.chamy.domain.model.ContextualAction;
import io.github.hichambenhsine.chamy.domain.model.WorkspaceContext;
import org.jline.utils.AttributedStyle;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record PaletteRenderContext(
        WorkspaceContext workspaceContext,
        String query,
        List<ContextualAction> displayedActions,
        int selectedIndex,
        int scrollOffset,
        int maxVisibleItems,
        int contentWidth,
        int leftMargin,
        PaletteTheme theme,
        PaletteGlyphs glyphs
) {
    public PaletteRenderContext {
        Objects.requireNonNull(theme, "PaletteTheme cannot be null.");
        Objects.requireNonNull(glyphs, "PaletteGlyphs cannot be null.");
        query = (query != null) ? query : "";
        displayedActions = (displayedActions != null) ? List.copyOf(displayedActions) : List.of();
        maxVisibleItems = Math.max(1, maxVisibleItems);
        contentWidth = Math.max(20, contentWidth);
        leftMargin = Math.max(0, leftMargin);
    }

    public Optional<ContextualAction> selectedAction() {
        if (selectedIndex >= 0 && selectedIndex < displayedActions.size()) {
            return Optional.of(displayedActions.get(selectedIndex));
        }
        return Optional.empty();
    }

    public AttributedStyle chameleonAccent() {
        return theme.chameleonAccent(selectedAction().map(ContextualAction::stack).orElse(null));
    }

    public int visibleCount() {
        if (displayedActions.isEmpty()) {
            return 0;
        }
        int end = Math.min(displayedActions.size(), scrollOffset + maxVisibleItems);
        return Math.max(0, end - scrollOffset);
    }
}
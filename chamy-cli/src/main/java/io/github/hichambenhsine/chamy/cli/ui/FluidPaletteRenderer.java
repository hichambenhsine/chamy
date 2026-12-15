package io.github.hichambenhsine.chamy.cli.ui;

import io.github.hichambenhsine.chamy.cli.ui.theme.ChameleonAnsiTheme;
import io.github.hichambenhsine.chamy.domain.model.ContextualAction;
import io.github.hichambenhsine.chamy.domain.model.WorkspaceContext;
import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;

import java.util.*;

public final class FluidPaletteRenderer {

    private static final int MAX_CONTENT_WIDTH = 96;
    private static final int DEFAULT_TERMINAL_WIDTH = 100;

    public record LayoutMetrics(int contentWidth, int leftMargin) {
    }

    private final List<PaletteSection> sections;
    private final PaletteTheme theme;

    public FluidPaletteRenderer(List<PaletteSection> sections, PaletteTheme theme) {
        Objects.requireNonNull(sections, "PaletteSections cannot be null.");
        this.theme = Objects.requireNonNull(theme, "PaletteTheme cannot be null.");
        this.sections = sections.stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparingInt(PaletteSection::order))
                .toList();
        if (this.sections.isEmpty()) {
            throw new IllegalStateException("At least one PaletteSection SPI implementation must be registered.");
        }
    }

    public static FluidPaletteRenderer fromSpi() {
        List<PaletteSection> sections = ServiceLoader.load(PaletteSection.class).stream()
                .map(ServiceLoader.Provider::get)
                .toList();
        PaletteTheme theme = resolveThemeFromSpi(System.getenv("CHAMY_THEME"));
        return new FluidPaletteRenderer(sections, theme);
    }

    public static PaletteTheme resolveThemeFromSpi(String preferredThemeId) {
        List<PaletteTheme> themes = ServiceLoader.load(PaletteTheme.class).stream()
                .map(ServiceLoader.Provider::get)
                .toList();

        if (themes.isEmpty()) {
            return new ChameleonAnsiTheme();
        }
        if (preferredThemeId != null && !preferredThemeId.isBlank()) {
            String target = preferredThemeId.trim();
            for (PaletteTheme candidate : themes) {
                if (target.equalsIgnoreCase(candidate.id())) {
                    return candidate;
                }
            }
        }
        return themes.get(0);
    }

    public static LayoutMetrics computeLayout(int terminalWidth) {
        int safeWidth = (terminalWidth > 0) ? terminalWidth : DEFAULT_TERMINAL_WIDTH;
        if (safeWidth >= MAX_CONTENT_WIDTH + 8) {
            int leftMargin = (safeWidth - MAX_CONTENT_WIDTH) / 2;
            return new LayoutMetrics(MAX_CONTENT_WIDTH, leftMargin);
        }
        if (safeWidth > 44) {
            return new LayoutMetrics(safeWidth - 3, 2);
        }
        int contentWidth = Math.max(16, safeWidth - 2);
        int leftMargin = Math.max(0, Math.min(1, safeWidth - contentWidth - 1));
        return new LayoutMetrics(contentWidth, leftMargin);
    }

    public int totalChromeLines() {
        int total = 0;
        for (PaletteSection section : sections) {
            total += Math.max(0, section.fixedChromeLines());
        }
        return total;
    }

    public PaletteTheme theme() {
        return theme;
    }

    public List<AttributedString> render(
            WorkspaceContext workspaceContext,
            String query,
            List<ContextualAction> displayedActions,
            int selectedIndex,
            int scrollOffset,
            int maxVisibleItems,
            int terminalWidth,
            PaletteGlyphs glyphs
    ) {
        LayoutMetrics layout = computeLayout(terminalWidth);
        PaletteRenderContext renderContext = new PaletteRenderContext(
                workspaceContext,
                query,
                displayedActions,
                selectedIndex,
                scrollOffset,
                maxVisibleItems,
                layout.contentWidth(),
                layout.leftMargin(),
                theme,
                glyphs
        );

        String margin = (layout.leftMargin() > 0) ? " ".repeat(layout.leftMargin()) : "";
        List<AttributedString> output = new ArrayList<>();

        for (PaletteSection section : sections) {
            List<AttributedString> sectionLines = section.render(renderContext);
            if (sectionLines == null) {
                continue;
            }
            for (AttributedString line : sectionLines) {
                output.add(centerAndClip(line, layout.contentWidth(), margin));
            }
        }

        return Collections.unmodifiableList(output);
    }

    private AttributedString centerAndClip(AttributedString line, int contentWidth, String margin) {
        if (line == null || line.columnLength() == 0) {
            return AttributedString.EMPTY;
        }

        AttributedString clipped = line;
        if (line.columnLength() > contentWidth) {
            if (contentWidth <= 3) {
                clipped = line.columnSubSequence(0, contentWidth);
            } else {
                clipped = new AttributedStringBuilder()
                        .append(line.columnSubSequence(0, contentWidth - 3))
                        .style(theme.textSecondary())
                        .append("...")
                        .toAttributedString();
            }
        }

        if (margin.isEmpty()) {
            return clipped;
        }

        return new AttributedStringBuilder()
                .style(AttributedStyle.DEFAULT).append(margin)
                .append(clipped)
                .toAttributedString();
    }
}
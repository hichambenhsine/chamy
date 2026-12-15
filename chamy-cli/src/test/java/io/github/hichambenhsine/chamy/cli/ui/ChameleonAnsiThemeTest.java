package io.github.hichambenhsine.chamy.cli.ui;

import io.github.hichambenhsine.chamy.cli.ui.theme.ChameleonAnsiTheme;
import io.github.hichambenhsine.chamy.domain.model.ContextualAction;
import io.github.hichambenhsine.chamy.domain.model.TechStack;
import org.jline.utils.AttributedStyle;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.ServiceLoader;

import static org.junit.jupiter.api.Assertions.*;

class ChameleonAnsiThemeTest {

    private final ChameleonAnsiTheme theme = new ChameleonAnsiTheme();

    @Test
    void shouldBeDiscoveredViaServiceLoader() {
        boolean found = ServiceLoader.load(PaletteTheme.class).stream()
                .anyMatch(p -> p.type().equals(ChameleonAnsiTheme.class));

        assertTrue(found, "ChameleonAnsiTheme must be registered in META-INF/services PaletteTheme.");
    }

    @Test
    void shouldProvideDistinctStackColorsAndDynamicChameleonAccent() {
        AttributedStyle git = theme.stackStyle(TechStack.of("GIT"));
        AttributedStyle maven = theme.stackStyle(TechStack.of("MAVEN"));
        AttributedStyle node = theme.stackStyle(TechStack.of("NODE"));
        AttributedStyle exec = theme.stackStyle(TechStack.of("EXEC"));

        assertNotEquals(git, maven);
        assertNotEquals(git, node);
        assertNotEquals(maven, node);
        assertNotEquals(node, exec);

        // Chameleon accent shifts per hovered stack, falling back to brandStyle for EXEC/null
        assertEquals(git.bold(), theme.chameleonAccent(TechStack.of("GIT")));
        assertEquals(maven.bold(), theme.chameleonAccent(TechStack.of("MAVEN")));
        assertEquals(node.bold(), theme.chameleonAccent(TechStack.of("NODE")));
        assertEquals(theme.brandStyle(), theme.chameleonAccent(TechStack.of("EXEC")));
        assertEquals(theme.brandStyle(), theme.chameleonAccent(null));
    }

    @Test
    void shouldAlignActiveAndPassiveTagsToExactSameWidth() {
        Path root = Path.of(".");
        List<ContextualAction> actions = List.of(
                new ContextualAction(TechStack.of("GIT"), "Status", "git status", root),
                new ContextualAction(TechStack.of("MAVEN"), "Test", "mvn test", root),
                new ContextualAction(TechStack.of("NODE"), "Dev", "npm run dev", root),
                new ContextualAction(TechStack.of("EXEC"), "Shell", "echo ok", root)
        );

        int maxWidth = StackStyleResolver.computeMaxStackIdLength(actions);
        assertEquals(5, maxWidth);

        for (ContextualAction action : actions) {
            String active = StackStyleResolver.formatActiveTag(action.stack(), maxWidth);
            String passive = StackStyleResolver.formatPassiveTag(action.stack(), maxWidth);
            assertEquals(7, active.length());
            assertEquals(7, passive.length());
            assertEquals(active.length(), passive.length());
        }
    }

    @Test
    void shouldFormatStatusSummariesAccurately() {
        assertEquals("0 matches", StackStyleResolver.formatStatusSummary(0, 0, 0, true));
        assertEquals("1 action", StackStyleResolver.formatStatusSummary(0, 1, 1, false));
        assertEquals("5 matches", StackStyleResolver.formatStatusSummary(0, 5, 5, true));
        assertEquals("Showing 1-10 of 24", StackStyleResolver.formatStatusSummary(0, 10, 24, false));
        assertEquals("Showing 11-20 of 24", StackStyleResolver.formatStatusSummary(10, 10, 24, true));
    }
}
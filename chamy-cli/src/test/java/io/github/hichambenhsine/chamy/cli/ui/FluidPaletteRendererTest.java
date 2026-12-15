package io.github.hichambenhsine.chamy.cli.ui;

import io.github.hichambenhsine.chamy.cli.ui.section.*;
import io.github.hichambenhsine.chamy.cli.ui.theme.ChameleonAnsiTheme;
import io.github.hichambenhsine.chamy.domain.model.ContextualAction;
import io.github.hichambenhsine.chamy.domain.model.TechStack;
import io.github.hichambenhsine.chamy.domain.model.WorkspaceContext;
import org.jline.utils.AttributedString;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class FluidPaletteRendererTest {

    @Test
    void shouldDiscoverAllDefaultSectionsViaServiceLoader() {
        Set<Class<?>> sectionClasses = ServiceLoader.load(PaletteSection.class).stream()
                .map(ServiceLoader.Provider::type)
                .collect(Collectors.toSet());

        assertTrue(sectionClasses.contains(HeaderSection.class));
        assertTrue(sectionClasses.contains(PromptSection.class));
        assertTrue(sectionClasses.contains(ContextDividerSection.class));
        assertTrue(sectionClasses.contains(ActionListSection.class));
        assertTrue(sectionClasses.contains(PreviewFooterSection.class));

        FluidPaletteRenderer renderer = FluidPaletteRenderer.fromSpi();
        assertEquals(6, renderer.totalChromeLines());
    }

    @Test
    void shouldFailFastWhenNoSectionsRegistered() {
        assertThrows(IllegalStateException.class,
                () -> new FluidPaletteRenderer(List.of(), new ChameleonAnsiTheme()));
    }

    @Test
    void shouldCenterOnWideTerminalAndNeverOverflowOnNarrowTerminal() {
        FluidPaletteRenderer.LayoutMetrics wide = FluidPaletteRenderer.computeLayout(140);
        assertEquals(96, wide.contentWidth());
        assertEquals(22, wide.leftMargin());

        FluidPaletteRenderer.LayoutMetrics narrow = FluidPaletteRenderer.computeLayout(42);
        assertTrue(narrow.contentWidth() + narrow.leftMargin() < 42);

        FluidPaletteRenderer renderer = FluidPaletteRenderer.fromSpi();
        Path root = Path.of("C:/Users/student/IdeaProjects/chamy");
        WorkspaceContext context = new WorkspaceContext(
                root,
                root,
                Set.of(TechStack.of("GIT"), TechStack.of("MAVEN"), TechStack.of("NODE")),
                Map.of("git.branch", "feat/tui-visual-polish"),
                Map.of()
        );
        List<ContextualAction> actions = List.of(
                new ContextualAction(TechStack.of("GIT"), "Commit staged\nwith newline\tand tab", "git commit -m \"very long message that should clip cleanly\"", root, 100),
                new ContextualAction(TechStack.of("MAVEN"), "Maven Clean Package", "mvn clean package -DskipTests", root, 50)
        );

        for (int termWidth : new int[]{140, 80, 42}) {
            List<AttributedString> lines = renderer.render(
                    context,
                    "commit",
                    actions,
                    0,
                    0,
                    10,
                    termWidth,
                    PaletteGlyphs.UNICODE
            );

            assertFalse(lines.isEmpty());
            for (AttributedString line : lines) {
                assertTrue(line.columnLength() < termWidth,
                        "Rendered line exceeded terminal width " + termWidth + ": " + line.toString());
                String plain = line.toString();
                assertFalse(plain.contains("╭") || plain.contains("╯"), "Box borders must not be present.");
                assertFalse(plain.contains("\n") || plain.contains("\r"), "Control chars must be sanitized.");
            }
        }

        // Verify parenthesis-free action rows
        List<AttributedString> wideLines = renderer.render(context, "", actions, 0, 0, 10, 120, PaletteGlyphs.ASCII);
        String renderedText = wideLines.stream().map(AttributedString::toString).collect(Collectors.joining("\n"));
        assertFalse(renderedText.contains("(git commit"), "Action row must not wrap commands in parentheses.");
        assertTrue(renderedText.contains("branch: feat/tui-visual-polish"));
        assertTrue(renderedText.contains("$ git commit"));
    }

    @Test
    void shouldHandleEmptyActionsGracefullyAndRespectCustomSectionOrder() {
        PaletteSection customTop = new PaletteSection() {
            @Override
            public int order() {
                return 1;
            }

            @Override
            public int fixedChromeLines() {
                return 1;
            }

            @Override
            public List<AttributedString> render(PaletteRenderContext context) {
                return List.of(new AttributedString("CUSTOM_BANNER"));
            }
        };

        FluidPaletteRenderer renderer = new FluidPaletteRenderer(
                List.of(new ActionListSection(), customTop),
                new ChameleonAnsiTheme()
        );
        assertEquals(1, renderer.totalChromeLines());

        List<AttributedString> lines = renderer.render(
                null,
                "missing",
                List.of(),
                0,
                0,
                10,
                100,
                PaletteGlyphs.ASCII
        );

        assertEquals("CUSTOM_BANNER", lines.get(0).toString().trim());
        assertTrue(lines.get(1).toString().contains("No matching actions"));
    }
}
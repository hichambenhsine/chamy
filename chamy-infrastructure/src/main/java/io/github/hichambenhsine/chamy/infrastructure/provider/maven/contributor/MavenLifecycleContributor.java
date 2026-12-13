package io.github.hichambenhsine.chamy.infrastructure.provider.maven.contributor;

import io.github.hichambenhsine.chamy.domain.model.ContextualAction;
import io.github.hichambenhsine.chamy.domain.model.WorkspaceContext;
import io.github.hichambenhsine.chamy.domain.port.outbound.ActionContributor;
import io.github.hichambenhsine.chamy.infrastructure.provider.maven.MavenWorkspaceProvider;
import io.github.hichambenhsine.chamy.infrastructure.provider.maven.MavenWorkspaceSnapshot;

import java.nio.file.Path;
import java.util.*;

public class MavenLifecycleContributor implements ActionContributor {

    private static final Set<String> LIFECYCLE_PHASES = Set.of(
            "validate", "compile", "test-compile", "test", "package", "verify", "install", "deploy"
    );

    @Override
    public boolean supports(WorkspaceContext context) {
        return context != null && context.getSnapshot(MavenWorkspaceSnapshot.class).isPresent();
    }

    @Override
    public List<ContextualAction> discoverActions(WorkspaceContext context) {
        MavenWorkspaceSnapshot snapshot = context.getSnapshot(MavenWorkspaceSnapshot.class).orElseThrow();
        String mvn = snapshot.executable();
        Path root = snapshot.rootDirectory();

        return List.of(
                new ContextualAction(MavenWorkspaceProvider.STACK, "Maven Test", mvn + " test", root, 55),
                new ContextualAction(MavenWorkspaceProvider.STACK, "Maven Clean Test", mvn + " clean test", root, 50),
                new ContextualAction(MavenWorkspaceProvider.STACK, "Maven Clean Package", mvn + " clean package", root, 45),
                new ContextualAction(MavenWorkspaceProvider.STACK, "Maven Clean Package (skip tests)", mvn + " clean package -DskipTests", root, 42),
                new ContextualAction(MavenWorkspaceProvider.STACK, "Maven Clean Install", mvn + " clean install", root, 38),
                new ContextualAction(MavenWorkspaceProvider.STACK, "Maven Clean Install (skip tests)", mvn + " clean install -DskipTests", root, 35),
                new ContextualAction(MavenWorkspaceProvider.STACK, "Maven Dependency Tree", mvn + " dependency:tree", root, 25),
                new ContextualAction(
                        MavenWorkspaceProvider.STACK,
                        "Maven Custom Goal...",
                        mvn + " {input}",
                        root,
                        "Maven goals/flags (e.g., clean verify -Pdev)",
                        20
                )
        );
    }

    @Override
    public List<ContextualAction> synthesizeActions(WorkspaceContext context, String query) {
        if (query == null || query.isBlank()) {
            return Collections.emptyList();
        }

        MavenWorkspaceSnapshot snapshot = context.getSnapshot(MavenWorkspaceSnapshot.class).orElseThrow();
        String trimmed = query.trim();
        if (containsShellMetacharacters(trimmed)) {
            return Collections.emptyList();
        }

        String mvn = snapshot.executable();
        Path root = snapshot.rootDirectory();

        String explicitArgs = extractExplicitMavenArgs(trimmed);
        if (explicitArgs != null) {
            return List.of(new ContextualAction(
                    MavenWorkspaceProvider.STACK,
                    "Maven: " + explicitArgs,
                    mvn + " " + explicitArgs,
                    root,
                    960
            ));
        }

        List<String> tokens = splitWhitespace(trimmed);
        if (tokens.isEmpty()) {
            return Collections.emptyList();
        }

        boolean skipTests = isSkipShorthand(tokens.get(tokens.size() - 1));
        if (skipTests && tokens.size() >= 2) {
            List<String> phaseTokens = tokens.subList(0, tokens.size() - 1);
            if (areCleanAndPhases(phaseTokens)) {
                String goals = String.join(" ", normalizeLower(phaseTokens));
                return List.of(new ContextualAction(
                        MavenWorkspaceProvider.STACK,
                        "Maven " + goals + " (skip tests)",
                        mvn + " " + goals + " -DskipTests",
                        root,
                        945
                ));
            }
        }

        if (tokens.size() == 2
                && "clean".equalsIgnoreCase(tokens.get(0))
                && LIFECYCLE_PHASES.contains(tokens.get(1).toLowerCase(Locale.ROOT))) {
            String phase = tokens.get(1).toLowerCase(Locale.ROOT);
            return List.of(new ContextualAction(
                    MavenWorkspaceProvider.STACK,
                    "Maven clean " + phase,
                    mvn + " clean " + phase,
                    root,
                    920
            ));
        }

        return Collections.emptyList();
    }

    private static String extractExplicitMavenArgs(String trimmed) {
        for (String prefix : List.of("mvnw.cmd", "mvnw", "mvn")) {
            int len = prefix.length();
            if (trimmed.length() > len
                    && trimmed.regionMatches(true, 0, prefix, 0, len)
                    && Character.isWhitespace(trimmed.charAt(len))) {
                String args = trimmed.substring(len).trim();
                return args.isEmpty() ? null : args;
            }
        }
        return null;
    }

    private static boolean isSkipShorthand(String token) {
        String lower = token.toLowerCase(Locale.ROOT);
        return "skip".equals(lower) || "skiptests".equals(lower) || "-dskiptests".equals(lower);
    }

    private static boolean areCleanAndPhases(List<String> tokens) {
        boolean hasPhase = false;
        for (String token : tokens) {
            String lower = token.toLowerCase(Locale.ROOT);
            if ("clean".equals(lower)) {
                continue;
            }
            if (LIFECYCLE_PHASES.contains(lower)) {
                hasPhase = true;
            } else {
                return false;
            }
        }
        return hasPhase;
    }

    private static List<String> normalizeLower(List<String> tokens) {
        List<String> result = new ArrayList<>(tokens.size());
        for (String token : tokens) {
            result.add(token.toLowerCase(Locale.ROOT));
        }
        return result;
    }

    static List<String> splitWhitespace(String text) {
        List<String> tokens = new ArrayList<>();
        int i = 0;
        int len = text.length();
        while (i < len) {
            while (i < len && Character.isWhitespace(text.charAt(i))) {
                i++;
            }
            int start = i;
            while (i < len && !Character.isWhitespace(text.charAt(i))) {
                i++;
            }
            if (start < i) {
                tokens.add(text.substring(start, i));
            }
        }
        return tokens;
    }

    static boolean containsShellMetacharacters(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '&' || c == '|' || c == ';' || c == '<' || c == '>' || c == '`' || c == '\n' || c == '\r') {
                return true;
            }
        }
        return false;
    }
}
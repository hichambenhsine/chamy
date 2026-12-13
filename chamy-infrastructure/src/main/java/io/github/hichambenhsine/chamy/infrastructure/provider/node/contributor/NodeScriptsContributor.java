package io.github.hichambenhsine.chamy.infrastructure.provider.node.contributor;

import io.github.hichambenhsine.chamy.domain.model.ContextualAction;
import io.github.hichambenhsine.chamy.domain.model.WorkspaceContext;
import io.github.hichambenhsine.chamy.domain.port.outbound.ActionContributor;
import io.github.hichambenhsine.chamy.infrastructure.provider.node.NodeWorkspaceProvider;
import io.github.hichambenhsine.chamy.infrastructure.provider.node.NodeWorkspaceSnapshot;

import java.nio.file.Path;
import java.util.*;

public class NodeScriptsContributor implements ActionContributor {

    private static final int MAX_T0_SCRIPTS = 25;
    private static final int MAX_PREVIEW_LENGTH = 42;
    private static final Set<String> HIGH_PRIORITY_SCRIPTS = Set.of("dev", "start", "serve");
    private static final Set<String> MEDIUM_PRIORITY_SCRIPTS = Set.of("build", "test", "lint", "typecheck", "format");

    @Override
    public boolean supports(WorkspaceContext context) {
        if (context == null) {
            return false;
        }
        return context.getSnapshot(NodeWorkspaceSnapshot.class)
                .map(s -> !s.scripts().isEmpty())
                .orElse(false);
    }

    @Override
    public List<ContextualAction> discoverActions(WorkspaceContext context) {
        NodeWorkspaceSnapshot snapshot = context.getSnapshot(NodeWorkspaceSnapshot.class).orElseThrow();
        String pm = snapshot.packageManager();
        Path root = snapshot.rootDirectory();
        List<ContextualAction> actions = new ArrayList<>();

        int count = 0;
        for (Map.Entry<String, String> entry : snapshot.scripts().entrySet()) {
            if (count >= MAX_T0_SCRIPTS) {
                break;
            }
            String scriptName = entry.getKey();
            String scriptCommand = entry.getValue();
            if (scriptCommand.isBlank() || containsShellMetacharacters(scriptName)) {
                continue;
            }
            count++;

            String rawCommand = buildRunCommand(pm, scriptName, "");
            String description = "Script '" + scriptName + "' (" + truncate(scriptCommand.trim()) + ")";
            actions.add(new ContextualAction(
                    NodeWorkspaceProvider.STACK,
                    description,
                    rawCommand,
                    root,
                    scoreForScript(scriptName)
            ));
        }

        return actions;
    }

    @Override
    public List<ContextualAction> synthesizeActions(WorkspaceContext context, String query) {
        if (query == null || query.isBlank()) {
            return Collections.emptyList();
        }

        String trimmed = query.trim();
        if (containsShellMetacharacters(trimmed)) {
            return Collections.emptyList();
        }

        NodeWorkspaceSnapshot snapshot = context.getSnapshot(NodeWorkspaceSnapshot.class).orElseThrow();
        List<String> tokens = splitWhitespace(trimmed);
        if (tokens.size() < 2) {
            return Collections.emptyList();
        }

        int scriptTokenIndex = resolveScriptTokenIndex(tokens);
        if (scriptTokenIndex < 0 || scriptTokenIndex >= tokens.size()) {
            return Collections.emptyList();
        }

        String scriptFragment = tokens.get(scriptTokenIndex);
        if (scriptFragment.isBlank() || scriptFragment.startsWith("-")) {
            return Collections.emptyList();
        }

        String extraArgs = (scriptTokenIndex + 1 < tokens.size())
                ? String.join(" ", tokens.subList(scriptTokenIndex + 1, tokens.size()))
                : "";

        String pm = snapshot.packageManager();
        Path root = snapshot.rootDirectory();
        String lowerFragment = scriptFragment.toLowerCase(Locale.ROOT);
        List<ContextualAction> synthesized = new ArrayList<>();

        for (Map.Entry<String, String> entry : snapshot.scripts().entrySet()) {
            String scriptName = entry.getKey();
            String scriptCommand = entry.getValue();
            if (scriptCommand.isBlank() || containsShellMetacharacters(scriptName)) {
                continue;
            }
            if (scriptName.toLowerCase(Locale.ROOT).contains(lowerFragment)) {
                boolean exact = scriptName.equalsIgnoreCase(scriptFragment);
                int score = exact ? 960 : 930;
                String rawCommand = buildRunCommand(pm, scriptName, extraArgs);
                String description = extraArgs.isEmpty()
                        ? "Run script '" + scriptName + "' (" + truncate(scriptCommand.trim()) + ")"
                        : "Run script '" + scriptName + "' with args: " + extraArgs;
                synthesized.add(new ContextualAction(
                        NodeWorkspaceProvider.STACK,
                        description,
                        rawCommand,
                        root,
                        score
                ));
            }
        }

        return synthesized;
    }

    private static int resolveScriptTokenIndex(List<String> tokens) {
        String first = tokens.get(0).toLowerCase(Locale.ROOT);
        if ("run".equals(first)) {
            return 1;
        }
        if ("npm".equals(first) || "yarn".equals(first) || "pnpm".equals(first)) {
            if ("run".equalsIgnoreCase(tokens.get(1))) {
                return 2;
            }
            return 1;
        }
        return -1;
    }

    private static String buildRunCommand(String pm, String scriptName, String extraArgs) {
        String formattedScript = quoteIfContainsWhitespace(scriptName);
        String base;
        if ("npm".equals(pm) && ("test".equals(scriptName) || "start".equals(scriptName))) {
            base = "npm " + scriptName;
        } else {
            base = pm + " run " + formattedScript;
        }

        if (extraArgs == null || extraArgs.isBlank()) {
            return base;
        }
        if ("npm".equals(pm)) {
            return base + " -- " + extraArgs;
        }
        return base + " " + extraArgs;
    }

    private static int scoreForScript(String scriptName) {
        String lower = scriptName.toLowerCase(Locale.ROOT);
        if (HIGH_PRIORITY_SCRIPTS.contains(lower)) {
            return 55;
        }
        if (MEDIUM_PRIORITY_SCRIPTS.contains(lower)) {
            return 50;
        }
        return 38;
    }

    private static String truncate(String text) {
        if (text.length() <= MAX_PREVIEW_LENGTH) {
            return text;
        }
        return text.substring(0, MAX_PREVIEW_LENGTH - 3) + "...";
    }

    static String quoteIfContainsWhitespace(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isWhitespace(value.charAt(i))) {
                return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
            }
        }
        return value;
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
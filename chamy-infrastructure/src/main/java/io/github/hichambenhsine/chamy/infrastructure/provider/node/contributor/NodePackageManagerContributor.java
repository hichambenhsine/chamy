package io.github.hichambenhsine.chamy.infrastructure.provider.node.contributor;

import io.github.hichambenhsine.chamy.domain.model.ContextualAction;
import io.github.hichambenhsine.chamy.domain.model.WorkspaceContext;
import io.github.hichambenhsine.chamy.domain.port.outbound.ActionContributor;
import io.github.hichambenhsine.chamy.infrastructure.provider.node.NodeWorkspaceProvider;
import io.github.hichambenhsine.chamy.infrastructure.provider.node.NodeWorkspaceSnapshot;

import java.nio.file.Path;
import java.util.*;

public class NodePackageManagerContributor implements ActionContributor {

    @Override
    public boolean supports(WorkspaceContext context) {
        return context != null && context.getSnapshot(NodeWorkspaceSnapshot.class).isPresent();
    }

    @Override
    public List<ContextualAction> discoverActions(WorkspaceContext context) {
        NodeWorkspaceSnapshot snapshot = context.getSnapshot(NodeWorkspaceSnapshot.class).orElseThrow();
        String pm = snapshot.packageManager();
        Path root = snapshot.rootDirectory();

        String ciCommand = "npm".equals(pm) ? "npm ci" : pm + " install --frozen-lockfile";
        String addVerb = "npm".equals(pm) ? "npm install" : pm + " add";

        return List.of(
                new ContextualAction(NodeWorkspaceProvider.STACK, "Install dependencies (" + pm + ")", pm + " install", root, 48),
                new ContextualAction(NodeWorkspaceProvider.STACK, "Clean CI install (frozen lockfile)", ciCommand, root, 36),
                new ContextualAction(
                        NodeWorkspaceProvider.STACK,
                        "Install package...",
                        addVerb + " {input}",
                        root,
                        "Package name(s)",
                        34
                ),
                new ContextualAction(
                        NodeWorkspaceProvider.STACK,
                        "Install dev dependency (-D)...",
                        addVerb + " -D {input}",
                        root,
                        "Dev package name(s)",
                        30
                ),
                new ContextualAction(NodeWorkspaceProvider.STACK, "Check outdated packages", pm + " outdated", root, 24),
                new ContextualAction(NodeWorkspaceProvider.STACK, "Security audit", pm + " audit", root, 22)
        );
    }

    @Override
    public List<ContextualAction> synthesizeActions(WorkspaceContext context, String query) {
        if (query == null || query.isBlank()) {
            return Collections.emptyList();
        }

        String trimmed = query.trim();
        if (NodeScriptsContributor.containsShellMetacharacters(trimmed)) {
            return Collections.emptyList();
        }

        List<String> tokens = NodeScriptsContributor.splitWhitespace(trimmed);
        if (tokens.size() < 2) {
            return Collections.emptyList();
        }

        NodeWorkspaceSnapshot snapshot = context.getSnapshot(NodeWorkspaceSnapshot.class).orElseThrow();
        String pm = snapshot.packageManager();
        Path root = snapshot.rootDirectory();

        int idx = 0;
        boolean explicitPm = false;
        String first = tokens.get(0).toLowerCase(Locale.ROOT);
        if ("npm".equals(first) || "yarn".equals(first) || "pnpm".equals(first)) {
            explicitPm = true;
            idx = 1;
        }

        if (idx >= tokens.size() - 1) {
            return Collections.emptyList();
        }

        String action = tokens.get(idx).toLowerCase(Locale.ROOT);
        List<String> rest = tokens.subList(idx + 1, tokens.size());

        if ("install".equals(action) || "i".equals(action) || "add".equals(action)) {
            return synthesizeInstall(pm, root, rest, explicitPm);
        }

        if ("remove".equals(action) || "uninstall".equals(action) || "rm".equals(action)) {
            return synthesizeRemove(pm, root, rest, explicitPm);
        }

        return Collections.emptyList();
    }

    private static List<ContextualAction> synthesizeInstall(String pm,
                                                            Path root,
                                                            List<String> rest,
                                                            boolean explicitPm) {
        boolean dev = false;
        List<String> packages = new ArrayList<>();

        for (String token : rest) {
            if ("-D".equals(token) || "--save-dev".equalsIgnoreCase(token)) {
                dev = true;
            } else if (token.startsWith("-")) {
                return Collections.emptyList();
            } else {
                packages.add(token);
            }
        }

        if (packages.isEmpty()) {
            return Collections.emptyList();
        }

        String joined = String.join(" ", packages);
        String addVerb = "npm".equals(pm) ? "npm install" : pm + " add";
        String rawCommand = dev ? addVerb + " -D " + joined : addVerb + " " + joined;
        String label = dev ? "Install dev package(s): " + joined : "Install package(s): " + joined;
        int score = explicitPm ? 970 : 940;

        return List.of(new ContextualAction(
                NodeWorkspaceProvider.STACK,
                label,
                rawCommand,
                root,
                score
        ));
    }

    private static List<ContextualAction> synthesizeRemove(String pm,
                                                           Path root,
                                                           List<String> rest,
                                                           boolean explicitPm) {
        for (String token : rest) {
            if (token.startsWith("-")) {
                return Collections.emptyList();
            }
        }

        String joined = String.join(" ", rest);
        String removeVerb = "npm".equals(pm) ? "npm uninstall" : pm + " remove";
        int score = explicitPm ? 970 : 940;

        return List.of(new ContextualAction(
                NodeWorkspaceProvider.STACK,
                "Remove package(s): " + joined,
                removeVerb + " " + joined,
                root,
                score
        ));
    }
}
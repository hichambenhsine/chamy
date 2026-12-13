package io.github.hichambenhsine.chamy.infrastructure.provider.maven.contributor;

import io.github.hichambenhsine.chamy.domain.model.ContextualAction;
import io.github.hichambenhsine.chamy.domain.model.WorkspaceContext;
import io.github.hichambenhsine.chamy.domain.port.outbound.ActionContributor;
import io.github.hichambenhsine.chamy.infrastructure.provider.maven.MavenWorkspaceProvider;
import io.github.hichambenhsine.chamy.infrastructure.provider.maven.MavenWorkspaceSnapshot;

import java.nio.file.Path;
import java.util.*;

public class MavenStructureContributor implements ActionContributor {

    private static final int MAX_T0_MODULES = 20;
    private static final int MAX_T0_PROFILES = 10;
    private static final Set<String> SYNTHESIZABLE_GOALS = Set.of(
            "compile", "test", "package", "verify", "install"
    );

    @Override
    public boolean supports(WorkspaceContext context) {
        if (context == null) {
            return false;
        }
        return context.getSnapshot(MavenWorkspaceSnapshot.class)
                .map(s -> !s.modules().isEmpty() || !s.profiles().isEmpty())
                .orElse(false);
    }

    @Override
    public List<ContextualAction> discoverActions(WorkspaceContext context) {
        MavenWorkspaceSnapshot snapshot = context.getSnapshot(MavenWorkspaceSnapshot.class).orElseThrow();
        String mvn = snapshot.executable();
        Path root = snapshot.rootDirectory();
        List<ContextualAction> actions = new ArrayList<>();

        int moduleCount = 0;
        for (String module : snapshot.modules()) {
            if (moduleCount++ >= MAX_T0_MODULES) {
                break;
            }
            if (MavenLifecycleContributor.containsShellMetacharacters(module)) {
                continue;
            }
            String formattedModule = quoteIfContainsWhitespace(module);
            actions.add(new ContextualAction(
                    MavenWorkspaceProvider.STACK,
                    "Maven Test module: " + module,
                    mvn + " test -pl " + formattedModule + " -am",
                    root,
                    48
            ));
            actions.add(new ContextualAction(
                    MavenWorkspaceProvider.STACK,
                    "Maven Clean Package module: " + module,
                    mvn + " clean package -pl " + formattedModule + " -am -DskipTests",
                    root,
                    40
            ));
        }

        int profileCount = 0;
        for (String profile : snapshot.profiles()) {
            if (profileCount++ >= MAX_T0_PROFILES) {
                break;
            }
            if (MavenLifecycleContributor.containsShellMetacharacters(profile)) {
                continue;
            }
            String formattedProfile = quoteIfContainsWhitespace(profile);
            actions.add(new ContextualAction(
                    MavenWorkspaceProvider.STACK,
                    "Maven Test with profile: -P" + profile,
                    mvn + " test -P" + formattedProfile,
                    root,
                    46
            ));
            actions.add(new ContextualAction(
                    MavenWorkspaceProvider.STACK,
                    "Maven Clean Package with profile: -P" + profile,
                    mvn + " clean package -P" + formattedProfile,
                    root,
                    39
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
        if (MavenLifecycleContributor.containsShellMetacharacters(trimmed)) {
            return Collections.emptyList();
        }

        MavenWorkspaceSnapshot snapshot = context.getSnapshot(MavenWorkspaceSnapshot.class).orElseThrow();
        List<String> tokens = MavenLifecycleContributor.splitWhitespace(trimmed);
        if (tokens.isEmpty()) {
            return Collections.emptyList();
        }

        String mvn = snapshot.executable();
        Path root = snapshot.rootDirectory();
        List<ContextualAction> actions = new ArrayList<>();

        String goal = "test";
        int index = 0;
        String firstLower = tokens.get(0).toLowerCase(Locale.ROOT);
        if (SYNTHESIZABLE_GOALS.contains(firstLower)) {
            goal = firstLower;
            index = 1;
        }

        if (index >= tokens.size()) {
            return Collections.emptyList();
        }

        String targetToken = tokens.get(index);
        if ("-pl".equalsIgnoreCase(targetToken) || "pl".equalsIgnoreCase(targetToken)) {
            if (index + 1 < tokens.size()) {
                synthesizeForModules(snapshot.modules(), tokens.get(index + 1), goal, mvn, root, actions);
            }
            return actions;
        }

        if (targetToken.startsWith("-P") && targetToken.length() > 2) {
            synthesizeForProfiles(snapshot.profiles(), targetToken.substring(2), goal, mvn, root, actions);
            return actions;
        }

        if ("-P".equals(targetToken) && index + 1 < tokens.size()) {
            synthesizeForProfiles(snapshot.profiles(), tokens.get(index + 1), goal, mvn, root, actions);
            return actions;
        }

        if (index == 1) {
            synthesizeForModules(snapshot.modules(), targetToken, goal, mvn, root, actions);
        }

        return actions;
    }

    private static void synthesizeForModules(List<String> modules,
                                             String fragment,
                                             String goal,
                                             String mvn,
                                             Path root,
                                             List<ContextualAction> target) {
        String lowerFragment = fragment.toLowerCase(Locale.ROOT);
        for (String module : modules) {
            if (MavenLifecycleContributor.containsShellMetacharacters(module)) {
                continue;
            }
            if (module.toLowerCase(Locale.ROOT).contains(lowerFragment)) {
                int score = module.equalsIgnoreCase(fragment) ? 950 : 925;
                String formatted = quoteIfContainsWhitespace(module);
                target.add(new ContextualAction(
                        MavenWorkspaceProvider.STACK,
                        "Maven " + goal + " module: " + module,
                        mvn + " " + goal + " -pl " + formatted + " -am",
                        root,
                        score
                ));
            }
        }
    }

    private static void synthesizeForProfiles(List<String> profiles,
                                              String fragment,
                                              String goal,
                                              String mvn,
                                              Path root,
                                              List<ContextualAction> target) {
        String lowerFragment = fragment.toLowerCase(Locale.ROOT);
        boolean exactMatch = false;
        for (String profile : profiles) {
            if (MavenLifecycleContributor.containsShellMetacharacters(profile)) {
                continue;
            }
            if (profile.toLowerCase(Locale.ROOT).contains(lowerFragment)) {
                boolean exact = profile.equalsIgnoreCase(fragment);
                exactMatch |= exact;
                String formatted = quoteIfContainsWhitespace(profile);
                target.add(new ContextualAction(
                        MavenWorkspaceProvider.STACK,
                        "Maven " + goal + " with profile: -P" + profile,
                        mvn + " " + goal + " -P" + formatted,
                        root,
                        exact ? 955 : 930
                ));
            }
        }
        if (!exactMatch && !fragment.isBlank()) {
            String formatted = quoteIfContainsWhitespace(fragment);
            target.add(new ContextualAction(
                    MavenWorkspaceProvider.STACK,
                    "Maven " + goal + " with profile: -P" + fragment,
                    mvn + " " + goal + " -P" + formatted,
                    root,
                    915
            ));
        }
    }

    private static String quoteIfContainsWhitespace(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isWhitespace(value.charAt(i))) {
                return "\"" + value.replace("\"", "\\\"") + "\"";
            }
        }
        return value;
    }
}
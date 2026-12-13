package io.github.hichambenhsine.chamy.infrastructure.provider.git.contributor;

import io.github.hichambenhsine.chamy.domain.model.ContextualAction;
import io.github.hichambenhsine.chamy.domain.model.WorkspaceContext;
import io.github.hichambenhsine.chamy.domain.port.outbound.ActionContributor;
import io.github.hichambenhsine.chamy.infrastructure.provider.git.GitWorkspaceProvider;
import io.github.hichambenhsine.chamy.infrastructure.provider.git.GitWorkspaceSnapshot;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class GitStashContributor implements ActionContributor {

    private static final String REFS_STASH = "refs/stash";
    private static final Set<String> STASH_SUBCOMMANDS = Set.of(
            "pop", "apply", "list", "drop", "show", "clear", "branch", "create", "store", "push"
    );

    @Override
    public boolean supports(WorkspaceContext context) {
        return context != null && context.getSnapshot(GitWorkspaceSnapshot.class).isPresent();
    }

    @Override
    public List<ContextualAction> discoverActions(WorkspaceContext context) {
        GitWorkspaceSnapshot snapshot = context.getSnapshot(GitWorkspaceSnapshot.class).orElseThrow();
        Path root = snapshot.rootDirectory();
        List<ContextualAction> actions = new ArrayList<>();

        if (hasActiveStash(root)) {
            actions.add(new ContextualAction(
                    GitWorkspaceProvider.STACK,
                    "Stash Pop (apply & drop latest)",
                    "git stash pop",
                    root,
                    85
            ));
            actions.add(new ContextualAction(
                    GitWorkspaceProvider.STACK,
                    "Stash Apply (keep in list)",
                    "git stash apply",
                    root,
                    55
            ));
            actions.add(new ContextualAction(
                    GitWorkspaceProvider.STACK,
                    "Stash List",
                    "git stash list",
                    root,
                    50
            ));
            actions.add(new ContextualAction(
                    GitWorkspaceProvider.STACK,
                    "Stash Drop (delete latest)",
                    "git stash drop",
                    root,
                    35
            ));
        }

        if (!snapshot.hasCommits()) {
            return actions;
        }

        boolean hasTrackedChanges = hasTrackedChanges(snapshot);
        boolean hasUntracked = hasUntrackedFiles(snapshot);

        if (hasTrackedChanges) {
            actions.add(new ContextualAction(
                    GitWorkspaceProvider.STACK,
                    "Stash tracked changes...",
                    "git stash push -m \"{input}\"",
                    root,
                    "Stash message",
                    70
            ));
            actions.add(new ContextualAction(
                    GitWorkspaceProvider.STACK,
                    "Quick stash (tracked changes)",
                    "git stash",
                    root,
                    65
            ));
        }

        if (hasUntracked) {
            actions.add(new ContextualAction(
                    GitWorkspaceProvider.STACK,
                    "Stash ALL changes (incl. untracked)...",
                    "git stash push -u -m \"{input}\"",
                    root,
                    "Stash message",
                    68
            ));
            actions.add(new ContextualAction(
                    GitWorkspaceProvider.STACK,
                    "Quick stash ALL (incl. untracked)",
                    "git stash push -u",
                    root,
                    62
            ));
        }

        return actions;
    }

    @Override
    public List<ContextualAction> synthesizeActions(WorkspaceContext context, String query) {
        if (query == null || query.isBlank()) {
            return Collections.emptyList();
        }

        GitWorkspaceSnapshot snapshot = context.getSnapshot(GitWorkspaceSnapshot.class).orElseThrow();
        if (!snapshot.hasCommits()) {
            return Collections.emptyList();
        }

        boolean hasTrackedChanges = hasTrackedChanges(snapshot);
        boolean hasUntracked = hasUntrackedFiles(snapshot);
        if (!hasTrackedChanges && !hasUntracked) {
            return Collections.emptyList();
        }

        String trimmed = query.trim();
        if (!startsWithKeyword(trimmed, "stash")) {
            return Collections.emptyList();
        }

        String remainder = trimmed.substring("stash".length()).trim();
        if (remainder.isEmpty()) {
            return Collections.emptyList();
        }

        boolean explicitIncludeUntracked = false;
        boolean explicitPush = false;

        if (startsWithKeyword(remainder, "push")) {
            explicitPush = true;
            remainder = remainder.substring("push".length()).trim();
        }

        if (startsWithKeyword(remainder, "-u")) {
            explicitIncludeUntracked = true;
            remainder = remainder.substring(2).trim();
        } else if (startsWithKeyword(remainder, "--include-untracked")) {
            explicitIncludeUntracked = true;
            remainder = remainder.substring("--include-untracked".length()).trim();
        }

        if (remainder.isEmpty() || remainder.startsWith("-")) {
            return Collections.emptyList();
        }

        if (!explicitPush && !explicitIncludeUntracked && isStashSubcommand(remainder)) {
            return Collections.emptyList();
        }

        String displayMessage = stripSurroundingQuotes(remainder);
        if (displayMessage.isBlank()) {
            return Collections.emptyList();
        }

        String safeMessage = sanitizeQuotedArgument(displayMessage);
        Path root = snapshot.rootDirectory();
        List<ContextualAction> synthesized = new ArrayList<>(2);

        if (explicitIncludeUntracked) {
            synthesized.add(new ContextualAction(
                    GitWorkspaceProvider.STACK,
                    "Stash ALL (incl. untracked): \"" + displayMessage + "\"",
                    "git stash push -u -m \"" + safeMessage + "\"",
                    root,
                    980
            ));
            return synthesized;
        }

        if (hasTrackedChanges) {
            synthesized.add(new ContextualAction(
                    GitWorkspaceProvider.STACK,
                    "Stash tracked: \"" + displayMessage + "\"",
                    "git stash push -m \"" + safeMessage + "\"",
                    root,
                    950
            ));
        }

        if (hasUntracked) {
            int priority = hasTrackedChanges ? 940 : 950;
            synthesized.add(new ContextualAction(
                    GitWorkspaceProvider.STACK,
                    "Stash ALL (incl. untracked): \"" + displayMessage + "\"",
                    "git stash push -u -m \"" + safeMessage + "\"",
                    root,
                    priority
            ));
        }

        return synthesized;
    }

    private static boolean hasTrackedChanges(GitWorkspaceSnapshot snapshot) {
        return snapshot.hasStagedChanges() || !snapshot.modifiedTrackedFiles().isEmpty();
    }

    private static boolean hasUntrackedFiles(GitWorkspaceSnapshot snapshot) {
        List<String> unstaged = snapshot.unstagedOrUntrackedFiles();
        if (unstaged.isEmpty()) {
            return false;
        }
        List<String> modified = snapshot.modifiedTrackedFiles();
        if (unstaged.size() > modified.size()) {
            return true;
        }
        Set<String> trackedSet = new HashSet<>(modified);
        for (String path : unstaged) {
            if (!trackedSet.contains(path)) {
                return true;
            }
        }
        return false;
    }

    private static boolean startsWithKeyword(String text, String keyword) {
        int len = keyword.length();
        return text.length() > len
                && text.regionMatches(true, 0, keyword, 0, len)
                && Character.isWhitespace(text.charAt(len));
    }

    private static boolean isStashSubcommand(String remainder) {
        int endIdx = 0;
        while (endIdx < remainder.length() && !Character.isWhitespace(remainder.charAt(endIdx))) {
            endIdx++;
        }
        String firstToken = remainder.substring(0, endIdx);
        return STASH_SUBCOMMANDS.contains(firstToken.toLowerCase(Locale.ROOT));
    }

    private static String stripSurroundingQuotes(String value) {
        if (value.length() >= 2
                && value.startsWith("\"")
                && value.endsWith("\"")
                && value.indexOf('"', 1) == value.length() - 1) {
            return value.substring(1, value.length() - 1).trim();
        }
        return value;
    }

    private static String sanitizeQuotedArgument(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static boolean hasActiveStash(Path workspaceRoot) {
        Path gitDir = resolveGitDir(workspaceRoot);
        if (gitDir == null) {
            return false;
        }

        Path commonDir = resolveCommonGitDir(gitDir);
        Path looseStashRef = commonDir.resolve("refs").resolve("stash");
        if (isNonBlankFile(looseStashRef)) {
            return true;
        }

        Path packedRefs = commonDir.resolve("packed-refs");
        return isRefInPackedRefs(packedRefs, REFS_STASH);
    }

    private static Path resolveGitDir(Path workspaceRoot) {
        Path dotGit = workspaceRoot.resolve(".git");
        if (Files.isDirectory(dotGit)) {
            return dotGit;
        }
        if (!Files.isRegularFile(dotGit)) {
            return null;
        }
        try {
            String content = Files.readString(dotGit, StandardCharsets.UTF_8).trim();
            if (content.regionMatches(true, 0, "gitdir:", 0, 7)) {
                String target = content.substring(7).trim();
                if (!target.isEmpty()) {
                    Path resolved = workspaceRoot.resolve(target).normalize();
                    if (Files.isDirectory(resolved)) {
                        return resolved;
                    }
                }
            }
        } catch (IOException ignored) {
        }
        return null;
    }

    private static Path resolveCommonGitDir(Path gitDir) {
        Path commonDirFile = gitDir.resolve("commondir");
        if (!Files.isRegularFile(commonDirFile)) {
            return gitDir;
        }
        try {
            String target = Files.readString(commonDirFile, StandardCharsets.UTF_8).trim();
            if (!target.isEmpty()) {
                Path resolved = gitDir.resolve(target).normalize();
                if (Files.isDirectory(resolved)) {
                    return resolved;
                }
            }
        } catch (IOException ignored) {
        }
        return gitDir;
    }

    private static boolean isNonBlankFile(Path file) {
        if (!Files.isRegularFile(file)) {
            return false;
        }
        try {
            return !Files.readString(file, StandardCharsets.UTF_8).isBlank();
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean isRefInPackedRefs(Path packedRefs, String targetRef) {
        if (!Files.isRegularFile(packedRefs)) {
            return false;
        }
        try (BufferedReader reader = Files.newBufferedReader(packedRefs, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#") || line.startsWith("^")) {
                    continue;
                }
                int spaceIdx = line.indexOf(' ');
                if (spaceIdx > 0 && targetRef.equals(line.substring(spaceIdx + 1).trim())) {
                    return true;
                }
            }
        } catch (IOException ignored) {
        }
        return false;
    }
}
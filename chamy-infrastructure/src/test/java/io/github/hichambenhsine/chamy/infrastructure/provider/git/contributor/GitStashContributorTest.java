package io.github.hichambenhsine.chamy.infrastructure.provider.git.contributor;

import io.github.hichambenhsine.chamy.domain.model.ContextualAction;
import io.github.hichambenhsine.chamy.domain.model.WorkspaceContext;
import io.github.hichambenhsine.chamy.domain.port.outbound.ActionContributor;
import io.github.hichambenhsine.chamy.infrastructure.parser.CommandLineTokenizer;
import io.github.hichambenhsine.chamy.infrastructure.provider.git.GitWorkspaceProvider;
import io.github.hichambenhsine.chamy.infrastructure.provider.git.GitWorkspaceSnapshot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GitStashContributorTest {

    private final GitStashContributor contributor = new GitStashContributor();

    @TempDir
    Path tempDir;

    @Test
    void shouldBeDiscoveredViaServiceLoader() {
        boolean found = ServiceLoader.load(ActionContributor.class).stream()
                .anyMatch(provider -> provider.type().equals(GitStashContributor.class));

        assertTrue(found, "GitStashContributor must be registered in META-INF/services ActionContributor.");
    }

    @Test
    void supportsShouldRequireGitSnapshot() {
        WorkspaceContext withoutSnapshot = new WorkspaceContext(
                tempDir, tempDir, Set.of(), Map.of(), Map.of()
        );
        WorkspaceContext withSnapshot = contextFor(snapshot(tempDir, true, List.of(), List.of(), false));

        assertFalse(contributor.supports(null));
        assertFalse(contributor.supports(withoutSnapshot));
        assertTrue(contributor.supports(withSnapshot));
    }

    @Test
    void discoverActionsShouldReturnEmptyOnCleanUnbornRepoWithoutStashes() throws IOException {
        Files.createDirectories(tempDir.resolve(".git"));
        WorkspaceContext context = contextFor(snapshot(tempDir, false, List.of("dirty.txt"), List.of("dirty.txt"), true));

        List<ContextualAction> actions = contributor.discoverActions(context);

        assertTrue(actions.isEmpty(), "Unborn repository must not expose stash creation actions.");
    }

    @Test
    void discoverActionsShouldDetectLooseStashRef() throws IOException {
        Path refsDir = tempDir.resolve(".git").resolve("refs");
        Files.createDirectories(refsDir);
        Files.writeString(refsDir.resolve("stash"), "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2\n", StandardCharsets.UTF_8);

        WorkspaceContext context = contextFor(snapshot(tempDir, true, List.of(), List.of(), false));
        List<String> commands = contributor.discoverActions(context).stream()
                .map(ContextualAction::rawCommand)
                .toList();

        assertEquals(
                List.of("git stash pop", "git stash apply", "git stash list", "git stash drop"),
                commands
        );
    }

    @Test
    void discoverActionsShouldIgnoreBlankStashRefFile() throws IOException {
        Path refsDir = tempDir.resolve(".git").resolve("refs");
        Files.createDirectories(refsDir);
        Files.writeString(refsDir.resolve("stash"), "   \n", StandardCharsets.UTF_8);

        WorkspaceContext context = contextFor(snapshot(tempDir, true, List.of(), List.of(), false));

        assertTrue(contributor.discoverActions(context).isEmpty());
    }

    @Test
    void discoverActionsShouldDetectStashInPackedRefsAndAvoidFalsePositives() throws IOException {
        Path gitDir = tempDir.resolve(".git");
        Files.createDirectories(gitDir);
        Files.writeString(gitDir.resolve("packed-refs"), """
                # pack-refs with: peeled fully-peeled sorted
                1111111111111111111111111111111111111111 refs/heads/stash-backup
                ^2222222222222222222222222222222222222222
                """, StandardCharsets.UTF_8);

        WorkspaceContext context = contextFor(snapshot(tempDir, true, List.of(), List.of(), false));
        assertTrue(contributor.discoverActions(context).isEmpty(),
                "refs/heads/stash-backup must not trigger refs/stash detection.");

        Files.writeString(gitDir.resolve("packed-refs"), """
                # pack-refs with: peeled fully-peeled sorted
                1111111111111111111111111111111111111111 refs/heads/main
                3333333333333333333333333333333333333333 refs/stash
                """, StandardCharsets.UTF_8);

        List<String> commands = contributor.discoverActions(context).stream()
                .map(ContextualAction::rawCommand)
                .toList();
        assertTrue(commands.contains("git stash pop"));
        assertTrue(commands.contains("git stash list"));
    }

    @Test
    void discoverActionsShouldDetectStashThroughWorktreeGitDirAndCommonDir() throws IOException {
        Path mainRepoGit = tempDir.resolve("main-repo").resolve(".git");
        Path worktreeGit = mainRepoGit.resolve("worktrees").resolve("wt-feat");
        Path worktreeRoot = tempDir.resolve("wt-feat");
        Files.createDirectories(mainRepoGit.resolve("refs"));
        Files.createDirectories(worktreeGit);
        Files.createDirectories(worktreeRoot);

        Files.writeString(worktreeRoot.resolve(".git"),
                "gitdir: " + worktreeRoot.relativize(worktreeGit) + "\n",
                StandardCharsets.UTF_8);
        Files.writeString(worktreeGit.resolve("commondir"), "../..\n", StandardCharsets.UTF_8);
        Files.writeString(mainRepoGit.resolve("refs").resolve("stash"),
                "deadbeefdeadbeefdeadbeefdeadbeefdeadbeef\n",
                StandardCharsets.UTF_8);

        WorkspaceContext context = contextFor(snapshot(worktreeRoot, true, List.of(), List.of(), false));
        List<ContextualAction> actions = contributor.discoverActions(context);

        assertFalse(actions.isEmpty());
        assertTrue(actions.stream().allMatch(a -> a.executionDirectory().equals(worktreeRoot)));
        assertTrue(actions.stream().anyMatch(a -> a.rawCommand().equals("git stash pop")));
    }

    @Test
    void discoverActionsShouldDifferentiateTrackedOnlyVsUntrackedOnlyChanges() {
        WorkspaceContext trackedOnly = contextFor(
                snapshot(tempDir, true, List.of("App.java"), List.of("App.java"), false)
        );
        List<String> trackedCommands = contributor.discoverActions(trackedOnly).stream()
                .map(ContextualAction::rawCommand)
                .toList();

        assertTrue(trackedCommands.contains("git stash push -m \"{input}\""));
        assertTrue(trackedCommands.contains("git stash"));
        assertFalse(trackedCommands.contains("git stash push -u"));

        WorkspaceContext untrackedOnly = contextFor(
                snapshot(tempDir, true, List.of("NewFile.java"), List.of(), false)
        );
        List<String> untrackedCommands = contributor.discoverActions(untrackedOnly).stream()
                .map(ContextualAction::rawCommand)
                .toList();

        assertTrue(untrackedCommands.contains("git stash push -u -m \"{input}\""));
        assertTrue(untrackedCommands.contains("git stash push -u"));
        assertFalse(untrackedCommands.contains("git stash"));
    }

    @Test
    void synthesizeActionsShouldHandleTrackedUntrackedAndSubcommandCollisions() {
        WorkspaceContext mixedContext = contextFor(
                snapshot(tempDir, true, List.of("App.java", "New.java"), List.of("App.java"), false)
        );

        List<String> mixedCommands = contributor.synthesizeActions(mixedContext, "stash wip auth").stream()
                .map(ContextualAction::rawCommand)
                .toList();
        assertEquals(
                List.of("git stash push -m \"wip auth\"", "git stash push -u -m \"wip auth\""),
                mixedCommands
        );

        // Explicit -u flag
        List<String> explicitUntracked = contributor.synthesizeActions(mixedContext, "stash -u wip auth").stream()
                .map(ContextualAction::rawCommand)
                .toList();
        assertEquals(List.of("git stash push -u -m \"wip auth\""), explicitUntracked);

        // Explicit push -u
        List<String> explicitPushUntracked = contributor.synthesizeActions(mixedContext, "stash push -u wip auth").stream()
                .map(ContextualAction::rawCommand)
                .toList();
        assertEquals(List.of("git stash push -u -m \"wip auth\""), explicitPushUntracked);

        // Subcommand collision protection
        for (String query : List.of("stash pop", "stash list", "stash apply", "stash drop", "stash show 0", "stash push", "stash -u", "stash --list")) {
            assertTrue(
                    contributor.synthesizeActions(mixedContext, query).isEmpty(),
                    "Query '" + query + "' must not synthesize a stash push command."
            );
        }

        // Untracked-only context must only synthesize -u
        WorkspaceContext untrackedOnly = contextFor(
                snapshot(tempDir, true, List.of("New.java"), List.of(), false)
        );
        List<String> untrackedCommands = contributor.synthesizeActions(untrackedOnly, "stash temp work").stream()
                .map(ContextualAction::rawCommand)
                .toList();
        assertEquals(List.of("git stash push -u -m \"temp work\""), untrackedCommands);
    }

    @Test
    void synthesizeActionsShouldSanitizeQuotesAndTrailingBackslashForTokenizer() {
        WorkspaceContext context = contextFor(
                snapshot(tempDir, true, List.of("App.java"), List.of("App.java"), true)
        );

        // Outer single block quotes stripped cleanly
        List<ContextualAction> singleQuoted = contributor.synthesizeActions(context, "stash \"wip auth\"");
        assertEquals("git stash push -m \"wip auth\"", singleQuoted.get(0).rawCommand());

        // Multiple quoted segments preserved & safely escaped
        List<ContextualAction> multiQuoted = contributor.synthesizeActions(context, "stash \"a\" \"b\"");
        String multiCmd = multiQuoted.get(0).rawCommand();
        List<String> multiTokens = CommandLineTokenizer.tokenize(multiCmd);
        assertEquals(List.of("git", "stash", "push", "-m", "\"a\" \"b\""), multiTokens);

        // Trailing backslash must not break CommandLineTokenizer
        List<ContextualAction> trailingSlash = contributor.synthesizeActions(context, "stash fix C:\\");
        String slashCmd = trailingSlash.get(0).rawCommand();
        List<String> slashTokens = CommandLineTokenizer.tokenize(slashCmd);
        assertEquals(List.of("git", "stash", "push", "-m", "fix C:\\"), slashTokens);
    }

    private static GitWorkspaceSnapshot snapshot(Path root,
                                                 boolean hasCommits,
                                                 List<String> unstagedOrUntracked,
                                                 List<String> modifiedTracked,
                                                 boolean hasStaged) {
        return new GitWorkspaceSnapshot(
                root,
                "main",
                hasCommits,
                hasCommits ? Set.of("main") : Set.of(),
                unstagedOrUntracked,
                modifiedTracked,
                hasStaged
        );
    }

    private static WorkspaceContext contextFor(GitWorkspaceSnapshot snapshot) {
        return new WorkspaceContext(
                snapshot.rootDirectory(),
                snapshot.rootDirectory(),
                Set.of(GitWorkspaceProvider.STACK),
                Map.of("git.branch", snapshot.currentBranch()),
                Map.of(GitWorkspaceSnapshot.class, snapshot)
        );
    }
}
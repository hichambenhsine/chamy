package io.github.hichambenhsine.chamy.infrastructure.provider.node.contributor;

import io.github.hichambenhsine.chamy.domain.model.ContextualAction;
import io.github.hichambenhsine.chamy.domain.model.WorkspaceContext;
import io.github.hichambenhsine.chamy.domain.port.outbound.ActionContributor;
import io.github.hichambenhsine.chamy.infrastructure.provider.node.NodeWorkspaceProvider;
import io.github.hichambenhsine.chamy.infrastructure.provider.node.NodeWorkspaceSnapshot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class NodeContributorsTest {

    private final NodeScriptsContributor scriptsContributor = new NodeScriptsContributor();
    private final NodePackageManagerContributor pmContributor = new NodePackageManagerContributor();

    @TempDir
    Path tempDir;

    @Test
    void shouldDiscoverBothNodeContributorsViaServiceLoader() {
        Set<Class<?>> loaded = ServiceLoader.load(ActionContributor.class).stream()
                .map(ServiceLoader.Provider::type)
                .collect(Collectors.toSet());

        assertTrue(loaded.contains(NodeScriptsContributor.class));
        assertTrue(loaded.contains(NodePackageManagerContributor.class));
    }

    @Test
    void scriptsContributorShouldHandleNpmVsPnpmSyntaxCappingAndExtraArgs() {
        Map<String, String> manyScripts = new LinkedHashMap<>();
        for (int i = 0; i < 28; i++) {
            manyScripts.put("task-" + i, "echo " + i);
        }
        manyScripts.put("test", "vitest");
        manyScripts.put("start", "node server.js");
        manyScripts.put("noop", "   ");

        WorkspaceContext npmContext = contextFor(new NodeWorkspaceSnapshot(tempDir, "api", "npm", manyScripts));
        assertTrue(scriptsContributor.supports(npmContext));
        assertFalse(scriptsContributor.supports(contextFor(new NodeWorkspaceSnapshot(tempDir, "api", "npm", Map.of()))));

        List<ContextualAction> npmT0 = scriptsContributor.discoverActions(npmContext);
        assertEquals(25, npmT0.size(), "T=0 scripts must cap at 25 entries.");

        // Synthesize finds scripts past the T=0 cap and forwards extra args with '--' for npm
        assertEquals(
                List.of("npm test -- --watch"),
                commands(scriptsContributor.synthesizeActions(npmContext, "run test --watch"))
        );
        assertEquals(
                List.of("npm run task-27"),
                commands(scriptsContributor.synthesizeActions(npmContext, "run task-27"))
        );

        // pnpm forwards flags directly without '--' and translates explicit 'npm run'
        WorkspaceContext pnpmContext = contextFor(new NodeWorkspaceSnapshot(tempDir, "api", "pnpm", Map.of("test", "vitest")));
        assertEquals(
                List.of("pnpm run test --watch"),
                commands(scriptsContributor.synthesizeActions(pnpmContext, "npm run test --watch"))
        );

        // Shell metacharacter guard
        assertTrue(scriptsContributor.synthesizeActions(npmContext, "run test && dir").isEmpty());
    }

    @Test
    void packageManagerContributorShouldAdaptCommandsAcrossNpmYarnAndPnpm() {
        WorkspaceContext npm = contextFor(new NodeWorkspaceSnapshot(tempDir, "app", "npm", Map.of()));
        WorkspaceContext yarn = contextFor(new NodeWorkspaceSnapshot(tempDir, "app", "yarn", Map.of()));
        WorkspaceContext pnpm = contextFor(new NodeWorkspaceSnapshot(tempDir, "app", "pnpm", Map.of()));

        assertTrue(commands(pmContributor.discoverActions(npm)).contains("npm ci"));
        assertTrue(commands(pmContributor.discoverActions(yarn)).contains("yarn install --frozen-lockfile"));
        assertTrue(commands(pmContributor.discoverActions(pnpm)).contains("pnpm install --frozen-lockfile"));

        assertEquals(List.of("npm install axios"), commands(pmContributor.synthesizeActions(npm, "install axios")));
        assertEquals(List.of("pnpm add axios"), commands(pmContributor.synthesizeActions(pnpm, "install axios")));
        assertEquals(List.of("yarn add -D vitest"), commands(pmContributor.synthesizeActions(yarn, "add -D vitest")));
        assertEquals(List.of("npm uninstall lodash"), commands(pmContributor.synthesizeActions(npm, "remove lodash")));
        assertEquals(List.of("pnpm remove lodash"), commands(pmContributor.synthesizeActions(pnpm, "npm uninstall lodash")));

        // Single-word and flag-only guards
        assertTrue(pmContributor.synthesizeActions(npm, "install").isEmpty());
        assertTrue(pmContributor.synthesizeActions(yarn, "install --frozen-lockfile").isEmpty());
        assertTrue(pmContributor.synthesizeActions(pnpm, "add axios; calc").isEmpty());
    }

    private static List<String> commands(List<ContextualAction> actions) {
        return actions.stream().map(ContextualAction::rawCommand).toList();
    }

    private static WorkspaceContext contextFor(NodeWorkspaceSnapshot snapshot) {
        return new WorkspaceContext(
                snapshot.rootDirectory(),
                snapshot.rootDirectory(),
                Set.of(NodeWorkspaceProvider.STACK),
                Map.of("node.pm", snapshot.packageManager()),
                Map.of(NodeWorkspaceSnapshot.class, snapshot)
        );
    }
}
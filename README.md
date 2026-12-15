<div align="center">

# Chamy

**Context-aware workspace orchestrator and one-shot command palette for the terminal.**

![Java 17+](https://img.shields.io/badge/Java-17%2B-ED8B00?style=flat-square)
![Maven 3.8+](https://img.shields.io/badge/Maven-3.8%2B-C71A36?style=flat-square)
![License Apache 2.0](https://img.shields.io/badge/License-Apache%202.0-2A9D8F?style=flat-square)

<br />

<img src="docs/images/demo.gif" alt="Chamy Command Palette Demo" width="820" />

</div>

---

Chamy inspects your active workspace in milliseconds, surfaces workflows relevant to the live repository and project state, synthesizes parameterized commands in real time as you type, delegates execution to the host shell, and exits cleanly.

## Features

- **In-shell one-shot workflow:** Invoke from your host terminal, execute one action, and return directly to your prompt.
- **State-driven suggestions:** Suppresses invalid operations automatically based on live workspace state (e.g., `git log`, `git reset`, and `git stash push` on unborn repositories, or tracked-only stashes when only untracked files exist).
- **Monorepo root resolution:** Resolves independent roots per technology stack in a single ascendant directory walk (e.g., `NODE` in `frontend/` alongside `MAVEN` and `GIT` at the repository root).
- **In-RAM T>0 synthesis:** Evaluates keystrokes purely in memory with zero disk I/O or subprocess spawning while typing.
- **Pluggable OS execution layer:** Decouples process spawning and signal shielding behind `ProcessExecutor` SPI (ships with native Win32 JNA `Ctrl+C` and batch `< nul` isolation; additional OS adapters plug in with zero core changes).

---

## Installation & Usage

### Prerequisites
- **JDK 17+** and **Maven 3.8+**
- Relevant toolchain binaries on `PATH` (`git`, `mvn`, `node` / `npm` / `yarn` / `pnpm`)

### Build
```sh
mvn clean package
```
Runs the test suite across all modules and outputs the executable Fat-JAR at `chamy-cli/target/chamy-cli-1.0.0.jar`.

### Run
Inside any Git, Maven, Node.js, or monorepo directory:
```sh
java -jar path/to/chamy-cli/target/chamy-cli-1.0.0.jar
```
Or pass a target workspace directory explicitly:
```sh
java -jar path/to/chamy-cli/target/chamy-cli-1.0.0.jar /path/to/workspace
```

<details>
<summary>Optional: Add a shell alias</summary>

- **PowerShell (`$PROFILE`):**
  ```powershell
  function chamy { java -jar "path\to\chamy-cli\target\chamy-cli-1.0.0.jar" @args }
  ```
- **Bash / Zsh (`~/.bashrc` or `~/.zshrc`):**
  ```sh
  alias chamy='java -jar /path/to/chamy-cli/target/chamy-cli-1.0.0.jar'
  ```

</details>

### Controls
| Key | Action |
|---|---|
| `Type` | Filter actions and trigger live command synthesis |
| `Up` / `Down` | Navigate actions with dynamic stack accent and command/directory preview |
| `Ctrl+U` | Clear the current query |
| `Enter` | Execute selected action (prompts for `{input}` when required) |
| `Esc` / `Ctrl+C` / `Ctrl+D` | Cancel and return cleanly to the host terminal |

---

## Supported Stacks & Workflows

| Stack | T=0 State Introspection | T>0 Live Synthesis Examples |
|---|---|---|
| **Git** (`GIT`) | `git status --porcelain`, local & packed branches, worktree `gitdir:`/`commondir`, unborn HEAD detection, pure-NIO `refs/stash` + `packed-refs` lookup | `commit fix auth` -> `git commit -m "fix auth"`<br>`checkout feat/ui` -> switch or create branch<br>`stash -u wip` -> `git stash push -u -m "wip"`<br>`log 20` -> `git log --oneline -n 20` |
| **Maven** (`MAVEN`) | XXE-safe pure JDK `pom.xml` parsing, local & ancestor wrapper resolution (`mvnw.cmd` / `./mvnw`), `<modules>`, inherited reactor `<profiles>` | `compile core` -> `mvn compile -pl core -am`<br>`clean install skip` -> `mvn clean install -DskipTests`<br>`verify -Pprod` -> `mvn verify -Pprod` |
| **Node.js** (`NODE`) | Dependency-free RFC 8259 `package.json` parser, lockfile & Corepack package manager detection (`pnpm`, `yarn`, `npm`) across monorepo ancestors | `run test --watch` -> `npm test -- --watch` / `pnpm run test --watch`<br>`install axios` -> `npm install axios` / `pnpm add axios`<br>`add -D vitest` -> `yarn add -D vitest` |
| **Shell** (`EXEC`) | Universal low-priority raw fallback | Any unrecognized command stays executable |

---

## Architecture

Chamy enforces Hexagonal boundaries at compile time via a three-module Maven reactor:

```text
chamy-parent (pom)
 ├── chamy-domain           Pure Java 17 core (records, ports, ChamyLauncherService). Zero external dependencies.
 ├── chamy-infrastructure   NIO scanner, O(N) FSM command parser, OS process executors, stack plugins.
 └── chamy-cli              JLine 3 TUI presenter, SPI-driven fluid renderer, and manual DI composition root.
```

### `ServiceLoader` Extension Points

| Layer | SPI Interface | Responsibility |
|---|---|---|
| Domain Port | `WorkspaceProvider` | Detect a stack, extract metadata, capture an immutable T=0 snapshot |
| Domain Port | `ActionContributor` | Generate T=0 state actions and T>0 in-RAM synthesized actions |
| Domain Port | `ProcessExecutor` | OS-specific process spawning and signal handling |
| CLI UI | `PaletteTheme` | Terminal color theme (`CHAMY_THEME` env override) |
| CLI UI | `PaletteSection` | Ordered, self-sizing TUI sections |

---

## Extensibility Guide

Extending Chamy requires zero modifications to `chamy-domain`, existing plugins, or existing renderers:

1. **Adding a New Workflow (e.g., `GitMergeContributor`):**
    - Implement `ActionContributor` in `chamy-infrastructure`.
    - Read the cached snapshot from `WorkspaceContext`.
    - Register the class in `META-INF/services/io.github.hichambenhsine.chamy.domain.port.outbound.ActionContributor`.
2. **Adding a New Technology Stack (e.g., Docker, Gradle, Rust):**
    - Implement `WorkspaceProvider` (detection + T=0 snapshot carrying its own `rootDirectory`) and corresponding `ActionContributor`s.
    - Register both in `META-INF/services/`.
3. **Adding a New TUI Theme or Section:**
    - Implement `PaletteTheme` (register in `META-INF/services/io.github.hichambenhsine.chamy.cli.ui.PaletteTheme`) or `PaletteSection` (register in `META-INF/services/io.github.hichambenhsine.chamy.cli.ui.PaletteSection`).
4. **Adding a New Operating System (e.g., Linux / macOS):**
    - Implement `ProcessExecutor` (`supports(osName)` returning `true` for `linux`/`mac`) and register it in `META-INF/services/io.github.hichambenhsine.chamy.domain.port.outbound.ProcessExecutor`.
5. **Adding a Desktop GUI (e.g., JavaFX):**
    - Create a new Maven module `chamy-gui` depending on `chamy-domain` and `chamy-infrastructure`, implement `LauncherPresenter`, and reuse 100% of the domain and infrastructure layers untouched.

---

## License

This project is licensed under the **Apache License 2.0**. See the [LICENSE](LICENSE) file for details.
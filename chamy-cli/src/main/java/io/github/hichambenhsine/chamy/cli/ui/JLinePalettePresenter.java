package io.github.hichambenhsine.chamy.cli.ui;

import io.github.hichambenhsine.chamy.domain.model.ContextualAction;
import io.github.hichambenhsine.chamy.domain.model.WorkspaceContext;
import io.github.hichambenhsine.chamy.domain.port.outbound.LauncherPresenter;
import org.jline.keymap.BindingReader;
import org.jline.keymap.KeyMap;
import org.jline.reader.EndOfFileException;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.UserInterruptException;
import org.jline.terminal.Attributes;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;
import org.jline.utils.InfoCmp.Capability;

import java.io.IOException;
import java.util.*;
import java.util.function.Function;

public class JLinePalettePresenter implements LauncherPresenter {

    private enum KeyAction {
        UP, DOWN, SELECT, CANCEL, BACKSPACE, CLEAR, CHAR
    }

    private static final int MAX_VISIBLE_ITEMS = 10;

    private final Terminal terminal;
    private final FluidPaletteRenderer renderer;
    private final PaletteGlyphs glyphs;
    private int lastRenderedLines = 0;

    public JLinePalettePresenter() {
        this(FluidPaletteRenderer.fromSpi());
    }

    public JLinePalettePresenter(FluidPaletteRenderer renderer) {
        this.renderer = Objects.requireNonNull(renderer, "FluidPaletteRenderer cannot be null.");
        try {
            this.terminal = TerminalBuilder.builder()
                    .system(true)
                    .build();
            this.glyphs = PaletteGlyphs.resolve(this.terminal);
        } catch (IOException e) {
            throw new IllegalStateException("Critical failure: Cannot initialize TTY subsystem.", e);
        }
    }

    @Override
    public Optional<ContextualAction> selectAction(
            WorkspaceContext context,
            List<ContextualAction> initialActions,
            Function<String, List<ContextualAction>> reactiveSynthesizer
    ) {
        List<ContextualAction> safeInitial = (initialActions != null) ? initialActions : Collections.emptyList();
        Function<String, List<ContextualAction>> safeSynth = (reactiveSynthesizer != null)
                ? reactiveSynthesizer
                : q -> Collections.emptyList();

        Attributes originalAttributes = terminal.enterRawMode();
        hideCursor();
        try {
            return runInteractivePalette(context, safeInitial, safeSynth);
        } finally {
            StringBuilder cleanup = new StringBuilder();
            appendClearSequence(cleanup);
            terminal.writer().print(cleanup.toString());
            showCursor();
            terminal.setAttributes(originalAttributes);
            terminal.flush();
        }
    }

    @Override
    public Optional<String> promptForInput(String promptLabel) {
        LineReader lineReader = LineReaderBuilder.builder()
                .terminal(terminal)
                .option(LineReader.Option.DISABLE_EVENT_EXPANSION, true)
                .build();

        PaletteTheme theme = renderer.theme();
        String formattedPrompt = new AttributedStringBuilder()
                .style(theme.brandStyle())
                .append("[?] ")
                .style(theme.textSelected())
                .append(promptLabel)
                .append(": ")
                .style(AttributedStyle.DEFAULT)
                .toAnsi(terminal);

        try {
            String value = lineReader.readLine(formattedPrompt);
            return Optional.ofNullable(value);
        } catch (UserInterruptException | EndOfFileException e) {
            return Optional.empty();
        }
    }

    private Optional<ContextualAction> runInteractivePalette(
            WorkspaceContext context,
            List<ContextualAction> initialActions,
            Function<String, List<ContextualAction>> reactiveSynthesizer
    ) {
        BindingReader reader = new BindingReader(terminal.reader());
        KeyMap<KeyAction> keyMap = buildKeyMap();

        StringBuilder filterQuery = new StringBuilder();
        List<ContextualAction> displayed = initialActions;
        int selectedIndex = 0;
        int scrollOffset = 0;

        while (true) {
            int maxVisible = computeMaxVisibleItems();
            scrollOffset = adjustScrollOffset(selectedIndex, scrollOffset, displayed.size(), maxVisible);
            renderFrame(context, filterQuery.toString(), displayed, selectedIndex, scrollOffset, maxVisible);

            KeyAction action = reader.readBinding(keyMap);
            if (action == null) {
                continue;
            }

            switch (action) {
                case UP -> {
                    if (!displayed.isEmpty()) {
                        selectedIndex = (selectedIndex - 1 + displayed.size()) % displayed.size();
                        scrollOffset = adjustScrollOffset(selectedIndex, scrollOffset, displayed.size(), computeMaxVisibleItems());
                    }
                }
                case DOWN -> {
                    if (!displayed.isEmpty()) {
                        selectedIndex = (selectedIndex + 1) % displayed.size();
                        scrollOffset = adjustScrollOffset(selectedIndex, scrollOffset, displayed.size(), computeMaxVisibleItems());
                    }
                }
                case SELECT -> {
                    if (!displayed.isEmpty()) {
                        return Optional.of(displayed.get(selectedIndex));
                    }
                }
                case CANCEL -> {
                    return Optional.empty();
                }
                case BACKSPACE -> {
                    if (!filterQuery.isEmpty()) {
                        filterQuery.deleteCharAt(filterQuery.length() - 1);
                        displayed = computeDisplayedActions(initialActions, reactiveSynthesizer, filterQuery.toString());
                        selectedIndex = 0;
                        scrollOffset = 0;
                    }
                }
                case CLEAR -> {
                    if (!filterQuery.isEmpty()) {
                        filterQuery.setLength(0);
                        displayed = initialActions;
                        selectedIndex = 0;
                        scrollOffset = 0;
                    }
                }
                case CHAR -> {
                    String lastSeq = reader.getLastBinding();
                    if (lastSeq != null && !lastSeq.isEmpty() && !Character.isISOControl(lastSeq.charAt(0))) {
                        filterQuery.append(lastSeq);
                        displayed = computeDisplayedActions(initialActions, reactiveSynthesizer, filterQuery.toString());
                        selectedIndex = 0;
                        scrollOffset = 0;
                    }
                }
            }
        }
    }

    private int computeMaxVisibleItems() {
        int termHeight = terminal.getHeight();
        if (termHeight <= 0) {
            return MAX_VISIBLE_ITEMS;
        }
        int available = termHeight - renderer.totalChromeLines() - 1;
        return Math.max(1, Math.min(MAX_VISIBLE_ITEMS, available));
    }

    private int adjustScrollOffset(int selectedIndex, int currentOffset, int totalSize, int maxVisible) {
        if (totalSize <= maxVisible) {
            return 0;
        }
        int clampedOffset = Math.min(currentOffset, totalSize - maxVisible);
        if (selectedIndex < clampedOffset) {
            return selectedIndex;
        }
        if (selectedIndex >= clampedOffset + maxVisible) {
            return selectedIndex - maxVisible + 1;
        }
        return Math.max(0, clampedOffset);
    }

    private List<ContextualAction> computeDisplayedActions(
            List<ContextualAction> initialActions,
            Function<String, List<ContextualAction>> reactiveSynthesizer,
            String query
    ) {
        if (query == null || query.isBlank()) {
            return initialActions;
        }

        List<ContextualAction> filteredInitial = ActionFilter.filter(initialActions, query);
        List<ContextualAction> synthesized = reactiveSynthesizer.apply(query);

        Map<String, ContextualAction> merged = new LinkedHashMap<>();
        for (ContextualAction action : filteredInitial) {
            merged.put(action.rawCommand(), action);
        }
        for (ContextualAction action : synthesized) {
            merged.merge(
                    action.rawCommand(),
                    action,
                    (existing, incoming) -> incoming.priorityScore() > existing.priorityScore() ? incoming : existing
            );
        }

        return merged.values().stream()
                .sorted(Comparator.comparingInt(ContextualAction::priorityScore).reversed())
                .toList();
    }

    private void renderFrame(
            WorkspaceContext context,
            String query,
            List<ContextualAction> displayed,
            int selectedIndex,
            int scrollOffset,
            int maxVisible
    ) {
        List<AttributedString> lines = renderer.render(
                context,
                query,
                displayed,
                selectedIndex,
                scrollOffset,
                maxVisible,
                terminal.getWidth(),
                glyphs
        );

        StringBuilder buffer = new StringBuilder(lines.size() * 128);
        appendClearSequence(buffer);

        for (AttributedString line : lines) {
            buffer.append(line.toAnsi(terminal)).append("\r\n");
        }

        terminal.writer().print(buffer.toString());
        terminal.flush();
        this.lastRenderedLines = lines.size();
    }

    private void appendClearSequence(StringBuilder buffer) {
        if (lastRenderedLines > 0) {
            buffer.append("\u001B[").append(lastRenderedLines).append("A\u001B[0J");
            lastRenderedLines = 0;
        }
    }

    private void hideCursor() {
        if (isDumbTerminal()) {
            return;
        }
        if (!terminal.puts(Capability.cursor_invisible)) {
            terminal.writer().print("\u001B[?25l");
        }
        terminal.flush();
    }

    private void showCursor() {
        if (isDumbTerminal()) {
            return;
        }
        if (!terminal.puts(Capability.cursor_normal)) {
            terminal.writer().print("\u001B[?25h");
        }
    }

    private boolean isDumbTerminal() {
        String type = terminal.getType();
        return Terminal.TYPE_DUMB.equals(type) || Terminal.TYPE_DUMB_COLOR.equals(type);
    }

    private KeyMap<KeyAction> buildKeyMap() {
        KeyMap<KeyAction> keyMap = new KeyMap<>();
        keyMap.setAmbiguousTimeout(100);

        keyMap.bind(KeyAction.UP, KeyMap.key(terminal, Capability.key_up), "\u001B[A", "\u001BOA");
        keyMap.bind(KeyAction.DOWN, KeyMap.key(terminal, Capability.key_down), "\u001B[B", "\u001BOB");

        keyMap.bind(KeyAction.SELECT, "\r", "\n");
        keyMap.bind(KeyAction.CANCEL, "\u001B", KeyMap.ctrl('c'), KeyMap.ctrl('d'));
        keyMap.bind(KeyAction.BACKSPACE, "\u007F", "\b", KeyMap.key(terminal, Capability.key_backspace));
        keyMap.bind(KeyAction.CLEAR, KeyMap.ctrl('u'));

        for (char c = 32; c < 127; c++) {
            keyMap.bind(KeyAction.CHAR, String.valueOf(c));
        }
        keyMap.setUnicode(KeyAction.CHAR);

        return keyMap;
    }

    @Override
    public void printInfo(String message) {
        PaletteTheme theme = renderer.theme();
        AttributedStringBuilder asb = new AttributedStringBuilder()
                .style(theme.brandStyle())
                .append("[chamy] ")
                .style(theme.textPrimary())
                .append(message);
        terminal.writer().println(asb.toAnsi(terminal));
        terminal.flush();
    }

    @Override
    public void printError(String message) {
        PaletteTheme theme = renderer.theme();
        AttributedStringBuilder asb = new AttributedStringBuilder()
                .style(theme.errorStyle().bold())
                .append("[chamy error] ")
                .append(message);
        terminal.writer().println(asb.toAnsi(terminal));
        terminal.flush();
    }

    @Override
    public void close() {
        try {
            if (terminal != null) {
                terminal.close();
            }
        } catch (IOException ignored) {
        }
    }
}
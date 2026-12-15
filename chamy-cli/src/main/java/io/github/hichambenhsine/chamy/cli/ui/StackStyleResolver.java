package io.github.hichambenhsine.chamy.cli.ui;

import io.github.hichambenhsine.chamy.domain.model.ContextualAction;
import io.github.hichambenhsine.chamy.domain.model.TechStack;

import java.util.List;
import java.util.Objects;

public final class StackStyleResolver {

    private static final int MIN_STACK_ID_WIDTH = 5;
    private static final int MAX_STACK_ID_WIDTH = 12;

    private StackStyleResolver() {
    }

    public static int computeMaxStackIdLength(List<ContextualAction> actions) {
        if (actions == null || actions.isEmpty()) {
            return MIN_STACK_ID_WIDTH;
        }
        int max = MIN_STACK_ID_WIDTH;
        for (ContextualAction action : actions) {
            if (action != null && action.stack() != null) {
                int len = action.stack().id().length();
                if (len > max) {
                    max = len;
                }
            }
        }
        return Math.min(max, MAX_STACK_ID_WIDTH);
    }

    public static String formatActiveTag(TechStack stack, int maxStackIdLength) {
        Objects.requireNonNull(stack, "TechStack cannot be null.");
        String id = stack.id();
        int targetWidth = Math.max(MIN_STACK_ID_WIDTH, maxStackIdLength);
        int trailingSpaces = Math.max(1, targetWidth - id.length() + 1);
        return " " + id + " ".repeat(trailingSpaces);
    }

    public static String formatPassiveTag(TechStack stack, int maxStackIdLength) {
        Objects.requireNonNull(stack, "TechStack cannot be null.");
        String id = stack.id();
        int targetWidth = Math.max(MIN_STACK_ID_WIDTH, maxStackIdLength);
        int trailingSpaces = Math.max(0, targetWidth - id.length());
        return "[" + id + "]" + " ".repeat(trailingSpaces);
    }

    public static String formatStatusSummary(int scrollOffset, int visibleCount, int totalFiltered, boolean queryActive) {
        if (totalFiltered <= 0) {
            return "0 matches";
        }
        if (scrollOffset > 0 || visibleCount < totalFiltered) {
            int start = scrollOffset + 1;
            int end = Math.min(scrollOffset + visibleCount, totalFiltered);
            return "Showing " + start + "-" + end + " of " + totalFiltered;
        }
        if (queryActive) {
            return totalFiltered + (totalFiltered == 1 ? " match" : " matches");
        }
        return totalFiltered + (totalFiltered == 1 ? " action" : " actions");
    }
}
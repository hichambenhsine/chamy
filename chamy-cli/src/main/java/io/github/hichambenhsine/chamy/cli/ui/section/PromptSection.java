package io.github.hichambenhsine.chamy.cli.ui.section;

import io.github.hichambenhsine.chamy.cli.ui.PaletteRenderContext;
import io.github.hichambenhsine.chamy.cli.ui.PaletteSection;
import io.github.hichambenhsine.chamy.cli.ui.PaletteTheme;
import io.github.hichambenhsine.chamy.cli.ui.UiTextUtils;
import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;

import java.util.List;

public class PromptSection implements PaletteSection {

    @Override
    public int order() {
        return 20;
    }

    @Override
    public int fixedChromeLines() {
        return 1;
    }

    @Override
    public List<AttributedString> render(PaletteRenderContext context) {
        PaletteTheme theme = context.theme();
        AttributedStyle accent = context.chameleonAccent();
        String query = UiTextUtils.sanitizeSingleLine(context.query());

        AttributedStringBuilder prompt = new AttributedStringBuilder()
                .style(accent)
                .append(context.glyphs().promptChevron)
                .append(' ');

        if (query.isEmpty()) {
            prompt.style(accent).append('_')
                    .style(theme.placeholderStyle())
                    .append(" Type to filter or synthesize (commit, stash, run, mvn)...");
        } else {
            prompt.style(theme.textSelected()).append(query)
                    .style(accent).append('_');
        }

        return List.of(prompt.toAttributedString());
    }
}
package io.haque.servercapes;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

/** A chat message as text, with a {colour|click action|click value|hover text} tag wherever the style changes. */
final class ChatMarkup {
    private ChatMarkup() {
    }

    static String of(Component message) {
        StringBuilder text = new StringBuilder();
        Style[] last = {Style.EMPTY};
        message.visit((style, part) -> {
            if (!part.isEmpty() && !style.equals(last[0])) {
                text.append(tag(style));
                last[0] = style;
            }
            text.append(part);
            return Optional.empty();
        }, Style.EMPTY);
        return text.toString();
    }

    private static String tag(Style style) {
        List<String> parts = new ArrayList<>();
        parts.add(style.getColor() == null ? "" : style.getColor().serialize());
        if (style.isBold()) {
            parts.add("bold");
        }
        if (style.isItalic()) {
            parts.add("italic");
        }
        if (style.getClickEvent() != null) {
            parts.add(style.getClickEvent().getAction().getName());
            parts.add(style.getClickEvent().getValue());
        }
        // Null for the entity tooltip that vanilla puts on player names
        Component hover = style.getHoverEvent() == null ? null
                : style.getHoverEvent().getValue(HoverEvent.Action.SHOW_TEXT);
        if (hover != null) {
            parts.add(hover.getString());
        }
        return "{" + String.join("|", parts) + "}";
    }
}

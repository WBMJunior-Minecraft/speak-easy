package io.github.wbmjunior.speakeasy.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.wbmjunior.speakeasy.core.emoji.Emoji;
import io.github.wbmjunior.speakeasy.core.emoji.EmojiIndex;
import io.github.wbmjunior.speakeasy.core.chat.Mentions;
import io.github.wbmjunior.speakeasy.core.emoji.EmojiText;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import io.github.wbmjunior.speakeasy.compat.McClient;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;
import org.jspecify.annotations.Nullable;

/**
 * Everything Speak Easy adds to the chat box: {@code :shortcode} and {@code @name} suggestions
 * while typing, the emoji picker behind the smiley button, the channel tabs, and the picture button.
 */
public final class ChatExtras {
    /** The chat screen, which keeps one of these; drawing hooks reach it through this. */
    public interface Holder {
        ChatExtras speakeasy$extras();
    }

    private static final int TAB = InputConstants.KEY_TAB, ENTER = InputConstants.KEY_RETURN, KP_ENTER = InputConstants.KEY_NUMPADENTER,
            ESCAPE = InputConstants.KEY_ESCAPE, UP = InputConstants.KEY_UP, DOWN = InputConstants.KEY_DOWN;
    private static final int ROW = 11;
    /** Suggestions shown at once; the rest scroll. */
    private static final int SHOWN = 6, MAX_SUGGESTIONS = 60;
    private static final int COLS = 10, ROWS = 7, CELL = 14;
    private static final int BG = 0xE0101010, HILITE = 0x60FFFFFF, BORDER = 0xFF555555;

    private final EditBox input;
    private final Font font;
    private final int screenWidth;

    // suggestions
    private List<Item> suggestions = List.of();
    private int suggestionStart = -1;
    private int selected;
    private int first; // first suggestion on screen
    /** The chat box text after Tab or an arrow filled in a suggestion, while the list stays open. */
    private String filled;
    private String lastTyped;
    private boolean dismissed;

    // picker
    private boolean pickerOpen;
    private int group;
    private int scroll;

    // layout, worked out each frame
    private int buttonX, buttonY;
    private int picX = -1;
    private final List<Tab> tabs = new ArrayList<>();

    private record Tab(String channel, int x, int y, int w) {}

    /** One suggestion: the text it fills in, and the emoji or player face drawn beside it. */
    private record Item(String text, @Nullable Emoji emoji, @Nullable PlayerSkin skin) {}

    public ChatExtras(EditBox input, Font font, int screenWidth) {
        this.input = input;
        this.font = font;
        this.screenWidth = screenWidth;
        // Room for the buttons at the right end of the chat box.
        int buttons = (SpeakEasyClient.emoji() ? 14 : 0) + (SpeakEasyClient.pictures() ? 14 : 0);
        if (buttons > 0) input.setWidth(Math.max(40, input.getWidth() - buttons - 2));
    }

    private boolean emojiOn() {
        return SpeakEasyClient.emoji() && SpeakEasyClient.index().size() > 0;
    }

    // ---- typing ----

    private void refresh() {
        String value = input.getValue();
        int cursor = input.getCursorPosition();
        // While stepping through the list the box holds a finished :code:, which would close it.
        if (filled != null && filled.equals(value) && !suggestions.isEmpty()) return;
        filled = null;
        boolean command = value.startsWith("/");
        String typed = emojiOn() && !command ? EmojiText.typingShortcode(value, cursor) : null;
        String name = typed == null && !command ? Mentions.typing(value, cursor) : null;
        // lastTyped keeps the @ for names, so ":ste" and "@ste" don't look the same.
        String key = typed != null ? typed : name != null ? "@" + name : null;
        if (key == null) {
            suggestions = List.of();
            lastTyped = null;
            dismissed = false;
            return;
        }
        if (key.equals(lastTyped)) return;
        lastTyped = key;
        dismissed = false;
        List<Item> items = new ArrayList<>();
        if (typed != null) {
            for (Emoji e : SpeakEasyClient.index().suggest(typed, MAX_SUGGESTIONS)) {
                items.add(new Item(":" + EmojiIndex.bestCode(e, typed) + ":", e, null));
            }
            suggestionStart = cursor - typed.length() - 1;
        } else {
            Map<String, PlayerInfo> players = new LinkedHashMap<>();
            String me = MentionChat.myName();
            for (PlayerInfo info : MentionChat.online()) {
                String n = info.getProfile().name();
                if (!n.equalsIgnoreCase(me)) players.put(n.toLowerCase(Locale.ROOT), info);
            }
            List<String> names = new ArrayList<>();
            for (PlayerInfo info : players.values()) names.add(info.getProfile().name());
            for (String n : Mentions.suggest(name, names, MAX_SUGGESTIONS)) {
                items.add(new Item("@" + n, null, players.get(n.toLowerCase(Locale.ROOT)).getSkin()));
            }
            suggestionStart = cursor - name.length() - 1;
        }
        suggestions = items;
        selected = 0;
        first = 0;
    }

    private boolean showingSuggestions() {
        return !dismissed && !suggestions.isEmpty();
    }

    private void accept(Item item) {
        String value = input.getValue();
        int cursor = input.getCursorPosition();
        if (suggestionStart < 0 || suggestionStart > cursor) return;
        String code = item.text() + " ";
        input.setValue(value.substring(0, suggestionStart) + code + value.substring(cursor));
        input.setCursorPosition(suggestionStart + code.length());
        suggestions = List.of();
        lastTyped = null;
        filled = null;
    }

    /** Puts the highlighted suggestion in the chat box, keeping the list open, like command suggestions. */
    private void fill() {
        String value = input.getValue();
        int cursor = input.getCursorPosition();
        if (suggestionStart < 0 || suggestionStart > cursor) return;
        String code = suggestions.get(selected).text();
        input.setValue(value.substring(0, suggestionStart) + code + value.substring(cursor));
        input.setCursorPosition(suggestionStart + code.length());
        filled = input.getValue();
    }

    private void insert(Emoji e) {
        String value = input.getValue();
        int cursor = input.getCursorPosition();
        boolean space = cursor > 0 && !Character.isWhitespace(value.charAt(cursor - 1));
        input.insertText((space ? " " : "") + e.code() + " ");
    }

    /** Moves the highlight, wrapping at the ends, and scrolls the list so it stays on screen. */
    private void select(int i) {
        int n = suggestions.size();
        selected = Math.floorMod(i, n);
        if (selected < first) first = selected;
        if (selected >= first + SHOWN) first = selected - SHOWN + 1;
    }

    private int shown() {
        return Math.min(SHOWN, suggestions.size());
    }

    /** True when the key was used here and the chat screen shouldn't see it. */
    public boolean keyPressed(int key, boolean shift) {
        refresh();
        if (showingSuggestions()) {
            switch (key) {
                case TAB -> {
                    // Like Minecraft's command suggestions: the first Tab fills in the top
                    // suggestion, and each Tab after that moves to the next one and fills it in.
                    if (filled != null) select(selected + (shift ? -1 : 1));
                    fill();
                    return true;
                }
                case ENTER, KP_ENTER -> {
                    accept(suggestions.get(selected));
                    return true;
                }
                case UP -> {
                    select(selected - 1);
                    fill();
                    return true;
                }
                case DOWN -> {
                    select(selected + 1);
                    fill();
                    return true;
                }
                case ESCAPE -> {
                    dismissed = true;
                    filled = null;
                    return true;
                }
                default -> {}
            }
        }
        if (pickerOpen && key == ESCAPE) {
            pickerOpen = false;
            return true;
        }
        return false;
    }

    public boolean mouseClicked(double mx, double my) {
        // smiley button
        if (emojiOn() && in(mx, my, buttonX, buttonY, 12, 12)) {
            pickerOpen = !pickerOpen;
            return true;
        }
        if (picX >= 0 && in(mx, my, picX, buttonY, 12, 12)) {
            Pictures.chooseAndSend();
            return true;
        }
        if (showingSuggestions()) {
            int top = suggestionsTop();
            for (int i = 0; i < shown(); i++) {
                if (in(mx, my, 2, top + i * ROW, suggestionsWidth() + 4, ROW)) {
                    accept(suggestions.get(first + i));
                    return true;
                }
            }
        }
        if (pickerOpen) {
            int px = pickerX(), py = pickerY();
            if (in(mx, my, px, py, COLS * CELL + 4, pickerHeight())) {
                // group tabs along the top
                List<Emoji> firstOfGroup = groupIcons();
                for (int g = 0; g < firstOfGroup.size(); g++) {
                    if (in(mx, my, px + 2 + g * 14, py + 2, 13, 13)) {
                        group = g;
                        scroll = 0;
                        return true;
                    }
                }
                List<Emoji> list = currentGroup();
                int col = (int) ((mx - px - 2) / CELL), row = (int) ((my - py - 18) / CELL);
                if (col >= 0 && col < COLS && row >= 0 && row < ROWS && my >= py + 18) {
                    int i = (scroll + row) * COLS + col;
                    if (i < list.size()) insert(list.get(i));
                }
                return true;
            }
        }
        for (Tab t : tabs) {
            if (in(mx, my, t.x, t.y, t.w, ROW)) {
                SpeakEasyClient.command("ch talk " + (t.channel.isEmpty() ? "all" : t.channel));
                return true;
            }
        }
        if (Pictures.hovered() != null) {
            Pictures.openHovered();
            return true;
        }
        return false;
    }

    public boolean mouseScrolled(double mx, double my, double amount) {
        Pictures.forgetHover();
        if (showingSuggestions() && suggestions.size() > SHOWN) {
            int top = suggestionsTop();
            if (in(mx, my, 0, top - 1, suggestionsWidth() + 8, shown() * ROW + 1)) {
                int step = amount > 0 ? -1 : amount < 0 ? 1 : 0;
                first = Math.clamp(first + step, 0, suggestions.size() - SHOWN);
                selected = Math.clamp(selected, first, first + SHOWN - 1);
                return true;
            }
        }
        if (!pickerOpen || !in(mx, my, pickerX(), pickerY(), COLS * CELL + 4, pickerHeight())) return false;
        int rows = (currentGroup().size() + COLS - 1) / COLS;
        scroll = Math.max(0, Math.min(Math.max(0, rows - ROWS), scroll - (int) Math.signum(amount)));
        return true;
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    // ---- drawing ----

    private int tabsY() {
        return input.getY() - ROW - 3;
    }

    private int suggestionsTop() {
        int bottom = tabs.isEmpty() ? input.getY() - 3 : tabsY() - 2;
        return bottom - shown() * ROW;
    }

    private int suggestionsWidth() {
        int w = 0;
        for (Item item : suggestions) w = Math.max(w, font.width(item.text()));
        // One very long shortcode further down shouldn't make the whole list wide; it gets cut short.
        return Math.min(w, MAX_LABEL) + 18;
    }

    private static final int MAX_LABEL = 110;

    private String fitted(Item item) {
        String s = item.text();
        if (font.width(s) <= MAX_LABEL) return s;
        return font.plainSubstrByWidth(s, MAX_LABEL - font.width("...")) + "...";
    }

    private int pickerX() { return screenWidth - (COLS * CELL + 4) - 2; }
    private int pickerHeight() { return 18 + ROWS * CELL + 2; }
    private int pickerY() { return input.getY() - 3 - pickerHeight(); }

    private List<Emoji> groupIcons() {
        List<Emoji> out = new ArrayList<>();
        for (int g = 0; g < EmojiIndex.GROUPS.size(); g++) {
            List<Emoji> l = SpeakEasyClient.index().group(groupNumber(g));
            if (!l.isEmpty()) out.add(l.getFirst());
        }
        return out;
    }

    /** Picker tab {@code i} to Emojibase group number; group 2 (skin tones) isn't shipped. */
    private static int groupNumber(int i) {
        return i >= 2 ? i + 1 : i;
    }

    private List<Emoji> currentGroup() {
        return SpeakEasyClient.index().group(groupNumber(group));
    }

    public void render(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        refresh();
        int right = input.getX() + input.getWidth();
        // The chat box background runs from 2 above the text to 10 below it; the buttons fill that.
        buttonY = input.getY() - 2;
        if (emojiOn()) {
            buttonX = right + 3;
            Emoji smile = SpeakEasyClient.index().byShortcode("slightly_smiling_face").orElse(null);
            boolean hot = in(mouseX, mouseY, buttonX, buttonY, 12, 12) || pickerOpen;
            g.fill(buttonX, buttonY, buttonX + 12, buttonY + 12, hot ? 0x80FFFFFF : 0x40FFFFFF);
            if (smile != null) McClient.sprite(g, EmojiChat.sprite(smile), buttonX + 1, buttonY + 1, 10, 10);
        }
        picX = -1;
        if (SpeakEasyClient.pictures()) {
            picX = (emojiOn() ? buttonX + 14 : right + 3);
            boolean hot = in(mouseX, mouseY, picX, buttonY, 12, 12);
            g.fill(picX, buttonY, picX + 12, buttonY + 12, hot ? 0x80FFFFFF : 0x40FFFFFF);
            Emoji frame = SpeakEasyClient.index().byShortcode("frame_with_picture").orElse(null);
            if (frame != null) McClient.sprite(g, EmojiChat.sprite(frame), picX + 1, buttonY + 1, 10, 10);
            if (hot) g.setTooltipForNextFrame(font, Component.translatable("speakeasy.client.send_picture"), mouseX, mouseY);
        }

        // channel tabs
        tabs.clear();
        List<String> chans = SpeakEasyClient.channels();
        if (!chans.isEmpty()) {
            int x = 2, y = tabsY();
            List<String> all = new ArrayList<>();
            all.add("");
            all.addAll(chans);
            for (String c : all) {
                Component label = c.isEmpty() ? Component.translatable("speakeasy.client.tab_all") : Component.literal("#" + c);
                int w = font.width(label) + 6;
                if (x + w > screenWidth - 2) break;
                boolean on = c.equals(SpeakEasyClient.focus());
                g.fill(x, y, x + w, y + ROW, on ? 0xC0306080 : 0x90000000);
                if (on) g.outline(x, y, w, ROW, 0xFF66AACC);
                g.text(font, label, x + 3, y + 2, on ? 0xFFFFFFFF : 0xFFAAAAAA, false);
                tabs.add(new Tab(c, x, y, w));
                x += w + 2;
            }
        }

        if (showingSuggestions()) {
            int top = suggestionsTop();
            int w = suggestionsWidth();
            int n = shown();
            boolean scrolls = suggestions.size() > SHOWN;
            int listRight = 3 + w + (scrolls ? 4 : 0);
            g.fill(1, top - 1, listRight, top + n * ROW, BG);
            for (int i = 0; i < n; i++) {
                int at = first + i;
                Item item = suggestions.get(at);
                int y = top + i * ROW;
                if (at == selected) g.fill(2, y, 2 + w, y + ROW, HILITE);
                if (item.emoji() != null) McClient.sprite(g, EmojiChat.sprite(item.emoji()), 3, y + 1, 9, 9);
                else if (item.skin() != null) PlayerFaceExtractor.extractRenderState(g, item.skin(), 3, y + 1, 9);
                g.text(font, fitted(item), 15, y + 2, at == selected ? 0xFFFFFF55 : 0xFFDDDDDD, false);
            }
            if (scrolls) {
                // A thin bar at the right edge shows there are more, and where the list is.
                int trackTop = top, trackH = n * ROW;
                int barH = Math.max(6, trackH * SHOWN / suggestions.size());
                int barY = trackTop + (trackH - barH) * first / (suggestions.size() - SHOWN);
                g.fill(listRight - 3, trackTop, listRight - 1, trackTop + trackH, 0x40FFFFFF);
                g.fill(listRight - 3, barY, listRight - 1, barY + barH, 0xC0FFFFFF);
            }
        }

        if (pickerOpen && emojiOn()) {
            int px = pickerX(), py = pickerY();
            int pw = COLS * CELL + 4;
            g.fill(px, py, px + pw, py + pickerHeight(), BG);
            g.outline(px, py, pw, pickerHeight(), BORDER);
            List<Emoji> icons = groupIcons();
            for (int i = 0; i < icons.size(); i++) {
                int tx = px + 2 + i * 14;
                if (i == group) g.fill(tx, py + 2, tx + 13, py + 15, HILITE);
                McClient.sprite(g, EmojiChat.sprite(icons.get(i)), tx + 2, py + 4, 9, 9);
            }
            List<Emoji> list = currentGroup();
            Emoji hover = null;
            for (int row = 0; row < ROWS; row++) {
                for (int col = 0; col < COLS; col++) {
                    int i = (scroll + row) * COLS + col;
                    if (i >= list.size()) break;
                    int x = px + 2 + col * CELL, y = py + 18 + row * CELL;
                    if (in(mouseX, mouseY, x, y, CELL, CELL)) {
                        g.fill(x, y, x + CELL, y + CELL, HILITE);
                        hover = list.get(i);
                    }
                    McClient.sprite(g, EmojiChat.sprite(list.get(i)), x + 2, y + 2, 10, 10);
                }
            }
            if (hover != null) g.setTooltipForNextFrame(font, Component.literal(hover.code() + "  " + hover.label()), mouseX, mouseY);
        }
    }
}

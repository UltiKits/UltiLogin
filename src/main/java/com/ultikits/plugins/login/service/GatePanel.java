package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.service.CredentialDialogs.Action;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.UiIcon;
import com.ultikits.ultitools.ui.layout.*;
import org.bukkit.Material;

import static com.ultikits.ultitools.ui.layout.FontSize.*;

/** The gate is purely decorative. Native fields and submit remain owned by the form. */
final class GatePanel {
    static final int INK = 0x151929, WHITE = 0xfff9ee, MUTED = 0xc0c9df, AMBER = 0xffcf80;
    private static final int FAR = 0x394f81, SUN = 0xe7a07e;
    private static final Node<Action> GATE = gate();

    private final Canvas.Builder<Action> canvas;

    private GatePanel(int width, int height) {
        canvas = Canvas.builder(width, height);
    }

    private void rect(int x, int y, int width, int height, int color) {
        canvas.at(x, y, Shape.rectangle().width(width).height(height).fill(color).build());
    }

    private void tile(int x, int y, int width, int height, int color) {
        canvas.at(x, y, Shape.rectangle().width(width).height(height).radius(1).fill(color).build());
    }

    private void center(BuildScope scope, Text text, FontSize size, int y, int color) {
        var label = Node.<Action>text(text).size(size).color(color);
        int width = scope.width(text, size, false);
        if (width <= 282) canvas.at(144 - width / 2, y, label);
        else canvas.at(3, y, Node.box(Style.builder().width(282).build(), label.overflow(Node.Overflow.ELLIPSIS)));
    }

    static Node<Action> draw(BuildScope scope, CredentialDialogs.Header header, Text title, Text error) {
        var panel = new GatePanel(288, header.height());
        panel.tile(0, 0, 288, 26, 0x273559);
        int titleWidth = scope.width(title, TITLE, true);
        if (titleWidth <= 74) panel.canvas.at(Math.max(95, 29 + titleWidth), 0, GATE);
        panel.rect(1, 25, 286, 1, AMBER);
        panel.rect(1, 24, 38, 1, AMBER);
        panel.canvas.at(6, 5, Node.icon(UiIcon.item(Material.TRIAL_KEY), 16));
        panel.canvas.at(27, 9, Node.box(Style.builder().width(174).build(),
                Node.<Action>text(title).size(TITLE).bold(true).color(WHITE).overflow(Node.Overflow.ELLIPSIS)));
        var button = new GatePanel(80, 18);
        button.tile(0, 0, 80, 18, 0x0d1120);
        button.tile(0, 0, 80, 16, 0x38435c);
        button.rect(2, 0, 76, 1, 0x57647d);
        button.rect(1, 15, 78, 1, 0x283041);
        Text commands = header.commands();
        int commandWidth = scope.width(commands, SMALL, false);
        var label = Node.<Action>text(commands).size(SMALL).color(WHITE);
        if (commandWidth <= 76) button.canvas.at(40 - commandWidth / 2, 5, label);
        // ELLIPSIS already supplies the full caption as a hover hint.
        else button.canvas.at(2, 5, Node.box(Style.builder().width(76).build(), label.overflow(Node.Overflow.ELLIPSIS)));
        var target = Node.target(commands, (Action) new CredentialDialogs.UseCommands(),
                button.canvas.build()).key("commands");
        panel.canvas.at(205, 4, target);
        panel.center(scope, header.warning(), BODY, 36, 0xffdb87);
        if (error != null) {
            // Registration has only one spare line between the title and the warning.
            int y = header.registered() ? 54 : 27;
            var size = scope.width(error, BODY, false) <= 278 ? BODY : SMALL;
            int width = Math.clamp(scope.width(error, size, false) + 6, 194, 288);
            panel.tile(144 - width / 2, y == 54 ? 50 : 26, width, y == 54 ? 13 : 10, 0x492c38);
            panel.center(scope, error, size, y, 0xffa39b);
        } else if (header.registered()) {
            panel.center(scope, header.timeout(), SMALL, 54, MUTED);
        }
        return panel.canvas.build();
    }

    private void hill(int x, int bottom, int h, int color) {
        for (int i = 0; i < h; i += 2) rect(x - h + i, bottom - i - 2, 2 * (h - i), 2, color);
    }

    private static Node<Action> gate() {
        var p = new GatePanel(99, 25);
        p.rect(5, 14, 89, 11, FAR);
        p.rect(11, 17, 77, 8, 0x7178aa);
        p.rect(17, 20, 65, 5, SUN);
        for (int i = 0; i < 7; i++) {
            p.rect(3 + (i * 17 + 7) % 93, 2 + i * 7 % 16, i % 2 + 1, 1, i % 2 == 0 ? 0x7178aa : AMBER);
        }
        p.tile(47, 3, 8, 8, 0xffedba);
        p.hill(34, 25, 12, FAR);
        p.hill(66, 25, 14, FAR);
        p.rect(22, 19, 54, 6, INK);
        for (int x : new int[]{21, 72}) {
            p.rect(x, 15, 5, 8, INK);
            p.rect(x + 2, 14, 1, 2, INK);
            p.rect(x + 2, 17, 1, 3, AMBER);
        }
        for (int x : new int[]{30, 66}) {
            p.rect(x, 11, 2, 13, INK);
            p.rect(x - 1, 12, 4, 4, 0xffcb65);
            p.rect(x, 13, 2, 2, WHITE);
        }
        for (int x : new int[]{42, 47, 52}) p.rect(x, 16, 3, 2, INK);
        for (int x : new int[]{37, 61}) {
            p.rect(x - 3, 12, 7, 13, INK);
            p.hill(x, 13, 6, INK);
            p.rect(x - 1, 14, 2, 4, SUN);
        }
        p.rect(37, 17, 24, 8, INK);
        p.rect(46, 20, 6, 5, SUN);
        p.rect(47, 19, 4, 1, SUN);
        p.rect(0, 23, 12, 2, INK);
        p.rect(81, 23, 18, 2, INK);
        int[] heights = {13, 18, 11, 8, 10, 16};
        for (int i = 0; i < heights.length; i++) {
            int x = i < 4 ? 5 + i * 5 : 88 + (i - 4) * 5, h = heights[i], step = (h - 3) / 3;
            p.rect(x - 1, 25 - h, 2, h, INK);
            for (int k = 1; k <= 3; k++) p.rect(x - k, 27 - h + (k - 1) * step, 2 * k, step, INK);
        }
        return p.canvas.build();
    }
}

package io.github.wbmjunior.speakeasy.server;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.arguments.StringArgument;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;

/** /report for everyone, and /speakeasy for staff. */
public final class StaffCommands {
    private StaffCommands() {}

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("MMM d HH:mm").withZone(ZoneId.systemDefault());

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("report")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> report(c, ""))
                        .then(Commands.argument("reason", StringArgument.greedyString())
                                .executes(c -> report(c, StringArgument.getString(c, "reason"))))));

        d.register(Commands.literal("speakeasy")
                // Minecraft 26.4 only lets vanilla permission checks gate a command, so this is the
                // lowest staff level; each command checks the configured staff level itself.
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_MODERATORS))
                .then(Commands.literal("reload").executes(staff(StaffCommands::reload)))
                .then(Commands.literal("reports").executes(staff(StaffCommands::reports)))
                .then(Commands.literal("pictures")
                        .then(Commands.literal("mute").then(Commands.argument("player", EntityArgument.player()).executes(staff(c -> mute(c, true)))))
                        .then(Commands.literal("unmute").then(Commands.argument("player", EntityArgument.player()).executes(staff(c -> mute(c, false)))))
                        .then(Commands.literal("approve").then(Commands.argument("id", StringArgument.word()).executes(staff(c -> picture(c, "approve")))))
                        .then(Commands.literal("deny").then(Commands.argument("id", StringArgument.word()).executes(staff(c -> picture(c, "deny")))))
                        .then(Commands.literal("delete").then(Commands.argument("id", StringArgument.word()).executes(staff(c -> picture(c, "delete")))))
                        .then(Commands.literal("waiting").executes(staff(StaffCommands::waiting)))));
    }

    private static Command<CommandSourceStack> staff(Command<CommandSourceStack> command) {
        return c -> {
            if (!SpeakEasyServer.get(c.getSource().getServer()).isStaff(c.getSource())) {
                c.getSource().sendFailure(Msg.t("speakeasy.staff.not_staff"));
                return 0;
            }
            return command.run(c);
        };
    }

    private static int report(CommandContext<CommandSourceStack> c, String reason) throws CommandSyntaxException {
        ServerPlayer by = c.getSource().getPlayerOrException();
        if (!SpeakEasyServer.get(c.getSource().getServer()).settings().reports()) {
            c.getSource().sendFailure(Msg.t("speakeasy.report.off"));
            return 0;
        }
        ServerPlayer about = EntityArgument.getPlayer(c, "player");
        if (about == by) {
            c.getSource().sendFailure(Msg.t("speakeasy.report.self"));
            return 0;
        }
        SpeakEasyServer s = SpeakEasyServer.get(c.getSource().getServer());
        List<String> msgs = s.recentMessages(about.getUUID());
        s.addReport(new SpeakEasyServer.Report(System.currentTimeMillis(), by.getPlainTextName(), about.getPlainTextName(), reason.strip(), msgs));
        c.getSource().sendSuccess(() -> Msg.t("speakeasy.report.sent", about.getDisplayName()), false);
        Component note = Msg.t("speakeasy.report.staff_note", by.getDisplayName(), about.getDisplayName(),
                reason.isBlank() ? Msg.t("speakeasy.report.no_reason") : Component.literal(reason.strip()))
                .withStyle(Style.EMPTY.withColor(ChatFormatting.GOLD)
                        .withHoverEvent(new HoverEvent.ShowText(Msg.t("speakeasy.report.staff_hover"))));
        for (ServerPlayer p : s.server().getPlayerList().getPlayers()) {
            if (p != by && s.isStaff(p)) p.sendSystemMessage(note);
        }
        return 1;
    }

    private static int reload(CommandContext<CommandSourceStack> c) {
        SpeakEasyServer s = SpeakEasyServer.get(c.getSource().getServer());
        s.reload();
        c.getSource().sendSuccess(() -> Msg.t("speakeasy.staff.reloaded", s.settings().preset().name().toLowerCase(java.util.Locale.ROOT)), true);
        return 1;
    }

    private static int reports(CommandContext<CommandSourceStack> c) {
        SpeakEasyServer s = SpeakEasyServer.get(c.getSource().getServer());
        List<SpeakEasyServer.Report> list = s.reports();
        if (list.isEmpty()) {
            c.getSource().sendSystemMessage(Msg.t("speakeasy.staff.no_reports"));
            return 0;
        }
        int from = Math.max(0, list.size() - 10);
        for (int i = list.size() - 1; i >= from; i--) {
            SpeakEasyServer.Report r = list.get(i);
            MutableComponent hover = Msg.t("speakeasy.staff.report_hover");
            if (r.messages().isEmpty()) hover.append("\n").append(Msg.t("speakeasy.staff.report_nothing"));
            for (String m : r.messages()) hover.append("\n").append(Component.literal(m).withStyle(ChatFormatting.GRAY));
            c.getSource().sendSystemMessage(Component.literal(WHEN.format(Instant.ofEpochMilli(r.time())) + " ")
                    .withStyle(ChatFormatting.DARK_GRAY)
                    .append(Msg.t("speakeasy.staff.report_line", r.by(), r.about(),
                            r.reason().isEmpty() ? "-" : r.reason()).withStyle(Style.EMPTY.withColor(ChatFormatting.WHITE)
                            .withHoverEvent(new HoverEvent.ShowText(hover)))));
        }
        c.getSource().sendSystemMessage(Msg.t("speakeasy.staff.reports_file", s.reportLog().file().toString()).withStyle(ChatFormatting.GRAY));
        return list.size();
    }

    private static int mute(CommandContext<CommandSourceStack> c, boolean mute) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(c, "player");
        SpeakEasyServer s = SpeakEasyServer.get(c.getSource().getServer());
        s.setPictureMuted(target.getUUID(), mute);
        s.log().write(c.getSource().getTextName() + (mute ? " stopped " : " allowed ") + target.getPlainTextName() + " posting pictures");
        c.getSource().sendSuccess(() -> Msg.t(mute ? "speakeasy.staff.muted" : "speakeasy.staff.unmuted", target.getDisplayName()), true);
        return 1;
    }

    private static int picture(CommandContext<CommandSourceStack> c, String what) {
        String id = StringArgument.getString(c, "id");
        return PictureService.staffAction(c.getSource(), what, id);
    }

    private static int waiting(CommandContext<CommandSourceStack> c) {
        return PictureService.listWaiting(c.getSource());
    }
}

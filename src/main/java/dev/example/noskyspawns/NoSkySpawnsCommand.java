package dev.example.noskyspawns;

import dev.example.noskyspawns.worldcore.WorldLink;
import dev.example.worldcore.api.Commands;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/**
 * {@code /noskyspawns} (alias {@code /nss}). The server enforces the
 * permission declared for the command in plugin.yml.
 */
final class NoSkySpawnsCommand implements TabExecutor {

    private static final List<String> SUBCOMMANDS =
            List.of("check", "reload");

    private final NoSkySpawnsPlugin plugin;

    NoSkySpawnsCommand(NoSkySpawnsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args
    ) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);

        switch (sub) {
            case "check" -> check(sender);
            case "reload" -> Commands.reload(sender, plugin::reloadSettings);
            default -> Commands.error(sender, "Usage: /" + label + " <check|reload>");
        }
        return true;
    }

    private void check(CommandSender sender) {
        Player player = Commands.player(sender);
        if (player == null) {
            return;
        }

        Settings settings = plugin.settings();
        WorldLink links = plugin.worldLink();
        Block block = player.getLocation().getBlock();
        SpawnPolicy.Verdict verdict = SpawnPolicy.evaluate(block, settings, links);
        String place = links.placeName(block)
                .map(name -> " Place: " + name + ".")
                .orElse("");

        boolean allLetThrough = settings.exposedSpawnChance() >= 1;

        if (verdict.blocked() && !allLetThrough) {
            String message = "Natural hostile spawns are blocked here: "
                    + verdict.reason() + ".";
            if (settings.exposedSpawnChance() > 0) {
                message += " Some still get through: "
                        + "exposed-spawn-chance is "
                        + settings.exposedSpawnChance() + ".";
            }
            if (!settings.exemptMobs().isEmpty()) {
                message += " Exempt mobs still spawn: "
                        + settings.exemptMobs().stream()
                        .map(mob -> mob.name().toLowerCase(Locale.ROOT))
                        .sorted()
                        .collect(Collectors.joining(", ")) + ".";
            }
            message += place;
            if (links.tagAt(block) == WorldLink.Tag.FORCE) {
                message += " This region is tagged noskyspawns:force.";
            }
            Commands.success(sender, message);
        } else {
            String reason = verdict.blocked()
                    ? "exposed-spawn-chance is " + settings.exposedSpawnChance()
                    : verdict.reason();
            Commands.warn(sender, "NoSkySpawns does not block spawns here: " + reason + "." + place);
        }
    }

    @Override
    public List<String> onTabComplete(
            CommandSender sender,
            Command command,
            String label,
            String[] args
    ) {
        if (args.length != 1) {
            return List.of();
        }
        return Commands.complete(SUBCOMMANDS, args[0]);
    }
}

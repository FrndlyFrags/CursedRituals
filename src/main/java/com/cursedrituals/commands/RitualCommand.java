package com.cursedrituals.commands;

import com.cursedrituals.location.LocationFinder.LocationSearchSession;
import com.cursedrituals.plugin.CursedRitualsPlugin;
import com.cursedrituals.ritual.Ritual;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import java.util.Arrays;
import java.util.List;

public class RitualCommand implements CommandExecutor, TabCompleter {
    private final CursedRitualsPlugin plugin;
    public RitualCommand(CursedRitualsPlugin plugin) { this.plugin = plugin; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) { sendHelp(sender); return true; }
        switch (args[0].toLowerCase()) {
            case "gui" -> {
                if (!checkPerm(sender, "ritual.gui")) return true;
                if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
                plugin.getRitualItemGUI().open(p);
            }
            case "start" -> {
                if (!checkPerm(sender, "ritual.start")) return true;
                if (plugin.getRitualManager().isActive()) {
                    sender.sendMessage(plugin.getConfigManager().getPrefix() + plugin.getConfigManager().getRitualAlreadyActive());
                    return true;
                }
                if (plugin.getItemPoolManager().isEmpty()) {
                    sender.sendMessage(plugin.getConfigManager().getPrefix() + plugin.getConfigManager().getPoolEmpty());
                    return true;
                }

                // Prepare location search session
                final LocationSearchSession session = plugin.getLocationFinder().startSearch();
                final java.util.concurrent.atomic.AtomicReference<Location> foundLoc = new java.util.concurrent.atomic.AtomicReference<>();

                sender.sendMessage(plugin.getConfigManager().getPrefix() + "§eRitual starting in §c10 §eseconds...");
                new org.bukkit.scheduler.BukkitRunnable() {
                    int countdown = 10;
                    @Override public void run() {
                        // Spread the search over the countdown to avoid lag
                        if (plugin.getConfigManager().isRandomLocation() && foundLoc.get() == null) {
                            foundLoc.set(session.findNext(5)); // Find 5 candidates per second
                        } else if (foundLoc.get() == null) {
                            foundLoc.set(plugin.getServer().getWorlds().get(0).getSpawnLocation());
                        }

                        if (countdown > 0) {
                            String msg;
                            if (countdown <= 3) {
                                msg = plugin.getConfigManager().getPrefix() + "§c§l" + countdown + "...";
                            } else {
                                msg = plugin.getConfigManager().getPrefix() + "§e☠ Ritual begins in §c" + countdown + " §eseconds!";
                            }
                            plugin.getServer().broadcastMessage(msg);
                            countdown--;
                        } else {
                            cancel();
                            if (!plugin.getRitualManager().isActive()) {
                                Location loc = foundLoc.get();
                                if (loc == null) loc = plugin.getServer().getWorlds().get(0).getSpawnLocation();

                                if (!plugin.getRitualManager().startRitual(plugin.getItemPoolManager().selectItem(), loc)) {
                                    plugin.getServer().broadcastMessage(plugin.getConfigManager().getPrefix() + plugin.getConfigManager().getPoolEmpty());
                                }
                            }
                        }
                    }
                }.runTaskTimer(plugin, 0L, 20L);
            }
            case "stop" -> {
                if (!checkPerm(sender, "ritual.stop")) return true;
                if (!plugin.getRitualManager().isActive()) {
                    sender.sendMessage(plugin.getConfigManager().getPrefix() + plugin.getConfigManager().getNoActiveRitual());
                    return true;
                }
                plugin.getRitualManager().stopRitual(true);
                sender.sendMessage(plugin.getConfigManager().getPrefix() + plugin.getConfigManager().getRitualStopped());
            }
            case "status" -> {
                if (!checkPerm(sender, "ritual.status")) return true;
                Ritual ritual = plugin.getRitualManager().getActiveRitual();
                if (ritual == null) {
                    sender.sendMessage(plugin.getConfigManager().getPrefix() + plugin.getConfigManager().getNoActiveRitual());
                    return true;
                }
                long sec = ritual.getRemainingTime() / 1000;
                sender.sendMessage("§8§m-------------------");
                sender.sendMessage("§c☠ ACTIVE RITUAL");
                sender.sendMessage("§7Item: §f" + ritual.getRewardItem().getType());
                sender.sendMessage("§7World: §f" + ritual.getCenterLocation().getWorld().getName());
                sender.sendMessage("§7Location: §f" + ritual.getCenterLocation().getBlockX() + ", " +
                        ritual.getCenterLocation().getBlockY() + ", " + ritual.getCenterLocation().getBlockZ());
                sender.sendMessage("§7Phase: §f" + ritual.getPhase());
                sender.sendMessage("§7Time Remaining: §f" + String.format("%02d:%02d", sec / 60, sec % 60));
                sender.sendMessage("§8§m-------------------");
            }
            case "locate" -> {
                if (!checkPerm(sender, "ritual.locate")) return true;
                Ritual ritual = plugin.getRitualManager().getActiveRitual();
                if (ritual == null) {
                    sender.sendMessage(plugin.getConfigManager().getPrefix() + plugin.getConfigManager().getNoActiveRitual());
                    return true;
                }
                Location loc = ritual.getCenterLocation();
                sender.sendMessage("§c☠ Ritual Location: §f" + loc.getWorld().getName() + " @ " +
                        loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ());
            }
            case "random" -> {
                if (!checkPerm(sender, "ritual.random")) return true;
                if (args.length < 2) {
                    sender.sendMessage(plugin.getConfigManager().getPrefix() + "Usage: /ritual random <start|stop>");
                    return true;
                }
                switch (args[1].toLowerCase()) {
                    case "start" -> {
                        if (plugin.getRitualManager().isRandomTimerActive()) {
                            sender.sendMessage(plugin.getConfigManager().getPrefix() + "§cRandom ritual timer is already enabled.");
                        } else {
                            plugin.getRitualManager().startRandomTimer();
                            sender.sendMessage(plugin.getConfigManager().getPrefix() + "§aRandom ritual timer enabled.");
                        }
                    }
                    case "stop" -> {
                        if (!plugin.getRitualManager().isRandomTimerActive()) {
                            sender.sendMessage(plugin.getConfigManager().getPrefix() + "§cRandom ritual timer is not enabled.");
                        } else {
                            plugin.getRitualManager().stopRandomTimer();
                            sender.sendMessage(plugin.getConfigManager().getPrefix() + "§cRandom ritual timer disabled.");
                        }
                    }
                    default -> sender.sendMessage(plugin.getConfigManager().getPrefix() + "Usage: /ritual random <start|stop>");
                }
            }
            case "reload" -> {
                if (!checkPerm(sender, "ritual.reload")) return true;
                plugin.reload();
                sender.sendMessage(plugin.getConfigManager().getPrefix() + plugin.getConfigManager().getConfigReloaded());
            }
            case "help" -> sendHelp(sender);
            default -> sendHelp(sender);
        }
        return true;
    }

    private boolean checkPerm(CommandSender sender, String perm) {
        if (!sender.hasPermission(perm)) {
            sender.sendMessage(plugin.getConfigManager().getPrefix() + plugin.getConfigManager().getNoPermission());
            return false;
        } return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage("§8§m-------------------");
        sender.sendMessage("§c☠ Item Rituals Commands");
        sender.sendMessage("§8§m-------------------");
        sender.sendMessage("§7/ritual gui §8- Open the ritual item GUI (left-click to add, right-click to remove)");
        sender.sendMessage("§7/ritual start §8- Start a ritual");
        sender.sendMessage("§7/ritual stop §8- Cancel active ritual");
        sender.sendMessage("§7/ritual status §8- Show ritual info");
        sender.sendMessage("§7/ritual locate §8- Show ritual coords");
        sender.sendMessage("§7/ritual random start/stop §8- Enable/disable random ritual timer");
        sender.sendMessage("§7/ritual reload §8- Reload config");
        sender.sendMessage("§8§m-------------------");
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return Arrays.asList("gui","start","stop","random","status","locate","reload","help");
        if (args.length == 2 && "random".equalsIgnoreCase(args[0])) return Arrays.asList("start","stop");
        return List.of();
    }
}

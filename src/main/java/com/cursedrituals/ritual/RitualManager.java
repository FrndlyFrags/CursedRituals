package com.cursedrituals.ritual;

import com.cursedrituals.cage.ObsidianCageManager;
import com.cursedrituals.location.LocationFinder;
import com.cursedrituals.plugin.CursedRitualsPlugin;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.scheduler.BukkitRunnable;

public class RitualManager {

    private final CursedRitualsPlugin plugin;
    private Ritual activeRitual;
    private BukkitRunnable ritualTask;
    private BukkitRunnable effectsTask;
    private BukkitRunnable lightningTask;
    private BukkitRunnable dayNightTask;
    private boolean dayNightActive = false;
    private boolean randomTimerActive = false;
    private BukkitRunnable randomTimerTask;

    public RitualManager(CursedRitualsPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isRandomTimerActive() {
        return randomTimerActive;
    }

    public void startRandomTimer() {
        if (randomTimerActive) return;
        randomTimerActive = true;
        scheduleNextRandomRitual();
    }

    public void stopRandomTimer() {
        randomTimerActive = false;
        if (randomTimerTask != null) {
            randomTimerTask.cancel();
            randomTimerTask = null;
        }
    }

    private void scheduleNextRandomRitual() {
        if (!randomTimerActive) return;
        if (randomTimerTask != null) {
            randomTimerTask.cancel();
        }

        int min = plugin.getConfigManager().getRandomTimerMinDelay();
        int max = plugin.getConfigManager().getRandomTimerMaxDelay();
        int delayMinutes = min + (int) (Math.random() * ((max - min) + 1));
        long delayTicks = delayMinutes * 60L * 20L;

        randomTimerTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (!randomTimerActive) return;
                if (isActive()) {
                    // If a ritual is already running (e.g. started manually),
                    // wait and try again in 1 minute.
                    new BukkitRunnable() {
                        @Override public void run() { scheduleNextRandomRitual(); }
                    }.runTaskLater(plugin, 1200L);
                    return;
                }
                if (plugin.getItemPoolManager().isEmpty()) {
                    // Pool is empty, wait and try again in 5 minutes
                    new BukkitRunnable() {
                        @Override public void run() { scheduleNextRandomRitual(); }
                    }.runTaskLater(plugin, 6000L);
                    return;
                }

                // Start the ritual (same countdown as the command)
                startRitual();
            }
        };
        randomTimerTask.runTaskLater(plugin, delayTicks);
        plugin.getLogger().info("Next random ritual scheduled in " + delayMinutes + " minutes.");
    }

    public boolean isActive() {
        return activeRitual != null && !activeRitual.isCompleted() && !activeRitual.isCancelled();
    }

    public Ritual getActiveRitual() {
        return activeRitual;
    }

    public boolean startRitual() {
        if (isActive()) return false;
        if (plugin.getItemPoolManager().isEmpty()) return false;
        startRitualWithCountdown();
        return true;
    }

    /**
     * Starts a ritual after a 10-second chat countdown, so players have a moment
     * to hear it coming. Used by /ritual start, the GUI start button and the
     * random ritual timer.
     */
    public void startRitualWithCountdown() {
        // Spread the location search over the countdown to avoid lag spikes
        final LocationFinder.LocationSearchSession session = plugin.getLocationFinder().startSearch();
        final java.util.concurrent.atomic.AtomicReference<Location> foundLoc = new java.util.concurrent.atomic.AtomicReference<>();

        new BukkitRunnable() {
            int countdown = 10;
            boolean preloaded = false;
            @Override public void run() {
                if (foundLoc.get() == null) {
                    if (plugin.getConfigManager().isRandomLocation()) {
                        foundLoc.set(session.findNext(5)); // Find 5 candidates per second
                    } else {
                        foundLoc.set(plugin.getServer().getWorlds().get(0).getSpawnLocation());
                    }
                }

                // Preload the ritual chunk async during the countdown so the force-load
                // at start doesn't cause a lag spike on the transition tick
                if (!preloaded && foundLoc.get() != null && foundLoc.get().getWorld() != null) {
                    preloaded = true;
                    Location loc = foundLoc.get();
                    plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () ->
                        loc.getChunk().load(true));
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
                    if (!isActive() && !plugin.getItemPoolManager().isEmpty()) {
                        Location loc = foundLoc.get();
                        if (loc == null) loc = plugin.getServer().getWorlds().get(0).getSpawnLocation();
                        startRitual(plugin.getItemPoolManager().selectItem(), loc);
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 20L);
    }

    public boolean startRitual(ItemStack selectedItem, Location location) {
        if (isActive()) return false;

        plugin.getItemPoolManager().reserveItem(selectedItem);

        int duration = plugin.getConfigManager().getRitualDuration();
        int radius = plugin.getConfigManager().getRitualRadius();
        activeRitual = new Ritual(selectedItem, location, duration, radius);

        // Keep the chunk loaded while the ritual is active to prevent lag from repeated loads
        if (location.getWorld() != null) {
            location.getChunk().setForceLoaded(true);
        }

        spawnRewardItem();
        startTasks();
        plugin.getObsidianCageManager().startCage(activeRitual);

        if (plugin.getConfigManager().isAnnounceStart()) {
            plugin.getAnnouncementManager().announceStart(activeRitual);
            plugin.getAnnouncementManager().sendTitleNotification(location, "Ritual Started", 10, 70, 20);
        }

        return true;
    }

    private void spawnRewardItem() {
        Location loc = activeRitual.getCenterLocation().clone().add(0, 1.5, 0);
        World world = loc.getWorld();
        if (world == null) return;

        ItemStack displayItem = activeRitual.getRewardItem().clone();
        Item dropped = world.dropItem(loc, displayItem);
        dropped.setPickupDelay(Integer.MAX_VALUE);
        dropped.setGravity(false);
        dropped.setVelocity(dropped.getVelocity().zero());
        dropped.setGlowing(plugin.getConfigManager().isGlowEffect());
        dropped.setInvulnerable(true);
        dropped.setMetadata("ritual_item", new FixedMetadataValue(plugin, true));
        dropped.setMetadata("ritual_reward", new FixedMetadataValue(plugin, true));
        dropped.addScoreboardTag("ritual_item");
        dropped.addScoreboardTag("ritual_reward");

        if (plugin.getConfigManager().isPreventDespawn()) {
            dropped.setUnlimitedLifetime(true);
        }

        activeRitual.setDroppedItem(dropped);
    }

    private void startTasks() {
        // Main ritual timer
        ritualTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (activeRitual == null) {
                    cancel();
                    return;
                }

                activeRitual.updatePhase();
                long remaining = activeRitual.getRemainingTime();

                if (remaining <= 0) {
                    completeRitual();
                    cancel();
                    return;
                }

                // Check for warning announcements
                double progress = activeRitual.getProgress();
                int expectedWarnings = (int) (progress * plugin.getConfigManager().getWarningCount());
                if (expectedWarnings > activeRitual.getWarningsSent() && plugin.getConfigManager().isAnnounceWarning()) {
                    activeRitual.incrementWarnings();
                    plugin.getAnnouncementManager().announceWarning(activeRitual);
                }

                // Keep item floating at center
                if (activeRitual.getDroppedItem() != null && activeRitual.getDroppedItem().isValid()) {
                    Location center = activeRitual.getCenterLocation().clone().add(0, 1.5, 0);
                    activeRitual.getDroppedItem().teleport(center);
                }
            }
        };
        ritualTask.runTaskTimer(plugin, 20L, 20L);

        // Effects task
        effectsTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (activeRitual == null || activeRitual.isCompleted() || activeRitual.isCancelled()) {
                    cancel();
                    return;
                }
                plugin.getEffectsManager().playEffects(activeRitual);
            }
        };
        effectsTask.runTaskTimer(plugin, 0L, plugin.getConfigManager().getParticleInterval());

        // Lightning task
        if (plugin.getConfigManager().isLightningEnabled()) {
            lightningTask = new BukkitRunnable() {
                @Override
                public void run() {
                    if (activeRitual == null || activeRitual.isCompleted() || activeRitual.isCancelled()) {
                        cancel();
                        return;
                    }
                    plugin.getEffectsManager().playLightning(activeRitual);
                }
            };
            long interval = calculateLightningInterval();
            lightningTask.runTaskTimer(plugin, interval * 20L, interval * 20L);
        }

        // BossBar
        if (plugin.getConfigManager().isBossBarEnabled()) {
            plugin.getBossBarManager().createBossBar(activeRitual);
        }
    }

    private long calculateLightningInterval() {
        if (!plugin.getConfigManager().isLightningIntensityScaling()) {
            return plugin.getConfigManager().getLightningBaseInterval();
        }
        double progress = activeRitual.getProgress();
        int base = plugin.getConfigManager().getLightningBaseInterval();
        int min = plugin.getConfigManager().getLightningMinInterval();
        return Math.max(min, (long) (base * (1.0 - progress * 0.8)));
    }

    public void completeRitual() {
        if (activeRitual == null) return;
        activeRitual.setCompleted(true);

        Location center = activeRitual.getCenterLocation();
        if (center != null && center.getWorld() != null) {
            Item droppedItem = activeRitual.getDroppedItem();
            if (droppedItem != null) {
                // Apply "Cursed " prefix to the reward item upon ritual completion
                ItemStack itemStack = droppedItem.getItemStack();
                org.bukkit.inventory.meta.ItemMeta meta = itemStack.getItemMeta();
                if (meta != null) {
                    String existingName = meta.hasDisplayName()
                            ? meta.getDisplayName()
                            : itemStack.getType().name().replace('_', ' ').toLowerCase();
                    meta.setDisplayName("§c☠ Cursed " + existingName);
                    itemStack.setItemMeta(meta);
                    droppedItem.setItemStack(itemStack);
                }

                droppedItem.setPickupDelay(0);
                droppedItem.setGravity(true);
                droppedItem.setInvulnerable(false);
                droppedItem.setGlowing(false);
                droppedItem.removeMetadata("ritual_reward", plugin);
            }
        }

        if (plugin.getConfigManager().isRemoveOnCompletion()) {
            plugin.getItemPoolManager().removeReservedItem(activeRitual.getRewardItem());
        } else {
            plugin.getItemPoolManager().unreserveItem(activeRitual.getRewardItem());
        }

        if (plugin.getConfigManager().isAnnounceComplete()) {
            plugin.getAnnouncementManager().announceComplete(activeRitual);
        }

        if (randomTimerActive) {
            scheduleNextRandomRitual();
        }

        if (plugin.getConfigManager().isSoundsEnabled()) {
            plugin.getEffectsManager().playCompletionSound(activeRitual.getCenterLocation());
        }

        plugin.getEffectsManager().playCompletionEffects(activeRitual);
        plugin.getBossBarManager().removeBossBar();
        plugin.getObsidianCageManager().stopCage();
        restoreWorldTime();

        final Ritual completedRitual = activeRitual;
        new BukkitRunnable() {
            @Override
            public void run() {
                if (activeRitual == completedRitual) {
                    cleanup();
                }
            }
        }.runTaskLater(plugin, 200L);
    }

    public void stopRitual(boolean cancelled) {
        if (activeRitual == null) return;
        activeRitual.setCancelled(true);

        Location center = activeRitual.getCenterLocation();
        if (center != null && center.getWorld() != null) {
            Item droppedItem = activeRitual.getDroppedItem();
            if (droppedItem != null) {
                droppedItem.remove();
            }
        }

        if (cancelled && plugin.getConfigManager().isReturnIfCancelled()) {
            plugin.getItemPoolManager().unreserveItem(activeRitual.getRewardItem());
        } else if (cancelled) {
            plugin.getItemPoolManager().removeReservedItem(activeRitual.getRewardItem());
        }

        if (plugin.getConfigManager().isAnnounceCancel()) {
            plugin.getAnnouncementManager().announceCancel(activeRitual);
        }

        if (randomTimerActive) {
            scheduleNextRandomRitual();
        }

        if (plugin.getConfigManager().isSoundsEnabled()) {
            plugin.getEffectsManager().playCancellationSound(activeRitual.getCenterLocation());
        }

        plugin.getBossBarManager().removeBossBar();
        plugin.getObsidianCageManager().stopCage();
        restoreWorldTime();
        cleanup();
    }

    private void restoreWorldTime() {
        if (activeRitual != null) {
            World world = activeRitual.getCenterLocation().getWorld();
            if (world != null) {
                world.setTime(6000L);
            }
        }
        dayNightActive = false;
    }

    private void cleanup() {
        if (activeRitual != null) {
            Location loc = activeRitual.getCenterLocation();
            if (loc != null && loc.getWorld() != null) {
                loc.getChunk().setForceLoaded(false);
            }
        }
        if (ritualTask != null) { ritualTask.cancel(); ritualTask = null; }
        if (effectsTask != null) { effectsTask.cancel(); effectsTask = null; }
        if (lightningTask != null) { lightningTask.cancel(); lightningTask = null; }
        if (dayNightTask != null) { dayNightTask.cancel(); dayNightTask = null; }
        if (randomTimerTask != null) { randomTimerTask.cancel(); randomTimerTask = null; }
        dayNightActive = false;
        activeRitual = null;
    }
}

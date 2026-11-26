package uk.uur.combat;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.*;

public final class UURCombat extends JavaPlugin implements Listener {
    private final Map<UUID, Long> lastGlide = new HashMap<>();
    private boolean enabled, notify;
    private double reduction;
    private long cooldown;
    private String message;

    @Override public void onEnable() {
        saveDefaultConfig();
        loadSettings();
        getServer().getPluginManager().registerEvents(this, this);
        // Track active gliding and prune expired entries once per second.
        getServer().getScheduler().runTaskTimer(this, () -> {
            long now = System.nanoTime();
            for (Player p : getServer().getOnlinePlayers()) {
                if (p.isGliding()) lastGlide.put(p.getUniqueId(), now);
            }
            lastGlide.entrySet().removeIf(e -> now - e.getValue() >= cooldown);
        }, 1L, 20L);
    }
    private void loadSettings() {
        enabled = getConfig().getBoolean("elytra-mace.enabled", true);
        notify = getConfig().getBoolean("elytra-mace.notify-player", true);
        double value = getConfig().getDouble("elytra-mace.damage-reduction", 0.4);
        reduction = Double.isFinite(value) ? Math.max(0, Math.min(1, value)) : 0.4;
        cooldown = Math.max(0, Math.min(3600, getConfig().getLong("elytra-mace.cooldown-seconds", 10))) * 1_000_000_000L;
        message = ChatColor.translateAlternateColorCodes('&', getConfig().getString("elytra-mace.message", "Elytra mace damage reduced!"));
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGlide(EntityToggleGlideEvent event) {
        if (event.getEntity() instanceof Player p) lastGlide.put(p.getUniqueId(), System.nanoTime());
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        if (p.isGliding()) lastGlide.put(p.getUniqueId(), System.nanoTime());
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!enabled || !(event.getDamager() instanceof Player p) || !(event.getEntity() instanceof Player)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (p.getInventory().getItemInMainHand().getType() != Material.MACE || p.hasPermission("uurcombat.bypass")) return;
        Long last = lastGlide.get(p.getUniqueId());
        if (!p.isGliding() && (last == null || System.nanoTime() - last >= cooldown)) return;
        event.setDamage(event.getDamage() * (1.0 - reduction));
        if (notify && reduction > 0) p.sendMessage(message);
    }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("uurcombat.admin")) return true;
        if (args.length != 1) return false;
        if (args[0].equalsIgnoreCase("reload")) {
            reloadConfig(); loadSettings(); sender.sendMessage("UURCombat configuration reloaded."); return true;
        }
        if (args[0].equalsIgnoreCase("status")) {
            sender.sendMessage("Elytra mace: " + (enabled ? "enabled" : "disabled") + ", reduction: " + reduction * 100 + "%, cooldown: " + cooldown / 1_000_000_000L + "s"); return true;
        }
        return false;
    }
}

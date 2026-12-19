package com.wildera.attributeswap;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * AttributeSwap: remembers a player's attack charge at the moment they swap items,
 * and if they hit within the swap window, the hit uses the NEW item's attributes
 * (mace smash, axe, spear, sword...) with the OLD item's charge. Nothing is
 * special-cased per weapon, so every combo works. Never cancels events, touches
 * only the damage of a swap hit, and stores one tiny record per player.
 */
public final class AttributeSwapPlugin extends JavaPlugin implements Listener {

    private record SwapData(int tick, float strength) {}

    private final Map<UUID, SwapData> swaps = new HashMap<>();
    private boolean enabled;
    private int window;
    private boolean fixCrits;
    private boolean debug;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        load();
        getServer().getPluginManager().registerEvents(this, this);
    }

    private void load() {
        reloadConfig();
        enabled = getConfig().getBoolean("enabled", true);
        window = Math.max(0, getConfig().getInt("window-ticks", 1));
        fixCrits = getConfig().getBoolean("fix-crits", true);
        debug = getConfig().getBoolean("debug", false);
    }

    /** Vanilla damage multiplier for a given attack charge (0..1). */
    private static double scale(double s) {
        return 0.2 + s * s * 0.8;
    }

    private void record(Player p) {
        if (!enabled || !p.hasPermission("attributeswap.use")) return;
        int now = Bukkit.getCurrentTick();
        SwapData old = swaps.get(p.getUniqueId());
        // Several swaps in one tick: keep the charge from before the FIRST swap.
        if (old != null && old.tick() == now) return;
        swaps.put(p.getUniqueId(), new SwapData(now, p.getAttackCooldown()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent e) {
        record(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOffhandSwap(PlayerSwapHandItemsEvent e) {
        record(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!enabled || e.getCause() != DamageCause.ENTITY_ATTACK) return;
        if (!(e.getDamager() instanceof Player p)) return;

        SwapData d = swaps.remove(p.getUniqueId());
        if (d == null) return;
        int age = Bukkit.getCurrentTick() - d.tick();
        if (age < 0 || age > window) return;

        float current = p.getAttackCooldown();
        double factor = scale(d.strength()) / scale(current);
        double dmg = e.getDamage();
        if (Math.abs(factor - 1.0) > 0.001) dmg *= factor;

        if (fixCrits
                && d.strength() > 0.9f && current <= 0.9f
                && !e.isCritical()
                && p.getInventory().getItemInMainHand().getType() != Material.MACE
                && p.getFallDistance() > 0f
                && !p.isOnGround() && !p.isClimbing() && !p.isInWater()
                && !p.isSprinting() && !p.isInsideVehicle()
                && !p.hasPotionEffect(PotionEffectType.BLINDNESS)) {
            dmg *= 1.5;
        }

        if (dmg != e.getDamage()) e.setDamage(dmg);
        if (debug) {
            p.sendActionBar(net.kyori.adventure.text.Component.text(
                    String.format("swap hit: charge %.2f -> %.2f, dmg %.2f", d.strength(), current, dmg)));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        swaps.remove(e.getPlayer().getUniqueId());
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 1 && a[0].equalsIgnoreCase("reload")) {
            load();
            s.sendMessage("AttributeSwap reloaded.");
        } else if (a.length == 1 && a[0].equalsIgnoreCase("toggle")) {
            enabled = !enabled;
            s.sendMessage("AttributeSwap " + (enabled ? "enabled" : "disabled") + " (until reload).");
        } else {
            s.sendMessage("Usage: /attributeswap <reload|toggle>");
        }
        return true;
    }
}

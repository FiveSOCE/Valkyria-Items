package com.mira.items.listener;

import com.mira.core.api.CooldownService;
import com.mira.core.api.MiraCore;
import com.mira.items.MiraItemsPlugin;
import com.mira.items.model.MiraAbility;
import com.mira.items.model.MiraItemDefinition;
import com.mira.items.service.AbilityRegistryService;
import com.mira.items.service.MiraItemService;
import com.mira.items.store.ItemStateStore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class SpecialItemListener implements Listener {
    private static final String EXCALIBUR_COOLDOWN = "miraitems:excalibur";
    private static final String EMPOWER_COOLDOWN = "miraitems:empower";

    private final MiraItemsPlugin plugin;
    private final MiraCore core;
    private final MiraItemService items;
    private final ItemStateStore state;
    private final AbilityRegistryService abilities;
    private final Map<UUID, PyroChain> pyroChains = new HashMap<>();
    private final Map<UUID, Long> lochaberCooldowns = new HashMap<>();
    private final Map<EntityDamageByEntityEvent, PyroChain> pendingPyro = new java.util.WeakHashMap<>();
    private int maintenanceRuns;

    public SpecialItemListener(MiraItemsPlugin plugin, MiraCore core, MiraItemService items,
                               ItemStateStore state, AbilityRegistryService abilities) {
        this.plugin = plugin;
        this.core = core;
        this.items = items;
        this.state = state;
        this.abilities = abilities;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker)) return;
        ItemStack weapon = attacker.getInventory().getItemInMainHand();
        Optional<MiraItemDefinition> definitionOptional = items.identify(weapon);
        if (definitionOptional.isEmpty()) return;
        MiraItemDefinition definition = definitionOptional.get();
        if (!state.enabled(definition.id())) return;

        if (event.getEntity() instanceof LivingEntity target
                && abilities.dispatchDamage(attacker, target, weapon, definition, event)) {
            return;
        }

        if (definition.ability(MiraAbility.PYRO) && event.getEntity() instanceof LivingEntity target) {
            applyPyro(event, attacker, target);
            return;
        }
        if (definition.ability(MiraAbility.EXCALIBUR) && event.getEntity() instanceof LivingEntity target) {
            applyExcalibur(weapon, attacker, target);
            return;
        }
        if (definition.ability(MiraAbility.LOCHABER) && event.getEntity() instanceof LivingEntity target) {
            applyLochaber(weapon, attacker, target);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItemInMainHand();
        Optional<MiraItemDefinition> definitionOptional = items.identify(item);
        if (definitionOptional.isEmpty()) return;
        MiraItemDefinition definition = definitionOptional.get();
        if (!state.enabled(definition.id())) return;

        if (abilities.dispatchInteract(player, item, definition, event)) return;
        if (!definition.ability(MiraAbility.EMPOWER)) return;

        UUID issueId = items.issueId(item).orElse(null);
        if (issueId == null) return;

        CooldownService cooldowns = core.cooldowns();
        if (cooldowns.active(issueId, EMPOWER_COOLDOWN)) {
            event.setCancelled(true);
            player.sendActionBar(Component.text("Empower! ready in " + remainingSeconds(issueId, EMPOWER_COOLDOWN) + "s", NamedTextColor.RED));
            return;
        }

        int duration = plugin.getConfig().getInt("mechanics.empower-duration-ticks", 600);
        player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, duration, 1, false, true, true));
        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, duration, 1, false, true, true));
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, duration, 1, false, true, true));

        long cooldownMillis = plugin.getConfig().getLong("mechanics.empower-cooldown-ticks", 6000L) * 50L;
        cooldowns.start(issueId, EMPOWER_COOLDOWN, Duration.ofMillis(Math.max(1L, cooldownMillis)));
        player.sendActionBar(Component.text("Empower! activated for 30 seconds.", NamedTextColor.AQUA));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        pyroChains.remove(id);
        pyroChains.values().removeIf(chain -> chain.targetId().equals(id));
    }

    public void maintenance() {
        maintenanceRuns++;
        long now = System.currentTimeMillis();
        pyroChains.values().removeIf(chain -> now - chain.lastHitMillis() >= pyroTimeout());
        int scanEvery = Math.max(1, plugin.getConfig().getInt("integrity.scan-interval-ticks", 40) / 20);

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (maintenanceRuns % scanEvery == 0) {
                int invalidated = items.sanitizeInventory(player);
                if (invalidated > 0) {
                    player.sendMessage(Component.text(invalidated + " altered MiraItem" + (invalidated == 1 ? " has" : "s have")
                            + " lost special-item backing.", NamedTextColor.RED));
                }
            }

            ItemStack held = player.getInventory().getItemInMainHand();
            Optional<MiraItemDefinition> heldDefinition = items.identify(held);
            if (heldDefinition.isEmpty()) continue;
            MiraItemDefinition definition = heldDefinition.get();

            if (definition.ability(MiraAbility.PYRO) && state.enabled(definition.id())) {
                PyroChain chain = pyroChains.get(player.getUniqueId());
                if (chain != null) pyroBar(player, chain.hitCount());
            }

            if (definition.ability(MiraAbility.LOCHABER) && state.enabled(definition.id())) {
                int duration = plugin.getConfig().getInt("mechanics.lochaber-fatigue-duration-ticks", 60);
                player.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, duration, 0, false, false, true));
            }

            UUID issueId = items.issueId(held).orElse(null);
            if (issueId == null) continue;

            String key = definition.ability(MiraAbility.EXCALIBUR) ? EXCALIBUR_COOLDOWN
                    : definition.ability(MiraAbility.EMPOWER) ? EMPOWER_COOLDOWN
                    : null;
            if (key != null && core.cooldowns().active(issueId, key)) {
                player.sendActionBar(Component.text(cleanName(definition.displayName()) + " cooldown: "
                        + remainingSeconds(issueId, key) + "s", NamedTextColor.YELLOW));
            }
        }
    }

    public long heldCooldownSeconds(ItemStack item) {
        MiraItemDefinition definition = items.identify(item, false).orElse(null);
        if (definition == null) return 0L;
        UUID issueId = items.issueIdNonMutating(item).orElse(null);
        if (issueId == null) return 0L;
        String key = definition.ability(MiraAbility.EXCALIBUR) ? EXCALIBUR_COOLDOWN
                : definition.ability(MiraAbility.EMPOWER) ? EMPOWER_COOLDOWN
                : null;
        return key == null ? 0L : remainingSeconds(issueId, key);
    }

    private void applyPyro(EntityDamageByEntityEvent event, Player attacker, LivingEntity target) {
        long now = System.currentTimeMillis();
        PyroChain previous = pyroChains.get(attacker.getUniqueId());
        int hit = 1;
        if (previous != null && previous.targetId().equals(target.getUniqueId()) && now - previous.lastHitMillis() < pyroTimeout()) {
            hit = Math.min(3, previous.hitCount() + 1);
        }
        pendingPyro.put(event, new PyroChain(target.getUniqueId(), now, hit));
        event.setDamage(event.getDamage() * pyroMultiplier(hit));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void confirmPyroHit(EntityDamageByEntityEvent event) {
        PyroChain next = pendingPyro.remove(event);
        if (event.isCancelled() || event.getFinalDamage() <= 0) return;
        Player attacker = event.getDamager() instanceof Player p ? p :
                event.getDamager() instanceof org.bukkit.entity.Projectile projectile
                && projectile.getShooter() instanceof Player shooter ? shooter : null;
        if (attacker == null) return;
        if (event.getEntity() instanceof Player victim) {
            PyroChain chain = pyroChains.get(victim.getUniqueId());
            if (chain != null && chain.targetId().equals(attacker.getUniqueId())) {
                pyroChains.remove(victim.getUniqueId());
                victim.sendActionBar(Component.text("Pyro combo reset | 1x next hit", NamedTextColor.RED));
            }
        }
        if (next != null) {
            pyroChains.put(attacker.getUniqueId(), next);
            pyroBar(attacker, next.hitCount());
            if (next.hitCount() >= 2 && plugin.getConfig().getBoolean("mechanics.pyro.sound.enabled", true)) {
                var at=event.getEntity().getLocation();
                var sounds=plugin.getConfig().getStringList("mechanics.pyro.sound.keys");
                if(sounds.isEmpty())sounds=java.util.List.of("minecraft:entity.wither.break_block","minecraft:block.anvil.land");
                float volume=(float)plugin.getConfig().getDouble("mechanics.pyro.sound.volume",1);
                float pitch=(float)plugin.getConfig().getDouble("mechanics.pyro.sound.pitch",1);
                if(!Float.isFinite(volume)||volume<=0)volume=1;
                if(!Float.isFinite(pitch)||pitch<=0)pitch=1;
                for(String sound:sounds){
                    if(sound.equalsIgnoreCase("minecraft:entity.wither.break_block")||sound.equalsIgnoreCase("ENTITY_WITHER_BREAK_BLOCK"))
                        at.getWorld().playSound(at,Sound.ENTITY_WITHER_BREAK_BLOCK,org.bukkit.SoundCategory.PLAYERS,volume,pitch);
                    else if(sound.equalsIgnoreCase("minecraft:block.anvil.land")||sound.equalsIgnoreCase("BLOCK_ANVIL_LAND"))
                        at.getWorld().playSound(at,Sound.BLOCK_ANVIL_LAND,org.bukkit.SoundCategory.PLAYERS,volume,pitch);
                    else at.getWorld().playSound(at,sound,org.bukkit.SoundCategory.PLAYERS,volume,pitch);
                }
            }
        }
    }

    private long pyroTimeout(){return Math.max(1,plugin.getConfig().getLong("mechanics.pyro.timeout-seconds",30))*1000L;}
    private double pyroMultiplier(int hit){var values=plugin.getConfig().getDoubleList("mechanics.pyro.damage-multipliers");double value=values.size()==3?values.get(Math.max(0,Math.min(2,hit-1))):new double[]{1,1.5,2}[Math.max(0,Math.min(2,hit-1))];return Double.isFinite(value)?Math.max(0,Math.min(10,value)):1;}
    private void pyroBar(Player player, int hits) {
        player.sendActionBar(Component.text("PYRO COMBO | " + hits + "/3 | " + pyroMultiplier(hits) + "x DAMAGE", NamedTextColor.GOLD));
    }

    private void applyExcalibur(ItemStack weapon, Player attacker, LivingEntity target) {
        UUID issueId = items.issueId(weapon).orElse(null);
        if (issueId == null) return;

        if (core.cooldowns().active(issueId, EXCALIBUR_COOLDOWN)) {
            attacker.sendActionBar(Component.text("Excalibur ready in " + remainingSeconds(issueId, EXCALIBUR_COOLDOWN) + "s", NamedTextColor.RED));
            return;
        }

        int duration = plugin.getConfig().getInt("mechanics.excalibur-duration-ticks", 60);
        target.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, duration, 0, false, true, true));
        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, duration, 0, false, true, true));

        long cooldownMillis = plugin.getConfig().getLong("mechanics.excalibur-cooldown-ticks", 600L) * 50L;
        core.cooldowns().start(issueId, EXCALIBUR_COOLDOWN, Duration.ofMillis(Math.max(1L, cooldownMillis)));
        attacker.sendActionBar(Component.text("Excalibur struck with royal force.", NamedTextColor.GOLD));
    }

    private void applyLochaber(ItemStack weapon, Player attacker, LivingEntity target) {
        UUID issueId = items.issueId(weapon).orElse(null);
        if (issueId == null) return;

        if (!(target instanceof Player)) return;
        long now=System.currentTimeMillis();
        lochaberCooldowns.values().removeIf(t->t<=now);
        if(lochaberCooldowns.containsKey(attacker.getUniqueId()))return;
        if(java.util.concurrent.ThreadLocalRandom.current().nextDouble(100)>=plugin.getConfig().getDouble("mechanics.lochaber.chance",15))return;

        Vector pull = attacker.getLocation().toVector().subtract(target.getLocation().toVector());
        if (pull.lengthSquared() < 0.0001D || pull.length() > plugin.getConfig().getDouble("mechanics.lochaber.maximum-distance",5)) return;

        double strength = plugin.getConfig().getDouble("mechanics.lochaber-pull-strength", 1.35D);
        pull.normalize().multiply(strength);
        pull.setY(Math.max(0.25D, pull.getY() + 0.15D));
        target.setVelocity(pull);
        lochaberCooldowns.put(attacker.getUniqueId(),now+Math.max(1,plugin.getConfig().getLong("mechanics.lochaber.cooldown-seconds",15))*1000L);
        if(plugin.getConfig().getBoolean("mechanics.lochaber.particles",true)){
            var from=target.getLocation().add(0,1,0);var delta=attacker.getLocation().add(0,1,0).toVector().subtract(from.toVector());
            for(int i=0;i<=16;i++)target.getWorld().spawnParticle(org.bukkit.Particle.CRIT,from.clone().add(delta.clone().multiply(i/16.0)),1,0,0,0,0);
        }
        attacker.sendActionBar(Component.text("Lochaber hooked " + target.getName() + "!", NamedTextColor.GREEN));
    }

    private long remainingSeconds(UUID issueId, String key) {
        Duration remaining = core.cooldowns().remaining(issueId, key);
        if (remaining == null || remaining.isZero() || remaining.isNegative()) return 0L;
        return Math.max(1L, (long) Math.ceil(remaining.toMillis() / 1000.0D));
    }

    private static String cleanName(String value) {
        return value == null ? "MiraItem" : value.replaceAll("(?i)&[0-9A-FK-ORX]", "");
    }

    private record PyroChain(UUID targetId, long lastHitMillis, int hitCount) { }
}

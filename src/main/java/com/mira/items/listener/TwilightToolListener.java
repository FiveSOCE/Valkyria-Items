package com.mira.items.listener;

import com.mira.items.MiraItemsPlugin;
import com.mira.items.service.MiraItemService;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public final class TwilightToolListener implements Listener {
    private final MiraItemsPlugin plugin;
    private final MiraItemService items;
    private final NamespacedKey expiry=new NamespacedKey("miraitems","twilight_expiry");
    public TwilightToolListener(MiraItemsPlugin plugin,MiraItemService items){this.plugin=plugin;this.items=items;}
    private boolean marked(ItemStack item){return item!=null&&item.hasItemMeta()&&item.getItemMeta().getPersistentDataContainer().has(expiry,PersistentDataType.LONG);}
    private boolean expired(Player p,EquipmentSlot hand){
        ItemStack item=p.getInventory().getItem(hand);
        if(!marked(item))return false;
        long end=items.twilightExpiry(item);
        if(end>System.currentTimeMillis())return false;
        p.getInventory().setItem(hand,new ItemStack(Material.AIR));
        p.playSound(p.getLocation(),Sound.ENTITY_ITEM_BREAK,1,1);
        p.getWorld().spawnParticle(Particle.PORTAL,p.getLocation().add(0,1,0),30,.4,.5,.4,.1);
        plugin.core().messages().send(p,"&cYour Twilight tool has expired or is invalid and has shattered.");
        return true;
    }
    @EventHandler(priority=EventPriority.LOWEST)
    public void interact(PlayerInteractEvent e){
        if(e.getHand()!=null&&expired(e.getPlayer(),e.getHand()))e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.LOWEST)
    public void damageBlock(BlockDamageEvent e){if(expired(e.getPlayer(),EquipmentSlot.HAND))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.LOWEST)
    public void breakBlock(BlockBreakEvent e){if(expired(e.getPlayer(),EquipmentSlot.HAND))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.LOWEST)
    public void attack(EntityDamageByEntityEvent e){if(e.getDamager() instanceof Player p&&expired(p,EquipmentSlot.HAND))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.LOWEST)
    public void fish(PlayerFishEvent e){if(expired(e.getPlayer(),EquipmentSlot.HAND)||expired(e.getPlayer(),EquipmentSlot.OFF_HAND)){e.setCancelled(true);e.getHook().remove();}}
    @EventHandler(priority=EventPriority.HIGHEST)
    public void prepareAnvil(PrepareAnvilEvent e){if(marked(e.getInventory().getItem(0))||marked(e.getInventory().getItem(1)))e.setResult(null);}
    @EventHandler(priority=EventPriority.HIGHEST)
    public void prepareGrindstone(PrepareGrindstoneEvent e){if(marked(e.getInventory().getItem(0))||marked(e.getInventory().getItem(1)))e.setResult(null);}
    @EventHandler(priority=EventPriority.HIGHEST)
    public void prepareSmithing(PrepareSmithingEvent e){for(ItemStack item:e.getInventory().getContents())if(marked(item)){e.setResult(null);return;}}
    public void maintenance(){
        for(Player p:Bukkit.getOnlinePlayers()){
            ItemStack held=p.getInventory().getItemInMainHand();
            if(!marked(held))continue;
            long end=items.twilightExpiry(held),seconds=Math.max(0,(end-System.currentTimeMillis())/1000);
            p.sendActionBar(net.kyori.adventure.text.Component.text(seconds==0?"Twilight tool expired — shatters on use":String.format("Twilight | %dh %02dm remaining",seconds/3600,(seconds%3600)/60)));
        }
    }
}

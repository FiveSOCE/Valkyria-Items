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
    private final Map<UUID,Long> barbarianUntil=new HashMap<>();
    private final Map<UUID,Long> stunnedUntil=new HashMap<>();
    private boolean roll(int level,int... chances){return level>0&&ThreadLocalRandom.current().nextInt(100)<chances[Math.min(level,chances.length)-1];}
    private boolean proc(Player p,String rune,int level,int seconds,int... chances){
        String key="miraitems:twilight:"+rune;
        if(level<=0||plugin.core().cooldowns().active(p.getUniqueId(),key)||!roll(level,chances))return false;
        plugin.core().cooldowns().start(p.getUniqueId(),key,java.time.Duration.ofSeconds(seconds));return true;
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void combat(EntityDamageByEntityEvent e){
        if(!(e.getDamager() instanceof Player p)||!(e.getEntity() instanceof Player)||e.getFinalDamage()<=0)return;
        var held=p.getInventory().getItemInMainHand();
        int level=items.twilightLevel(held,"Barbarian");long now=System.currentTimeMillis();
        if(level>0){
            if(proc(p,"barbarian",level,30,3,5,7))barbarianUntil.put(p.getUniqueId(),now+3000);
            if(barbarianUntil.getOrDefault(p.getUniqueId(),0L)>now)e.setDamage(e.getDamage()*1.5);
        }
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void confirmedHit(EntityDamageByEntityEvent e){
        if(!(e.getDamager() instanceof Player p)||!(e.getEntity() instanceof Player target)||e.getFinalDamage()<=0)return;
        var held=p.getInventory().getItemInMainHand();
        if(proc(p,"grave_robber",items.twilightLevel(held,"Grave Robber"),90,10,15,20)){
            stunnedUntil.put(target.getUniqueId(),System.currentTimeMillis()+2000);
            target.setVelocity(new org.bukkit.util.Vector());
        }
        if(proc(p,"reapers_throw",items.twilightLevel(held,"Reaper's Throw"),30,10,15,20)){
            var direction=target.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
            if(direction.lengthSquared()>0.0001){var velocity=direction.normalize().multiply(2.5).setY(.45);Bukkit.getScheduler().runTask(plugin,()->{if(target.isOnline()&&!target.isDead())target.setVelocity(velocity);});}
        }
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void stunMovement(PlayerMoveEvent e){
        if(e instanceof PlayerTeleportEvent||e.getTo()==null||stunnedUntil.getOrDefault(e.getPlayer().getUniqueId(),0L)<=System.currentTimeMillis())return;
        if(e.getFrom().distanceSquared(e.getTo())>0){var to=e.getFrom().clone();to.setYaw(e.getTo().getYaw());to.setPitch(e.getTo().getPitch());e.setTo(to);}
    }
    @EventHandler public void clearDeath(org.bukkit.event.entity.PlayerDeathEvent e){stunnedUntil.remove(e.getEntity().getUniqueId());barbarianUntil.remove(e.getEntity().getUniqueId());}
    @EventHandler public void clearQuit(PlayerQuitEvent e){stunnedUntil.remove(e.getPlayer().getUniqueId());barbarianUntil.remove(e.getPlayer().getUniqueId());}
    private final NamespacedKey reachKey=new NamespacedKey("miraitems","twilight_spear");
    private void reach(Player p){
        var attribute=p.getAttribute(org.bukkit.attribute.Attribute.ENTITY_INTERACTION_RANGE);
        if(attribute==null)return;
        int level=p.getGameMode()==GameMode.SURVIVAL?items.twilightLevel(p.getInventory().getItemInMainHand(),"Spartan's Spear"):0;
        double bonus=level==0?0:new double[]{.3,.7,1}[level-1];
        var existing=attribute.getModifiers().stream().filter(m->m.getKey().equals(reachKey)).findFirst().orElse(null);
        if(existing!=null&&existing.getAmount()==bonus&&bonus>0)return;
        if(existing!=null)attribute.removeModifier(existing);
        if(bonus>0)attribute.addModifier(new org.bukkit.attribute.AttributeModifier(reachKey,bonus,org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER));
    }
    @EventHandler public void held(PlayerItemHeldEvent e){Bukkit.getScheduler().runTask(plugin,()->reach(e.getPlayer()));}
    @EventHandler public void swap(PlayerSwapHandItemsEvent e){Bukkit.getScheduler().runTask(plugin,()->reach(e.getPlayer()));}
    @EventHandler public void join(PlayerJoinEvent e){reach(e.getPlayer());}
    public void shutdown(){for(Player p:Bukkit.getOnlinePlayers()){var a=p.getAttribute(org.bukkit.attribute.Attribute.ENTITY_INTERACTION_RANGE);if(a!=null)for(var m:a.getModifiers())if(m.getKey().equals(reachKey))a.removeModifier(m);}}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void fishingRewards(PlayerFishEvent e){
        if(e.getState()!=PlayerFishEvent.State.CAUGHT_FISH||!(e.getCaught() instanceof org.bukkit.entity.Item caught))return;
        Player p=e.getPlayer();ItemStack rod=p.getInventory().getItemInMainHand();
        if(rod.getType()!=Material.FISHING_ROD)rod=p.getInventory().getItemInOffHand();
        if(roll(items.twilightLevel(rod,"Double Catch"),10,20,30)){
            ItemStack extra=caught.getItemStack().clone();
            p.getWorld().dropItem(caught.getLocation(),extra);
        }
    }
    private boolean ore(Material m){return m.name().endsWith("_ORE")||m==Material.ANCIENT_DEBRIS;}
    private boolean log(Material m){return org.bukkit.Tag.LOGS.isTagged(m);}
    private boolean mature(org.bukkit.block.Block b){return b.getBlockData() instanceof org.bukkit.block.data.Ageable age&&age.getAge()==age.getMaximumAge()&&Set.of(Material.WHEAT,Material.CARROTS,Material.POTATOES,Material.BEETROOTS,Material.NETHER_WART).contains(b.getType());}
    private record Harvest(Material material,boolean mature,UUID issue){}
    private final Map<BlockBreakEvent,Harvest> harvests=new WeakHashMap<>();
    private boolean canBuild(Player p,Location at){
        try{
            var factions=Bukkit.getPluginManager().getPlugin("ValkyriaFactions");
            if(factions==null||!factions.isEnabled())return false;
            Class<?> type=Class.forName("com.mira.factions.api.MiraFactionsApi",true,factions.getClass().getClassLoader());
            var service=plugin.core().services().get(type);
            return service.isPresent()&&Boolean.TRUE.equals(type.getMethod("canBuild",Player.class,Location.class).invoke(service.get(),p,at));
        }catch(ReflectiveOperationException|RuntimeException ex){return false;}
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void bonusDrops(BlockDropItemEvent e){
        Player p=e.getPlayer();if(p.getGameMode()!=GameMode.SURVIVAL||extraBreaking.contains(p.getUniqueId()))return;
        var held=p.getInventory().getItemInMainHand();
        if(items.twilightExpiry(held)<=System.currentTimeMillis())return;
        Material material=e.getBlockState().getType();
        boolean grown=e.getBlockState().getBlockData() instanceof org.bukkit.block.data.Ageable age&&age.getAge()==age.getMaximumAge();
        int multiplier=1;
        if(ore(material)&&roll(items.twilightLevel(held,"Prospector"),10,20,30))multiplier=2;
        if(log(material)&&roll(items.twilightLevel(held,"Timber Fortune"),15,30,45))multiplier=3;
        if(grown&&Set.of(Material.WHEAT,Material.CARROTS,Material.POTATOES,Material.BEETROOTS,Material.NETHER_WART).contains(material)&&roll(items.twilightLevel(held,"Bountiful Harvest"),15,30,45))multiplier=3;
        var extras=new ArrayList<ItemStack>();
        if(multiplier>1)for(var entity:e.getItems()){
            var base=entity.getItemStack();
            if(base.hasItemMeta())continue;
            int remaining=base.getAmount()*(multiplier-1);
            while(remaining>0){var copy=base.clone();int n=Math.min(remaining,copy.getMaxStackSize());copy.setAmount(n);extras.add(copy);remaining-=n;}
        }
        if((material==Material.SAND||material==Material.RED_SAND||material==Material.GRAVEL)&&roll(items.twilightLevel(held,"Pulverise"),10,20,30))extras.add(new ItemStack(material==Material.GRAVEL?Material.FLINT:Material.GLASS));
        if(!extras.isEmpty()){var at=e.getBlock().getLocation().add(.5,.5,.5);Bukkit.getScheduler().runTask(plugin,()->{if(!e.isCancelled())for(var extra:extras)at.getWorld().dropItemNaturally(at,extra);});}
    }
    private final Set<UUID> extraBreaking=new HashSet<>();
    private boolean shovelBlock(Material m){return org.bukkit.Tag.MINEABLE_SHOVEL.isTagged(m)&&m.isBlock()&&!m.isAir();}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void devastation(BlockBreakEvent e){
        Player p=e.getPlayer();
        if(extraBreaking.contains(p.getUniqueId())||!e.isDropItems()||p.getGameMode()!=GameMode.SURVIVAL||!shovelBlock(e.getBlock().getType()))return;
        ItemStack held=p.getInventory().getItemInMainHand();
        if(!roll(items.twilightLevel(held,"Devastation"),50,75,100))return;
        UUID issue=items.issueIdNonMutating(held).orElse(null);if(issue==null)return;
        var center=e.getBlock().getLocation();
        var direction=p.getEyeLocation().getDirection();
        int axis=Math.abs(direction.getY())>=Math.max(Math.abs(direction.getX()),Math.abs(direction.getZ()))?1:Math.abs(direction.getX())>=Math.abs(direction.getZ())?0:2;
        Bukkit.getScheduler().runTask(plugin,()->{
            if(e.isCancelled()||!p.isOnline()||p.getGameMode()!=GameMode.SURVIVAL||!p.getWorld().equals(center.getWorld())||p.getLocation().distanceSquared(center)>64)return;
            if(!items.issueIdNonMutating(p.getInventory().getItemInMainHand()).filter(issue::equals).isPresent()||items.twilightExpiry(p.getInventory().getItemInMainHand())<=System.currentTimeMillis())return;
            extraBreaking.add(p.getUniqueId());
            try{
                for(int u=-2;u<=2;u++)for(int v=-2;v<=2;v++){
                    if(u==0&&v==0)continue;
                    var loc=center.clone().add(axis==0?0:u,axis==1?0:axis==0?u:v,axis==2?0:v);
                    if(loc.getBlockY()<loc.getWorld().getMinHeight()||loc.getBlockY()>=loc.getWorld().getMaxHeight()||!loc.getWorld().isChunkLoaded(loc.getBlockX()>>4,loc.getBlockZ()>>4))continue;
                    var block=loc.getBlock();if(!shovelBlock(block.getType())||block.getState() instanceof org.bukkit.block.TileState||!canBuild(p,loc))continue;
                    p.breakBlock(block);
                }
            }finally{extraBreaking.remove(p.getUniqueId());}
        });
    }
    public void maintenance(){
        long now=System.currentTimeMillis();stunnedUntil.values().removeIf(t->t<=now);barbarianUntil.values().removeIf(t->t<=now);
        for(Player p:Bukkit.getOnlinePlayers()){
            reach(p);
            ItemStack held=p.getInventory().getItemInMainHand();
            if(!marked(held))continue;
            long end=items.twilightExpiry(held),seconds=Math.max(0,(end-System.currentTimeMillis())/1000);
            p.sendActionBar(net.kyori.adventure.text.Component.text(seconds==0?"Twilight tool expired — shatters on use":String.format("Twilight | %dh %02dm remaining",seconds/3600,(seconds%3600)/60)));
        }
    }
}

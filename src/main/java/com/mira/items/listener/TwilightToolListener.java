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
    public void shutdown(){for(Player p:Bukkit.getOnlinePlayers()){var a=p.getAttribute(org.bukkit.attribute.Attribute.ENTITY_INTERACTION_RANGE);if(a!=null)for(var m:a.getModifiers())if(m.getKey().equals(reachKey))a.removeModifier(m);var speed=p.getAttribute(org.bukkit.attribute.Attribute.BLOCK_BREAK_SPEED);if(speed!=null)for(var m:speed.getModifiers())if(m.getKey().equals(momentumKey))speed.removeModifier(m);}}
    private record Cast(UUID issue,EquipmentSlot hand){}
    private final Map<UUID,Cast> casts=new HashMap<>();
    private ItemStack castRod(Player p,org.bukkit.entity.FishHook hook){
        Cast cast=casts.get(hook.getUniqueId());if(cast==null)return null;
        ItemStack rod=p.getInventory().getItem(cast.hand());
        return items.issueIdNonMutating(rod).filter(cast.issue()::equals).isPresent()&&items.twilightExpiry(rod)>System.currentTimeMillis()?rod:null;
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void fishingRewards(PlayerFishEvent e){
        Player p=e.getPlayer();var hook=e.getHook();
        if(e.getState()==PlayerFishEvent.State.FISHING){
            EquipmentSlot hand=e.getHand();if(hand==null)hand=EquipmentSlot.HAND;
            ItemStack rod=p.getInventory().getItem(hand);
            if(rod.getType()!=Material.FISHING_ROD||items.twilightExpiry(rod)<=System.currentTimeMillis())return;
            UUID issue=items.issueIdNonMutating(rod).orElse(null);
            if(issue!=null)casts.put(hook.getUniqueId(),new Cast(issue,hand));
            Bukkit.getScheduler().runTaskLater(plugin,()->casts.remove(hook.getUniqueId()),2400L);
            return;
        }
        ItemStack rod=castRod(p,hook);
        if(rod==null||p.getGameMode()!=GameMode.SURVIVAL)return;
        if(e.getState()==PlayerFishEvent.State.CAUGHT_ENTITY&&e.getCaught() instanceof Player target){
            if(canPoison(p,target)&&proc(p,"venomous_hook",items.twilightLevel(rod,"Venomous Hook"),15,100))
                target.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.POISON,100,0));
            casts.remove(hook.getUniqueId());return;
        }
        if(e.getState()==PlayerFishEvent.State.CAUGHT_FISH&&e.getCaught() instanceof org.bukkit.entity.Item caught){
            ItemStack original=caught.getItemStack();
            if(original.hasItemMeta()&&!Set.of(Material.BOW,Material.FISHING_ROD,Material.ENCHANTED_BOOK).contains(original.getType()))return;
            var junk=Set.of(Material.BOWL,Material.LEATHER,Material.LEATHER_BOOTS,Material.ROTTEN_FLESH,Material.STICK,Material.STRING,Material.POTION,Material.BONE,Material.INK_SAC,Material.TRIPWIRE_HOOK);
            // Deep Sea upgrades a portion of ordinary fish catches to treasure.
            int deep=items.twilightLevel(rod,"Deep Sea");
            if(Set.of(Material.COD,Material.SALMON,Material.TROPICAL_FISH,Material.PUFFERFISH).contains(original.getType())&&roll(deep,10,20,30)){
                var treasure=List.of(Material.NAME_TAG,Material.SADDLE,Material.NAUTILUS_SHELL);
                caught.setItemStack(new ItemStack(treasure.get(ThreadLocalRandom.current().nextInt(treasure.size()))));
            }else if(junk.contains(original.getType())&&roll(items.twilightLevel(rod,"Salvager"),15,30,45)){
                var useful=List.of(Material.IRON_INGOT,Material.GOLD_INGOT,Material.LAPIS_LAZULI,Material.EMERALD);
                caught.setItemStack(new ItemStack(useful.get(ThreadLocalRandom.current().nextInt(useful.size())),2));
            }
            if(!original.hasItemMeta()&&roll(items.twilightLevel(rod,"Double Catch"),10,20,30))
                p.getWorld().dropItem(caught.getLocation(),original.clone());
            if(roll(items.twilightLevel(rod,"Lost Treasure"),1,2,3)){
                ItemStack reward=customTreasure();if(reward!=null)p.getWorld().dropItem(caught.getLocation(),reward);
            }
            casts.remove(hook.getUniqueId());
        }
    }
    private boolean canPoison(Player p,Player target){
        if(p.equals(target)||!p.getWorld().equals(target.getWorld())||!p.getWorld().getPVP()||target.getGameMode()!=GameMode.SURVIVAL||target.isInvulnerable())return false;
        var twilight=Bukkit.getPluginManager().getPlugin("ValkyriaTwilight");
        if(twilight instanceof org.bukkit.plugin.java.JavaPlugin tz&&p.getWorld().getName().equals(tz.getConfig().getString("world")))return false;
        try{
            var factions=Bukkit.getPluginManager().getPlugin("ValkyriaFactions");if(factions==null||!factions.isEnabled())return false;
            Class<?> type=Class.forName("com.mira.factions.api.MiraFactionsApi",true,factions.getClass().getClassLoader());
            var service=plugin.core().services().get(type);if(service.isEmpty())return false;Object api=service.get();
            if(Boolean.TRUE.equals(type.getMethod("isSafeZone",Location.class).invoke(api,p.getLocation()))||Boolean.TRUE.equals(type.getMethod("isSafeZone",Location.class).invoke(api,target.getLocation())))return false;
            var first=(Optional<?>)type.getMethod("factionId",UUID.class).invoke(api,p.getUniqueId());
            var second=(Optional<?>)type.getMethod("factionId",UUID.class).invoke(api,target.getUniqueId());
            if(first.isPresent()&&first.equals(second))return false;
            String relation=String.valueOf(type.getMethod("relation",UUID.class,UUID.class).invoke(api,p.getUniqueId(),target.getUniqueId()));
            return relation.equals("NEUTRAL")||relation.equals("ENEMY");
        }catch(ReflectiveOperationException|RuntimeException ex){return false;}
    }
    private ItemStack withdrawReward(boolean money){
        try{
            var provider=Bukkit.getPluginManager().getPlugin("ValkyriaWithdraw");
            if(provider==null||!provider.isEnabled())return null;
            Object value=money?provider.getClass().getMethod("createTwilightMoneyReward",double.class).invoke(provider,5000D):provider.getClass().getMethod("createTwilightXpReward",long.class).invoke(provider,5L);
            return value instanceof ItemStack stack?stack:null;
        }catch(ReflectiveOperationException|RuntimeException ex){return null;}
    }
    private ItemStack customTreasure(){
        return switch(ThreadLocalRandom.current().nextInt(3)){
            case 0 -> unopenedRune();
            case 1 -> withdrawReward(true);
            default -> withdrawReward(false);
        };
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void excavation(BlockBreakEvent e){
        Player p=e.getPlayer();var b=e.getBlock();
        if(p.getGameMode()!=GameMode.SURVIVAL||extraBreaking.contains(p.getUniqueId())||!e.isDropItems()||!shovelBlock(b.getType())||placed(b))return;
        int level=items.twilightLevel(p.getInventory().getItemInMainHand(),"Excavation");
        if(!roll(level,1,2,3))return;
        var at=b.getLocation();var original=b.getType();
        Bukkit.getScheduler().runTask(plugin,()->{
            if(e.isCancelled()||!p.isOnline()||!p.getWorld().equals(at.getWorld())||!at.getWorld().isChunkLoaded(at.getBlockX()>>4,at.getBlockZ()>>4)||!at.getBlock().getType().isAir()||!canBuild(p,at))return;
            var block=at.getBlock();
            // Avoid joining adjacent chests and exposing unrelated inventory.
            for(var face:List.of(org.bukkit.block.BlockFace.NORTH,org.bukkit.block.BlockFace.SOUTH,org.bukkit.block.BlockFace.EAST,org.bukkit.block.BlockFace.WEST))if(block.getRelative(face).getType()==Material.CHEST||block.getRelative(face).getType()==Material.TRAPPED_CHEST)return;
            var old=block.getState();block.setType(Material.CHEST,false);
            var place=new BlockPlaceEvent(block,old,block.getRelative(org.bukkit.block.BlockFace.DOWN),new ItemStack(Material.CHEST),p,true,EquipmentSlot.HAND);
            Bukkit.getPluginManager().callEvent(place);
            if(place.isCancelled()||!place.canBuild()){old.update(true,false);return;}
            if(!(block.getState() instanceof org.bukkit.block.Chest chest)){old.update(true,false);return;}
            var inv=chest.getBlockInventory();
            inv.addItem(new ItemStack(Material.DIAMOND,ThreadLocalRandom.current().nextInt(1,5)),new ItemStack(Material.EMERALD,ThreadLocalRandom.current().nextInt(1,9)));
            ItemStack reward=customTreasure();if(reward!=null)inv.addItem(reward);
            plugin.core().messages().send(p,"&5&lValkyria &8>> &dYou uncovered a treasure chest!");
        });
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
        if(ore(material)&&!placed(e.getBlock())&&roll(items.twilightLevel(held,"Prospector"),10,20,30))multiplier=2;
        if(log(material)&&!placed(e.getBlock())&&roll(items.twilightLevel(held,"Timber Fortune"),15,30,45))multiplier=3;
        if(grown&&Set.of(Material.WHEAT,Material.CARROTS,Material.POTATOES,Material.BEETROOTS,Material.NETHER_WART).contains(material)&&roll(items.twilightLevel(held,"Bountiful Harvest"),15,30,45))multiplier=3;
        var extras=new ArrayList<ItemStack>();
        if(multiplier>1)for(var entity:e.getItems()){
            var base=entity.getItemStack();
            if(base.hasItemMeta())continue;
            int remaining=base.getAmount()*(multiplier-1);
            while(remaining>0){var copy=base.clone();int n=Math.min(remaining,copy.getMaxStackSize());copy.setAmount(n);extras.add(copy);remaining-=n;}
        }
        if((material==Material.SAND||material==Material.RED_SAND||material==Material.GRAVEL)&&roll(items.twilightLevel(held,"Pulverise"),10,20,30))extras.add(new ItemStack(material==Material.GRAVEL?Material.FLINT:Material.GLASS));
        if(log(material)&&!placed(e.getBlock())&&roll(items.twilightLevel(held,"Industrialisation"),5,10,15)){
            String name=material.name().replace("STRIPPED_","").replace("_LOG","").replace("_WOOD","").replace("_STEM","").replace("_HYPHAE","")+"_PLANKS";
            Material plank=Material.matchMaterial(name);if(plank!=null)extras.add(new ItemStack(plank,64));
        }
        if(!placed(e.getBlock())&&(material==Material.STONE||material==Material.DEEPSLATE)&&roll(items.twilightLevel(held,"Geode"),1,2,3)){
            var minerals=List.of(Material.DIAMOND,Material.EMERALD,Material.RAW_GOLD,Material.RAW_IRON,Material.LAPIS_LAZULI,Material.REDSTONE);
            extras.add(new ItemStack(minerals.get(ThreadLocalRandom.current().nextInt(minerals.size()))));
        }
        if(!placed(e.getBlock())&&(material==Material.SAND||material==Material.RED_SAND)&&roll(items.twilightLevel(held,"Runed Sand"),5,10,15)){
            ItemStack rune=unopenedRune();if(rune!=null)extras.add(rune);
        }
        if(!extras.isEmpty()){var at=e.getBlock().getLocation().add(.5,.5,.5);Bukkit.getScheduler().runTask(plugin,()->{if(!e.isCancelled())for(var extra:extras)at.getWorld().dropItemNaturally(at,extra);});}
    }
    private ItemStack unopenedRune(){
        try{
            var provider=Bukkit.getPluginManager().getPlugin("ValkyriaEnchantments");
            if(provider==null||!provider.isEnabled())return null;
            double r=ThreadLocalRandom.current().nextDouble(100);
            int level=r<60?1:r<90?2:3;
            Object value=provider.getClass().getMethod("createUnopenedRune",int.class).invoke(provider,level);
            return value instanceof ItemStack item?item:null;
        }catch(ReflectiveOperationException|RuntimeException ex){return null;}
    }
    private final Map<Location,Long> treeRewarded=new HashMap<>();
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void satisfaction(BlockBreakEvent e){
        Player p=e.getPlayer();var root=e.getBlock();
        if(extraBreaking.contains(p.getUniqueId())||!e.isDropItems()||p.getGameMode()!=GameMode.SURVIVAL)return;
        int level=items.twilightLevel(p.getInventory().getItemInMainHand(),"Satisfaction");
        if(level==0||!naturalTree(root))return;
        var at=root.getLocation();
        // Conservative local lockout to avoid repeated rolls on adjacent logs of one tree.
        long now=System.currentTimeMillis();
        treeRewarded.values().removeIf(t->t<=now);
        if(treeRewarded.keySet().stream().anyMatch(l->l.getWorld().equals(at.getWorld())&&l.distanceSquared(at)<=100))return;
        treeRewarded.put(at,now+120000);
        Material original=root.getType();
        Material reward=roll(level,3,5,9)?Material.ENCHANTED_GOLDEN_APPLE:roll(level,10,20,30)?Material.GOLDEN_APPLE:null;
        if(reward!=null)Bukkit.getScheduler().runTask(plugin,()->{if(!e.isCancelled()&&at.getBlock().getType()!=original)at.getWorld().dropItemNaturally(at.clone().add(.5,.5,.5),new ItemStack(reward));});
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
    private final NamespacedKey placedKey=new NamespacedKey("miraitems","twilight_placed");
    private int blockIndex(org.bukkit.block.Block b){return ((b.getY()-b.getWorld().getMinHeight())<<8)|((b.getX()&15)<<4)|(b.getZ()&15);}
    private boolean trackedMaterial(Material m){return shovelBlock(m)||log(m)||ore(m)||m==Material.SAND||m==Material.RED_SAND||m==Material.GRAVEL||m==Material.STONE||m==Material.DEEPSLATE;}
    private boolean placed(org.bukkit.block.Block b){
        int[] values=b.getChunk().getPersistentDataContainer().get(placedKey,PersistentDataType.INTEGER_ARRAY);
        return values!=null&&java.util.Arrays.binarySearch(values,blockIndex(b))>=0;
    }
    private void markPlaced(org.bukkit.block.Block b){
        var data=b.getChunk().getPersistentDataContainer();int[] values=data.get(placedKey,PersistentDataType.INTEGER_ARRAY);int key=blockIndex(b);
        if(values==null)values=new int[0];if(java.util.Arrays.binarySearch(values,key)>=0)return;
        int[] next=java.util.Arrays.copyOf(values,values.length+1);next[values.length]=key;java.util.Arrays.sort(next);data.set(placedKey,PersistentDataType.INTEGER_ARRAY,next);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void trackPlacement(BlockPlaceEvent e){if(trackedMaterial(e.getBlockPlaced().getType()))markPlaced(e.getBlockPlaced());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void pistonExtend(BlockPistonExtendEvent e){for(var b:e.getBlocks())if(trackedMaterial(b.getType()))markPlaced(b.getRelative(e.getDirection()));}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void pistonRetract(BlockPistonRetractEvent e){for(var b:e.getBlocks())if(trackedMaterial(b.getType()))markPlaced(b.getRelative(e.getDirection()));}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void fallingBlock(org.bukkit.event.entity.EntityChangeBlockEvent e){if(e.getEntity() instanceof org.bukkit.entity.FallingBlock&&trackedMaterial(e.getTo()))markPlaced(e.getBlock());}
    private boolean naturalTree(org.bukkit.block.Block root){
        if(!log(root.getType())||placed(root))return false;
        for(int y=0;y<=8;y++){
            var b=root.getRelative(0,y,0);
            if(b.getY()>=root.getWorld().getMaxHeight())break;
            for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
                var at=b.getRelative(x,0,z);
                if(at.getWorld().isChunkLoaded(at.getX()>>4,at.getZ()>>4)&&Tag.LEAVES.isTagged(at.getType())&&at.getBlockData() instanceof org.bukkit.block.data.type.Leaves leaves&&!leaves.isPersistent())return true;
            }
        }
        return false;
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void treeHarvest(BlockBreakEvent e){
        Player p=e.getPlayer();var root=e.getBlock();
        if(extraBreaking.contains(p.getUniqueId())||!e.isDropItems()||p.getGameMode()!=GameMode.SURVIVAL)return;
        ItemStack tool=p.getInventory().getItemInMainHand();
        if(items.twilightExpiry(tool)<=System.currentTimeMillis()||!naturalTree(root))return;
        int level=items.twilightLevel(tool,"Deforestation");
        if(!roll(level,50,75,100))return;
        var issue=items.issueIdNonMutating(tool).orElse(null);if(issue==null)return;
        var origin=root.getLocation();Material species=root.getType();
        var queue=new ArrayDeque<org.bukkit.block.Block>();var seen=new HashSet<Location>();var logs=new ArrayList<Location>();var leaves=new LinkedHashSet<Location>();queue.add(root);
        while(!queue.isEmpty()&&seen.size()<2048&&logs.size()<128){
            var b=queue.remove();var at=b.getLocation();
            if(!seen.add(at)||at.distanceSquared(origin)>256||!b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4)||b.getType()!=species||placed(b))continue;
            logs.add(at);
            for(int x=-1;x<=1;x++)for(int y=-1;y<=1;y++)for(int z=-1;z<=1;z++)if(x!=0||y!=0||z!=0){
                var adjacent=b.getRelative(x,y,z);
                if(adjacent.getY()>=b.getWorld().getMinHeight()&&adjacent.getY()<b.getWorld().getMaxHeight())queue.add(adjacent);
            }
            for(int x=-2;x<=2;x++)for(int y=-1;y<=2;y++)for(int z=-2;z<=2;z++){
                var leaf=b.getRelative(x,y,z);
                if(leaves.size()<256&&leaf.getWorld().isChunkLoaded(leaf.getX()>>4,leaf.getZ()>>4)&&leaf.getBlockData() instanceof org.bukkit.block.data.type.Leaves data&&!data.isPersistent())leaves.add(leaf.getLocation());
            }
        }
        Bukkit.getScheduler().runTask(plugin,()->{
            if(e.isCancelled()||!p.isOnline()||p.getGameMode()!=GameMode.SURVIVAL||!p.getWorld().equals(origin.getWorld())||p.getLocation().distanceSquared(origin)>64||!items.issueIdNonMutating(p.getInventory().getItemInMainHand()).filter(issue::equals).isPresent()||items.twilightExpiry(p.getInventory().getItemInMainHand())<=System.currentTimeMillis())return;
            extraBreaking.add(p.getUniqueId());
            try{
                for(var at:logs)if(at.getWorld().isChunkLoaded(at.getBlockX()>>4,at.getBlockZ()>>4)&&at.getBlock().getType()==species&&!placed(at.getBlock())&&canBuild(p,at))p.breakBlock(at.getBlock());
                for(var at:leaves)if(at.getWorld().isChunkLoaded(at.getBlockX()>>4,at.getBlockZ()>>4)&&at.getBlock().getBlockData() instanceof org.bukkit.block.data.type.Leaves data&&!data.isPersistent()&&canBuild(p,at))p.breakBlock(at.getBlock());
            }finally{extraBreaking.remove(p.getUniqueId());}
        });
    }
    private static final Map<Material,Material> COMPRESSIBLE=Map.ofEntries(
        Map.entry(Material.DIAMOND,Material.DIAMOND_BLOCK),Map.entry(Material.EMERALD,Material.EMERALD_BLOCK),
        Map.entry(Material.GOLD_INGOT,Material.GOLD_BLOCK),Map.entry(Material.IRON_INGOT,Material.IRON_BLOCK),
        Map.entry(Material.RAW_GOLD,Material.RAW_GOLD_BLOCK),Map.entry(Material.RAW_IRON,Material.RAW_IRON_BLOCK),
        Map.entry(Material.RAW_COPPER,Material.RAW_COPPER_BLOCK),Map.entry(Material.COPPER_INGOT,Material.COPPER_BLOCK),
        Map.entry(Material.REDSTONE,Material.REDSTONE_BLOCK),Map.entry(Material.LAPIS_LAZULI,Material.LAPIS_BLOCK),Map.entry(Material.COAL,Material.COAL_BLOCK));
    private final NamespacedKey momentumKey=new NamespacedKey("miraitems","twilight_momentum");
    private record Momentum(UUID issue,int streak,long last){}
    private final Map<UUID,Momentum> momentum=new HashMap<>();
    private void miningSpeed(Player p){
        var attribute=p.getAttribute(org.bukkit.attribute.Attribute.BLOCK_BREAK_SPEED);if(attribute==null)return;
        var current=momentum.get(p.getUniqueId());var held=p.getInventory().getItemInMainHand();
        int level=items.twilightLevel(held,"Momentum");
        double bonus=current!=null&&level>0&&p.getGameMode()==GameMode.SURVIVAL&&System.currentTimeMillis()-current.last()<3000&&items.issueIdNonMutating(held).filter(current.issue()::equals).isPresent()?Math.min(current.streak(),10)*level*.05:0;
        var existing=attribute.getModifiers().stream().filter(m->m.getKey().equals(momentumKey)).findFirst().orElse(null);
        if(existing!=null&&existing.getAmount()==bonus&&bonus>0)return;
        if(existing!=null)attribute.removeModifier(existing);
        if(bonus>0)attribute.addModifier(new org.bukkit.attribute.AttributeModifier(momentumKey,bonus,org.bukkit.attribute.AttributeModifier.Operation.ADD_SCALAR));
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void momentumBreak(BlockBreakEvent e){
        Player p=e.getPlayer();var held=p.getInventory().getItemInMainHand();
        if(p.getGameMode()!=GameMode.SURVIVAL||extraBreaking.contains(p.getUniqueId())||!Tag.MINEABLE_PICKAXE.isTagged(e.getBlock().getType())||items.twilightLevel(held,"Momentum")==0)return;
        UUID issue=items.issueIdNonMutating(held).orElse(null);if(issue==null)return;
        long now=System.currentTimeMillis();var prior=momentum.get(p.getUniqueId());
        int streak=prior!=null&&prior.issue().equals(issue)&&now-prior.last()<3000?Math.min(10,prior.streak()+1):1;
        momentum.put(p.getUniqueId(),new Momentum(issue,streak,now));miningSpeed(p);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void refinement(BlockDropItemEvent e){
        Player p=e.getPlayer();var held=p.getInventory().getItemInMainHand();
        if(p.getGameMode()!=GameMode.SURVIVAL||extraBreaking.contains(p.getUniqueId())||items.twilightLevel(held,"Refinement")==0)return;
        var eligible=new HashSet<Material>();
        for(var entity:e.getItems()){var stack=entity.getItemStack();if(!stack.hasItemMeta()&&COMPRESSIBLE.containsKey(stack.getType()))eligible.add(stack.getType());}
        if(eligible.isEmpty())return;
        Bukkit.getScheduler().runTaskLater(plugin,()->{
            if(e.isCancelled()||!p.isOnline()||p.getGameMode()!=GameMode.SURVIVAL||items.twilightLevel(p.getInventory().getItemInMainHand(),"Refinement")==0)return;
            for(Material material:eligible){
                int count=0;var inv=p.getInventory();var contents=inv.getStorageContents();
                for(var stack:contents)if(stack!=null&&stack.getType()==material&&!stack.hasItemMeta())count+=stack.getAmount();
                int blocks=count/9;if(blocks==0)continue;
                int remove=blocks*9;
                for(int slot=0;slot<contents.length&&remove>0;slot++){var stack=contents[slot];if(stack==null||stack.getType()!=material||stack.hasItemMeta())continue;int take=Math.min(remove,stack.getAmount());remove-=take;if(take==stack.getAmount())contents[slot]=null;else stack.setAmount(stack.getAmount()-take);}
                inv.setStorageContents(contents);
                while(blocks>0){int n=Math.min(64,blocks);for(var overflow:inv.addItem(new ItemStack(COMPRESSIBLE.get(material),n)).values())p.getWorld().dropItemNaturally(p.getLocation(),overflow);blocks-=n;}
            }
        },20L);
    }
    private static final Map<Material,Material> SEEDS=Map.of(Material.WHEAT,Material.WHEAT_SEEDS,Material.BEETROOTS,Material.BEETROOT_SEEDS,Material.CARROTS,Material.CARROT,Material.POTATOES,Material.POTATO,Material.NETHER_WART,Material.NETHER_WART);
    private boolean takeSeed(Player p,Material seed){
        var inv=p.getInventory();var contents=inv.getStorageContents();
        for(int i=0;i<contents.length;i++){var stack=contents[i];if(stack==null||stack.getType()!=seed||stack.hasItemMeta())continue;if(stack.getAmount()==1)inv.setItem(i,null);else{stack.setAmount(stack.getAmount()-1);inv.setItem(i,stack);}return true;}
        return false;
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void cropRunes(BlockBreakEvent e){
        Player p=e.getPlayer();var root=e.getBlock();var held=p.getInventory().getItemInMainHand();
        if(p.getGameMode()!=GameMode.SURVIVAL||extraBreaking.contains(p.getUniqueId())||!e.isDropItems()||!mature(root))return;
        Material crop=root.getType();var at=root.getLocation();boolean renewal=items.twilightLevel(held,"Renewal")>0;
        boolean fertilise=roll(items.twilightLevel(held,"Fertilisation"),10,20,30);
        if(!renewal&&!fertilise)return;
        UUID issue=items.issueIdNonMutating(held).orElse(null);if(issue==null)return;
        Bukkit.getScheduler().runTask(plugin,()->{
            if(e.isCancelled()||!p.isOnline()||p.getGameMode()!=GameMode.SURVIVAL||!p.getWorld().equals(at.getWorld())||p.getLocation().distanceSquared(at)>64||items.twilightExpiry(p.getInventory().getItemInMainHand())<=System.currentTimeMillis()||!items.issueIdNonMutating(p.getInventory().getItemInMainHand()).filter(issue::equals).isPresent()||!at.getWorld().isChunkLoaded(at.getBlockX()>>4,at.getBlockZ()>>4))return;
            var block=at.getBlock();
            if(renewal&&block.getType().isAir()&&canBuild(p,at)&&block.getRelative(org.bukkit.block.BlockFace.DOWN).getType()==(crop==Material.NETHER_WART?Material.SOUL_SAND:Material.FARMLAND)&&takeSeed(p,SEEDS.get(crop)))block.setType(crop,false);
            if(fertilise)for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
                if(x==0&&z==0)continue;var loc=at.clone().add(x,0,z);if(!loc.getWorld().isChunkLoaded(loc.getBlockX()>>4,loc.getBlockZ()>>4)||!canBuild(p,loc))continue;
                var b=loc.getBlock();if(!SEEDS.containsKey(b.getType())||!(b.getBlockData() instanceof org.bukkit.block.data.Ageable age)||age.getAge()>=age.getMaximumAge())continue;
                age.setAge(age.getAge()+1);var next=b.getState();next.setBlockData(age);var growth=new BlockGrowEvent(b,next);Bukkit.getPluginManager().callEvent(growth);if(!growth.isCancelled())growth.getNewState().update(true,false);
            }
        });
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void cultivate(PlayerInteractEvent e){
        if(cultivating.contains(e.getPlayer().getUniqueId())||e.getHand()!=EquipmentSlot.HAND||e.getAction()!=Action.RIGHT_CLICK_BLOCK||e.getClickedBlock()==null||e.getBlockFace()!=org.bukkit.block.BlockFace.UP||e.useInteractedBlock()==Event.Result.DENY||e.useItemInHand()==Event.Result.DENY)return;
        Player p=e.getPlayer();var held=p.getInventory().getItemInMainHand();int level=items.twilightLevel(held,"Cultivate");
        if(level==0||p.getGameMode()!=GameMode.SURVIVAL)return;
        var root=e.getClickedBlock();if(!Set.of(Material.DIRT,Material.GRASS_BLOCK,Material.DIRT_PATH).contains(root.getType()))return;
        var at=root.getLocation();UUID issue=items.issueIdNonMutating(held).orElse(null);if(issue==null)return;
        Bukkit.getScheduler().runTask(plugin,()->{
            if(e.isCancelled()||!p.isOnline()||!p.getWorld().equals(at.getWorld())||p.getLocation().distanceSquared(at)>64||p.getGameMode()!=GameMode.SURVIVAL||items.twilightExpiry(p.getInventory().getItemInMainHand())<=System.currentTimeMillis()||!items.issueIdNonMutating(p.getInventory().getItemInMainHand()).filter(issue::equals).isPresent()||at.getBlock().getType()!=Material.FARMLAND)return;
            for(int x=-level;x<=level;x++)for(int z=-level;z<=level;z++){
                if(x==0&&z==0)continue;var loc=at.clone().add(x,0,z);if(!loc.getWorld().isChunkLoaded(loc.getBlockX()>>4,loc.getBlockZ()>>4)||!canBuild(p,loc))continue;
                var b=loc.getBlock();if(!Set.of(Material.DIRT,Material.GRASS_BLOCK,Material.DIRT_PATH).contains(b.getType())||!b.getRelative(org.bukkit.block.BlockFace.UP).getType().isAir())continue;
                var check=new PlayerInteractEvent(p,Action.RIGHT_CLICK_BLOCK,p.getInventory().getItemInMainHand(),b,org.bukkit.block.BlockFace.UP,EquipmentSlot.HAND);
                // Check protection listeners, without recursively scheduling this rune.
                cultivating.add(p.getUniqueId());try{Bukkit.getPluginManager().callEvent(check);}finally{cultivating.remove(p.getUniqueId());}
                if(!check.isCancelled()&&check.useInteractedBlock()!=Event.Result.DENY&&check.useItemInHand()!=Event.Result.DENY)b.setType(Material.FARMLAND,false);
            }
        });
    }
    private final Set<UUID> cultivating=new HashSet<>();
    public void maintenance(){
        long now=System.currentTimeMillis();stunnedUntil.values().removeIf(t->t<=now);barbarianUntil.values().removeIf(t->t<=now);momentum.values().removeIf(m->now-m.last()>=3000);
        for(Player p:Bukkit.getOnlinePlayers()){
            reach(p);
            miningSpeed(p);
            ItemStack held=p.getInventory().getItemInMainHand();
            if(!marked(held))continue;
            long end=items.twilightExpiry(held),seconds=Math.max(0,(end-System.currentTimeMillis())/1000);
            p.sendActionBar(net.kyori.adventure.text.Component.text(seconds==0?"Twilight tool expired — shatters on use":String.format("Twilight | %dh %02dm remaining",seconds/3600,(seconds%3600)/60)));
        }
    }
}

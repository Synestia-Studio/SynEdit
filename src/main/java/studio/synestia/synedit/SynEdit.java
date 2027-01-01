package studio.synestia.synedit;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.world.block.BaseBlock;
import com.sk89q.worldedit.world.block.BlockState;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Event;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import io.papermc.paper.event.player.PlayerStopUsingItemEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class SynEdit extends JavaPlugin implements Listener {
    private final Map<UUID, List<BlockVector3>> points = new HashMap<>();
    private final Map<UUID, UUID> pointWorlds = new HashMap<>();
    private final Map<UUID, Tool> tools = new HashMap<>();
    private final Set<UUID> busy = ConcurrentHashMap.newKeySet();
    private BuilderPatterns patterns;
    private BiomeStudio biomes;
    private WorldEdit we;
    private File schematics;
    private NamespacedKey pathWandKey;
    private final Map<UUID,PathOptions> pathOptions = new HashMap<>();
    private final Map<UUID,WorkshopOptions> workshops = new HashMap<>();
    private record WorkshopAction(int style,int width,boolean junction) {}
    private final Map<UUID,WorkshopAction> workshopActions=new HashMap<>();
    private WorkshopAction action(Player p) {
        return workshopActions.getOrDefault(p.getUniqueId(),new WorkshopAction(0,5,true));
    }
    private WorkshopOptions workshop(Player p) {
        return workshops.getOrDefault(p.getUniqueId(),WorkshopOptions.defaults());
    }
    private void workshopCommand(Player p,String[] a) {
        if (a.length==1) { menu(p,"workshop",0); return; }
        if (!p.hasPermission("synedit.edit")) throw new IllegalArgumentException("No permission");
        if (a.length==3 && a[1].equalsIgnoreCase("toggle")) {
            var f=WorkshopOptions.Feature.valueOf(a[2].toUpperCase(Locale.ROOT));
            workshops.put(p.getUniqueId(),workshop(p).toggle(f));
            refreshWorkshop(p); msg(p,f.label+" updated."); return;
        }
        if (a.length==4 && a[1].equalsIgnoreCase("set")) {
            String key=a[2].toLowerCase(Locale.ROOT), value=a[3];
            switch (key) {
                case "bridge" -> { if (!List.of("auto","wood","stone","nether","end").contains(value)) throw new IllegalArgumentException("Unknown bridge style"); }
                case "preset" -> { if (!List.of("overworld","nether","end","desert").contains(value)) throw new IllegalArgumentException("Unknown preset"); }
                case "width" -> number(value,2,32);
                case "module" -> { if (!value.matches("[a-zA-Z0-9_-]+")) throw new IllegalArgumentException("Use a schematic name"); }
                case "pattern" -> { if (value.length()>256) throw new IllegalArgumentException("Pattern too long"); }
                default -> throw new IllegalArgumentException("Unknown workshop setting");
            }
            workshops.put(p.getUniqueId(),workshop(p).setting(key,value));
            refreshWorkshop(p); msg(p,key+" updated."); return;
        }
        throw new IllegalArgumentException("/se workshop [toggle <feature>|set <bridge|preset|module|width|pattern> <value>]");
    }
    private void refreshWorkshop(Player p) {
        var old=previews.get(p.getUniqueId());
        if (old!=null) preview(p,path(p),old.style,old.width,old.seed,old.decorated);
    }
    private final Map<UUID,Integer> handles = new HashMap<>();
    private record Drag(int index,Preview previous) {}
    private final Map<UUID,Drag> drags = new HashMap<>();
    private record LiveTarget(BlockVector3 point,long time) {}
    private final Map<UUID,LiveTarget> liveTargets=new HashMap<>();
    private final Map<UUID, Preview> previews = new HashMap<>();
    private final Map<UUID, UUID> previewRequests = new HashMap<>();
    private record Preview(UUID world, String style, int width, long seed, boolean decorated,
                           Map<BlockVector3,BaseBlock> blocks, Map<BlockVector3,BlockState> original) {}
    private record Tool(String kind, int radius, double chance, String pattern, String file) {}
    // A holder is used to identify menus without relying on inventory titles.
    private static final class Holder implements InventoryHolder {
        final String page; final int index; Inventory inventory;
        Holder(String page, int index) { this.page = page; this.index = index; }
        @Override public Inventory getInventory() { return inventory; }
    }
    @Override public void onEnable() {
        saveDefaultConfig();
        pathWandKey=new NamespacedKey(this,"path_wand");
        schematics = new File(getDataFolder(), "schematics");
        if (!schematics.mkdirs() && !schematics.isDirectory()) throw new IllegalStateException("Cannot create schematics directory");
        we = WorldEdit.getInstance();
        patterns = new BuilderPatterns(we);
        patterns.register();
        biomes = new BiomeStudio(this);
        Bukkit.getPluginManager().registerEvents(biomes, this);
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this,this::drawRoutes,5L,5L);
    }
    @Override public void onDisable() {
        if (patterns != null) patterns.unregister();
        for (var p : Bukkit.getOnlinePlayers()) clearPreview(p);
        previewRequests.clear();
        tools.clear(); points.clear(); pathOptions.clear(); workshops.clear(); workshopActions.clear(); liveTargets.clear(); handles.clear(); drags.clear();
    }
    void msg(Player p, String s) { p.sendMessage("§8[§bSynEdit§8] §r" + s); }
    private void guide(Player p) {
        msg(p, "§b/se gui §7• Guide | §b/se point §7• Mark targeted block | §b/se clear");
        msg(p, "§b/se roof <gable|hip|flat> <pitch> <pattern> §7• Selection");
        msg(p, "§b/se pathstyle <style> <width> [seed] [decorated|plain] §7• Build a marked route");
        msg(p, "§b/se preview <style> <width> [seed] [decorated|plain] §7• Preview before building");
        msg(p, "§b/se review | build | cancel | points §7• Preview and route controls");
        msg(p, "§b/se point move|remove <number> §7• Edit a marked point");
        msg(p, "§b/se wand §7• Get a path wand. Right-click to mark, left-click to remove the last point, sneak-right-click for styles.");
        msg(p, "§b/se settings §7• Path controls | §b/se option <name> <value> §7• Set a path option");
        msg(p, "§b/se path <width> <pattern> §7• Natural path with custom paving");
        msg(p, "§b/se road <width> <pattern> §7• Terrain path | §b/se bridge <width> <pattern> [rail_block]");
        msg(p, "§b/se extrude §7• Sweep first XY clipboard slice along points");
        msg(p, "§b/se scatter <schematic> <spacing> [seed] §7• Selection");
        msg(p, "§b/se tree <schematic> §7• Arm tree tool | §b/se detail <radius> <chance> <pattern>");
        msg(p, "§b/se off §7• Disarm tool | §b/se patterns §7• Pattern gallery");
        msg(p, "§b/se biome §7• Biome studio | §b/se biome help §7• Biome commands");
    }
    private void patternGuide(Player p) {
        msg(p, "§7Use these in FAWE commands, for example //set #secheck[stone][andesite][4]");
        msg(p, "#secheck[A][B][size] • Floor checkerboard | #secheck3d[A][B][size] • 3D checkerboard");
        msg(p, "#sestripe[A][B][size] • X stripes");
        msg(p, "#segrid[A][B][size] • X/Z grid lines over B");
        msg(p, "#sebrick[mortar][brick][size] • X/Y brick courses");
        msg(p, "#sefloorbrick[mortar][brick][size] • X/Z paving courses");
        msg(p, "#seherringbone[light][dark][size] • X/Z herringbone");
        msg(p, "#sediagonal[A][B][size] • Diagonal bands | #sedots[A][B][size] • Dots");
        msg(p, "#sezigzag[A][B][size] • Zigzag bands");
    }
    private List<BlockVector3> marks(Player p) {
        UUID id = p.getUniqueId(), world = p.getWorld().getUID();
        if (!world.equals(pointWorlds.put(id, world))) points.remove(id);
        return points.computeIfAbsent(id, k -> new ArrayList<>());
    }
    private void mark(Player p,org.bukkit.block.Block b) {
        var list=marks(p);
        if (list.size()>=128) throw new IllegalArgumentException("Maximum 128 points");
        list.add(BlockVector3.at(b.getX(),b.getY(),b.getZ()));
        clearPreview(p);
        handles.remove(p.getUniqueId());
        p.spawnParticle(Particle.END_ROD,b.getLocation().add(0.5,1.15,0.5),12,0.15,0.15,0.15,0);
        msg(p,"Point "+list.size()+" added.");
    }
    private void giveWand(Player p) {
        if (!p.hasPermission("synedit.edit")) throw new IllegalArgumentException("No permission");
        var wand=new ItemStack(Material.SPYGLASS);
        var meta=wand.getItemMeta();
        meta.setDisplayName("§bSynEdit Path Wand");
        meta.setLore(List.of("§7Right-click ground to mark a point","§7Hold right-click on a point to drag it",
                "§7Release to place it","§7Sneak-right-click for path styles"));
        meta.getPersistentDataContainer().set(pathWandKey,PersistentDataType.BYTE,(byte)1);
        wand.setItemMeta(meta);
        if (!p.getInventory().addItem(wand).isEmpty()) throw new IllegalArgumentException("Inventory is full");
        msg(p,"Path wand added to your inventory.");
    }
    private PathOptions options(Player p) {
        return pathOptions.getOrDefault(p.getUniqueId(),PathOptions.defaults());
    }
    private void option(Player p,String key,String value) {
        if (!p.hasPermission("synedit.edit")) throw new IllegalArgumentException("No permission");
        var next=options(p).change(key.toLowerCase(Locale.ROOT),value);
        pathOptions.put(p.getUniqueId(),next);
        var old=previews.get(p.getUniqueId());
        if (old!=null) preview(p,path(p),old.style,old.width,old.seed,old.decorated);
        msg(p,"Path option updated: "+key+" = "+value);
    }
    private int nearest(List<BlockVector3> list,org.bukkit.block.Block b) {
        if (b==null) return -1;
        int best=-1; double distance=16;
        for (int i=0;i<list.size();i++) {
            var v=list.get(i);
            double d=Math.pow(v.x()-b.getX(),2)+Math.pow(v.y()-b.getY(),2)+Math.pow(v.z()-b.getZ(),2);
            if (d<distance) { distance=d; best=i; }
        }
        return best;
    }
    private void drawRoutes() {
        for (var p:Bukkit.getOnlinePlayers()) {
            var item=p.getInventory().getItemInMainHand();
            if (!item.hasItemMeta() || !item.getItemMeta().getPersistentDataContainer().has(pathWandKey,PersistentDataType.BYTE)) continue;
            var list=marks(p);
            if (list.isEmpty()) continue;
            Integer selected=handles.get(p.getUniqueId());
            var target=selected==null?null:p.getTargetBlockExact(64);
            var drag=drags.get(p.getUniqueId());
            if (workshop(p).has(WorkshopOptions.Feature.LIVE) && drag!=null && drag.previous()!=null && target!=null
                    && drag.index()<list.size() && !busy.contains(p.getUniqueId())) {
                var q=BlockVector3.at(target.getX(),target.getY(),target.getZ());
                var last=liveTargets.get(p.getUniqueId()); long now=System.currentTimeMillis();
                if (last==null || (!last.point().equals(q) && now-last.time()>=1000)) {
                    var moved=new ArrayList<>(list); moved.set(drag.index(),q);
                    liveTargets.put(p.getUniqueId(),new LiveTarget(q,now));
                    var old=drag.previous();
                    preview(p,moved,old.style(),old.width(),old.seed(),old.decorated(),true);
                }
            }
            var points=new ArrayList<PathMath.Point>();
            for (int i=0;i<list.size();i++) {
                var v=list.get(i);
                boolean moving=selected!=null && selected==i && target!=null;
                var q=moving?BlockVector3.at(target.getX(),target.getY(),target.getZ()):v;
                points.add(new PathMath.Point(q.x(),q.y()+1.15,q.z()));
                if (p.getLocation().distanceSquared(location(p,q))<4096)
                    p.spawnParticle(Particle.END_ROD,location(p,q).add(0.5,1.15,0.5),moving?5:2,0.08,0.08,0.08,0);
            }
            int budget=240;
            for (int i=0;i<points.size()-1 && budget>0;i++) {
                var a=points.get(Math.max(0,i-1)); var b=points.get(i);
                var c=points.get(i+1); var d=points.get(Math.min(points.size()-1,i+2));
                int steps=Math.min(48,Math.max(1,(int)Math.hypot(c.x()-b.x(),c.z()-b.z())));
                for (int j=0;j<steps && budget>0;j++,budget--) {
                    double t=(double)j/steps;
                    var curve=options(p).curve();
                    var loc=new Location(p.getWorld(),PathMath.shaped(a.x(),b.x(),c.x(),d.x(),t,curve)+0.5,
                            PathMath.shaped(a.y(),b.y(),c.y(),d.y(),t,curve),
                            PathMath.shaped(a.z(),b.z(),c.z(),d.z(),t,curve)+0.5);
                    if (p.getLocation().distanceSquared(loc)<4096) p.spawnParticle(Particle.END_ROD,loc,1,0,0,0,0);
                }
            }
        }
    }
    private File schematic(String name) {
        if (!name.matches("[A-Za-z0-9_-]+\\.(schem|schematic)")) throw new IllegalArgumentException("Use a .schem or .schematic filename without spaces");
        File f = new File(schematics, name);
        if (!f.isFile()) throw new IllegalArgumentException("Schematic not found: " + name);
        return f;
    }
    private String[] files() {
        String[] f = schematics.list((dir, name) -> name.matches("[A-Za-z0-9_-]+\\.(schem|schematic)"));
        if (f == null) return new String[0];
        Arrays.sort(f); return f;
    }
    private int number(String s, int low, int high) {
        int n = Integer.parseInt(s);
        if (n < low || n > high) throw new IllegalArgumentException("Number must be " + low + "–" + high);
        return n;
    }
    private double decimal(String s, double low, double high) {
        double n = Double.parseDouble(s);
        if (!Double.isFinite(n) || n < low || n > high) throw new IllegalArgumentException("Number must be " + low + "–" + high);
        return n;
    }
    interface Job { void run(Operations op, ParserContext context) throws Exception; }
    void run(Player p, Job job) {
        if (!p.hasPermission("synedit.edit")) { msg(p, "§cNo permission."); return; }
        UUID id = p.getUniqueId();
        if (!busy.add(id)) { msg(p, "§eAn edit is already running."); return; }
        var actor = BukkitAdapter.adapt(p);
        var world = BukkitAdapter.adapt(p.getWorld());
        int min = p.getWorld().getMinHeight(), max = p.getWorld().getMaxHeight();
        int limit = Math.max(1, getConfig().getInt("max-blocks", 500000));
        int columns = Math.max(1, getConfig().getInt("max-columns", 100000));
        var local = we.getSessionManager().get(actor);
        msg(p, "§7Editing…");
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            EditSession edit = null;
            Operations op = null;
            String error = null;
            try {
                edit = we.newEditSessionBuilder().world(world).actor(actor).build();
                var context = new ParserContext();
                context.setActor(actor); context.setWorld(world); context.setExtent(edit);
                op = new Operations(edit, min, max, limit, columns);
                op.assets=schematics;
                job.run(op, context);
            } catch (Exception e) {
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                getLogger().warning("Edit failed: " + e);
            } finally {
                if (edit != null) {
                    try { edit.close(); local.remember(edit); }
                    catch (Exception e) { getLogger().warning("Could not save edit history: " + e); }
                }
                busy.remove(id);
            }
            String failure = error;
            int writes = op == null ? 0 : op.writes;
            if (isEnabled()) Bukkit.getScheduler().runTask(this, () -> {
                if (p.isOnline()) msg(p, failure == null ? "§aDone. §7" + writes + " block writes attempted."
                        : "§c" + failure + " §7Partial changes may be in //undo.");
            });
        });
    }
    private Pattern pattern(String s, ParserContext context) throws Exception {
        return we.getPatternFactory().parseFromInput(s, context);
    }
    Region selection(Player p) throws Exception {
        var actor = BukkitAdapter.adapt(p);
        return we.getSessionManager().get(actor).getSelection(BukkitAdapter.adapt(p.getWorld())).clone();
    }

    private Location location(Player p, BlockVector3 v) {
        return new Location(p.getWorld(),v.x(),v.y(),v.z());
    }

    private void clearPreview(Player p) {
        previewRequests.remove(p.getUniqueId());
        var old=previews.remove(p.getUniqueId());
        if (old==null || !old.world.equals(p.getWorld().getUID())) return;
        for (var v:old.blocks.keySet()) {
            var loc=location(p,v);
            p.sendBlockChange(loc,loc.getBlock().getBlockData());
        }
    }

    private void preview(Player p,List<BlockVector3> pts,String style,int width,long seed,boolean decorated) {
        preview(p,pts,style,width,seed,decorated,false);
    }
    private void preview(Player p,List<BlockVector3> pts,String style,int width,long seed,boolean decorated,boolean quiet) {
        if (!p.hasPermission("synedit.edit")) throw new IllegalArgumentException("No permission");
        UUID id=p.getUniqueId();
        if (!busy.add(id)) { msg(p,"An edit is already running."); return; }
        clearPreview(p);
        UUID request=UUID.randomUUID(), worldId=p.getWorld().getUID();
        previewRequests.put(id,request);
        var actor=BukkitAdapter.adapt(p);
        var world=BukkitAdapter.adapt(p.getWorld());
        int min=p.getWorld().getMinHeight(), max=p.getWorld().getMaxHeight();
        int limit=Math.max(1,Math.min(getConfig().getInt("max-blocks",500000),
                getConfig().getInt("max-preview-blocks",12000)));
        int columns=Math.max(1,getConfig().getInt("max-columns",100000));
        var settings=options(p);
        var workshop=workshop(p);
        if (!quiet) msg(p,"Preparing preview...");
        Bukkit.getScheduler().runTaskAsynchronously(this,() -> {
            Map<BlockVector3,BaseBlock> plan=null;
            Map<BlockVector3,BlockState> original=new HashMap<>();
            String error=null;
            List<String> notices=List.of();
            try (var edit=we.newEditSessionBuilder().world(world).actor(actor).build()) {
                var op=new Operations(edit,min,max,limit,columns);
                op.assets=schematics;
                var designer=new NaturalPaths(op,seed,settings,workshop);
                var ctx=new ParserContext(); ctx.setActor(actor); ctx.setWorld(world); ctx.setExtent(edit);
                Pattern paving=workshop.has(WorkshopOptions.Feature.PATTERNS) && !workshop.pattern().equals("none")
                        ?pattern(workshop.pattern(),ctx):null;
                plan=designer.plan(pts,width,style,decorated,paving);
                notices=designer.notices();
                for (var v:plan.keySet()) original.put(v,edit.getBlock(v));
            } catch (Exception ex) { error=ex.getMessage()==null ? ex.toString() : ex.getMessage(); }
            finally { busy.remove(id); }
            var result=plan; var failure=error; var routeNotices=notices;
            if (!isEnabled()) return;
            Bukkit.getScheduler().runTask(this,() -> {
                if (!request.equals(previewRequests.get(id))) return;
                previewRequests.remove(id);
                if (!p.isOnline() || !worldId.equals(p.getWorld().getUID())) return;
                if (failure!=null) { if (!quiet) msg(p,"Preview failed: "+failure); return; }
                routeNotices.forEach(n -> msg(p,n));
                if (result.isEmpty()) { msg(p,"No suitable terrain found."); return; }
                var preview=new Preview(worldId,style,width,seed,decorated,result,original);
                previews.put(id,preview);
                result.forEach((v,b) -> p.sendBlockChange(location(p,v),BukkitAdapter.adapt(b.toImmutableState())));
                if (!quiet) msg(p,"Preview shown to you only. Use /se review, /se build or /se cancel.");
            });
        });
    }

    private void resumePreview(Player p,List<BlockVector3> points,Preview old,int attempt) {
        if (!p.isOnline() || !p.getWorld().getUID().equals(old.world())) return;
        if (busy.contains(p.getUniqueId())) {
            if (attempt<20) Bukkit.getScheduler().runTaskLater(this,()->resumePreview(p,points,old,attempt+1),5L);
            else msg(p,"Preview is busy. Run /se preview again.");
            return;
        }
        preview(p,points,old.style(),old.width(),old.seed(),old.decorated());
    }

    private void buildPreview(Player p) {
        var preview=previews.get(p.getUniqueId());
        if (preview==null) throw new IllegalArgumentException("No active preview");
        if (!preview.world.equals(p.getWorld().getUID())) { clearPreview(p); throw new IllegalArgumentException("World changed"); }
        if (busy.contains(p.getUniqueId())) throw new IllegalArgumentException("An edit is already running");
        clearPreview(p);
        run(p,(op,c) -> {
            for (var entry:preview.original.entrySet())
                if (!op.edit.getBlock(entry.getKey()).equals(entry.getValue()))
                    throw new IllegalArgumentException("Terrain changed. Make a new preview.");
            preview.blocks.forEach(op::put);
        });
    }

    @EventHandler public void quit(PlayerQuitEvent e) {
        var p=e.getPlayer(); clearPreview(p); handles.remove(p.getUniqueId()); drags.remove(p.getUniqueId()); pathOptions.remove(p.getUniqueId()); workshops.remove(p.getUniqueId()); workshopActions.remove(p.getUniqueId()); liveTargets.remove(p.getUniqueId());
        points.remove(p.getUniqueId()); pointWorlds.remove(p.getUniqueId());
    }
    @EventHandler public void changedWorld(PlayerChangedWorldEvent e) {
        clearPreview(e.getPlayer()); handles.remove(e.getPlayer().getUniqueId()); drags.remove(e.getPlayer().getUniqueId());
    }
    @EventHandler public void stopDragging(PlayerStopUsingItemEvent e) {
        var p=e.getPlayer(); var drag=drags.remove(p.getUniqueId());
        liveTargets.remove(p.getUniqueId());
        if (drag==null) return;
        handles.remove(p.getUniqueId());
        var target=p.getTargetBlockExact(64); var list=marks(p);
        if (target==null || drag.index>=list.size()) return;
        list.set(drag.index,BlockVector3.at(target.getX(),target.getY(),target.getZ()));
        clearPreview(p); msg(p,"Curve point moved.");
        if (workshop(p).has(WorkshopOptions.Feature.LIVE) && drag.previous!=null && list.size()>=2) {
            var old=drag.previous;
            resumePreview(p,List.copyOf(list),old,0);
        }
    }
    private List<BlockVector3> path(Player p) {
        var result = List.copyOf(marks(p));
        if (result.size() < 2) throw new IllegalArgumentException("Mark at least two points with /se point");
        return result;
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player) || !sender.hasPermission("synedit.use")) return List.of();
        List<String> options = args.length == 1
                ? List.of("gui","help","workshop","junction","diagnose","repair","patterns","biome","wand","point","clear","roof","path","pathstyle","preview","review","settings","option","build","cancel","points","road","bridge",
                          "extrude","scatter","tree","detail","off","menu")
                : args.length == 2 && List.of("pathstyle","preview").contains(args[0].toLowerCase(Locale.ROOT)) ? new ArrayList<>(NaturalPaths.STYLES.keySet())
                : args.length == 5 && List.of("pathstyle","preview").contains(args[0].toLowerCase(Locale.ROOT)) ? List.of("decorated","plain")
                : args.length > 1 && args[0].equalsIgnoreCase("biome") && sender.hasPermission("synedit.edit")
                    ? biomes.suggestions(args) : List.of();
        String prefix = args.length == 0 ? "" : args[args.length-1].toLowerCase(Locale.ROOT);
        return options.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] a) {
        if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
        try {
            if (a.length == 0 || a[0].equalsIgnoreCase("gui")) { menu(p, "home", 0); return true; }
            switch (a[0].toLowerCase(Locale.ROOT)) {
                case "help" -> guide(p);
                case "wand" -> giveWand(p);
                case "settings" -> menu(p,"settings",0);
                case "workshop" -> workshopCommand(p,a);
                case "repair" -> {
                    if (a.length<3 || a.length>4) throw new IllegalArgumentException("/se repair <style> <width> [source_block]");
                    if (!workshop(p).has(WorkshopOptions.Feature.REPAIR)) throw new IllegalArgumentException("Enable REPAIR in /se workshop.");
                    var pts=path(p); String style=a[1].toLowerCase(Locale.ROOT);
                    int width=number(a[2],2,32);
                    String source=a.length==4?a[3].replace("minecraft:",""):null;
                    if (source!=null && !source.matches("[a-z0-9_]+")) throw new IllegalArgumentException("Use a block ID.");
                    run(p,(op,c)->PathRepair.apply(op,pts,style,width,source));
                }
                case "diagnose" -> {
                    var pts=path(p).stream().map(v->new PathMath.Point(v.x(),v.y(),v.z())).toList();
                    run(p,(op,c)-> {
                        var findings=PathDiagnostics.inspect(pts,new PathTerrain(op));
                        Bukkit.getScheduler().runTask(this,()-> {
                            if (!p.isOnline()) return;
                            msg(p,"Route diagnostics: "+findings.size()+" findings (maximum 64).");
                            for (var f:findings) {
                                msg(p,f.reason()+" at X "+f.x()+", Y "+f.y()+", Z "+f.z());
                                var color=f.reason().equals("obstacle")?org.bukkit.Color.RED:org.bukkit.Color.ORANGE;
                                p.spawnParticle(Particle.DUST,location(p,BlockVector3.at(f.x(),f.y()+1,f.z())).add(.5,.2,.5),
                                        8,.2,.2,.2,new Particle.DustOptions(color,1.2f));
                            }
                        });
                    });
                }
                case "junction" -> {
                    if (a.length!=3) throw new IllegalArgumentException("/se junction <style> <width>");
                    var pts=List.copyOf(marks(p)); int width=number(a[2],2,32);
                    String style=a[1].toLowerCase(Locale.ROOT);
                    var settings=options(p); var w=workshop(p);
                    if (!w.has(WorkshopOptions.Feature.JUNCTIONS)) throw new IllegalArgumentException("Enable path junctions in /se workshop.");
                    run(p,(op,c)->PathJunction.build(op,pts,style,width,w,settings));
                }
                case "option" -> {
                    if (a.length!=3) throw new IllegalArgumentException("/se option <curve|route|bridges|trees|edges|lights|decoration|steps|stagger> <value>");
                    option(p,a[1],a[2].toLowerCase(Locale.ROOT));
                }
                case "patterns" -> menu(p, "gallery", 0);
                case "biome" -> biomes.command(p, a);
                case "point" -> {
                    if (a.length>1) {
                        if (!p.hasPermission("synedit.edit")) throw new IllegalArgumentException("No permission");
                        if (a.length!=3) throw new IllegalArgumentException("/se point <move|remove> <number>");
                        var list=marks(p); int n=number(a[2],1,list.size())-1;
                        if (a[1].equalsIgnoreCase("remove")) list.remove(n);
                        else if (a[1].equalsIgnoreCase("move")) {
                            var b=p.getTargetBlockExact(128);
                            if (b==null) throw new IllegalArgumentException("Look at a block");
                            list.set(n,BlockVector3.at(b.getX(),b.getY(),b.getZ()));
                        } else throw new IllegalArgumentException("Choose move or remove");
                        clearPreview(p); handles.remove(p.getUniqueId()); msg(p,"Route point updated."); break;
                    }
                    var block = p.getTargetBlockExact(128);
                    if (block == null) throw new IllegalArgumentException("Look at a block within 128 blocks");
                    mark(p,block);
                }
                case "points" -> {
                    var list=marks(p);
                    for (int i=0;i<list.size();i++) msg(p,(i+1)+": "+list.get(i));
                    if (list.isEmpty()) msg(p,"No route points.");
                }
                case "clear" -> { marks(p).clear(); handles.remove(p.getUniqueId()); clearPreview(p); msg(p, "Points cleared."); }
                case "off" -> { tools.remove(p.getUniqueId()); msg(p, "Tool disabled."); }
                case "roof" -> {
                    if (a.length != 4) throw new IllegalArgumentException("/se roof <gable|hip|flat> <pitch 0–3> <pattern>");
                    var r = selection(p); String style = a[1]; double pitch = decimal(a[2], 0, 3); String mat = a[3];
                    run(p, (op,c) -> op.roof(r, style, pitch, pattern(mat,c)));
                }
                case "preview", "pathstyle" -> {
                    if (a.length < 3 || a.length > 5)
                        throw new IllegalArgumentException("/se " + a[0] + " <style> <width> [seed] [decorated|plain]");
                    var pts = path(p);
                    String style = a[1].toLowerCase(Locale.ROOT);
                    if (!NaturalPaths.STYLES.containsKey(style))
                        throw new IllegalArgumentException("Styles: " + String.join(", ", NaturalPaths.STYLES.keySet()));
                    int width = number(a[2], 2, 32);
                    long seed = a.length >= 4 ? Long.parseLong(a[3]) : 0L;
                    String mode = a.length == 5 ? a[4].toLowerCase(Locale.ROOT) : "decorated";
                    if (!List.of("decorated", "plain").contains(mode))
                        throw new IllegalArgumentException("Choose decorated or plain");
                    if (a[0].equalsIgnoreCase("preview")) preview(p,pts,style,width,seed,mode.equals("decorated"));
                    else {
                        clearPreview(p);
                        var settings=options(p); var workshop=workshop(p);
                        run(p, (op,c) -> new NaturalPaths(op,seed,settings,workshop).generate(pts,width,style,mode.equals("decorated"),
                                workshop.has(WorkshopOptions.Feature.PATTERNS) && !workshop.pattern().equals("none")
                                        ?pattern(workshop.pattern(),c):null));
                    }
                }
                case "build" -> buildPreview(p);
                case "cancel" -> { clearPreview(p); msg(p,"Preview cleared."); }
                case "review" -> {
                    if (!previews.containsKey(p.getUniqueId())) throw new IllegalArgumentException("No active preview");
                    menu(p,"review",0);
                }
                case "path", "road", "bridge" -> {
                    String mode = a[0].toLowerCase(Locale.ROOT);
                    if (a.length!=3 && !(mode.equals("bridge") && a.length==4))
                        throw new IllegalArgumentException("/se " + a[0] + " <width> <pattern>"
                                +(mode.equals("bridge")?" [rail_block]":""));
                    var pts = path(p); int width = number(a[1], 1, 32); String mat = a[2];
                    String rail=mode.equals("bridge")?ManualBridge.validateRail(a.length==4?a[3]:"oak_fence"):null;
                    clearPreview(p);
                    var settings=options(p); var workshop=workshop(p);
                    run(p, (op,c) -> {
                        if (mode.equals("path")) new NaturalPaths(op,0,settings,workshop).generate(pts,width,"natural",true,pattern(mat,c));
                        else if (mode.equals("bridge")) ManualBridge.build(op,pts,width,pattern(mat,c),rail);
                        else op.road(pts, width, pattern(mat,c), mode);
                    });
                }
                case "extrude" -> {
                    var pts = path(p);
                    var actor = BukkitAdapter.adapt(p);
                    var clip = we.getSessionManager().get(actor).getClipboard().getClipboard();
                    run(p, (op,c) -> op.extrude(pts, clip));
                }
                case "scatter" -> {
                    if (a.length < 3 || a.length > 4) throw new IllegalArgumentException("/se scatter <file.schem> <spacing> [seed]");
                    var r = selection(p); var file = schematic(a[1]); int spacing = number(a[2], 2, 128);
                    long seed = a.length == 4 ? Long.parseLong(a[3]) : System.nanoTime();
                    run(p, (op,c) -> op.scatter(r, spacing, Operations.load(file), seed));
                }
                case "tree" -> {
                    if (!p.hasPermission("synedit.edit")) throw new IllegalArgumentException("No permission");
                    if (a.length != 2) { menu(p, "trees", 0); break; }
                    schematic(a[1]); tools.put(p.getUniqueId(), new Tool("tree", 0, 0, "", a[1]));
                    msg(p, "Tree tool armed. Right-click a block with a blaze rod.");
                }
                case "detail" -> {
                    if (!p.hasPermission("synedit.edit")) throw new IllegalArgumentException("No permission");
                    if (a.length != 4) throw new IllegalArgumentException("/se detail <radius> <chance 0–1> <pattern>");
                    tools.put(p.getUniqueId(), new Tool("detail", number(a[1], 1, 16), decimal(a[2], 0, 1), a[3], ""));
                    msg(p, "Detail brush armed. Right-click a block with a blaze rod.");
                }
                case "menu" -> {
                    if (a.length != 2 || !List.of("roof","path","road","bridge","trees","scatter","detail","gallery").contains(a[1]))
                        throw new IllegalArgumentException("Unknown menu");
                    menu(p, a[1], 0);
                }
                default -> guide(p);
            }
        } catch (Exception e) { msg(p, "§c" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage())); }
        return true;
    }

    @EventHandler public void interact(PlayerInteractEvent e) {
        var p = e.getPlayer();
        var item=p.getInventory().getItemInMainHand();
        if (e.getHand()==org.bukkit.inventory.EquipmentSlot.HAND && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(pathWandKey,PersistentDataType.BYTE)
                && p.hasPermission("synedit.edit")) {
            if (e.getAction()!=Action.RIGHT_CLICK_BLOCK && e.getAction()!=Action.RIGHT_CLICK_AIR
                    && e.getAction()!=Action.LEFT_CLICK_BLOCK && e.getAction()!=Action.LEFT_CLICK_AIR) return;
            if (!p.isSneaking() && e.getAction()==Action.RIGHT_CLICK_BLOCK && e.getClickedBlock()!=null
                    && item.getType()==Material.SPYGLASS && !handles.containsKey(p.getUniqueId())) {
                int n=nearest(marks(p),e.getClickedBlock());
                if (n>=0) {
                    var old=previews.get(p.getUniqueId());
                    drags.put(p.getUniqueId(),new Drag(n,old));
                    handles.put(p.getUniqueId(),n);
                    clearPreview(p);
                    e.setUseInteractedBlock(Event.Result.DENY);
                    e.setUseItemInHand(Event.Result.ALLOW);
                    p.startUsingItem(org.bukkit.inventory.EquipmentSlot.HAND);
                    return;
                }
            }
            e.setCancelled(true);
            try {
                if (e.getAction()==Action.LEFT_CLICK_BLOCK || e.getAction()==Action.LEFT_CLICK_AIR) {
                    var list=marks(p);
                    if (handles.remove(p.getUniqueId())!=null) { msg(p,"Point move cancelled."); return; }
                    var target=e.getClickedBlock()!=null?e.getClickedBlock():p.getTargetBlockExact(64);
                    int n=nearest(list,target);
                    if (n>=0) { handles.put(p.getUniqueId(),n); msg(p,"Point "+(n+1)+" selected. Aim and right-click to place it."); }
                    else if (!list.isEmpty()) { list.removeLast(); clearPreview(p); msg(p,"Last point removed."); }
                } else if (handles.containsKey(p.getUniqueId())) {
                    var target=e.getClickedBlock()!=null?e.getClickedBlock():p.getTargetBlockExact(64);
                    var list=marks(p); int n=handles.get(p.getUniqueId());
                    if (target!=null && n<list.size()) {
                        list.set(n,BlockVector3.at(target.getX(),target.getY(),target.getZ()));
                        handles.remove(p.getUniqueId()); clearPreview(p); msg(p,"Point moved.");
                    }
                } else if (p.isSneaking()) menu(p,"path",0);
                else if (e.getClickedBlock()!=null) mark(p,e.getClickedBlock());
            } catch (IllegalArgumentException ex) { msg(p,"§c"+ex.getMessage()); }
            return;
        }
        var tool = tools.get(p.getUniqueId());
        if (tool == null || !p.hasPermission("synedit.edit") || e.getAction() != Action.RIGHT_CLICK_BLOCK ||
                e.getClickedBlock() == null || e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND ||
                p.getInventory().getItemInMainHand().getType() != Material.BLAZE_ROD) return;
        e.setCancelled(true);
        var b = e.getClickedBlock();
        var pos = BlockVector3.at(b.getX(), b.getY(), b.getZ());
        if (tool.kind.equals("tree")) {
            try {
                File file = schematic(tool.file);
                run(p, (op,c) -> op.stamp(Operations.load(file), pos.add(0,1,0)));
            } catch (Exception ex) { msg(p, "§c" + ex.getMessage()); }
        } else run(p, (op,c) -> op.detail(pos, tool.radius, tool.chance, pattern(tool.pattern,c)));
    }
    private static final String[] MATERIALS = {"stone_bricks", "cobblestone", "gravel", "dirt_path",
            "sandstone", "deepslate_bricks", "mossy_stone_bricks", "mud_bricks"};
    private void icon(Inventory inv, int slot, Material material, String title, String... lore) {
        var item = new ItemStack(material);
        var meta = item.getItemMeta();
        meta.setDisplayName("§b" + title);
        meta.setLore(Arrays.stream(lore).map(s -> "§7" + s).toList());
        item.setItemMeta(meta); inv.setItem(slot, item);
    }
    private void menu(Player p, String page, int index) {
        var h = new Holder(page, index);
        h.inventory = Bukkit.createInventory(h, 54, "SynEdit | " + page);
        var inv = h.inventory;
        switch (page) {
            case "home" -> {
                icon(inv, 10, Material.BRICKS, "Roofs", "Select a footprint with FAWE first.");
                icon(inv, 11, Material.RAIL, "Spline extrude", "Copy a cross-section, then mark a path.");
                icon(inv, 12, Material.OAK_SAPLING, "Tree brush", "Choose a schematic to place.");
                icon(inv, 13, Material.MOSS_BLOCK, "Surface scatter", "Distribute schematics in a selection.");
                icon(inv, 14, Material.GRAVEL, "Path creator", "Choose a surface material.");
                icon(inv, 15, Material.STONE_BRICK_STAIRS, "Bridge", "Mark a route first.");
                icon(inv, 16, Material.COBBLESTONE, "Terrain road", "Choose a surface material.");
                icon(inv, 20, Material.MOSSY_STONE_BRICKS, "Surface detail", "Arm a detail brush.");
                icon(inv, 22, Material.COMPASS, "Mark point", "Look at a block before clicking.");
                icon(inv, 23, Material.BARRIER, "Clear points", "Clear the current route.");
                icon(inv, 24, Material.BOOK, "Command guide", "Show commands in chat.");
                icon(inv, 25, Material.PAINTING, "Patterns", "Show FAWE pattern examples.");
                icon(inv, 26, Material.SHEARS, "Extrude now", "Use the copied XY cross-section.");
                icon(inv, 29, Material.GRASS_BLOCK, "Biome studio", "Create and paint biome profiles.");
                icon(inv, 30, Material.SPYGLASS, "Review path", "Adjust, build or cancel your preview.");
                icon(inv, 31, Material.STICK, "Path wand", "Right-click ground to mark the route.");
                icon(inv, 32, Material.COMPARATOR, "Path settings", "Curve, terrain and decoration controls.");
                icon(inv, 34, Material.CRAFTING_TABLE, "Path workshop", "Advanced path features and presets.");
            }
            case "workshop-action" -> {
                var a=action(p); var styles=List.copyOf(NaturalPaths.STYLES.keySet());
                icon(inv,10,Material.GRAVEL,"Style: "+styles.get(a.style()),"Click to cycle.");
                icon(inv,12,Material.STICK,"Width: "+a.width(),"Click to cycle.");
                icon(inv,14,Material.LIME_CONCRETE,a.junction()?"Build junction":"Repair path",
                        a.junction()?"First mark is the center, then arm endpoints.":"Mark the existing path first.","Builds immediately.");
                icon(inv,45,Material.BOOK,"Workshop","Return to feature controls.");
            }
            case "workshop-pattern" -> {
                String[] choices={"none","stone_bricks","#secheck[stone][andesite][4]",
                        "#sefloorbrick[gray_concrete][bricks][3]","#seherringbone[oak_planks][spruce_planks][1]"};
                for (int i=0;i<choices.length;i++) icon(inv,10+i*2,Material.PAINTING,choices[i],"Click to select.");
                icon(inv,45,Material.BOOK,"Custom pattern","Use /se workshop set pattern <FAWE pattern> for other patterns.");
            }
            case "modules" -> {
                var files=Arrays.stream(files()).filter(n->n.endsWith(".schem")).toList();
                for (int i=0;i<Math.min(45,files.size());i++)
                    icon(inv,i,Material.STRUCTURE_BLOCK,files.get(i),"Select this module.");
                icon(inv,45,Material.BOOK,"Module guide","Place .schem files in plugins/SynEdit/schematics.");
            }
            case "workshop" -> {
                var f=WorkshopOptions.Feature.values(); var o=workshop(p);
                for (int i=0;i<f.length;i++) {
                    if (!f[i].available()) continue;
                    int slot=10+(i/7)*9+i%7;
                    icon(inv,slot,Material.valueOf(f[i].icon),f[i].label,o.has(f[i])?"Enabled":"Disabled",
                            "Right-click to toggle.", "/se workshop toggle "+f[i].name().toLowerCase(Locale.ROOT));
                }
                if (WorkshopOptions.Feature.BRIDGES.available()) icon(inv,37,Material.OAK_LOG,"Bridge style: "+o.bridgeStyle(),"Click to cycle.");
                if (WorkshopOptions.Feature.PRESETS.available()) icon(inv,38,Material.ENDER_EYE,"Preset: "+o.preset(),"Click to cycle.");
                if (WorkshopOptions.Feature.WIDTH.available()) icon(inv,39,Material.STICK,"End width: "+o.endWidth(),"Click to cycle 3, 5, 7, 9.");
                if (WorkshopOptions.Feature.MODULES.available()) icon(inv,40,Material.STRUCTURE_BLOCK,"Module: "+(o.module().isEmpty()?"none":o.module()),"Set with /se workshop set module <name>.");
                if (WorkshopOptions.Feature.PATTERNS.available()) icon(inv,41,Material.PAINTING,"Pattern: "+o.pattern(),"Set with /se workshop set pattern <block>.");
                icon(inv,45,Material.BOOK,"Workshop guide","Use /se workshop for feature controls.");
            }
            case "gallery" -> {
                for (int i = 0; i < Motifs.NAMES.size(); i++) {
                    Material icon = i < 10 ? Material.BRICKS : i < 20 ? Material.MOSS_BLOCK : Material.PRISMARINE;
                    icon(inv, i, icon, "#" + Motifs.NAMES.get(i), "Click for command syntax.");
                }
                icon(inv, 45, Material.BOOK, "Original patterns", "Show the original eight patterns.");
            }
            case "roof" -> {
                icon(inv, 10, Material.OAK_STAIRS, "Gable", "Selected footprint, pitch 1.");
                icon(inv, 12, Material.BRICK_STAIRS, "Hip", "Selected footprint, pitch 1.");
                icon(inv, 14, Material.SMOOTH_STONE, "Flat", "Selected footprint.");
                icon(inv, 22, Material.BOOK, "Custom options", "/se roof <style> <pitch> <pattern>");
            }
            case "path" -> {
                var styles=List.copyOf(NaturalPaths.STYLES.keySet());
                for (int i=0;i<styles.size();i++) {
                    var mat=Material.matchMaterial(NaturalPaths.STYLES.get(styles.get(i)).base());
                    icon(inv,i,mat==null?Material.STONE:mat,styles.get(i),"Preview this design.");
                }
                icon(inv,45,Material.COMPARATOR,"Path settings","Curve and terrain controls.");
            }
            case "settings" -> {
                var o=options(p);
                icon(inv,10,Material.LEAD,"Curve",o.curve().name(),"Click to cycle.");
                icon(inv,12,Material.COMPASS,"Terrain routing",o.route()?"On":"Off");
                icon(inv,14,Material.OAK_LOG,"Automatic bridges",o.bridges()?"On":"Off");
                icon(inv,16,Material.OAK_SAPLING,"Obstacle clearance",o.trees()?"On":"Off");
                icon(inv,20,Material.STONE_BRICKS,"Edges and borders",o.edges()?"On":"Off");
                icon(inv,22,Material.LANTERN,"Lights",o.lights()?"On":"Off");
                icon(inv,24,Material.PEONY,"Decoration density","Level "+o.decoration(),"Click to cycle 0–3.");
                icon(inv,26,Material.STONE_BRICK_STAIRS,"Slope stairs and slabs",o.steps()?"On":"Off");
                icon(inv,28,Material.STONE_BRICK_SLAB,"Staggered slab insets",o.stagger()?"On":"Off","Inset portions of land stairs.");
            }
            case "review" -> {
                var preview=previews.get(p.getUniqueId());
                if (preview==null) { icon(inv,22,Material.BARRIER,"No preview"); break; }
                icon(inv,10,Material.LIME_CONCRETE,"Build path","Apply the previewed blocks.");
                icon(inv,12,Material.SPYGLASS,"View preview","Close this menu.");
                icon(inv,14,Material.RED_CONCRETE,"Cancel preview","Restore the real blocks.");
                icon(inv,20,Material.MAP,"Width - 1","Current: "+preview.width);
                icon(inv,21,Material.PAPER,"Width + 1","Current: "+preview.width);
                icon(inv,23,Material.SUNFLOWER,"Shuffle","Change the seed and preview again.");
                icon(inv,24,Material.OAK_LEAVES,"Decoration","Current: "+(preview.decorated?"on":"off"));
                icon(inv,31,Material.GRAVEL,"Change style","Current: "+preview.style);
                icon(inv,32,Material.COMPARATOR,"Path settings","Adjust curve and terrain options.");
            }
            case "road", "bridge", "detail" -> {
                for (int i = 0; i < MATERIALS.length; i++) {
                    var mat = Material.matchMaterial(MATERIALS[i]);
                    icon(inv, 10 + i, mat == null ? Material.STONE : mat, MATERIALS[i],
                            page.equals("detail") ? "Arm radius 4, chance 0.25." : "Generate with width 5.");
                }
                icon(inv, 28, Material.BOOK, "Custom options", "See /se help.");
            }
            case "trees", "scatter" -> {
                var files = files();
                int start = index * 45;
                for (int i = start; i < Math.min(files.length, start + 45); i++)
                    icon(inv, i - start, Material.OAK_SAPLING, files[i],
                            page.equals("trees") ? "Arm placement brush." : "Scatter in selection, spacing 8.");
                if (files.length == 0) icon(inv, 22, Material.BOOK, "No schematics",
                        "Add .schem files to plugins/SynEdit/schematics.");
                if (index > 0) icon(inv, 45, Material.ARROW, "Previous");
                if (start + 45 < files.length) icon(inv, 53, Material.ARROW, "Next");
            }
        }
        if (!page.equals("home")) icon(inv, 49, Material.OAK_DOOR, "Back");
        p.openInventory(inv);
    }
    @EventHandler public void click(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int slot = e.getRawSlot();
        if (slot < 0 || slot >= 54 || e.getCurrentItem() == null) return;
        String page = h.page; int index = h.index; boolean right=e.isRightClick();
        Bukkit.getScheduler().runTask(this, () -> {
            if (!p.isOnline()) return;
            if (slot == 49 && !page.equals("home")) { menu(p, "home", 0); return; }
            if (page.equals("home")) {
                String dest = switch (slot) {
                    case 10 -> "roof"; case 12 -> "trees"; case 13 -> "scatter";
                    case 14 -> "path"; case 15 -> "bridge"; case 16 -> "road"; case 20 -> "detail";
                    default -> null;
                };
                if (dest != null) { menu(p, dest, 0); return; }
                String cmd = switch (slot) {
                    case 11, 26 -> "extrude"; case 22 -> "point"; case 23 -> "clear";
                    case 24 -> "help"; case 25 -> "patterns"; case 29 -> "biome";
                    case 30 -> "review"; case 31 -> "wand"; case 32 -> "settings"; case 34 -> "workshop"; default -> null;
                };
                if (cmd != null) { p.closeInventory(); Bukkit.dispatchCommand(p, "synedit " + cmd); }
                return;
            }
            if (page.equals("trees") || page.equals("scatter")) {
                if (slot == 45 && index > 0) { menu(p, page, index - 1); return; }
                if (slot == 53 && (index + 1) * 45 < files().length) { menu(p, page, index + 1); return; }
                var files = files(); int n = index * 45 + slot;
                if (slot < 45 && n < files.length) {
                    p.closeInventory();
                    Bukkit.dispatchCommand(p, "synedit " + (page.equals("trees") ? "tree " + files[n] : "scatter " + files[n] + " 8"));
                }
                return;
            }
            if (page.equals("gallery")) {
                if (slot == 45) { p.closeInventory(); patternGuide(p); return; }
                if (slot < Motifs.NAMES.size()) {
                    String name = Motifs.NAMES.get(slot);
                    p.closeInventory();
                    String extra = List.of("seconcentric", "sespiral", "seradial").contains(name)
                            ? "[0][0]" : name.equals("semosaic") ? "[0][diorite]" : "[0]";
                    msg(p, "//set #" + name + "[stone][andesite][8]" + extra);
                    msg(p, "§7Change the blocks, size and coordinates or seed to suit your build.");
                }
                return;
            }
            if (page.equals("roof")) {
                String style = switch (slot) { case 10 -> "gable"; case 12 -> "hip"; case 14 -> "flat"; default -> null; };
                if (style != null) { p.closeInventory(); Bukkit.dispatchCommand(p, "synedit roof " + style + " 1 stone_bricks"); }
                else if (slot == 22) { p.closeInventory(); guide(p); }
                return;
            }
            if (page.equals("path")) {
                var styles=List.copyOf(NaturalPaths.STYLES.keySet());
                if (slot<styles.size()) {
                    p.closeInventory();
                    var old=previews.get(p.getUniqueId());
                    String args=old==null?" 5":" "+old.width+" "+old.seed+" "+(old.decorated?"decorated":"plain");
                    Bukkit.dispatchCommand(p,"synedit preview "+styles.get(slot)+args);
                } else if (slot==45) menu(p,"settings",0);
                return;
            }
            if (page.equals("workshop-action")) {
                if (!p.hasPermission("synedit.edit")) return;
                var a=action(p); int style=a.style(), width=a.width();
                if (slot==10) style=(style+1)%NaturalPaths.STYLES.size();
                else if (slot==12) width=width>=15?3:width+2;
                else if (slot==14) {
                    p.closeInventory(); String name=List.copyOf(NaturalPaths.STYLES.keySet()).get(style);
                    Bukkit.dispatchCommand(p,"synedit "+(a.junction()?"junction ":"repair ")+name+" "+width); return;
                } else if (slot==45) { menu(p,"workshop",0); return; }
                else return;
                workshopActions.put(p.getUniqueId(),new WorkshopAction(style,width,a.junction()));
                menu(p,"workshop-action",0); return;
            }
            if (page.equals("workshop-pattern")) {
                if (!p.hasPermission("synedit.edit")) return;
                if (slot==45) { p.closeInventory(); msg(p,"Use /se workshop set pattern <FAWE pattern>."); return; }
                String[] choices={"none","stone_bricks","#secheck[stone][andesite][4]",
                        "#sefloorbrick[gray_concrete][bricks][3]","#seherringbone[oak_planks][spruce_planks][1]"};
                int n=(slot-10)/2;
                if (slot>=10 && slot<=18 && (slot-10)%2==0 && n<choices.length) {
                    var o=workshop(p).setting("pattern",choices[n]);
                    if (!o.has(WorkshopOptions.Feature.PATTERNS)) o=o.toggle(WorkshopOptions.Feature.PATTERNS);
                    workshops.put(p.getUniqueId(),o); refreshWorkshop(p); menu(p,"workshop",0);
                }
                return;
            }
            if (page.equals("modules")) {
                if (!p.hasPermission("synedit.edit")) return;
                var files=Arrays.stream(files()).filter(n->n.endsWith(".schem")).toList();
                if (slot==45) { p.closeInventory(); msg(p,"Export a .schem with its origin at the ground anchor."); return; }
                if (slot<files.size() && slot<45) {
                    var o=workshop(p).setting("module",files.get(slot).replaceFirst("\\.schem$",""));
                    if (!o.has(WorkshopOptions.Feature.MODULES)) o=o.toggle(WorkshopOptions.Feature.MODULES);
                    workshops.put(p.getUniqueId(),o); refreshWorkshop(p); menu(p,"workshop",0);
                }
                return;
            }
            if (page.equals("workshop")) {
                if (!p.hasPermission("synedit.edit")) { msg(p,"No permission"); return; }
                int row=slot/9-1, col=slot%9-1, index2=row*7+col;
                if (row>=0 && row<=2 && col>=0 && col<7 && index2<WorkshopOptions.Feature.values().length) {
                    var feature=WorkshopOptions.Feature.values()[index2];
                    if (!feature.available()) return;
                    if ((feature==WorkshopOptions.Feature.REPAIR || feature==WorkshopOptions.Feature.JUNCTIONS) && !right) {
                        var a=action(p);
                        workshopActions.put(p.getUniqueId(),new WorkshopAction(a.style(),a.width(),feature==WorkshopOptions.Feature.JUNCTIONS));
                        menu(p,"workshop-action",0); return;
                    }
                    if (feature==WorkshopOptions.Feature.PATTERNS && !right) { menu(p,"workshop-pattern",0); return; }
                    if (feature==WorkshopOptions.Feature.DIAGNOSTICS && !right) {
                        p.closeInventory(); Bukkit.dispatchCommand(p,"synedit diagnose"); return;
                    }
                    workshops.put(p.getUniqueId(),workshop(p).toggle(feature));
                } else if (slot==37) {
                    var values=List.of("auto","wood","stone","nether","end");
                    var o=workshop(p); workshops.put(p.getUniqueId(),o.setting("bridge",values.get((values.indexOf(o.bridgeStyle())+1)%values.size())));
                } else if (slot==38) {
                    var values=List.of("overworld","nether","end","desert");
                    var o=workshop(p); workshops.put(p.getUniqueId(),o.setting("preset",values.get((values.indexOf(o.preset())+1)%values.size())));
                } else if (slot==39) {
                    var o=workshop(p); int next=o.endWidth()>=9?3:o.endWidth()+2;
                    workshops.put(p.getUniqueId(),o.setting("width",Integer.toString(next)));
                } else if (slot==40 && WorkshopOptions.Feature.MODULES.available()) {
                    menu(p,"modules",0); return;
                } else if (slot==45) { p.closeInventory(); msg(p,"Use /se workshop set <bridge|preset|module|width|pattern> <value>."); return; }
                else return;
                refreshWorkshop(p); menu(p,"workshop",0); return;
            }
            if (page.equals("settings")) {
                var o=options(p);
                String key=switch(slot) {
                    case 10 -> "curve"; case 12 -> "route"; case 14 -> "bridges"; case 16 -> "trees";
                    case 20 -> "edges"; case 22 -> "lights"; case 24 -> "decoration"; case 26 -> "steps"; case 28 -> "stagger"; default -> null;
                };
                if (key==null) return;
                String value=switch(slot) {
                    case 10 -> PathMath.Curve.values()[(o.curve().ordinal()+1)%PathMath.Curve.values().length].name().toLowerCase(Locale.ROOT);
                    case 12 -> o.route()?"off":"on"; case 14 -> o.bridges()?"off":"on";
                    case 16 -> o.trees()?"off":"on"; case 20 -> o.edges()?"off":"on";
                    case 22 -> o.lights()?"off":"on"; case 24 -> Integer.toString((o.decoration()+1)%4);
                    case 26 -> o.steps()?"off":"on"; default -> o.stagger()?"off":"on";
                };
                p.closeInventory();
                try { option(p,key,value); if (!previews.containsKey(p.getUniqueId()) && !busy.contains(p.getUniqueId())) menu(p,"settings",0); }
                catch (IllegalArgumentException ex) { msg(p,"§c"+ex.getMessage()); }
                return;
            }
            if (page.equals("review")) {
                var v=previews.get(p.getUniqueId());
                if (v==null) { p.closeInventory(); return; }
                if (slot==10 || slot==14) {
                    p.closeInventory(); Bukkit.dispatchCommand(p,slot==10?"synedit build":"synedit cancel");
                } else if (slot==12) p.closeInventory();
                else if (slot==31) menu(p,"path",0);
                else if (slot==32) menu(p,"settings",0);
                else if (slot==20 || slot==21 || slot==23 || slot==24) {
                    int width=Math.max(2,Math.min(32,v.width+(slot==20?-1:slot==21?1:0)));
                    long seed=slot==23?v.seed+1:v.seed;
                    boolean decorated=slot==24?!v.decorated:v.decorated;
                    p.closeInventory();
                    Bukkit.dispatchCommand(p,"synedit preview "+v.style+" "+width+" "+seed+" "+(decorated?"decorated":"plain"));
                }
                return;
            }
            if (slot >= 10 && slot < 10 + MATERIALS.length) {
                String mat = MATERIALS[slot - 10];
                p.closeInventory();
                Bukkit.dispatchCommand(p, "synedit " + (page.equals("detail") ? "detail 4 0.25 " + mat : page + " 5 " + mat));
            } else if (slot == 28) { p.closeInventory(); guide(p); }
        });
    }
}

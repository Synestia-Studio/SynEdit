package studio.synestia.synedit;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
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
    private record Tool(String kind, int radius, double chance, String pattern, String file) {}
    // A holder is used to identify menus without relying on inventory titles.
    private static final class Holder implements InventoryHolder {
        final String page; final int index; Inventory inventory;
        Holder(String page, int index) { this.page = page; this.index = index; }
        @Override public Inventory getInventory() { return inventory; }
    }
    @Override public void onEnable() {
        saveDefaultConfig();
        schematics = new File(getDataFolder(), "schematics");
        if (!schematics.mkdirs() && !schematics.isDirectory()) throw new IllegalStateException("Cannot create schematics directory");
        we = WorldEdit.getInstance();
        patterns = new BuilderPatterns(we);
        patterns.register();
        biomes = new BiomeStudio(this);
        Bukkit.getPluginManager().registerEvents(biomes, this);
        Bukkit.getPluginManager().registerEvents(this, this);
    }
    @Override public void onDisable() {
        if (patterns != null) patterns.unregister();
        tools.clear(); points.clear();
    }
    void msg(Player p, String s) { p.sendMessage("§8[§bSynEdit§8] §r" + s); }
    private void guide(Player p) {
        msg(p, "§b/se gui §7• Guide | §b/se point §7• Mark targeted block | §b/se clear");
        msg(p, "§b/se roof <gable|hip|flat> <pitch> <pattern> §7• Selection");
        msg(p, "§b/se path <width> <pattern> §7• Mark 2+ points first");
        msg(p, "§b/se road <width> <pattern> §7• Terrain path | §b/se bridge <width> <pattern>");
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
        msg(p, "#sediagonal[A][B][size] • Diagonal bands | #sedots[A][B][size] • Dots");
        msg(p, "#sezigzag[A][B][size] • Zigzag bands");
    }
    private List<BlockVector3> marks(Player p) {
        UUID id = p.getUniqueId(), world = p.getWorld().getUID();
        if (!world.equals(pointWorlds.put(id, world))) points.remove(id);
        return points.computeIfAbsent(id, k -> new ArrayList<>());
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
    private List<BlockVector3> path(Player p) {
        var result = List.copyOf(marks(p));
        if (result.size() < 2) throw new IllegalArgumentException("Mark at least two points with /se point");
        return result;
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player) || !sender.hasPermission("synedit.use")) return List.of();
        List<String> options = args.length == 1
                ? List.of("gui","help","patterns","biome","point","clear","roof","path","road","bridge",
                          "extrude","scatter","tree","detail","off","menu")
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
                case "patterns" -> menu(p, "gallery", 0);
                case "biome" -> biomes.command(p, a);
                case "point" -> {
                    var block = p.getTargetBlockExact(128);
                    if (block == null) throw new IllegalArgumentException("Look at a block within 128 blocks");
                    var list = marks(p);
                    if (list.size() >= 128) throw new IllegalArgumentException("Maximum 128 points");
                    list.add(BlockVector3.at(block.getX(), block.getY(), block.getZ()));
                    msg(p, "Point " + list.size() + " added.");
                }
                case "clear" -> { marks(p).clear(); msg(p, "Points cleared."); }
                case "off" -> { tools.remove(p.getUniqueId()); msg(p, "Tool disabled."); }
                case "roof" -> {
                    if (a.length != 4) throw new IllegalArgumentException("/se roof <gable|hip|flat> <pitch 0–3> <pattern>");
                    var r = selection(p); String style = a[1]; double pitch = decimal(a[2], 0, 3); String mat = a[3];
                    run(p, (op,c) -> op.roof(r, style, pitch, pattern(mat,c)));
                }
                case "path", "road", "bridge" -> {
                    if (a.length != 3) throw new IllegalArgumentException("/se " + a[0] + " <width> <pattern>");
                    var pts = path(p); int width = number(a[1], 1, 32); String mat = a[2];
                    String mode = a[0].toLowerCase(Locale.ROOT);
                    run(p, (op,c) -> op.road(pts, width, pattern(mat,c), mode));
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
        var p = e.getPlayer(); var tool = tools.get(p.getUniqueId());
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
            case "path", "road", "bridge", "detail" -> {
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
        String page = h.page; int index = h.index;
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
                    case 24 -> "help"; case 25 -> "patterns"; case 29 -> "biome"; default -> null;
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
            if (slot >= 10 && slot < 10 + MATERIALS.length) {
                String mat = MATERIALS[slot - 10];
                p.closeInventory();
                Bukkit.dispatchCommand(p, "synedit " + (page.equals("detail") ? "detail 4 0.25 " + mat : page + " 5 " + mat));
            } else if (slot == 28) { p.closeInventory(); guide(p); }
        });
    }
}

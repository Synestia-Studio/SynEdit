package studio.synestia.synedit;

import com.sk89q.worldedit.world.biome.BiomeTypes;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.biome.BiomeType;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.GsonBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

final class BiomeStudio implements Listener {
    private static final List<String> COLORS = List.of("grass", "foliage", "water", "sky", "fog", "waterfog");
    private static final String[] DEFAULTS = {"#79C653", "#59A640", "#3F76E4", "#78A7FF", "#C0D8FF", "#050533"};
    private static final String[] SWATCHES = {"#79C653", "#59A640", "#3F76E4", "#78A7FF", "#C0D8FF",
            "#050533", "#D98E4A", "#B65236", "#76DDE8", "#D7A7FF", "#E5E5E5", "#384C65"};
    private final SynEdit plugin;
    private final File profiles, templates, exports;
    private YamlConfiguration data;

    BiomeStudio(SynEdit plugin) {
        this.plugin = plugin;
        profiles = new File(plugin.getDataFolder(), "biomes.yml");
        templates = new File(plugin.getDataFolder(), "biome-templates");
        exports = new File(plugin.getDataFolder(), "exports");
        templates.mkdirs(); exports.mkdirs();
        data = YamlConfiguration.loadConfiguration(profiles);
    }
    private void save() throws IOException { data.save(profiles); }
    private String id(String value) {
        if (!value.matches("[a-z0-9_]{1,48}")) throw new IllegalArgumentException("Use lowercase letters, digits and underscores");
        return value;
    }
    private String hex(String value) {
        if (!value.matches("#?[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Use a six-digit hex color");
        return "#" + value.replace("#", "").toUpperCase(Locale.ROOT);
    }
    private Set<String> ids() {
        var section = data.getConfigurationSection("profiles");
        return section == null ? Set.of() : new TreeSet<>(section.getKeys(false));
    }
    private String existing(String name) {
        String key = id(name);
        if (!ids().contains(key)) throw new IllegalArgumentException("Unknown profile: " + key);
        return key;
    }
    private String path(String id, String field) { return "profiles." + id + "." + field; }
    private void create(String name, String template) throws IOException {
        name = id(name);
        if (ids().contains(name)) throw new IllegalArgumentException("Profile already exists");
        if (ids().size() >= 36) throw new IllegalArgumentException("Maximum 36 profiles");
        if (!template.equals("empty")) {
            id(template);
            if (!new File(templates, template + ".json").isFile()) throw new IllegalArgumentException("Template not found");
        }
        for (int i=0; i<COLORS.size(); i++) data.set(path(name, COLORS.get(i)), DEFAULTS[i]);
        data.set(path(name, "temperature"), 0.8);
        data.set(path(name, "downfall"), 0.4);
        data.set(path(name, "template"), template);
        save();
    }
    private double number(String value, double min, double max) {
        double n = Double.parseDouble(value);
        if (!Double.isFinite(n) || n < min || n > max) throw new IllegalArgumentException("Value must be " + min + "–" + max);
        return n;
    }
    void command(Player p, String[] a) throws Exception {
        if (!p.hasPermission("synedit.edit")) throw new IllegalArgumentException("No permission");
        if (a.length == 1) { open(p, "", 0); return; }
        switch (a[1].toLowerCase(Locale.ROOT)) {
            case "help" -> {
                plugin.msg(p, "/se biome new <id> [template] | color <id> <field> <hex>");
                plugin.msg(p, "/se biome climate <id> <temperature> <downfall> | export");
                plugin.msg(p, "/se biome paint <namespace:key> | mix <keyA> <keyB> <scale> [seed]");
                plugin.msg(p, "Fields: " + String.join(", ", COLORS) + ". Export and install the datapack before painting custom biomes.");
            }
            case "new" -> {
                if (a.length < 3 || a.length > 4) throw new IllegalArgumentException("/se biome new <id> [template]");
                create(a[2], a.length == 4 ? a[3] : "empty");
                plugin.msg(p, "Created profile " + a[2]); open(p, a[2], 0);
            }
            case "color" -> {
                if (a.length != 5 || !COLORS.contains(a[3])) throw new IllegalArgumentException("/se biome color <id> <field> <hex>");
                String key = existing(a[2]); data.set(path(key, a[3]), hex(a[4])); save();
                plugin.msg(p, "Updated " + a[3] + " for " + key);
            }
            case "climate" -> {
                if (a.length != 5) throw new IllegalArgumentException("/se biome climate <id> <temperature> <downfall>");
                String key = existing(a[2]);
                double t = number(a[3], -2, 2), d = number(a[4], 0, 1);
                data.set(path(key,"temperature"),t); data.set(path(key,"downfall"),d); save();
                plugin.msg(p, "Climate updated.");
            }
            case "export" -> { export(); plugin.msg(p, "Exported plugins/SynEdit/exports/synedit-biomes.zip. Install in your world datapacks folder and restart."); }
            case "paint", "mix" -> {
                boolean mix = a[1].equalsIgnoreCase("mix");
                if ((!mix && a.length != 3) || (mix && (a.length < 5 || a.length > 6)))
                    throw new IllegalArgumentException("/se biome paint <key> or /se biome mix <keyA> <keyB> <scale> [seed]");
                BiomeType first = resolve(a[2]), second = mix ? resolve(a[3]) : first;
                int scale = mix ? Integer.parseInt(a[4]) : 16;
                if (scale < 4 || scale > 4096) throw new IllegalArgumentException("Scale must be 4–4096");
                int seed = a.length == 6 ? Integer.parseInt(a[5]) : 0;
                var region = plugin.selection(p);
                plugin.run(p, (op, ctx) -> {
                    op.columns(region);
                    var lo = region.getMinimumPoint(); var hi = region.getMaximumPoint();
                    int y0 = Math.max(op.minY, Math.floorDiv(lo.y(),4)*4);
                    int y1 = Math.min(op.maxY-1, hi.y());
                    for (int x=Math.floorDiv(lo.x(),4)*4; x<=hi.x(); x+=4)
                        for (int z=Math.floorDiv(lo.z(),4)*4; z<=hi.z(); z+=4)
                            for (int y=y0; y<=y1; y+=4) {
                                var sample = BlockVector3.at(Math.max(x,lo.x()), Math.max(y,lo.y()), Math.max(z,lo.z()));
                                if (!region.contains(sample)) continue;
                                if (++op.writes > op.maxBlocks) throw new IllegalArgumentException("Biome cell limit reached; undo partial edit");
                                var biome = mix && Motifs.noise((double)x/scale, 0, (double)z/scale, seed) > 0.5 ? second : first;
                                op.edit.setBiome(BlockVector3.at(x,y,z), biome);
                            }
                });
            }
            default -> throw new IllegalArgumentException("Use /se biome help");
        }
    }
    List<String> suggestions(String[] a) {
        if (a.length == 2) return List.of("help","new","color","climate","export","paint","mix");
        if (a.length == 3 && List.of("color","climate").contains(a[1])) return new ArrayList<>(ids());
        if (a.length == 3 && List.of("paint","mix").contains(a[1])) return available();
        if (a.length == 4 && a[1].equals("color")) return COLORS;
        if (a.length == 4 && a[1].equals("mix")) return available();
        return List.of();
    }
    @SuppressWarnings("deprecation")
    private BiomeType resolve(String input) {
        String name = input.contains(":") ? input : "synedit:" + id(input);
        NamespacedKey key = NamespacedKey.fromString(name);
        var biome = key == null ? null : Registry.BIOME.get(key);
        if (biome == null) throw new IllegalArgumentException("Biome is not registered: " + name + ". Export, install and restart first.");
        var result = BiomeTypes.get(name);
        if (result == null) throw new IllegalArgumentException("FAWE cannot resolve biome " + name);
        return result;
    }
    private JsonObject definition(String name) throws IOException {
        String template = data.getString(path(name, "template"), "empty");
        JsonObject root;
        if (template.equals("empty")) {
            root = new JsonObject();
            root.addProperty("has_precipitation", true);
            root.add("carvers", new JsonArray());
            JsonArray features = new JsonArray();
            for (int i=0; i<11; i++) features.add(new JsonArray());
            root.add("features", features);
            root.add("spawners", new JsonObject());
            root.add("spawn_costs", new JsonObject());
        } else {
            id(template);
            File file = new File(templates, template + ".json");
            if (Files.size(file.toPath()) > 1_000_000) throw new IOException("Template exceeds 1 MB");
            try (var reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
                root = JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
        root.addProperty("temperature", data.getDouble(path(name, "temperature"), 0.8));
        root.addProperty("downfall", data.getDouble(path(name, "downfall"), 0.4));
        JsonObject effects = root.has("effects") && root.get("effects").isJsonObject()
                ? root.getAsJsonObject("effects") : new JsonObject();
        effects.addProperty("grass_color", Integer.parseInt(color(name,"grass").substring(1),16));
        effects.addProperty("foliage_color", Integer.parseInt(color(name,"foliage").substring(1),16));
        effects.addProperty("water_color", Integer.parseInt(color(name,"water").substring(1),16));
        root.add("effects", effects);
        JsonObject attributes = root.has("attributes") && root.get("attributes").isJsonObject()
                ? root.getAsJsonObject("attributes") : new JsonObject();
        attributes.addProperty("minecraft:visual/sky_color", color(name,"sky"));
        attributes.addProperty("minecraft:visual/fog_color", color(name,"fog"));
        attributes.addProperty("minecraft:visual/water_fog_color", color(name,"waterfog"));
        root.add("attributes", attributes);
        return root;
    }
    private String color(String name, String field) {
        return hex(data.getString(path(name,field), DEFAULTS[COLORS.indexOf(field)]));
    }
    private void export() throws IOException {
        if (ids().isEmpty()) throw new IllegalArgumentException("Create a profile first");
        // Finish the archive before replacing the previous export.
        var temp = Files.createTempFile(exports.toPath(), "synedit-", ".tmp");
        try {
            var gson = new GsonBuilder().setPrettyPrinting().create();
            try (var zip = new ZipOutputStream(Files.newOutputStream(temp))) {
                zip.putNextEntry(new ZipEntry("pack.mcmeta"));
                zip.write(("{\"pack\":{\"description\":\"SynEdit biome profiles for 26.1.2\"," +
                        "\"min_format\":[101,1],\"max_format\":[101,1]}}").getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
                for (String name : ids()) {
                    String json = gson.toJson(definition(name));
                    zip.putNextEntry(new ZipEntry("data/synedit/worldgen/biome/" + id(name) + ".json"));
                    zip.write(json.getBytes(StandardCharsets.UTF_8));
                    zip.closeEntry();
                }
            }
            Files.move(temp, new File(exports,"synedit-biomes.zip").toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temp); }
    }

    private static final class Holder implements InventoryHolder {
        final String profile;
        Inventory inventory;
        Holder(String profile) { this.profile = profile; }
        @Override public Inventory getInventory() { return inventory; }
    }
    private void icon(Inventory inv, int slot, Material mat, String label, String... lore) {
        var item = new ItemStack(mat);
        var meta = item.getItemMeta();
        meta.setDisplayName("§b" + label);
        meta.setLore(Arrays.stream(lore).map(s -> "§7" + s).toList());
        item.setItemMeta(meta); inv.setItem(slot,item);
    }
    private void open(Player p, String profile, int unused) {
        var h = new Holder(profile);
        h.inventory = Bukkit.createInventory(h,54,profile.isEmpty() ? "SynEdit | Biomes" : "Biome | " + profile);
        var inv = h.inventory;
        if (profile.isEmpty()) {
            int i = 0;
            for (String name : ids()) icon(inv,i++,Material.GRASS_BLOCK,name,"Edit profile");
            icon(inv,45,Material.OAK_SAPLING,"Forest preset","Create a forest color profile");
            icon(inv,46,Material.ORANGE_TULIP,"Autumn preset","Create an autumn color profile");
            icon(inv,47,Material.SNOWBALL,"Frost preset","Create a frost color profile");
            icon(inv,48,Material.MAP,"Mix biomes","Select two registered biomes");
            icon(inv,49,Material.BOOK,"Commands","Show biome commands");
            icon(inv,53,Material.WRITABLE_BOOK,"Export datapack","Write the profiles to a ZIP");
        } else {
            for (int i=0; i<COLORS.size(); i++) {
                String field = COLORS.get(i);
                icon(inv,10+i,Material.LIME_DYE,field,color(profile,field),"Click to cycle colors");
            }
            icon(inv,22,Material.BUCKET,"Paint selection","Requires an installed biome");
            icon(inv,28,Material.BOOK,"Custom color","/se biome color " + profile + " <field> <hex>");
            icon(inv,31,Material.SUNFLOWER,"Climate","/se biome climate " + profile + " <temp> <downfall>");
            icon(inv,34,Material.WRITABLE_BOOK,"Export datapack","Exports all profiles");
            icon(inv,49,Material.OAK_DOOR,"Back","Biome studio");
        }
        p.openInventory(inv);
    }
    private void climateMenu(Player p, String name) {
        var h = new Holder("!climate:" + name);
        h.inventory = Bukkit.createInventory(h,54,"Climate | " + name);
        icon(h.inventory, 11, Material.ICE, "Temperature -0.1");
        icon(h.inventory, 13, Material.BLAZE_ROD, "Temperature " + data.getDouble(path(name,"temperature")));
        icon(h.inventory, 15, Material.MAGMA_CREAM, "Temperature +0.1");
        icon(h.inventory, 29, Material.WATER_BUCKET, "Downfall -0.1");
        icon(h.inventory, 31, Material.BUCKET, "Downfall " + data.getDouble(path(name,"downfall")));
        icon(h.inventory, 33, Material.WATER_BUCKET, "Downfall +0.1");
        icon(h.inventory, 49, Material.OAK_DOOR, "Back");
        p.openInventory(h.inventory);
    }
    private List<String> available() {
        var keys = new LinkedHashSet<>(List.of("minecraft:plains", "minecraft:forest", "minecraft:desert",
                "minecraft:taiga", "minecraft:swamp", "minecraft:cherry_grove"));
        for (String name : ids()) {
            String key = "synedit:" + name;
            if (Registry.BIOME.get(Objects.requireNonNull(NamespacedKey.fromString(key))) != null) keys.add(key);
        }
        return new ArrayList<>(keys);
    }
    private void mixMenu(Player p, String first) {
        var h = new Holder("!mix:" + first);
        h.inventory = Bukkit.createInventory(h,54,first.isEmpty() ? "Mix | First biome" : "Mix | Second biome");
        var keys = available();
        for (int i=0; i<Math.min(45,keys.size()); i++)
            icon(h.inventory,i,Material.GRASS_BLOCK,keys.get(i),"Select biome");
        icon(h.inventory,49,Material.OAK_DOOR,"Back");
        p.openInventory(h.inventory);
    }
    private void preset(Player p, String base) throws IOException {
        String name = base; int suffix = 2;
        while (ids().contains(name)) name = base + "_" + suffix++;
        create(name, "empty");
        String[] palette = switch (base) {
            case "autumn" -> new String[]{"#C78B39","#C35A2D","#528EC5","#9AB8E0","#D8C6AE","#344461"};
            case "frost" -> new String[]{"#A6D8CF","#82B5C9","#5A86BC","#9CCBFF","#D5E8FF","#274466"};
            default -> DEFAULTS;
        };
        for (int i=0; i<COLORS.size(); i++) data.set(path(name,COLORS.get(i)), palette[i]);
        save(); open(p,name,0);
    }
    @EventHandler public void drag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }
    @EventHandler public void click(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || !p.hasPermission("synedit.edit")) return;
        int slot = e.getRawSlot();
        if (slot < 0 || slot >= 54 || e.getCurrentItem() == null) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            try {
                if (h.profile.startsWith("!climate:")) {
                    String name = existing(h.profile.substring(9));
                    if (slot == 49) { open(p,name,0); return; }
                    double t = data.getDouble(path(name,"temperature"),0.8);
                    double d = data.getDouble(path(name,"downfall"),0.4);
                    if (slot == 11) t -= 0.1;
                    else if (slot == 15) t += 0.1;
                    else if (slot == 29) d -= 0.1;
                    else if (slot == 33) d += 0.1;
                    else return;
                    data.set(path(name,"temperature"), Math.max(-2,Math.min(2,Math.round(t*10)/10.0)));
                    data.set(path(name,"downfall"), Math.max(0,Math.min(1,Math.round(d*10)/10.0)));
                    save(); climateMenu(p,name); return;
                }
                if (h.profile.startsWith("!mix:")) {
                    String first = h.profile.substring(5);
                    if (slot == 49) { open(p,"",0); return; }
                    var keys = available();
                    if (slot >= keys.size()) return;
                    if (first.isEmpty()) mixMenu(p,keys.get(slot));
                    else {
                        p.closeInventory();
                        command(p,new String[]{"biome","mix",first,keys.get(slot),"32"});
                    }
                    return;
                }
                if (h.profile.isEmpty()) {
                    if (slot < 36) {
                        var names = new ArrayList<>(ids());
                        if (slot < names.size()) open(p,names.get(slot),0);
                    } else if (slot == 45) preset(p,"forest");
                    else if (slot == 46) preset(p,"autumn");
                    else if (slot == 47) preset(p,"frost");
                    else if (slot == 48) mixMenu(p,"");
                    else if (slot == 49) { p.closeInventory(); command(p,new String[]{"biome","help"}); }
                    else if (slot == 53) { p.closeInventory(); command(p,new String[]{"biome","export"}); }
                } else {
                    String name = existing(h.profile);
                    if (slot >= 10 && slot < 10 + COLORS.size()) {
                        String field = COLORS.get(slot-10), current = color(name,field);
                        int idx = Arrays.asList(SWATCHES).indexOf(current);
                        data.set(path(name,field), SWATCHES[(idx+1)%SWATCHES.length]);
                        save(); open(p,name,0);
                    } else if (slot == 22) {
                        p.closeInventory(); command(p,new String[]{"biome","paint","synedit:"+name});
                    } else if (slot == 28) {
                        p.closeInventory(); plugin.msg(p,"/se biome color " + name + " <field> <hex>");
                    } else if (slot == 31) {
                        climateMenu(p,name);
                    } else if (slot == 34) {
                        p.closeInventory(); command(p,new String[]{"biome","export"});
                    } else if (slot == 49) open(p,"",0);
                }
            } catch (Exception ex) { plugin.msg(p,"§c" + ex.getMessage()); }
        });
    }
}

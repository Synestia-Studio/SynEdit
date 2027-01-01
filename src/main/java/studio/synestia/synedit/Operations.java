package studio.synestia.synedit;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormats;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.List;
import java.util.Random;

final class Operations {
    final EditSession edit;
    File assets;
    final int minY, maxY, maxBlocks, maxColumns;
    int writes;
    Operations(EditSession edit, int minY, int maxY, int maxBlocks, int maxColumns) {
        this.edit = edit; this.minY = minY; this.maxY = maxY;
        this.maxBlocks = maxBlocks; this.maxColumns = maxColumns;
    }

    void put(int x, int y, int z, Pattern pattern) {
        if (y < minY || y >= maxY) return;
        var pos = BlockVector3.at(x, y, z);
        put(pos, pattern.applyBlock(pos));
    }

    void put(BlockVector3 pos, com.sk89q.worldedit.world.block.BaseBlock block) {
        if (pos.y() < minY || pos.y() >= maxY) return;
        if (++writes > maxBlocks) throw new IllegalArgumentException("Block limit reached. Undo the partial edit or increase max-blocks.");
        edit.setBlock(pos, block);
    }

    void columns(Region r) {
        var a = r.getMinimumPoint(); var b = r.getMaximumPoint();
        if ((long)(b.x() - a.x() + 1) * (b.z() - a.z() + 1) > maxColumns)
            throw new IllegalArgumentException("Selection exceeds the column limit");
    }

    void roof(Region r, String style, double pitch, Pattern material) {
        columns(r);
        var a = r.getMinimumPoint(); var b = r.getMaximumPoint();
        boolean alongX = b.x() - a.x() >= b.z() - a.z();
        if (!List.of("gable", "hip", "flat").contains(style))
            throw new IllegalArgumentException("Roof styles are gable, hip, flat");
        for (int x = a.x(); x <= b.x(); x++) for (int z = a.z(); z <= b.z(); z++) {
            double ex = Math.min(x - a.x() + 0.5, b.x() - x + 0.5);
            double ez = Math.min(z - a.z() + 0.5, b.z() - z + 0.5);
            double run = style.equals("flat") ? 0 : style.equals("hip") ? Math.min(ex, ez) : alongX ? ez : ex;
            int y = a.y() + (int)Math.floor(run * pitch);
            put(x, y, z, material);
        }
    }

    int surface(int x, int z, int top) {
        for (int y = Math.min(top, maxY - 1); y >= minY; y--) {
            if (edit.getBlock(x, y, z).getBlockType().getMaterial().isMovementBlocker()) return y;
        }
        return minY - 1;
    }

    void road(List<BlockVector3> points, int width, Pattern material, String mode) {
        var path = Geometry.path(points, true);
        boolean bridge = mode.equals("bridge");
        boolean graded = mode.equals("road");
        int[] heights = new int[path.size()];
        if (graded) {
            for (int i = 0; i < path.size(); i++) {
                var p = path.get(i);
                heights[i] = surface(p.x(), p.z(), p.y() + 12);
            }
        }
        for (int i = 0; i < path.size(); i++) {
            var p = path.get(i); var right = Geometry.right(path, i);
            int grade = p.y();
            if (graded) {
                int total = 0, count = 0;
                for (int j = Math.max(0, i - 4); j <= Math.min(path.size() - 1, i + 4); j++) {
                    if (heights[j] >= minY) { total += heights[j]; count++; }
                }
                if (count > 0) grade = Math.round((float)total / count);
            }
            for (int side = 0; side < width; side++) {
                double offset = side - (width - 1) / 2.0;
                int x = (int)Math.round(p.x() + right[0] * offset);
                int z = (int)Math.round(p.z() + right[1] * offset);
                int ground = bridge ? p.y() : surface(x, z, p.y() + 12);
                int y = bridge || graded ? grade : ground;
                if (y < minY || y >= maxY) continue;
                if (graded && ground >= minY) {
                    var air = com.sk89q.worldedit.world.block.BlockTypes.AIR.getDefaultState().toBaseBlock();
                    for (int cy = y + 1; cy <= ground; cy++) put(BlockVector3.at(x, cy, z), air);
                    for (int cy = Math.max(minY, ground + 1); cy < y; cy++) put(x, cy, z, material);
                }
                put(x, y, z, material);
                if (bridge) {
                    put(x, y - 1, z, material);
                    if (width >= 3 && (side == 0 || side == width - 1)) {
                        put(x, y + 1, z, material);
                        if (i % 3 == 0) put(x, y + 2, z, material);
                    }
                }
            }
            if (bridge && i % 8 == 0) {
                for (int y = p.y() - 2; y >= Math.max(minY, p.y() - 24); y--) {
                    if (edit.getBlock(p.x(), y, p.z()).getBlockType().getMaterial().isMovementBlocker()) break;
                    put(p.x(), y, p.z(), material);
                }
            }
        }
    }

    void extrude(List<BlockVector3> points, Clipboard clip) {
        var path = Geometry.path(points, true);
        var a = clip.getRegion().getMinimumPoint(); var b = clip.getRegion().getMaximumPoint();
        var origin = clip.getOrigin();
        // Sweep the clipboard's first XY slice along the path.
        for (int i = 0; i < path.size(); i++) {
            var p = path.get(i); var right = Geometry.right(path, i);
            for (int x = a.x(); x <= b.x(); x++) for (int y = a.y(); y <= b.y(); y++) {
                var block = clip.getFullBlock(BlockVector3.at(x, y, a.z()));
                if (block.toImmutableState().isAir()) continue;
                var dest = BlockVector3.at((int)Math.round(p.x() + right[0] * (x - origin.x())),
                        p.y() + y - origin.y(), (int)Math.round(p.z() + right[1] * (x - origin.x())));
                put(dest, block);
            }
        }
    }

    void detail(BlockVector3 center, int radius, double chance, Pattern material) {
        var random = new Random();
        int[][] dirs = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
        for (int x = -radius; x <= radius; x++) for (int y = -radius; y <= radius; y++)
            for (int z = -radius; z <= radius; z++) {
                if (x*x+y*y+z*z > radius*radius || random.nextDouble() >= chance) continue;
                var p = center.add(x, y, z);
                if (p.y() < minY || p.y() >= maxY || edit.getBlock(p).isAir()) continue;
                for (var d : dirs) if (edit.getBlock(p.add(d[0],d[1],d[2])).isAir()) {
                    put(p.x(), p.y(), p.z(), material); break;
                }
            }
    }

    static Clipboard load(File file) throws IOException {
        var format = ClipboardFormats.findByFile(file);
        if (format == null) throw new IOException("Unknown schematic format");
        try (var in = new FileInputStream(file); var reader = format.getReader(in)) {
            return reader.read();
        }
    }

    void stamp(Clipboard clip, BlockVector3 target) {
        var origin = clip.getOrigin();
        for (var p : clip.getRegion()) {
            var block = clip.getFullBlock(p);
            if (!block.toImmutableState().isAir()) put(target.add(p.subtract(origin)), block);
        }
    }

    void scatter(Region r, int spacing, Clipboard clip, long seed) {
        columns(r);
        var a = r.getMinimumPoint(); var b = r.getMaximumPoint();
        var random = new Random(seed);
        for (int x = a.x(); x <= b.x(); x += spacing) for (int z = a.z(); z <= b.z(); z += spacing) {
            int px = x + random.nextInt(spacing), pz = z + random.nextInt(spacing);
            if (px > b.x() || pz > b.z()) continue;
            int y = surface(px, pz, b.y());
            if (y >= a.y()) stamp(clip, BlockVector3.at(px, y + 1, pz));
        }
    }
}

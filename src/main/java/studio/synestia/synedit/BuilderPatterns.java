package studio.synestia.synedit;

import com.fastasyncworldedit.core.extension.factory.parser.RichParser;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.block.BaseBlock;
import java.util.ArrayList;
import java.util.List;

final class BuilderPatterns {
    private final WorldEdit worldEdit;
    private final List<RichParser<Pattern>> parsers = new ArrayList<>();
    BuilderPatterns(WorldEdit worldEdit) { this.worldEdit = worldEdit; }

    void register() {
        for (String kind : List.of("secheck", "secheck3d", "sestripe", "segrid", "sebrick", "sediagonal", "sedots", "sezigzag")) {
            var parser = new RichParser<Pattern>(worldEdit, "#" + kind) {
                @Override protected Pattern parseFromInput(String[] args, ParserContext context) throws InputParseException {
                    if (args.length < 2 || args.length > 3)
                        throw new InputParseException("Use #" + kind + "[block A][block B][size]");
                    int size = 1;
                    if (args.length == 3) {
                        try { size = Integer.parseInt(args[2]); }
                        catch (NumberFormatException e) { throw new InputParseException("Size must be an integer"); }
                    }
                    if (size < 1 || size > 256) throw new InputParseException("Size must be 1–256");
                    Pattern a = worldEdit.getPatternFactory().parseFromInput(args[0], context);
                    Pattern b = worldEdit.getPatternFactory().parseFromInput(args[1], context);
                    final int s = size;
                    return new Pattern() {
                        @Override public BaseBlock applyBlock(BlockVector3 p) {
                            boolean first = PatternMath.first(kind, p.x(), p.y(), p.z(), s);
                            return (first ? a : b).applyBlock(p);
                        }
                    };
                }
            };
            worldEdit.getPatternFactory().register(parser);
            parsers.add(parser);
        }
    }

    void unregister() {
        worldEdit.getPatternFactory().getParsers().removeAll(parsers);
        parsers.clear();
    }
}

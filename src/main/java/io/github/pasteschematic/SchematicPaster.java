package io.github.pasteschematic;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.function.operation.Operation;
import com.sk89q.worldedit.function.operation.Operations;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.session.ClipboardHolder;
import org.bukkit.Location;

/** Pastes a clipboard. Must run on the main thread. */
public final class SchematicPaster {

    public void paste(org.bukkit.entity.Player bukkitPlayer, Location feet, Clipboard clipboard,
                      boolean cornerAnchor, boolean pasteAir, boolean entities) throws WorldEditException {
        BlockVector3 target = BlockVector3.at(feet.getBlockX(), feet.getBlockY(), feet.getBlockZ());
        BlockVector3 min = clipboard.getRegion().getMinimumPoint();
        if (cornerAnchor) {
            target = target.add(clipboard.getOrigin().subtract(min));
        }
        int bottom = target.y() + min.y() - clipboard.getOrigin().y();
        int top = bottom + clipboard.getDimensions().y() - 1;
        if (bottom < feet.getWorld().getMinHeight() || top >= feet.getWorld().getMaxHeight()) {
            throw new IllegalStateException("The build does not fit inside the world height here");
        }

        Player actor = BukkitAdapter.adapt(bukkitPlayer);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(actor);
        try (EditSession edit = WorldEdit.getInstance().newEditSessionBuilder()
                .world(BukkitAdapter.adapt(feet.getWorld()))
                .actor(actor)
                .build()) {
            try {
                Operation operation = new ClipboardHolder(clipboard)
                        .createPaste(edit)
                        .to(target)
                        .ignoreAirBlocks(!pasteAir)
                        .copyEntities(entities)
                        .build();
                Operations.complete(operation);
            } finally {
                // Recorded even after a partial failure, so //undo still works.
                session.remember(edit);
            }
        }
    }
}

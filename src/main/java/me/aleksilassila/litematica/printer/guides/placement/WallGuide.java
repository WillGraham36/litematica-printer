package me.aleksilassila.litematica.printer.guides.placement;

import me.aleksilassila.litematica.printer.SchematicBlockState;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;

public class WallGuide extends GeneralPlacementGuide {
    public WallGuide(SchematicBlockState state) {
        super(state);
    }

    @Override
    public boolean canExecute(LocalPlayer player) {
        // A wall already here will update its post and sides as neighbors arrive.
        return currentState.canBeReplaced() && super.canExecute(player);
    }

    @Override
    protected boolean matchesPlacement(BlockPlaceContext ctx, BlockState result) {
        return ctx.getItemInHand().getItem() instanceof BlockItem item
                && item.getBlock() == targetState.getBlock()
                && super.matchesPlacement(ctx, result)
                && result.getValue(WallBlock.WATERLOGGED).equals(targetState.getValue(WallBlock.WATERLOGGED));
    }

    @Override
    public boolean skipOtherGuides() {
        // A generic guess must never retry a rejected wall from another face.
        return true;
    }
}

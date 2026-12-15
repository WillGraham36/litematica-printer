package me.aleksilassila.litematica.printer.implementation.actions;

import fi.dy.masa.litematica.world.SchematicWorldHandler;
import me.aleksilassila.litematica.printer.SchematicBlockState;
import me.aleksilassila.litematica.printer.actions.InteractAction;
import me.aleksilassila.litematica.printer.implementation.PrinterPlacementContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nullable;

public class InteractActionImpl extends InteractAction {
    private final @Nullable SchematicBlockState placement;

    public InteractActionImpl(PrinterPlacementContext context) {
        this(context, null);
    }

    public InteractActionImpl(PrinterPlacementContext context, @Nullable SchematicBlockState placement) {
        super(context);
        this.placement = placement;
    }

    public static boolean canUseForInteraction(ItemStack held, ItemStack required) {
        if (held.getItem() instanceof BucketItem) return false;
        if (!required.isEmpty()) return ItemStack.isSameItem(held, required);

        // State cycling leaves the previous item selected.
        return !(held.getItem() instanceof BlockItem item
                && (item.getBlock() instanceof WallBlock || item.getBlock() instanceof SlabBlock));
    }

    @Override
    protected void interact(Minecraft client, LocalPlayer player, InteractionHand hand, BlockHitResult hitResult) {
        if (client.gameMode == null) return;

        ItemStack held = player.getItemInHand(hand);
        if (!canUseForInteraction(held, context.getItemInHand())) {
            return;
        }

        if (placement != null) {
            // BlockPlaceContext caches whether the hit block was replaceable. Rebuild it
            // after PrepareAction in case the support or destination changed meanwhile.
            if (player.level() != placement.world || SchematicWorldHandler.getSchematicWorld() != placement.schematic
                    || placement.schematic.getBlockState(placement.blockPos) != placement.targetState
                    || placement.world.getBlockState(placement.blockPos) != placement.currentState) {
                return;
            }
            BlockPlaceContext live = new BlockPlaceContext(player, hand, held, hitResult);
            if (!placement.blockPos.equals(live.getClickedPos()) || !live.canPlace()) return;

            // A survival stack can carry a block-state override absent from the pick stack.
            if (placement.targetState.getBlock() instanceof SlabBlock slab) {
                var overrides = held.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
                var predicted = slab.getStateForPlacement(live);
                if (predicted == null || overrides.apply(predicted) != predicted) return;
            }
        }

        // A PASS is not permission to use the held item at the player's crosshair.
        client.gameMode.useItemOn(player, hand, hitResult);
    }
}

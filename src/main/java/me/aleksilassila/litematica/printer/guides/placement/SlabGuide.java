package me.aleksilassila.litematica.printer.guides.placement;

import me.aleksilassila.litematica.printer.SchematicBlockState;
import me.aleksilassila.litematica.printer.config.Configs;
import me.aleksilassila.litematica.printer.implementation.PrinterPlacementContext;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public class SlabGuide extends GeneralPlacementGuide {
    private final SlabType target;

    public SlabGuide(SchematicBlockState state) {
        super(state);
        target = targetState.getValue(SlabBlock.TYPE);
    }

    @Override
    public boolean skipOtherGuides() {
        return true;
    }

    @Override
    public @Nullable PrinterPlacementContext getPlacementContext(LocalPlayer player) {
        Direction face;
        Vec3 hit = Vec3.atCenterOf(state.blockPos);

        if (currentState.is(targetState.getBlock())) {
            // Only a double may fill the missing half. Click the exposed face in this cell.
            SlabType existing = currentState.getValue(SlabBlock.TYPE);
            if (target != SlabType.DOUBLE || existing == SlabType.DOUBLE) return null;
            face = existing == SlabType.BOTTOM ? Direction.UP : Direction.DOWN;
        } else {
            if (!currentState.canBeReplaced()) return null;
            if (!Configs.PRINT_IN_AIR.getBooleanValue()) return super.getPlacementContext(player);

            // Minecraft always makes a bottom slab on UP and a top slab on DOWN.
            face = target == SlabType.TOP ? Direction.DOWN : Direction.UP;
            hit = hit.add(0, target == SlabType.TOP ? 0.25 : -0.25, 0);
        }

        ItemStack item = getRequiredItem(player).orElse(ItemStack.EMPTY);
        int slot = getRequiredItemStackSlot(player);
        if (item.isEmpty() || slot == -1) return null;
        BlockHitResult result = new BlockHitResult(hit, face, state.blockPos, false);
        return new PrinterPlacementContext(player, result, item, slot);
    }

    @Override
    protected List<Direction> getPossibleSides() {
        List<Direction> sides = new ArrayList<>();
        for (Direction side : Direction.values()) {
            SlabType support = supportType(side);
            if (side.getAxis().isHorizontal()) {
                // A hit in the empty half of a neighboring slab can merge into it.
                if (target == SlabType.DOUBLE || support == SlabType.DOUBLE || support == target) {
                    sides.add(side);
                }
            } else {
                SlabType placed = side == Direction.DOWN ? SlabType.BOTTOM : SlabType.TOP;
                if ((target == SlabType.DOUBLE || target == placed) && support != placed) {
                    sides.add(side);
                }
            }
        }
        return sides;
    }

    private SlabType supportType(Direction side) {
        BlockState support = state.world.getBlockState(state.blockPos.relative(side));
        return getProperty(support, SlabBlock.TYPE).orElse(SlabType.DOUBLE);
    }

    @Override
    protected Vec3 getHitModifier(Direction side) {
        if (!side.getAxis().isHorizontal()) return Vec3.ZERO;
        SlabType half = target == SlabType.DOUBLE ? supportType(side) : target;
        return new Vec3(0, half == SlabType.TOP ? 0.25 : -0.25, 0);
    }

    @Override
    protected boolean matchesPlacement(BlockPlaceContext ctx, BlockState result) {
        if (!super.matchesPlacement(ctx, result) || !ctx.getItemInHand().is(targetState.getBlock().asItem())) {
            return false;
        }
        SlabType placed = result.getValue(SlabBlock.TYPE);
        if (target != SlabType.DOUBLE) return placed == target;
        // From an empty cell either first half is valid. The next click must finish it.
        return currentState.is(targetState.getBlock()) ? placed == SlabType.DOUBLE : placed != SlabType.DOUBLE;
    }
}

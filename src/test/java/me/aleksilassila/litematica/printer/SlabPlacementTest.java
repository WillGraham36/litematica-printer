package me.aleksilassila.litematica.printer;

import me.aleksilassila.litematica.printer.actions.InteractAction;
import me.aleksilassila.litematica.printer.config.Configs;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class SlabPlacementTest extends PlacementTestBase {
    private final BlockState bottom = Blocks.STONE_SLAB.defaultBlockState();
    private final BlockState top = bottom.setValue(SlabBlock.TYPE, SlabType.TOP);
    private final BlockState doubleSlab = bottom.setValue(SlabBlock.TYPE, SlabType.DOUBLE);
    private final BlockState stone = Blocks.STONE.defaultBlockState();
    private final ItemStack held = new ItemStack(Items.STONE_SLAB);

    @Before
    public void holdSlab() {
        when(player.getItemInHand(InteractionHand.MAIN_HAND)).thenReturn(held);
    }

    // Resolve the actual click with Minecraft's context, then let the next scan see the result.
    private BlockState place(BlockState target) {
        InteractAction click = plan(target);
        assertNotNull("Missing click for " + target, click);
        click.send(client, player);
        verify(client.gameMode).useItemOn(player, InteractionHand.MAIN_HAND, click.context.hitResult);
        verifyNoMoreInteractions(client.gameMode);
        clearInvocations(client.gameMode);
        BlockPlaceContext live = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, held, click.context.hitResult);
        assertEquals(POS, live.getClickedPos());
        assertTrue(live.canPlace());
        BlockState result = Blocks.STONE_SLAB.getStateForPlacement(live);
        blocks.put(POS, result);
        return result;
    }

    @Test
    public void airPlacesOnlyTheRequestedHalfOnce() {
        for (BlockState target : new BlockState[]{bottom, top}) {
            blocks.clear();
            assertSame(target, place(target));
            assertNull(plan(target));
        }
    }

    @Test
    public void supportedSinglesUseTheCorrectFaceAndHeight() {
        Configs.PRINT_IN_AIR.setBooleanValue(false);
        for (Direction side : Direction.values()) {
            for (BlockState target : new BlockState[]{bottom, top}) {
                blocks.clear();
                blocks.put(POS.relative(side), stone);
                if ((side == Direction.UP && target == bottom) || (side == Direction.DOWN && target == top)) {
                    assertNull(plan(target));
                } else {
                    assertSame(target, place(target));
                    assertNull(plan(target));
                }
            }
        }
    }

    @Test
    public void singleNeverAddsToAnExistingSlab() {
        blocks.put(POS.north(), stone);
        for (boolean air : new boolean[]{false, true}) {
            Configs.PRINT_IN_AIR.setBooleanValue(air);
            for (BlockState existing : new BlockState[]{top, bottom, doubleSlab, Blocks.OAK_SLAB.defaultBlockState(), stone}) {
                blocks.put(POS, existing);
                assertNull(plan(bottom));
                assertNull(plan(top));
            }
        }
    }

    @Test
    public void sideSupportMustNotAbsorbTheSlab() {
        Configs.PRINT_IN_AIR.setBooleanValue(false);
        blocks.put(POS.north(), bottom);
        assertNull(plan(top));
        blocks.put(POS.south(), top);
        assertSame(top, place(top));
        assertSame(bottom, blocks.get(POS.north()));
        blocks.remove(POS);
        assertSame(bottom, place(bottom));
    }

    @Test
    public void doubleCompletesEitherHalfInPlaceWithoutOtherSupport() {
        for (boolean air : new boolean[]{false, true}) {
            Configs.PRINT_IN_AIR.setBooleanValue(air);
            for (BlockState existing : new BlockState[]{top, bottom}) {
                blocks.put(POS, existing);
                assertSame(doubleSlab, place(doubleSlab));
                assertNull(plan(doubleSlab));
            }
            blocks.put(POS, Blocks.OAK_SLAB.defaultBlockState());
            assertNull(plan(doubleSlab));
        }
    }

    @Test
    public void doubleTakesExactlyTwoClicksFromAirOrASlabSupport() {
        for (BlockState support : new BlockState[]{null, bottom, top}) {
            blocks.clear();
            Configs.PRINT_IN_AIR.setBooleanValue(support == null);
            if (support != null) blocks.put(POS.east(), support);
            BlockState first = place(doubleSlab);
            assertTrue(first == top || first == bottom);
            assertSame(doubleSlab, place(doubleSlab));
            assertNull(plan(doubleSlab));
        }
    }

    @Test
    public void queuedClickCannotMergeWithNewTargetOrChangedNeighbor() {
        Configs.PRINT_IN_AIR.setBooleanValue(false);
        blocks.put(POS.west(), stone);
        InteractAction click = plan(top);
        blocks.put(POS, bottom);
        click.send(client, player);
        blocks.remove(POS);
        blocks.put(POS.west(), bottom);
        click.send(client, player);
        verifyNoInteractions(client.gameMode);
    }

    @Test
    public void verticalSlabSupportMustHaveAFaceAtTheBoundary() {
        Configs.PRINT_IN_AIR.setBooleanValue(false);
        blocks.put(POS.below(), bottom);
        blocks.put(POS.above(), top);
        assertNull(plan(bottom));
        assertNull(plan(top));
        assertNull(plan(doubleSlab));
        blocks.put(POS.below(), top);
        assertSame(bottom, place(bottom));
        blocks.remove(POS);
        blocks.put(POS.above(), bottom);
        assertSame(top, place(top));
    }

    @Test
    public void pendingAirClickIsCancelledIfTheTargetOrSchematicChanges() {
        InteractAction click = plan(bottom);
        blocks.put(POS, bottom);
        click.send(client, player);
        blocks.put(POS, top);
        click.send(client, player);
        blocks.clear();
        when(schematic.getBlockState(POS)).thenReturn(top);
        click.send(client, player);
        verifyNoInteractions(client.gameMode);
    }

    @Test
    public void stateCyclingCannotUseALeftoverSlab() {
        BlockState lever = Blocks.LEVER.defaultBlockState();
        blocks.put(POS, lever);
        assertNull(plan(lever.setValue(BlockStateProperties.POWERED, true)));
    }

    @Test
    public void heldSlabCannotOverrideThePlannedHalf() {
        InteractAction click = plan(bottom);
        held.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(SlabBlock.TYPE, SlabType.TOP));
        click.send(client, player);
        verifyNoInteractions(client.gameMode);
    }
}

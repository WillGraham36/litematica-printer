package me.aleksilassila.litematica.printer;

import me.aleksilassila.litematica.printer.actions.InteractAction;
import me.aleksilassila.litematica.printer.config.Configs;
import net.minecraft.core.NonNullList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.WallSide;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class WallPlacementTest extends PlacementTestBase {
    private final BlockState wall = Blocks.COBBLESTONE_WALL.defaultBlockState();

    @Before
    public void holdWall() {
        when(player.getItemInHand(InteractionHand.MAIN_HAND)).thenReturn(new ItemStack(Items.COBBLESTONE_WALL));
    }

    @Test
    public void survivalNeedsTheExactWallMaterial() {
        player.getAbilities().instabuild = false;
        NonNullList<ItemStack> inventory = NonNullList.withSize(36, ItemStack.EMPTY);
        when(player.getInventory().getNonEquipmentItems()).thenReturn(inventory);
        inventory.set(4, new ItemStack(Items.BRICK_WALL));
        inventory.set(5, new ItemStack(Items.WATER_BUCKET));
        assertNull(plan(wall));
        inventory.set(7, new ItemStack(Items.COBBLESTONE_WALL));
        assertEquals(7, plan(wall).context.requiredItemSlot);
    }

    @Test
    public void occupiedTargetCannotRedirectIntoAir() {
        blocks.put(POS, Blocks.STONE.defaultBlockState());
        assertNull(plan(wall));
        blocks.put(POS, Blocks.BRICK_WALL.defaultBlockState());
        assertNull(plan(wall));
    }

    @Test
    public void existingWallWaitsForConnectionsWithoutRetrying() {
        blocks.put(POS, wall);
        assertNull(plan(wall.setValue(WallBlock.NORTH, WallSide.LOW)));
        assertNull(plan(wall.setValue(WallBlock.WATERLOGGED, true)));
    }

    @Test
    public void missingNeighborsDoNotPreventFirstWall() {
        BlockState connected = wall.setValue(WallBlock.EAST, WallSide.TALL).setValue(WallBlock.UP, false);
        assertEquals(POS, plan(connected).context.getClickedPos());
        Configs.PRINT_IN_AIR.setBooleanValue(false);
        assertNull(plan(connected));
        blocks.put(POS.below(), Blocks.STONE.defaultBlockState());
        InteractAction click = plan(connected);
        assertEquals(POS.below(), click.context.hitResult.getBlockPos());
        assertEquals(POS, click.context.getClickedPos());
    }

    @Test
    public void wallWaterloggingMustMatchAndRespectSourceSetting() {
        BlockState wet = wall.setValue(WallBlock.WATERLOGGED, true);
        assertNull(plan(wet));
        blocks.put(POS, Blocks.WATER.defaultBlockState());
        assertNull(plan(wall));
        assertNotNull(plan(wet));
        Configs.REPLACE_FLUIDS_SOURCE_BLOCKS.setBooleanValue(false);
        assertNull(plan(wet));
    }

    @Test
    public void schematicWaterDoesNotQueueBucketUse() {
        assertNull(plan(Blocks.WATER.defaultBlockState()));
    }

    @Test
    public void queuedWallRechecksOccupancyAndFluid() {
        InteractAction click = plan(wall);
        blocks.put(POS, wall);
        click.send(client, player);
        blocks.put(POS, Blocks.WATER.defaultBlockState());
        click.send(client, player);
        verifyNoInteractions(client.gameMode);
    }

    @Test
    public void lostSupportCannotBecomeTheDestination() {
        Configs.PRINT_IN_AIR.setBooleanValue(false);
        blocks.put(POS.below(), Blocks.STONE.defaultBlockState());
        InteractAction click = plan(wall);
        blocks.remove(POS.below());
        click.send(client, player);
        verifyNoInteractions(client.gameMode);
    }

    @Test
    public void leverCanStillCycleWithoutReusingAWallOrBucket() {
        BlockState lever = Blocks.LEVER.defaultBlockState();
        blocks.put(POS, lever);
        BlockState target = lever.setValue(BlockStateProperties.POWERED, true);
        assertNull(plan(target));
        when(player.getItemInHand(InteractionHand.MAIN_HAND)).thenReturn(new ItemStack(Items.WATER_BUCKET));
        assertNull(plan(target));
        when(player.getItemInHand(InteractionHand.MAIN_HAND)).thenReturn(new ItemStack(Items.STICK));
        InteractAction click = plan(target);
        click.send(client, player);
        verify(client.gameMode).useItemOn(player, InteractionHand.MAIN_HAND, click.context.hitResult);
        verifyNoMoreInteractions(client.gameMode);
    }

    @Test
    public void stonePlacementRequiresStoneInHand() {
        InteractAction click = plan(Blocks.STONE.defaultBlockState());
        click.send(client, player); // Still holding the wall from the previous action.
        verifyNoInteractions(client.gameMode);
        when(player.getItemInHand(InteractionHand.MAIN_HAND)).thenReturn(new ItemStack(Items.STONE));
        click.send(client, player);
        verify(client.gameMode).useItemOn(player, InteractionHand.MAIN_HAND, click.context.hitResult);
        verifyNoMoreInteractions(client.gameMode);
    }

    @Test
    public void queuedWallRejectsChangedHandOrSchematic() {
        InteractAction click = plan(wall);
        when(player.getItemInHand(InteractionHand.MAIN_HAND)).thenReturn(new ItemStack(Items.WATER_BUCKET));
        click.send(client, player);
        when(player.getItemInHand(InteractionHand.MAIN_HAND)).thenReturn(new ItemStack(Items.COBBLESTONE_WALL));
        when(schematic.getBlockState(POS)).thenReturn(Blocks.AIR.defaultBlockState());
        click.send(client, player);
        verifyNoInteractions(client.gameMode);
    }

    @Test
    public void passDoesNotCauseSecondUntargetedUse() {
        InteractAction click = plan(wall);
        click.send(client, player);
        verify(client.gameMode).useItemOn(player, InteractionHand.MAIN_HAND, click.context.hitResult);
        verifyNoMoreInteractions(client.gameMode);
    }
}

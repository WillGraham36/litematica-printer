package me.aleksilassila.litematica.printer;

import fi.dy.masa.litematica.util.ItemUtils;
import fi.dy.masa.litematica.world.SchematicWorldHandler;
import fi.dy.masa.litematica.world.WorldSchematic;
import me.aleksilassila.litematica.printer.actions.Action;
import me.aleksilassila.litematica.printer.actions.InteractAction;
import me.aleksilassila.litematica.printer.config.Configs;
import me.aleksilassila.litematica.printer.guides.Guide;
import me.aleksilassila.litematica.printer.guides.Guides;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.WallSide;
import org.junit.*;
import org.mockito.MockedStatic;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class WallPlacementTest {
    private static final BlockPos POS = new BlockPos(4, 64, 0);
    private final BlockState wall = Blocks.COBBLESTONE_WALL.defaultBlockState();
    private final Map<BlockPos, BlockState> blocks = new HashMap<>();
    private final ClientLevel level = mock(ClientLevel.class);
    private final LocalPlayer player = mock(LocalPlayer.class);
    private final WorldSchematic schematic = mock(WorldSchematic.class);
    private final Minecraft client = mock(Minecraft.class);
    private MockedStatic<ItemUtils> pick;
    private MockedStatic<SchematicWorldHandler> worlds;

    @BeforeClass
    public static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createWorldLookup())
                .forEach(components -> components.apply());
    }

    @Before
    public void setup() {
        worlds = mockStatic(SchematicWorldHandler.class);
        worlds.when(SchematicWorldHandler::getSchematicWorld).thenReturn(schematic);
        pick = mockStatic(ItemUtils.class);
        client.gameMode = mock(MultiPlayerGameMode.class);
        when(client.gameMode.useItemOn(any(), any(), any())).thenReturn(InteractionResult.PASS);
        when(level.getBlockState(any())).thenAnswer(i -> blocks.getOrDefault(i.getArgument(0), Blocks.AIR.defaultBlockState()));
        when(level.getFluidState(any())).thenAnswer(i -> level.getBlockState(i.getArgument(0)).getFluidState());
        when(player.level()).thenReturn(level);
        when(player.getDirection()).thenReturn(Direction.NORTH);
        Abilities abilities = new Abilities();
        abilities.instabuild = true;
        when(player.getAbilities()).thenReturn(abilities);
        when(player.getInventory()).thenReturn(mock(Inventory.class));
        when(player.getItemInHand(InteractionHand.MAIN_HAND)).thenReturn(new ItemStack(Items.COBBLESTONE_WALL));
        Configs.PRINT_IN_AIR.setBooleanValue(true);
        Configs.REPLACE_FLUIDS_SOURCE_BLOCKS.setBooleanValue(true);
    }

    @After
    public void cleanup() {
        pick.close();
        worlds.close();
        Configs.PRINT_IN_AIR.resetToDefault();
        Configs.REPLACE_FLUIDS_SOURCE_BLOCKS.resetToDefault();
    }

    // Follow the printer's guide order, including any generic fallback.
    private InteractAction plan(BlockState target) {
        when(schematic.getBlockState(POS)).thenReturn(target);
        ItemStack stack = target.is(Blocks.WATER) ? new ItemStack(Items.WATER_BUCKET) : new ItemStack(target.getBlock());
        pick.when(() -> ItemUtils.getItemForBlock(level, POS, target, true)).thenReturn(stack);
        for (Guide guide : new Guides().getInteractionGuides(new SchematicBlockState(level, schematic, POS))) {
            if (guide.canExecute(player)) {
                for (Action action : guide.execute(player)) {
                    if (action instanceof InteractAction click) return click;
                }
                fail("Executable guide produced no click");
            }
            if (guide.skipOtherGuides()) break;
        }
        return null;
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

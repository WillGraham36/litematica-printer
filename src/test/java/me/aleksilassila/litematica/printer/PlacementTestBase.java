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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.*;
import org.mockito.MockedStatic;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public abstract class PlacementTestBase {
    protected static final BlockPos POS = new BlockPos(4, 64, 0);
    protected final Map<BlockPos, BlockState> blocks = new HashMap<>();
    protected final ClientLevel level = mock(ClientLevel.class);
    protected final LocalPlayer player = mock(LocalPlayer.class);
    protected final WorldSchematic schematic = mock(WorldSchematic.class);
    protected final Minecraft client = mock(Minecraft.class);
    private MockedStatic<ItemUtils> pick;
    private MockedStatic<SchematicWorldHandler> worlds;

    static {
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
    protected InteractAction plan(BlockState target) {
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
}

package dev.pane.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class PlayerPreviewArmorTest {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // Item components (such as which slot armor is worn in) are bound from the registries, as a world load does.
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createLookup())
            .forEach(DataComponentInitializers.PendingComponents::apply);
    }

    @Test void eachStackIsWornInTheSlotItNamesWhateverTheOrder() {
        var state = new HumanoidRenderState();
        var helmet = new ItemStack(Items.NETHERITE_HELMET);
        var chest = new ItemStack(Items.NETHERITE_CHESTPLATE);
        var legs = new ItemStack(Items.NETHERITE_LEGGINGS);
        var boots = new ItemStack(Items.NETHERITE_BOOTS);
        for (var stack : List.of(boots, new ItemStack(Items.DIAMOND_SWORD), legs, helmet, chest)) PlayerPreviewRenderer.wear(state, stack);
        assertSame(helmet, state.headEquipment);
        assertSame(chest, state.chestEquipment);
        assertSame(legs, state.legsEquipment);
        assertSame(boots, state.feetEquipment);
    }

    @Test void laterStacksReplaceEarlierOnesAndEmptyOrNullStacksChangeNothing() {
        var state = new HumanoidRenderState();
        var iron = new ItemStack(Items.IRON_HELMET);
        var gold = new ItemStack(Items.GOLDEN_HELMET);
        PlayerPreviewRenderer.wear(state, iron);
        PlayerPreviewRenderer.wear(state, gold);
        PlayerPreviewRenderer.wear(state, ItemStack.EMPTY);
        PlayerPreviewRenderer.wear(state, null);
        assertSame(gold, state.headEquipment);
        assertTrue(state.chestEquipment.isEmpty());
    }

    @Test void wornPreviewIsSafeWithoutItsSlotAndRequiresAList() {
        var overlays = new NativeOverlayContext(null, "previews", Map.of(), 1, 0, 0);
        assertDoesNotThrow(() -> overlays.playerPreview("absent", null, UiPlayerPreview.standing(),
            List.of(new ItemStack(Items.DIAMOND_HELMET))));
        assertThrows(NullPointerException.class, () -> overlays.playerPreview("absent", null, UiPlayerPreview.standing(), null));
        assertEquals(0, overlays.renderedEntityCount());
    }
}

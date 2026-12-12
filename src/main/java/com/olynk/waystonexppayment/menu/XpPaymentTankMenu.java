package com.olynk.waystonexppayment.menu;

import javax.annotation.Nullable;

import com.olynk.waystonexppayment.block.entity.XpPaymentTankBlockEntity;
import com.olynk.waystonexppayment.registry.XppRegistry;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Menu for the tank screen. It carries no item slots - the screen edits the access list - so the only state
 * it holds is the tank position, which arrives with {@link com.olynk.waystonexppayment.net.XppStatePayload}
 * rather than through the open-screen packet.
 */
public class XpPaymentTankMenu extends AbstractContainerMenu {

    /**
     * Panel size of the tank screen.
     *
     * <p>The screen has no vanilla background texture, so these are only what the server-side and client-side
     * screens agree on; they live here because the menu is the one object both sides always construct.
     */
    public static final int PANEL_WIDTH = 256;
    public static final int PANEL_HEIGHT = 240;

    /**
     * How far the player may walk from the tank before the screen closes on its own.
     *
     * <p>Eight blocks matches the waystone screen's own reach, so the two screens this mod opens close at the same
     * distance. Without it a menu bound to a position never expired, because nothing re-checked the distance.
     */
    public static final int MAX_REACH_SQUARED = 8 * 8;

    @Nullable
    private BlockPos pos;

    public XpPaymentTankMenu(int windowId, Inventory inventory) {
        super(XppRegistry.XP_PAYMENT_TANK_MENU.get(), windowId);
    }

    public void bind(BlockPos pos) {
        this.pos = pos;
    }

    @Nullable
    public BlockPos pos() {
        return pos;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        if (pos == null) {
            // The state payload has not arrived yet; the menu is still being opened.
            return true;
        }
        if (!(player.level().getBlockEntity(pos) instanceof XpPaymentTankBlockEntity)) {
            return false;
        }
        return player.distanceToSqr(Vec3.atCenterOf(pos)) <= MAX_REACH_SQUARED;
    }
}

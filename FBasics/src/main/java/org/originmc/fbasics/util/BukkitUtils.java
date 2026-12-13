/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.util;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.lang.reflect.Method;
import java.util.Collection;

public class BukkitUtils {

    // Vanilla 1.8 clamps the border edges even when the configured center is offset.
    public static final int LEGACY_WORLD_BORDER_LIMIT = 29_999_984;

    public static final String BUKKIT_VERSION = Bukkit.getServer().getClass().getPackage().getName().split("\\.")[3];

    private static final Method GET_OFF_HAND = inventoryMethod("getItemInOffHand");
    private static final Method SET_OFF_HAND = inventoryMethod("setItemInOffHand", ItemStack.class);

    /**
     * Determines if the server version is at least as high as the input value.
     *
     * @param version the {@link Version} to check against.
     * @return true if the server version is at least as high as queried.
     */
    public static boolean isAtLeast(Version version) {
        return BUKKIT_VERSION.compareTo(version.name()) >= 0;
    }

    /**
     * Determines if the player is holding an item in either hand.
     *
     * @param player   the player to test for.
     * @param material the material to test for.
     * @return true if player is holding this specific material in either hand.
     */
    public static boolean hasItemSelected(Player player, Material material) {
        ItemStack hand = player.getItemInHand();
        if (hand != null && hand.getType() == material) return true;

        ItemStack offHand = getOffHand(player);
        return offHand != null && offHand.getType() == material;
    }

    /**
     * Determines if the player is holding one of a select number of items in
     * either hand.
     *
     * @param player    the player to test for.
     * @param materials the materials to test for.
     * @return true if player is holding one of the select items.
     */
    public static boolean hasItemsSelected(Player player, Collection<Material> materials) {
        ItemStack hand = player.getItemInHand();
        if (hand != null && materials.contains(hand.getType())) return true;

        ItemStack offHand = getOffHand(player);
        return offHand != null && materials.contains(offHand.getType());
    }

    public static ItemStack getOffHand(Player player) {
        return (ItemStack) invokeInventoryMethod(GET_OFF_HAND, player);
    }

    public static void clearOffHand(Player player) {
        invokeInventoryMethod(SET_OFF_HAND, player, (ItemStack) null);
    }

    private static Method inventoryMethod(String name, Class<?>... parameterTypes) {
        try {
            return PlayerInventory.class.getMethod(name, parameterTypes);
        } catch (NoSuchMethodException ignored) {
            // Bukkit 1.8 has a single hand.
            return null;
        }
    }

    private static Object invokeInventoryMethod(Method method, Player player, Object... arguments) {
        if (method == null) return null;
        try {
            return method.invoke(player.getInventory(), arguments);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to access the off-hand inventory.", e);
        }
    }

    public enum Version {
        v1_7, v1_8, v1_9
    }
}

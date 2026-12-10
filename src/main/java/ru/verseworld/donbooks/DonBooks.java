package ru.verseworld.donbooks;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

public class DonBooks extends JavaPlugin implements Listener {

    private NamespacedKey smelterKey;
    private NamespacedKey magnetKey;
    private final Map<Material, Material> smeltMap = new HashMap<>();
    private final Map<UUID, Long> activeMiners = new HashMap<>();

    @Override
    public void onEnable() {
        smelterKey = new NamespacedKey(this, "smelter");
        magnetKey = new NamespacedKey(this, "magnet");
        loadFurnaceRecipes();
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    private void loadFurnaceRecipes() {
        Iterator<Recipe> it = Bukkit.recipeIterator();
        while (it.hasNext()) {
            Recipe recipe = it.next();
            if (recipe instanceof FurnaceRecipe furnace) {
                Material in = furnace.getInputChoice().getItemStack().getType();
                Material out = furnace.getResult().getType();
                if (in != Material.AIR && out != Material.AIR) {
                    smeltMap.put(in, out);
                }
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length < 3 || !args[0].equalsIgnoreCase("give")) {
            sender.sendMessage("§cИспользование: /donbooks give <игрок> <smelter|magnet>");
            return true;
        }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) {
            sender.sendMessage("§cИгрок не найден!");
            return true;
        }
        String type = args[2].toLowerCase();
        if (type.equals("smelter")) {
            target.getInventory().addItem(createBook(true));
        } else if (type.equals("magnet")) {
            target.getInventory().addItem(createBook(false));
        } else {
            sender.sendMessage("§cУкажите smelter или magnet!");
        }
        return true;
    }

    private ItemStack createBook(boolean isSmelter) {
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        ItemMeta meta = book.getItemMeta();
        if (isSmelter) {
            meta.displayName(Component.text("Книга: Автоплавка I", NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    Component.text("Автоматически переплавляет добытые ресурсы.", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                    Component.text("Соедините с инструментом в наковальне.", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false)
            ));
            meta.getPersistentDataContainer().set(smelterKey, PersistentDataType.BYTE, (byte) 1);
        } else {
            meta.displayName(Component.text("Книга: Магнит I", NamedTextColor.LIGHT_PURPLE).decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    Component.text("Мгновенно отправляет добычу в инвентарь.", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                    Component.text("Соедините с инструментом в наковальне.", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false)
            ));
            meta.getPersistentDataContainer().set(magnetKey, PersistentDataType.BYTE, (byte) 1);
        }
        book.setItemMeta(meta);
        return book;
    }

    private boolean isTool(Material mat) {
        String name = mat.name();
        return name.endsWith("_PICKAXE") || name.endsWith("_AXE") || name.endsWith("_SHOVEL") || name.endsWith("_HOE");
    }

    @EventHandler
    public void onAnvil(PrepareAnvilEvent event) {
        ItemStack first = event.getInventory().getItem(0);
        ItemStack second = event.getInventory().getItem(1);
        if (first == null || second == null || !isTool(first.getType()) || second.getType() != Material.ENCHANTED_BOOK) {
            return;
        }
        ItemMeta bookMeta = second.getItemMeta();
        if (bookMeta == null) return;

        PersistentDataContainer bookPdc = bookMeta.getPersistentDataContainer();
        boolean addSmelter = bookPdc.has(smelterKey, PersistentDataType.BYTE);
        boolean addMagnet = bookPdc.has(magnetKey, PersistentDataType.BYTE);
        if (!addSmelter && !addMagnet) return;

        ItemStack result = first.clone();
        ItemMeta resMeta = result.getItemMeta();
        PersistentDataContainer resPdc = resMeta.getPersistentDataContainer();
        List<Component> lore = resMeta.hasLore() && resMeta.lore() != null ? new ArrayList<>(resMeta.lore()) : new ArrayList<>();

        if (addSmelter) {
            if (resPdc.has(smelterKey, PersistentDataType.BYTE)) return;
            resPdc.set(smelterKey, PersistentDataType.BYTE, (byte) 1);
            lore.add(Component.text("Автоплавка I", NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false));
        }
        if (addMagnet) {
            if (resPdc.has(magnetKey, PersistentDataType.BYTE)) return;
            resPdc.set(magnetKey, PersistentDataType.BYTE, (byte) 1);
            lore.add(Component.text("Магнит I", NamedTextColor.LIGHT_PURPLE).decoration(TextDecoration.ITALIC, false));
        }

        resMeta.lore(lore);
        result.setItemMeta(resMeta);
        event.setResult(result);
        event.getInventory().setRepairCost(1);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (tool.getType() == Material.AIR || !tool.hasItemMeta()) return;

        PersistentDataContainer pdc = tool.getItemMeta().getPersistentDataContainer();
        if (pdc.has(smelterKey, PersistentDataType.BYTE) || pdc.has(magnetKey, PersistentDataType.BYTE)) {
            activeMiners.put(player.getUniqueId(), System.currentTimeMillis());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent event) {
        Location loc = event.getLocation();
        Player nearest = null;
        double bestDist = 36.0; // радиус 6 блоков (для 3x3 и авто-шахт)

        long now = System.currentTimeMillis();
        for (Player p : loc.getWorld().getPlayers()) {
            Long lastBreak = activeMiners.get(p.getUniqueId());
            if (lastBreak != null && (now - lastBreak) <= 150) {
                double dist = p.getLocation().distanceSquared(loc);
                if (dist < bestDist) {
                    bestDist = dist;
                    nearest = p;
                }
            }
        }

        if (nearest == null) return;

        ItemStack tool = nearest.getInventory().getItemInMainHand();
        if (tool.getType() == Material.AIR || !tool.hasItemMeta()) return;

        PersistentDataContainer pdc = tool.getItemMeta().getPersistentDataContainer();
        boolean hasSmelter = pdc.has(smelterKey, PersistentDataType.BYTE);
        boolean hasMagnet = pdc.has(magnetKey, PersistentDataType.BYTE);
        if (!hasSmelter && !hasMagnet) return;

        ItemStack stack = event.getEntity().getItemStack();
        if (hasSmelter && smeltMap.containsKey(stack.getType())) {
            stack.setType(smeltMap.get(stack.getType()));
            event.getEntity().setItemStack(stack);
        }

        if (hasMagnet) {
            Map<Integer, ItemStack> leftover = nearest.getInventory().addItem(stack);
            if (leftover.isEmpty()) {
                event.setCancelled(true);
            } else {
                event.getEntity().setItemStack(leftover.get(0));
            }
        }
    }
}

package oreexploration;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.MagmaCube;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

public class OreExploration extends JavaPlugin implements Listener {

    private static final String BOOK_NAME = "§e§l[광맥탐지 인챈트북]";
    private static final String LORE_TEXT = "§b광맥탐지 레벨 : 1";
    private final HashMap<UUID, Long> cooldowns = new HashMap<>();

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);

        if (getCommand("ore_exploration") != null) {
            getCommand("ore_exploration").setExecutor(this::onOreCommand);
        }

        getLogger().info("OreExploration 플러그인이 활성화되었습니다.");
    }

    // ----------------------------
    // 명령어 /ore_exploration - 인챈트북 지급
    // ----------------------------
    private boolean onOreCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("콘솔에서는 사용할 수 없습니다.");
            return true;
        }

        if (!player.hasPermission("oreexploration.admin")) {
            player.sendMessage(Component.text("[!] 권한이 없습니다.", NamedTextColor.RED));
            return true;
        }

        player.getInventory().addItem(createEnchantBook());
        player.sendMessage(Component.text("[!] 광맥탐지 인챈트북을 지급했습니다.", NamedTextColor.GOLD));
        return true;
    }

    // ----------------------------
    // 인챈트북 생성
    // ----------------------------
    private ItemStack createEnchantBook() {
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        ItemMeta meta = book.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(BOOK_NAME);
            List<String> lore = new ArrayList<>();
            lore.add("§f곡괭이에 올리고 우클릭하여 적용하세요.");
            lore.add(LORE_TEXT);
            meta.setLore(lore);
            book.setItemMeta(meta);
        }
        return book;
    }

    // ----------------------------
    // 인벤토리에서 책 적용
    // ----------------------------
    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getAction() != InventoryAction.SWAP_WITH_CURSOR) return;

        ItemStack book = event.getCursor();
        ItemStack tool = event.getCurrentItem();

        if (book == null || tool == null || book.getType() != Material.ENCHANTED_BOOK) return;
        if (!book.hasItemMeta() || !BOOK_NAME.equals(book.getItemMeta().getDisplayName())) return;

        if (!tool.getType().name().endsWith("_PICKAXE")) {
            event.getWhoClicked().sendMessage("§c[!] 광맥탐지북은 곡괭이에만 적용 가능합니다.");
            return;
        }

        ItemMeta toolMeta = tool.getItemMeta();
        if (toolMeta != null) {
            List<String> toolLore = toolMeta.hasLore() ? toolMeta.getLore() : new ArrayList<>();
            toolLore.removeIf(line -> line.contains("광맥탐지"));
            toolLore.add(LORE_TEXT);
            toolMeta.setLore(toolLore);
            tool.setItemMeta(toolMeta);

            event.setCancelled(true);
            event.setCursor(null);

            Player player = (Player) event.getWhoClicked();
            player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 1.0f, 1.0f);
            player.sendMessage("§a[!] 곡괭이에 광맥탐지 레벨 1이 적용되었습니다!");
        }
    }

    // ----------------------------
    // 광맥 탐지 우클릭
    // ----------------------------
    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!(event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK)) return;

        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItemInMainHand();
        if (!hasEnchant(item)) return;

        long currentTime = System.currentTimeMillis() / 1000;
        if (cooldowns.containsKey(player.getUniqueId()) && (currentTime - cooldowns.get(player.getUniqueId()) < 10)) {
            player.sendMessage(Component.text("[!] 재사용 대기시간: " + (10 - (currentTime - cooldowns.get(player.getUniqueId()))) + "초", NamedTextColor.RED));
            return;
        }

        detectOres(player);
        cooldowns.put(player.getUniqueId(), currentTime);
    }

    private boolean hasEnchant(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        if (!meta.hasLore()) return false;

        for (String line : meta.getLore()) {
            if (line.contains("광맥탐지")) return true;
        }
        return false;
    }

    // ----------------------------
    // 주변 광맥 탐지
    // ----------------------------
    private void detectOres(Player player) {
        Location center = player.getLocation();
        int radius = 5;
        player.playSound(center, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1f);

        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    Block block = center.clone().add(x, y, z).getBlock();
                    if (isOre(block.getType())) {
                        spawnGlow(block.getLocation());
                    }
                }
            }
        }

        player.sendMessage(Component.text("[!] 주변 광맥을 탐지했습니다!", NamedTextColor.YELLOW));
    }

    private boolean isOre(Material material) {
        String name = material.name();
        return name.contains("_ORE") || name.equals("ANCIENT_DEBRIS");
    }

    private void spawnGlow(Location loc) {
        MagmaCube glow = (MagmaCube) loc.getWorld().spawnEntity(loc.toCenterLocation(), EntityType.MAGMA_CUBE);
        glow.setSize(1);
        glow.setInvisible(true);
        glow.setGlowing(true);
        glow.setAI(false);
        glow.setGravity(false);
        glow.setInvulnerable(true);

        Bukkit.getScheduler().runTaskLater(this, glow::remove, 100L);
    }
}

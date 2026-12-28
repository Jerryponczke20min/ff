package pl.bosy.epet;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.*;

public class EpetPlugin extends JavaPlugin implements Listener {
    private NamespacedKey flavorKey;
    private NamespacedKey slowKey;
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Long> frozen = new HashMap<>();
    private final Map<UUID, Long> noBreak = new HashMap<>();
    private final Map<UUID, Long> noFall = new HashMap<>();
    private final Map<UUID, Long> slowed = new HashMap<>();
    private final Set<Block> webs = new HashSet<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        flavorKey = new NamespacedKey(this, "flavor");
        slowKey = new NamespacedKey(this, "slow");
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getScheduler().runTaskTimer(this, () -> getServer().getOnlinePlayers().forEach(this::refresh), 10, 10);
    }

    @Override
    public void onDisable() {
        webs.forEach(b -> { if (b.getType() == Material.COBWEB) b.setType(Material.AIR); });
        webs.clear();
        getServer().getOnlinePlayers().forEach(this::removeSlow);
    }

    private ItemStack createItem(Flavor f) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("E-pet: " + f.label, TextColor.color(f.color.asRGB()))
                .decoration(TextDecoration.ITALIC, false));
        meta.setItemModel(new NamespacedKey("epet", f.id()));
        meta.lore(lore(f));
        meta.setMaxStackSize(1);
        meta.getPersistentDataContainer().set(flavorKey, PersistentDataType.STRING, f.name());
        item.setItemMeta(meta);
        return item;
    }

    private List<Component> lore(Flavor f) {
        return List.of(line(f.line1, NamedTextColor.GRAY), line(f.line2, NamedTextColor.GRAY),
                line("Cooldown: " + getConfig().getLong("cooldown-seconds") + " s", NamedTextColor.DARK_GRAY),
                line("Prawy przycisk, aby użyć", NamedTextColor.YELLOW));
    }

    private static Component line(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    /** Ustawia poziom plynu (0-8) na wszystkich e-petach gracza i pasek napelniania. */
    private void refresh(Player p) {
        long total = Math.max(1, getConfig().getLong("cooldown-seconds") * 1000);
        ItemStack[] items = p.getInventory().getContents();
        for (int i = 0; i < items.length; i++) {
            Flavor f = flavorOf(items[i]);
            if (f == null) continue;
            long left = Math.max(0, cooldowns.getOrDefault(p.getUniqueId() + ":" + f.name(), 0L) - System.currentTimeMillis());
            int level = (int) Math.max(0, Math.min(8, (total - left) * 8 / total));
            NamespacedKey model = new NamespacedKey("epet", level == 8 ? f.id() : f.id() + "_" + level);
            ItemMeta meta = items[i].getItemMeta();
            if (model.equals(meta.getItemModel()) && meta.hasLore()) continue;
            meta.setItemModel(model);
            meta.lore(lore(f));
            items[i].setItemMeta(meta);
            p.getInventory().setItem(i, items[i]);
        }
        Flavor held = flavorOf(p.getInventory().getItemInMainHand());
        if (held == null) return;
        long left = cooldowns.getOrDefault(p.getUniqueId() + ":" + held.name(), 0L) - System.currentTimeMillis();
        if (left <= 0) return;
        int full = (int) Math.max(0, Math.min(20, (total - left) * 20 / total));
        p.sendActionBar(Component.text("Napełnianie ", NamedTextColor.GRAY)
                .append(Component.text("|".repeat(full), TextColor.color(held.color.asRGB())))
                .append(Component.text("|".repeat(20 - full), NamedTextColor.DARK_GRAY))
                .append(Component.text(" " + (left + 999) / 1000 + " s", NamedTextColor.GRAY)));
    }

    private Flavor flavorOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String name = item.getItemMeta().getPersistentDataContainer().get(flavorKey, PersistentDataType.STRING);
        if (name == null) return null;
        try { return Flavor.valueOf(name); } catch (IllegalArgumentException e) { return null; }
    }

    private static boolean active(Map<UUID, Long> map, Player p) {
        return map.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    private static void mark(Map<UUID, Long> map, Player p, long millis) {
        map.put(p.getUniqueId(), System.currentTimeMillis() + millis);
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Flavor f = flavorOf(e.getItem());
        if (f == null) return;
        e.setCancelled(true);
        Player user = e.getPlayer();
        String key = user.getUniqueId() + ":" + f.name();
        long now = System.currentTimeMillis();
        long left = cooldowns.getOrDefault(key, 0L) - now;
        if (left > 0) {
            user.sendActionBar(Component.text("Poczekaj " + (left + 999) / 1000 + " s", NamedTextColor.RED));
            return;
        }
        cooldowns.put(key, now + getConfig().getLong("cooldown-seconds") * 1000);
        cloud(user, f);
        getServer().getScheduler().runTask(this, () -> refresh(user));
        user.getWorld().playSound(user.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.8f, 0.7f);
        apply(user, f);
    }

    private List<Player> targets(Player user) {
        if (!user.getWorld().getPVP()) return List.of();
        double r = getConfig().getDouble("radius");
        return user.getWorld().getPlayers().stream()
                .filter(p -> !p.equals(user) && !p.isDead())
                .filter(p -> p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE)
                .filter(p -> !p.hasPermission("epet.bypass") && user.canSee(p))
                .filter(p -> p.getLocation().distanceSquared(user.getLocation()) <= r * r)
                .toList();
    }

    private void apply(Player user, Flavor f) {
        switch (f) {
            case TRUSKAWKA -> targets(user).forEach(p -> {
                mark(frozen, p, 2500);
                p.setVelocity(new Vector(0, 0, 0));
                overlay(p, f.overlay, 2500);
            });
            case MIETA -> targets(user).forEach(p -> {
                slow(p, 100);
                overlay(p, f.overlay, 5000);
            });
            case WINOGRONO -> targets(user).forEach(p -> {
                List<ItemStack> bar = new ArrayList<>();
                for (int i = 0; i < 9; i++) bar.add(p.getInventory().getItem(i));
                Collections.shuffle(bar);
                for (int i = 0; i < 9; i++) p.getInventory().setItem(i, bar.get(i));
                overlay(p, f.overlay, 3000);
            });
            case ARBUZ -> targets(user).forEach(p -> watermelon(p, f));
            case CYTRYNA -> {
                user.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 15 * 20, 1));
                user.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 10 * 20, 1));
            }
            case JAGODA -> user.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 6 * 20, 0));
        }
    }

    private void watermelon(Player p, Flavor f) {
        p.setVelocity(new Vector(0, 0.9, 0));
        mark(noBreak, p, 3000);
        mark(noFall, p, 8000);
        slow(p, 100);
        p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 100, 0));
        overlay(p, '\uE007', 5000);
        new BukkitRunnable() {
            int ticks = 0;
            @Override
            public void run() {
                ticks += 2;
                if (!p.isOnline() || p.isDead() || ticks > 100) { cancel(); return; }
                if (ticks < 10 || !p.isOnGround()) return;
                placeWeb(p.getLocation().getBlock());
                cancel();
            }
        }.runTaskTimer(this, 2, 2);
    }

    private void placeWeb(Block block) {
        if (!block.getType().isAir()) return;
        block.setType(Material.COBWEB, false);
        webs.add(block);
        getServer().getScheduler().runTaskLater(this, () -> {
            if (webs.remove(block) && block.getType() == Material.COBWEB) block.setType(Material.AIR);
        }, 100);
    }

    private void slow(Player p, int ticks) {
        AttributeInstance speed = p.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed == null) return;
        speed.removeModifier(slowKey);
        speed.addTransientModifier(new AttributeModifier(slowKey, -0.5, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        mark(slowed, p, ticks * 50L);
        getServer().getScheduler().runTaskLater(this, () -> {
            // nie zdejmuj, jesli w miedzyczasie ktos przedluzyl spowolnienie
            if (slowed.getOrDefault(p.getUniqueId(), 0L) <= System.currentTimeMillis() + 100) removeSlow(p);
        }, ticks);
    }

    private void removeSlow(Player p) {
        AttributeInstance speed = p.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(slowKey);
    }

    private void overlay(Player p, char glyph, int millis) {
        Component title = Component.text(String.valueOf(glyph), NamedTextColor.WHITE).font(Key.key("epet", "overlay"));
        p.showTitle(Title.title(title, Component.empty(), Title.Times.times(
                Duration.ofMillis(150), Duration.ofMillis(millis - 450), Duration.ofMillis(300))));
    }

    private void cloud(Player user, Flavor f) {
        Particle.DustOptions dust = new Particle.DustOptions(f.color, 2.0f);
        new BukkitRunnable() {
            int step = 0;
            @Override
            public void run() {
                if (!user.isOnline() || ++step > 10) { cancel(); return; }
                Location at = user.getEyeLocation().add(user.getLocation().getDirection().multiply(0.8));
                double spread = 0.15 * step;
                user.getWorld().spawnParticle(Particle.DUST, at, 20, spread, spread / 2, spread, 0, dust);
                user.getWorld().spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, at, 2, 0.1, 0.1, 0.1, 0.01);
            }
        }.runTaskTimer(this, 0, 2);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!active(frozen, e.getPlayer())) return;
        Location from = e.getFrom(), to = e.getTo();
        if (from.getX() == to.getX() && from.getZ() == to.getZ() && to.getY() <= from.getY()) return;
        Location stay = from.clone();
        stay.setY(Math.min(from.getY(), to.getY()));
        stay.setYaw(to.getYaw());
        stay.setPitch(to.getPitch());
        e.setTo(stay);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (active(noBreak, e.getPlayer())) {
            e.setCancelled(true);
            return;
        }
        if (webs.remove(e.getBlock())) e.setDropItems(false);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        if (webs.contains(e.getToBlock())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL && e.getEntity() instanceof Player p
                && active(noFall, p)) {
            noFall.remove(p.getUniqueId());
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        removeSlow(e.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        String url = getConfig().getString("resource-pack-url", "");
        if (!url.isEmpty()) e.getPlayer().setResourcePack(url);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 3 || !args[0].equalsIgnoreCase("give")) return false;
        Player target = getServer().getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage("Nie ma takiego gracza online.");
            return true;
        }
        boolean given = false;
        for (Flavor f : Flavor.values()) {
            if (args[2].equalsIgnoreCase("all") || args[2].equalsIgnoreCase(f.id())) {
                target.getInventory().addItem(createItem(f)).values()
                        .forEach(rest -> target.getWorld().dropItem(target.getLocation(), rest));
                given = true;
            }
        }
        sender.sendMessage(given ? "Dano e-peta." : "Smaki: truskawka, mieta, winogrono, arbuz, cytryna, jagoda, all");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) return List.of("give");
        if (args.length == 3) {
            List<String> out = new ArrayList<>();
            for (Flavor f : Flavor.values()) out.add(f.id());
            out.add("all");
            return out.stream().filter(s -> s.startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
        }
        return null;
    }
}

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
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.util.EulerAngle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.*;

public class EpetPlugin extends JavaPlugin implements Listener {
    private NamespacedKey flavorKey;
    private NamespacedKey slowKey;
    private NamespacedKey usesKey;
    private NamespacedKey cartridgeKey;
    private static final int MAX_USES = 5;
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Long> frozen = new HashMap<>();
    private final Map<UUID, Long> noBreak = new HashMap<>();
    private final Map<UUID, Long> noFall = new HashMap<>();
    private final Map<UUID, Long> slowed = new HashMap<>();
    private final Set<Block> webs = new HashSet<>();
    private final Map<UUID, ArmorStand> clones = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        flavorKey = new NamespacedKey(this, "flavor");
        usesKey = new NamespacedKey(this, "uses");
        cartridgeKey = new NamespacedKey(this, "cartridge");
        slowKey = new NamespacedKey(this, "slow");
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getScheduler().runTaskTimer(this, () -> getServer().getOnlinePlayers().forEach(this::refresh), 10, 10);
    }

    @Override
    public void onDisable() {
        webs.forEach(b -> { if (b.getType() == Material.COBWEB) b.setType(Material.AIR); });
        webs.clear();
        new ArrayList<>(clones.keySet()).forEach(this::reappear);
        getServer().getOnlinePlayers().forEach(this::removeSlow);
    }

    private ItemStack createItem(Flavor f) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("E-pet: " + f.label, TextColor.color(f.color.asRGB()))
                .decoration(TextDecoration.ITALIC, false));
        meta.setItemModel(new NamespacedKey("epet", f.id()));
        meta.lore(lore(f, MAX_USES));
        meta.setMaxStackSize(1);
        meta.getPersistentDataContainer().set(flavorKey, PersistentDataType.STRING, f.name());
        item.setItemMeta(meta);
        return item;
    }

    private List<Component> lore(Flavor f, int uses) {
        return List.of(line("Płyn: " + uses + "/" + MAX_USES, NamedTextColor.AQUA),
                line("Kucnij i kliknij, aby dolać", NamedTextColor.DARK_GRAY),
                line(f.line1, NamedTextColor.GRAY), line(f.line2, NamedTextColor.GRAY),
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
            int uses = usesOf(items[i]);
            int level = (int) Math.max(0, Math.min(8, (total - left) * 8 * uses / (total * MAX_USES)));
            NamespacedKey model = new NamespacedKey("epet", level == 8 ? f.id() : f.id() + "_" + level);
            ItemMeta meta = items[i].getItemMeta();
            List<Component> text = lore(f, uses);
            if (model.equals(meta.getItemModel()) && text.equals(meta.lore())) continue;
            meta.setItemModel(model);
            meta.lore(text);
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

    private int usesOf(ItemStack item) {
        return item.getItemMeta().getPersistentDataContainer()
                .getOrDefault(usesKey, PersistentDataType.INTEGER, MAX_USES);
    }

    private void setUses(Player p, EquipmentSlot hand, ItemStack item, int uses) {
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(usesKey, PersistentDataType.INTEGER, uses);
        item.setItemMeta(meta);
        p.getInventory().setItem(hand, item);
    }

    private void refill(Player p, EquipmentSlot hand, ItemStack epet, Flavor f) {
        if (usesOf(epet) >= MAX_USES) {
            p.sendActionBar(Component.text("E-pet jest pełny", NamedTextColor.YELLOW));
            return;
        }
        ItemStack[] items = p.getInventory().getContents();
        for (int i = 0; i < items.length; i++) {
            if (items[i] == null || !items[i].hasItemMeta()) continue;
            String name = items[i].getItemMeta().getPersistentDataContainer()
                    .get(cartridgeKey, PersistentDataType.STRING);
            if (!f.name().equals(name)) continue;
            ItemStack stack = items[i];
            stack.setAmount(stack.getAmount() - 1);
            p.getInventory().setItem(i, stack);
            setUses(p, hand, epet, MAX_USES);
            p.playSound(p.getLocation(), Sound.ITEM_BOTTLE_FILL, 1f, 1f);
            refresh(p);
            return;
        }
        p.sendActionBar(Component.text("Nie masz wkładu " + f.label + " (/wklady)", NamedTextColor.RED));
    }

    private ItemStack createCartridge(Flavor f) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Wkład: " + f.label, TextColor.color(f.color.asRGB()))
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(line("Napełnia e-peta do " + MAX_USES + " użyć", NamedTextColor.GRAY)));
        meta.setItemModel(new NamespacedKey("epet", f.id() + "_wklad"));
        meta.setMaxStackSize(16);
        meta.getPersistentDataContainer().set(cartridgeKey, PersistentDataType.STRING, f.name());
        item.setItemMeta(meta);
        return item;
    }

    private void sakura(Player user) {
        user.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 120, 1));
        new BukkitRunnable() {
            int ticks = 0;
            @Override
            public void run() {
                if (!user.isOnline() || (ticks += 4) > 120) { cancel(); return; }
                user.getWorld().spawnParticle(Particle.CHERRY_LEAVES,
                        user.getLocation().add(0, 2, 0), 12, 1.2, 0.5, 1.2);
            }
        }.runTaskTimer(this, 0, 4);
    }

    // ---- sklep z wkladami ----

    private static final class ShopHolder implements InventoryHolder {
        private Inventory inventory;
        @Override
        public Inventory getInventory() { return inventory; }
    }

    // ---- forsa z BosyBoard (metody sa tam prywatne, stad refleksja) ----

    /** Pobiera forse; false gdy za malo albo BosyBoard niedostepny. */
    private boolean pay(Player p, long amount) {
        Plugin board = getServer().getPluginManager().getPlugin("BosyBoard");
        if (board == null || !board.isEnabled()) {
            p.sendMessage(Component.text("Sklep niedostępny: brak BosyBoard.", NamedTextColor.RED));
            return false;
        }
        try {
            Method get = board.getClass().getDeclaredMethod("balance", UUID.class, String.class);
            Method set = board.getClass().getDeclaredMethod("setBalance", UUID.class, String.class, long.class);
            get.setAccessible(true);
            set.setAccessible(true);
            long money = (long) get.invoke(board, p.getUniqueId(), "forsa");
            if (money < amount) {
                p.sendMessage(Component.text("Za mało forsy. Masz " + money + "$, potrzeba " + amount + "$.", NamedTextColor.RED));
                return false;
            }
            set.invoke(board, p.getUniqueId(), "forsa", money - amount);
            return true;
        } catch (ReflectiveOperationException e) {
            getLogger().severe("Nie mozna pobrac forsy z BosyBoard: " + e);
            p.sendMessage(Component.text("Błąd sklepu, zgłoś administracji.", NamedTextColor.RED));
            return false;
        }
    }

    private int price(Flavor f) {
        return getConfig().getInt("shop.money." + f.id(), f == Flavor.SAKURA ? 2000 : 500);
    }

    private void openShop(Player p) {
        ShopHolder holder = new ShopHolder();
        holder.inventory = getServer().createInventory(holder, 9, Component.text("Wkłady do e-petów"));
        for (Flavor f : Flavor.values()) {
            ItemStack icon = createCartridge(f);
            ItemMeta meta = icon.getItemMeta();
            meta.lore(List.of(line("Cena: " + price(f) + "$", NamedTextColor.GOLD)));
            icon.setItemMeta(meta);
            holder.inventory.setItem(f.ordinal(), icon);
        }
        p.openInventory(holder.inventory);
    }

    @EventHandler
    public void onShopClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof ShopHolder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int slot = e.getRawSlot();
        if (slot < 0 || slot >= Flavor.values().length) return;
        Flavor f = Flavor.values()[slot];
        if (p.getInventory().firstEmpty() == -1) {
            p.sendMessage(Component.text("Masz pełny ekwipunek.", NamedTextColor.RED));
            return;
        }
        if (!pay(p, price(f))) return;
        p.getInventory().addItem(createCartridge(f));
    }

    @EventHandler
    public void onShopDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof ShopHolder) e.setCancelled(true);
    }

    private void setPrice(CommandSender sender, String[] args) {
        if (!sender.hasPermission("epet.admin")) {
            sender.sendMessage(Component.text("Brak uprawnień.", NamedTextColor.RED));
            return;
        }
        if (args.length == 3) {
            for (Flavor f : Flavor.values()) {
                if (!f.id().equalsIgnoreCase(args[1])) continue;
                try {
                    int value = Integer.parseInt(args[2]);
                    if (value < 1 || value > 1_000_000_000) break;
                    getConfig().set("shop.money." + f.id(), value);
                    saveConfig();
                    sender.sendMessage("Cena wkładu " + f.label + ": " + value + "$");
                    return;
                } catch (NumberFormatException e) {
                    break;
                }
            }
        }
        sender.sendMessage("/wklady cena <smak> <kwota>");
    }

    // ---- strefy bez e-petow (cala wysokosc) ----

    private final Map<UUID, Location> pos1 = new HashMap<>();
    private final Map<UUID, Location> pos2 = new HashMap<>();

    private boolean inZone(Location l) {
        ConfigurationSection zones = getConfig().getConfigurationSection("zones");
        if (zones == null) return false;
        for (String name : zones.getKeys(false)) {
            ConfigurationSection z = zones.getConfigurationSection(name);
            if (z == null || !l.getWorld().getName().equals(z.getString("world"))) continue;
            if (l.getBlockX() >= z.getInt("x1") && l.getBlockX() <= z.getInt("x2")
                    && l.getBlockZ() >= z.getInt("z1") && l.getBlockZ() <= z.getInt("z2")) return true;
        }
        return false;
    }

    private void zoneCommand(Player p, String[] args) {
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        String name = args.length > 2 ? args[2].replace('.', '_') : null;
        if (action.equals("pos1") || action.equals("pos2")) {
            (action.equals("pos1") ? pos1 : pos2).put(p.getUniqueId(), p.getLocation());
            p.sendMessage("Ustawiono " + action);
        } else if (action.equals("dodaj") && name != null) {
            Location a = pos1.get(p.getUniqueId()), b = pos2.get(p.getUniqueId());
            if (a == null || b == null || !a.getWorld().equals(b.getWorld())) {
                p.sendMessage("Najpierw ustaw pos1 i pos2 w tym samym świecie.");
                return;
            }
            String base = "zones." + name + ".";
            getConfig().set(base + "world", a.getWorld().getName());
            getConfig().set(base + "x1", Math.min(a.getBlockX(), b.getBlockX()));
            getConfig().set(base + "x2", Math.max(a.getBlockX(), b.getBlockX()));
            getConfig().set(base + "z1", Math.min(a.getBlockZ(), b.getBlockZ()));
            getConfig().set(base + "z2", Math.max(a.getBlockZ(), b.getBlockZ()));
            saveConfig();
            p.sendMessage("Dodano strefę " + name);
        } else if (action.equals("usun") && name != null) {
            getConfig().set("zones." + name, null);
            saveConfig();
            p.sendMessage("Usunięto strefę " + name);
        } else {
            ConfigurationSection zones = getConfig().getConfigurationSection("zones");
            p.sendMessage("Strefy: " + (zones == null ? "brak" : String.join(", ", zones.getKeys(false))));
            p.sendMessage("/epet strefa pos1|pos2|dodaj <nazwa>|usun <nazwa>|lista");
        }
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
        if (inZone(user.getLocation())) {
            user.sendActionBar(Component.text("To strefa bez e-petów", NamedTextColor.RED));
            return;
        }
        if (user.isSneaking()) {
            refill(user, e.getHand(), e.getItem(), f);
            return;
        }
        int uses = usesOf(e.getItem());
        if (uses <= 0) {
            user.sendActionBar(Component.text("Pusty! Kucnij i kliknij, mając wkład (/wklady)", NamedTextColor.RED));
            return;
        }
        String key = user.getUniqueId() + ":" + f.name();
        long now = System.currentTimeMillis();
        long left = cooldowns.getOrDefault(key, 0L) - now;
        if (left > 0) {
            user.sendActionBar(Component.text("Poczekaj " + (left + 999) / 1000 + " s", NamedTextColor.RED));
            return;
        }
        if (f == Flavor.TRUSKAWKA || f == Flavor.MIETA || f == Flavor.WINOGRONO || f == Flavor.ARBUZ) {
            int hit = targets(user).size();
            if (hit == 0) {
                user.sendActionBar(Component.text(user.getWorld().getPVP()
                        ? "Brak graczy w zasięgu (survival/adventure)"
                        : "PvP w tym świecie jest wyłączone", NamedTextColor.RED));
                return;
            }
            user.sendMessage(Component.text("Trafieni gracze: " + hit, NamedTextColor.GREEN));
        }
        cooldowns.put(key, now + getConfig().getLong("cooldown-seconds") * 1000);
        setUses(user, e.getHand(), e.getItem(), uses - 1);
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
                .filter(p -> !inZone(p.getLocation()))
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
            case JAGODA -> vanish(user);
            case SAKURA -> sakura(user);
        }
    }

    private void vanish(Player user) {
        UUID id = user.getUniqueId();
        reappear(id);
        Location start = user.getLocation().clone();
        start.setPitch(0);
        start.setYaw(new Random().nextFloat() * 360f);
        ArmorStand copy = user.getWorld().spawn(start, ArmorStand.class, a -> {
            a.setPersistent(false);
            a.setInvulnerable(true);
            a.setGravity(false);
            a.setArms(true);
            a.setBasePlate(false);
            a.customName(Component.text(user.getName()));
            a.setCustomNameVisible(true);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta skull = (SkullMeta) head.getItemMeta();
            skull.setPlayerProfile(user.getPlayerProfile());
            head.setItemMeta(skull);
            EntityEquipment from = user.getEquipment(), to = a.getEquipment();
            ItemStack helmet = from.getHelmet();
            to.setHelmet(helmet == null || helmet.getType().isAir() ? head : helmet.clone());
            if (from.getChestplate() != null) to.setChestplate(from.getChestplate().clone());
            if (from.getLeggings() != null) to.setLeggings(from.getLeggings().clone());
            if (from.getBoots() != null) to.setBoots(from.getBoots().clone());
            to.setItemInMainHand(from.getItemInMainHand().clone());
        });
        clones.put(id, copy);
        getServer().getOnlinePlayers().forEach(v -> { if (!v.equals(user)) v.hidePlayer(this, user); });
        new BukkitRunnable() {
            int ticks = 0;
            float yaw = start.getYaw();
            @Override
            public void run() {
                if (clones.get(id) != copy) { cancel(); return; }
                if (++ticks > 60 || !user.isOnline() || user.isDead() || !copy.isValid()) {
                    reappear(id);
                    cancel();
                    return;
                }
                Location at = copy.getLocation();
                double rad = Math.toRadians(yaw);
                Location next = at.clone().add(-Math.sin(rad) * 0.22, 0, Math.cos(rad) * 0.22);
                if (!next.getBlock().isPassable()) next.add(0, 1, 0);
                else if (next.clone().subtract(0, 0.1, 0).getBlock().isPassable()) next.subtract(0, 0.5, 0);
                if (!next.getBlock().isPassable()) {
                    yaw += 120;
                    return;
                }
                next.setYaw(yaw);
                copy.teleport(next);
                double swing = Math.sin(ticks * 0.6) * 0.7;
                copy.setLeftLegPose(new EulerAngle(swing, 0, 0));
                copy.setRightLegPose(new EulerAngle(-swing, 0, 0));
                copy.setLeftArmPose(new EulerAngle(-swing, 0, 0));
                copy.setRightArmPose(new EulerAngle(swing, 0, 0));
            }
        }.runTaskTimer(this, 1, 1);
    }

    private void reappear(UUID id) {
        ArmorStand copy = clones.remove(id);
        if (copy == null) return;
        copy.remove();
        Player user = getServer().getPlayer(id);
        if (user != null) getServer().getOnlinePlayers().forEach(v -> v.showPlayer(this, user));
    }

    @EventHandler
    public void onManipulate(PlayerArmorStandManipulateEvent e) {
        if (clones.containsValue(e.getRightClicked())) e.setCancelled(true);
    }

    @EventHandler
    public void onCloneDeath(EntityDeathEvent e) {
        if (e.getEntity() instanceof ArmorStand a && clones.containsValue(a)) e.getDrops().clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent e) {
        if (e.getTarget() instanceof Player p && clones.containsKey(p.getUniqueId())) e.setCancelled(true);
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
        if (!block.getType().isAir() || inZone(block.getLocation())) return;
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
        if (e.getEntity() instanceof ArmorStand a && clones.containsValue(a)) {
            e.setCancelled(true);
            return;
        }
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL && e.getEntity() instanceof Player p
                && active(noFall, p)) {
            noFall.remove(p.getUniqueId());
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        removeSlow(e.getPlayer());
        reappear(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        clones.keySet().forEach(id -> {
            Player hidden = getServer().getPlayer(id);
            if (hidden != null) e.getPlayer().hidePlayer(this, hidden);
        });
        String url = getConfig().getString("resource-pack-url", "");
        if (!url.isEmpty()) e.getPlayer().setResourcePack(url);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("wklady")) {
            if (args.length > 0 && args[0].equalsIgnoreCase("cena")) {
                setPrice(sender, args);
            } else if (sender instanceof Player p) {
                openShop(p);
            }
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("strefa")) {
            if (sender instanceof Player p) zoneCommand(p, args);
            return true;
        }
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
        sender.sendMessage(given ? "Dano e-peta." : "Smaki: truskawka, mieta, winogrono, arbuz, cytryna, jagoda, sakura, all");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("wklady")) {
            if (!sender.hasPermission("epet.admin")) return List.of();
            if (args.length == 1) return List.of("cena");
            if (args.length == 2) return java.util.Arrays.stream(Flavor.values()).map(Flavor::id).toList();
            return List.of();
        }
        if (args.length == 1) return List.of("give", "strefa");
        if (args.length == 2 && args[0].equalsIgnoreCase("strefa")) return List.of("pos1", "pos2", "dodaj", "usun", "lista");
        if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            List<String> out = new ArrayList<>();
            for (Flavor f : Flavor.values()) out.add(f.id());
            out.add("all");
            return out.stream().filter(s -> s.startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
        }
        return null;
    }
}

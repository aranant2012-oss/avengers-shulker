package com.example.avengers;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class AvengersPlugin extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    private enum Hero {
        IRONMAN("§c", "Iron Man", Material.RED_SHULKER_BOX, 0xB71C1C,
                Material.BLAZE_ROD, "Repulsor Gauntlet", "Repulsor Blast", "Rocket Boost", 3, 10, 2),
        SPIDERMAN("§9", "Spider-Man", Material.BLUE_SHULKER_BOX, 0x1E3A8A,
                Material.STRING, "Web Shooter", "Web Snare", "Web Swing", 3, 6, 2),
        DOCTORSTRANGE("§5", "Doctor Strange", Material.PURPLE_SHULKER_BOX, 0x7B1FA2,
                Material.HEART_OF_THE_SEA, "Eye of Agamotto", "Mystic Bolt", "Time Freeze", 3, 15, 0),
        HULK("§2", "Hulk", Material.GREEN_SHULKER_BOX, 0x2E7D32,
                Material.NETHERITE_AXE, "Gamma Smasher", "Gamma Smash", "Thunderclap", 4, 12, 4),
        CAPTAINAMERICA("§b", "Captain America", Material.WHITE_SHULKER_BOX, 0x1565C0,
                Material.SHIELD, "Vibranium Shield", "Shield Throw", "Shield Bash", 4, 8, 0),
        SENTRY("§e", "Sentry", Material.YELLOW_SHULKER_BOX, 0xFFD700,
                Material.GOLDEN_SWORD, "Void Blade", "Void Strike", "Void Pulse", 4, 14, 3);

        final String color, title, relicName, a1, a2;
        final Material box, relic;
        final int rgb, cd1, cd2;
        final double bonus;

        Hero(String color, String title, Material box, int rgb, Material relic,
             String relicName, String a1, String a2, int cd1, int cd2, double bonus) {
            this.color = color; this.title = title; this.box = box; this.rgb = rgb;
            this.relic = relic; this.relicName = relicName; this.a1 = a1; this.a2 = a2;
            this.cd1 = cd1; this.cd2 = cd2; this.bonus = bonus;
        }

        String key() { return name().toLowerCase(); }

        static Hero byKey(String k) {
            if (k == null) return null;
            for (Hero h : values()) if (h.key().equals(k.toLowerCase())) return h;
            return null;
        }
    }

    private static final String GUI_TITLE = "Avengers Selector";
    private NamespacedKey boxKey, relicKey, unlockKey, heroKey;
    private final Map<String, Long> cooldowns = new HashMap<>();
    private boolean inAbility = false;

    static Component c(String s) {
        return LegacyComponentSerializer.legacySection().deserialize(s)
                .decoration(TextDecoration.ITALIC, false);
    }

    static String strip(String s) {
        return s.replaceAll("(?i)§[0-9A-FK-OR]", "");
    }

    @Override
    public void onEnable() {
        boxKey = new NamespacedKey(this, "hero_box");
        relicKey = new NamespacedKey(this, "hero_relic");
        unlockKey = new NamespacedKey(this, "unlocked");
        heroKey = new NamespacedKey(this, "active_hero");
        getServer().getPluginManager().registerEvents(this, this);
        PluginCommand cmd = getCommand("avengers");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }
    }

    // ---------- data helpers ----------

    private String tag(ItemStack it, NamespacedKey k) {
        if (it == null || it.getType().isAir() || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(k, PersistentDataType.STRING);
    }

    private Set<String> unlocked(Player p) {
        String s = p.getPersistentDataContainer().get(unlockKey, PersistentDataType.STRING);
        Set<String> set = new HashSet<>();
        if (s != null && !s.isEmpty()) set.addAll(Arrays.asList(s.split(",")));
        return set;
    }

    private void saveUnlocked(Player p, Set<String> set) {
        p.getPersistentDataContainer().set(unlockKey, PersistentDataType.STRING, String.join(",", set));
    }

    private Hero heroOf(Player p) {
        return Hero.byKey(p.getPersistentDataContainer().get(heroKey, PersistentDataType.STRING));
    }

    // ---------- commands ----------

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length == 0) {
            if (!(s instanceof Player p)) {
                s.sendMessage(c("§cOnly players can open the selector."));
                return true;
            }
            openGui(p);
            return true;
        }
        if (a[0].equalsIgnoreCase("give")) {
            if (!s.hasPermission("avengers.give")) {
                s.sendMessage(c("§cYou don't have permission."));
                return true;
            }
            if (a.length < 4) {
                s.sendMessage(c("§cUsage: /avengers give <player> <hero> <amount>"));
                return true;
            }
            Player t = Bukkit.getPlayerExact(a[1]);
            Hero h = Hero.byKey(a[2]);
            if (t == null || h == null) {
                s.sendMessage(c("§cUnknown player or hero."));
                return true;
            }
            int n;
            try {
                n = Math.max(1, Math.min(64, Integer.parseInt(a[3])));
            } catch (NumberFormatException ex) {
                s.sendMessage(c("§cAmount must be a number."));
                return true;
            }
            for (int i = 0; i < n; i++) {
                Map<Integer, ItemStack> left = t.getInventory().addItem(box(h));
                left.values().forEach(x -> t.getWorld().dropItemNaturally(t.getLocation(), x));
            }
            s.sendMessage(c("§aGave " + n + "x " + strip(h.title) + " Box to " + t.getName()));
            t.sendMessage(c("§aYou received " + n + "x " + h.color + h.title + " Box§a!"));
            return true;
        }
        s.sendMessage(c("§cUsage: /avengers or /avengers give <player> <hero> <amount>"));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String alias, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            out.add("give");
        } else if (a[0].equalsIgnoreCase("give")) {
            if (a.length == 2) Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
            else if (a.length == 3) for (Hero h : Hero.values()) out.add(h.key());
            else if (a.length == 4) out.addAll(List.of("1", "5", "10"));
        }
        String last = a[a.length - 1].toLowerCase();
        out.removeIf(x -> !x.toLowerCase().startsWith(last));
        return out;
    }

    // ---------- items ----------

    private ItemStack box(Hero h) {
        ItemStack it = new ItemStack(h.box);
        ItemMeta m = it.getItemMeta();
        m.displayName(c(h.color + "§l" + h.title + " Box"));
        m.lore(List.of(c("§7Right-click to unlock"), c("§7" + strip(h.title))));
        m.getPersistentDataContainer().set(boxKey, PersistentDataType.STRING, h.key());
        it.setItemMeta(m);
        return it;
    }

    private ItemStack relic(Hero h) {
        ItemStack it = new ItemStack(h.relic);
        ItemMeta m = it.getItemMeta();
        m.displayName(c(h.color + "§l" + h.relicName));
        m.lore(List.of(
                c("§eRight-Click: §f" + h.a1 + " §7(" + h.cd1 + "s)"),
                c("§eShift + Right-Click: §f" + h.a2 + " §7(" + h.cd2 + "s)")));
        m.setUnbreakable(true);
        m.getPersistentDataContainer().set(relicKey, PersistentDataType.STRING, h.key());
        it.setItemMeta(m);
        return it;
    }

    private ItemStack armor(Material mat, Hero h) {
        ItemStack it = new ItemStack(mat);
        LeatherArmorMeta lm = (LeatherArmorMeta) it.getItemMeta();
        lm.setColor(Color.fromRGB(h.rgb));
        lm.setUnbreakable(true);
        lm.displayName(c(h.color + "§l" + h.title + " Suit"));
        it.setItemMeta(lm);
        return it;
          }    // ---------- GUI + equip ----------

    private void openGui(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, c("§8" + GUI_TITLE));
        ItemStack pane = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta pm = pane.getItemMeta();
        pm.displayName(Component.text(" "));
        pane.setItemMeta(pm);
        for (int i = 0; i < 27; i++) inv.setItem(i, pane);
        Set<String> un = unlocked(p);
        Hero[] hs = Hero.values();
        for (int i = 0; i < hs.length; i++) {
            Hero h = hs[i];
            boolean ok = un.contains(h.key());
            ItemStack it = new ItemStack(ok ? Material.LIME_CONCRETE : Material.RED_CONCRETE);
            ItemMeta m = it.getItemMeta();
            m.displayName(c((ok ? "§a§l" : "§c§l") + h.title));
            m.lore(ok
                    ? List.of(c("§aUNLOCKED"), c("§7Click to equip"))
                    : List.of(c("§cLOCKED"), c("§7Open a " + h.title + " Shulker Box")));
            it.setItemMeta(m);
            inv.setItem(10 + i, it);
        }
        p.openInventory(inv);
    }

    private void add(List<PotionEffect> l, PotionEffectType t, int amp) {
        l.add(new PotionEffect(t, PotionEffect.INFINITE_DURATION, amp, true, false));
    }

    private List<PotionEffect> effectsFor(Hero h) {
        List<PotionEffect> l = new ArrayList<>();
        switch (h) {
            case IRONMAN -> {
                add(l, PotionEffectType.SPEED, 0);
                add(l, PotionEffectType.RESISTANCE, 0);
                add(l, PotionEffectType.FIRE_RESISTANCE, 0);
            }
            case SPIDERMAN -> {
                add(l, PotionEffectType.SPEED, 1);
                add(l, PotionEffectType.JUMP_BOOST, 2);
            }
            case DOCTORSTRANGE -> {
                add(l, PotionEffectType.NIGHT_VISION, 0);
                add(l, PotionEffectType.SLOW_FALLING, 0);
                add(l, PotionEffectType.HASTE, 1);
            }
            case HULK -> {
                add(l, PotionEffectType.STRENGTH, 1);
                add(l, PotionEffectType.RESISTANCE, 1);
                add(l, PotionEffectType.JUMP_BOOST, 1);
            }
            case CAPTAINAMERICA -> {
                add(l, PotionEffectType.STRENGTH, 0);
                add(l, PotionEffectType.RESISTANCE, 1);
                add(l, PotionEffectType.SPEED, 0);
            }
            case SENTRY -> {
                add(l, PotionEffectType.STRENGTH, 1);
                add(l, PotionEffectType.RESISTANCE, 0);
                add(l, PotionEffectType.REGENERATION, 0);
            }
        }
        return l;
    }

    private void equip(Player p, Hero h) {
        p.getInventory().setHelmet(armor(Material.LEATHER_HELMET, h));
        p.getInventory().setChestplate(armor(Material.LEATHER_CHESTPLATE, h));
        p.getInventory().setLeggings(armor(Material.LEATHER_LEGGINGS, h));
        p.getInventory().setBoots(armor(Material.LEATHER_BOOTS, h));
        for (Hero other : Hero.values())
            for (PotionEffect e : effectsFor(other)) p.removePotionEffect(e.getType());
        for (PotionEffect e : effectsFor(h)) p.addPotionEffect(e);
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && tag(it, relicKey) != null) p.getInventory().remove(it);
        }
        Map<Integer, ItemStack> left = p.getInventory().addItem(relic(h));
        left.values().forEach(x -> p.getWorld().dropItemNaturally(p.getLocation(), x));
        p.getPersistentDataContainer().set(heroKey, PersistentDataType.STRING, h.key());
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        p.sendMessage(c("§aYou are now " + h.color + "§l" + h.title + "§a!"));
    }

    // ---------- events ----------

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        String title = strip(LegacyComponentSerializer.legacySection().serialize(e.getView().title()));
        if (!title.equals(GUI_TITLE)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getRawSlot() >= 27) return;
        int i = e.getRawSlot() - 10;
        if (i < 0 || i >= Hero.values().length) return;
        Hero h = Hero.values()[i];
        if (!unlocked(p).contains(h.key())) {
            p.sendMessage(c("§cLocked! Find a " + h.title + " Shulker Box."));
            return;
        }
        p.closeInventory();
        equip(p, h);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        String title = strip(LegacyComponentSerializer.legacySection().serialize(e.getView().title()));
        if (title.equals(GUI_TITLE)) e.setCancelled(true);
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent e) {
        if (tag(e.getItemInHand(), boxKey) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Action act = e.getAction();
        if (act != Action.RIGHT_CLICK_AIR && act != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack it = e.getItem();
        if (it == null) return;
        Player p = e.getPlayer();

        Hero boxHero = Hero.byKey(tag(it, boxKey));
        if (boxHero != null) {
            e.setCancelled(true);
            Set<String> set = unlocked(p);
            if (set.contains(boxHero.key())) {
                p.sendMessage(c("§eYou already unlocked " + boxHero.color + boxHero.title + "§e."));
                return;
            }
            set.add(boxHero.key());
            saveUnlocked(p, set);
            it.setAmount(it.getAmount() - 1);
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            p.sendMessage(c("§aUnlocked " + boxHero.color + "§l" + boxHero.title + "§a! Use /avengers"));
            return;
        }

        Hero relicHero = Hero.byKey(tag(it, relicKey));
        if (relicHero != null) {
            e.setCancelled(true);
            cast(p, relicHero, p.isSneaking());
        }
    }

    @EventHandler
    public void onFall(EntityDamageEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        if (!(e.getEntity() instanceof Player p)) return;
        Hero h = heroOf(p);
        if (h != null && h.bonus > 0) e.setCancelled(true);
    }

    @EventHandler
    public void onMelee(EntityDamageByEntityEvent e) {
        if (inAbility) return;
        if (e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (!(e.getDamager() instanceof Player p)) return;
        Hero h = heroOf(p);
        if (h != null && h.bonus > 0) e.setDamage(e.getDamage() + h.bonus);
    }

    // ---------- abilities ----------

    private boolean ready(Player p, Hero h, boolean alt) {
        int cd = alt ? h.cd2 : h.cd1;
        String k = p.getUniqueId() + h.key() + (alt ? "2" : "1");
        long now = System.currentTimeMillis();
        Long until = cooldowns.get(k);
        if (until != null && until > now) {
            long left = (until - now) / 1000 + 1;
            p.sendActionBar(c("§c" + (alt ? h.a2 : h.a1) + " ready in " + left + "s"));
            return false;
        }
        cooldowns.put(k, now + cd * 1000L);
        return true;
    }

    private List<LivingEntity> aoe(Player p, Location ctr, double r, double dmg, double kb,
                                   Particle part, Sound snd) {
        ctr.getWorld().spawnParticle(part, ctr, 40, r / 2, 0.5, r / 2, 0.05);
        ctr.getWorld().playSound(ctr, snd, 1f, 1f);
        List<LivingEntity> hit = new ArrayList<>();
        for (Entity en : ctr.getWorld().getNearbyEntities(ctr, r, r, r)) {
            if (en instanceof LivingEntity le && le != p && !(le instanceof ArmorStand)) {
                inAbility = true;
                try {
                    le.damage(dmg, p);
                } finally {
                    inAbility = false;
                }
                if (kb > 0) {
                    Vector v = le.getLocation().toVector().subtract(ctr.toVector()).setY(0);
                    if (v.lengthSquared() < 0.01) v = new Vector(0, 0, 1);
                    le.setVelocity(v.normalize().multiply(kb).setY(0.4));
                }
                hit.add(le);
            }
        }
        return hit;
    }

    private List<LivingEntity> blast(Player p, double range, double r, double dmg, double kb,
                                     Particle part, Sound snd) {
        Location eye = p.getEyeLocation();
        Vector d = eye.getDirection();
        for (int i = 1; i <= range; i++) {
            p.getWorld().spawnParticle(part, eye.clone().add(d.clone().multiply(i)), 6, 0.1, 0.1, 0.1, 0.01);
        }
        return aoe(p, eye.clone().add(d.clone().multiply(range)), r, dmg, kb, part, snd);
    }

    private List<LivingEntity> slam(Player p, double r, double dmg, double kb, Particle part, Sound snd) {
        return aoe(p, p.getLocation(), r, dmg, kb, part, snd);
    }

    private void dash(Player p, double power, double up) {
        Vector d = p.getLocation().getDirection().setY(0);
        if (d.lengthSquared() < 0.01) d = new Vector(0, 0, 1);
        p.setVelocity(d.normalize().multiply(power).setY(up));
    }

    private void fx(List<LivingEntity> l, PotionEffectType t, int ticks, int amp) {
        for (LivingEntity le : l) le.addPotionEffect(new PotionEffect(t, ticks, amp));
    }

    private void cast(Player p, Hero h, boolean alt) {
        if (!ready(p, h, alt)) return;
        p.sendActionBar(c(h.color + "§l" + (alt ? h.a2 : h.a1) + "!"));
        switch (h) {
            case IRONMAN -> {
                if (!alt) {
                    blast(p, 7, 3, 8, 1.2, Particle.FLAME, Sound.ENTITY_GENERIC_EXPLODE);
                } else {
                    p.setVelocity(p.getLocation().getDirection().multiply(1.2).setY(1.2));
                    slam(p, 4, 6, 1.5, Particle.EXPLOSION, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH);
                }
            }
            case SPIDERMAN -> {
                if (!alt) {
                    fx(blast(p, 8, 3, 4, 0.3, Particle.CLOUD, Sound.BLOCK_COBWEB_PLACE),
                            PotionEffectType.SLOWNESS, 80, 3);
                } else {
                    p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 30, 0.5, 0.5, 0.5, 0.05);
                    p.getWorld().playSound(p.getLocation(), Sound.BLOCK_COBWEB_PLACE, 1f, 1.5f);
                    dash(p, 1.6, 0.7);
                }
            }
            case DOCTORSTRANGE -> {
                if (!alt) {
                    blast(p, 10, 3, 7, 0.8, Particle.WITCH, Sound.ENTITY_EVOKER_CAST_SPELL);
                } else {
                    fx(slam(p, 7, 2, 0, Particle.ENCHANT, Sound.ENTITY_ENDERMAN_TELEPORT),
                            PotionEffectType.SLOWNESS, 100, 4);
                }
            }
            case HULK -> {
                if (!alt) {
                    blast(p, 3, 4, 10, 1.5, Particle.SWEEP_ATTACK, Sound.ENTITY_IRON_GOLEM_ATTACK);
                } else {
                    slam(p, 8, 8, 2.0, Particle.EXPLOSION, Sound.ENTITY_LIGHTNING_BOLT_THUNDER);
                }
            }
            case CAPTAINAMERICA -> {
                if (!alt) {
                    blast(p, 9, 2, 8, 1.0, Particle.CRIT, Sound.ITEM_SHIELD_BLOCK);
                } else {
                    blast(p, 2, 3, 7, 2.0, Particle.SWEEP_ATTACK, Sound.ITEM_SHIELD_BLOCK);
                    dash(p, 1.3, 0.2);
                }
            }
            case SENTRY -> {
                if (!alt) {
                    blast(p, 6, 4, 10, 1.0, Particle.END_ROD, Sound.ENTITY_BLAZE_SHOOT);
                } else {
                    fx(slam(p, 8, 12, 2.5, Particle.SOUL_FIRE_FLAME, Sound.ENTITY_WITHER_SHOOT),
                            PotionEffectType.WITHER, 60, 1);
                }
            }
        }
    }
  }

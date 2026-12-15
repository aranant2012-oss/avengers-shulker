package com.example.avengers;

import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;

public class AvengersPlugin extends JavaPlugin implements Listener {

    private NamespacedKey shulkerHeroKey;
    private NamespacedKey weaponHeroKey;

    private final Map<UUID, Set<String>> unlocked = new HashMap<>();
    private final Map<UUID, String> activeHero = new HashMap<>();
    private final Map<String, Long> cooldowns = new HashMap<>();

    private static final List<String> HEROES = Arrays.asList(
            "ironman", "spiderman", "doctorstrange", "hulk", "captainamerica", "sentry"
    );

    @Override
    public void onEnable() {
        this.shulkerHeroKey = new NamespacedKey(this, "shulker_hero");
        this.weaponHeroKey = new NamespacedKey(this, "weapon_hero");
        Bukkit.getPluginManager().registerEvents(this, this);
        getLogger().info("AvengersShulker enabled!");
    }

    private boolean isOnCooldown(UUID uuid, String skill, long cooldownMs) {
        String key = uuid + ":" + skill;
        long now = System.currentTimeMillis();
        Long last = cooldowns.get(key);
        if (last != null && (now - last) < cooldownMs) {
            double left = (cooldownMs - (now - last)) / 1000.0;
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                p.sendMessage(ChatColor.RED + "Cooldown: " + String.format("%.1f", left) + "s");
            }
            return true;
        }
        cooldowns.put(key, now);
        return false;
    }

    public ItemStack createShulkerBox(String hero, int amount) {
        Material mat = switch (hero) {
            case "ironman" -> Material.RED_SHULKER_BOX;
            case "spiderman" -> Material.PINK_SHULKER_BOX;
            case "doctorstrange" -> Material.PURPLE_SHULKER_BOX;
            case "hulk" -> Material.LIME_SHULKER_BOX;
            case "captainamerica" -> Material.BLUE_SHULKER_BOX;
            case "sentry" -> Material.YELLOW_SHULKER_BOX;
            default -> Material.SHULKER_BOX;
        };

        ItemStack box = new ItemStack(mat, Math.max(1, Math.min(64, amount)));
        ItemMeta meta = box.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ChatColor.GOLD + "" + ChatColor.BOLD + formatHeroName(hero) + " Shulker");
            meta.setLore(Arrays.asList(
                    ChatColor.YELLOW + "Right-Click / Tap: Unlock " + formatHeroName(hero),
                    ChatColor.GRAY + "Then use /avengers to transform!"
            ));
            meta.getPersistentDataContainer().set(shulkerHeroKey, PersistentDataType.STRING, hero);
            box.setItemMeta(meta);
        }
        return box;
    }

    private List<String> getHeroControlsLore(String hero) {
        return switch (hero) {
            case "ironman" -> Arrays.asList(
                    ChatColor.GOLD + "=== CONTROLS ===",
                    ChatColor.YELLOW + "Right-Click: " + ChatColor.WHITE + "Repulsor Blast",
                    ChatColor.AQUA + "Shift + Right-Click: " + ChatColor.WHITE + "Jetpack Boost",
                    ChatColor.RED + "Left-Click Hit: " + ChatColor.WHITE + "+2 Bonus DMG"
            );
            case "spiderman" -> Arrays.asList(
                    ChatColor.GOLD + "=== CONTROLS ===",
                    ChatColor.YELLOW + "Right-Click: " + ChatColor.WHITE + "Web Zip Launch",
                    ChatColor.AQUA + "Shift + Right-Click: " + ChatColor.WHITE + "Agility Leap",
                    ChatColor.RED + "Left-Click Hit: " + ChatColor.WHITE + "+1.5 Bonus DMG"
            );
            case "doctorstrange" -> Arrays.asList(
                    ChatColor.GOLD + "=== CONTROLS ===",
                    ChatColor.YELLOW + "Right-Click: " + ChatColor.WHITE + "Mystic Blink",
                    ChatColor.AQUA + "Shift + Right-Click: " + ChatColor.WHITE + "Arcane Shield",
                    ChatColor.RED + "Left-Click Hit: " + ChatColor.WHITE + "+2 Bonus DMG"
            );
            case "hulk" -> Arrays.asList(
                    ChatColor.GOLD + "=== CONTROLS ===",
                    ChatColor.YELLOW + "Right-Click: " + ChatColor.WHITE + "Gamma Slam",
                    ChatColor.AQUA + "Shift + Right-Click: " + ChatColor.WHITE + "Super Jump",
                    ChatColor.RED + "Left-Click Hit: " + ChatColor.WHITE + "+4 Bonus DMG"
            );
            case "captainamerica" -> Arrays.asList(
                    ChatColor.GOLD + "=== CONTROLS ===",
                    ChatColor.YELLOW + "Right-Click: " + ChatColor.WHITE + "Shield Dash",
                    ChatColor.AQUA + "Shift + Right-Click: " + ChatColor.WHITE + "Heroic Guard",
                    ChatColor.RED + "Left-Click Hit: " + ChatColor.WHITE + "+2.5 Bonus DMG"
            );
            case "sentry" -> Arrays.asList(
                    ChatColor.GOLD + "=== CONTROLS ===",
                    ChatColor.YELLOW + "Right-Click: " + ChatColor.WHITE + "Solar Nova",
                    ChatColor.AQUA + "Shift + Right-Click: " + ChatColor.WHITE + "Solar Rush",
                    ChatColor.RED + "Left-Click Hit: " + ChatColor.WHITE + "+5 Bonus DMG"
            );
            default -> Collections.singletonList(ChatColor.GRAY + "Right-Click to use ability.");
        };
    }

    private ItemStack createHeroWeapon(String hero) {
        Material mat = switch (hero) {
            case "ironman" -> Material.BLAZE_ROD;
            case "spiderman" -> Material.COBWEB;
            case "doctorstrange" -> Material.AMETHYST_SHARD;
            case "hulk" -> Material.MACE;
            case "captainamerica" -> Material.SHIELD;
            case "sentry" -> Material.NETHER_STAR;
            default -> Material.STICK;
        };

        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ChatColor.AQUA + "" + ChatColor.BOLD + formatHeroName(hero) + " Relic");
            meta.setLore(getHeroControlsLore(hero));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            meta.getPersistentDataContainer().set(weaponHeroKey, PersistentDataType.STRING, hero);
            item.setItemMeta(meta);
        }
        return item;
    }

    private void equipHeroGear(Player player, String hero) {
        Color color = switch (hero) {
            case "ironman" -> Color.RED;
            case "spiderman" -> Color.MAROON;
            case "doctorstrange" -> Color.PURPLE;
            case "hulk" -> Color.GREEN;
            case "captainamerica" -> Color.NAVY;
            case "sentry" -> Color.YELLOW;
            default -> Color.WHITE;
        };

        player.getInventory().setHelmet(coloredLeather(Material.LEATHER_HELMET, color, hero + " Helmet"));
        player.getInventory().setChestplate(coloredLeather(Material.LEATHER_CHESTPLATE, color, hero + " Suit"));
        player.getInventory().setLeggings(coloredLeather(Material.LEATHER_LEGGINGS, color, hero + " Leggings"));
        player.getInventory().setBoots(coloredLeather(Material.LEATHER_BOOTS, color, hero + " Boots"));

        ItemStack weapon = createHeroWeapon(hero);
        if (!player.getInventory().containsAtLeast(weapon, 1)) {
            player.getInventory().addItem(weapon);
        }

        player.clearActivePotionEffects();
        switch (hero) {
            case "ironman" -> player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, Integer.MAX_VALUE, 0, false, false));
            case "spiderman" -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, Integer.MAX_VALUE, 2, false, false));
                player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, Integer.MAX_VALUE, 2, false, false));
            }
            case "doctorstrange" -> player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, Integer.MAX_VALUE, 0, false, false));
            case "hulk" -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, Integer.MAX_VALUE, 2, false, false));
                player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, Integer.MAX_VALUE, 1, false, false));
                player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, Integer.MAX_VALUE, 2, false, false));
            }
            case "captainamerica" -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, Integer.MAX_VALUE, 1, false, false));
                player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, Integer.MAX_VALUE, 1, false, false));
            }
            case "sentry" -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, Integer.MAX_VALUE, 2, false, false));
                player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, Integer.MAX_VALUE, 2, false, false));
                player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, Integer.MAX_VALUE, 2, false, false));
            }
        }
    }

    private ItemStack coloredLeather(Material mat, Color color, String name) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof org.bukkit.inventory.meta.LeatherArmorMeta lMeta) {
            lMeta.setColor(color);
            lMeta.setDisplayName(ChatColor.GOLD + formatHeroName(name));
            lMeta.setUnbreakable(true);
            item.setItemMeta(lMeta);
        }
        return item;
    }

    private String formatHeroName(String raw) {
        return switch (raw.toLowerCase()) {
            case "ironman" -> "Iron Man";
            case "spiderman" -> "Spider-Man";
            case "doctorstrange" -> "Doctor Strange";
            case "hulk" -> "Hulk";
            case "captainamerica" -> "Captain America";
            case "sentry" -> "Sentry";
            default -> raw;
        };
    }

    private void openGui(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, ChatColor.DARK_RED + "Avengers Selector");
        int[] slots = {10, 11, 12, 14, 15, 16};
        Material[] icons = {
                Material.RED_CONCRETE, Material.COBWEB, Material.AMETHYST_SHARD,
                Material.LIME_CONCRETE, Material.SHIELD, Material.NETHER_STAR
        };

        Set<String> owned = unlocked.getOrDefault(player.getUniqueId(), Collections.emptySet());
        for (int i = 0; i < HEROES.size(); i++) {
            String h = HEROES.get(i);
            ItemStack icon = new ItemStack(icons[i]);
            ItemMeta meta = icon.getItemMeta();
            if (meta != null) {
                boolean has = owned.contains(h);
                meta.setDisplayName((has ? ChatColor.GREEN : ChatColor.RED) + formatHeroName(h));
                List<String> lore = new ArrayList<>();
                lore.add(has ? ChatColor.YELLOW + "Click to transform!" : ChatColor.GRAY + "Unlock via Shulkerbox");
                lore.addAll(getHeroControlsLore(h));
                lore.add(ChatColor.DARK_GRAY + "id:" + h);
                meta.setLore(lore);
                icon.setItemMeta(meta);
            }
            inv.setItem(slots[i], icon);
        }
        player.openInventory(inv);
    }

    @EventHandler
    public void onShulkerInteract(PlayerInteractEvent event) {
        Action act = event.getAction();
        if (act != Action.RIGHT_CLICK_AIR && act != Action.RIGHT_CLICK_BLOCK) return;

        ItemStack item = event.getItem();
        if (item == null || !item.hasItemMeta()) return;

        String hero = item.getItemMeta().getPersistentDataContainer().get(shulkerHeroKey, PersistentDataType.STRING);
        if (hero == null) return;

        event.setCancelled(true);
        Player player = event.getPlayer();
        unlocked.computeIfAbsent(player.getUniqueId(), k -> new HashSet<>()).add(hero);

        if (item.getAmount() > 1) {
            item.setAmount(item.getAmount() - 1);
        } else {
            player.getInventory().setItemInMainHand(null);
        }

        player.playSound(player.getLocation(), Sound.BLOCK_CHEST_OPEN, 1f, 1.2f);
        player.sendMessage(ChatColor.GREEN + "Unlocked " + ChatColor.GOLD + formatHeroName(hero) + ChatColor.GREEN + "! Use /avengers to transform.");
    }

    @EventHandler
    public void onGuiClick(InventoryClickEvent event) {
        if (!event.getView().getTitle().equals(ChatColor.DARK_RED + "Avengers Selector")) return;
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta() || clicked.getItemMeta().getLore() == null) return;

        String hero = null;
        for (String line : clicked.getItemMeta().getLore()) {
            String clean = ChatColor.stripColor(line);
            if (clean.startsWith("id:")) {
                hero = clean.substring(3).trim();
                break;
            }
        }
        if (hero == null) return;

        Set<String> owned = unlocked.getOrDefault(player.getUniqueId(), Collections.emptySet());
        if (!owned.contains(hero)) {
            player.sendMessage(ChatColor.RED + "Pehle " + formatHeroName(hero) + " Shulkerbox unlock karo!");
            player.closeInventory();
            return;
        }

        activeHero.put(player.getUniqueId(), hero);
        equipHeroGear(player, hero);
        player.closeInventory();
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        player.sendMessage(ChatColor.GOLD + "Transformed into " + formatHeroName(hero) + "!");
    }

    @EventHandler
    public void onWeaponUse(PlayerInteractEvent event) {
        Action act = event.getAction();
        if (act != Action.RIGHT_CLICK_AIR && act != Action.RIGHT_CLICK_BLOCK) return;

        ItemStack item = event.getItem();
        if (item == null || !item.hasItemMeta()) return;

        String hero = item.getItemMeta().getPersistentDataContainer().get(weaponHeroKey, PersistentDataType.STRING);
        if (hero == null) return;

        Player p = event.getPlayer();
        if (!hero.equals(activeHero.get(p.getUniqueId()))) {
            p.sendMessage(ChatColor.RED + "Pehle /avengers se " + formatHeroName(hero) + " select karo!");
            return;
        }

        boolean sneak = p.isSneaking();

        switch (hero) {
            case "ironman" -> {
                if (sneak) {
                    if (isOnCooldown(p.getUniqueId(), "iron_boost", 4000)) return;
                    p.setVelocity(p.getLocation().getDirection().multiply(1.5).setY(0.95));
                    p.getWorld().spawnParticle(Particle.FLAME, p.getLocation(), 30, 0.3, 0.3, 0.3, 0.08);
                    p.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1f, 1.4f);
                } else {
                    if (isOnCooldown(p.getUniqueId(), "iron_blast", 3000)) return;
                    p.getWorld().spawnParticle(Particle.FIREWORK, p.getLocation().add(0, 1, 0), 25, 0.4, 0.4, 0.4, 0.12);
                    p.playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1f, 1.2f);
                    damageNearby(p, 5.5, 6.0);
                }
            }
            case "spiderman" -> {
                if (sneak) {
                    if (isOnCooldown(p.getUniqueId(), "spider_leap", 3000)) return;
                    p.setVelocity(new Vector(0, 1.15, 0).add(p.getLocation().getDirection().multiply(0.8)));
                    p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 20, 0.3, 0.3, 0.3, 0.05);
                    p.playSound(p.getLocation(), Sound.ENTITY_SLIME_JUMP, 1f, 1.4f);
                } else {
                    if (isOnCooldown(p.getUniqueId(), "spider_pull", 2200)) return;
                    p.setVelocity(p.getLocation().getDirection().multiply(1.6).setY(0.7));
                    p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 20, 0.3, 0.3, 0.3, 0.04);
                    p.playSound(p.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1f, 1.6f);
                }
            }
            case "doctorstrange" -> {
                if (sneak) {
                    if (isOnCooldown(p.getUniqueId(), "strange_ward", 5000)) return;
                    p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 100, 2, false, false));
                    p.getWorld().spawnParticle(Particle.ENCHANT, p.getLocation().add(0, 1, 0), 35, 0.5, 0.5, 0.5, 0.2);
                    p.playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1f, 1.2f);
                } else {
                    if (isOnCooldown(p.getUniqueId(), "strange_blink", 4000)) return;
                    Location dest = p.getLocation().add(p.getLocation().getDirection().multiply(7.0));
                    if (dest.getBlock().isPassable() && dest.clone().add(0, 1, 0).getBlock().isPassable()) {
                        p.getWorld().spawnParticle(Particle.PORTAL, p.getLocation(), 30, 0.4, 0.8, 0.4, 0.1);
                        p.teleport(dest);
                        p.getWorld().spawnParticle(Particle.PORTAL, p.getLocation(), 30, 0.4, 0.8, 0.4, 0.1);
                        p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
                    } else {
                        p.sendMessage(ChatColor.RED + "Wahan jagah blocked hai!");
                    }
                }
            }
            case "hulk" -> {
                if (sneak) {
                    if (isOnCooldown(p.getUniqueId(), "hulk_jump", 3500)) return;
                    p.setVelocity(p.getLocation().getDirection().multiply(1.1).setY(1.25));
                    p.playSound(p.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 0.8f, 0.8f);
                } else {
                    if (isOnCooldown(p.getUniqueId(), "hulk_slam", 4500)) return;
                    p.getWorld().spawnParticle(Particle.EXPLOSION, p.getLocation(), 2);
                    p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.7f);
                    damageNearby(p, 5.5, 8.0);
                }
            }
            case "captainamerica" -> {
                if (sneak) {
                    if (isOnCooldown(p.getUniqueId(), "cap_guard", 5000)) return;
                    p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 100, 1, false, false));
                    p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 80, 1, false, false));
                    p.playSound(p.getLocation(), Sound.ITEM_SHIELD_BLOCK, 1f, 1.3f);
                } else {
                    if (isOnCooldown(p.getUniqueId(), "cap_dash", 3000)) return;
                    p.setVelocity(p.getLocation().getDirection().multiply(1.7).setY(0.25));
                    p.playSound(p.getLocation(), Sound.ITEM_SHIELD_BLOCK, 1f, 1.0f);
                    damageNearby(p, 4.0, 5.0);
                }
            }
            case "sentry" -> {
                if (sneak) {
                    if (isOnCooldown(p.getUniqueId(), "sentry_rush", 4000)) return;
                    p.setVelocity(p.getLocation().getDirection().multiply(1.9).setY(0.85));
                    p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation(), 30, 0.4, 0.4, 0.4, 0.1);
                    p.playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1f, 1.2f);
                } else {
                    if (isOnCooldown(p.getUniqueId(), "sentry_nova", 5500)) return;
                    p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation(), 45, 0.6, 0.6, 0.6, 0.12);
                    p.playSound(p.getLocation(), Sound.ENTITY_BEACON_ACTIVATE, 1f, 1.4f);
                    damageNearby(p, 6.5, 10.0);
                }
            }
        }
    }

    private void damageNearby(Player source, double radius, double damage) {
        for (Entity e : source.getWorld().getNearbyEntities(source.getLocation(), radius, radius, radius)) {
            if (e instanceof LivingEntity target && !e.getUniqueId().equals(source.getUniqueId())) {
                target.damage(damage, source);
                Vector push = target.getLocation().toVector().subtract(source.getLocation().toVector()).normalize().multiply(0.9).setY(0.4);
                target.setVelocity(push);
            }
        }
    }

    @EventHandler
    public void onFallDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        String hero = activeHero.get(p.getUniqueId());
        if ("hulk".equals(hero) || "spiderman".equals(hero) || "ironman".equals(hero) || "sentry".equals(hero)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onHeroHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker)) return;
        String hero = activeHero.get(attacker.getUniqueId());
        if (hero == null) return;

        double bonus = switch (hero) {
            case "ironman" -> 2.0;
            case "spiderman" -> 1.5;
            case "doctorstrange" -> 2.0;
            case "hulk" -> 4.0;
            case "captainamerica" -> 2.5;
            case "sentry" -> 5.0;
            default -> 0.0;
        };
        event.setDamage(event.getDamage() + bonus);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }

        if (args.length == 0) {
            openGui(player);
            return true;
        }

        if (args.length == 4 && args[0].equalsIgnoreCase("give")) {
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                player.sendMessage(ChatColor.RED + "Player not found!");
                return true;
            }
            String hero = args[2].toLowerCase();
            if (!HEROES.contains(hero)) {
                player.sendMessage(ChatColor.RED + "Valid heroes: " + String.join(", ", HEROES));
                return true;
            }
            int amount;
            try {
                amount = Integer.parseInt(args[3]);
            } catch (NumberFormatException ex) {
                player.sendMessage(ChatColor.RED + "Amount must be a number!");
                return true;
            }

            target.getInventory().addItem(createShulkerBox(hero, amount));
            player.sendMessage(ChatColor.GREEN + "Gave " + amount + "x " + formatHeroName(hero) + " Shulker to " + target.getName());
            return true;
        }

        player.sendMessage(ChatColor.YELLOW + "Use: /avengers ya /avengers give <player> <hero> <amount>");
        return true;
    }
             }

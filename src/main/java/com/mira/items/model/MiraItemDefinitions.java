package com.mira.items.model;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public final class MiraItemDefinitions {
    private static final Map<String, MiraItemDefinition> BY_ID = new LinkedHashMap<>();
    private static final Map<String, MiraItemDefinition> BY_ALIAS = new LinkedHashMap<>();

    static {
        for (String tool : List.of("pickaxe","axe","shovel","hoe","fishing_rod")) {
            String name=java.util.Arrays.stream(tool.split("_")).map(w->Character.toUpperCase(w.charAt(0))+w.substring(1)).collect(java.util.stream.Collectors.joining(" "));
            Material material=tool.equals("fishing_rod")?Material.FISHING_ROD:Material.valueOf("NETHERITE_"+tool.toUpperCase(Locale.ROOT));
            Map<Enchantment,Integer> enchants=tool.equals("fishing_rod")?Map.of(Enchantment.LURE,5,Enchantment.LUCK_OF_THE_SEA,5):Map.of(Enchantment.EFFICIENCY,7);
            register(new MiraItemDefinition("twilight_"+tool,"&5&lTwilight "+name,List.of("twilight_"+tool),List.of("&5&l✦ TWILIGHT COLLECTION"),material,enchants,-1,"TWILIGHT_TOOL"));
        }

        register(new MiraItemDefinition("pyro_axe", "&4Pyro Axe", List.of("pyro", "pyroaxe", "pyro_axe"),
                List.of("&4Run For The Hills", "&f"), Material.NETHERITE_AXE,
                Map.of(Enchantment.SHARPNESS, 5, Enchantment.FIRE_ASPECT, 2), -1, MiraAbility.PYRO.name()));
        register(new MiraItemDefinition("excalibur", "Excalibur", List.of("excalibur"),
                List.of("&6Thy Might Of King Arthur", "&f"), Material.GOLDEN_SWORD,
                Map.of(Enchantment.SHARPNESS, 10, Enchantment.INFINITY, 10), 2, MiraAbility.EXCALIBUR.name()));
        register(new MiraItemDefinition("lochaber_axe", "&aLochaber Axe", List.of("lochaber", "lochaberaxe", "lochaber_axe"),
                List.of("&aCome Closer!", "&f"), Material.DIAMOND_AXE,
                Map.of(Enchantment.SHARPNESS, 10), 5, MiraAbility.LOCHABER.name()));
        register(new MiraItemDefinition("empower", "&1Empower!", List.of("empower", "empower!"),
                List.of("&9Empower Thy Ally!", "&f"), Material.GOAT_HORN,
                Map.of(Enchantment.UNBREAKING, 10), 10, MiraAbility.EMPOWER.name()));

        register(new MiraItemDefinition("dark_rider_helmet", "&0[&4Dark Rider&0] &2Helmet",
                List.of("darkriderhelmet", "dark_rider_helmet", "drhelmet"),
                List.of("&6Dig The Grave"), Material.NETHERITE_HELMET,
                Map.of(), -1, MiraAbility.DARK_RIDER.name()));
        register(new MiraItemDefinition("dark_rider_chestplate", "&0[&4Dark Rider&0] &2Chestplate",
                List.of("darkriderchestplate", "dark_rider_chestplate", "drchestplate"),
                List.of("&6Dig The Grave"), Material.NETHERITE_CHESTPLATE,
                Map.of(), -1, MiraAbility.DARK_RIDER.name()));
        register(new MiraItemDefinition("dark_rider_leggings", "&0[&4Dark Rider&0] &2Leggings",
                List.of("darkriderleggings", "dark_rider_leggings", "drleggings"),
                List.of("&6Dig The Grave"), Material.NETHERITE_LEGGINGS,
                Map.of(), -1, MiraAbility.DARK_RIDER.name()));
        register(new MiraItemDefinition("dark_rider_boots", "&0[&4Dark Rider&0] &2Boots",
                List.of("darkriderboots", "dark_rider_boots", "drboots"),
                List.of("&6Dig The Grave"), Material.NETHERITE_BOOTS,
                Map.of(), -1, MiraAbility.DARK_RIDER.name()));

        register(new MiraItemDefinition("voucher_fix_hand", "&6&lFix Hand Voucher",
                List.of("fixhandvoucher", "fix_hand_voucher", "fixhand"),
                List.of("&7This voucher permanently unlocks &f/fix hand", "&eRight Click to receive"),
                Material.PAPER, Map.of(), -1, "VOUCHER"));
        register(new MiraItemDefinition("voucher_fix_all", "&d&lFix All Voucher",
                List.of("fixallvoucher", "fix_all_voucher", "fixall"),
                List.of("&7This voucher permanently unlocks &f/fix all", "&eRight Click to receive"),
                Material.PAPER, Map.of(), -1, "VOUCHER"));
    }

    private MiraItemDefinitions() { }

    public static synchronized boolean register(MiraItemDefinition definition) {
        if (definition == null || definition.id() == null || definition.id().isBlank()) return false;
        String id = normalizeId(definition.id());
        if (BY_ID.containsKey(id)) return false;
        BY_ID.put(id, definition);
        index(definition);
        return true;
    }

    public static synchronized boolean replace(MiraItemDefinition definition) {
        if (definition == null || definition.id() == null || definition.id().isBlank()) return false;
        unregister(definition.id());
        return register(definition);
    }

    public static synchronized boolean unregister(String id) {
        MiraItemDefinition removed = BY_ID.remove(normalizeId(id));
        if (removed == null) return false;
        rebuildAliases();
        return true;
    }

    private static void index(MiraItemDefinition definition) {
        BY_ALIAS.put(normalize(definition.id()), definition);
        BY_ALIAS.put(normalize(definition.displayName()), definition);
        for (String alias : definition.aliases()) BY_ALIAS.put(normalize(alias), definition);
    }

    private static void rebuildAliases() {
        BY_ALIAS.clear();
        BY_ID.values().forEach(MiraItemDefinitions::index);
    }

    public static Optional<MiraItemDefinition> find(String input) {
        if (input == null) return Optional.empty();
        return Optional.ofNullable(BY_ALIAS.get(normalize(input)));
    }

    public static Optional<MiraItemDefinition> byId(String id) { return Optional.ofNullable(BY_ID.get(normalizeId(id))); }
    public static Collection<MiraItemDefinition> all() { return List.copyOf(BY_ID.values()); }

    private static String normalizeId(String input) {
        return input == null ? "" : input.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_").replaceAll("^_|_$", "");
    }

    public static String normalize(String input) {
        String stripped = input.replaceAll("(?i)&[0-9A-FK-ORX]", "");
        return stripped.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}

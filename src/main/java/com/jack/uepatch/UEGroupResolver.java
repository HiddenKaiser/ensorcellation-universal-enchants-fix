package com.jack.uepatch;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;

import java.util.function.Predicate;

public final class UEGroupResolver {
    private UEGroupResolver() {}

    private static boolean acceptsArrowAmmo(Item item) {
        if (!(item instanceof ProjectileWeaponItem pwi)) return false;

        // Both of these exist on ProjectileWeaponItem; different weapons use different one(s).
        Predicate<ItemStack> all = pwi.getAllSupportedProjectiles();
        if (all != null && all.test(new ItemStack(Items.ARROW))) return true;

        Predicate<ItemStack> held = pwi.getSupportedHeldProjectiles();
        return held != null && held.test(new ItemStack(Items.ARROW));
    }

    private static final Map<String, List<String>> GROUP_TO_TOKENS = Map.ofEntries(
            Map.entry("$minecraft:crossbow", List.of(
                "#minecraft:enchantable/crossbow",
                "#forge:crossbows",
                "minecraft:crossbow"
            )),

            Map.entry("$minecraft:trident", List.of("minecraft:trident")),

            // Common UE groups seen in packs:
            Map.entry("$minecraft:sword_or_axe", List.of("#minecraft:swords", "#minecraft:axes", "$minecraft:bow", "#forge:bows", "minecraft:bow")),
            // For "universal_enchants_axe" we assume it's axes; if UE defines a special tag in your pack,
            // replace this with the correct tag token.
            Map.entry("$minecraft:universal_enchants_axe", List.of("#minecraft:axes")),

            // You can add more mappings as needed:
            // Map.entry("$minecraft:pickaxe", List.of("#minecraft:pickaxes")),
            // Map.entry("$minecraft:shovel", List.of("#minecraft:shovels")),
            // Map.entry("$minecraft:hoe", List.of("#minecraft:hoes"))
            Map.entry("$minecraft:universal_enchants_weapon", List.of("#minecraft:swords", "#minecraft:axes", "$minecraft:bow", "#minecraft:crossbows", "minecraft:trident", "#forge:bows")),
            Map.entry("twilightforest:block_and_chain", List.of("twilightforest:block_and_chain", "$minecraft:bow", "#forge:bows", "minecraft:bow")),
            Map.entry("$minecraft:knife", List.of("#minecraft:knife", "#forge:knives", "$minecraft:bow"))
        );

    public static List<UEJsonRules.ItemMatcher> expandTokenToMatchers(String token) {
        List<UEJsonRules.ItemMatcher> out = new ArrayList<>();

        if (token.equals("$minecraft:bow")) {
            out.add(UEJsonRules.ItemMatcher.predicate("@ammo:arrow", st -> acceptsArrowAmmo(st.getItem())));


            // Optional fallbacks (keep them, they help other weird cases)
            out.addAll(expandTokenToMatchers("#minecraft:enchantable/bow"));
            out.addAll(expandTokenToMatchers("#forge:bows"));
            out.addAll(expandTokenToMatchers("minecraft:bow"));
            return out;
        }
        

        // UE group shorthand
        if (token.startsWith("$")) {
            List<String> mapped = GROUP_TO_TOKENS.get(token);
            if (mapped == null) {
                // Unknown group: ignore (safe), but you’ll see missing coverage as "doesn't work" for some items.
                System.out.println("[UEPriorityPatch] Unknown UE group token: " + token);
                return out;
            }
            for (String t : mapped) out.addAll(expandTokenToMatchers(t));
            return out;
        }

        // Tag token "#namespace:path"
        if (token.startsWith("#")) {
            ResourceLocation tagId = safeRL(token.substring(1));
            if (tagId != null) out.add(UEJsonRules.ItemMatcher.tag(tagId));
            return out;
        }

        // Item token "namespace:item"
        ResourceLocation itemId = safeRL(token);
        if (itemId != null) out.add(UEJsonRules.ItemMatcher.item(itemId));
        return out;
    }

    private static ResourceLocation safeRL(String s) {
        try { return new ResourceLocation(s.trim()); } catch (Exception ignored) { return null; }
    }
}

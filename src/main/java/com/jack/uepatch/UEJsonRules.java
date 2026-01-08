package com.jack.uepatch;

import com.google.gson.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import java.util.function.Predicate;

public final class UEJsonRules {
    private UEJsonRules() {}

    private static final Gson GSON = new GsonBuilder().create();

    // enchantId -> compiled matchers
    private static volatile Map<ResourceLocation, List<ItemMatcher>> ALLOW = Map.of();

    // enchantId -> incompatible enchant ids (optional use)
    private static volatile Map<ResourceLocation, Set<ResourceLocation>> INCOMPAT = Map.of();

    static ItemMatcher predicate(String key, Predicate<ItemStack> pred) {
        return new ItemMatcher() {
            @Override public boolean matches(ItemStack stack) { return pred.test(stack); }
            @Override public String key() { return key; }
        };
    }

    public static void init() {
        try {
            Path configDir = FMLPaths.CONFIGDIR.get();
            Path ueRoot = configDir.resolve("universalenchants");

            if (!Files.exists(ueRoot) || !Files.isDirectory(ueRoot)) {
                System.out.println("[UEPriorityPatch] No config/universalenchants folder found; patch inactive.");
                ALLOW = Map.of();
                INCOMPAT = Map.of();
                return;
            }

            Map<ResourceLocation, List<ItemMatcher>> allow = new HashMap<>();
            Map<ResourceLocation, Set<ResourceLocation>> incompat = new HashMap<>();

            // Walk all .json under config/universalenchants/<namespace>/<path>.json
            try (var stream = Files.walk(ueRoot)) {
                stream.filter(p -> p.toString().endsWith(".json"))
                        .forEach(p -> {
                            // compute enchant id from relative path:
                            // config/universalenchants/minecraft/looting.json => minecraft:looting
                            // config/universalenchants/ensorcellation/vorpal.json => ensorcellation:vorpal
                            ResourceLocation enchId = enchantIdFromPath(ueRoot, p);
                            if (enchId == null) return;

                            try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                                JsonObject obj = JsonParser.parseReader(r).getAsJsonObject();

                                List<ItemMatcher> matchers = new ArrayList<>();
                                JsonArray items = obj.has("items") && obj.get("items").isJsonArray()
                                        ? obj.getAsJsonArray("items") : null;

                                if (items != null) {
                                    for (JsonElement el : items) {
                                        if (!el.isJsonPrimitive()) continue;
                                        String token = el.getAsString().trim();
                                        if (token.isEmpty()) continue;
                                        matchers.addAll(UEGroupResolver.expandTokenToMatchers(token));
                                    }
                                }

                                if (!matchers.isEmpty()) {
                                    allow.put(enchId, compress(matchers));
                                }

                                JsonArray inc = obj.has("incompatible") && obj.get("incompatible").isJsonArray()
                                        ? obj.getAsJsonArray("incompatible") : null;
                                if (inc != null) {
                                    Set<ResourceLocation> set = new HashSet<>();
                                    for (JsonElement el : inc) {
                                        if (!el.isJsonPrimitive()) continue;
                                        ResourceLocation rid = safeRL(el.getAsString());
                                        if (rid != null) set.add(rid);
                                    }
                                    if (!set.isEmpty()) incompat.put(enchId, set);
                                }

                            } catch (Exception e) {
                                System.err.println("[UEPriorityPatch] Failed parsing " + p + ": " + e.getMessage());
                            }
                        });
            }

            ALLOW = Map.copyOf(allow);
            // convert each set to immutable
            Map<ResourceLocation, Set<ResourceLocation>> immIncompat = new HashMap<>();
            for (var e : incompat.entrySet()) immIncompat.put(e.getKey(), Set.copyOf(e.getValue()));
            INCOMPAT = Map.copyOf(immIncompat);

            System.out.println("[UEPriorityPatch] Loaded UE rules: " + ALLOW.size() + " enchant files, "
                    + ALLOW.values().stream().mapToInt(List::size).sum() + " item matchers.");

        } catch (Exception e) {
            System.err.println("[UEPriorityPatch] Failed to load UE rules; patch inactive.");
            e.printStackTrace();
            ALLOW = Map.of();
            INCOMPAT = Map.of();
        }
    }

    public static boolean ueAllows(Enchantment ench, ItemStack stack) {
        if (ench == null || stack == null || stack.isEmpty()) return false;
        ResourceLocation enchId = BuiltInRegistries.ENCHANTMENT.getKey(ench);
        if (enchId == null) return false;

        List<ItemMatcher> ms = ALLOW.get(enchId);
        if (ms == null || ms.isEmpty()) return false;
        for (ItemMatcher m : ms) if (m.matches(stack)) return true;
        return false;
    }

    // Optional use: check if a candidate enchant conflicts with existing enchants on item.
    public static boolean ueIncompatibleWithAny(Enchantment candidate, ItemStack stack) {
        if (candidate == null || stack == null || stack.isEmpty()) return false;
        ResourceLocation candId = BuiltInRegistries.ENCHANTMENT.getKey(candidate);
        if (candId == null) return false;

        Set<ResourceLocation> inc = INCOMPAT.get(candId);
        if (inc == null || inc.isEmpty()) return false;

        // Read existing enchantments on stack
        var existing = net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantments(stack);
        for (Enchantment e : existing.keySet()) {
            ResourceLocation id = BuiltInRegistries.ENCHANTMENT.getKey(e);
            if (id != null && inc.contains(id)) return true;
        }
        return false;
    }

    // ---------- helpers ----------

    private static ResourceLocation enchantIdFromPath(Path root, Path file) {
        try {
            Path rel = root.relativize(file);
            if (rel.getNameCount() < 2) return null;
            String namespace = rel.getName(0).toString();
            String fileName = rel.getFileName().toString();
            if (!fileName.endsWith(".json")) return null;
            String path = fileName.substring(0, fileName.length() - 5);
            return new ResourceLocation(namespace, path);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static ResourceLocation safeRL(String s) {
        try { return new ResourceLocation(s.trim()); } catch (Exception ignored) { return null; }
    }

    // reduce duplicates
    private static List<ItemMatcher> compress(List<ItemMatcher> in) {
        // tag matchers can be duplicated from group expansions; dedupe by key string
        LinkedHashMap<String, ItemMatcher> map = new LinkedHashMap<>();
        for (ItemMatcher m : in) map.put(m.key(), m);
        return List.copyOf(map.values());
    }

    // ---------- matcher model ----------
public interface ItemMatcher {
    boolean matches(ItemStack stack);
    String key();

    static ItemMatcher tag(ResourceLocation tagId) {
        TagKey<Item> tag = TagKey.create(net.minecraft.core.registries.Registries.ITEM, tagId);
        return new ItemMatcher() {
            @Override public boolean matches(ItemStack stack) { return stack.is(tag); }
            @Override public String key() { return "#" + tagId; }
        };
    }

    static ItemMatcher item(ResourceLocation itemId) {
        Item item = BuiltInRegistries.ITEM.get(itemId);
        return new ItemMatcher() {
            @Override public boolean matches(ItemStack stack) { return item != null && stack.is(item); }
            @Override public String key() { return itemId.toString(); }
        };
    }

    static ItemMatcher predicate(String matcherKey, java.util.function.Predicate<ItemStack> pred) {
        return new ItemMatcher() {
            @Override public boolean matches(ItemStack stack) { return pred.test(stack); }
            @Override public String key() { return matcherKey; }
        };
    }
}

}

package com.hbm.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.hbm.Constants;
import com.hbm.inventory.material.ModMaterialTags;
import dev.golem.core.Ids;
import dev.golem.core.dejson.Data;
import dev.golem.core.gametest.GameTests;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * GitHub issue 268: other mods' aluminium is {@code c:dusts/aluminum}, 1.7's {@code dustAluminum}. Each tag of a
 * material the port names differently includes the 1.7 spelling's tag, and every hbm item in it is in that tag too.
 */
public final class Gh268GameTests {

    private Gh268GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function SPELLINGS =
            TESTS.function("gh268_material_tags_share_1_7_ore_spellings", 20, () -> Gh268GameTests::spellings);

    public static void init() {}

    private static final String ITEM_TAGS = "data/c/tags/item/";
    private static final String[][] SPELLINGS_17 = {{"aluminium", "aluminum"}, {"lanthanium", "lanthanum"},
            {"tantalium", "tantalum"}, {"niter", "saltpeter"}, {"rare", "rare_earth"}};

    private static void spellings(GameTestHelper helper) {
        ModMaterialTags.declare();
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (Map.Entry<String, JsonObject> file : Data.files().entrySet()) {
            String path = file.getKey();
            if (!path.startsWith(ITEM_TAGS)) continue;
            String tagPath = path.substring(ITEM_TAGS.length(), path.length() - ".json".length());
            int slash = tagPath.lastIndexOf('/');
            if (slash < 0) continue;
            for (String[] spelling : SPELLINGS_17) {
                if (!tagPath.substring(slash + 1).equals(spelling[0])) continue;
                checked++;
                String other = tagPath.substring(0, slash + 1) + spelling[1];
                if (!includes(file.getValue(), "#c:" + other)) {
                    problems.add("c:" + tagPath + " does not include #c:" + other);
                }
                TagKey<Item> ours = TagKey.create(Registries.ITEM, Ids.of("c", tagPath));
                TagKey<Item> theirs = TagKey.create(Registries.ITEM, Ids.of("c", other));
                for (Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(ours)) {
                    if (!holder.is(theirs)) {
                        problems.add(BuiltInRegistries.ITEM.getKey(holder.value()) + " is in c:" + tagPath + " but not c:" + other);
                    }
                }
            }
        }
        helper.assertTrue(checked >= 30, "only " + checked + " differently spelled material tags were declared");
        helper.assertTrue(problems.isEmpty(), String.join("; ", problems));
        helper.succeed();
    }

    private static boolean includes(JsonObject tag, String member) {
        for (JsonElement value : tag.getAsJsonArray("values")) {
            if (value.isJsonPrimitive() && value.getAsString().equals(member)) return true;
        }
        return false;
    }
}

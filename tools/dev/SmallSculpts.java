package com.xenomorph.client;

import java.util.*;

/** Hands the package-private small models to Bake, in their rest pose. */
public class SmallSculpts {
    public static Map<String, Sculpt> all() {
        Map<String, Sculpt> m = new TreeMap<>(Map.of("facehugger", new SmallModels.Hugger(SmallModels.Hugger.create().bakeRoot()).sculpt, "chestburster", new SmallModels.Burster(SmallModels.Burster.create().bakeRoot()).sculpt, "egg", new SmallModels.Egg(SmallModels.Egg.create().bakeRoot()).sculpt));
        for (var k : com.xenomorph.entity.HunterEntity.Kind.values()) m.put(k.name().toLowerCase(), new HunterModel(HunterModel.create(k).bakeRoot(), k).sculpt);
        return m;
    }
}

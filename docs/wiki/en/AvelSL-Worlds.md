# AvelSL: Worlds

Dimension declarations, and the groups of blocks, items and entities a pack names by game id.

## Dimensions

```avelsl
dimension NETHER = "minecraft:the_nether";
dimension END = "minecraft:the_end";
dimension OTHER = "*";

float ambient() {
    if (NETHER) return 0.5;
    if (END) return 0.3;
    return 0.1;
}
```

A dimension declaration names one or more dimension ids, comma separated, or `*` for every dimension no other declaration names. In code and in `when(...)` it is a `bool`. Each dimension builds its own frame: `if (NETHER)` is folded when the graph of that dimension loads, so a pass with `when(NETHER)` exists only in the Nether graph.

The host also provides the numeric uniform `dimension` (`-1`, `0`, `1` for the three vanilla dimensions). The keyword and the uniform are spelled the same but never clash, because a declaration always begins a top-level line. The declaration is the better choice: it covers modded dimensions and costs nothing in the frame.

Every dimension needs a frame result of its own. If, once the conditions are folded, no pass of a dimension writes the output, the graph of that dimension fails to load: "nothing writes the frame result in minecraft:the_end: mark a target output or write screen.color in a pass".

## Blocks, items and entities

```avelsl
blocks WATER("minecraft:water", "minecraft:flowing_water");
blocks LEAVES("#minecraft:leaves", "minecraft:vine");
blocks UPRIGHT_LOG("minecraft:oak_log[axis=y]", "minecraft:birch_log[axis=y]");
items TORCH("minecraft:torch", "minecraft:soul_torch");
entities UNDEAD("#minecraft:undead");

float sway(ivec2 entity) {
    return entity.x == LEAVES ? 1.0 : 0.0;
}
```

A `blocks`, `items` or `entities` declaration names a group of game ids and is an `int` constant in code, in `when(...)` and in option conditions. Compare it with `==`: the loader picks the number, so a group cannot be a `case` label. Block groups are what `vertex.entity.x` and `blockEntityId` hold, item groups `heldItemId`, `heldItemId2` and `currentRenderedItemId`, entity groups `entityId`. The pack holds no numbers and needs no `block.properties`.

An id is `namespace:path`, `#namespace:path` for a tag, and for blocks also `namespace:path[property=value,...]`, where `|` separates values a property may take (`[axis=x|z]`). An id of a mod that is not installed matches nothing and is not an error. A block, item or entity belongs to one group only: list it twice, in one declaration or in two, and the error names both places. Block ids with properties clash only when the states they take overlap.

Code that does arithmetic on ids (a pack converted from Iris, say, that compares ranges of `block.properties` numbers) fixes the number with `= N` after the list: `blocks GRASS("minecraft:short_grass") = 10004;`. Two groups of one kind cannot share a number, and groups without one take the numbers no group fixes.

Groups are exported and imported like constants. The loader numbers the groups of each kind from 1 in module order (imports first) and declaration order, so every program of the pack sees the same numbers.

See also: [AvelSL](AvelSL.md), [AvelSL: Passes](AvelSL-Passes.md), [AvelSL: Stages](AvelSL-Stages.md), [AvelSL: Uniforms](AvelSL-Uniforms.md)

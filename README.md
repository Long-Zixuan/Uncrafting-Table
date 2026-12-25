![LS](https://cdn.modrinth.com/data/5vV6tCDu/images/0ab34a46d9814be15d35213f5963814f865ed50d.png)
# Uncrafting Table

**English** | [中文](README_zh.md)

Uncrafting Table is a NeoForge mod for Minecraft **1.21.1** that takes crafting recipes apart. Put an item into the uncrafting table to see every crafting recipe that produces it, then uncraft the item back into its ingredients.

![Uncrafting Table](screenshot/img1.png)

## Features

### Uncrafting Table

- New block: **Uncrafting Table** — crafted from 8 iron ingots and 1 crafting table.
- Right-click the block to open its UI: one input slot, a 3×3 grid showing the ingredients of the matching recipe, and your inventory.
- If an item can be made by several recipes, use `<` / `>` to switch between them.
- The status line tells you whether there is no recipe, how many items are needed to uncraft, or how many times the item can be uncrafted.
- Click the ingredient preview (or the uncraft button) to consume the matching amount of input and receive all ingredients. The logic is validated on the server and works in multiplayer.

![Uncrafting Table UI](screenshot/img2.png)

**Crafting the table:** 8 iron ingots around a crafting table.

![Uncrafting Table recipe](screenshot/img3.png)

### Sophisticated Backpacks Upgrade (optional)

If **Sophisticated Backpacks** and **Sophisticated Core** are installed, an **Uncrafting Upgrade** item is also added. Put it into a backpack to get a compact uncrafting table tab — input on top, ingredients below, with paging and hints just like the table.

![Uncrafting Upgrade recipe](screenshot/img4.png)
![Uncrafting Upgrade tab](screenshot/img5.png)
![Uncrafting Upgrade tooltip](screenshot/img6.png)

The upgrade is fully optional: without Sophisticated Backpacks the core mod works as usual.

## Building

```bash
./gradlew :neoforge:build
```

The jar is generated in `neoforge/build/libs/`.

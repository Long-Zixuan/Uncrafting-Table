// Uncrafting Table — Minecraft Bedrock Edition (Script API) port of the LeviLamina mod.
//
// The block itself is a real Bedrock container block:
//   block json -> "minecraft:block_entity": { "container": { "slot_count": 27, "title": "拆解台" } }
//   -> 右键拆解台 = 原生容器交互（和箱子/工作台一样，点一下直接开界面），
//      show_ui_on_interaction 默认 true，所以不会走普通方块交互事件。
//   -> 脚本用 block.getComponent("minecraft:inventory").container 直接读写这 27 个槽。
//
// Layout of the 27 slots (same as the LeviLamina UI):
//   slot 0     = 输入槽
//   slots 1..9 = 3x3 预览
//   slot 10/11 = 上一页 / 下一页（纸片 "<" ">"）
//
// The resource pack turns this chest screen into the LeviLamina UI
// (ui/chest_screen.json swaps $screen_content when $container_title == 拆解台).

import { world, system, ItemStack, BlockVolume } from "@minecraft/server";
import { RECIPES_BY_RESULT } from "./recipes.js";

const TABLE_BLOCK = "uncrafting_table:uncrafting_table_block";

const SLOT_INPUT = 0;
const SLOT_PREVIEW = 1; // 1..9
const SLOT_PREV = 10;
const SLOT_NEXT = 11;
const SLOT_STATUS = 12; // hidden data slot: item name = the status line

const states = new Map(); // block key -> state

// --------------------------------------------------------------------------------------------
// helpers
// --------------------------------------------------------------------------------------------

function getBag(player) {
    try {
        return player.getComponent("minecraft:inventory").container;
    } catch (e) {
        return undefined;
    }
}

function isDamaged(stack) {
    if (!stack) return false;
    try {
        const dur = stack.getComponent("minecraft:durability");
        return !!dur && dur.damage > 0;
    } catch (e) {
        return false;
    }
}

function giveItem(player, typeId, amount) {
    if (!typeId || amount <= 0) return;
    let stack;
    try {
        stack = new ItemStack(typeId, amount);
    } catch (e) {
        return;
    }
    const bag = getBag(player);
    if (bag) {
        try {
            bag.addItem(stack);
            return;
        } catch (e) { /* fallthrough to drop */ }
    }
    try {
        player.dimension.spawnItem(stack, player.location);
    } catch (e) { /* ignore */ }
}

function buttonItem(symbol) {
    const stack = new ItemStack("minecraft:paper", 1);
    stack.nameTag = "§r§l" + symbol;
    return stack;
}

function isButton(stack, symbol) {
    return !!stack && stack.typeId === "minecraft:paper" && stack.nameTag === "§r§l" + symbol;
}

function blockKey(block) {
    return block.dimension.id + "@" + block.location.x + "@" + block.location.y + "@" + block.location.z;
}

function containerOf(block) {
    try {
        const inv = block.getComponent("minecraft:inventory");
        return inv ? inv.container : undefined;
    } catch (e) {
        return undefined;
    }
}

/** The player who is standing next to this block (the one using the screen). */
function nearestPlayer(block) {
    let best;
    let bestDist = 64; // 8 blocks squared
    try {
        for (const p of world.getAllPlayers()) {
            if (p.dimension.id !== block.dimension.id) continue;
            const l = p.location;
            const dx = l.x - (block.location.x + 0.5);
            const dy = l.y - (block.location.y + 0.5);
            const dz = l.z - (block.location.z + 0.5);
            const d = dx * dx + dy * dy + dz * dz;
            if (d < bestDist) { bestDist = d; best = p; }
        }
    } catch (e) { /* ignore */ }
    return best;
}

function stateFor(block) {
    const k = blockKey(block);
    let s = states.get(k);
    if (!s) {
        s = {
            key: k,
            dimId: block.dimension.id,
            x: block.location.x, y: block.location.y, z: block.location.z,
            page: 0,
            inputType: "",
            allRecipes: [],
            recipes: [],
            lastAmount: -1,
            expected: ["", "", "", "", "", "", "", "", ""]
        };
        states.set(k, s);
    }
    return s;
}

// --------------------------------------------------------------------------------------------
// find uncrafting table blocks around players (the block container gives no "open" event)
// --------------------------------------------------------------------------------------------

function scanBlocks() {
    for (const p of world.getAllPlayers()) {
        try {
            const l = p.location;
            const r = 8;
            const volume = new BlockVolume(
                { x: Math.floor(l.x) - r, y: Math.floor(l.y) - r, z: Math.floor(l.z) - r },
                { x: Math.floor(l.x) + r, y: Math.floor(l.y) + r, z: Math.floor(l.z) + r }
            );
            // @minecraft/server 2.x: getBlocks returns a ListBlockVolume (iterable block locations),
            // not a BlockIterator.
            const found = p.dimension.getBlocks(volume, { includeTypes: [TABLE_BLOCK] }, true);
            for (const loc of found.getBlockLocationIterator()) {
                const b = p.dimension.getBlock(loc);
                if (b && b.typeId === TABLE_BLOCK) stateFor(b);
            }
        } catch (e) { /* ignore (unloaded chunk etc.) */ }
    }
}

// --------------------------------------------------------------------------------------------
// preview / page / take logic
// --------------------------------------------------------------------------------------------

function expectedGridOf(s) {
    const rec = s.recipes[s.page];
    if (!rec) return ["", "", "", "", "", "", "", "", ""];
    return rec.g;
}

function renderPreview(s, c) {
    const grid = expectedGridOf(s);
    for (let i = 0; i < 9; i++) {
        s.expected[i] = grid[i] || "";
        const wanted = grid[i] || "";
        const cur = c.getItem(SLOT_PREVIEW + i);
        const curId = cur ? cur.typeId : "";
        if (wanted === "") {
            if (cur) c.setItem(SLOT_PREVIEW + i, undefined);
        } else if (curId !== wanted || cur.amount !== 1) {
            try {
                c.setItem(SLOT_PREVIEW + i, new ItemStack(wanted, 1));
            } catch (e) { /* ignore unknown item */ }
        }
    }
}

function renderButtons(s, c) {
    const multi = s.recipes.length > 1;
    const prev = c.getItem(SLOT_PREV);
    const next = c.getItem(SLOT_NEXT);
    if (multi) {
        if (!isButton(prev, "<")) c.setItem(SLOT_PREV, buttonItem("<"));
        if (!isButton(next, ">")) c.setItem(SLOT_NEXT, buttonItem(">"));
    } else {
        if (prev) c.setItem(SLOT_PREV, undefined);
        if (next) c.setItem(SLOT_NEXT, undefined);
    }
}

function cleanButtons(player) {
    // The page-arrow button quick-moves its marker paper: catch it wherever it lands.
    try {
        const bag = getBag(player);
        if (bag) {
            for (let i = 0; i < bag.size; i++) {
                const st = bag.getItem(i);
                if (st && st.typeId === "minecraft:paper" && (isButton(st, "<") || isButton(st, ">"))) {
                    bag.setItem(i, undefined);
                }
            }
        }
    } catch (e) { /* ignore */ }
    try {
        // ... including the cursor ("carried item") - otherwise a paper "<" stays in the player's hand.
        const cursor = player.getComponent("minecraft:cursor_inventory");
        if (cursor) {
            const it = cursor.item;
            if (it && it.typeId === "minecraft:paper" && (isButton(it, "<") || isButton(it, ">"))) {
                cursor.clear();
            }
        }
    } catch (e) { /* ignore */ }
}

function consumeInput(player, c, input, rec, clickedIndex) {
    if (isDamaged(input)) return false;
    if (input.amount < rec.rc) return false;

    for (let i = 0; i < 9; i++) {
        if (i === clickedIndex) continue;
        const id = rec.g[i];
        if (id) giveItem(player, id, 1);
    }

    if (input.amount <= rec.rc) {
        c.setItem(SLOT_INPUT, undefined);
    } else {
        const rest = input.clone();
        rest.amount = input.amount - rec.rc;
        c.setItem(SLOT_INPUT, rest);
    }
    return true;
}

/** Recipes the current input amount can actually afford (rc <= amount); the rest stay hidden. */
function refreshAffordable(s, c) {
    const input = c.getItem(SLOT_INPUT);
    const amount = input ? input.amount : 0;
    s.lastAmount = amount;
    s.recipes = (s.allRecipes || []).filter(function (r) { return r.rc <= amount; });
    if (s.page >= s.recipes.length) s.page = 0;
}

// --------------------------------------------------------------------------------------------
// per tick synchronisation
// --------------------------------------------------------------------------------------------

function tickState(s) {
    const dim = world.getDimension(s.dimId);
    const block = dim.getBlock({ x: s.x, y: s.y, z: s.z });
    if (!block || block.typeId !== TABLE_BLOCK) {
        states.delete(s.key); // block gone
        return;
    }
    const c = containerOf(block);
    if (!c) return;

    const input = c.getItem(SLOT_INPUT);
    const inputType = input ? input.typeId : "";

    if (inputType !== s.inputType) {
        s.inputType = inputType;
        s.page = 0;
        s.allRecipes = inputType ? (RECIPES_BY_RESULT[inputType] || []) : [];
        s.lastAmount = -1;
        refreshAffordable(s, c);
        renderPreview(s, c);
        renderButtons(s, c);
        updateStatus(s, c);
        return;
    }

    // The input count changed (picked up / put down / after an uncraft): only show recipes
    // that the current amount can afford. Not enough items -> no preview at all.
    const amount = input ? input.amount : 0;
    if (amount !== s.lastAmount) {
        refreshAffordable(s, c);
        renderPreview(s, c);
        renderButtons(s, c);
        updateStatus(s, c);
        return;
    }

    const player = nearestPlayer(block);
    if (player) cleanButtons(player);

    // ---- page buttons (slots 10/11) ----
    if (s.recipes.length > 1) {
        const prev = c.getItem(SLOT_PREV);
        const next = c.getItem(SLOT_NEXT);
        let touched = false;
        if (prev === undefined) {
            s.page = (s.page - 1 + s.recipes.length) % s.recipes.length;
            touched = true;
        } else if (!isButton(prev, "<")) {
            if (player) giveItem(player, prev.typeId, prev.amount); // an item put here by the player: give it back
            touched = true;
        }
        if (next === undefined) {
            s.page = (s.page + 1) % s.recipes.length;
            touched = true;
        } else if (!isButton(next, ">")) {
            if (player) giveItem(player, next.typeId, next.amount);
            touched = true;
        }
        if (touched) {
            if (player) cleanButtons(player);
            renderPreview(s, c);
            renderButtons(s, c);
            updateStatus(s, c);
            return;
        }
    } else {
        for (const slot of [SLOT_PREV, SLOT_NEXT]) {
            const cur = c.getItem(slot);
            if (cur && !isButton(cur, slot === SLOT_PREV ? "<" : ">")) {
                if (player) giveItem(player, cur.typeId, cur.amount);
                c.setItem(slot, undefined);
            }
        }
    }

    // ---- what happened to the 3x3 preview slots? ----
    let taken = -1;
    let foreign = -1;
    for (let i = 0; i < 9; i++) {
        const exp = s.expected[i];
        const cur = c.getItem(SLOT_PREVIEW + i);
        if (exp === "") {
            if (cur) { foreign = i; break; }
        } else if (!cur) {
            taken = i;
            break;
        } else if (cur.typeId !== exp || cur.amount !== 1) {
            foreign = i;
            break;
        }
    }

    if (taken >= 0) {
        if (player) consumeInput(player, c, input, s.recipes[s.page], taken);
        const after = c.getItem(SLOT_INPUT);
        const afterType = after ? after.typeId : "";
        if (afterType !== s.inputType) {
            s.inputType = afterType;
            s.page = 0;
            s.allRecipes = afterType ? (RECIPES_BY_RESULT[afterType] || []) : [];
        }
        refreshAffordable(s, c);
        renderPreview(s, c);
        renderButtons(s, c);
        updateStatus(s, c);
        return;
    }

    if (foreign >= 0) {
        // The player put an item into a preview slot by hand: hand it back, never swallow it.
        const cur = c.getItem(SLOT_PREVIEW + foreign);
        if (player && cur) {
            const exp = s.expected[foreign];
            if (exp !== "" && cur.typeId === exp && cur.amount > 1) {
                giveItem(player, cur.typeId, cur.amount - 1); // only the extra stack on top of the preview item
            } else {
                giveItem(player, cur.typeId, cur.amount);
            }
        }
        renderPreview(s, c);
        updateStatus(s, c);
        return;
    }

    renderPreview(s, c);
    renderButtons(s, c);
    updateStatus(s, c);
}

system.runInterval(() => {
    for (const s of [...states.values()]) {
        try {
            tickState(s);
        } catch (e) {
            console.warn("[uncrafting_table] tick error: " + e);
        }
    }
}, 2);

system.runInterval(() => {
    try { scanBlocks(); } catch (e) { /* ignore */ }
}, 20);

// --------------------------------------------------------------------------------------------
// action bar status text (the "配方 x/y · ..." line)
// --------------------------------------------------------------------------------------------

function statusText(s, c) {
    // Plain English UI text (the JSON UI status label shows this string as-is).
    const input = c.getItem(SLOT_INPUT);
    if (!input) return "Put an item in the input slot";
    if (isDamaged(input)) return "Durability must be full to uncraft";
    if (s.recipes.length === 0) {
        const all = s.allRecipes || [];
        if (all.length > 0) {
            let need = all[0].rc;
            for (const r of all) if (r.rc < need) need = r.rc;
            return `Recipe 1/${all.length} · needs ${need} to uncraft (have ${input.amount})`;
        }
        return "This item has no uncrafting recipe";
    }
    const rec = s.recipes[s.page];
    if (!rec) return "This item has no uncrafting recipe";
    const times = Math.floor(input.amount / rec.rc);
    if (times <= 0) return `Recipe ${s.page + 1}/${s.recipes.length} · needs ${rec.rc} to uncraft (have ${input.amount})`;
    return `Recipe ${s.page + 1}/${s.recipes.length} · can uncraft ${times} times`;
}

function updateStatus(s, c) {
    const text = statusText(s, c);
    if (s.lastStatus === text) return;
    s.lastStatus = text;
    if (!text) {
        c.setItem(SLOT_STATUS, undefined);
        return;
    }
    // hidden data slot 12: the item's (hover) name is what the JSON UI status label reads.
    const st = new ItemStack("minecraft:paper", 1);
    st.nameTag = text;
    c.setItem(SLOT_STATUS, st);
}


// --------------------------------------------------------------------------------------------
// breaking the table: clear the hidden slots first (no stray "<" paper / preview items),
// then drop only the table item + the input item itself.
// --------------------------------------------------------------------------------------------

world.beforeEvents.playerBreakBlock.subscribe((ev) => {
    try {
        if (!ev.block || ev.block.typeId !== TABLE_BLOCK) return;
        ev.cancel = true;
        const block = ev.block;
        system.run(() => breakTable(block));
    } catch (e) { /* ignore */ }
});

function breakTable(block) {
    try {
        const c = containerOf(block);
        let inputStack;
        if (c) {
            inputStack = c.getItem(SLOT_INPUT);
            for (let i = 0; i < 27; i++) c.setItem(i, undefined);
        }
        const loc = { x: block.location.x + 0.5, y: block.location.y + 0.5, z: block.location.z + 0.5 };
        const dim = block.dimension;
        const key = blockKey(block);
        block.setType("minecraft:air");
        states.delete(key);
        dim.spawnItem(new ItemStack("uncrafting_table:uncrafting_table", 1), loc);
        if (inputStack) dim.spawnItem(inputStack, loc);
    } catch (e) {
        console.warn("[uncrafting_table] break error: " + e);
    }
}

console.warn("[uncrafting_table] Uncrafting Table (Bedrock JS) loaded");

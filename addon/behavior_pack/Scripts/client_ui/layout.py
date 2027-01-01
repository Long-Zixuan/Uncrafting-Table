# -*- coding: utf-8 -*-
"""拆解台界面几何。

这里逐行对应 Levi 原版 Client.cpp 中的布局计算，不能随意改动：
    s  = clamp(min(sw / 260, sh / 240), 0.5, 2.5)
    bw = 175 * s, bh = 164 * s
    面板居中；输入槽 (31, 30) 24x24；输出 (104,16) 起 3x3、步长 18；
    背包 9 列、步长 18，主背包 y=83/101/119，快捷栏 y=141。
纯函数，便于不启动游戏做几何一致性测试。
"""

OUTPUT_SLOTS = 9
INVENTORY_SLOTS = 36


def _clamp(value, low, high):
    return max(low, min(high, value))


def rect(x, y, width, height):
    return (float(x), float(y), float(width), float(height))


def compute_layout(screen_width, screen_height):
    sw = float(screen_width)
    sh = float(screen_height)
    s = _clamp(min(sw / 260.0, sh / 240.0), 0.5, 2.5)
    bw = 175.0 * s
    bh = 164.0 * s
    bx = (sw - bw) / 2.0
    by = (sh - bh) / 2.0

    input_rect = rect(bx + 31.0 * s, by + 30.0 * s, 24.0 * s, 24.0 * s)

    outputs = []
    for i in range(OUTPUT_SLOTS):
        col = i % 3
        row = i // 3
        outputs.append(rect(
            bx + (104.0 + float(col) * 18.0) * s,
            by + (16.0 + float(row) * 18.0) * s,
            16.0 * s,
            16.0 * s,
        ))

    inventory = [None] * INVENTORY_SLOTS
    main_y = (83.0, 101.0, 119.0)
    hotbar_y = 141.0
    for slot in range(INVENTORY_SLOTS):
        if slot < 9:
            col = slot
            y = hotbar_y
        else:
            idx = slot - 9
            col = idx % 9
            y = main_y[idx // 9]
        inventory[slot] = rect(
            bx + (8.0 + float(col) * 18.0) * s,
            by + y * s,
            16.0 * s,
            16.0 * s,
        )

    return {
        'screen_width': sw,
        'screen_height': sh,
        'scale': s,
        'panel': rect(bx, by, bw, bh),
        'input': input_rect,
        'outputs': outputs,
        'inventory': inventory,
        'prev': rect(bx + 104.0 * s, by + 70.0 * s, 15.0 * s, 15.0 * s),
        'next': rect(bx + 140.0 * s, by + 70.0 * s, 15.0 * s, 15.0 * s),
        'title_xy': (bx + 8.0 * s, by + 4.0 * s),
        'status_xy': (bx + 8.0 * s, by + 71.0 * s),
    }

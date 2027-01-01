# -*- coding: utf-8 -*-
"""服务端、客户端和界面共用常量。

这里只放纯 Python 常量与中文文案，不导入任何一端专属 API。
网易版不接入 i18n，玩家可见文字只有中文。
"""

import time

try:
    STRING_TYPES = (basestring,)
except NameError:
    STRING_TYPES = (str,)

MOD_NAME = 'UncraftingTable'
MOD_VERSION = '1.2.1'

SERVER_SYSTEM_NAME = 'UncraftingServerSystem'
CLIENT_SYSTEM_NAME = 'UncraftingClientSystem'

UI_REGISTER_NAME = 'UncraftingTableScreen'
UI_CLASS_PATH = 'Scripts.client_ui.Screen.UncraftingScreen'
UI_SCREEN_DEF = 'uncrafting_table.main'

# 事件名只在脚本间使用，不是玩家可见文案。
EVENT_ACTION = 'UT_ScreenAction'
EVENT_OPEN = 'UT_ScreenOpen'
EVENT_UPDATE = 'UT_ScreenUpdate'
EVENT_CLOSE = 'UT_ScreenClose'

# 网易自定义方块注册后，会同时提供可放置、可合成的同名方块物品。
# 复用原物品的 identifier，避免玩家面对两个不同的“拆解台”。
TABLE_BLOCK_ID = 'uncrafting_table:uncrafting_table'
TABLE_ITEM_ID = TABLE_BLOCK_ID
TABLE_NAMESPACE = 'uncrafting_table'

RECIPE_TAG = 'crafting_table'
INPUT_SLOTS = 1
OUTPUT_SLOTS = 9
INVENTORY_SLOTS = 36

# 与 Levi 原版 zh_CN 文案逐字一致，只保留中文。
TEXT_TITLE = u'拆解台'
TEXT_EMPTY_HINT = u'把物品放入输入槽'
TEXT_NO_RECIPE = u'该物品没有可拆解的配方'
TEXT_NEED_MORE = u'配方 {0}/{1} · 需要 {2} 个才能拆解（当前 {3} 个）'
TEXT_CAN_UNCRAFT = u'配方 {0}/{1} · 可拆解 {2} 次'
TEXT_DURABILITY_BLOCKED = u'耐久度未满，无法拆解'

# 背景贴图路径（相对 resource_pack/textures）。
NORMAL_BACKGROUND = 'textures/ui/uncrafting_table'
SPRING_FESTIVAL_BACKGROUND = 'textures/ui/uncrafting_table_spring_festival'

# 未来 10 年春节：每项为（除夕，正月初一）的阳历日期（北京时间）。
# 农历腊月只有 29 天的年份，除夕落在腊月廿九，同样换春节背景。
SPRING_FESTIVAL_DATES = (
    ('2027-02-05', '2027-02-06'),
    ('2028-01-25', '2028-01-26'),
    ('2029-02-12', '2029-02-13'),
    ('2030-02-02', '2030-02-03'),
    ('2031-01-22', '2031-01-23'),
    ('2032-02-10', '2032-02-11'),
    ('2033-01-30', '2033-01-31'),
    ('2034-02-18', '2034-02-19'),
    ('2035-02-07', '2035-02-08'),
    ('2036-01-27', '2036-01-28'),
)


def is_spring_festival(timestamp=None):
    """按北京时间判断是否处于春节（除夕 00:00 至正月初一 24:00）。"""
    try:
        if timestamp is None:
            timestamp = time.time()
        beijing = time.gmtime(float(timestamp) + 8.0 * 3600.0)
        today = '%04d-%02d-%02d' % (beijing.tm_year, beijing.tm_mon, beijing.tm_mday)
        for eve, first_day in SPRING_FESTIVAL_DATES:
            if today == eve or today == first_day:
                return True
    except (TypeError, ValueError, OverflowError, OSError, AttributeError):
        pass
    return False


def text_need_more(page, total, needed, have):
    return TEXT_NEED_MORE.format(page, total, needed, have)


def text_can_uncraft(page, total, times):
    return TEXT_CAN_UNCRAFT.format(page, total, times)

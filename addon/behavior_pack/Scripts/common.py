# -*- coding: utf-8 -*-
"""服务端、客户端和界面共用常量。

这里只放纯 Python 常量与中文文案，不导入任何一端专属 API。
网易版不接入 i18n，玩家可见文字只有中文。
"""

try:
    STRING_TYPES = (basestring,)
except NameError:
    STRING_TYPES = (str,)

MOD_NAME = 'UncraftingTable'
MOD_VERSION = '1.0.8'

# 临时右键诊断，定位后移除。
RIGHT_CLICK_DEBUG_FILE = r'D:\MC_MOD\Uncrafting Table LeviLamina\NetEase\right_click_debug.log'


def trace_right_click(message):
    try:
        import io
        if not isinstance(message, type(u'')):
            message = message.decode('utf-8', 'replace')
        with io.open(RIGHT_CLICK_DEBUG_FILE, 'a', encoding='utf-8') as handle:
            handle.write(message + u'\n')
    except Exception:
        pass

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


def text_need_more(page, total, needed, have):
    return TEXT_NEED_MORE.format(page, total, needed, have)


def text_can_uncraft(page, total, times):
    return TEXT_CAN_UNCRAFT.format(page, total, times)

# -*- coding: utf-8 -*-
"""物品字典与单击规则的纯 Python 实现，不依赖 ModSDK。

所有函数都不修改调用方传入的字典。物品字典同时兼容网易接口返回的
newItemName/newAuxValue 与写入接口常见的 itemName/auxValue 两组字段。
"""

import copy
import json

try:
    STRING_TYPES = (basestring,)
except NameError:
    STRING_TYPES = (str,)


EMPTY_NAMES = ('', 'minecraft:air', 'minecraft:air:0')


def item_name(stack):
    if not isinstance(stack, dict):
        return ''
    for key in ('newItemName', 'itemName', 'name', 'id'):
        value = stack.get(key)
        if isinstance(value, STRING_TYPES) and value not in EMPTY_NAMES:
            return value
    return ''


def item_aux(stack):
    if not isinstance(stack, dict):
        return 0
    for key in ('newAuxValue', 'auxValue'):
        value = stack.get(key)
        if isinstance(value, int) and not isinstance(value, bool):
            return value
    return 0


try:
    INTEGER_TYPES = (int, long)
except NameError:
    INTEGER_TYPES = (int,)


def stack_count(stack):
    if not isinstance(stack, dict):
        return 0
    value = stack.get('count', 0)
    if isinstance(value, bool) or not isinstance(value, INTEGER_TYPES):
        return 0
    return max(0, int(value))


def is_empty(stack):
    return item_name(stack) == '' or stack_count(stack) <= 0


def make_stack(name, count, aux=0):
    # 3.10/3.11 的新接口统一返回 newItemName/newAuxValue；新写入也沿用这一组，
    # 避免新旧字段混用。读取侧仍同时兼容旧字段。
    return {'newItemName': name, 'newAuxValue': int(aux), 'count': int(count)}


def clone_stack(stack, count=None):
    if not isinstance(stack, dict):
        return None
    result = copy.deepcopy(stack)
    if count is not None:
        result['count'] = int(count)
    return result


def _neutral_userdata(data):
    """网易接口返回的“空附魔”包装也视为没有额外数据。"""
    if not data:
        return True
    if not isinstance(data, dict):
        return False
    if set(data.keys()) == set(('__type__', '__value__')):
        if data.get('__type__') == 10:
            return _neutral_userdata(data.get('__value__'))
        return False
    if set(data.keys()) == set(('ench',)):
        value = data.get('ench')
        if value == []:
            return True
        return (
            isinstance(value, dict)
            and set(value.keys()) == set(('__type__', '__value__'))
            and value.get('__type__') == 9
            and value.get('__value__') == []
        )
    return False


def _userdata_key(data):
    if _neutral_userdata(data):
        return ''
    try:
        return json.dumps(data, sort_keys=True, ensure_ascii=True)
    except (TypeError, ValueError):
        return repr(data)


def _remaining_durability(stack):
    if not isinstance(stack, dict):
        return 0
    value = stack.get('durability')
    if isinstance(value, bool) or not isinstance(value, INTEGER_TYPES):
        return 0
    return max(0, int(value))


def same_stack(a, b):
    """判断两叠是否可合并；比较种类、aux、剩余耐久与特殊数据。"""
    if is_empty(a) or is_empty(b):
        return False
    if item_name(a) != item_name(b) or item_aux(a) != item_aux(b):
        return False
    if _remaining_durability(a) != _remaining_durability(b):
        return False
    for key in ('enchantData', 'modEnchantData', 'customTips', 'extraId'):
        if (a.get(key) or None) != (b.get(key) or None):
            return False
    return _userdata_key(a.get('userData')) == _userdata_key(b.get('userData'))


def plain_for_merge(stack):
    """只把没有额外数据的普通物品叠作为自动收纳的合并目标。"""
    if is_empty(stack):
        return False
    if _remaining_durability(stack):
        return False
    for key in ('enchantData', 'modEnchantData', 'customTips', 'extraId'):
        if stack.get(key):
            return False
    return _neutral_userdata(stack.get('userData'))


def click_slot(cursor, slot, right, max_stack_for):
    """Levi 原版 clickSlot 的逐行移植。

    cursor/slot 可以是 None 或物品字典；返回 (新 cursor, 新 slot)。
    max_stack_for(name, aux) 返回该物品最大堆叠数。
    """
    cur = None if is_empty(cursor) else clone_stack(cursor)
    target = None if is_empty(slot) else clone_stack(slot)
    if cur is None and target is None:
        return None, None

    if not right:
        if cur is not None and target is not None and same_stack(cur, target):
            maximum = int(max_stack_for(item_name(target), item_aux(target)) or 64)
            room = maximum - stack_count(target)
            move = min(stack_count(cur), max(0, room))
            if move > 0:
                target['count'] = stack_count(target) + move
                cur['count'] = stack_count(cur) - move
        elif cur is None:
            cur, target = target, None
        elif target is None:
            target, cur = cur, None
        else:
            cur, target = target, cur
    else:
        if cur is None:
            half = (stack_count(target) + 1) // 2
            cur = clone_stack(target, half)
            target['count'] = stack_count(target) - half
        elif target is None:
            target = clone_stack(cur, 1)
            cur['count'] = stack_count(cur) - 1
        elif same_stack(cur, target):
            maximum = int(max_stack_for(item_name(target), item_aux(target)) or 64)
            if stack_count(target) < maximum:
                target['count'] = stack_count(target) + 1
                cur['count'] = stack_count(cur) - 1

    if cur is not None and stack_count(cur) <= 0:
        cur = None
    if target is not None and stack_count(target) <= 0:
        target = None
    return cur, target


def swap_slots(first, second, max_stack_for):
    """触屏版“选中一个槽位，再点另一个槽位”的规则。

    - 不同物品：交换两个槽的内容；
    - 一个为空：把非空物品移动到另一个槽（等价于和空槽互换）；
    - 同类物品：优先合并到第二个点选的槽，超出部分留在第一个槽；
    - 第二次点选的槽已满且同类：保持不变。
    返回 (第一个槽的新内容, 第二个槽的新内容)，不修改传入字典。
    """
    a = None if is_empty(first) else clone_stack(first)
    b = None if is_empty(second) else clone_stack(second)
    if a is None and b is None:
        return None, None
    if a is None or b is None:
        # 和空槽互换：有物品的槽移到空槽中。
        return b, a
    if not same_stack(a, b):
        return b, a
    maximum = int(max_stack_for(item_name(b), item_aux(b)) or 64)
    room = max(0, maximum - stack_count(b))
    move = min(stack_count(a), room)
    if move > 0:
        b['count'] = stack_count(b) + move
        a['count'] = stack_count(a) - move
        if stack_count(a) <= 0:
            a = None
    return a, b

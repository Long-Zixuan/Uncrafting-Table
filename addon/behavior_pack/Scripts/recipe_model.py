# -*- coding: utf-8 -*-
"""把网易 GetRecipesByResult 的配方数据规整为 3x3 可拆解视图。

Levi 原版遍历工作台配方，按 3x3 原料格展示并消耗配方产物数量。
网易接口在不同 SDK 版本会返回 pattern/key、input/output、二维矩阵、
空槽 None 等写法；这里统一处理并保持原料格的行优先顺序。
"""

import json

try:
    STRING_TYPES = (basestring,)
except NameError:
    STRING_TYPES = (str,)

try:
    INTEGER_TYPES = (int, long)
except NameError:
    INTEGER_TYPES = (int,)


EMPTY_NAMES = ('', 'minecraft:air', 'minecraft:air:0')
RECIPE_KINDS = (
    'minecraft:recipe_shaped',
    'minecraft:recipe_shapeless',
    'minecraft:recipe_furnace',
    'minecraft:recipe_brewing_mix',
    'minecraft:recipe_brewing_container',
    'minecraft:recipe_smithing_transform',
)
PROJECTE_TRANSMUTATION_TABLE = 'projecte:transmutation_table'
PROJECTE_PHILOSOPHERS_STONE = 'projecte:philosophers_stone'


def _first_value(mapping, keys):
    """返回第一个真正有值的字段。

    部分 SDK 返回同时带新旧字段，未使用的一组可能是 None/{}。
    不能用 dict.get(key, fallback)，因为 key 存在但值为 None 时不会走 fallback。
    """
    for key in keys:
        value = mapping.get(key)
        if value is None or value == '' or value == [] or value == {}:
            continue
        return value
    return None


def _as_int(value, default=1, low=None, high=None):
    if isinstance(value, bool):
        return default
    if isinstance(value, INTEGER_TYPES):
        result = int(value)
    elif isinstance(value, float) and value == int(value):
        result = int(value)
    else:
        try:
            result = int(value)
        except (TypeError, ValueError):
            return default
    if low is not None and result < low:
        result = low
    if high is not None and result > high:
        result = high
    return result


def _stable_fingerprint(text):
    """纯 Python FNV-1a 稳定摘要。

    不用 hashlib：网易 3.11 的 Python 2.7 运行环境里 hashlib 模块没有 sha1，
    曾导致无 description.identifier 的返回配方在生成内部 id 时被整条丢弃。
    """
    if not isinstance(text, STRING_TYPES):
        text = repr(text)
    value = 1469598103934665603
    for character in text:
        if not isinstance(character, INTEGER_TYPES):
            character = ord(character)
        value ^= character & 0xFF
        value = (value * 1099511628211) & 0xFFFFFFFFFFFFFFFF
    return '%016x' % value


def _full_id(name):
    if not isinstance(name, STRING_TYPES):
        return ''
    name = name.strip()
    if not name:
        return ''
    if ':' not in name:
        name = 'minecraft:' + name
    return name


def _canonical_id(name):
    """去掉旧版附在 id 后面的数字 aux 后缀，仅用于比较产物类型。"""
    name = _full_id(name)
    if name.count(':') > 1:
        prefix, suffix = name.rsplit(':', 1)
        try:
            int(suffix)
            return prefix
        except ValueError:
            pass
    return name


def _empty(value):
    if value is None or value == '' or value == {}:
        return True
    if isinstance(value, dict):
        name = _first_value(value, ('newItemName', 'item', 'id', 'fullItemName', 'itemName'))
        if name is None:
            return True
        if isinstance(name, STRING_TYPES) and name in EMPTY_NAMES:
            return True
    if isinstance(value, STRING_TYPES) and value in EMPTY_NAMES:
        return True
    return False


def _extract_ingredient(value):
    """返回 {'names': [...], 'aux': int, 'count': int}，空槽返回 None。"""
    if _empty(value):
        return None
    if isinstance(value, STRING_TYPES):
        return {'names': [value], 'aux': 0, 'count': 1}
    if not isinstance(value, dict):
        return None
    raw = _first_value(value, ('newItemName', 'item', 'id', 'fullItemName', 'itemName'))
    if raw is None:
        return None
    if isinstance(raw, STRING_TYPES):
        names = [raw]
    elif isinstance(raw, (list, tuple)):
        names = [n for n in raw if isinstance(n, STRING_TYPES)]
    else:
        return None
    names = [n for n in names if n and n not in EMPTY_NAMES]
    if not names:
        return None
    aux = _as_int(_first_value(value, ('newAuxValue', 'data', 'aux', 'auxValue')), 0)
    count = _as_int(_first_value(value, ('count', 'num')), 1, 1)
    return {'names': names, 'aux': aux, 'count': count}


def _typed_name(name):
    """兼容 minecraft:coal:1 这种把 aux 拼在 id 末尾的旧写法。"""
    name = _full_id(name)
    if name.count(':') > 1:
        prefix, suffix = name.rsplit(':', 1)
        try:
            return prefix, int(suffix)
        except ValueError:
            pass
    return name, None


def _resolve_ingredient(value, pick):
    parsed = _extract_ingredient(value)
    if parsed is None:
        return None
    candidates = []
    explicit_aux = parsed['aux']
    for raw_name in parsed['names']:
        name, suffix_aux = _typed_name(raw_name)
        if not name or name in EMPTY_NAMES:
            continue
        aux = explicit_aux if explicit_aux not in (-1, 32767) else 0
        if suffix_aux is not None and explicit_aux == 0:
            aux = suffix_aux
        candidates.append((name, aux))
    if not candidates:
        return None
    chosen = pick(candidates) if pick is not None else candidates[0]
    if not chosen:
        return None
    if isinstance(chosen, (list, tuple)):
        name = chosen[0] if chosen else ''
    else:
        name = chosen
    if not name:
        return None
    return {'type': name, 'count': parsed['count'], 'aux': 0}


def _unwrap(raw):
    if not isinstance(raw, dict):
        return {}, ''
    for candidate in RECIPE_KINDS:
        body = raw.get(candidate)
        if isinstance(body, dict):
            return body, candidate
    return raw, ''


def _recipe_body_parts(body):
    outputs = body.get('result', body.get('output'))
    if isinstance(outputs, (list, tuple)):
        outputs = outputs[0] if outputs else None
    result_name = ''
    result_count = 1
    if isinstance(outputs, STRING_TYPES):
        result_name = _canonical_id(outputs)
    elif isinstance(outputs, dict):
        result_name = _canonical_id(_first_value(outputs, ('newItemName', 'item', 'id', 'itemName')))
        result_count = _as_int(_first_value(outputs, ('count', 'num')), 1, 1)
    return result_name, result_count


def _native_recipe_id(body, raw, index):
    description = body.get('description')
    candidates = []
    if isinstance(description, dict):
        candidates.append(description.get('identifier'))
    candidates.extend([body.get('identifier'), body.get('recipeId')])
    for value in candidates:
        if isinstance(value, STRING_TYPES) and value.strip():
            return value.strip()
    try:
        payload = json.dumps(raw, sort_keys=True, ensure_ascii=True, separators=(',', ':'))
    except (TypeError, ValueError):
        payload = repr(raw)
    digest = _stable_fingerprint(payload)
    return 'uncrafting_table:native_' + digest


def _parse_body(body, kind, pick):
    grid = [None] * 9
    pattern = body.get('pattern')
    key = body.get('key')
    shaped = False

    if isinstance(pattern, STRING_TYPES):
        pattern = [pattern]
    if isinstance(pattern, (list, tuple)) and isinstance(key, dict):
        shaped = True
        for y, line in enumerate(pattern[:3]):
            if not isinstance(line, STRING_TYPES):
                continue
            for x, symbol in enumerate(line[:3]):
                if symbol == ' ':
                    continue
                if symbol not in key:
                    continue
                cell = _resolve_ingredient(key[symbol], pick)
                if cell is not None:
                    grid[y * 3 + x] = cell
    else:
        values = body.get('input')
        if values is None:
            values = body.get('ingredients')
        if not isinstance(values, (list, tuple)):
            values = [values]
        values = list(values)

        # 网易接口的矩阵形式：每一行是 3 个（或更少）原料槽。
        matrix = any(isinstance(v, (list, tuple)) for v in values)
        if matrix:
            flat = []
            for row in values[:3]:
                row_values = list(row) if isinstance(row, (list, tuple)) else [row]
                flat.extend(row_values[:3])
                flat.extend([None] * (3 - len(row_values[:3])))
            values = flat
        kind_lower = str(kind).lower()
        type_lower = str(body.get('type', '')).lower()
        shaped = matrix or ('shaped' in kind_lower and 'shapeless' not in kind_lower) \
            or ('shaped' in type_lower and 'shapeless' not in type_lower) \
            or body.get('isShaped') is True
        if shaped:
            for index, value in enumerate(values[:9]):
                cell = _resolve_ingredient(value, pick)
                if cell is not None:
                    grid[index] = cell
        else:
            position = 0
            for value in values:
                cell = _resolve_ingredient(value, pick)
                if cell is None:
                    continue
                quantity = max(1, _as_int(cell.get('count', 1), 1, 1))
                for unused in range(quantity):
                    if position >= 9:
                        break
                    grid[position] = {'type': cell['type'], 'count': 1, 'aux': 0}
                    position += 1
    return grid


def normalize_recipes(raws, requested_item, pick=None):
    """返回 [{'id','resultCount','grid'}]，grid 恒为 9 个槽位。"""
    # 查询接口已按产物筛选。这里不再因旧/新字段命名差异二次过滤，
    # 否则一个字段名变化就会让整张配方被误判为“无结果”。
    requested = _canonical_id(requested_item)
    result = []
    used_ids = set()
    if not isinstance(raws, (list, tuple)):
        return result
    for index, raw in enumerate(raws):
        if not isinstance(raw, dict):
            continue
        body, kind = _unwrap(raw)
        if not body:
            continue
        output_name, result_count = _recipe_body_parts(body)
        grid = _parse_body(body, kind, pick)
        if requested == PROJECTE_TRANSMUTATION_TABLE:
            for i, cell in enumerate(grid):
                if cell is not None and cell.get('type') == PROJECTE_PHILOSOPHERS_STONE:
                    grid[i] = None
        if not any(cell is not None for cell in grid):
            continue
        recipe_id = _native_recipe_id(body, raw, index)
        if recipe_id in used_ids:
            recipe_id = recipe_id + '#' + str(index)
        used_ids.add(recipe_id)
        result.append({
            'id': recipe_id,
            'resultCount': result_count,
            'grid': grid,
        })
    return result

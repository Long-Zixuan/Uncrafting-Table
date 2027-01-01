# -*- coding: utf-8 -*-
"""拆解台服务端：配方反查、会话状态、背包写入与全部规则校验都在这里。

客户端只能发来“点哪个槽/拆哪张配方/丢几个”的意图；物品类型、配方、
数量、耐久限制、背包容量均由这里校验。单人游戏同样走这套权威流程。
"""

try:
    import mod.server.extraServerApi as serverApi
except ImportError:
    import server.extraServerApi as serverApi

import time

from Scripts.common import (
    MOD_NAME,
    SERVER_SYSTEM_NAME,
    CLIENT_SYSTEM_NAME,
    EVENT_ACTION,
    EVENT_OPEN,
    EVENT_UPDATE,
    EVENT_CLOSE,
    TABLE_BLOCK_ID,
    RECIPE_TAG,
    OUTPUT_SLOTS,
    INVENTORY_SLOTS,
)
from Scripts.recipe_model import normalize_recipes
from Scripts.stack_logic import (
    INTEGER_TYPES,
    is_empty,
    item_name,
    item_aux,
    stack_count,
    make_stack,
    clone_stack,
    same_stack,
    plain_for_merge,
    click_slot,
    swap_slots,
)

ServerSystem = serverApi.GetServerSystemCls()
ENGINE_NAMESPACE = serverApi.GetEngineNamespace()
ENGINE_SYSTEM = serverApi.GetEngineSystemName()

INTERACT_COOLDOWN_SECONDS = 0.4
TICK_SYNC_EVERY = 10  # 20 tick/秒：最多每 0.5 秒刷新一次非自己操作造成的变化。
ITEM_POS_INVENTORY = 0


def _int_or(value, default=0):
    if isinstance(value, bool):
        return default
    if isinstance(value, INTEGER_TYPES):
        return int(value)
    try:
        return int(value)
    except (TypeError, ValueError):
        return default


def _empty_view():
    return {'type': '', 'count': 0, 'aux': 0, 'ratio': -1}


class _Session(object):
    def __init__(self, player_id, session_id):
        self.player_id = player_id
        self.session_id = session_id
        self.input = None
        self.cursor = None
        self.selected = None
        self.recipes = []
        self.last_model = None


class UncraftingServerSystem(ServerSystem):
    def __init__(self, namespace, systemName):
        ServerSystem.__init__(self, namespace, systemName)
        self._sessions = {}
        self._next_session_id = 1
        self._last_interact = {}
        self._place_guard_until = {}
        self._tick = 0
        self._item_info_cache = {}
        self._level_item_comp = None
        self._recipe_comp = None
        self._listeners = []
        self._listen_events()

    # ------------------------------------------------------------------ 事件
    def _listen_events(self):
        self._listen(ENGINE_NAMESPACE, ENGINE_SYSTEM, 'ServerBlockUseEvent', self.OnServerBlockUseEvent)
        self._listen(ENGINE_NAMESPACE, ENGINE_SYSTEM, 'ServerItemUseOnEvent', self.OnServerItemUseOnEvent)
        self._listen(ENGINE_NAMESPACE, ENGINE_SYSTEM, 'ServerEntityTryPlaceBlockEvent', self.OnServerEntityTryPlaceBlockEvent)
        self._listen(ENGINE_NAMESPACE, ENGINE_SYSTEM, 'DelServerPlayerEvent', self.OnDelServerPlayerEvent)
        self._listen(MOD_NAME, CLIENT_SYSTEM_NAME, EVENT_ACTION, self.OnScreenAction)

    def _listen(self, namespace, system, event, callback):
        self.ListenForEvent(namespace, system, event, self, callback)
        self._listeners.append((namespace, system, event, callback))

    def Destroy(self):
        for namespace, system, event, callback in self._listeners:
            try:
                self.UnListenForEvent(namespace, system, event, self, callback)
            except (AttributeError, RuntimeError):
                pass
        self._listeners = []
        for player_id in list(self._sessions.keys()):
            try:
                self._close_session(player_id, notify=False, return_items=True)
            except Exception as error:
                print(u'[拆解台] 关闭会话失败: %s' % repr(error))
        self._sessions = {}

    def Update(self):
        """ServerSystem 基类的每 tick 回调；只在有会话时做低频同步。"""
        self._tick += 1
        if not self._sessions or self._tick % TICK_SYNC_EVERY != 0:
            return
        for player_id in list(self._sessions.keys()):
            try:
                self._sync(player_id)
            except Exception as error:
                print(u'[拆解台] 同步界面失败: %s' % repr(error))

    # ------------------------------------------------------------------ 组件与物品缓存
    def _item_comp(self, player_id):
        return serverApi.GetEngineCompFactory().CreateItem(player_id)

    def _level_item(self):
        if self._level_item_comp is None:
            self._level_item_comp = serverApi.GetEngineCompFactory().CreateItem(serverApi.GetLevelId())
        return self._level_item_comp

    def _recipe_component(self):
        if self._recipe_comp is None:
            self._recipe_comp = serverApi.GetEngineCompFactory().CreateRecipe(serverApi.GetLevelId())
        return self._recipe_comp

    def _item_info(self, name, aux=0):
        if not name:
            return None
        key = (name, _int_or(aux, 0))
        if key not in self._item_info_cache:
            try:
                value = self._level_item().GetItemBasicInfo(name, key[1])
                if not isinstance(value, dict) or not value:
                    value = None
            except (AttributeError, RuntimeError, TypeError, ValueError):
                value = None
            self._item_info_cache[key] = value
        return self._item_info_cache[key]

    def _max_stack(self, name, aux=0):
        info = self._item_info(name, aux) or self._item_info(name, 0)
        if not info:
            return 64
        value = _int_or(info.get('maxStackSize', 64), 64)
        return max(1, min(64, value))

    def _max_durability(self, name):
        info = self._item_info(name, 0) or self._item_info(name, 1)
        if not info:
            return 0
        return max(0, _int_or(info.get('maxDurability', 0), 0))

    def _pick_ingredient(self, candidates):
        fallback = None
        for name, aux in candidates:
            if fallback is None:
                fallback = name
            if self._item_info(name, aux) or self._item_info(name, 0):
                return name
        return fallback

    def _durability_ratio(self, stack):
        """有耐久损耗时返回 0..1 的剩余比例；满耐久或非耐久物品返回 -1。"""
        if is_empty(stack):
            return -1
        name = item_name(stack)
        max_durability = self._max_durability(name)
        if max_durability <= 0:
            return -1
        remaining = stack.get('durability')
        if isinstance(remaining, INTEGER_TYPES) and not isinstance(remaining, bool):
            remaining = int(remaining)
            if 0 < remaining < max_durability:
                return max(0.0, min(1.0, float(remaining) / float(max_durability)))
            return -1
        damage = item_aux(stack)
        if damage > 0:
            remaining = max_durability - damage
            if remaining < max_durability:
                return max(0.0, min(1.0, float(remaining) / float(max_durability)))
        return -1

    def _view_slot(self, stack):
        if is_empty(stack):
            return _empty_view()
        return {
            'type': item_name(stack),
            'count': stack_count(stack),
            'aux': item_aux(stack),
            'ratio': self._durability_ratio(stack),
        }

    def _view_selected(self, token):
        if not token:
            return None
        area, index = token
        return {
            'area': area,
            'index': int(index) if area == 'inv' else 0,
        }

    def _is_durability_blocked(self, stack):
        return self._durability_ratio(stack) >= 0.0

    def _all_items(self, player_id):
        try:
            items = self._item_comp(player_id).GetPlayerAllItems(ITEM_POS_INVENTORY, True)
        except (AttributeError, RuntimeError, TypeError, ValueError) as error:
            print(u'[拆解台] 读取背包失败: %s' % repr(error))
            return [None] * INVENTORY_SLOTS
        if not isinstance(items, (list, tuple)):
            items = []
        result = list(items[:INVENTORY_SLOTS])
        while len(result) < INVENTORY_SLOTS:
            result.append(None)
        return result

    def _set_slots(self, player_id, changes):
        if not changes:
            return True
        try:
            result = self._item_comp(player_id).SetPlayerAllItems(changes)
        except (AttributeError, RuntimeError, TypeError, ValueError) as error:
            print(u'[拆解台] 写入背包失败: %s' % repr(error))
            return False
        if isinstance(result, dict):
            for value in result.values():
                if not value:
                    return False
        return True

    # ------------------------------------------------------------------ 配方
    def _find_recipes(self, input_stack):
        if is_empty(input_stack):
            return []
        name = item_name(input_stack)
        aux = item_aux(input_stack)
        rows = []
        component = self._recipe_component()
        # 与网易官方拆解台示例保持一致，优先使用仅传物品与标签的两参数调用；
        # 某些客户端构建对显式 maxResultNum=-1 的处理不同，因此其余签名只作兼容兜底。
        attempts = [(name, RECIPE_TAG)]
        if aux != 0:
            attempts.append((name, RECIPE_TAG, aux))
        attempts.append((name, RECIPE_TAG, 0))
        attempts.append((name, RECIPE_TAG, 0, -1))
        if aux != 0:
            attempts.append((name, RECIPE_TAG, aux, -1))
        last_error = None
        for call_args in attempts:
            try:
                rows = component.GetRecipesByResult(*call_args)
            except (AttributeError, RuntimeError, TypeError, ValueError) as error:
                last_error = error
                continue
            if rows:
                break
        if not rows and last_error is not None:
            print(u'[拆解台] 查询配方失败: %s' % repr(last_error))
            return []
        if not rows:
            try:
                keys = sorted([str(key) for key in input_stack.keys()])
            except Exception:
                keys = []
            print(u'[拆解台] 未查询到配方: name=%s aux=%s fields=%s' % (
                name, str(aux), ','.join(keys)))
            return []
        try:
            normalized = normalize_recipes(rows, name, self._pick_ingredient)
        except Exception as error:
            print(u'[拆解台] 解析配方失败: %s' % repr(error))
            return []
        if not normalized:
            # 只打印首个样本，便于在网易不同版本出现新返回结构时快速定位。
            try:
                sample = repr(rows[0])
            except Exception:
                sample = u'<无法显示>'
            print(u'[拆解台] 查询到配方但无法识别其格式: %s' % sample[:1200])
        return normalized

    def _recompute_recipes(self, session):
        session.recipes = self._find_recipes(session.input)

    # ------------------------------------------------------------------ 会话与模型
    def _build_model(self, session):
        items = self._all_items(session.player_id)
        inventory = [self._view_slot(items[i]) for i in range(INVENTORY_SLOTS)]
        recipes = []
        for recipe in session.recipes:
            grid = []
            for cell in recipe.get('grid', []):
                if not cell:
                    grid.append(_empty_view())
                else:
                    grid.append({
                        'type': cell.get('type', ''),
                        'count': _int_or(cell.get('count', 1), 1),
                        'aux': 0,
                        'ratio': -1,
                    })
            while len(grid) < OUTPUT_SLOTS:
                grid.append(_empty_view())
            recipes.append({
                'id': recipe.get('id', ''),
                'resultCount': max(1, _int_or(recipe.get('resultCount', 1), 1)),
                'grid': grid[:OUTPUT_SLOTS],
            })
        return {
            'session': session.session_id,
            'input': self._view_slot(session.input),
            'inputBlocked': self._is_durability_blocked(session.input),
            'recipes': recipes,
            'inventory': inventory,
            'cursor': self._view_slot(session.cursor),
            'selected': self._view_selected(session.selected),
        }

    def _sync(self, player_id, open_screen=False):
        session = self._sessions.get(player_id)
        if session is None:
            return
        model = self._build_model(session)
        if open_screen or session.last_model is None:
            session.last_model = model
            self.NotifyToClient(player_id, EVENT_OPEN, model)
        elif model != session.last_model:
            session.last_model = model
            self.NotifyToClient(player_id, EVENT_UPDATE, model)

    def _open(self, player_id):
        session_id = self._next_session_id
        self._next_session_id += 1
        session = _Session(player_id, session_id)
        self._sessions[player_id] = session
        self._sync(player_id, open_screen=True)

    # ------------------------------------------------------------------ 背包移动
    def _click_inventory(self, session, player_id, index, right):
        if index < 0 or index >= INVENTORY_SLOTS:
            return
        items = self._all_items(player_id)
        cursor, slot = click_slot(session.cursor, items[index], right, self._max_stack)
        if not self._set_slots(player_id, {(ITEM_POS_INVENTORY, index): slot}):
            return
        session.cursor = cursor

    def _click_input(self, session, right):
        cursor, slot = click_slot(session.cursor, session.input, right, self._max_stack)
        session.cursor = cursor
        session.input = slot
        self._recompute_recipes(session)

    def _touch_get_slot(self, session, inventory, token):
        area, index = token
        if area == 'input':
            return session.input
        if 0 <= index < len(inventory):
            return inventory[index]
        return None

    def _touch_tap(self, session, player_id, area, index):
        """触屏“点选槽位”交互：先选中，再点另一个槽位交换或合并。"""
        if area == 'input':
            target = ('input', 0)
        elif area == 'inv':
            index = _int_or(index, -1)
            if index < 0 or index >= INVENTORY_SLOTS:
                return
            target = ('inv', index)
        else:
            return
        selected = session.selected
        if selected is None:
            session.selected = target
            return
        if selected == target:
            session.selected = None
            return
        inventory = self._all_items(player_id)
        first = self._touch_get_slot(session, inventory, selected)
        second = self._touch_get_slot(session, inventory, target)
        new_first, new_second = swap_slots(first, second, self._max_stack)
        changes = {}
        if selected[0] == 'inv':
            changes[(ITEM_POS_INVENTORY, selected[1])] = new_first
        if target[0] == 'inv':
            changes[(ITEM_POS_INVENTORY, target[1])] = new_second
        if changes and not self._set_slots(player_id, changes):
            return
        if selected[0] == 'input':
            session.input = new_first
        if target[0] == 'input':
            session.input = new_second
        session.selected = None
        self._recompute_recipes(session)

    def _player_drop_position(self, player_id):
        factory = serverApi.GetEngineCompFactory()
        pos = factory.CreatePos(player_id).GetFootPos()
        dimension = factory.CreateDimension(player_id).GetEntityDimensionId()
        if not isinstance(pos, (list, tuple)) or len(pos) < 3:
            return None, None
        return dimension, (float(pos[0]), float(pos[1]), float(pos[2]))

    def _drop_stack(self, player_id, stack):
        if is_empty(stack):
            return True
        try:
            dimension, pos = self._player_drop_position(player_id)
            if dimension is None or pos is None:
                return False
            result = self._item_comp(player_id).SpawnItemToLevel(stack, dimension, pos)
            # SDK 文档声明返回 bool；部分旧构建成功时返回 None，不要把成功误判为失败。
            return result is not False
        except (AttributeError, RuntimeError, TypeError, ValueError) as error:
            print(u'[拆解台] 丢弃物品失败: %s' % repr(error))
            return False

    def _drop_cursor(self, session, player_id, count):
        if is_empty(session.cursor):
            return
        held = stack_count(session.cursor)
        drop_count = held if count <= 0 else min(held, count)
        if drop_count <= 0:
            return
        dropped = clone_stack(session.cursor, drop_count)
        if not self._drop_stack(player_id, dropped):
            return
        left = held - drop_count
        if left <= 0:
            session.cursor = None
        else:
            session.cursor = clone_stack(session.cursor, left)

    def _give_items(self, player_id, stacks):
        """把新产物发放到玩家背包；放不下的部分按原版落在地上。"""
        if not stacks:
            return True
        inventory = self._all_items(player_id)
        changes = {}
        leftovers = []
        for source in stacks:
            if is_empty(source):
                continue
            stack = clone_stack(source)
            remaining = stack_count(stack)
            name = item_name(stack)
            aux = item_aux(stack)
            maximum = self._max_stack(name, aux)
            # 1) 先并入同类、同耐久、无额外数据的已有普通物品叠。
            for i in range(INVENTORY_SLOTS):
                if remaining <= 0:
                    break
                existing = inventory[i]
                if is_empty(existing) or not plain_for_merge(existing):
                    continue
                if not same_stack(stack, existing):
                    continue
                room = maximum - stack_count(existing)
                if room <= 0:
                    continue
                move = min(room, remaining)
                updated = clone_stack(existing, stack_count(existing) + move)
                inventory[i] = updated
                changes[(ITEM_POS_INVENTORY, i)] = updated
                remaining -= move
            # 2) 再放进空槽。
            for i in range(INVENTORY_SLOTS):
                if remaining <= 0:
                    break
                if not is_empty(inventory[i]):
                    continue
                move = min(maximum, remaining)
                added = clone_stack(stack, move)
                inventory[i] = added
                changes[(ITEM_POS_INVENTORY, i)] = added
                remaining -= move
            if remaining > 0:
                leftovers.append(clone_stack(stack, remaining))
        if changes and not self._set_slots(player_id, changes):
            return False
        for stack in leftovers:
            if not self._drop_stack(player_id, stack):
                # 极少数情况下 GetFootPos 暂时取不到；再尝试接口自身的收纳/掉落语义。
                try:
                    self._item_comp(player_id).SpawnItemToPlayerInv(stack, player_id)
                except (AttributeError, RuntimeError, TypeError, ValueError) as error:
                    print(u'[拆解台] 溢出物品发放失败: %s' % repr(error))
        return True

    # ------------------------------------------------------------------ 玩家动作
    def OnScreenAction(self, args):
        if not isinstance(args, dict):
            return
        player_id = args.get('__id__')
        session = self._sessions.get(player_id)
        if session is None:
            return
        if _int_or(args.get('session', -1), -1) != session.session_id:
            return
        action = args.get('action', '')
        right = args.get('button', '') == 'right'
        try:
            if action == 'click':
                session.selected = None
                area = args.get('area', '')
                if area == 'inv':
                    self._click_inventory(session, player_id, _int_or(args.get('index', -1), -1), right)
                elif area == 'input':
                    self._click_input(session, right)
                self._sync(player_id)
            elif action == 'drop':
                session.selected = None
                self._drop_cursor(session, player_id, _int_or(args.get('count', -1), -1))
                self._sync(player_id)
            elif action == 'take_output':
                session.selected = None
                self._take_output(session, player_id, args.get('recipe', ''))
                self._sync(player_id)
            elif action == 'touch_tap':
                self._touch_tap(session, player_id, args.get('area', ''), args.get('index', -1))
                self._sync(player_id)
            elif action == 'touch_cancel':
                session.selected = None
                self._sync(player_id)
            elif action == 'close':
                self._close_session(player_id, notify=True, return_items=True)
            else:
                return
        except Exception as error:
            print(u'[拆解台] 处理界面动作失败: %s' % repr(error))

    def _take_output(self, session, player_id, recipe_id):
        recipe = None
        for candidate in session.recipes:
            if candidate.get('id') == recipe_id:
                recipe = candidate
                break
        if recipe is None or is_empty(session.input):
            return
        if self._is_durability_blocked(session.input):
            return
        need = max(1, _int_or(recipe.get('resultCount', 1), 1))
        if stack_count(session.input) < need:
            return
        stacks = []
        for cell in recipe.get('grid', []):
            if cell and cell.get('type') and _int_or(cell.get('count', 0), 0) > 0:
                stacks.append(make_stack(cell['type'], _int_or(cell['count'], 1), 0))
        if not self._give_items(player_id, stacks):
            return
        left = stack_count(session.input) - need
        if left <= 0:
            session.input = None
        else:
            session.input = clone_stack(session.input, left)
        self._recompute_recipes(session)

    def _close_session(self, player_id, notify=True, return_items=True):
        session = self._sessions.pop(player_id, None)
        self._last_interact[player_id] = time.time()
        if session is None:
            return
        if return_items:
            stacks = []
            if not is_empty(session.input):
                stacks.append(clone_stack(session.input))
            if not is_empty(session.cursor):
                stacks.append(clone_stack(session.cursor))
            if stacks:
                self._give_items(player_id, stacks)
        if notify:
            try:
                self.NotifyToClient(player_id, EVENT_CLOSE, {'session': session.session_id})
            except (AttributeError, RuntimeError):
                pass

    # ------------------------------------------------------------------ 方块交互
    def _is_sneaking(self, player_id):
        try:
            return bool(serverApi.GetEngineCompFactory().CreatePlayer(player_id).isSneaking())
        except (AttributeError, RuntimeError, TypeError, ValueError):
            return False

    def OnServerBlockUseEvent(self, args):
        if not isinstance(args, dict) or args.get('blockName') != TABLE_BLOCK_ID:
            return
        player_id = args.get('playerId')
        if not player_id:
            return
        # 潜行时不拦截，行为与原版及 Levi 模组一致。
        if self._is_sneaking(player_id):
            return
        # 这一帧同时还可能尝试放置手里的方块；ServerItemUseOnEvent 会先取消
        # 使用，这里再记录一个很短的窗口，给 ServerEntityTryPlaceBlockEvent 兜底。
        self._place_guard_until[player_id] = time.time() + 0.6
        try:
            args['cancel'] = True
        except (TypeError, AttributeError):
            pass
        now = time.time()
        if now - self._last_interact.get(player_id, -999999.0) < INTERACT_COOLDOWN_SECONDS:
            return
        self._last_interact[player_id] = now
        if player_id in self._sessions:
            return
        self._open(player_id)

    def OnServerItemUseOnEvent(self, args):
        """右键拆解台时取消“使用/放置手中物品”，潜行时放行以允许照常放置。"""
        if not isinstance(args, dict):
            return
        player_id = args.get('entityId', args.get('playerId'))
        if not player_id or self._is_sneaking(player_id):
            return
        block_name = args.get('blockName')
        if block_name != TABLE_BLOCK_ID:
            # 个别版本事件字段可能缺失；与网易自定义熔炉示例一样，用实际方块查询兜底。
            try:
                x, y, z = args.get('x'), args.get('y'), args.get('z')
                if x is None or y is None or z is None:
                    return
                block_comp = serverApi.GetEngineCompFactory().CreateBlockInfo(player_id)
                try:
                    block = block_comp.GetBlockNew((int(x), int(y), int(z)), args.get('dimensionId'))
                except TypeError:
                    block = block_comp.GetBlockNew((int(x), int(y), int(z)))
                block_name = block.get('name') if isinstance(block, dict) else None
            except (AttributeError, RuntimeError, TypeError, ValueError):
                return
        if block_name != TABLE_BLOCK_ID:
            return
        args['ret'] = True
        self._place_guard_until[player_id] = time.time() + 0.6

    def OnServerEntityTryPlaceBlockEvent(self, args):
        """某些特殊方块不走物品使用事件；仍在拆解台交互窗口内时直接取消放置。"""
        if not isinstance(args, dict):
            return
        player_id = args.get('entityId', args.get('playerId'))
        if not player_id or self._is_sneaking(player_id):
            return
        now = time.time()
        until = self._place_guard_until.get(player_id, 0.0)
        if until >= now or player_id in self._sessions:
            args['cancel'] = True
            return
        if until and until < now:
            self._place_guard_until.pop(player_id, None)

    def OnDelServerPlayerEvent(self, args):
        if not isinstance(args, dict):
            return
        player_id = args.get('playerId', args.get('id'))
        if player_id is None:
            return
        try:
            self._close_session(player_id, notify=False, return_items=True)
        except Exception as error:
            self._sessions.pop(player_id, None)
            print(u'[拆解台] 离线返还失败: %s' % repr(error))
        self._last_interact.pop(player_id, None)
        self._place_guard_until.pop(player_id, None)

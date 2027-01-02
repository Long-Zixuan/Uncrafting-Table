# -*- coding: utf-8 -*-
"""拆解台界面：按原版坐标渲染模型，并把点击意图交给 ClientSystem。

界面不直接改背包、不本地计算配方；画面数据与拆解结果都以服务端为准。
"""

import math
import time

try:
    import mod.client.extraClientApi as clientApi
except ImportError:
    import client.extraClientApi as clientApi

from Scripts.common import (
    CLIENT_SYSTEM_NAME,
    MOD_NAME,
    OUTPUT_SLOTS,
    INVENTORY_SLOTS,
    TEXT_TITLE,
    TEXT_EMPTY_HINT,
    TEXT_NO_RECIPE,
    TEXT_DURABILITY_BLOCKED,
    text_need_more,
    text_can_uncraft,
    NORMAL_BACKGROUND,
    SPRING_FESTIVAL_BACKGROUND,
    is_spring_festival,
)
from Scripts.client_ui.layout import compute_layout, rect

ScreenNode = clientApi.GetScreenNodeCls()
ViewBinder = clientApi.GetViewBinderCls()

TEXT_COLOR = (0.298, 0.298, 0.298)
COUNT_COLOR = (1.0, 1.0, 1.0)
WARN_COLOR = (0.82, 0.12, 0.12)
FESTIVAL_TITLE_COLOR = (1.0, 0.88, 0.52)
FESTIVAL_TEXT_COLOR = (1.0, 0.93, 0.72)
FESTIVAL_WARN_COLOR = (1.0, 0.76, 0.26)
TOUCH_FLY_DURATION = 0.34

try:
    _TEXT_TYPE = unicode

    def _native_text(value):
        return value.encode('utf-8') if isinstance(value, _TEXT_TYPE) else value
except NameError:
    def _native_text(value):
        return value


def _empty_view():
    return {'type': '', 'count': 0, 'aux': 0, 'ratio': -1}


def _line_height(font_scale):
    # Levi 原版 drawText 的矩形高度：9 * 字体缩放 + 2。
    return 9.0 * font_scale + 2.0


class UncraftingScreen(ScreenNode):
    def __init__(self, namespace, name, param):
        ScreenNode.__init__(self, namespace, name, param)
        param = param or {}
        self.system = param.get('system') or clientApi.GetSystem(MOD_NAME, CLIENT_SYSTEM_NAME)
        self.model = None
        self.page = 0
        self._created = False
        self._controls = {}
        self._icon_state = {}
        self._icon_visible = {}
        self._geometry = None
        self._cursor_x = 0.0
        self._cursor_y = 0.0
        self._motion_comp = None
        self._has_pointer = False
        self._last_pointer_key = None
        self._mouse_hover_button = None
        self._festival_bg_applied = None
        self._next_festival_check = 0.0
        self._pending_touch_tap = None
        self._fly_animations = []

    # ------------------------------------------------------------------ 生命周期
    @ViewBinder.binding(ViewBinder.BF_ButtonClickUp, '#ut_close')
    def OnMenuCancel(self, args):
        # 与参考屏幕相同的全局取消绑定：ESC、手机返回键及
        # button.menu_inventory_cancel 都会走到这里。
        if self.system is not None:
            if hasattr(self.system, 'RequestClose'):
                self.system.RequestClose()
            else:
                self._request({'action': 'close'})

    @ViewBinder.binding(ViewBinder.BF_ButtonClickDown, '#ut_secondary')
    def OnSecondaryButtonDown(self, args):
        # 走原版容器槽位的同一套 UI 按钮映射：button.menu_secondary_select。
        # 它不依赖全局 RightClickBeforeClientEvent，UI 打开时也能收到。
        if self.system is not None:
            self.system.OnSecondaryButtonDown()

    @ViewBinder.binding(ViewBinder.BF_ButtonClickUp, '#ut_secondary')
    def OnSecondaryButtonUp(self, args):
        if self.system is not None:
            self.system.OnSecondaryButtonUp()

    def Create(self):
        self._created = True
        self._pending_touch_tap = None
        self._fly_animations = []
        self._bind_controls()
        self._control('title').asLabel().SetText(_native_text(TEXT_TITLE))
        self.Relayout()
        self._refresh_background()

    def Destroy(self):
        self._created = False
        self._pending_touch_tap = None
        self._fly_animations = []
        self._controls = {}
        self._icon_state = {}
        self._festival_bg_applied = None
        self._next_festival_check = 0.0

    def ApplyModel(self, model):
        old_model = self.model
        pending = self._pending_touch_tap
        self._pending_touch_tap = None
        self.model = model
        if (
            pending is not None
            and old_model is not None
            and self._touch_enabled()
            and not model.get('selected')
            and old_model.get('session') == model.get('session')
        ):
            try:
                self._start_touch_fly(old_model, model, pending)
            except (AttributeError, RuntimeError, TypeError, ValueError, IndexError):
                pass
        if self._created:
            self._render_model()

    # ------------------------------------------------------------------ 控件访问
    def _control(self, name):
        if name not in self._controls:
            control = self.GetBaseUIControl('/root/' + name)
            if control is None:
                control = self.GetBaseUIControl('/' + name)
            self._controls[name] = control
        return self._controls[name]

    def _bind_controls(self):
        button_names = ['background', 'btn_prev', 'btn_next', 'btn_input']
        button_names += ['btn_out_' + str(i) for i in range(OUTPUT_SLOTS)]
        button_names += ['btn_inv_' + str(i) for i in range(INVENTORY_SLOTS)]
        for name in button_names:
            button = self._control(name).asButton()
            button.AddTouchEventParams({'isSwallow': True})
            button.SetButtonTouchUpCallback(self._on_button)
            button.SetButtonTouchDownCallback(self._on_button_down)
            # 悬浮回调只会由真实鼠标触发（F11 的模拟鼠标不会触发），
            # 用它识别键鼠输入并切回键鼠交互。
            button.AddHoverEventParams()
            button.SetButtonHoverInCallback(self._on_hover_in)
            button.SetButtonHoverOutCallback(self._on_hover_out)

    # ------------------------------------------------------------------ 布局
    def Relayout(self):
        if not self._created:
            return
        if self._fly_animations:
            self._clear_fly_animations()
        control = self.GetBaseUIControl('/root')
        size = control.GetSize() if control is not None else None
        if not size or len(size) < 2:
            return
        width = float(size[0])
        height = float(size[1])
        if width <= 0.0 or height <= 0.0:
            return
        geo = compute_layout(width, height)
        self._geometry = geo
        self._layout_static(geo)
        self._render_model()

    def _layout_static(self, geo):
        s = geo['scale']
        panel = geo['panel']
        self._place('panel_bg', panel)

        title_x, title_y = geo['title_xy']
        self._control('title').SetPosition((title_x, title_y))
        self._control('title').SetSize((max(1.0, panel[2] - 16.0 * s), max(1.0, _line_height(0.9 * s))))
        self._control('title').asLabel().SetTextFontSize(0.9 * s)

        status_x, status_y = geo['status_xy']
        self._control('status').SetPosition((status_x, status_y))
        self._control('status').SetSize((max(1.0, 300.0 * s), max(1.0, _line_height(0.6 * s))))
        self._control('status').asLabel().SetTextFontSize(0.6 * s)

        prev_rect = geo['prev']
        next_rect = geo['next']
        self._control('prev_label').SetPosition((prev_rect[0] + 4.0 * s, prev_rect[1] + 2.0 * s))
        self._control('prev_label').SetSize((max(1.0, 10.0 * s), max(1.0, _line_height(0.9 * s))))
        self._control('prev_label').asLabel().SetTextFontSize(0.9 * s)
        self._control('next_label').SetPosition((next_rect[0] + 4.0 * s, next_rect[1] + 2.0 * s))
        self._control('next_label').SetSize((max(1.0, 10.0 * s), max(1.0, _line_height(0.9 * s))))
        self._control('next_label').asLabel().SetTextFontSize(0.9 * s)

        self._place('btn_prev', prev_rect)
        self._place('btn_next', next_rect)
        self._place('btn_input', geo['input'])
        self._place('input_icon', geo['input'])
        self._layout_count('input_count', geo['input'], True, geo)

        for i in range(OUTPUT_SLOTS):
            r = geo['outputs'][i]
            self._place('out_' + str(i) + '_icon', r)
            self._layout_count('out_' + str(i) + '_count', r, True, geo)
            self._place('btn_out_' + str(i), r)

        for i in range(INVENTORY_SLOTS):
            r = geo['inventory'][i]
            self._place('inv_' + str(i) + '_icon', r)
            self._layout_count('inv_' + str(i) + '_count', r, True, geo)
            self._place('btn_inv_' + str(i), r)

        self._control('cursor_icon').SetSize((16.0 * s, 16.0 * s))
        self._control('cursor_count').SetSize((max(1.0, 40.0 * s), max(1.0, _line_height(0.8 * s))))
        self._control('cursor_count').asLabel().SetTextFontSize(0.8 * s)
        self._position_cursor_controls(geo)

    def _layout_count(self, name, r, inset, geo):
        s = geo['scale']
        count_width = 40.0 * s
        right_inset = 2.0 * s if inset else 0.0
        x = r[0] + r[2] - right_inset - count_width
        y = r[1] + r[3] - 9.0 * s
        control = self._control(name)
        control.SetPosition((x, y))
        control.SetSize((max(1.0, count_width), max(1.0, _line_height(0.8 * s))))
        control.asLabel().SetTextFontSize(0.8 * s)

    def _place(self, name, r):
        control = self._control(name)
        control.SetPosition((r[0], r[1]))
        control.SetSize((max(1.0, r[2]), max(1.0, r[3])))

    def _position_cursor_controls(self, geo):
        s = geo['scale']
        r = rect(self._cursor_x - 8.0 * s, self._cursor_y - 8.0 * s, 16.0 * s, 16.0 * s)
        self._place('cursor_icon', r)
        count_width = 40.0 * s
        control = self._control('cursor_count')
        control.SetPosition((r[0] + r[2] - count_width, r[1] + r[3] - 9.0 * s))
        control.SetSize((max(1.0, count_width), max(1.0, _line_height(0.8 * s))))
        control.asLabel().SetTextFontSize(0.8 * s)
        current = self.model.get('cursor') if self.model else None
        ratio = current.get('ratio', -1) if current else -1
        self._apply_bar('cursor', r, ratio, geo)

    # ------------------------------------------------------------------ 渲染
    def _apply_icon(self, name, slot):
        control = self._control(name)
        if not slot or not slot.get('type') or int(slot.get('count', 0)) <= 0:
            if self._icon_visible.get(name, False):
                control.SetVisible(False)
                self._icon_visible[name] = False
            return False
        item_type = slot['type']
        aux = int(slot.get('aux', 0) or 0)
        state = (item_type, aux)
        if self._icon_state.get(name) != state:
            try:
                ok = control.asItemRenderer().SetUiItem(item_type, aux)
            except (AttributeError, RuntimeError, TypeError, ValueError):
                ok = False
            if not ok and aux != 0:
                # 少数旧物品只按 0 号 aux 注册图标；至少保证物品可见。
                try:
                    ok = control.asItemRenderer().SetUiItem(item_type, 0)
                except (AttributeError, RuntimeError, TypeError, ValueError):
                    ok = False
                state = (item_type, 0) if ok else None
            self._icon_state[name] = state if ok else None
        if self._icon_state.get(name) is None:
            if self._icon_visible.get(name, False):
                control.SetVisible(False)
                self._icon_visible[name] = False
            return False
        if not self._icon_visible.get(name, False):
            control.SetVisible(True)
            self._icon_visible[name] = True
        return True

    def _apply_count(self, name, slot):
        control = self._control(name)
        count = int(slot.get('count', 0)) if slot else 0
        if count <= 1:
            control.SetVisible(False)
        else:
            control.asLabel().SetText(str(count))
            control.SetVisible(True)

    def _apply_bar(self, prefix, r, ratio, geo):
        bg = self._control(prefix + '_bar_bg')
        fill = self._control(prefix + '_bar_fill')
        if ratio is None or ratio < 0:
            bg.SetVisible(False)
            fill.SetVisible(False)
            return
        ratio = max(0.0, min(1.0, float(ratio)))
        s = geo['scale']
        x = r[0] + 2.0 * s
        y = r[1] + 13.0 * s
        bg.SetPosition((x, y))
        bg.SetSize((max(1.0, 13.0 * s), max(1.0, 2.0 * s)))
        fill.SetPosition((x, y))
        fill.SetSize((max(0.0, 13.0 * s * ratio), max(1.0, s)))
        try:
            fill.asImage().SetSpriteColor((1.0 - ratio, ratio, 0.0))
        except (AttributeError, RuntimeError, TypeError, ValueError):
            pass
        bg.SetVisible(True)
        fill.SetVisible(True)

    def _render_model(self):
        if not self._created or self._geometry is None:
            return
        geo = self._geometry
        model = self.model or {}
        recipes = model.get('recipes') or []
        if self.page < 0 or self.page >= len(recipes):
            self.page = 0
        has_pages = len(recipes) > 1
        self._control('prev_label').SetVisible(has_pages)
        self._control('next_label').SetVisible(has_pages)

        input_slot = model.get('input') or _empty_view()
        blocked = bool(model.get('inputBlocked', False))
        normal_text_color = FESTIVAL_TEXT_COLOR if self._festival_bg_applied else TEXT_COLOR
        warning_color = FESTIVAL_WARN_COLOR if self._festival_bg_applied else WARN_COLOR
        if not input_slot.get('type') or int(input_slot.get('count', 0)) <= 0:
            status = TEXT_EMPTY_HINT
            status_color = normal_text_color
        elif blocked:
            status = TEXT_DURABILITY_BLOCKED
            status_color = warning_color
        elif not recipes:
            status = TEXT_NO_RECIPE
            status_color = normal_text_color
        else:
            rec = recipes[self.page]
            result_count = max(1, int(rec.get('resultCount', 1) or 1))
            times = int(input_slot.get('count', 0)) // result_count
            if times <= 0:
                status = text_need_more(self.page + 1, len(recipes), result_count, int(input_slot.get('count', 0)))
            else:
                status = text_can_uncraft(self.page + 1, len(recipes), times)
            status_color = normal_text_color
        status_label = self._control('status').asLabel()
        status_label.SetText(_native_text(status))
        status_label.SetTextColor(status_color)

        self._apply_icon('input_icon', input_slot)
        self._apply_count('input_count', input_slot)
        self._apply_bar('input', geo['input'], input_slot.get('ratio', -1), geo)

        current_recipe = recipes[self.page] if recipes else None
        current_grid = current_recipe.get('grid') if current_recipe else []
        for i in range(OUTPUT_SLOTS):
            cell = current_grid[i] if i < len(current_grid) else None
            self._apply_icon('out_' + str(i) + '_icon', cell)
            self._apply_count('out_' + str(i) + '_count', cell)

        inventory = model.get('inventory') or []
        for i in range(INVENTORY_SLOTS):
            slot = inventory[i] if i < len(inventory) else None
            self._apply_icon('inv_' + str(i) + '_icon', slot)
            self._apply_count('inv_' + str(i) + '_count', slot)
            self._apply_bar(
                'inv_' + str(i),
                geo['inventory'][i],
                slot.get('ratio', -1) if slot else -1,
                geo,
            )

        cursor_slot = model.get('cursor') or _empty_view()
        self._apply_icon('cursor_icon', cursor_slot)
        self._apply_count('cursor_count', cursor_slot)
        self._position_cursor_controls(geo)
        self._render_selected_highlight(geo)

    def _render_selected_highlight(self, geo):
        """显示当前交互槽位的高亮：触屏为已选槽位，键鼠为鼠标悬停槽位。"""
        control = self._control('selected_highlight')
        target = self._highlight_target_rect(geo)
        if target is None:
            control.SetVisible(False)
            return
        self._place('selected_highlight', target)
        control.SetVisible(True)

    def _highlight_target_rect(self, geo):
        if self._touch_enabled():
            selected = (self.model or {}).get('selected')
            if not selected:
                return None
            area = selected.get('area')
            if area == 'input':
                return geo['input']
            if area == 'inv':
                try:
                    index = int(selected.get('index', -1))
                except (TypeError, ValueError):
                    index = -1
                if 0 <= index < INVENTORY_SLOTS:
                    return geo['inventory'][index]
            return None

        # 键鼠模式：只由真实鼠标的悬浮事件决定高亮；F11 模拟鼠标不走这里。
        name = self._mouse_hover_button
        if not name:
            return None
        if name == 'btn_input':
            return geo['input']
        if name.startswith('btn_inv_'):
            suffix = name[len('btn_inv_'):]
            if suffix.isdigit():
                index = int(suffix)
                if 0 <= index < INVENTORY_SLOTS:
                    return geo['inventory'][index]
            return None
        if name.startswith('btn_out_'):
            suffix = name[len('btn_out_'):]
            if not suffix.isdigit():
                return None
            index = int(suffix)
            recipes = (self.model or {}).get('recipes') or []
            if index < 0 or index >= OUTPUT_SLOTS or self.page < 0 or self.page >= len(recipes):
                return None
            grid = recipes[self.page].get('grid') or []
            if index < len(grid) and grid[index] and grid[index].get('type'):
                return geo['outputs'][index]
        return None

    # ------------------------------------------------------------------ 触屏飞行动画
    def _remember_touch_tap(self, area, index):
        """第二次点槽位时记下源/目标，等服务器确认交换后播放飞图动画。"""
        selected = (self.model or {}).get('selected')
        self._pending_touch_tap = None
        if not selected:
            return
        try:
            same = (
                selected.get('area') == area
                and int(selected.get('index', 0) or 0) == int(index or 0)
            )
        except (TypeError, ValueError):
            same = False
        if same:
            return
        self._pending_touch_tap = {
            'source': {
                'area': selected.get('area'),
                'index': int(selected.get('index', 0) or 0),
            },
            'target': {'area': area, 'index': int(index or 0)},
            'since': time.time(),
        }

    @staticmethod
    def _touch_slot_view(model, token):
        if not isinstance(model, dict) or not isinstance(token, dict):
            return None
        area = token.get('area')
        if area == 'input':
            return model.get('input') or {}
        if area == 'inv':
            try:
                index = int(token.get('index', -1))
            except (TypeError, ValueError):
                return None
            inventory = model.get('inventory') or []
            if 0 <= index < len(inventory):
                return inventory[index] or {}
        return None

    @staticmethod
    def _touch_slot_rect(geo, token):
        area = token.get('area')
        if area == 'input':
            return geo['input']
        if area == 'inv':
            try:
                index = int(token.get('index', -1))
            except (TypeError, ValueError):
                return None
            if 0 <= index < INVENTORY_SLOTS:
                return geo['inventory'][index]
        return None

    @staticmethod
    def _same_touch_item(a, b):
        if not a or not b or not a.get('type') or not b.get('type'):
            return False
        try:
            ratio_a = round(float(a.get('ratio', -1)), 4)
            ratio_b = round(float(b.get('ratio', -1)), 4)
            aux_a = int(a.get('aux', 0) or 0)
            aux_b = int(b.get('aux', 0) or 0)
        except (TypeError, ValueError):
            return False
        return a.get('type') == b.get('type') and aux_a == aux_b and ratio_a == ratio_b

    @staticmethod
    def _view_count(view):
        if not view:
            return 0
        try:
            return max(0, int(view.get('count', 0) or 0))
        except (TypeError, ValueError):
            return 0

    def _clear_fly_animations(self):
        for anim in self._fly_animations:
            try:
                self._control(anim['control']).SetVisible(False)
            except (AttributeError, RuntimeError, TypeError, ValueError):
                pass
        self._fly_animations = []

    def _add_fly_animation(self, slot_index, view, from_token, to_token):
        geo = self._geometry
        if geo is None or not view or not view.get('type'):
            return
        from_rect = self._touch_slot_rect(geo, from_token)
        to_rect = self._touch_slot_rect(geo, to_token)
        if from_rect is None or to_rect is None:
            return
        control_name = 'fly_' + str(slot_index)
        try:
            control = self._control(control_name)
            renderer = control.asItemRenderer()
            aux = int(view.get('aux', 0) or 0)
            ok = renderer.SetUiItem(view.get('type', ''), aux)
            if not ok and aux != 0:
                ok = renderer.SetUiItem(view.get('type', ''), 0)
            if not ok:
                return
        except (AttributeError, RuntimeError, TypeError, ValueError):
            return
        animation = {
            'control': control_name,
            'start': time.time(),
            'duration': TOUCH_FLY_DURATION,
            'from': from_rect,
            'to': to_rect,
        }
        try:
            control.SetPosition((from_rect[0], from_rect[1]))
            control.SetSize((max(1.0, from_rect[2]), max(1.0, from_rect[3])))
            control.SetVisible(True)
        except (AttributeError, RuntimeError, TypeError, ValueError):
            return
        self._fly_animations.append(animation)

    def _start_touch_fly(self, old_model, new_model, pending):
        """根据服务器确认前后的槽位内容，生成单向/双向飞图动画。"""
        geo = self._geometry
        if geo is None:
            return
        source = pending.get('source')
        target = pending.get('target')
        if not isinstance(source, dict) or not isinstance(target, dict):
            return
        old_source = self._touch_slot_view(old_model, source)
        old_target = self._touch_slot_view(old_model, target)
        new_source = self._touch_slot_view(new_model, source)
        new_target = self._touch_slot_view(new_model, target)
        if old_source is None or old_target is None or new_source is None or new_target is None:
            return
        source_count = self._view_count(old_source)
        target_count = self._view_count(old_target)
        self._clear_fly_animations()
        if source_count > 0 and target_count > 0:
            if self._same_touch_item(old_source, old_target):
                # 同类合并且确实增加了目标槽数量：只让源槽的图飞向目标槽。
                if self._view_count(new_target) > target_count:
                    self._add_fly_animation(0, old_source, source, target)
            elif (
                self._same_touch_item(old_source, new_target)
                and self._same_touch_item(old_target, new_source)
            ):
                # 不同物品互换：两张图从两端沿直线同时对飞。
                self._add_fly_animation(0, old_source, source, target)
                self._add_fly_animation(1, old_target, target, source)
        elif source_count > 0:
            if self._same_touch_item(old_source, new_target):
                self._add_fly_animation(0, old_source, source, target)
        elif target_count > 0:
            if self._same_touch_item(old_target, new_source):
                self._add_fly_animation(0, old_target, target, source)

    def _update_fly_animations(self, now=None):
        if not self._fly_animations:
            return
        if now is None:
            now = time.time()
        alive = []
        for anim in self._fly_animations:
            duration = max(0.01, float(anim.get('duration', TOUCH_FLY_DURATION)))
            t = (now - anim.get('start', now)) / duration
            if t < 0.0:
                t = 0.0
            if t >= 1.0:
                try:
                    self._control(anim['control']).SetVisible(False)
                except (AttributeError, RuntimeError, TypeError, ValueError):
                    pass
                continue
            eased = t * t * (3.0 - 2.0 * t)
            f = anim['from']
            d = anim['to']
            fcx = f[0] + f[2] / 2.0
            fcy = f[1] + f[3] / 2.0
            dcx = d[0] + d[2] / 2.0
            dcy = d[1] + d[3] / 2.0
            cx = fcx + (dcx - fcx) * eased
            # 原版式直线飞行：两槽中心之间直接插值，不额外抬升或绕弧。
            cy = fcy + (dcy - fcy) * eased
            width = max(1.0, f[2] + (d[2] - f[2]) * eased)
            height = max(1.0, f[3] + (d[3] - f[3]) * eased)
            try:
                control = self._control(anim['control'])
                control.SetPosition((cx - width / 2.0, cy - height / 2.0))
                control.SetSize((width, height))
            except (AttributeError, RuntimeError, TypeError, ValueError):
                continue
            alive.append(anim)
        self._fly_animations = alive

    # ------------------------------------------------------------------ 指针与回调
    def _set_pointer(self, x, y):
        try:
            x = float(x)
            y = float(y)
        except (TypeError, ValueError):
            return False
        if x != x or y != y or math.isinf(x) or math.isinf(y):
            return False
        changed = abs(x - self._cursor_x) > 0.01 or abs(y - self._cursor_y) > 0.01
        self._cursor_x = x
        self._cursor_y = y
        self._has_pointer = True
        if changed and self._geometry is not None and self._created:
            self._position_cursor_controls(self._geometry)
        return changed

    def _poll_mouse(self):
        """PC 上让光标物品跟随鼠标；接口不可用或坐标非 UI 坐标时静默退回回调坐标。"""
        if self._geometry is None:
            return
        try:
            if self._motion_comp is None:
                self._motion_comp = clientApi.GetEngineCompFactory().CreateActorMotion(clientApi.GetLocalPlayerId())
            pos = self._motion_comp.GetMousePosition()
            if not isinstance(pos, (list, tuple)) or len(pos) < 2:
                return
            x = float(pos[0])
            y = float(pos[1])
        except (AttributeError, RuntimeError, TypeError, ValueError):
            return
        if x != x or y != y:
            return
        geo = self._geometry
        # 非 UI 坐标系的结果不采用，保留 TouchPosX / TouchPosY 回调位置。
        if x < 0.0 or y < 0.0 or x > geo['screen_width'] + 1.0 or y > geo['screen_height'] + 1.0:
            return
        if abs(x - self._cursor_x) > 0.05 or abs(y - self._cursor_y) > 0.05:
            self._cursor_x = x
            self._cursor_y = y
            if self._created:
                self._position_cursor_controls(geo)
        self._has_pointer = True

    def _hit_test(self, x, y):
        geo = self._geometry
        if geo is None:
            return None
        r = geo['input']
        if r[0] <= x < r[0] + r[2] and r[1] <= y < r[1] + r[3]:
            return 'input'
        for i, r in enumerate(geo['inventory']):
            if r[0] <= x < r[0] + r[2] and r[1] <= y < r[1] + r[3]:
                return 'inv_' + str(i)
        return None

    def GetHoverKeyAtPointer(self):
        if not self._has_pointer:
            return None
        return self._hit_test(self._cursor_x, self._cursor_y)

    def RefreshPointer(self):
        """刷新鼠标位置并按实际槽位几何更新悬停，不依赖 Hover 回调是否派发。"""
        if self._geometry is None:
            return None
        self._poll_mouse()
        key = self.GetHoverKeyAtPointer()
        if key != self._last_pointer_key:
            self._last_pointer_key = key
            if self.system is not None and hasattr(self.system, 'PointerHoverChanged'):
                self.system.PointerHoverChanged(key)
        return key

    def Update(self):
        if not self._created or self._geometry is None:
            return
        now = time.time()
        if now >= self._next_festival_check:
            self._refresh_background(now)
        self._update_fly_animations(now)
        if self._pending_touch_tap is not None and now - self._pending_touch_tap.get('since', now) > 1.5:
            self._pending_touch_tap = None
        try:
            size = self.GetBaseUIControl('/root').GetSize()
            if size and len(size) >= 2:
                width = float(size[0])
                height = float(size[1])
                if abs(width - self._geometry['screen_width']) > 0.5 or abs(height - self._geometry['screen_height']) > 0.5:
                    self.Relayout()
        except (AttributeError, RuntimeError, TypeError, ValueError):
            pass
        if self.model is not None:
            self.RefreshPointer()

    def _refresh_background(self, now=None):
        """春节及除夕使用生成的红黄背景；界面一直打开跨过午夜也会在 30 秒内刷新。"""
        try:
            festival = is_spring_festival(now)
        except Exception:
            festival = False
        if now is None:
            now = time.time()
        self._next_festival_check = now + 30.0
        if self._festival_bg_applied == festival:
            return
        path = SPRING_FESTIVAL_BACKGROUND if festival else NORMAL_BACKGROUND
        try:
            self._control('panel_bg').asImage().SetSprite(path)
            self._festival_bg_applied = festival
        except (AttributeError, RuntimeError, TypeError, ValueError):
            return
        self._apply_festival_text_colors(festival)
        if self._created and self.model is not None:
            self._render_model()

    def _apply_festival_text_colors(self, festival):
        label_color = FESTIVAL_TITLE_COLOR if festival else TEXT_COLOR
        for name in ('title', 'prev_label', 'next_label'):
            try:
                self._control(name).asLabel().SetTextColor(label_color)
            except (AttributeError, RuntimeError, TypeError, ValueError):
                pass

    def _on_button_down(self, args):
        args = args if isinstance(args, dict) else {}
        name = self._button_name(args)
        if self.system is not None and hasattr(self.system, 'OnButtonDown'):
            self.system.OnButtonDown(self._mouse_hover_button == name)

    def ClearMouseHover(self):
        self._mouse_hover_button = None
        if self._created:
            try:
                self._control('selected_highlight').SetVisible(False)
            except (AttributeError, RuntimeError):
                pass

    @staticmethod
    def _button_name(args):
        path = args.get('ButtonPath', '') if isinstance(args, dict) else ''
        if not isinstance(path, str) and not isinstance(path, type(u'')):
            return ''
        return path.rsplit('/', 1)[-1]

    def _on_button(self, args):
        args = args if isinstance(args, dict) else {}
        # 某些版本右键也会触发按钮 TouchUp；右键事件已单独处理过，避免再当成左键。
        if self.system is not None and hasattr(self.system, 'ShouldSuppressButtonClick'):
            if self.system.ShouldSuppressButtonClick():
                return
        if 'TouchPosX' in args and 'TouchPosY' in args:
            self._set_pointer(args.get('TouchPosX'), args.get('TouchPosY'))
        name = self._button_name(args)
        recipes = (self.model or {}).get('recipes') or []
        if self._touch_enabled():
            # 触屏版：第一次点选槽位，第二次点另一个槽位才执行交换/合并。
            # 输出槽与翻页仍直接触发；空白处取消当前选择。
            if name == 'background':
                self._pending_touch_tap = None
                self._request({'action': 'touch_cancel'})
                return
            if name == 'btn_input':
                self._remember_touch_tap('input', 0)
                self._request({'action': 'touch_tap', 'area': 'input'})
                return
            if name.startswith('btn_inv_'):
                suffix = name[len('btn_inv_'):]
                if suffix.isdigit():
                    index = int(suffix)
                    self._remember_touch_tap('inv', index)
                    self._request({'action': 'touch_tap', 'area': 'inv', 'index': index})
                return
        if name == 'background':
            cursor = (self.model or {}).get('cursor') or {}
            if cursor.get('type') and int(cursor.get('count', 0)) > 0:
                self._request({'action': 'drop', 'count': int(cursor.get('count', 0))})
            return
        if name == 'btn_prev':
            if len(recipes) > 1:
                self.page = (self.page - 1 + len(recipes)) % len(recipes)
                self._render_model()
            return
        if name == 'btn_next':
            if len(recipes) > 1:
                self.page = (self.page + 1) % len(recipes)
                self._render_model()
            return
        if name == 'btn_input':
            self._request({'action': 'click', 'area': 'input', 'button': 'left'})
            return
        if name.startswith('btn_inv_'):
            suffix = name[len('btn_inv_'):]
            if suffix.isdigit():
                self._request({'action': 'click', 'area': 'inv', 'index': int(suffix), 'button': 'left'})
            return
        if name.startswith('btn_out_'):
            suffix = name[len('btn_out_'):]
            if suffix.isdigit() and self.model:
                index = int(suffix)
                if 0 <= self.page < len(recipes):
                    rec = recipes[self.page]
                    grid = rec.get('grid') or []
                    if index < len(grid) and grid[index] and grid[index].get('type'):
                        self._request({'action': 'take_output', 'recipe': rec.get('id', '')})

    # ------------------------------------------------------------------ 触屏交互
    def _touch_enabled(self):
        return (
            self.system is not None
            and hasattr(self.system, 'IsTouchMode')
            and self.system.IsTouchMode()
        )

    @staticmethod
    def _hover_key(name):
        if name == 'btn_input':
            return 'input'
        if name.startswith('btn_inv_'):
            suffix = name[len('btn_inv_'):]
            if suffix.isdigit():
                return 'inv_' + suffix
        return None

    def _on_hover_in(self, args):
        args = args if isinstance(args, dict) else {}
        name = self._button_name(args)
        if self.system is not None and hasattr(self.system, 'OnMouseInput'):
            self.system.OnMouseInput()
        self._mouse_hover_button = name
        if 'TouchPosX' in args and 'TouchPosY' in args:
            self._set_pointer(args.get('TouchPosX'), args.get('TouchPosY'))
        key = self._hover_key(name)
        if key is not None and self.system is not None:
            self.system.SlotHoverIn(key, self._cursor_x, self._cursor_y)
        if self._created and self._geometry is not None:
            self._render_selected_highlight(self._geometry)

    def _on_hover_out(self, args):
        args = args if isinstance(args, dict) else {}
        name = self._button_name(args)
        if self.system is not None and hasattr(self.system, 'OnMouseInput'):
            self.system.OnMouseInput()
        if self._mouse_hover_button == name:
            self._mouse_hover_button = None
        key = self._hover_key(name)
        if key is not None and self.system is not None:
            self.system.SlotHoverOut(key)
        if self._created and self._geometry is not None:
            self._render_selected_highlight(self._geometry)

    def _request(self, payload):
        if self.system is not None:
            self.system.RequestAction(payload)

    def QueueRightClick(self, hover_key):
        """由 ClientSystem 在右键事件到达时调用，保持与原版一致的右键语义。"""
        if hover_key == 'input':
            self._request({'action': 'click', 'area': 'input', 'button': 'right'})
        elif hover_key and hover_key.startswith('inv_') and hover_key[4:].isdigit():
            self._request({'action': 'click', 'area': 'inv', 'index': int(hover_key[4:]), 'button': 'right'})
        else:
            cursor = (self.model or {}).get('cursor') or {}
            if cursor.get('type'):
                self._request({'action': 'drop', 'count': 1})

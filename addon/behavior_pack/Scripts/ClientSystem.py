# -*- coding: utf-8 -*-
"""拆解台客户端：注册界面、接收服务端模型、转发玩家操作意图。"""

import time

try:
    import mod.client.extraClientApi as clientApi
except ImportError:
    import client.extraClientApi as clientApi

from Scripts.common import (
    MOD_NAME,
    CLIENT_SYSTEM_NAME,
    SERVER_SYSTEM_NAME,
    UI_REGISTER_NAME,
    UI_CLASS_PATH,
    UI_SCREEN_DEF,
    EVENT_ACTION,
    EVENT_OPEN,
    EVENT_UPDATE,
    EVENT_CLOSE,
    trace_right_click,
)

ClientSystem = clientApi.GetClientSystemCls()
ENGINE_NAMESPACE = clientApi.GetEngineNamespace()
ENGINE_SYSTEM = clientApi.GetEngineSystemName()


class UncraftingClientSystem(ClientSystem):
    def __init__(self, namespace, systemName):
        ClientSystem.__init__(self, namespace, systemName)
        self._registered = False
        self._ui = None
        self._model = None
        self._closing_by_server = False
        self._right_down = False
        self._hover_key = None
        self._right_last_key = None
        self._right_click_guard_until = 0.0
        self._last_right_press_at = 0.0
        self._right_click_expire_at = 0.0
        self._listeners = []
        self._listen_events()

    # ------------------------------------------------------------------ 事件
    def _listen_events(self):
        self._listen(ENGINE_NAMESPACE, ENGINE_SYSTEM, 'UiInitFinished', self.OnUiInitFinished)
        self._listen(ENGINE_NAMESPACE, ENGINE_SYSTEM, 'PopScreenEvent', self.OnPopScreen)
        self._listen(ENGINE_NAMESPACE, ENGINE_SYSTEM, 'ScreenSizeChangedClientEvent', self.OnScreenSizeChanged)
        self._listen(ENGINE_NAMESPACE, ENGINE_SYSTEM, 'RightClickBeforeClientEvent', self.OnRightClickBefore)
        self._listen(ENGINE_NAMESPACE, ENGINE_SYSTEM, 'RightClickReleaseClientEvent', self.OnRightClickRelease)
        # PC 上槽位按钮不吞噬事件后，左键也会穿透到世界；这里取消世界响应，
        # 只让 UI 的按钮回调处理左键。移动端按钮仍保持吞噬，不受影响。
        for event in ('LeftClickBeforeClientEvent', 'TapBeforeClientEvent'):
            try:
                self._listen(ENGINE_NAMESPACE, ENGINE_SYSTEM, event, self.OnLeftClickBefore)
            except (AttributeError, RuntimeError):
                pass
        self._listen(ENGINE_NAMESPACE, ENGINE_SYSTEM, 'OnKeyPressInGame', self.OnKeyPressInGame)
        self._listen(MOD_NAME, SERVER_SYSTEM_NAME, EVENT_OPEN, self.OnOpen)
        self._listen(MOD_NAME, SERVER_SYSTEM_NAME, EVENT_UPDATE, self.OnUpdate)
        self._listen(MOD_NAME, SERVER_SYSTEM_NAME, EVENT_CLOSE, self.OnClose)
        # EVENT_ACTION 是客户端发给服务端的事件，服务端监听，客户端不需要监听。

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
        self._ui = None
        self._model = None
        self._reset_pointer_state()

    # ------------------------------------------------------------------ 界面注册与创建
    def _ensure_registered(self):
        if self._registered:
            return True
        try:
            clientApi.RegisterUI(MOD_NAME, UI_REGISTER_NAME, UI_CLASS_PATH, UI_SCREEN_DEF)
            self._registered = True
        except (AttributeError, RuntimeError) as error:
            print(u'[拆解台] 界面注册失败: %s' % repr(error))
            self._registered = False
        return self._registered

    def OnUiInitFinished(self, args):
        self._ensure_registered()
        if self._model is not None and self._ui is None:
            self._show_screen()

    def _show_screen(self):
        if not self._ensure_registered():
            return False
        if self._ui is not None:
            self._ui.ApplyModel(self._model)
            return True
        node = None
        try:
            node = clientApi.PushScreen(MOD_NAME, UI_REGISTER_NAME, {'system': self})
            if node is None:
                node = clientApi.GetUI(MOD_NAME, UI_REGISTER_NAME)
        except (AttributeError, RuntimeError) as error:
            print(u'[拆解台] 界面打开失败: %s' % repr(error))
        if node is None:
            return False
        self._ui = node
        try:
            node.ApplyModel(self._model)
        except (AttributeError, RuntimeError):
            pass
        return True

    # ------------------------------------------------------------------ 服务端模型
    def OnOpen(self, args):
        if not isinstance(args, dict) or not args.get('session'):
            return
        trace_right_click(u'OnOpen session=%r' % args.get('session'))
        self._model = args
        self._closing_by_server = False
        self._reset_pointer_state()
        self._show_screen()

    def OnUpdate(self, args):
        if self._model is None or not isinstance(args, dict):
            return
        try:
            session = int(args.get('session', 0))
            old_session = int(self._model.get('session', -1))
        except (TypeError, ValueError):
            return
        if session != old_session:
            return
        self._model = args
        if self._ui is None:
            self._show_screen()
        else:
            self._ui.ApplyModel(args)

    def OnClose(self, args):
        if self._model is None or not isinstance(args, dict):
            return
        try:
            if int(args.get('session', -1)) != int(self._model.get('session', -2)):
                return
        except (TypeError, ValueError):
            return
        self._model = None
        self._closing_by_server = True
        self._reset_pointer_state()
        if self._ui is not None:
            try:
                clientApi.PopScreen()
            except (AttributeError, RuntimeError):
                self._ui = None
                self._closing_by_server = False
        else:
            self._closing_by_server = False

    def _is_our_screen(self, args):
        if not isinstance(args, dict):
            return False
        return args.get('screenName') == UI_REGISTER_NAME or args.get('screenDef') == UI_SCREEN_DEF

    def OnPopScreen(self, args):
        if not self._is_our_screen(args):
            return
        was_server_close = self._closing_by_server
        self._ui = None
        self._closing_by_server = False
        self._reset_pointer_state()
        if self._model is not None and not was_server_close:
            self.RequestClose()
            self._model = None
        else:
            self._model = None

    # ------------------------------------------------------------------ 指针输入
    def _reset_pointer_state(self):
        self._right_down = False
        self._hover_key = None
        self._right_last_key = None
        self._right_click_guard_until = 0.0
        self._last_right_press_at = 0.0
        self._right_click_expire_at = 0.0

    def SlotHoverIn(self, key, x, y):
        self.PointerHoverChanged(key)

    def SlotHoverOut(self, key):
        if self._hover_key == key:
            self._hover_key = None

    def PointerHoverChanged(self, key):
        """鼠标实际所在的槽位变化（悬浮回调或逐帧鼠标命中都可调用）。"""
        self._expire_right_click()
        self._hover_key = key
        if not self._right_down or key is None or self._ui is None:
            return
        # 右键按住后跨到新槽位：每个新槽位放一个，等价于原版右键拖拽。
        if key != self._right_last_key:
            self._right_last_key = key
            self._right_click_guard_until = time.time() + 0.3
            self._right_click_expire_at = time.time() + 0.5
            trace_right_click(u'PointerHoverChanged right drag key=%r' % key)
            self._ui.QueueRightClick(key)

    def _ui_hover_key(self):
        if self._ui is not None:
            try:
                if hasattr(self._ui, 'RefreshPointer'):
                    self._ui.RefreshPointer()
                if hasattr(self._ui, 'GetHoverKeyAtPointer'):
                    return self._ui.GetHoverKeyAtPointer()
            except (AttributeError, RuntimeError, TypeError, ValueError):
                pass
        return self._hover_key

    def _expire_right_click(self):
        """按钮映射没有可靠的鼠标松开事件时，用短窗口结束右键拖拽状态。"""
        if self._right_down and self._right_click_expire_at and time.time() > self._right_click_expire_at:
            self._right_down = False
            self._right_last_key = None
            self._right_click_expire_at = 0.0

    def _begin_right_click(self, key, cancel_args=None, force=False):
        if cancel_args is not None and isinstance(cancel_args, dict):
            cancel_args['cancel'] = True
        now = time.time()
        trace_right_click(u'begin right key=%r down=%r last_at=%.3f now=%.3f' % (
            key, self._right_down, self._last_right_press_at, now))
        # RightClickBefore、键盘鼠标事件和 Win32 轮询可能同时报告同一次按下。
        if not force and self._right_down and now - self._last_right_press_at < 0.2:
            return
        self._last_right_press_at = now
        self._right_down = True
        self._right_click_guard_until = now + 0.3
        self._right_click_expire_at = now + 0.5
        self._hover_key = key
        self._right_last_key = key
        if self._ui is not None:
            self._ui.QueueRightClick(key)

    def OnRightClickBefore(self, args):
        trace_right_click(u'event RightClickBefore model=%r ui=%r' % (self._model is not None, self._ui is not None))
        if self._model is None or self._ui is None:
            return
        self._begin_right_click(self._ui_hover_key(), args)

    def OnRightClickRelease(self, args):
        trace_right_click(u'event RightClickRelease')
        self._right_down = False
        self._right_last_key = None
        self._right_click_expire_at = 0.0
        self._right_click_guard_until = time.time() + 0.2

    def OnSecondaryButtonDown(self):
        """UI 按钮的 button.menu_secondary_select 映射触发：这是 UI 内部右键入口。"""
        trace_right_click(u'event SecondaryButtonDown model=%r ui=%r' % (self._model is not None, self._ui is not None))
        if self._model is None or self._ui is None:
            return
        self._begin_right_click(self._ui_hover_key(), force=True)

    def OnSecondaryButtonUp(self):
        trace_right_click(u'event SecondaryButtonUp')
        if self._right_down:
            self.OnRightClickRelease(None)

    def OnNativeRightMouseDown(self):
        trace_right_click(u'event NativeRightMouseDown model=%r ui=%r' % (self._model is not None, self._ui is not None))
        if self._model is None or self._ui is None:
            return
        self._begin_right_click(self._ui_hover_key())

    def OnNativeRightMouseUp(self):
        trace_right_click(u'event NativeRightMouseUp')
        if self._model is None:
            return
        self.OnRightClickRelease(None)

    def OnLeftClickBefore(self, args):
        """PC 槽位按钮不吞噬事件时，取消左键对世界的攻击/放置，不影响按钮回调。"""
        if self._model is not None and isinstance(args, dict):
            args['cancel'] = True

    def ShouldSuppressButtonClick(self):
        """右键按下/松开后的极短窗口内，忽略可能由右键误触发的 TouchUp 回调。"""
        self._expire_right_click()
        return self._right_down or time.time() < self._right_click_guard_until

    def OnKeyPressInGame(self, args):
        """菜单取消键兜底：即使某个客户端没有派发 menu_cancel 映射也能关闭。"""
        if self._model is None or not isinstance(args, dict):
            return
        if str(args.get('isDown', '0')) not in ('1', 'True', 'true'):
            # 释放事件单独处理右键。
            if str(args.get('key', '')) == '-98':
                trace_right_click(u'key event -98 up')
                self.OnNativeRightMouseUp()
            return
        key = str(args.get('key', ''))
        if key == '-98':
            trace_right_click(u'key event -98 down')
        if key == '27':  # KeyBoardType.KEY_ESCAPE
            self.RequestClose()
        elif key == '-98':  # KeyBoardType.KEY_MOUSE_RIGHT，作为全局右键事件之外的兼容路径
            self.OnNativeRightMouseDown()

    def OnScreenSizeChanged(self, args):
        if self._ui is not None:
            self._ui.Relayout()

    # ------------------------------------------------------------------ 界面请求
    def RequestClose(self):
        """请求服务端返还物品并关闭；真正的 PopScreen 由服务端 Close 事件触发。"""
        if self._model is None:
            return
        self.NotifyToServer(EVENT_ACTION, {
            'session': self._model.get('session', 0),
            'action': 'close',
        })

    def RequestAction(self, payload):
        if self._model is None or not isinstance(payload, dict):
            return
        data = dict(payload)
        data['session'] = self._model.get('session', 0)
        self.NotifyToServer(EVENT_ACTION, data)

# -*- coding: utf-8 -*-
"""拆解台网易版模组入口。兼容 ModSDK 3.10 的新模块路径与旧路径。"""

try:
    from mod.common.mod import Mod
    import mod.server.extraServerApi as serverApi
    import mod.client.extraClientApi as clientApi
except ImportError:
    from common.mod import Mod
    import server.extraServerApi as serverApi
    import client.extraClientApi as clientApi

from Scripts.common import (
    MOD_NAME,
    MOD_VERSION,
    SERVER_SYSTEM_NAME,
    CLIENT_SYSTEM_NAME,
)


@Mod.Binding(name=MOD_NAME, version=MOD_VERSION)
class UncraftingTableMod(object):
    def __init__(self):
        print(u'[拆解台] 网易版 v%s 初始化' % MOD_VERSION)

    @Mod.InitServer()
    def initServer(self):
        serverApi.RegisterSystem(
            MOD_NAME,
            SERVER_SYSTEM_NAME,
            'Scripts.ServerSystem.UncraftingServerSystem',
        )

    @Mod.DestroyServer()
    def destroyServer(self):
        pass

    @Mod.InitClient()
    def initClient(self):
        clientApi.RegisterSystem(
            MOD_NAME,
            CLIENT_SYSTEM_NAME,
            'Scripts.ClientSystem.UncraftingClientSystem',
        )

    @Mod.DestroyClient()
    def destroyClient(self):
        pass

![LS](https://cdn.modrinth.com/data/5vV6tCDu/images/0ab34a46d9814be15d35213f5963814f865ed50d.png)
# 拆解台

[English](README.md) | **中文**

Uncrafting Table（拆解台）是一个适用于 Minecraft **1.21.1** 的 NeoForge 模组，可以把工作台配方「逆向拆解」：把物品放进拆解台，就能看到所有能产出它的工作台配方，然后把成品拆回原料。

![拆解台](screenshot/img1.png)

## 功能

### 拆解台

- 新方块：**拆解台** —— 8 个铁锭 + 1 个工作台合成。
- 右键打开界面：1 个输入槽、3×3 的原料预览，以及玩家物品栏。
- 同一物品有多个配方时，用 `<` / `>` 翻页查看。
- 状态栏会提示：没有可拆解配方 / 还需要多少个才能拆解 / 可以拆解多少次。
- 点击原料预览（或拆解按钮）即可消耗相应数量的输入物品，并获得全部原料。逻辑在服务端校验，支持多人游戏。

![拆解台界面](screenshot/img2.png)

**拆解台合成配方：** 8 个铁锭 + 1 个工作台。

![拆解台配方](screenshot/img3.png)

### 精妙背包拆解升级（可选）

如果同时安装了 **Sophisticated Backpacks（精妙背包）** 和 **Sophisticated Core**，还会注册一个 **拆解升级** 物品。把它装进背包，就能获得一个紧凑的拆解台标签页 —— 输入槽在上、原料在下，带翻页和与拆解台一致的状态提示。

![拆解升级配方](screenshot/img4.png)
![拆解升级界面](screenshot/img5.png)
![拆解升级提示](screenshot/img6.png)

拆解升级是完全可选的：不装精妙背包时，拆解台本体照常工作。

## 构建

```bash
./gradlew :neoforge:build
```

构建产物在 `neoforge/build/libs/`。


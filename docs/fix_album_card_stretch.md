# 相册首页卡片连续返回后被拉长修复

日期：2026-12-08

## 1. 现象

路径：

1. 打开相册首页；
2. 点击“所有照片”；
3. 点击任意缩略图进入照片预览；
4. 连续返回到相册首页。

结果：首页顶部的“所有照片”和 `MyCamera` 两张卡片被纵向拉得很长，封面从方形变成竖长条，文件数量区域也被拉高。

修复前截图：`build/album_stretch_after_back.png`。

## 2. 根因

`item_album.xml` 原结构：

```xml
<CardView layout_height="wrap_content">
    <LinearLayout layout_height="wrap_content">
        <ImageView
            layout_height="0dp"
            layout_weight="1"
            minHeight="160dp" />
        <LinearLayout layout_height="wrap_content">...</LinearLayout>
    </LinearLayout>
</CardView>
```

问题在于：

- CardView 和内部 LinearLayout 都是 `wrap_content`；
- 封面 ImageView 使用 `height=0dp + weight=1`；
- 首次布局时权重子项拿不到额外高度，只按 `minHeight=160dp` 测量；
- 从预览页返回后 RecyclerView 重新测量，权重子项在二次测量中拿到了父布局的剩余高度，封面和卡片一起被拉长。

这是布局测量问题，不是 RecyclerView 复用或数据问题。

## 3. 修复

`item_album.xml` 改为 `CardView > ConstraintLayout`：

- 封面 `ImageView`：
  - `layout_width="0dp"`、`layout_height="0dp"`；
  - 约束到父布局左右和顶部；
  - `app:layout_constraintDimensionRatio="1:1"`，高度始终由宽度按 1:1 推导；
- 文字区域 `LinearLayout`：
  - 约束在封面下方；
  - 高度 `wrap_content`，不影响封面尺寸；
- 删除 `layout_weight` 和 `minHeight=160dp`。

这样无论 RecyclerView 首次测量还是返回后重新测量，封面始终是正方形，卡片总高度固定为“正方形封面 + 文字区”。

## 4. 验证

设备：Pixel_4 模拟器，Android 16 / API 36，1080×2280。

| 场景 | 结果 |
|---|---|
| 首次进入首页 | 两张卡片封面 496×496，整卡高度 647px |
| 所有照片 → 预览 → 返回两次 | 封面仍为 496×496，整卡仍为 647px |
| 再重复两轮进出预览 | 卡片尺寸不变，没有再次拉长 |
| 构建 | `:app:assembleDebug` BUILD SUCCESSFUL |
| 单测 | `:app:testDebugUnitTest` BUILD SUCCESSFUL |
| Lint | `:app:lintDebug` BUILD SUCCESSFUL |

验证截图：

- `build/album_stretch_before2.png`：正常首页
- `build/album_stretch_after_back.png`：修复前连续返回后被拉长
- `build/album_card_fixed_after_back.png`：修复后连续返回
- `build/album_card_fixed_repeat.png`：再重复两轮后仍正常

## 5. 相关文件

- `app/src/main/res/layout/item_album.xml`
- `build/build_album_card_ratio.log`
- `build/test_lint_album_card.log`

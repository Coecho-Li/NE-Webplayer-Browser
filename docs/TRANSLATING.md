# 翻译 / Translation

应用的界面文案全部放在 Android string resources 中，英文是源语言
（`app/src/main/res/values/strings.xml`），简体中文在 `values-zh/strings.xml`，
可以直接作为 Weblate 的 **Android String Resource** 组件接入。

## 目录结构

```text
app/src/main/res/values/strings.xml      # 英文源文案（单语基础文件）
app/src/main/res/values-zh/strings.xml   # 简体中文
app/src/main/res/values-<locale>/strings.xml  # Weblate 添加的其他语言
app/src/main/res/xml/locales_config.xml  # Android 13+ 每应用语言列表
scripts/check_i18n.py                    # 本地 / CI 校验
```

- 源语言是 English；缺少翻译或翻译为空的条目在运行时回退到英文。
- 未翻译的键可以暂时缺失，Weblate 可以提交部分翻译；`zh` 是仓库自带的完整语言，
  `scripts/check_i18n.py` 要求它保持完整。
- Kotlin / 布局中的用户可见文案必须引用 `@string/…` 或 `getString(R.string.…)`，
  不要硬编码中文；动态值使用 `%1$s` / `%1$d` 等带位置编号的格式占位符。

## 在代码里添加文案

1. 在 `app/src/main/res/values/strings.xml` 添加英文 `<string name="…">`。
2. 在 `values-zh/strings.xml` 添加中文翻译。
3. 不要把完整句子拆成多段拼接，让翻译者可以按目标语言调整词序。
4. 不翻译的键（包名、URL 等）标记 `translatable="false"`。

## 本地校验

```bash
python3 scripts/check_i18n.py
```

脚本检查 XML 合法性、未知键、格式占位符一致性、`zh` 完整性，以及
`values-<locale>` 目录与 `res/xml/locales_config.xml` 的双向一致性。
CI（`.github/workflows/android.yml`）在 Gradle 构建前运行同一脚本。

## Weblate 组件配置

在 Weblate 新建 **Android String Resource** 组件，推荐设置：

| 设置 | 值 |
| --- | --- |
| 文件格式 | Android String Resource |
| 文件掩码（File mask） | `app/src/main/res/values-*/strings.xml` |
| 单语基础语言文件（Monolingual base language file） | `app/src/main/res/values/strings.xml` |
| 新翻译的基础文件 | 留空 |
| 源语言 | English |
| 新语言 | 创建新语言文件 |
| 许可证 | `LicenseRef-MITNC-1.0`（见 `LICENSE`） |
| 仓库分支 | 按实际维护分支填写，建议单独的 `translate` 分支 |

Weblate 会把新翻译写入 `app/src/main/res/values-<locale>/strings.xml`。合并回主分支后，
还需要把该 locale 标签加入 `app/src/main/res/xml/locales_config.xml`，否则
`scripts/check_i18n.py` 会报错，Android 13+ 的「应用语言」里也看不到它。

# 中间数据与导出

## 配置文件

创建 UTF-8 `song.properties`。初始拍号、速度和调弦是必填项；数值需来自谱面、用户说明或明确披露的假设。以下仅为语法示例，不是默认值：

```properties
title=Screenshot transcription
artist=
track=Guitar
meter=4/4
tempo=90
tuning=64,59,55,50,45,40
maxFret=24
program=30
comments=Initial tempo assumed; confirm with user.
```

调弦用 MIDI 音高，从最高位置的第 1 弦到最低位置的最后一弦。`program` 是 0 起始的 GM 音色号；可省略，默认 25。`maxFret` 默认 36。标题必填；可选 artist、track、comments。

## 转录文件

每行一个完整小节，原小节号须递增。注释是独占一行的 `#`。每个事件以空格分隔：

```text
98 | h.:r q:2/6!sl
99 | h:2/13 e:~2/13 e:2/16 q:2/15
100 tempo=65 meter=3/4 | q:2/11!br2 q:2/11 e:3/10 e:1/8
```

`tempo`、`meter` 在改变后持续生效。原编号 98 在片段文件里通常成为第 1 小节；导出器生成 `.audit.tsv` 映射，并为首小节和非连续原编号加原编号标记。不要添加 97 个空白小节保留编号。

### 时值

`w h q e s x z` = 全、二分、四分、八分、十六分、三十二分、六十四分。

- `q.`：附点四分；`h..`：双附点二分。
- `et`：八分三连音；也可用 `e{3:2}`。
- `s{5:4}`：五个十六分音符占四个的时长。
- `q:r`：四分休止。

### 音符

- `e:2/13`：第 2 弦 13 品，八分音符。
- `e:~2/13`：同弦同品位的延续音。
- `q:1/3+2/3+3/0`：三个音共享四分音符时值。

### 技法

用 `!` 后缀，多个效果以逗号分开，设在对应音上。

| 代码 | 含义 |
|---|---|
| `v` | 颤音 |
| `ha` | 到后一个音的击弦或勾弦 |
| `sl` | 到后一个音的滑音 |
| `in` / `out` | 未知端点滑入/滑出，仅文字标注 |
| `b1` / `b2` | 推起半音 / 全音 |
| `br1` / `br2` | 推起半音 / 全音后回落 |
| `pr2` | 预推全音后回落 |
| `hold1` / `hold2` | 保持半音 / 全音推弦 |
| `release1` / `release2` | 从半音 / 全音回落 |
| `rise01` / `rise12` | 从 0 推到 1 半音 / 从 1 推到 2 半音 |
| `curve=0/0_6/2_12/2` | 自定义推弦点，位置 0–12，幅度以半音为单位，允许 0.5 步进 |
| `g=3/32/hammer/off` | 3 品三十二分倚音，以 hammer 过渡，在主拍前 |

倚音格式 `g=品位/分母/过渡/on或off`。分母为 16、32、64；过渡为 none、hammer、slide、bend；on 为拍上，off 为拍前。倚音使用主音的弦。

导出器遇到未知技法、无效延音、超出小节时值等直接报错。它不会猜测或补拍。

## 运行环境

需要完整 TuxGuitar 2.x 发行包。当前导出器在 2.1.1 Windows 便携包验证过。优先复用已有安装；否则从 [官方发布页](https://github.com/helge17/tuxguitar/releases) 选择稳定版，解压到任务工具目录。不要把整套软件复制进 skill。

需要 Java 17 或更高及编译器。Windows 便携包自带 Java 运行时；若没有 javac，可以传入 Eclipse ECJ 编译器 JAR。已测试 ECJ 3.39.0，来源为 Maven Central 的 `org/eclipse/jdt/ecj/3.39.0/ecj-3.39.0.jar`。下载与运行遵循当前工具权限，不修改系统安全设置。

```powershell
& '<skill目录>/scripts/build-tg.ps1' `
  -TuxGuitarHome '<TuxGuitar便携包根目录>' `
  -CompilerJar '<ecj.jar路径>' `
  -InputPath '<transcription.txt路径>' `
  -ConfigPath '<song.properties路径>' `
  -OutputPath '<结果.tg路径>' `
  -Preview
```

若 javac 已在 PATH，可省略 CompilerJar。`-Preview` 使用发行包中的 PDF 插件生成 `.preview.pdf`；省略时只生成 `.tg` 和 `.audit.tsv`。默认不覆盖已有结果；经用户要求修改原文件时可传 `-Force`。

运行 `scripts/self-test.ps1`，传入同样的 TuxGuitarHome 和可选 CompilerJar，验证正常样例、拍数错误、跨休止延音错误，以及全音推弦的原生幅度。测试使用自行生成的小段数据，不需要用户曲谱。

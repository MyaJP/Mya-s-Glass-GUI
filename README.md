# Mya's Glass GUI

A translucent glass-style look for Minecraft's interface, drawn with plain translucent fills (no shaders, no extra mods).
Inspired by modern glass UI design. Client-side only.

What turns into glass:

- Container screens (inventory, chests, furnaces, crafting table, ...): one rounded glass panel plus a recessed well for every slot, so it also works for most modded containers
- Buttons, sliders and text fields
- The hotbar and the selected slot
- Tooltips

Tip: set *Options > Video Settings > Menu Background Blur* to a value above 0, so the world behind the panels is frosted.

| Loader   | Minecraft    | Needs |
|----------|--------------|-------|
| Fabric   | 1.21.1, 26.2 |       |
| NeoForge | 1.21.1, 26.2 |       |

Known limits (stage 1): the recipe book and other custom textures keep their vanilla look; no refraction yet.

- `fabric/<mc>/`, `neoforge/<mc>/`: one small Gradle project per Minecraft version
- `VERSION`: the mod version for every build
- `jars/`: the release jars; the Publish workflow uploads them

---

Minecraft の画面を、半透明のガラス風の見た目にするMODです。シェーダーも他のMODも不要で、半透明の塗りつぶしだけで描いています。クライアント専用。

- 入れ物の画面（インベントリ、チェスト、かまど、作業台など）: 角丸のガラスの板と、スロットごとのくぼみ。ほとんどの追加MODの入れ物にも効きます
- ボタン、スライダー、文字入力欄
- ホットバーと選択中のスロット
- ツールチップ

ヒント: 「オプション > ビデオ設定 > メニューの背景ぼかし」を0より大きくすると、板の後ろがすりガラスになります。

現在の制限: レシピブックなど独自のテクスチャは本家のまま。屈折は未対応です。

## License

MIT © Mya

# Principia: Strata 0.45.0-dev

Minecraft Java 1.21.1 / NeoForge

ジャングルと竹林に5種を追加し、Strataの動物は計84種になりました。まばらなジャングルにはオオハシ、バク、モルフォチョウが現れます。

| 種 | 生息場所と行動 | 出現枠 |
|---|---|---|
| オオハシ | 葉や枝の上で休み、近くの止まり木へ飛ぶ。地上からは高い樹冠も探す | 森林 |
| ナマケモノ | 幹に沿って移動し、支えを失うと地上で別の幹を探す | 森林 |
| バク | 林床を歩き、近くに水辺があれば岸を優先する | 森林 |
| ヤドクガエル | 木陰や水際の土から跳ぶ。接触による毒は未実装 | 小動物 |
| モルフォチョウ | 花や葉の上、林床付近を上下しながら飛ぶ | 小動物 |

既存の森林枠と小動物枠の既定値は各6体です。地域専用の枠は増やしていません。自然発生だけを一括で止めるには `strata-server.toml` の `spawnRainforestLife` を false にしてください。`spawnWoodlandLife` も全5種に適用します。オオハシは `spawnBirds`、モルフォチョウは `spawnInsects` にも従います。

`strata-spawns.toml` の `species.toucan`、`species.sloth`、`species.tapir`、`species.poison_dart_frog`、`species.blue_morpho` で重みと群れの大きさを調整できます。

自然発生の比較用に幹・葉・水辺を配置した試験地を追加しました。実際の地形での出現頻度とクライアント上の外観は未確認です。

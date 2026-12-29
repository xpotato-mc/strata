# Principia: Strata 0.44.0-dev

Minecraft Java 1.21.1 / NeoForge

山岳と寒冷地に4種を追加しました。既存の動物と合わせて79種です。

| 動物 | 見つけやすい場所 | 行動 |
|---|---|---|
| イヌワシ | 岩山や峡谷の露出した崖 | 日中に崖から滑空し、進路が塞がると翼を畳む |
| アルプスアイベックス | 岩山や山岳林 | 高い岩場を好み、2ブロックの段差を登れる |
| ナキウサギ | 山の草地や岩場 | 岩に隣接した場所を選んで移動する |
| トナカイ | 雪原、雪の斜面、山岳林 | 草地を好み、近くの先頭個体から離れると追従する |

4種とも既存の山岳・寒冷地の枠を共有します。`strata-spawns.toml` の `caps.alpine` の既定値は4です。各種の出現設定は `species.golden_eagle`、`species.alpine_ibex`、`species.pika`、`species.reindeer` です。`weight = 0` でその種の自然発生が止まります。

`strata-server.toml` の `spawnAlpineLife = false` で今回追加した4種だけを停止できます。`spawnRegionalLife` と、イヌワシには `spawnBirds` も適用します。

開発版です。岩場の判定、段差の設定、滑空の方向と停止、群れの先頭の交代を自動試験で確認します。実地形での出現頻度とゲーム画面上の外観は未確認です。

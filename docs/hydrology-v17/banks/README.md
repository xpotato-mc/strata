# V17.2　渓谷の石清水と河畔林

Strata 0.64.0-alpha.9（NeoForge 1.21.1）。新規ワールドで「Strata 河川試験 V17（実験用）」を選択する。既存の大陸と深海、通常ワールド、ボートの挙動は変更していない。

![落差41ブロックの滝から下流の河畔林と石清水](torrent.png)

シード 3153243115628326228、滝の下端 X=7713、Z=2624。中央右の細流は X=7787、Z=2615 の石清水から流れ込む。

![谷の両側から注ぐ石清水と支流の滝](gorge.png)

シード -3846172975890130645、滝の下端 X=-6656、Z=-3609。石清水と落差19ブロックの支流の滝が別々の地点で合流する。両図は生成したブロック列の上面を色分けした平面図。左から右が下流で、表示範囲は128×56ブロック。水色の細流は幅1の直線で、合流角と岸の形に改善の余地がある。

## 配置条件

- 岩壁のある渓流区間に短い流路を追加する。合流先は一つに限定し、流路の側面に水が抜ける候補を除く。石清水と高い岩壁から落ちる滝を区別する。
- 谷の形を手掛かりに岩相を選び、露頭に地層を出す。巨岩の一部を苔で覆い、乾いた岸にハンノキ、ブナ、倒木を置く。
- 水際から3ブロック以内、高さが水面から0〜3ブロックの乾いた岸に砂利と「川原の小石」（strata:river_pebbles）を置く。小石は衝突判定を持たない。

## 検証

[11シードの集計](banks.csv)では、対象渓谷の配置計画に立木746本、倒木227本、小石3,224か所、苔付きの岩面2,278か所を記録した。ワールド全域の値ではない。[流入地点](feeders.csv)は石清水17か所と落差16〜20ブロックの滝11か所。既存の滝27地点、3,718断面と巨岩による分流62件を再検査した。

計271チャンクを抽出してブロックと高さを照合した。GameTestでは水と岩の断面を試験場で再現し、41ブロックの直瀑、16＋16ブロックの二段滝、巨岩の分流、20ブロックの支流の滝を200・1,200ティック後に検査した。クライアントの描画や村との干渉は検査対象外。

[試験手順](../implementation.md)に従い11シードの climate15 を用意して実行する。

```sh
bash gradlew build regionalAudit -Pcurves
STRATA_HYDROLOGY=1 STRATA_LAB=1 STRATA_REGIONAL_BLOCKS=1 STRATA_GORGES=1 STRATA_CURVES=1 bash gradlew build runGameTestServer
javac -cp build/classes/java/main -d build/bankcheck docs/hydrology-v17/cascades/CascadeCheck.java
java -Xmx1400m -cp build/bankcheck:build/classes/java/main dev.xpotato.mc.strata.CascadeCheck build/hydro-survey/hydrology/*.climate15
```

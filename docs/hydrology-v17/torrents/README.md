# V17.2　巨岩を回り込む渓流

Strata 0.64.0-alpha.8（NeoForge 1.21.1）。「Strata 河川試験 V17（実験用）」の新規ワールドで確認する。旧試験セーブの未生成区画では境目が生じる可能性がある。既存の大陸と深海、通常ワールドの生成は変更しない。

![滝の直下から下流112ブロックを比較](compare.png)

上が alpha.7、下が alpha.8。どちらもシード 3153243115628326228、落差41の滝の下端（X=7713、Z=2624）から下流へ112ブロック、横断方向27ブロックを示す。左が上流。生成されたブロック列の診断図で、青は水深が深いほど濃く、灰色は新たに配置した安山岩を表す。水流の速さは示していない。

## 生成

1. 滝壺の外から下段の104ブロック先まで、渓流に分類された箇所に限定する。本流への昇格、近接する支流、滝などに遭遇したら手前で終了する。
2. 下流側の接続点から、地盤に収まる川の中心位置を上流へ逆算する。移動は1断面あたり最大1ブロック、元の軸から最大4ブロック。許容した範囲で岸の高さと曲がり方を評価する。水位はもとの断面から引き継ぐ。
3. 岸に張り出す岩と、水中から突き出す長さ3または5の巨岩を作る。巨岩の左右に通路があり、入口と出口がつながる場合だけ分流させる。岩の表層は安山岩で、地盤から連続している。
4. 水系全体の供給・排水、逆勾配、他水系との接触を再検査する。失敗時はその渓流を元の形に戻す。広域グラフに新しい支流や湧水は追加しない。

## 検証

[11シードの測定値](streams.csv)。27地点に計62か所の分流が生成された。元の中心線から水がなくなった断面は396。これには川の蛇行と岩の露出の両方が含まれる。水源2,160、水系1,663、直瀑23地点、二段瀑4地点の集計と滝壺の検査値は alpha.7 と一致した。

水源から滝下104ブロックまで延べ3,718断面を検査した。蛇行区間で断面の水位が下流に向かって上がらず、全水面が上流から到達可能で下流へ排水できること、各巨岩の両側がつながることを確認した。生成器を作り直し、逆順で並列要求した27区画の比較も一致した。

追加シード込み12シードで 214 チャンクの逆順再生成を検査した。NeoForge GameTest では生成断面を隔離した石と水の区画に再現し、200・1,200ティック後にシード 3153243115628326228 の巨岩（X=7806、Z=2626）の両側の水源、上下流の接続、岩の露出を確認した。同じ試験で落差41の直瀑と別シードの16+16の二段瀑も検査した。すべての岩で長時間のゲーム内試験を実施したわけではない。

分流は水路形状の変化であり、個々の流速や流量を再現する流体シミュレーションは含まない。岩の形状は2サイズが中心。植生、凍結、構造物、渓流のボート遡上は今回の検証範囲外。

## 再現

JDK 21 と V17.1 の気候ファイルを使う。比較図の旧版のみコミット 902bf0c の AtlasTerrain を優先して読み込む。

```sh
bash gradlew build regionalAudit -Pcurves
STRATA_HYDROLOGY=1 STRATA_LAB=1 STRATA_REGIONAL_BLOCKS=1 STRATA_GORGES=1 STRATA_CURVES=1 bash gradlew runGameTestServer
p=docs/hydrology-v17
cp=build/classes/java/main:build/classes/java/gameTest
mkdir -p build/torrent/old
javac -cp "$cp" -d build/torrent "$p/cascades/CascadeCheck.java" "$p/torrents/TorrentView.java"
java -Xmx1400m -cp "build/torrent:$cp" dev.xpotato.mc.strata.CascadeCheck build/hydro-survey/hydrology/*.climate15
git show 902bf0c:src/main/java/dev/xpotato/mc/strata/AtlasTerrain.java >build/torrent/old/AtlasTerrain.java
javac -cp "$cp" -d build/torrent/old build/torrent/old/AtlasTerrain.java
java -cp "build/torrent/old:build/torrent:$cp" dev.xpotato.mc.strata.TorrentView before build/torrent/old.png
java -cp "build/torrent:$cp" dev.xpotato.mc.strata.TorrentView after build/torrent/old.png
```

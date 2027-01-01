# V17.6　川幅に応じた中州と砂礫河原

Strata 0.64.0-alpha.13、NeoForge 1.21.1。新規ワールドの「Strata 河川試験 V17（実験用）」用。通常ワールドと大陸・深海プリセットには未統合。

## 同じ地点での比較

左が alpha.12、右が alpha.13。各96×96ブロック。生成器の地形データを上から見た図で、青は深いほど濃く、黄色は中州、ベージュは乾いた砂礫河原を表す。

![曲がりを通る分流と河原](bend.png)

シード -5080052278462367133、X=-1213、Z=-3317。斜めの本流に沿って分流を通した。曲がりの前後で中州の幅を変え、その外側の低地に砂礫を広げた。

![三つの中州](twin.png)

シード 3153243115628326228、X=5836、Z=-7552。本流を保ち、片側に一つ、対岸に二つの中州を配置した。対岸の二つの分流はそれぞれ独立に本流へ戻る。本流の直線が長いと左右の配置に規則性が見える。

## 地形の決め方

- 中心付近の5断面から流向を考慮した水面幅を求め、中央値を3〜15ブロックに制限する。水面幅に合わせて中州の候補長を決め、岸に収まらない場合は左右を入れ替えたり長さを縮めたりする。
- 渓流は対象外。大河または幅7以上の区間では対岸に短い中州を最大二つ試す。本流の水面と水深を維持し、同じ水位で再合流できる場所を選ぶ。離れた砂礫片や途中で別の流路に接する配置は棄却する。
- 分流から最大14ブロックまで連続した低地をたどる。表面の高さを下げるのは最大1ブロックで、水位を下回らない。砂利を中心に砂や粗い土を混ぜる。扇状地、露岩、湿地、既存の河岸地形を避ける。
- 生成時に形を確定する。時間経過による侵食・増水やボート挙動の変更は含まない。

## 広域検査

原点を中心に半径8192ブロックの正方形を11シードで検査した。[シード別集計](audit.csv)と[中州が三つ並ぶ地点](sites.csv)を参照。シードは符号付き64ビット整数なので、表計算ソフトでは文字列として読み込む。

| 推定水面幅 | 中州数 | 平均長 |
|---|---:|---:|
| 3〜5 | 1,051 | 14.6 |
| 6〜7 | 1,051 | 17.3 |
| 8〜15 | 776 | 19.4 |

長さは流向に近い座標軸に投影したブロック数。副次的な短い中州も含む。中州は前版の1,004個から2,878個に増加した。三つ並ぶ地点は292か所。分流の連結、再合流、水位、周囲の岸からの漏水、中州の陸続き、河原469,124列の重複と標高を検査した。扇状地の伏流27件と支流の接続記録（FEEDER）28件は前版と一致した。

NeoForge の GameTest では12シード、合計728チャンクを広域生成後に逆順で小領域から再生成し、ブロックのハッシュが一致した。各シードで中州が三つ並ぶ区間1か所と河原の2列を検査対象に加えた。必須テスト2件が成功した。乗船試験は実施していない。

## 再現方法

[準備手順](../implementation.md)に従い climate15 を配置する。旧版 42a9f06 の build/classes/java/main の絶対パスを OLD_CLASSES に設定する。次のコマンドはプロジェクトのルートから実行する。作図は水面上の座標を中心にする。

```bash
set -eo pipefail
dir=docs/hydrology-v17/shoals
out=build/shoals
mkdir -p "$out"
bash gradlew --offline build regionalAudit -Pcurves | tee "$out/regional.log"
(cd "$out" && python3 "../../$dir/summarize.py" < regional.log)
javac -cp build/classes/java/main -d "$out" "$dir/BarView.java"
grid=build/hydro-survey/hydrology/3153243115628326228.climate15
java -Xmx1200m -cp "$out:build/classes/java/main" dev.xpotato.mc.strata.BarView "$grid" 5836 -7552 new
java -Xmx1200m -cp "$out:$OLD_CLASSES" dev.xpotato.mc.strata.BarView "$grid" 5836 -7552 old
mv branches.png "$out/twin.png"
```

GameTest は専用コピーで次の環境変数を有効にする。

```bash
STRATA_HYDROLOGY=1 STRATA_LAB=1 STRATA_REGIONAL_BLOCKS=1 STRATA_GORGES=1 STRATA_CURVES=1 bash gradlew --offline build runGameTestServer
```

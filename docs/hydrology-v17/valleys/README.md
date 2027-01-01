# V17.2 初回試作　谷の断面

対象は 0.64.0-alpha.6 の河川試験プリセット。比較には新規ワールドを使う。V17.1 の試験ワールドで未生成区画に進むと旧地形との境目が出る可能性がある。

![谷の比較](examples.png)

生成結果の高さと水面を下流側から投影した図。岩の配色、地層の線、陰影は診断用の表現。ゲーム内の撮影画像ではない。座標は滝の下端を示す。

- 左は[高千穂峡](https://www.takachiho-kanko.info/sightseeing/18/)の水際に迫る岩壁を参考にした狭い谷。岩壁の下部は急に立ち上げ、上部は緩くつなぐ。
- 中央は[グレイシャー国立公園](https://home.nps.gov/glac/learn/nature/glacial-geology.htm)で見られるU字谷の広い谷底と急な側壁を取り入れた。
- 右は尾根が交互に張り出す谷。[シード3153243115628326228の例](fall.png)もこの型。X=7713、Z=2624 で落差41。

現段階では山の比高と岩棚の落差で断面を選ぶ。火山岩の分布や氷河の履歴を判定していない。滝の上下と中心から左右6ブロックは維持し、尾根の外側に向けて従来形状に戻す。水源、合流点、滝の位置と落差は変更しない。

[検査対象の滝](samples.csv) の changed_samples は流下方向4ブロックおき、横断方向1ブロックおきに比べた起伏の変更点数。乾いた谷の個数は含まない。

## 今後の景観設計

比較図では三例とも滝直下の川が細く直線的。今後は谷と水の両方を同じ横断面で評価する。狭い谷では岩壁直下の深い淵と岩の張り出し、広い谷では支谷の落ち口と礫のたまる谷底を優先する。山地の古い蛇行が刻まれた峡谷と、[釧路湿原](https://hokkaido.env.go.jp/kushiro/content/900144907.pdf)のように低勾配の氾濫原に旧河道が残る地形は別に扱う。上流の蛇行だけを理由に三日月湖を作らない。

## 再現

V17.1の気候ファイル11件とJDK 21を使用する。

```sh
bash gradlew build regionalAudit -Pcurves -PgorgeView=docs/hydrology-v17/valleys/fall.png
cp=build/classes/java/main:build/classes/java/gameTest
javac -cp "$cp" -d build/view172 docs/hydrology-v17/valleys/ValleyView.java
java -Xmx1500m -cp "build/view172:$cp" dev.xpotato.mc.strata.ValleyView
```

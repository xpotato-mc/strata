# Strata

Minecraft Java 1.21.1、NeoForge 21.1.268、Java 21。Core や Cultivation を入れずに動く森林・地形拡張の開発版。

### ウバメガシを育てる

森林、吹きさらしの森、花の森で探す。苗木で再植林でき、原木1個を板材4枚に加工できる。原木は通常のかまどで木炭になる。白炭用の窯はまだない。樹種の共有には c:logs/ubame_oak を使い、バニラのオークとは分ける。自然生成の対象は strata:has_ubame_oak バイオームタグで変更できる。

### リンゴとドングリ

ウバメガシの葉からは苗木と堆肥化できるドングリが出る。オークとダークオークでは、葉から出た通常のリンゴだけを同数のドングリと交換できる。苗木や棒、シルクタッチの葉は維持する。

config/strata-common.toml の oakDrops は次の3通り。変更後はワールドを開き直す。

| 値 | 動作 |
|---|---|
| AUTO | 既定。principia_cultivation:orchard_sources ブロックタグが空ならリンゴを維持。Cultivation 0.1.6-dev はこのタグと野生のリンゴ樹を提供する |
| VANILLA | オーク・ダークオークのリンゴを維持 |
| ACORNS | 果樹の有無にかかわらずドングリへ交換 |

既存の探索済み地域に野生樹は追加されない。データパックなどで果樹の入手経路を無効にした場合は VANILLA を推奨する。AUTO は入手可能性をタグで判定し、周囲のチャンクを探索しない。

### 開発

node tools/wood.mjs で登録データと16×16テクスチャを再生成し、--check で検証する。サーバー試験は ./gradlew build runGameTestServer を使う。大陸・高度・河川は[設計段階](https://github.com/xpotato-mc/design/tree/main/strata)で、この版は既存の地形生成器を変更しない。

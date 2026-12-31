## 試作 1 — 有限範囲の排水計画

通常プレイからは呼び出さない。Java 21、NeoForge 21.1.268。リポジトリ直下で以下を順に実行する。

```sh
./gradlew checkDrainage
STRATA_HYDROLOGY=1 ./gradlew runGameTestServer
./gradlew drainageAtlas
```

固定地形とランダム 500 地形で出口、逆勾配、閉路、合流、湖面、上流の短絡禁止を検査する。採取時だけ専用 GameTest と専用ワールドを使う。build/hydro-survey/hydrology に各 seed の grid と PNG が出る。ファイルは先頭行が幅・高さ・格子間隔・海面 Y、以降は北西から行優先で地表 Y・供給指標・水域フラグ（0 陸、1 水、2 海候補）。

![3153243115628326228 の流域試算](hydrology-preview.png)

左は標高と計画流路、右は出口ごとの色分け。灰色は未解決。下は白点の経路に沿う計画水面で、横軸は距離ではなく節点順。湖内は単一節点へ縮約し、内部の航路と距離は未計算。

原点から各方向 4096、64 間隔。大陸プリセットの基礎生成器から採取し、Strata 独自の地形加工・河道・村は未反映。調査端に達する連続水域に大陸度 -0.22 未満の標本があれば暫定的に海とする。外海を保証する広域解決は次段階。未確定の流域は採用しない。調査端の外から来る流入量も未計算。

供給は湿度から仮算出し、流路開始 240、湖面損失 18/格子。単一格子や深さ 1 以下の窪地は排水経路のみを求める。閉塞候補は供給が損失の半分以上かつ損失以下、鞍部から 1 段下げても全域が水没する場合だけ仮採用。詳細な水収支、湖岸の再計算、地形に応じた微細流路、ブロック配置は未実装。試算を生成件数や実際の河道長として扱わない。

### 6 シードの試算記録

各数値は格子点数。lakes は湖の候補数、longest は最大節点数。

```text
-5080052278462367133 ocean=4332 coastDrainage=5905 inland=508 unknown=5896 river=268 lakes={SOURCE=78, THROUGH=81, ISOLATED=42} longest=39
-731 ocean=51 coastDrainage=264 inland=243 unknown=16083 river=14 lakes={SOURCE=3, THROUGH=5, ISOLATED=35} longest=19
1331092576155797310 ocean=5255 coastDrainage=6741 inland=119 unknown=4526 river=275 lakes={SOURCE=89, THROUGH=83, ISOLATED=24} longest=60
3153243115628326228 ocean=8446 coastDrainage=5126 inland=168 unknown=2901 river=303 lakes={SOURCE=74, THROUGH=72, ISOLATED=20} longest=33
42 ocean=196 coastDrainage=512 inland=315 unknown=15618 river=29 lakes={SOURCE=11, THROUGH=7, TERMINAL=1, ISOLATED=40} longest=15
4993134318917478869 ocean=79 coastDrainage=189 inland=382 unknown=15991 river=4 lakes={SOURCE=1, THROUGH=2, ISOLATED=51} longest=8
```

# Principia: Strata 0.53.0-dev

Minecraft 1.21.1 / NeoForge

ヒグマ、ヘラジカ、ヨーロッパバイソン、ジャコウウシ、アフリカゾウ、バイソンは、野生でプレイヤーが4ブロック以内に近づくと足を止めて威嚇します。人を追跡しません。

- 威嚇開始から30 tick の猶予を設け、その後の30 tick 以内に接触距離にいる場合、最大1回だけ反撃します。基本ダメージは4です。ピースフルでは攻撃しません。
- 最接近時から0.25ブロックを超えて離れると、その遭遇では再び近づいても反撃しません。視線が切れるか範囲外に出ると威嚇を解除します。反撃後は120 tick の休止時間があります。
- サーバーの strata-spawns.toml の [behaviour] で defensiveEncounters、warningRadius、warningTicks、defensiveDamage、defenceCooldownTicks を変更できます。威嚇だけにする場合は defensiveDamage を0にしてください。
- 自然スポーン以外、名札付き、リード付きの個体は対象外です。出現数と捕食対象は変わりません。

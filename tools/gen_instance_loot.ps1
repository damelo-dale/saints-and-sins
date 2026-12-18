# Builds src/main/resources/data/saintsandsins/corinthio/items/instance_loot.json from tools/instance_loot.txt.
$root = Split-Path $PSScriptRoot -Parent
$src = Join-Path $PSScriptRoot 'instance_loot.txt'
$out = Join-Path $root 'src\main\resources\data\saintsandsins\corinthio\items\instance_loot.json'
$statKeys = @{ str='strength'; agi='agility'; sta='stamina'; int='intellect'; spi='spirit' }
$bonusKeys = @{ sp='spell_power'; ap='attack_power'; rap='ranged_attack_power'; crit='crit'; scrit='spell_crit'; hit='hit'; shit='spell_hit';
  haste='haste'; dodge='dodge'; parry='parry'; block='block'; bv='block_value'; def='defense'; mp5='mp5'; fr='fire_res'; frr='frost_res';
  nr='nature_res'; sr='shadow_res'; ar='arcane_res'; allr='all_res' }
function Parse-Pairs($txt, $keys) {
  $o = [ordered]@{}
  $toks = @(($txt.Trim() -split '\s+') | Where-Object { $_ })
  for ($i = 0; $i -lt $toks.Count; $i++) {
    $t = $toks[$i]
    if ($keys.ContainsKey($t) -and $i + 1 -lt $toks.Count) { $o[$keys[$t]] = [int]$toks[$i + 1]; $i++ }
    elseif ($t -match '^([a-z]+)(\d+)$' -and $keys.ContainsKey($Matches[1])) { $o[$keys[$Matches[1]]] = [int]$Matches[2] }
    else { throw "bad token $t" }
  }
  $o
}
function Get-Base($slot, $type, $ilvl, $name) {
  $tier = if ($ilvl -ge 70) { 'netherite' } elseif ($ilvl -ge 60) { 'diamond' } else { 'iron' }
  $piece = @{ head='helmet'; chest='chestplate'; legs='leggings'; feet='boots' }
  if ($piece.ContainsKey($slot)) {
    switch ($type) { 'cloth' { return "minecraft:leather_$($piece[$slot])" } 'leather' { return "minecraft:leather_$($piece[$slot])" }
      'mail' { return "minecraft:chainmail_$($piece[$slot])" } default { return "minecraft:${tier}_$($piece[$slot])" } }
  }
  switch ($slot) {
    'shoulder' { if ($type -in 'cloth','leather') { return 'minecraft:leather_horse_armor' } elseif ($ilvl -ge 60) { return 'minecraft:diamond_horse_armor' } else { return 'minecraft:iron_horse_armor' } }
    'wrist' { return @{ cloth='minecraft:string'; leather='minecraft:leather'; mail='minecraft:chain'; plate='minecraft:iron_ingot' }[$type] }
    'hands' { return @{ cloth='minecraft:rabbit_hide'; leather='minecraft:leather'; mail='minecraft:chain'; plate='minecraft:iron_ingot' }[$type] }
    'waist' { return @{ cloth='minecraft:string'; leather='minecraft:lead'; mail='minecraft:chain'; plate='minecraft:iron_ingot' }[$type] }
    'back' { return 'minecraft:gray_wool' }
    'neck' { return 'minecraft:gold_ingot' }
    'finger' { if ($ilvl -ge 60) { return 'minecraft:emerald' } else { return 'minecraft:gold_nugget' } }
    'trinket' {
      if ($name -match 'Crystal') { return 'minecraft:amethyst_shard' } if ($name -match 'Heart') { return 'minecraft:heart_of_the_sea' }
      if ($name -match 'Coal|Cinder') { return 'minecraft:coal' } if ($name -match 'Dice') { return 'minecraft:bone_meal' }
      if ($name -match 'Key') { return 'minecraft:tripwire_hook' } if ($name -match 'Purse') { return 'minecraft:bundle' }
      if ($name -match 'Mirror') { return 'minecraft:glass_pane' } if ($name -match 'Carving') { return 'minecraft:clay_ball' }
      return 'minecraft:ender_eye' }
  }
  switch ($type) {
    'sword' { return "minecraft:${tier}_sword" } 'dagger' { return 'minecraft:iron_sword' } 'mace' { return 'minecraft:mace' }
    'axe' { return "minecraft:${tier}_axe" } 'fist' { return 'minecraft:iron_ingot' } 'polearm' { return 'minecraft:trident' }
    'staff' { if ($ilvl -ge 60) { return 'minecraft:breeze_rod' } else { return 'minecraft:blaze_rod' } }
    'wand' { return 'minecraft:stick' } 'bow' { return 'minecraft:bow' } 'gun' { return 'minecraft:crossbow' } 'crossbow' { return 'minecraft:crossbow' }
    'shield' { return 'minecraft:shield' }
    'held' { if ($name -match 'Tankard|Tea') { return 'minecraft:flower_pot' } elseif ($name -match 'Cushion') { return 'minecraft:red_wool' } elseif ($name -match 'Stick|Abacus') { return 'minecraft:stick' } else { return 'minecraft:book' } }
  }
  throw "no base for $slot $type"
}
$items = New-Object System.Collections.Generic.List[object]
$ilvl = 0; $req = 0; $q = 'rare'
foreach ($line in Get-Content $src) {
  $l = $line.Trim()
  if ($l -eq '' -or $l.StartsWith('#')) { continue }
  if ($l.StartsWith('@')) { $p = $l.Substring(1).Trim() -split '\s+'; $ilvl = [int]$p[0]; $req = [int]$p[1]; $q = $p[2]; continue }
  $f = $l -split '\|' | ForEach-Object { $_.Trim() }
  $id, $name, $slot, $type, $stats, $bonus = $f[0..5]
  $flavor = if ($f.Count -gt 6) { $f[6] } else { '' }
  $o = [ordered]@{ id = $id; name = $name; base = (Get-Base $slot $type $ilvl $name); quality = $q; ilvl = $ilvl; req = $req; slot = $slot }
  if ($slot -in 'head','shoulder','chest','wrist','hands','waist','legs','feet') { $o.armor_type = $type }
  elseif ($type) { $o.weapon = $type }
  $o.stats = if ($stats) { Parse-Pairs $stats $statKeys } else { [ordered]@{} }
  $o.bonus = if ($bonus) { Parse-Pairs $bonus $bonusKeys } else { [ordered]@{} }
  if ($type -eq 'cloth') { $o.dye = 6044300 } elseif ($type -eq 'leather') { $o.dye = 8015405 }
  $o.bind = 'pickup'
  $o.drop = $false
  if ($slot -in 'trinket','finger' -or $q -eq 'epic' -and $slot -eq 'neck') { $o.unique = $true }
  if ($flavor) { $o.flavor = $flavor }
  $items.Add($o)
}
$json = '[' + "`n" + (($items | ForEach-Object { '  ' + (ConvertTo-Json $_ -Depth 5 -Compress) }) -join ",`n") + "`n]`n"
[IO.File]::WriteAllText($out, $json)
"$($items.Count) items -> $out"

#!/usr/bin/perl
# Classic-MMO loot progression for Saints & Sins. Run from the repo root:  perl tools/gen_loot_progression.pl
# Writes items/catalog_junk.json (grey vendor trash for every level band), items/catalog_white.json (worn white
# gear that drops from humanoids and monsters), items/catalog_tiers.json and item_sets/tiers.json (dungeon sets for
# the ten later callings, raid tier sets for all fifteen), and puts the set pieces into the boss loot tables.
# Safe to run again: it rewrites its own files and replaces the pieces it added to instance files.
use strict; use warnings; use JSON::PP;
my $D = 'src/main/resources/data/saintsandsins/corinthio';
my $J = JSON::PP->new->canonical->utf8;
sub rd { local $/; open my $f, '<:raw', shift or die $!; decode_json(<$f>) }
sub wr { my ($path, $list) = @_; open my $f, '>:raw', $path or die $!; print $f "[\n", join(",\n", map { '  ' . $J->encode($_) } @$list), "\n]\n"; close $f }

# ------------------------------------------------------------------ grey junk
my @bands = (15, 20, 25, 30, 35, 40, 45, 50, 55, 60);
my @beastAdj = qw(Chipped Mangy Scarred Thick Bristly Matted Coarse Grizzled Shaggy Ancient);
my @beastPart = ('Fang', 'Pelt', 'Claw', 'Hoof', 'Tail');
my @trinkets = (
  ['Bent Pewter Spoon', 'Torn Broadside', 'Cracked Snuff Box', 'Moldy Hardtack', 'Broken Pipe Stem'],
  ['Unmatched Shoe Buckle', 'Faded Love Letter', 'Bloodied Bandage', 'Dull Whetstone', 'Empty Powder Horn'],
  ['Tin Whistle', 'Chipped Stoneware Jug', 'Rusted Padlock', 'Waterlogged Almanac', 'Counterfeit Shilling'],
  ['Burned Tallow Stub', 'Greasy Playing Cards', 'Splintered Axe Handle', 'Tarnished Locket', 'Broken Spectacles'],
  ['Cracked Hand Mirror', 'Mouse-Eaten Psalter', 'Bent Horseshoe Nail', 'Stained Kerchief', 'Lead Musket Ball'],
  ['Moth-Eaten Glove', 'Dented Tin Lantern', 'Bundle of Tallies', 'Sour Jar of Mash', 'Rusted Bear Trap Spring'],
  ['Grave-Cold Coin', 'Brittle Finger Bone', 'Smudged Tax Roll', 'Cracked Bell Clapper', 'Ruined Silk Stocking'],
  ['Corroded Signet', 'Torn Indenture', 'Shattered Lens', 'Rotten Bridle', 'Empty Reliquary'],
  ['Blackened Rosary', 'Burst Wineskin', 'Charred Ledger', 'Tarnished Spur Rowel', 'Petrified Heel of Bread'],
  ['Crumbling Crown Shard', 'Seven-Sealed Wax Stub', 'Dragon-Singed Tabard', 'Defaced Idol', 'Fossil Tooth of Uncertain Origin']);
my @junk;
for my $i (0 .. $#bands) {
  my $lv = $bands[$i];
  my $sell = int(0.08 * $lv * $lv + 2 * $lv);
  for my $k (0 .. $#beastPart) {
    my $name = "$beastAdj[$i] $beastPart[$k]";
    (my $id = lc $name) =~ s/[^a-z]+/_/g;
    push @junk, { id => "junk_$id", name => $name, base => ('minecraft:bone', 'minecraft:rabbit_hide', 'minecraft:flint', 'minecraft:bone_meal', 'minecraft:string')[$k],
      quality => 'poor', ilvl => $lv, sell => int($sell * (0.8 + 0.1 * $k)), stack => 20, loot => 'beast' };
  }
  for my $k (0 .. 4) {
    my $name = $trinkets[$i][$k];
    (my $id = lc $name) =~ s/[^a-z]+/_/g; $id =~ s/_$//;
    push @junk, { id => "junk_$id", name => $name, base => ('minecraft:iron_nugget', 'minecraft:paper', 'minecraft:flint', 'minecraft:bread', 'minecraft:gold_nugget')[$k],
      quality => 'poor', ilvl => $lv, sell => int($sell * (0.9 + 0.1 * $k)), stack => 20, loot => 'monster' };
  }
}
wr("$D/items/catalog_junk.json", \@junk);

# ------------------------------------------------------------------ white gear: a worn copy of every green
my %cond = (cloth => 'Frayed', leather => 'Worn', mail => 'Rusted', plate => 'Dented');
my %wcond = (staff => 'Cracked', wand => 'Cracked', bow => 'Cracked', crossbow => 'Warped', held => 'Dented', shield => 'Battered', gun => 'Fouled', thrown => 'Blunted');
my @white;
for my $g (@{ rd("$D/items/catalog_green.json") }) {
  next if $g->{slot} =~ /^(neck|finger|back|trinket)$/;
  my $c = $g->{armor_type} ? $cond{ $g->{armor_type} } : ($wcond{ $g->{weapon} // '' } // 'Notched');
  my %w = map { $_ => $g->{$_} } grep { exists $g->{$_} } qw(armor_type base slot weapon dye);
  push @white, { %w, id => "worn_$g->{id}", name => "$c $g->{name}", quality => 'common', ilvl => $g->{ilvl} - 2,
    req => $g->{req} > 3 ? $g->{req} - 2 : 1, loot => 'monster' };
}
wr("$D/items/catalog_white.json", \@white);

# ------------------------------------------------------------------ dungeon and raid sets
my @slots = qw(head shoulder chest wrist hands waist legs feet);
my %piece = (
  cloth => [qw(Cowl Mantle Robe Cuffs Gloves Sash Leggings Slippers)],
  leather => [qw(Hood Shoulderpads Jerkin Bracers Gloves Belt Breeches Boots)],
  mail => [qw(Coif Spaulders Hauberk Wristguards Gauntlets Girdle Legguards Boots)],
  plate => [qw(Helm Pauldrons Breastplate Vambraces Gauntlets Waistguard Legplates Sabatons)]);
my %base = (
  cloth => [qw(leather_helmet leather_horse_armor leather_chestplate string rabbit_hide lead leather_leggings leather_boots)],
  leather => [qw(leather_helmet leather_horse_armor leather_chestplate leather leather lead leather_leggings leather_boots)],
  mail => [qw(chainmail_helmet iron_horse_armor chainmail_chestplate chain chain chain chainmail_leggings chainmail_boots)],
  plate => [qw(netherite_helmet diamond_horse_armor netherite_chestplate iron_ingot iron_ingot iron_ingot netherite_leggings netherite_boots)]);

# role: stats on each piece (proportions), the bonus every piece carries, and the set bonuses
my %role = (
  tank_str  => { stats => { strength => 2, stamina => 3 }, each => { defense => 2 } },
  melee_str => { stats => { strength => 3, stamina => 2, agility => 1 }, each => { crit => 0 } },
  melee_agi => { stats => { agility => 3, stamina => 2 }, each => {} },
  hybrid    => { stats => { strength => 2, agility => 2, stamina => 2 }, each => {} },
  ranged    => { stats => { agility => 3, stamina => 2, intellect => 1 }, each => { ranged_attack_power => 6 } },
  caster    => { stats => { intellect => 3, stamina => 2, spirit => 1 }, each => { spell_power => 6 } },
  devout    => { stats => { intellect => 2, stamina => 2, conviction => 2 }, each => { spell_power => 5 } },
  healer    => { stats => { intellect => 3, spirit => 2, stamina => 1 }, each => { mp5 => 1 } },
  support   => { stats => { agility => 2, intellect => 2, stamina => 2, conviction => 1 }, each => {} });
my %t0bonus = (
  tank_str => [{ count => 2, bonus => { armor => 40 } }, { count => 4, bonus => { defense => 6 } }, { count => 6, bonus => { block => 2 } }, { count => 8, stats => { stamina => 20 } }],
  melee_str => [{ count => 2, bonus => { attack_power => 40 } }, { count => 4, bonus => { hit => 1 } }, { count => 6, bonus => { crit => 2 } }, { count => 8, stats => { strength => 15 } }],
  melee_agi => [{ count => 2, bonus => { attack_power => 40 } }, { count => 4, bonus => { hit => 1 } }, { count => 6, bonus => { crit => 2 } }, { count => 8, stats => { agility => 15 } }],
  hybrid => [{ count => 2, bonus => { attack_power => 40 } }, { count => 4, bonus => { dodge => 1 } }, { count => 6, bonus => { crit => 2 } }, { count => 8, bonus => { speed => 5 } }],
  ranged => [{ count => 2, bonus => { ranged_attack_power => 40 } }, { count => 4, bonus => { hit => 1 } }, { count => 6, bonus => { crit => 2 } }, { count => 8, stats => { agility => 15 } }],
  caster => [{ count => 2, bonus => { spell_power => 23 } }, { count => 4, bonus => { spell_hit => 1 } }, { count => 6, bonus => { mp5 => 4 } }, { count => 8, bonus => { spell_crit => 2 } }],
  devout => [{ count => 2, bonus => { spell_power => 23 } }, { count => 4, stats => { conviction => 10 } }, { count => 6, bonus => { mp5 => 4 } }, { count => 8, bonus => { spell_crit => 2 } }],
  healer => [{ count => 2, bonus => { spell_power => 23 } }, { count => 4, bonus => { mp5 => 4 } }, { count => 6, stats => { spirit => 12 } }, { count => 8, bonus => { spell_crit => 2 } }],
  support => [{ count => 2, bonus => { attack_power => 30, spell_power => 12 } }, { count => 4, bonus => { dodge => 1 } }, { count => 6, stats => { conviction => 10 } }, { count => 8, bonus => { speed => 5 } }]);
my %t1bonus = (
  tank_str => [{ count => 3, bonus => { armor => 80, defense => 8 } }, { count => 5, bonus => { block => 3, parry => 1 } }, { count => 8, stats => { stamina => 35 } }],
  melee_str => [{ count => 3, bonus => { attack_power => 70 } }, { count => 5, bonus => { crit => 2, hit => 1 } }, { count => 8, stats => { strength => 30 } }],
  melee_agi => [{ count => 3, bonus => { attack_power => 70 } }, { count => 5, bonus => { crit => 2, hit => 1 } }, { count => 8, stats => { agility => 30 } }],
  hybrid => [{ count => 3, bonus => { attack_power => 70 } }, { count => 5, bonus => { crit => 2, dodge => 1 } }, { count => 8, bonus => { speed => 8 } }],
  ranged => [{ count => 3, bonus => { ranged_attack_power => 70 } }, { count => 5, bonus => { crit => 2, hit => 1 } }, { count => 8, stats => { agility => 30 } }],
  caster => [{ count => 3, bonus => { spell_power => 40 } }, { count => 5, bonus => { spell_crit => 2, spell_hit => 1 } }, { count => 8, bonus => { spell_power => 50 } }],
  devout => [{ count => 3, bonus => { spell_power => 40 } }, { count => 5, stats => { conviction => 20 } }, { count => 8, bonus => { spell_power => 45, mp5 => 6 } }],
  healer => [{ count => 3, bonus => { spell_power => 40 } }, { count => 5, bonus => { mp5 => 8 } }, { count => 8, bonus => { spell_crit => 3, spell_power => 30 } }],
  support => [{ count => 3, bonus => { attack_power => 50, spell_power => 20 } }, { count => 5, stats => { conviction => 20 } }, { count => 8, bonus => { speed => 8, dodge => 2 } }]);

# id, set name, piece prefix, armour, role, closing text
my @t0 = (
  ['circuit', "Circuit Rider's Garb", "Circuit Rider's", 'leather', 'support', 'The rider is always on the next ridge: +5% run speed.'],
  ['krak', 'Bulwark of Krak', 'Krak', 'plate', 'devout', 'Our lords the sick are served first: +2% spell crit.'],
  ['hallguard', "Hall-Guard's Byrnie", "Hall-Guard's", 'mail', 'melee_str', 'The ring-giver keeps faith with those who keep his hall.'],
  ['overmountain', "Over-Mountain Man's Mail", 'Over-Mountain', 'mail', 'ranged', 'They came over the mountain at night and nobody heard them.'],
  ['stillkeeper', "Stillkeeper's Leathers", "Stillkeeper's", 'leather', 'melee_agi', 'Smells of mash and woodsmoke. The revenuers never found the still.'],
  ['deepseam', 'Deep Seam Harness', 'Deep Seam', 'mail', 'tank_str', 'A collier hears the roof before it falls.'],
  ['fairday', 'Fair-Day Finery', 'Fair-Day', 'leather', 'caster', 'Saved for the fair, and the only good clothes a fiddler owns: +2% spell crit.'],
  ['runecaster', "Runecaster's Weeds", "Runecaster's", 'cloth', 'healer', 'What is written cannot be unwritten: +2% spell crit.'],
  ['anchorhold', 'Anchorhold Sackcloth', 'Anchorhold', 'cloth', 'devout', 'All shall be well: +2% spell crit.'],
  ['steelbonnet', 'Steel Bonnet Jack', 'Steel Bonnet', 'mail', 'hybrid', 'Ride by moonlight: +5% run speed.']);
my @t1 = (
  ['silenebane', 'Silenebane Plate', 'Silenebane', 'plate', 'tank_str', 'The second dragon falls as the first did.'],
  ['midnight_road', 'Garb of the Midnight Road', 'Midnight Road', 'leather', 'melee_agi', 'Nobody on the road at midnight is there by accident.'],
  ['witchfire', 'Witchfire Regalia', 'Witchfire', 'cloth', 'caster', 'The candle, the poppet and the thread: +50 spell power.'],
  ['gilded_tongue', 'Gilded Tongue Regalia', 'Gilded Tongue', 'cloth', 'caster', 'Say it as though it were already true: +50 spell power.'],
  ['elderroot', 'Elderroot Vestments', 'Elderroot', 'mail', 'healer', 'The Elders listen to the oldest roots.'],
  ['good_tidings', 'Raiment of Good Tidings', 'Good Tidings', 'leather', 'support', 'How beautiful upon the mountains are the feet: +8% run speed.'],
  ['siege_of_acre', 'Plate of the Siege of Acre', 'Acre', 'plate', 'devout', 'The Hospital held the last tower.'],
  ['maldon', 'Byrnie of Maldon', 'Maldon', 'mail', 'melee_str', 'Mind must be the firmer, heart the keener.'],
  ['kings_mountain', 'Kings Mountain Mail', 'Kings Mountain', 'mail', 'ranged', 'Every tree on the ridge had a rifle behind it.'],
  ['white_lightning', 'White Lightning Leathers', 'White Lightning', 'leather', 'melee_agi', 'Clear as spring water and twice as dangerous.'],
  ['red_bandana', 'Red Bandana Harness', 'Red Bandana', 'mail', 'tank_str', 'The miners tied red bandanas on so they would know each other.'],
  ['soldiers_joy', "Soldier's Joy Finery", "Soldier's Joy", 'leather', 'caster', 'Every fiddler knows it, and every soldier dances to it.'],
  ['weird_sisters', "Weird Sisters' Weave", "Weird Sisters'", 'cloth', 'healer', 'Spun, measured and cut.'],
  ['showings', 'Habit of the Showings', 'Showings', 'cloth', 'devout', 'All manner of thing shall be well.'],
  ['hot_trod', 'Hot Trod Jack', 'Hot Trod', 'mail', 'hybrid', 'Follow the raiders with a burning turf on a spear: +8% run speed.']);

my (@tierItems, @tierSets, %t0BySlot, %t1BySlot);
sub mkset {
  my ($row, $quality, $ilvl, $req, $bon, $bySlot) = @_;
  my ($id, $sname, $prefix, $armor, $rl, $text) = @$row;
  my @ids;
  for my $s (0 .. 7) {
    my $iid = "${id}_" . lc $piece{$armor}[$s];
    push @ids, $iid;
    push @{ $bySlot->{ $slots[$s] } }, $iid;
    my $it = { id => $iid, name => "$prefix $piece{$armor}[$s]", base => "minecraft:$base{$armor}[$s]", quality => $quality, ilvl => $ilvl, req => $req,
      slot => $slots[$s], armor_type => $armor, set => $id, bind => 'pickup', drop => JSON::PP::false, stats => { %{ $role{$rl}{stats} } } };
    my %each = %{ $role{$rl}{each} }; delete $each{$_} for grep { !$each{$_} } keys %each;
    $it->{bonus} = \%each if %each;
    push @tierItems, $it;
  }
  my @b = map { { %$_ } } @{ $bon->{$rl} };
  $b[-1]{text} = $text;
  push @tierSets, { id => $id, name => $sname, items => \@ids, bonuses => \@b };
}
mkset($_, 'rare', 60, 56, \%t0bonus, \%t0BySlot) for @t0;
mkset($_, 'epic', 66, 60, \%t1bonus, \%t1BySlot) for @t1;
wr("$D/items/catalog_tiers.json", \@tierItems);
wr("$D/item_sets/tiers.json", \@tierSets);

# ------------------------------------------------------------------ into the boss loot tables
my %mine = map { $_->{id} => 1 } @tierItems;
sub place {
  my ($file, $map, $extraDrop) = @_;
  my $inst = rd("$D/instances/$file");
  for my $b (keys %{ $inst->{bosses} }) {
    my $bd = $inst->{bosses}{$b};
    my $had = grep { $mine{$_} } @{ $bd->{loot} };
    $bd->{loot} = [ grep { !$mine{$_} } @{ $bd->{loot} } ];
    $bd->{drops} -= ($bd->{tier_drop} // 0) if $had;
    delete $bd->{tier_drop};
    my @add = map { @{ $map->{$_} // [] } } @{ $bd->{tier_slots} // [] };
    next unless @add;
    push @{ $bd->{loot} }, @add;
    if ($extraDrop) { $bd->{drops} += $extraDrop; $bd->{tier_drop} = $extraDrop }
  }
  open my $f, '>:raw', "$D/instances/$file" or die $!; print $f JSON::PP->new->canonical->utf8->pretty->encode($inst); close $f;
}
# which slots each boss drops (stored in the instance file so a rerun keeps it)
sub slots { my ($file, %s) = @_; my $inst = rd("$D/instances/$file"); $inst->{bosses}{$_}{tier_slots} = $s{$_} for keys %s;
  open my $f, '>:raw', "$D/instances/$file" or die $!; print $f JSON::PP->new->canonical->utf8->pretty->encode($inst); close $f }
slots('greeds_vault.json', hoard_warden => [qw(head chest)], tallyman => [qw(waist wrist)], usury => [qw(hands feet)], wager_keeper => [qw(legs shoulder)]);
slots('sevenfold_temple.json', envy => ['wrist'], gluttony => ['waist'], greed => ['hands'], lust => ['feet'], sloth => ['shoulder'], wrath => ['chest'], pride => ['legs']);
slots('silenes_lair.json', silene => ['head']);
place('greeds_vault.json', \%t0BySlot, 0);
place('sevenfold_temple.json', \%t1BySlot, 1);
place('silenes_lair.json', \%t1BySlot, 1);

# ------------------------------------------------------------------ world epics bind when equipped
my $ep = rd("$D/items/catalog_epic.json");
for (@$ep) { $_->{bind} = 'equip' if !exists $_->{drop} || $_->{drop} }
wr("$D/items/catalog_epic.json", $ep);

printf "junk %d, white %d, set pieces %d, sets %d\n", scalar @junk, scalar @white, scalar @tierItems, scalar @tierSets;

#!/usr/bin/perl
# Classic-MMO bags for Saints & Sins. Run from the repo root:  perl tools/gen_bags.pl
# Writes items/bags.json, adds the tailoring recipes, puts the plain bags on every general-goods vendor and the
# raid bag on a Greed's Vault boss. Safe to run again.
use strict; use warnings; use JSON::PP;
my $D = 'src/main/resources/data/saintsandsins/corinthio';
my $J = JSON::PP->new->canonical->utf8;
sub rd { local $/; open my $f, '<:raw', shift or die $!; decode_json(<$f>) }
sub wrl { my ($path, $list) = @_; open my $f, '>:raw', $path or die $!; print $f "[\n", join(",\n", map { '  ' . $J->encode($_) } @$list), "\n]\n"; close $f }
sub wrp { my ($path, $o) = @_; open my $f, '>:raw', $path or die $!; print $f JSON::PP->new->canonical->utf8->pretty->encode($o); close $f }

my $F = JSON::PP::false;
my @bags = (
  # vendor bags
  { id => 'tow_sack', name => 'Tow Sack', base => 'minecraft:rabbit_hide', quality => 'common', ilvl => 5, bag_slots => 6, buy => 100, sell => 25, drop => $F },
  { id => 'drovers_poke', name => "Drover's Poke", base => 'minecraft:leather', quality => 'common', ilvl => 15, bag_slots => 8, buy => 500, sell => 125, drop => $F },
  { id => 'peddlers_satchel', name => "Peddler's Satchel", base => 'minecraft:leather', quality => 'common', ilvl => 25, bag_slots => 10, buy => 2500, sell => 625, drop => $F },
  { id => 'packhorse_pannier', name => 'Packhorse Pannier', base => 'minecraft:leather', quality => 'common', ilvl => 35, bag_slots => 12, buy => 10000, sell => 2500, drop => $F },
  # tailored
  { id => 'tow_linen_bag', name => 'Tow-Linen Bag', base => 'minecraft:white_wool', quality => 'common', ilvl => 9, bag_slots => 6, sell => 25, drop => $F },
  { id => 'linsey_woolsey_bag', name => 'Linsey-Woolsey Bag', base => 'minecraft:brown_wool', quality => 'common', ilvl => 17, bag_slots => 8, sell => 100, drop => $F },
  { id => 'worsted_pack', name => 'Worsted Pack', base => 'minecraft:gray_wool', quality => 'common', ilvl => 30, bag_slots => 10, sell => 500, drop => $F },
  { id => 'silkweed_bag', name => 'Silkweed Bag', base => 'minecraft:light_gray_wool', quality => 'common', ilvl => 45, bag_slots => 12, sell => 1250, drop => $F },
  { id => 'hexweave_bag', name => 'Hexweave Bag', base => 'minecraft:purple_wool', quality => 'common', ilvl => 55, bag_slots => 14, sell => 2500, drop => $F },
  # world and raid drops
  { id => 'tinkers_pack', name => "Tinker's Pack", base => 'minecraft:leather', quality => 'uncommon', ilvl => 25, bag_slots => 10, sell => 600, loot => 'monster' },
  { id => 'wayfarers_knapsack', name => "Wayfarer's Knapsack", base => 'minecraft:leather', quality => 'rare', ilvl => 45, bag_slots => 16, sell => 2500, loot => 'monster' },
  { id => 'bottomless_purse_of_usury', name => 'Bottomless Purse of Usury', base => 'minecraft:leather', quality => 'epic', ilvl => 60, bag_slots => 18, sell => 5000, bind => 'pickup', drop => $F,
    flavor => 'It has never once been full.' },
);
$_->{stack} = 1 for @bags;
wrl("$D/items/bags.json", \@bags);

# tailoring recipes: [cloth bolt, thread, bolts, threads, skill]
my @rec = (['tow_linen_bag', 'bolt_of_tow_linen', 'coarse_thread', 3, 3, 45], ['linsey_woolsey_bag', 'bolt_of_linsey', 'fine_thread', 4, 2, 85],
           ['worsted_pack', 'bolt_of_worsted', 'fine_thread', 4, 3, 150], ['silkweed_bag', 'bolt_of_silkweed', 'silken_thread', 4, 2, 225],
           ['hexweave_bag', 'bolt_of_hexweave', 'silken_thread', 5, 2, 260]);
my $r = rd("$D/professions/recipes.json");
my %mine = map { ("tailoring_$_->[0]" => 1) } @rec;
@$r = grep { !$mine{ $_->{id} } } @$r;
for (@rec) {
  my ($id, $bolt, $thread, $nb, $nt, $sk) = @$_;
  push @$r, { id => "tailoring_$id", prof => 'tailoring', product => $id, count => 1, reagents => { $bolt => $nb, $thread => $nt },
    skill => [ map { $_ > 300 ? 300 : $_ } ($sk, $sk + 25, $sk + 45, $sk + 65) ], cost => int($sk * $sk / 20) };
}
wrl("$D/professions/recipes.json", $r);

# general-goods vendors sell the plain bags (by the vendor's level: what its ammo suggests)
my $staff = rd("$D/npcs/town_staff.json");
my %plain = map { $_ => 1 } qw(tow_sack drovers_poke peddlers_satchel packhorse_pannier);
for my $n (@$staff) {
  next unless ($n->{role} // '') eq 'general' && $n->{vendor};
  my @v = grep { !$plain{$_} } @{ $n->{vendor} };
  my $hi = grep { /ironwood_bodkin|rifled_slug/ } @v;
  my $mid = grep { /broadhead_shaft|heavy_ball/ } @v;
  push @v, 'tow_sack', 'drovers_poke';
  push @v, 'peddlers_satchel' if $mid || $hi;
  push @v, 'packhorse_pannier' if $hi;
  $n->{vendor} = \@v;
}
wrl("$D/npcs/town_staff.json", $staff);

# the Tallyman in Greed's Vault keeps the bottomless purse
my $gv = rd("$D/instances/greeds_vault.json");
my $tl = $gv->{bosses}{tallyman}{loot};
push @$tl, 'bottomless_purse_of_usury' unless grep { $_ eq 'bottomless_purse_of_usury' } @$tl;
wrp("$D/instances/greeds_vault.json", $gv);
print "bags ", scalar @bags, ", recipes ", scalar @rec, "\n";

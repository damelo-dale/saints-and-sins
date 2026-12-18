# Gives each town and profession staff NPC a people (race) that fits where they live, a matching look ("looks:<race>:...")
# and a name from that people (see tools/historical_names.json). Keeps each NPC's gender. Fixed seed, so it is repeatable.
# Usage: perl tools/assign_staff.pl tools/historical_names.json <gender-source.json>... -- <staff.json>...
use strict; use warnings; use JSON::PP;
my $namesFile = shift; my (@genderSrc, @files); my $sep = 0;
for (@ARGV) { if ($_ eq '--') { $sep = 1; next } push @{ $sep ? \@files : \@genderSrc }, $_ }
sub slurp { local $/; open my $f, '<:encoding(UTF-8)', shift or die $!; my $s = <$f>; close $f; $s }
my $N = JSON::PP->new->decode(slurp($namesFile));
my %fem = map { $_ => 1 } qw(Ada Aldie Arletta Arminta Bertie Beulah Bonnie Cass Cassie Cleta Cordie Dacey Delphia Delphie Dessie Dovie Ellender Elva Etta Florrie Flossie Fronia Fronie Hassie Hattie Hettie Ila Junie Kizzie Leora Lettie Lula Mahala Mattie Minta Mintie Mollie Nell Ora Orpha Ottie Pearlie Rhoda Rilda Rilla Ruthie Sabra Sudie Tennie Tessie Ulla Ursie Vada Vadie Viney Willa Zelphia Zora);
my %female;   # npc id -> 1 if female, read from the original hand-made names
for my $g (@genderSrc) { for my $e (@{ JSON::PP->new->decode(slurp($g)) }) { my ($first) = split / /, $e->{name}; $female{$e->{id}} = $fem{$first} ? 1 : 0 } }
srand(1914);
my %used;
sub pick { my $l = shift; $l->[int rand @$l] }
sub weighted { my $w = shift; my $t = 0; $t += $_ for values %$w; my $r = rand $t;
  for my $k (sort keys %$w) { $r -= $w->{$k}; return $k if $r < 0 } (sort keys %$w)[0] }
my %dark = map { $_ => 1 } qw(abraham greek roman lumbee chinese moor ethiopian philistine);
sub name_for { my ($race, $f) = @_; my $sx = $f ? 'female' : 'male';
  my $P = $N->{peoples};
  if (my $mix = $N->{fantasy}{$race}) { my $c = weighted($mix); my $L = $P->{$c};
    return pick($L->{$sx}) . ' ' . pick($L->{bynames}) if $c eq 'old_english';
    return pick($L->{$sx}) . ($f ? ' ingen ' : ' mac ') . pick($L->{fathers}) if $c eq 'old_gaelic';
    return pick($L->{$sx}) . ' ' . pick($L->{surnames}) }
  # English-descended mountain families: half the Anglo-Saxons carry early American names
  if ($race eq 'saxon' && rand() < 0.5) { my $A = $P->{old_american}; return pick($A->{$sx}) . ' ' . pick($A->{surnames}) }
  my $L = $P->{$race};
  return pick($L->{surnames}) . ' ' . pick($L->{$sx}) if $race eq 'chinese';
  return pick($L->{$sx}) . ' ' . pick($L->{male}) if $race eq 'ethiopian';
  return pick($L->{$sx}) . ' of ' . pick($L->{cities}) if $race eq 'philistine';
  return pick($L->{$sx}) . ' ' . pick($L->{surnames}) }
sub looks { my ($race, $f) = @_;
  my $old = rand() < 0.2;
  my $eyes = $dark{$race} ? pick([0, 0, 0, 1, 5]) : int rand 6;
  my $hairC = $old ? pick([6, 7]) : $dark{$race} ? pick([0, 0, 1]) : int rand 6;
  my $hair = $f ? pick([2, 3, 4, 6]) : pick([0, 1, 1, 2, 3, 6]);
  my $beard = $f ? 0 : int rand 4;
  join(',', int rand 5, int rand 4, $eyes, $hair, $hairC, $beard, int rand 10, int rand 10, $f ? 1 : 0, int rand 4) }
my %count;
for my $file (@files) {
  my @lines = split /(?<=\n)/, slurp($file); my $n = 0;
  for (@lines) {
    next unless /"id": ?"([a-z0-9_]+)"/; my $id = $1;
    my $place;
    if (/"town": ?"([^"]+)"/) { (my $t = $1) =~ s/\\u0027/'/g; $place = $N->{towns}{$t} }
    unless ($place) { for my $p (keys %{ $N->{id_prefixes} }) { $place = $N->{id_prefixes}{$p} if index($id, $p) == 0 } }
    die "no place for $id" unless $place;
    my $f = $female{$id} // 0;
    my $race = weighted($N->{places}{$place});
    my $name; for (1..200) { $name = name_for($race, $f); last unless $used{$name}++ }
    s/("name": ?")[^"]*"/$1$name"/;
    my $skin = "looks:$race:" . looks($race, $f);
    s/("skin": ?")[^"]*"/$1$skin"/;
    $count{$place}{$race}++; $n++;
  }
  open my $o, '>:encoding(UTF-8)', $file or die; print $o @lines; close $o;
  print "$file: $n NPCs\n";
}
for my $p (sort keys %count) { print "$p: ", join(', ', map { "$_ $count{$p}{$_}" } sort { $count{$p}{$b} <=> $count{$p}{$a} } keys %{ $count{$p} }), "\n" }

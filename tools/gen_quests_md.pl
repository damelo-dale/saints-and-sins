use JSON::PP; my $J=JSON::PP->new; my ($qd,$nd,$out)=@ARGV; my %N;
sub rd { local $/; open my $f,'<:raw',shift or die; $J->decode(<$f>) }
for my $f (glob "$nd/*.json") { my $j=rd($f); my @l = ref $j eq 'ARRAY' ? @$j : ref $j->{npcs} eq 'ARRAY' ? @{$j->{npcs}} : (); for (@l){ next unless ref $_ eq 'HASH' && $_->{id}; $N{$_->{id}}=$_->{name} if $_->{name} } }
my %T; my @all; my %file=(aquillar=>'Aquillar',ashen=>'The Ashen',contracts=>'Contracts',faction_starts=>'Faction starts',mishi=>'The Mishi',neutral=>'Neutral',sons_of_st_george=>'Sons of St. George',wheel=>'The Wheel',sword_prologue=>'The Sword: prologue',sword_aquillar=>'The Sword: Aquillar path',sword_ashen=>'The Sword: Ashen path',sword_mishi=>'The Sword: Mishi path',sword_sons=>'The Sword: Sons path',sword_wheel=>'The Sword: Wheel path',field_work=>'Field work: escorts, defences, dailies and more',three_forks=>'Three Forks (levels 2 to 12)');
my @order=qw(sword_prologue faction_starts three_forks aquillar sword_aquillar sons_of_st_george sword_sons wheel sword_wheel mishi sword_mishi ashen sword_ashen neutral contracts field_work);
{ my %seen=map{$_=>1}@order; for my $f (sort glob "$qd/*.json"){ (my $b=$f)=~s{.*/|\.json$}{}g; push @order,$b unless $seen{$b}; $file{$b}//=$b } }
for my $b (@order){ my $j=rd("$qd/$b.json"); $j=[$j] if ref $j eq 'HASH'; $T{$_->{id}}=$_->{title} for @$j; push @all,[$b,$j] }
sub nm { my $t=shift; $t//= ''; return join(" or ", map { nm($_) } split /\|/, $t) if $t=~/\|/; $t=~s/^(minecraft|corinthio)://; $t=~s/_/ /g; $t }
sub who { my $i=shift; return '' unless defined $i; $N{$i} // nm($i) }
open O,'>:utf8',$out; print O "# Quests in Saints & Sins\n\nGenerated from `src/main/resources/data/saintsandsins/corinthio/quests/`. Each quest's steps must all be done before it can be turned in.\n";
my $n=0;
for (@all){ my ($b,$j)=@$_; print O "\n## $file{$b} (".scalar(@$j).")\n";
 for my $q (@$j){ $n++;
  my @m; push @m,"from **".who($q->{giver})."**"; push @m,"turn in to **".who($q->{turn_in})."**" if $q->{turn_in} && $q->{turn_in} ne ($q->{giver}//'');
  push @m,"level $q->{min_level}+" if $q->{min_level}; push @m,"repeats ".$q->{repeat} if $q->{repeat}; push @m,"breadcrumb" if $q->{breadcrumb}; push @m,"starts from a ".nm($q->{starter}).", dropped by ".nm($q->{starter_from})." (".int(($q->{starter_chance}//0.05)*100)."% chance)" if $q->{starter}; $m[0]="no giver" if !$q->{giver}; push @m,"faction: ".nm($q->{faction}) if $q->{faction};
  my $r=$q->{requires}; $r=[$r] if defined $r && !ref $r; push @m,"after ".join(' and ',map{"*".($T{$_}//$_)."*"}@$r) if $r && @$r;
  my $x=$q->{excludes}; push @m,"can't be taken with ".join(', ',map{"*".($T{$_}//$_)."*"}@$x) if $x && @$x;
  print O "\n**$q->{title}**: ",join('; ',@m),"\n";
  my $i=0; for my $o (@{$q->{objectives}}){ $i++; my $t=$o->{type}; my $c=$o->{count}//1; my $d;
   if($t eq 'kill'){ my $s=$o->{spawn}; $d = $s ? "Kill ".($c>1?"$c x ":"")."**$s->{name}** (level ".($s->{level}//'?')." ".nm($s->{entity}).", spawned at $s->{at})" : "Kill $c ".nm($o->{target}) }
   elsif($t eq 'collect'){ $d="Collect $c ".nm($o->{target}); $d.=", dropped by ".nm($o->{from}).($o->{chance} && $o->{chance}<1 ? " (".int($o->{chance}*100)."% chance)":"") if $o->{from} }
   elsif($t eq 'talk'){ $d="Talk to **".who($o->{target})."**" }
   elsif($t eq 'explore'){ $d="Reach ".nm($o->{target}).($o->{radius}?" (within $o->{radius} blocks)":"") }
   elsif($t eq "use"){ $d="Use the ".nm($o->{item}).($o->{target}=~/^(xz:|-?\d)/ ? " at $o->{target}" : " on ".($o->{count}//1)." ".nm($o->{target})) }
   elsif($t eq "escort"){ $d="Escort **$o->{spawn}{name}** from $o->{spawn}{at} to $o->{target}, through ".scalar(@{$o->{waves}||[]})." ambushes" }
   elsif($t eq "defend"){ $d="Hold $o->{target} (within ".($o->{radius}//30)." blocks) for ".($o->{count}//60)." seconds against waves every ".($o->{every}//20)." s" }
   elsif($t eq "progress"){ $d="Fill a progress bar to 100% by killing near $o->{target}: ".join(", ",map{nm($_->{target})." +$_->{value}%"}@{$o->{parts}}) }
   else { $d="$t ".nm($o->{target}) }
   $d.=". *\"$o->{label}\"*" if $o->{label}; print O "$i. $d\n" } } }
print O "\n$n quests in all.\n"; print "$n\n";

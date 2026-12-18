# Builds src/tools/plans/territory-plan.json: the proposed territories, castles, settlements and roads, for review in
# the map editor (corinthio-plan-map.bat). It starts from the live map-edits.json and does not change it.
use strict; use warnings; use JSON::PP;
my ($src, $out) = @ARGV;
my $J = JSON::PP->new->utf8->canonical->indent;
my $m = do { local $/; open my $f, '<:raw', $src or die $!; $J->decode(<$f>) };
my %F = map { $_->{id} => $_ } @{ $m->{features} };
my %S = map { $_->{id} => $_ } @{ $m->{shapes} };
sub feat { my ($id, $name, $type, $fac, $x, $z, $r, $note) = @_;
  my $f = $F{$id} //= do { my $n = { id => $id, geom => 'circle' }; push @{ $m->{features} }, $n; $n };
  @$f{qw(name type faction cx cz r note)} = ($name, $type, $fac, $x, $z, $r, $note); }
sub shape { my ($id, $type, $kind, $name, $color, $note, @pts) = @_;
  my $s = $S{$id} //= do { my $n = { id => $id }; push @{ $m->{shapes} }, $n; $n };
  @$s{qw(type kind name color note pts)} = ($type, $kind, $name, $color, $note, [@pts]); }

# ---------------------------------------------------------------- realms
@{ $m->{shapes} } = grep { $_->{id} ne 'settle18' } @{ $m->{shapes} };   # the Order no longer holds a march of its own
shape('settle11', 'area', 'realm:aquillar', 'The Crown lands of the Aquillar', '#4f8fe8',
  'Most of Corinthio: the New River basin, the Watauga from Foscoe down to Matney, Cove Creek, the north hollows, the escarpment and the lowland foot of the turnpike. The Sons of St. George serve the crown and live inside its towns and castles.',
  [-9300,-12206],[13045,-12206],[13045,12206],[-8600,12206],[-7700,10400],[-7300,8600],[-7000,7900],[-5200,8600],[-3500,8200],[-2900,6900],[-3600,5300],[-5600,5000],[-4300,4300],[-3700,2800],[-4200,1500],[-5600,900],[-7300,600],[-6900,-1000],[-7600,-2300],[-8300,-3600],[-9300,-5600]);
shape('settle25', 'area', 'realm:wheel', "The Elders' Country", '#4fc27a',
  "The high west: Beech Creek, Beech Mountain, the Elk valley and Sugar Mountain. Its trade runs down the Elk and out of the realm, past every Hern toll.",
  [-13045,-12206],[-9300,-12206],[-9300,-5600],[-8300,-3600],[-7600,-2300],[-6900,-1000],[-7300,600],[-6900,2400],[-7600,4200],[-8400,5600],[-9200,6900],[-11000,7900],[-13045,8200]);
shape('settle34', 'area', 'realm:mishi', "The Devils' Country", '#a45ad0',
  "The Seven Devils ridge, Grandfather's western foothills, Linville Gap and the upper Linville valley. The Mishi hold the south road out of the realm and charge its travellers in coin or in sin.",
  [-7300,600],[-5600,900],[-4200,1500],[-3700,2800],[-4300,4300],[-5600,5000],[-6800,6600],[-7000,7900],[-7300,8600],[-7700,10400],[-8600,12206],[-13045,12206],[-13045,8200],[-11000,7900],[-9200,6900],[-8400,5600],[-7600,4200],[-6900,2400]);
shape('plan_wild', 'area', 'wild', 'Grandfather (held by no one)', '#9aa0a6',
  'Too high and too wild to hold. The Snallygaster nests on it.',
  [-5600,5000],[-3600,5300],[-2900,6900],[-3500,8200],[-5200,8600],[-7000,7900],[-6800,6600]);
shape('plan_forest', 'area', 'forest', "The King's Forest of Flat Top", '#2f6b3a',
  "A royal forest under forest law, like the New Forest or Sherwood: the deer are the king's, and the verderers fine anyone who cuts wood or hunts without leave. Flat Top Manor was its hunting lodge before the Wild Hunt took it.",
  [2600,1800],[7200,1600],[7500,3500],[5800,4200],[3300,5200],[2000,4300]);

# ---------------------------------------------------------------- town plans (from medieval English towns)
shape('plan_tf_wall', 'area', 'town wall', 'Three Forks: town wall', '#d8c9a0',
  'Laid out like Ludlow or Richmond: the royal castle on its height above the town, a broad high street along the valley floor (King Street) and long narrow burgage plots behind the house fronts. The wall takes in the high street, the market and Pilgrim\'s Cross, with gates on the four roads.',
  [6750,-4980],[7700,-4820],[8500,-4800],[8700,-4560],[8250,-4240],[7300,-4150],[6850,-4500]);
shape('plan_tf_street', 'path', 'high street', 'Three Forks: King Street (high street)', '#f2e6c0',
  'The high street, wide enough in the middle for the market stalls. The Wilkes road leaves by the east gate, the Watauga road by the west gate.',
  [6652,-4981],[6843,-4849],[7050,-4711],[7388,-4612],[7685,-4595],[8100,-4591],[8425,-4643]);
shape('plan_tf_market', 'area', 'market place', 'Three Forks: market place', '#f2e6c0',
  'The market place at the meeting of the roads, below the castle gate, as at Devizes and Richmond.',
  [7600,-4680],[7820,-4680],[7820,-4520],[7600,-4520]);
shape('plan_br_wall', 'area', 'town wall', 'Blowing Rock: toll town', '#d8c9a0',
  "A planted toll town like Conwy or New Winchelsea: a short grid of streets on the Divide, the toll bar at the head of the escarpment road and Lowgate's crag over it. Walled on the landward side only; the escarpment is its wall to the south.",
  [7250,4950],[7300,4250],[7700,4250],[8150,4000],[8250,4350],[7700,4650],[7450,5050]);
shape('plan_br_street', 'path', 'high street', 'Blowing Rock: Main Street', '#f2e6c0', 'The high street and the toll bar at its south end.',
  [7298,5024],[7359,4656],[7404,4406],[7591,4473],[7816,4525],[7910,4357],[7987,4260]);
shape('plan_be_wall', 'area', 'town wall', "Banner Elk: the Elders' town", '#d8c9a0',
  'A college town in the manner of a cathedral close: the Collegium and its precinct wall stand at the head of the valley, and the town strings along the Elk road below it, like Wells under its cathedral.',
  [-10900,1650],[-10500,1250],[-9800,1050],[-9600,1300],[-9900,1650],[-10500,1800]);
shape('plan_be_street', 'path', 'high street', 'Banner Elk: Main Street', '#f2e6c0', 'The street along the Elk, from the Collegium gate to the bridge.',
  [-11099,1520],[-10837,1515],[-10651,1470],[-10561,1419],[-10148,1324],[-9691,1150]);
shape('plan_vc_precinct', 'area', 'precinct', 'Valle Crucis: Holy Cross precinct', '#d8c9a0',
  'A monastic precinct like Fountains or Rievaulx: church, cloister, mill and granges along the stream, inside a precinct wall, with the lay village outside its gate.',
  [-2150,-4550],[-1700,-4550],[-1500,-4150],[-1900,-4000],[-2250,-4200]);

# ---------------------------------------------------------------- roads
$S{settle66}{note} = 'Three Forks up the Watauga through Foscoe and under Dragon\'s Ward to the Mishi\'s gate at Linville Gap. The crown holds it as far as the Devils.';
$S{settle70}{note} = 'Valle Crucis over Hanging Rock Gap to Banner Elk: the border road between the crown and the Wheel, and the one most often fought over.';
$S{settle71}{note} = "Banner Elk past Sugar Hill to Linville Gap, where the Mishi take their toll.";
shape('plan_road_north', 'path', 'road', 'The North road (Meat Camp)', '#ffd34d',
  'Three Forks north up Meat Camp Creek under Northgate and out of the realm toward the Virginia country. The drovers bring cattle down it to the autumn fair.',
  [7700,-4600],[8100,-5600],[8600,-6700],[8900,-8200],[9100,-9600],[9300,-10700],[9900,-12206]);
shape('plan_road_elk', 'path', 'road', "The Elk road west (the Elders' trade)", '#ffd34d',
  'Banner Elk down the Elk to Elk Landing, where the Wheel\'s herbs, balsam and ginseng go onto flatboats for the west. No Hern toll touches it.',
  [-10031,1309],[-11099,1520],[-11750,1700],[-12253,1982],[-13045,2100]);
shape('plan_road_gorge', 'path', 'road', 'The Gorge path (Watauga)', '#c9b27a',
  'A timbermen\'s path down the Watauga gorge past Westwatch, where logs are floated out of the realm. Narrow and wet, and Uktena\'s pool lies along it.',
  [-2069,-9654],[-3175,-9321],[-5200,-8600],[-6948,-8466],[-8800,-10000],[-12602,-11733]);

# ---------------------------------------------------------------- the Sons inside the crown's realm
feat('settle12', 'Holy Cross Preceptory (Sons of St. George)', 'castle', 'sons_of_st_george', -1900, -4300, 300,
  "The Order's mother house, inside the crown's vale of Valle Crucis: a fortified preceptory like the Templars' at Temple Bruer, with its church, cloister, granary and mill. The crown granted the land; the Order prays and fights for the crown.");
feat('settle13', 'Valle Crucis', 'village', 'aquillar', -1605, -3838, 550, "A crown village on the Elk road where it crosses the Watauga. The Order's tenants farm the bottoms.");
feat('settle14', "Dragon's Ward (royal castle, Sons garrison)", 'castle', 'aquillar', -1644, 1197, 300,
  "A royal castle on a 1138 m knoll about 240 m above Foscoe, held for the crown by a garrison of the Sons. It blocks the Vale road and stares across the valley at Envy's knob.");
feat('settle15', 'Foscoe', 'village', 'aquillar', -540, 1221, 500, "The castle's village in the Watauga headwater valley.");
feat('settle17', 'Linn Cove Watch (Sons garrison)', 'outpost', 'aquillar', -4898, 9426, 120, "A crown watch on Grandfather's flank, kept by the Sons, guarding the Ridge road against what comes down off the mountain.");
feat('settle16', "Gapwatch (the Devils' gate)", 'castle', 'mishi', -8764, 9001, 160,
  'Linville Gap (1140 m), the saddle between Grandfather and Sugar. The Mishi took it from the crown and hold the south road. Every traveller pays: in coin, or by a vow to one of the Seven.');
feat('plan_commandery', 'The Commandery of St. George', 'castle', 'sons_of_st_george', 7820, -4420, 90,
  'The Sons\' house inside the walls of Three Forks, by the east gate, like the Temple in London: chapel, hall, armoury and the knights\' quarters. It is where the Order musters for the crown.');
feat('plan_br_chapter', 'Chapter house of the Sons (Blowing Rock)', 'temple', 'sons_of_st_george', 7650, 4450, 60,
  "A small chapter house in Lord Simon's toll town, so that the turnpike always has knights on it.");

# ---------------------------------------------------------------- new crown castles and places
feat('plan_northgate', 'Northgate (royal castle)', 'castle', 'aquillar', 8900, -9500, 200,
  'A motte and bailey on a 1142 m knoll above Meat Camp Creek, about 160 m over the North road. It guards the drove road into the realm from the north, as Richmond guarded Swaledale.');
feat('plan_westwatch', 'Westwatch (royal castle)', 'castle', 'aquillar', -6100, -8300, 200,
  "A castle on a spur 170 m above the Watauga at Matney, where the lower river and the Gorge path pass. It faces the Wheel's fort at Beechholt across the Beech Creek ridges.");
feat('plan_richbeacon', 'Rich Mountain Beacon', 'outpost', 'aquillar', 5500, -10600, 100,
  "A beacon on Rich Mountain's 1418 m top. Lit, it can be seen from Northgate, Hern Hall and Howard's Knob, and the chain carries a warning across the north in minutes.");
feat('plan_verderer', "The Verderers' Lodge", 'outpost', 'aquillar', 5250, 2563, 80, "Where the king's foresters keep the Forest of Flat Top and hold the forest court. By Trout Lake.");
feat('plan_perkinsville', 'Perkinsville', 'village', 'aquillar', 9197, -4909, 350, 'A crown village on the flat by the creek east of the capital, with a mill.');
feat('plan_hodges', 'Hodges Gap', 'village', 'aquillar', 5550, -3600, 300, 'A village in the gap west of the capital, on the Watauga road.');
feat('plan_rutherwood', 'Rutherwood', 'village', 'aquillar', 6647, -7362, 300, 'A hill village north of the capital, on a stream below Rich Mountain.');
feat('plan_brushyfork', 'Brushy Fork Mill', 'settlement', 'aquillar', 2787, -6500, 250, 'A mill hamlet on the Brushy Fork, grinding for the farms between Three Forks and Cove Creek.');
feat('plan_howardscreek', "Howard's Creek", 'village', 'aquillar', 4270, -10329, 350, "A high farming village up Howard's Creek under Rich Mountain. Its summer pastures are on the balds above, like Pennine shielings.");
feat('plan_silverstone', 'Silverstone', 'village', 'aquillar', 0, -11151, 350, 'A village on the north edge of the Cove Creek farmlands, in Lady Petra\'s country.');
feat('plan_bethel', 'Bethel', 'village', 'aquillar', -7700, -9850, 300, 'A border village of the crown at the head of the Watauga\'s lower valley, under Westwatch.');
feat('plan_matney', 'Matney', 'village', 'aquillar', -6948, -8466, 350, 'A river village below Westwatch, where the Gorge path crosses the Watauga. Its men float timber out of the realm.');
feat('plan_rominger', 'Rominger', 'settlement', 'aquillar', -7800, -6347, 250, "The crown's last farms before the Wheel's country, in a cove under the Beech Creek ridges.");
feat('plan_laurelfork', 'Laurel Fork', 'village', 'aquillar', 2041, -2688, 300, 'A village on the Laurel Fork between the capital and Valle Crucis, on the old road over the hills.');
feat('plan_winkler', "Winkler's Creek", 'village', 'aquillar', 6353, -1132, 300, 'A village up Winkler Creek on the road south from Three Forks toward the escarpment.');
feat('plan_middlefork', 'Middle Fork', 'village', 'aquillar', 8064, 3616, 300, 'A village on the Middle Fork of the South Fork, on the Lowgate road above Blowing Rock.');

# ---------------------------------------------------------------- the Wheel
feat('plan_beechholt', 'Beechholt (Wheel fort)', 'castle', 'wheel', -11150, -7350, 180,
  "The Elders' northern fort, on a 1114 m spur over the Beech Creek road. It faces the crown's Westwatch.");
feat('plan_elklanding', 'Elk Landing', 'village', 'wheel', -12253, 1982, 300, "The Wheel's river port at the foot of the Elk valley: flatboats, a wharf and a warehouse for herbs and balsam bound west.");
feat('plan_elkcreek', 'Elk Creek', 'village', 'wheel', -9120, 2602, 300, 'A herb-growers\' hamlet on the Elk below Banner Elk.');

# ---------------------------------------------------------------- the Mishi
feat('plan_linville', 'Linville (Mishi town)', 'town', 'mishi', -10324, 11417, 450, 'A town of the Mishi on the Linville River, below the gap. Its churchyard is where the Raven Mockers gather.');
feat('plan_rookery', 'The Rookery (Mishi fortress)', 'castle', 'mishi', -10200, 10400, 160, 'A Mishi stronghold on a 1245 m knob over Linville, 130 m above the river road.');

# ---------------------------------------------------------------- the Ashen: communes hidden deep off the paths
feat('settle35', "Free Fork (Jack Coin's market)", 'camp', 'ashen', 11050, -6750, 300,
  "Jack Coin's untaxed market, moved up a hollow off the Wilkes road where the South Fork bends, out of sight of Eastwatch. Traders who know the way come by the creek.");
feat('settle36', 'The Common Pot (Shulls Mill)', 'camp', 'ashen', 808, -336, 250, "Mother Commons' commune in the ruins of Shulls Mill, down a lane off the river road, hidden by the mill race and the laurel.");
feat('settle37', 'Powder Hollow', 'camp', 'ashen', 9195, 642, 220, "The tinkers' forge and powder-works, tucked into a hollow off the Middle Fork, well away from the road.");
feat('settle38', 'Meat Camp', 'camp', 'ashen', 10500, -10200, 300, 'The Ashen hunters\' camp up Meat Camp Creek, 600 m off the North road behind the ridge.');
my @communes = (
  ['plan_c_mulberry', 'Mulberry Hollow', 10300, 10200, 'below the escarpment, up the Left Fork of Mulberry Creek, 1.2 km from the nearest path'],
  ['plan_c_dixon', 'Dixon Creek', 1000, 7500, 'below the escarpment, in a steep hollow on Dixon Creek, 1 km from any path'],
  ['plan_c_shanty', 'Shanty Spring', -3500, 5250, "high on Grandfather's north flank, by a spring, near the Kindlers' den"],
  ['plan_c_phillips', 'Phillips Creek', 4300, 7650, 'below the escarpment, at the head of Phillips Creek'],
  ['plan_c_bigbranch', 'Big Branch', -5150, -5550, 'in the Watauga gorge country, deep in a hollow off Big Branch'],
  ['plan_c_johns', 'Johns River Cove', 7900, 6750, "below Lowgate's crag, in a cove off the Johns River, out of sight of the turnpike"],
  ['plan_c_phillipsbr', 'Phillips Branch', -5300, -9450, "in a hollow behind Lady Petra's farms, off Phillips Branch"],
  ['plan_c_brushy', 'Upper Brushy', -1700, -7350, 'in the hills between Valle Crucis and Cove Creek, 700 m off the nearest road'],
  ['plan_c_poachers', "Poachers' Cove", 5800, 300, "in the woods above the King's Forest, where the commune's hunters poach the king's deer"],
);
for my $c (@communes) { my ($id, $n, $x, $z, $where) = @$c; feat($id, "$n (Ashen commune)", 'camp', 'ashen', $x, $z, 150, "An Ashen commune hidden $where. No road goes there; you find it by the woodsmoke or by being shown."); }

open my $o, '>:raw', $out or die $!; print $o $J->encode($m); close $o;
printf "features %d, shapes %d\n", scalar @{ $m->{features} }, scalar @{ $m->{shapes} };

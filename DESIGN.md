# Saints & Sins: Corinthio — design

A Fabric 1.21.1 mod that makes Minecraft play like a classic MMORPG: an over-the-shoulder camera you zoom with the
mouse wheel, unit frames, quest givers with **!** and **?** over their heads, a quest log, factions with reputation.
It only switches on in worlds created with the **Corinthio** world type (Create World → More → World Type).
Every other world plays as vanilla. Everything runs on the server, so it works in multiplayer (each player has their
own faction, reputation and quests; groups share kill XP, quest credit and loot, see "Groups").

## Setting: Corinthio

An alternate version of our Earth with the high-fantasy feel of Middle-earth and Skyrim (original names and art, not
copied). The game takes place in **Corinthio**, a region modelled on North Carolina's Blue Ridge and Appalachian high
country and its coastal-plain swamps. The story draws on English fables and legends (Aesop as told in England,
Arthurian romance, St. George, Robin Hood, Pilgrim's Progress, Faust) and Christian tradition.

Parts of Corinthio are **1:1 replicas** of real places, built from OpenStreetMap and elevation data with the same
pipeline as the D.C. mod: **Hickory, Boone, Banner Elk, Blowing Rock and Sugar Mountain**. Between and around them,
generated Appalachian ridges, hollows and blackwater swamp.

## Magic

Magic comes in four kinds, each drawing on a different strength of the one who works it:

| Kind | Scales with | What it is |
|---|---|---|
| **Spells** | **Charisma** | Words spoken so convincingly that people, animals, objects, atoms or nature itself are persuaded to behave a certain way: "this fire is cold", "this door was never locked". No patron, only a voice and the nerve to make the lie true. |
| **Patron magic** | **Conviction** | Power granted by a patron (a saint, a spirit of the Wheel, one of the Seven, a pagan god of the Ashen) to one who believes. Prayer renews it. |
| **Ritual magic** | **Intelligence** | Rites worked with components, time and place, as in the ritual that opens the sword's sealed cave. |
| **Potion magic** | **Intelligence** | Brews, draughts and herbal concoctions, as the High Draconic Elders take to speak with spirits and the Mishi priests brew to reach their gods. |

Spells are small magic, about as strong as D&D cantrips or 1st-level spells. They are best at **alteration,
illusion, enhancement, enchanting and augmentation**: changing what a thing is or seems, and making people and objects
better at what they do. They are weak at raw destruction.

**Conviction** is a stat: how committed someone is to their ideals and their religious beliefs. The more a person
holds to what they believe, the more their patron gives them.

## The five factions

| Faction | Who | Wants | Starts friendly with | Starts hostile to |
|---|---|---|---|---|
| **Sons of St. George** | An elite Templar-like order allied with the Aquillar crown. Most of its knights serve under the crown and live in crown towns and castles; it holds no land of its own. Fanatically moral and religious, but honest. | Every demon and dragon dead. | Aquillar | Mishi |
| **The Ashen** | Radical anarchists, and mostly tinkerers, artificers, crafters, trappers and bombers. Their elite order of spies is **the Kindlers**. Anarcho-capitalists (Jack Coin's "free hands") feud with anarcho-communists (Mother Commons' "common pot"). Mixed faiths, mostly hedonistic and pagan. | No crown, no council, no law. | — | Aquillar |
| **Mishi** | A cult serving a pantheon of the Seven Sins. Each follower pledges to a patron sin. | Every soul bound to one of the Seven. | — | Sons of St. George |
| **Aquillar** | The hereditary monarchy of Corinthio. Brilliant, scheming politicians whose schemes jam each other. Ruled by **House Hern**, who claim descent from St. Peter: mostly decent, wise diplomats who disagree on how to help their people, plus a few bad apples. | To keep, and improve, the realm (each Hern has their own idea of how). | Sons of St. George | The Wheel, The Ashen |
| **The Wheel** | A new political movement led by the **High Draconic Elders**, an unelected priestly oligarchy who claim descent from Merlin and consult spirits through potions and herbs. | The end of the Aquillar crown. | — | Aquillar |

Reputation runs from Hated to Exalted (Hated, Hostile, Unfriendly, Neutral, Friendly, Honored, Revered, Exalted).
NPCs of a faction that hates you will not offer you quests.

## The Seven (Mishi pantheon)

- **Lust**: a greasy, leering, skinny-fat man. He sees everyone as an object and keeps pushing you to see them that way too, with endless lewd "what-ifs". Played as crude comedy, never explicit.
- **Wrath**: a quiet, slight, blind young man with a cane, dark glasses and a light gray suit. His eyes are fire. When he is angered the flames climb over the top of his glasses, and almost only the people he is about to obliterate ever see them.
- **Sloth**: a beautiful, soft, welcoming woman with a charming aura who invites you to lie down and sleep forever. Her afterlife is an endless bed you would never want to leave.
- **Greed**: a twitchy, anxious old woman whom nobody has ever seen, because her followers will not share her with anyone. She trusts no one, shares nothing even when sharing would profit her, and is always scheming to steal. She takes souls through wagers she cannot possibly lose (she would never risk anything she owns), then uses the souls she owns to make people obey.
- **Gluttony**: a huge, musclebound frat-bro drunk, always lifting and always eating. He devours, beds and mangles anything in reach, and values strength only so he can take whatever he wants.
- **Envy**: a vast amalgam of a million bodies and faces, obsessed with everyone. Envy takes people's looks, likenesses and traits, wanting every aspect of everyone at once.
- **Pride**: a neurotic goody-two-shoes who never breaks a law or makes a mistake where anyone can see. Pride is good only to be worshipped and will do evil whenever he thinks he can get away with it, and he is far too sure he can. About half of Corinthio knows he is no good. The other half think he means well but have heard the stories. Only his own followers believe him.

## The main story: the Sword in the Stone

Three nights before the game begins, Howard's Knob above Boone split open and a stone rose from the crack with a sword
in it to the hilt. Cut into the stone: *"Whoso pulleth out this sword of this stone is rightwise born King of all
Corinthio."* Nobody can draw it. Brother Silas, a hermit who has prayed on the Knob for forty years, keeps it company.
The Stone stands in a glade on the summit (36.2275 N, 81.6930 W), built when the world first loads.

Every faction wants the sword, each for its own reason, and each has a chain of quests (levels 3 to 30) that ends with
that faction's version of what happens to it. Your faction decides which ending you play.

| Faction | Calls it | Why they want it | How the chain ends |
|---|---|---|---|
| **Sons of St. George** (Brother-Captain Aldric) | *Ascalon* | The sword St. George slew the dragon of Silene with, hidden by God until a dragon-slayer was needed. It will let them slay the dragons and demons that oppose them. | You kill a wyrm (Lambton Worm retold), cast out the Bell Witch, recover St. Dunstan's tongs (the ones he caught the Devil by the nose with), and draw the sword with them. The Knob-Wyrm the Stone was pinning down wakes and dies. Ascalon goes to the Order. |
| **Aquillar** (Lord Simon and Lady Petra Hern) | *Caliburn*, "the crown" | The prophecy: whoever draws it is the rightful ruler who will return the land to prosperity under the Aquillar. Proof of the Herns' legitimacy. | Unmask a wyrm disguised as a lady of the court, then **choose**: Simon's tourney of claimants, or Petra's "crowned by the commons". The two paths exclude each other. A Hern draws the sword as king (Simon) or queen (Petra). |
| **The Wheel** (Elder Ambrosius) | "the Hinge" | The only thing that can stop the Wheel. They must hold it themselves, out of every Hern's reach. | Cut a rod from the hawthorn the enchanter was sealed in (taken from the Green Man), bottle the ridge-lights, sow doubt in the court, and seal the sword inside the thorn tree to sleep beside Merlin. |
| **Mishi** (Hierophant Vesper) | "the tithe" | A payment the Seven are owed. Given to them, it will appease the gods and let them return to take over the realm. | Each of the Seven has a price: Gluttony's binge, Wrath's quiet contract, Sloth's ninepin-men (Rip Van Winkle retold). The sword is carried to the Seven Devils and the doors open a crack. |
| **The Ashen** (Jack Coin and Mother Commons) | "the pigsticker" | To destroy it. Breaking it ends the monarchy and is a symbolic victory over it, makes the Aquillar lose loyalty, makes the Sons lose their faith, stops the Wheel harnessing it, and keeps the Mishi's gods from getting it. | Wayland the Smith's sledge, a keg of black powder, and Spring-heeled Jack as a distraction. The Knob goes bang. Then Jack sells the steel by the ounce (if you sided with his free market) or Mother Commons beats it into ploughshares (if you sided with her common pot). |

Side work: **Old Nan Coggins** at Pilgrim's Cross posts monster contracts (Witcher-style bounties): Old Shuck the black
dog, Jenny Greenteeth in Price Lake, Herne the Hunter's Wild Hunt at the Flat Top manor, and the Snallygaster on
Grandfather Mountain. Mishi side quests for Lust ("What If?") and Pride ("Clean Hands").

The quest structures are borrowed from the classic RPGs (the Hogger-style named beast, the Onyxia-style dragon at
court, Skyrim's Daedric bargains and Dark Brotherhood contracts, Morrowind's prophecy, the Witcher's contracts and
the Ladies of the Wood, Fallout's Megaton bomb, Baldur's Gate's Iron Throne). Only the shapes are borrowed. All
names, words and people are Corinthio's own, drawn from English fable, Christian legend and English and American
folklore and cryptids.

## The true sword (planned: levels 30 to 60, not built yet)

### Linking it to Act I (proposed)
The levels 3 to 30 chains above stay as they are. The sword on the Knob turns out to be a **fetch**, a reflection of the real one:
- Whatever your faction did with it (drew it, sealed it, tithed it, blew it up), it fails within days.
- That failure is each faction's first clue, and the hunt for the true sword begins.
- The real sword in the stone has been sealed for years in a **cave realm**, deep, deep in the dark.

### What every faction pieces together
1. **Where the sword is.** It lies in the heart of a hidden cave realm.
2. **The only way in.** The core of **Tower Hernspear**, the central tower of Aquillar, which stands in the middle of Three Forks (downtown Boone, at about 7683, −4638).
   - The Tower is the seat of government, the home of the monarch, and a massive source of magical power.
   - Its core is a huge room with a very high ceiling. In the middle is a shimmering lake.
   - At the lake's centre, pure, faintly shimmering water flows without stopping, like a small bird-bath fountain.
3. **The ritual** that opens the sealed realm. It needs:
   - the blood of a vampire, taken before they turned;
   - the tongue of a dragon that is still alive;
   - all the hair of a sasquatch;
   - a phoenix corpse;
   - Excalibur and its hilt, which hold the power of the Lady of the Lake;
   - the skin or pelt that a skin-walker once wore.
4. **Who sealed it** is told differently by every faction, and the truth is left open:
   - Aquillar: the first Hern.
   - Sons: God, by a saint's hand.
   - Wheel: Merlin.
   - Mishi: the saints, to cheat the Seven.
   - Ashen: "whoever made money off it".

### Shared places and creatures (every faction visits them, each in its own way)
| What | Where | Notes |
|---|---|---|
| Excalibur's blade | Blowing Rock | It was thrown off the rock long ago. The updraft has held it in the gorge ever since. This uses the real legend that the wind there gives back whatever is thrown. |
| Excalibur's hilt | Price Lake | Jenny Greenteeth keeps it. |
| Mystery Hill | The 321 road near Blowing Rock | The real spot where water seems to run uphill. Here the water runs towards Three Forks. |
| **Sir Francis Varney**, the vampire | The cellars under Flat Top Manor | Taken from the English penny dreadful. A disgraced Hern cousin, one of the bad apples. |
| **Old Fire Dragaman**, a living dragon | The Dragaman's Hole on Beech's west flank | From the Beech Mountain Jack Tale "Old Fire Dragaman", where Jack is let down a hole into a world underground. That tale is the first hint that the sword lies below. |
| The **Boojum**, a sasquatch | The Elk and Beech hollows | A real High Country legend. It hoards gems. |
| The **Beacon-bird**, a phoenix | Sugar Beacon | It dies and is reborn in the signal fire once an age. Its death is due now. |
| The skin-walker | Hanging Rock Gap | |

### The hunt, faction by faction
In every chain, steps 1 to 3 are clues, steps 4 to 9 gather the components, and step 10 finds the way into the Tower.

**Aquillar** (Lord Simon and Lady Petra). They use archives, writs, spies, bribes and the realm's own machinery, and the two Herns race each other throughout.

| # | Step |
|---|---|
| 1 | At the victory feast the Knob sword weeps rust. The royal archivist finds a line in the coronation rite: *"the true crown sleeps where the Well drinks."* |
| 2 | In Hern Hall's sealed muniment room, a charter of the first Hern says he sealed "the Deep" and built the Tower over its mouth. It is a state secret, and you must keep it from the realm. |
| 3 | A Wheel Elder held in the Hall's cells knows the rite. You can interrogate him, bribe him, or trade him in a prisoner exchange. |
| 4 | **Blood.** Varney signed the Hern fealty roll in blood before he turned. Petra holds the roll, and Simon's men want it first. |
| 5 | **Tongue.** The wyrm unmasked at court in Act I is still alive in the oubliette. Its tongue is taken by royal warrant: silencing, the crown's way. |
| 6 | **Hair.** Proclaim the Boojum a royal beast and pay it in treasury gems. The royal barber shears it while it counts them. Then get the gems back. |
| 7 | **Phoenix.** The Beacon-bird is the crown's heraldic bird. The mews take its corpse before the embers catch, and the court announces that it has been reborn. |
| 8 | **Pelt.** The tax rolls show a Hanging Rock householder who is two people on different days. Serve a writ and seize the property, the skin, while its owner is out. |
| 9 | **Excalibur.** Simon closes the overlook by writ and lowers climbers on a crane into the updraft. Petra's commons drag Price Lake and pay Jenny's toll in silver. Each Hern now holds half, so you reconcile them, or back one. |
| 10 | The Herns own the Tower. Win the monarch's seal to open the core. |

**Sons of St. George** (Brother-Captain Aldric). They use pilgrimage, relics, confession, vigils and trial by combat. They will not lie or steal, so every step is done openly and the hard way.

| # | Step |
|---|---|
| 1 | Brother Silas has a vision on the Knob: the sword "weeps water". It is no true relic. |
| 2 | An old Holy Cross hymn goes *"down, down where the bell is drowned"*. At the Easter vigil a drowned bell rings under Three Forks, where there is no chapel. |
| 3 | A dying Wheel apostate confesses the rite. The seal of confession binds the chaplain, so you must persuade the penitent to tell you outside confession before he dies. |
| 4 | **Blood.** Varney was once a novice of the Order. The cloth from his bleeding is kept in the reliquary as a warning. Ask for it in open chapter, and prove your need by a trial of arms. |
| 5 | **Tongue.** The Order's oath says every dragon must die, but the tongue must come from a living one. Draw out Old Fire Dragaman's tongue with St. Dunstan's tongs from Act I, then hunt the dragon down. The tongue comes first and the oath is kept after. |
| 6 | **Hair.** The Boojum asks for sanctuary. It is shriven, baptised in the Watauga and tonsured from head to foot. It stays on as a lay brother. |
| 7 | **Phoenix.** Keep vigil on Sugar Beacon and quench the pyre with holy water as the bird dies. The brothers argue over whether denying a resurrection is a sin, and you choose a side. |
| 8 | **Pelt.** Exorcise the skin-walker. The spirit flees and leaves the skin behind. |
| 9 | **Excalibur.** After a night's vigil at Blowing Rock, the wind gives the blade back to a knight who asks honestly. Win the hilt from Jenny by trial by water. |
| 10 | As the crown's allies, petition for entry. A Hern must vouch for you. |

**The Wheel** (Elder Ambrosius). They use potions, smoke-visions, spirits, Merlin's lore, the Beech story-tellers and rumour. They never take what they can be given.

| # | Step |
|---|---|
| 1 | In a smoke-vision at the Dragon's Chair, Merlin's voice calls the Knob sword a fetch. |
| 2 | The Elders' own fable of Vortigern's Tower tells of a tower that would not stand because a pool lay beneath it, and Merlin's line knew it. Ambrosius concludes that the Aquillar Tower stands on such a pool. |
| 3 | The Beech story-tellers tell "Jack and the Six Gifts", in which every gift is a component in riddle. Drink the Elders' tea to hear it "the old way" and decode it. |
| 4 | **Blood.** The Collegium keeps its medicinal leeches in labelled jars. One of them fed on Varney before he turned. Distil it. |
| 5 | **Tongue.** The dragon-spirit at the Dragon's Chair offers its tongue as the price of a prophecy ("I will speak through smoke instead"). Give it a sleeping draught and take the tongue. |
| 6 | **Hair.** Brew a moulting tea of galax and balsam. The Boojum drinks it and wakes bare. |
| 7 | **Phoenix.** Read the stars for the hour of its death and take the body while the fire is out. |
| 8 | **Pelt.** Call the skin-walker into a spirit circle. While it walks as a spirit, its skin lies empty in the circle. |
| 9 | **Excalibur.** Speak the spell *"you are still"* to the wind at Blowing Rock. Trade Jenny herbs for the hilt. |
| 10 | Sow doubt at court so that a Wheel sympathiser holds the Tower keys for one night. |

**Mishi** (Hierophant Vesper). Every step is one Sin's bargain or temptation.

| # | Step |
|---|---|
| 1 | **Envy.** Envy's priest, who wears other people's faces, sees that the Knob sword has no reflection. |
| 2 | **Sloth.** Sloth's dreamers, asleep for a week, all dream of the same cave beneath sleeping water. |
| 3 | **Greed.** The full rite lies in Greed's Vault, and Greed shares nothing. Win it in a rigged wager, or steal it. Her followers expect you to steal it. |
| 4 | **Blood (Lust).** Varney's old mistress kept a handkerchief bloodied in a duel. Lust's priest charms it out of her, played as crude comedy. |
| 5 | **Tongue (Gluttony).** Gluttony's cooks lay a feast for Old Fire Dragaman. Once it is gorged and stuporous, its tongue lolls out and you take it. |
| 6 | **Hair (Pride).** Pride's priest convinces the Boojum it would be more beautiful bald, and it shaves itself. |
| 7 | **Phoenix (Sloth).** Sloth sings the Beacon-bird to sleep as it dies, and it never wakes to be reborn. |
| 8 | **Pelt (Envy).** A skin-walker among Envy's flock covets a body it cannot wear. Trade it one of Envy's stolen faces for its old skin. |
| 9 | **Excalibur.** For the blade, Pride's priest dares you to leap from Blowing Rock. The wind throws you back, with the blade. For the hilt, Wrath's quiet contract: drown Jenny in her own lake. |
| 10 | **Lust.** A lovestruck Tower chamberlain lets you in, played as crude comedy. |

**The Ashen** (the Kindlers, with Jack Coin and Mother Commons in the background). The Ashen don't hunt: they **scheme**. Every step is a planned operation, run by the Kindlers and kitted out by Powder Hollow's tinkers. Where they can, they let another faction do the dangerous part and steal the result.
- **How an operation plays.** Each one has three phases:
  1. **Case it:** scout, tail people, learn the guard rotations.
  2. **Kit it:** the tinkers build the gadget, the forger makes the papers, and you recruit the crew.
  3. **The job:** stealth, swaps, distractions and timing.
- **Heat.** Getting seen raises heat, which means lost Aquillar reputation, more guards and a harder next job. A clean job leaves no trace, and the victim may never know.
- **The Kindlers' founding legend** draws on Malinda Blalock: in the 1860s she went to war disguised as a man, then raided from Grandfather with her husband. The first Kindler did the same.

| # | Operation | Step |
|---|---|---|
| 1 | **The Courier Job** | The royal archivist's report about the Knob sword weeping rust goes by courier through the Eastwatch toll. Swap his satchel for a forged copy and read the original: *"the true crown sleeps where the Well drinks."* Meanwhile the tinkers assay a fragment palmed from the Knob. It is water frozen into the shape of a sword. |
| 2 | **The Listening Post** | Get a Kindler hired as a scullion in Tower Hernspear, and have them plant a tinker's brass ear in the kitchen chimney. It hears water rushing under the Tower, where no river runs. Pour dye into the uphill stream at Mystery Hill, and it comes up in the Tower's core fountain. |
| 3 | **The Long Con** | No faction has the whole rite. Sell each of them a fake, and have them pay you in the lines they know: pose as a Wheel apostate to the Sons, a Hern clerk to the Wheel, and a Mishi defector to the court. If two marks ever compare notes, the con collapses. |
| 4 | **Blood: the Muniment Room** | Varney signed the Hern fealty roll in blood before he turned. Case Hern Hall's guard rotation, then lift a letter in Varney's own hand from Flat Top's cellars so the forger can copy his writing. Swap the forged roll in for the real one, and nobody knows it is gone. |
| 5 | **Tongue: the Reliquary Switch** | Let the Sons do the dangerous part. Leak them where Old Fire Dragaman sleeps. They draw out its tongue with St. Dunstan's tongs and carry it to Holy Cross in a reliquary. At the Shulls Mill crossing, swap it for an ox tongue painted by a tinker. |
| 6 | **Hair: the Barber's Con** | The crown has proclaimed the Boojum a royal beast to be sheared. Waylay the royal barbers and take the job with forged credentials. Pay the Boojum in tinker-paste gems, keep the hair, and leave the crown blaming the Wheel. |
| 7 | **Phoenix: the Beacon Heist** | Case the Wheel's keepers at Sugar Beacon. On the night the bird dies, swap it for a clockwork bird that burns convincingly, so the keepers see a rebirth flare. The corpse rides out in an ice coffin down Thunder Hill Steps. |
| 8 | **Pelt: the Informant** | Watch Hanging Rock until you know which householder is the skin-walker. Don't fight it: blackmail it. Unless it hands over the skin it once wore, you tip off the Sons. It stays on as a Kindler informant. |
| 9 | **Excalibur: the Overlook Job and the Lantern Job** | For the blade, plant your crew on Lord Simon's crane at Blowing Rock and swap in a forgery mid-lift; Simon parades the fake. For the hilt, hang tinted lanterns over Price Lake as false Brown Mountain lights. Jenny Greenteeth chases them out of her den while divers in a tinker's diving bell lift the hilt. |
| 10 | **The Inside Man** | A Kindler has spent months as a steward in Tower Hernspear. On a feast night, come in through the cisterns with a tinker's skeleton key, the drain plans and a forged warrant. |

### The Lady of the Lake (lore fixed now, build later)
- **The meeting.** Approach the fountain at the lake's centre carrying Excalibur and its hilt. A small, sickly thin, pale white arm reaches out of the water.
- **Sons, Aquillar or the Wheel.** You offer Excalibur and its hilt to her. She grants you back the restored **Excalibur**, an extremely powerful magic sword, and its restored **hilt**, which is equipped and used as an extremely powerful magic shield.
- **Ashen or Mishi.** She forces you out of her lake, and you report back to your faction.

**The Ashen path**
1. **The poison.** You gather fabled reagents from mythical and demonic creatures of the High Country, again as Kindler operations:
   - **Spearfinger's stone finger.** Spearfinger is the stone-skinned witch of Cherokee legend. Bait her with a decoy "child" (a tinker's doll), then strike her one weak spot, her hand.
   - **A Raven Mocker's heart.** Raven Mockers are the Cherokee witches who steal the years of the dying. Stake out a deathbed at the Linville churchyard and ambush them.
   - **The Wampus Cat's eyes.** The Wampus Cat is the Appalachian cat-woman. Set a trap in Wampus Hollow.
   - **A coal from Wicked John's lantern.** In the Beech Jack Tale, Wicked John is the blacksmith who tricked the Devil. Hell gave him one coal, and Hell will want it back.
   - **The Uktena's blood.** The Uktena is the horned serpent of Cherokee legend. Drug its pool in the Watauga gorge.

   Their tinkerers and brewers make a poison dart from these.
2. **The fight.** Back in the Tower, the dart only weakens her. Then comes a massive boss fight.
3. **The loot.** Excalibur and the hilt turn into the powerless **Mournful Blade** and **Hilt of Sorrow**. You also win **the Lady's arms**.
4. **The forging.** The artificers grind one arm to dust and render the other into tallow. They pour the tallow into the hilt and coat the blade in the dust. You set the blade into the hilt and a bright light bursts out.
5. **The result: the Cudgel of Grief.** The blade is now permanently fused into the hilt.
   - Held by the hilt, it is a staff for casting spells.
   - Held by the sword's handle, it is a magic club.

**The Mishi path**
1. **The boons.** You go to the top priest of each Sin. Each sets a quest to please their god and to win the offering that god wants.
2. **The vision.** The priest brews a hallucinogenic herb blend, and drinking it brings you before that god. You give your offering and ask for a boon to help destroy the sword.

   | God | Boon |
   |---|---|
   | Pride | A crown that makes you look exactly like him, wearable once. |
   | Greed | Nothing. She is cloaked head to toe, never speaks and is never seen. |
   | Envy | Takes your C4 and C5 vertebrae and replaces them with blessed stone copies, which confuse draconic, demonic and spiritual beings, the Lady included. |
   | Wrath | A small jar holding some of his wrath. When it breaks, flame launches violently in the direction of the first crack. |
   | Sloth | A soothing salve, with a warning: don't let it touch your skin until you are ready for the eternal slumber. |
   | Lust | A "diagram" of the Lady: a pinup-style drawing that disgusts and disorients her (crude comedy, never explicit). |
   | Gluttony | Pre-workout and a shot of pure alcohol: −25% damage taken and immunity to charms until she is beaten. |

   - Boon items work only inside the quest instance they are meant for.
3. **The blessing.** The high priests pray over you before you go.
4. **The rite at the lake.**
   1. Put on Pride's crown before you enter the core.
   2. Mix the pre-workout into the shot and down it.
   3. Dip Excalibur in Sloth's salve.
   4. Put Wrath's jar in the bottom of the hilt.
   5. Wrap Lust's drawing around the hilt.
5. **The approach.** Because of the stone vertebrae she can't sense your alignment and doesn't recognise you. She lets you approach and reaches out her hand.
6. **The cutscene.**
   1. You hand over the hilt first. She touches the drawing, recoils, and rips it up.
   2. You hand over the blade, blade first.
   3. She slides it into the hilt. Just before it seats, it breaks Wrath's jar, and the flame blasts both pieces out of the lake.
7. **The boss.** You fight the **Wrathful and Defiled Lady of the Lake**.
8. **The loot.** **Bastardized Excalibur** and **the Defiled Hilt**. The blade on its own is a powerful sword. Sheathed in the hilt, it is a powerful magic wand.

**After the Lady (every faction)**
- **The drained lake.** The lake drains completely and reveals a seemingly bottomless hole, only just wider than Excalibur's hilt: plunged point-down, the blade has about an inch to spare on every side. The Lady came out of this hole.
- **The return.** Your quest sends you back to your faction, which later sends you back to the Tower.

**The ritual: Ashen**
1. **The arrival.** You go with the Kindlers, the Ashen's most elite spies, carrying every component. The Kindlers put the components into the hole.
2. **The plunge.** You thrust the Cudgel of Grief in. A loud rush of water sounds, but no water is seen, and an earthquake shakes you violently.
3. **The rainbow.** Crackling rainbow bolts spurt from the Cudgel in random directions.
   - The first hits you and freezes you standing, gripping the Cudgel.
   - Each Kindler it hits is paralysed and falls.
4. **The arch.** An invisible force drags the Kindlers' bodies to you, and they slam haphazardly together into an arch.
5. **The portal.** A last bolt into the middle of the arch sets the bodies alight and opens a portal into the sealed realm.

**The ritual: Mishi**
1. **The gathering.** All seven high priests come with you.
2. **The components.** The priests take turns putting a component into the hole. Greed's priest only watches.
3. **The plunge.** You plunge Bastardized Excalibur into the hole. The blade glows red-hot and white light shoots up from it.
4. **The beams.** The light splits into seven beams, one fixed on each priest, Greed's included. Each priest is paralysed and ages rapidly into frailty.
5. **The circle.** The beams drag the priests into a circle around you.
6. **The descent.** They all vomit on you, and the hole widens and swallows you into the sealed realm.

### High Country legends in the world
These are real legends of the Watauga, Avery and Wilkes country and the Beech Mountain Jack Tales, retold as Corinthio's places, enemies and quests. Every place has a map marker (a white star on the overview map). Coordinates are block x, z.

| Legend (real source) | Where | In game |
|---|---|---|
| **Old Fire Dragaman** (Beech Mountain Jack Tale) | The Dragaman's Hole, Beech west flank (−12000, −2400) | Dungeon, levels 36–40. The living dragon whose tongue the ritual needs. The tale of Jack lowered into the world underground foreshadows the sealed realm. |
| **Wicked John and the Devil** (Jack Tale: a smith who tricked the Devil and was given one coal from Hell) | Wicked John's Forge, a ruin by Powder Hollow (9300, 1800) | His ghost-lights (will-o'-wisps) are enemies. His coal is an Ashen poison reagent. The Ashen tinkers call him their patron saint. |
| **Soldier Jack** (Jack Tale: he catches Death in a sack) | Quest reward | *Soldier Jack's Sack*, a trinket that cheats death once per hour (you survive at 1 HP). Old Nan's capstone contract. |
| **Sop Doll** (Jack Tale: the witch-cat whose cut-off paw is a woman's hand) | Sop Doll's Mill, Beech (−11800, −5000) | A Witcher-style contract for Old Nan. Also a skin-changer clue in the Wheel's pelt step. |
| **The Brown Mountain Lights** (lights seen from the escarpment since the 1800s) | Lights' Lookout on the Ridge road (6027, 11096) | Wisp enemies at night. The Wheel bottles them in Act I. The Ashen fake them to lure Jenny. |
| **The Blowing Rock** (the wind gives back what is thrown off it) | The Blowing Rock (7395, 4605) | Excalibur's blade hangs in its updraft. |
| **Mystery Hill** (where water seems to run uphill) | On the Lowgate road (9491, 333) | A clue: the water runs towards Hernspear. Ashen step 2. |
| **Benjamin Howard's cave** (a Tory who hid in a cave on the Knob in the Revolution) | Howard's Hole, under the Knob (6150, −5650) | Dungeon, levels 14–18, in Act I. Its deepest tunnel is walled up with Moon-eyed carvings. |
| **The Moon-eyed People** (Cherokee legend of pale folk who could not see by day) | Howard's Hole and the sealed realm | The realm's old tenants and its main enemies. They are blinded by light and deadly in the dark. |
| **Spearfinger** (Cherokee stone-skinned witch with a knife finger) | Spearfinger's Ledge, Rich Mountain (7197, −8322) | Dungeon boss, levels 42–45. Her finger is an Ashen poison reagent. Her one weak spot is her hand. |
| **Raven Mockers** (Cherokee witches who steal the years of the dying) | Linville churchyard (−9300, 11800) | Night enemies around graveyards and deathbeds. Their heart is an Ashen poison reagent. |
| **The Wampus Cat** (Appalachian cat-woman) | Wampus Hollow, up the north hollows (8500, −11000) | An elite stalker. Her eyes are an Ashen poison reagent. |
| **The Uktena** (Cherokee horned serpent with a crystal in its brow) | Uktena's Pool, Watauga gorge (−5200, −6800) | Raid-style boss, level 50. Its blood is an Ashen poison reagent, and its crest-crystal is a rare drop. |
| **Tanawha** (Cherokee name for Grandfather: the fabulous hawk) | Calloway Peak, Grandfather | A giant hawk that shares the massif with the Snallygaster. It is a world boss. |
| **Tom Dooley** (1866 Wilkes murder ballad; a Watauga family, the Proffitts, kept the song) | Dooley's Hanging Tree on the Wilkes road (13300, −5900) | A ghost quest: find out who really killed Laura Foster. "Hang down your head" is his emote. |
| **Keith and Malinda Blalock** (Civil War raiders who hid on Grandfather; she enlisted disguised as a man) | Blalock's Den, Grandfather (−3300, 6200) | The Kindlers' founding legend and their secret training cave. |
| **The 1940 flood** (it wiped out Shulls Mill) | The Flood Cellars under the Common Pot (1300, −950) | Dungeon, levels 22–26, with drowned mill-hands. |
| **The narrow-gauge ghost train** (the old line ran through Shulls Mill and Foscoe until the 1940 flood) | Whistling Cut (−1000, 2600) | A night event: the phantom train runs the Vale road, and you can board it for a haunted run. |
| **Stoneman's Raid** (Union cavalry through Boone, 1865) | The Wilkes and Watauga roads | Ghost cavalry patrols at night. |
| **Spangenberg's lost camp** (a Moravian bishop lost in these mountains in 1752) | Spangenberg's Camp (9800, −7600) | His diary mentions "a bell ringing under the forks", an extra clue for the Sons. |
| **The Overmountain Men** (the 1780 militia crossed these mountains to King's Mountain) | Linville Gap | A ghost muster that the Sons can call on for one battle. |
| **The Boojum** (High Country sasquatch that hoards gems) | Boojum's Wallow, Elk hollows (−12500, 3500) | The sasquatch for the ritual. |
| **Old Shuck at Hound Ears** (Hound Ears is a real rock formation) | Hound Ears (−2896, 3829) | Old Nan's black-dog contract moves here. |
| **Haint blue** (porch ceilings painted blue to keep spirits out) | Every inn and chapel | Ghost enemies cannot cross a haint-blue threshold, so it is a safe zone at night. |
| **"Wild as seven devils"** (how settlers named the ridge) | The Seven Devils | Flavour text in the Mishi chain. |
| **Grandfather's profile** (the old man's face in the ridge) | Grandfather | Late-game world event: the Grandfather stirs, and he is a sleeping stone giant. |

### Open questions
- **The Lady's other side.** The Sons, Aquillar and Wheel have no ritual scene yet. And how do the Wheel, who are hostile to the crown, get into the Tower?
- **Unfinished sentence.** The note starting "Once the Mishi or Ashen aligned player defeats the lady of the lake, …" breaks off.
- **Mishi turns.** There are 6 placing priests but only 5 components besides Excalibur. Suggestion: the sixth places the Defiled Hilt while you plunge the blade.
- **Mishi motive.** In Act I the Mishi want the sword as a tithe to the Seven, but here they seek to destroy it. Destroying it could be how the tithe is paid.
- **Lust's drawing.** It is used two ways: thrown into the lake, as Lust describes, or wrapped on the hilt, as the priests plan. The priests' plan is the one that is played.
- **Hern Hall and Hernspear.** Suggestion: Hernspear is where the monarch lives and governs, and Hern Hall becomes the old keep and garrison.
- **Consequence.** Killing the Lady should cut the Tower's power, which matters to the Aquillar.
- **Levels.** Suggested: the hunt at 30 to 45, the Lady at 45 to 55, the ritual and the sealed realm at 55 to 60.

## How the factions hold the land

The map (`corinthio-map.bat`) shows all of this: places as world features, realms as areas, and roads as paths. Coordinates are block x, z. Heights come from the map's terrain data.

### Local styles: four places drawn from the ground (`world/Regions.java`)
Valle Crucis, Blowing Rock, Banner Elk and Sugar Mountain were studied in Street View (December 2026). In each:
- The real footprints, storeys and streets are kept.
- The real materials are recast as a medieval town would build them.

| Place | Real (Street View) | Corinthio |
|---|---|---|
| Valle Crucis | White clapboard store with a tin roof and a porch; weathered plank stores; red board barns; white board fences; open bottomland | Limewashed walls in a spruce timber frame under dark slate; plank stores with a low roof pitch; ox-blood board barns; fieldstone cottages; packed-earth lanes; the valley floor left as pasture |
| Blowing Rock | Tudor-revival gables over fieldstone; river-rock walls; stone churches; leafy Main Street | Dark-oak timber framing over cobble or stone ground storeys, cream plaster, slate; bark-shingle and river-rock cottages; cobbled streets and brick walks; no yard trees in front of shops |
| Banner Elk | Lees-McRae's native-stone halls; a brick crossroads; board shops with green metal roofs on brick piers | The Collegium in mossy fieldstone under slate (Tufts Tower a slim stone tower); board shops on brick piers under green copper; cobbles and brick; pasture on the valley floor |
| Sugar Mountain | Steep chalets among hemlocks and mossy boulders; the ten-storey Sugar Top condominium on the summit | Timber lodges on mossy stone with steep roofs; the condominium ("The Citadel" in the map data) a battlemented stone keep with arrow slits; gravel roads and yards |

- Churches in all four places are stone, with:
  - tall nave windows;
  - an open interior;
  - a square bell tower with an open belfry under a slate cap.
- Car parks become yards (earth, gravel or cobble). Squares become brick or cobble.
- The map lacked some buildings, which are added at their real positions:
  - the Mast store (as "The Old Store");
  - its barn;
  - the Mast farmhouse and its barn;
  - Holy Cross Church.
- Some buildings the map has only as unnamed outlines get their role instead: Rumple Church and St. Mary of the Hills.
- `/corinthio survey` writes `survey.txt`, a count of each place's buildings by kind and size.
- Limitation: chunks already generated keep their old look. The styles appear in new worlds, or where a world has not yet been explored.

### Siting rule (`SiteCheck.java`)
Every place stands where people would really build that kind of place. Check water and slope first.

| Kind | Wants |
|---|---|
| Towns and villages | Dry, gentle bottomland or benches near a river, never in one |
| Camps | Dry ground near water |
| Castles and outposts | High ground: a knoll above the gap or road they watch |
| Shrines and ruins | Dry, moderate slope |
| Dungeon mouths, story NPCs, faction starts | Dry footing |

- At server start the check logs a warning for any place that breaks the rule.
- `/corinthio sitecheck` writes `sitecheck.txt` with a suggested dry spot for each bad site, within that place's own bounds.
- Exception: Tower Hernspear sits low on purpose. It is the city tower around the Lady's lake in the Three Forks bottom.
- First audit (100 sites) moved:
  - Free Fork, 48 west off the South Fork; Tam Ashby, Nell Grey and the Ashen start moved with it;
  - The Common Pot, off the Watauga;
  - Valle Crucis, off the creek;
  - Vilas, Mast, Aho and Sugar Hill, off steep ground;
  - Gapwatch, onto the shoulder above Linville Gap.
- Editor roads are map lines only. The built roads are the real mapped ones, bridged where they cross water.

### The lie of the land
- **Two river systems** split the map.
  - **The New River** (South Fork) rises in the Boone basin (about 955–1000 m) and drains north-east.
  - **The Watauga** rises on Grandfather's flank and runs north-west down a long valley: Foscoe (about 900 m), Shulls Mill (868 m), Valle Crucis (807 m), then Mast, Sugar Grove and Vilas (807–890 m), and out to the Tennessee country.
  - The **Elk** drains Banner Elk (about 1058 m) north-west, and the **Linville** drains Linville Gap south.
- **The Blue Ridge escarpment** (the Eastern Divide) runs along the south-east. At Blowing Rock, the ground falls about 300 m towards the Piedmont, where Hickory lies. Every road up from the lowlands has to climb it.
- **Heights.** The high country is in the west and south:
  - Beech (about 1670 m).
  - The Seven Devils ridge (seven knobs, 1413–1586 m).
  - Sugar (about 1586 m).
  - Grandfather (about 1805 m), the highest, wildest massif.
  - They are cold and cloudy, carry spruce and fir, and have poor soil: good for hermits, herbs and monsters, bad for grain.
- **The roads** follow the real highways, and those follow the old wagon roads, which followed the rivers and gaps:
  - Boone is where they all meet: 421 east and west, 321 over the escarpment, 105 up the Watauga, and 194 to Banner Elk.
  - The Parkway follows the escarpment crest.

### How a feudal realm would sit on that land
These follow English practice:
- **Seats.** Royal seats sit at the richest crossroads, on a defensible knoll over the town and its river crossing (a motte above the burgh).
- **Toll castles** sit where a road is forced through a gap or up a scarp.
- **Border lords.** The frontier is given to marcher lords, or to a church palatinate (like Durham's prince-bishops), who pay for the grant by holding the line.
- **Abbeys** take the sheltered, well-watered vales and become granaries.
- **Summits** are too high to feed a garrison, so they go to shrines, beacons and outlaws.
- **Outlaws and dissenters** live in the hollows, the forests and just outside a lord's liberty, where his tolls don't reach.

### The Aquillar: the connected core
The crown holds the land that feeds and connects the realm: the New River basin, the escarpment gate and the lower Watauga farms.
- **Three Forks**, the capital (Boone, around 7700, −4300). It is the head of the New River and the meeting of every road. The name comes from the real Three Forks church of the 1790s. Pilgrim's Cross stands inside it under the King's peace.
- **Hern Hall**, the royal castle (7919, −5268). It stands on a 1068 m knoll about 110 m above the town, between Three Forks and Howard's Knob, so the Stone rose almost in the Herns' own backyard.
- **The rival Herns split the two trade roads**, and their politics follow from that:
  - **Lord Simon** holds **Lowgate**, a castle on a 1155 m crag above **Blowing Rock** (6534, 4703). It controls the turnpike up the escarpment from Hickory, which is the realm's richest toll.
    - He is the merchants' lord, which is why his path to the throne is a tourney of claimants.
    - **Flat Top Manor** below him is a Hern lodge lost to the Wild Hunt.
  - **Lady Petra** holds **Cove Hall** (−3308, −9772), above the broad Cove Creek and Watauga bottoms around **Sugar Grove**, **Vilas** and **Mast**: the best farmland in Corinthio.
    - She keeps her court among farmers, which is why her path is to be "crowned by the commons".
    - Her road is 421 west, out to Tennessee.
- **Outlying crown holdings:**
  - **Eastwatch**, a toll fort (12151, −5095), taxes the Wilkes road before it reaches the Ashen market.
  - **Aho**'s demesne farms lie between the capital and the escarpment.
- **New crown castles:**
  - **Northgate** (8900, −9500) holds the north road where it leaves the New River basin.
  - **Westwatch** (−6100, −8300) watches the Elk road west and the Wheel border.
- **The King's Forest** of Flat Top is royal hunting ground, kept from the **Verderers' Lodge**. **Rich Mountain Beacon** passes signals from Three Forks to the outlying castles.
- **Villages.** Perkinsville, Hodges Gap, Rutherwood, Brushy Fork Mill, Howard's Creek, Silverstone, Bethel, Matney, Rominger, Laurel Fork, Winkler's Creek and Middle Fork sit on the crown roads and streams, each on its real namesake's site.
- **Town plans** follow English models: Three Forks is walled like Ludlow, Blowing Rock like Conwy below its castle, Banner Elk like Wells around its Collegium, and Valle Crucis lies like Fountains Abbey in its vale.

### The Sons of St. George: the crown's knights
- **No land of their own.** The Order holds no march. Its knights serve under the crown and live in crown towns and castles, so its houses sit inside Aquillar land and the realm map shows that land as Aquillar.
- **Holy Cross Preceptory**, the mother house, stands in **Valle Crucis** (around −1900, −4300).
  - It is the lowest, most sheltered vale, where three streams meet in a cross.
  - The real Valle Crucis held a monastic mission in the 1840s.
  - The crown granted the vale to the Order as its granary. The village and mill on the 194 crossing are crown subjects who pay their tithe to the Preceptory.
- **Houses in crown towns:**
  - **The Commandery** in Three Forks, where the knights attend the crown.
  - **The chapter house** in Blowing Rock, under Lowgate.
- **Crown castles the Sons garrison:**
  - **Dragon's Ward** (−1644, 1197) stands on a 1138 m knoll about 240 m above **Foscoe**. It blocks the Vale road (105) and faces the Seven Devils across the valley, close enough that Envy's knob looks down into its yard.
  - **Linn Cove Watch** guards the Ridge road under Grandfather.
- **Gapwatch is lost.** The Mishi took Linville Gap and its fort, so the south road out now runs through their country.

### The Wheel: the high west
- **Why the Elders live here.** They want to be beyond the crown's reach, and the west is: high, cold, foggy and connected to the rest of the realm only by the 194 and 184 passes.
- **Trade.** The **Elk River** runs north out of the realm, so the Wheel can trade without paying a single Hern toll. That is a large part of why it can afford to defy the crown.
- **Banner Elk** (−10031, 1309) is the Elders' town. Their **Collegium** stands where Lees-McRae College is.
- **The Dragon's Chair** is Beech Mountain's 1670 m summit (−10940, −1016): a spruce and fir grove in the cloud where they consult the spirits.
- **Beech**, the highest village, gathers herbs: ginseng, galax and balsam.
- **The southern flank:**
  - **Sugar Hill** sits on the 184 road.
  - **Sugar Beacon**, a signal fire on the summit, can be seen from Beech, the Devils and Gapwatch.
- **Thornwatch** (−7248, −1308) watches the 194 road down into the Order's vale.
- **Beechholt** (−11150, −7350) is the Wheel's fort at Beech Creek. **Elk Landing** (−12253, 1982) and **Elk Creek** are its river villages, where Elk River trade loads for the north.

### The Mishi: the Seven Devils
- **The ridge.** The Seven Devils is a ridge of seven rock knobs wedged between the Watauga and the Elk. The Order's march and the Elders' country both look at it, and neither wants it. Each knob is one Sin's shrine, and the temple town sits in the bowl between them (around −5500, 3000).
- **The shrines**, from the highest knob down:

  | Shrine | Height | Placement |
  |---|---|---|
  | Pride's Throne | 1586 m | The highest, naturally |
  | Greed's Vault | 1489 m | |
  | Wrath's Pyre | 1477 m | |
  | Gluttony's Table | 1468 m | Faces the Sugar road |
  | Envy's Mirror | 1450 m | Stares down at Dragon's Ward |
  | Sloth's Bed | 1421 m | The quiet south end |
  | Lust's Parlour | 1413 m | The knob nearest the road, conveniently |

- **The ending.** The Mishi sword ending takes the blade here.
- **Beyond the Devils.** The Mishi also hold Grandfather's western foothills, **Gapwatch** at Linville Gap (taken from the Order), **Linville** town (−10324, 11417) and **the Rookery** (−10200, 10400).

### The Ashen: the margins
- **Why the margins.** The Ashen hold no castles and want none. They live where tolls and lords don't reach.
- **Free Fork**, Jack Coin's untaxed market (11899, −6907), sits at Brushy Fork bottom.
  - It is on the Wilkes road and the South Fork, just past the crown's liberty, with a river route out to the north-east.
  - The crown's Eastwatch glowers down at it.
- **The Common Pot** (1206, −1020) is Mother Commons' commune in the ruins of **Shulls Mill**. The real Shulls Mill was a lumber boomtown that faded after the 1940 flood.
- **Powder Hollow** is the tinkers' forge and powder-works in the Middle Fork hollow, at the old narrow-gauge railway's shops. The handgonnes and the Knob's keg come from here. It is the Ashen's real heart: their artificers, trap-makers and bombers work here.
- **Meat Camp** is the hunters' camp up Meat Camp Creek.
- **Thunder Hill Steps** is a smugglers' path down the escarpment that goes around Lowgate's toll.
- **Hidden communes.** Free Fork, the Common Pot, Powder Hollow and Meat Camp sit back off the roads. Nine smaller communes hide deep in hollows and coves, far from any path: Mulberry Hollow, Dixon Creek, Shanty Spring, Phillips Creek, Big Branch, Johns River Cove, Phillips Branch, Upper Brushy and Poachers' Cove.

### Contested and wild
- **Howard's Knob** (the Sword): everyone wants it.
- **Hanging Rock Gap** on the 194 road: the Order and the Wheel fight over it.
- **Flat Top Manor**: Simon against the Wild Hunt.
- **Grandfather**: the Snallygaster's eyrie. It is too high to hold, so nobody does.
- **Price Lake**: Jenny Greenteeth.
- **The Ridge road** (Parkway): an old drovers' path along the crest. No one holds it, so it is the bandits' road.

### Roads and trade

| Road | Real road | Course | Held by |
|---|---|---|---|
| The Vale road | 105 | Three Forks up the Watauga to Linville Gap | The crown, garrisoned by the Sons; the Mishi at the Gap |
| The Lowgate road | 321 | Over the Divide at Blowing Rock and down the escarpment to the lowlands | Simon (tolls) |
| The Wilkes road | 421 east | East from Three Forks | The crown, then Free Fork |
| The Watauga road | 421 west | Vilas and Cove Creek to the Tennessee country | Petra |
| The Elk road | 194 | Valle Crucis over Hanging Rock Gap to Banner Elk | Contested |
| The Sugar road | 184 | Banner Elk to Linville Gap | The Wheel |
| The North road | 421 north and 194 north | Three Forks past Northgate toward Virginia | The crown |
| The Elk road west | | Westwatch down Beech Creek to the Elk | The Wheel past Westwatch |
| The Gorge path | | Down the Linville Gorge from Linville | The Mishi |

- **Goods** flow along the roads:
  - Grain from the Watauga bottoms.
  - Lowland goods up the escarpment.
  - Herbs and timber from the west.
  - Contraband through the hollows.
- **Levels.** Mob levels already rise with distance from Pilgrim's Cross, so the safe crown core is low level and the frontier is high: the march and the Devils, the Elders' heights, and Grandfather.

### Territories in game (`rpg/Territory`, `world/MapEdits`)
- **Data.** The map editor drives this.
  - Realms are areas whose kind is `realm:<faction id>`. They are the zones (`MapEdits.REALMS`, `realmAt`).
  - World features are the subzones. The smallest feature under you wins, so a castle inside a town wins over the town.
  - Names drop the editor's note: "Hern Hall (royal castle)" shows as **Hern Hall**.
  - Edit the map, save, and rebuild (or drop the file in `<game dir>/corinthio/map-edits.json`).
- **Zone text.** WoW-style: entering a zone shows its name large, with the realm and "(Faction Territory)" below. The current zone or subzone stays at the top centre of the screen. Colours:
  - Sanctuary (Pilgrim's Cross): blue.
  - Friendly or better with the holder: green.
  - Neutral, Unfriendly or no holder: yellow.
  - Hostile or Hated: red.
  - Contested: orange.
- **Trespassing.** Entering ground whose holder is Hostile or worse to you prints a warning.
- **Rest areas.** See Rested.
- **Defending the land.** Each kill on a faction's ground gives +5 reputation with that faction, grey kills included, up to Honored. It doesn't apply if they are Hostile to you.

## What is in v0.1 (this build)

- The **Corinthio** world type: the real High Country of North Carolina at **1:1 in all three directions**. It covers 36.065–36.285 N and 81.615–81.905 W (about 26 × 24 km): Boone and all of Appalachian State's campus, Banner Elk, Sugar Mountain, Seven Devils, Foscoe, Grandfather Mountain and Blowing Rock.
  - It is built from OpenStreetMap (about 20,000 buildings, roads, creeks, lakes and land use) and AWS terrain tiles by `gradlew generateCorinthioData`, which writes `src/main/resources/corinthio/corinthio.bin`.
  - y 63 = 424 m above sea level. Ground runs from y 68 to y 1442 (Grandfather), and the dimension spans y −64 to 1535. F3 shows the real elevation.
  - Woods change with height: oak, tulip poplar, maple, hemlock and rhododendron in the valleys; birch, beech and maple on the slopes; red spruce and Fraser fir on the summits (the three biomes are valley, slopes and summit). Christmas-tree farms grow in rows.
  - A world border sits at the edge of the map.
  - Pilgrim's Cross, with its 11 NPCs, stands on **Sanford Mall** at App State.
  - The generator is `world/CorinthioChunkGenerator`, ported from the D.C. recreation mod's engine.
  - Opening the world shows Minecraft's "experimental settings" warning, because of the custom dimension.
- **Map editor**: run `corinthio-map.bat` (or `gradlew corinthioMap`) and the map opens at http://127.0.0.1:8765.
  - Views: a 2D map (relief, 50 m contours, land use, water, roads, buildings, place names) and a 3D terrain view. Search jumps to a place; the status bar shows x/y/z, real elevation and lat/lon under the cursor.
  - Notes: markers, paths and areas, each with a name, kind, colour and notes. **Copy /tp** gives the in-game teleport.
  - World features: Rectangle, Circle and Polygon tools draw see-through shapes. The fill colour shows the feature type (capital, castle, town, village, settlement, outpost, dungeon, shrine, camp, ruin, mine). The outline shows its allegiance: one of the five factions, Unaligned (dashed) or Contested (red and white). To set allegiance, use the Allegiance tool (choose a faction, then click shapes) or the panel buttons. Shapes can be dragged to move them. Edit the types and colours in `src/tools/map/legend.js`. The mod loads them as `MapEdits.FEATURES`, and `MapEdits.featureAt(x, z)` gives the feature at a spot (for territory, spawns and quests).
  - Terrain brushes: Raise, Lower, Flatten and Smooth, with undo and redo.
  - **Save** writes `src/main/resources/corinthio/map-edits.json`. The mod replays the terrain strokes on load (`world/MapEdits`), so they shape chunks generated after the next build. A server's own `<game dir>/corinthio/map-edits.json` overrides the copy in the jar.
  - Markers are loaded as `MapEdits.MARKERS`, ready for waypoints and quest locations.
  - Code: `src/tools/map` (page) and `tools/MapServer.java`. A link like `#at=x,z,zoom&3d` opens a set view.
- **Camera** (modelled on WoW's): a chase camera pivoting above the character's head, 9 blocks back by default. The mouse wheel zooms smoothly from 30 blocks out to first person (Ctrl+wheel still scrolls the hotbar). A camera you orbited swings back behind you horizontally when you move ("smart" follow), and keeps the pitch you chose. When a wall or hill comes between it and you, it jumps in at once and glides back out when the way clears. No view bob, and no FOV zoom when running.
- **Music**: your own `.ogg` files in `<game folder>/corinthio/music` play shuffled in Corinthio worlds, with silences between tracks as in WoW, on the Music volume slider. Minecraft's music stays quiet while the folder has tracks. The mod ships no music.
- **Controls (WoW defaults; applied only in Corinthio worlds, and your own keys are restored and saved when you leave)**:
  - Mouse: the cursor is always visible (it hides only while a button is held, and always comes back). **Left-drag** orbits the camera, **right-drag** steers the character, and **both buttons** run forward.
  - **Left-click** targets a mob or NPC (the target gets an outline and a target frame). Left-click on nothing clears the target.
  - **Right-click**: talk to NPCs, open doors and chests, place blocks, use and eat items, start **auto-attack** on enemies. **Hold right-click** on a block to gather (mine) it.
  - **W/S** forward and back (backpedalling is slower). **A/D** turn (strafe while right-dragging). **Q/E** strafe. **Space** jumps. **X** sits (crouches). **Num Lock** toggles autorun. **Numpad /** toggles run and walk (you run by default).
  - **Tab** targets the nearest enemy in front of you. **Esc** stops a cast, then clears the target, then opens the menu. **1–0, -, =** press the 12 action buttons.
  - **B** bags, **C** character, **P** spellbook, **L** quest log, **Y** achievements, **O** player list, **Enter** chat. You can keep walking with windows open.
- **HUD (MMO-style; Minecraft's hotbar, hearts, hunger, XP bar and effect icons are hidden in Corinthio)**:
  - Player frame: skin portrait, level badge, name, calling and faction, health bar and resource bar (Mana blue, Fury red, Energy yellow). It gets a red border in combat, and buffs and debuffs with timers sit below it.
  - Target frame: a 3D portrait, a level badge coloured by difficulty (grey/green/yellow/orange/red, "??" for far above you), health with %, Footpad combo points, and the target's auras.
  - A 12-button action bar with key labels, cooldown sweeps and timers, the global cooldown, blue when short of resource, and bag counts on items. Hover for a tooltip, click to use. The hotkey turns red when the target is out of range.
  - **Action bars and keys** (as in the classic game): 72 action slots in six pages of twelve, plus a stealth bar.
    - The main bar shows one page. Shift+1 to Shift+6 picks a page, Shift+wheel turns it, and the arrows beside the page number do the same.
    - Page 5 is also the Bottom Right Bar and page 6 the Bottom Left Bar. Each shows above the main bar once something is on it, and while a window is open so you can drag onto it.
    - While stealthed, a Footpad's first page is replaced by the stealth bar. The first time you stealth, it starts as a copy of page 1.
    - Every button is a rebindable key under Options > Controls > "Saints & Sins: Action Bars": Action Button 1-12 (1-9, 0, -, =), Bottom Left and Bottom Right Action Button 1-12 (unbound), and Next and Previous Action Bar. The buttons show whatever key is bound.
    - Alt + a key casts a helpful ability on yourself without losing your target. Harmful abilities ignore Alt.
    - Spell queue: an ability pressed in the last 0.4 sec of the global cooldown, a cast or its own cooldown goes off the moment it can, like the classic game's spell queue window. Only the last press is kept, and it is dropped after a second.
    - New abilities fill the first empty slot of pages 1 to 6.
  - XP bar (hover for numbers), micro-menu (Character, Spellbook, Quest Log, Bags, Menu), cast bar, red error text ("Out of range.", "Not enough mana."), a level-up banner, floating combat text and the quest tracker.
- **Windows** (`client/WindowsScreen`), several at once over the live world:
  - Character: paper doll with 17 slots (head, neck, shoulder, back, chest, tabard, wrist, hands, waist, legs, feet, two rings, two trinkets, main and off hand) and a stats panel.
  - Bags: a 16-slot backpack and four bag slots (see Bags below), your free slots and money. Spellbook: lists the calling's abilities. Merchant: items with prices, a Sell junk button and paging.
  - Click to pick up and click to drop, onto the bags, the doll or the action bar. Right-click equips or uses (and sells, at a merchant). Shift-click puts an item on the bar. Dropping outside asks before destroying.
  - Character, Spellbook and Merchant share the left side; opening one that doesn't fit closes the oldest.
- **Callings** (classes, picked after the faction; `rpg/Calling`):

  | Calling | Resource | Armour | Weapons |
  |---|---|---|---|
  | Templar | Faith (starts full, refills between fights) | plate | sword, axe, mace, polearm, shield |
  | Footpad | Energy + combo points | leather | dagger, sword, mace |
  | Hedge-Witch | Mana (Rituals) | cloth | dagger, staff, wand |
  | Herald | Mana (Spells) | cloth | dagger, staff, wand, sword |
  | Wheelwright | Mana | leather | staff, mace, dagger |
  | Missionary | Mana (Prayers and Spells) | leather | staff, mace, fist, dagger, polearm |
  | Hospitaller | Mana | mail, plate from 40 | sword, mace, axe, polearm, shield |
  | Huscarl | Fury | mail | axe, sword, mace, polearm, shield, thrown |
  | Longhunter | Mana | leather, mail from 40 | gun, bow, crossbow, thrown, axe, dagger |
  | Moonshiner | Energy | leather | thrown, gun, dagger, mace, fist, axe |
  | Collier | Fury (most from blows taken) | mail | axe (pick), mace, polearm, shield |
  | Fiddler | Mana (Songs) | leather | dagger, sword, mace, staff, wand, fiddle |
  | Wyrd-Reader | Mana | cloth | staff, wand, dagger |
  | Anchorite | Mana | cloth | staff, wand, dagger, mace |
  | Reiver | Fury | leather, mail from 40 | polearm (lance), sword, axe, dagger, crossbow, shield |

  - Each calling has 7–8 abilities from level 1 to 14 (`data/.../corinthio/abilities/*.json`), learned as you level and placed on the bar.
  - Ability effects: weapon strikes, direct damage, DoTs and HoTs (leech), heals, absorb shields, stun, root, slow, fear, "stillness" (breaks on damage), stealth, sprint, buffs (party), combo builders and finishers, charge, blink, knockback, resource gain, life tap and cleanse. Requirements cover combo points, target below X%, stealth, out of combat and minimum range.
  - Cast times break if you walk or jump. A global cooldown applies (1.5 s, or 1 s for energy). Range, facing and line of sight are checked.
- **Stats and levels** (`rpg/Stats`, `rpg/MobLevels`):
  - Stats: Strength, Agility, Stamina, Intellect, Spirit, Armor, Attack and Spell Power, crit, dodge and mp5. Health = 10 + 2×level + Stamina/2.
  - Levels 1–60, XP to next level = 8L(45+5L). Kills give XP by level difference; grey mobs give none.
  - Mobs get a level from their distance and height from Pilgrim's Cross, which scales their health and damage. A same-level fight takes about 20–30 s.
  - Out of combat, health regenerates from Spirit (natural regeneration is off and hunger stays full). Death keeps your bags.
- **Items** (`rpg/ItemDef`, `data/.../corinthio/items/*.json`, 81 items):
  - Quality colours: Poor grey, Common white, Uncommon green, Rare blue, Epic purple, Legendary orange.
  - Each item has an item level, a required level, binding (on pickup or on equip, then Soulbound, which can't be dropped), Unique, slot and armour or weapon type, damage, speed and DPS, armour, stats, green "Equip:" and "Use:" lines, quoted flavour text, stack size and a sell price.
  - Tooltips are in MMO order and compare with what you have equipped.
  - Calling proficiency and level requirements stop gear counting, and red text in the tooltip says why.
  - Consumables: food and drink (out of combat, broken by damage), draughts on a shared 1-minute cooldown, scrolls, and the **Pilgrim's Token** hearthstone (10 s cast, 15 min cooldown).
  - Money is gold, silver and copper (100c = 1s, 100s = 1g). Loot rolls coin and a quality tier from the mob's level and kind (beast or monster).
  - Vendors: an NPC with a `"vendor": [item ids]` list has a "Browse goods" option. At the hub, Goodwife Emmet sells food and Mags Pennywhistle sells gear and tabards.
  - A Corinthio item is a vanilla item stack tagged `saintsandsins:item` (its look comes from the base item). Vanilla items still work: blocks placed from the bar or bags land where the cursor points.
- **NPCs**: data-driven, with name, faction title, and a **!** (quest available), yellow **?** (ready to turn in) or gray **?** (in progress) over their heads. Right-click to talk.
- **Quests**: data-driven JSON (kill, collect and talk objectives; XP, item and reputation rewards; prerequisites; faction locks; mutually exclusive quests). 13 starter quests. Quest log on **L**.
- **Factions**: picked on first join (Mishi also pick a patron sin), with a reputation matrix and standings.
- Commands: `/Corinthio faction | rep`, plus `/Corinthio reset <player>`, `/Corinthio rebuildhub` and `/Corinthio quest <id>` (start any quest at once, for testing) for ops.

## Stats, skills and the item system (classic-MMO rules)

- **Primary stats**: Strength, Agility, Stamina, Intellect, Spirit, as before (see `Stats.java` for every formula), plus **Conviction**: how committed one is to their ideals and their faith. Every calling starts at 15 (Templar 22) and gains 1 a level; the devout gain more (Templar 3; Hospitaller, Missionary, Anchorite and Wheelwright 2). Gear carries it through the suffixes of Zeal, of the Crusader (Strength), of the Pilgrim (Stamina) and of the Vigil (Intellect); the old Spirit suffix "of Faith" is now "of the Spirit". It drives the Templar's Faith and all patron magic: patron abilities use **Patron Power** = Conviction × 0.15 + gear spell power in place of Spell Power (Intellect × 0.12 + gear). An ability is patron magic if its text starts "Prayer.", or if it is a holy work of the Templar, Hospitaller, Anchorite or Missionary; "Spell." abilities (spoken persuasion, Charisma in the lore), rituals, draughts and runes stay on Intellect. A `"patron": true/false` field in the ability JSON overrides this (`AbilityDef.patron()`). Mana pool and spell crit still come from Intellect. *Not a WoW stat* (WoW has five primaries). Charisma, which drives Spells, is lore only and not a stat in the game.
- **Secondary stats** (item "Equip:" lines and set bonuses): attack power, ranged attack power, spell power, hit, spell hit, crit, spell crit, haste, dodge, parry, block, block value, defense, mp5, health per 5, run speed, armour, the five resistances (fire, frost, nature, shadow, arcane, or all), and undead slaying (`undead_ap`, `undead_sp`, Witcher-style silver).
- **Weapon skills**: one per weapon type (two-handed swords, axes and maces are separate). The cap is 5 × level. A weapon you have never used starts 25 points behind, and each landed blow can raise it ("Your skill in Swords has increased to 37."). **Defense** rises when you are attacked. Gear can add `skill_<type>` and `defense`.
- **Attack table** for your swings (one roll): miss, dodge, parry (monsters, from the front), glancing blow (auto-attacks; about 95% damage against your own level), crit, hit. Each point of the target's defense (5 per level) above your skill adds 0.1% miss (0.2% past 10 points), 0.1% dodge and parry, and takes 0.04% crit. Specials roll miss, dodge and parry, then crit on their own.
- **Spells** hit 96% of the time against your own level, 95% and 94% at +1 and +2, then 11% less per level. A miss shows "Resist". Spell hit gear lowers it, to a floor of 1%.
- **Being hit**: miss, dodge, parry (Templar and Footpad only), block (shield), crit (×2), and crushing blows (×1.5, from mobs 15 or more skill above your defense). Ranged attacks can crit too. Your dodge, parry and block move 0.04% per point of your defense skill against the creature's weapon skill (5 × its level). A creature's spell misses you 4% of the time at its own level, 5% and 6% when you are one and two above it, then 11% more a level, and shows "Resist". A blow from behind can leave you **Dazed** (slowed for 4 sec): 20%, plus 4% for each level the creature has over you, at most 60%. Dodge, parry and block work only from the front, and arrows cannot be parried. Magic is resisted by school, about 0.75 × resistance ÷ (5 × attacker level).
- **Ranged slot and Shoot**: bows, crossbows, handgonnes (guns), thrown weapons and wands. Every calling starts with **Attack** in its first bar slot (toggles auto-attack on the target). **Shoot** fires the ranged weapon and repeats as fast as its speed allows; it starts on the bar only for a calling whose kit has a ranged weapon (the Longhunter), and stays in the spellbook for the rest.
- **Halberds, flails and slings** (not WoW weapon types; they use the same rules as the others, each with its own weapon skill): halberds are two-handers (3.7 s swing) split off from polearms, carried by the Templar, Hospitaller, Huscarl, Longhunter, Collier and Reiver. Flails come one-handed (2.8 s) and two-handed as war flails (3.6 s), for the Templar, Wheelwright, Missionary, Hospitaller, Huscarl, Moonshiner and Collier. Slings sit in the ranged slot (2.4 s) and throw sling stones (River Stone, Fired Clay Glans, Cast Lead Glans, Inscribed Glans, Thunderstone Glans), for the Footpad, Wheelwright, Missionary, Longhunter, Moonshiner, Fiddler and Reiver. Plain copies are sold by weaponsmiths, sling stones by general goods vendors; greens, worn whites, a few rares and two epics (Shepherd-King's Sling, Flail of the Last Harvest) drop in the world.
- **Starting kit**: basic armour and one weapon for the calling, with bread, water and the pilgrim's token, handed over when you arrive at your faction's start (the tutorial), not at character creation. Wands deal arcane damage and use spell hit and spell crit.
- **Callings' arms**:

  | Calling | Armour | Weapons |
  |---|---|---|
  | Templar | mail, plate from 40 | swords, axes, maces, polearms, daggers, fists, shields, bows, crossbows, guns, thrown |
  | Footpad | leather | daggers, swords, maces, fists, bows, crossbows, guns, thrown |
  | Hedge-Witch | cloth | daggers, staves, swords, wands, off-hand |
  | Herald | cloth | daggers, staves, swords, wands, off-hand |
  | Wheelwright | leather, mail from 40 | staves, maces, daggers, fists, axes, shields, off-hand |
  | Missionary | leather | staves, maces, fists, daggers, polearms, off-hand |
  | Hospitaller | mail, plate from 40 | swords, maces, axes, polearms, shields, off-hand |
  | Huscarl | mail | axes, swords, maces, polearms, shields, daggers, thrown |
  | Longhunter | leather, mail from 40 | guns, bows, crossbows, thrown, axes, daggers, swords, polearms |
  | Moonshiner | leather | thrown, guns, daggers, maces, fists, axes |
  | Collier | mail | axes, maces, polearms, shields, thrown, guns |
  | Fiddler | leather | daggers, swords, maces, staves, wands, off-hand |
  | Wyrd-Reader | cloth | staves, wands, daggers, off-hand |
  | Anchorite | cloth | staves, wands, daggers, maces, off-hand |
  | Reiver | leather, mail from 40 | polearms, swords, axes, daggers, crossbows, bows, thrown, shields |

- **Faith** (Templar only, `Calling.Resource.FAITH`): scales with **Conviction**. The pool is 80 + Conviction / 2 (about 90 at level 1, 180 at 60) and is full when a fight starts. Every Faith gain is multiplied by 1 + Conviction / 200 (about 1.1× at level 1, 2× at 60): out of combat it refills 8 a second, in combat 1 a second, plus a little from every blow struck (damage × 1.2) or taken (damage × 1.5), and prayers restore it: Paternoster (25, instant, 30 sec cooldown) and Kyrie Eleison (50 and a small heal, 2 sec cast, 2 min cooldown). Templars fight on Faith, not rage. *Not a WoW resource* (WoW Templar-type Warriors use Rage; this is closer to Energy that starts full).
- **Where the peoples live, and NPC names.** Every town and profession staff NPC has a people that fits the place (its `skin` is a `looks:<race>:...` spec) and a name from that people. `tools/assign_staff.pl` deals them from `tools/historical_names.json` (fixed seed, no repeated names, gender kept). NPCs already in a world take their new name and look when they load.
  - **Mostly English and early American.** Corinthio is an English-settled mountain country. In every place about half or more of the people are Anglo-Saxons, and half of those carry early American mountain names rather than 1881 English ones. After them come Britons (Welsh and Cornish), Half-Squatch and Lumbee. The other peoples are small minorities, found where the lore below puts them.
  - **Crown lands.** Three Forks, Hern Hall, Lowgate and Blowing Rock are mostly Anglo-Saxons and Britons, with a Roman minority (House Hern claims St. Peter). Jewish, Hellene and Moorish physicians, scholars and merchants serve the court and the turnpike trade, with a few Chinese printers, Philistine smiths and Ethiopian pilgrims. Hardly any Half-Squatch live in the valley towns. The farm villages (Aho, Cove Hall, Mast, Vilas, Sugar Grove) are Anglo-Saxon country with some Half-Squatch and Lumbee families on the edges. The forts are Roman and Saxon garrisons.
  - **The Order's march.** Anglo-Saxon and Briton men-at-arms and knights, with Nephilim and a few Roman knights, Ethiopian monks, and Leonine, who serve the monasteries as Jerome's lion did.
  - **The Wheel's high west.** Anglo-Saxons and Britons (the Elders claim Merlin's blood), Edenites and Nehushtani (herb and nature folk), Half-Squatch from the high hollows, some Anglo-Saxon rune-readers and Chinese herbalists who came up the Elk River trade.
  - **The Seven Devils.** Anglo-Saxon converts to the cult, with Nephilim and Nehushtani, with Philistines (who served Dagon), Leonine, and pagan Hellenes, Romans and Saxons. No Jewish, Ethiopian or Moorish NPCs serve the sin cult.
  - **The Ashen margins.** Anglo-Saxon settlers, Half-Squatch and Lumbee hunters and holdouts. Chinese and Philistine powder-makers and smiths, most of them at Powder Hollow. Moorish and Jewish traders at Jack Coin's untaxed market.
  - **Pilgrim's Cross** has every people.
  - **Name sources.** Real peoples are named from pre-1914 records that contain them:
    - Jewish: 1881 England and 1900–1910 US censuses.
    - Hellenes: London Greek merchant families in 1881, and Greeks in US censuses.
    - Romans: Italians in the 1881 London and US censuses.
    - Anglo-Saxons: the 1881 census.
    - Britons: Welsh and Cornish names in the 1881 census.
    - Lumbee: Robeson County censuses, 1880–1910.
    - Chinese: 1880–1910 US censuses, family name first ("Shee" is how census takers wrote a married woman).
    - Moors: Fez merchant families in 1881 Manchester.
    - Ethiopians: 19th-century British records; given name plus father's name.
    - Philistines: no modern records, so the kings named in Assyrian records and the Bible, as "Mitinti of Ashdod".

    Fantasy peoples (Nephilim, Half-Squatch, Edenites, Leonine, Nehushtani) are named from Old English (Domesday and charters, with bynames such as "Eadwine the Fowler"), Old Gaelic (the annals, with patronymics such as "Flann mac Conaill") and old American names (1790–1850 mountain censuses). Half-Squatch lean to the old American names.
  - Story characters keep their hand-written names for now.

- **Writing style** (all player-facing text): no em dashes; no lists of three used for rhythm ("X, Y and Z"), above all ones that grow longer; no "not only X, it's also Y" or "the true meaning of"; no closing line about the future; one ending, not several; no stock metaphors (weaving, threads, tapestry, cooking, painting, dance, symphonies); none of the usual AI words (delve, tapestry, testament to, vibrant). Plain, concrete sentences.
- **The ten later callings** (drawn from pre-Norman England, the First Crusade and Appalachian history; abilities in `abilities/<calling>.json`, talents generated into `talents/<calling>.json`, capstones in `abilities/talents_callings.json`, starting gear in `items/starter_callings.json`, a trainer in each of the five capitals):
  - **Missionary** (support and evasion). Isaiah 52:7, "how beautiful upon the mountains are the feet". Prayers (Good Tidings, Go Ye Into All the World) and plain-conviction Spells (Be Thou Whole, Fear Not). Movement is the motif, carried by the abilities rather than by free-running controls: Beautiful Feet (leap forward and speed), Make Straight the Way (charge an enemy and slow it), Leap of Faith (run to an ally and shield them), Turn the Other Cheek (dodge), Shake Off the Dust (slow nearby enemies and back-flip away), Go Ye Into All the World (party speed and haste). Leaps take no landing damage. No passive movement changes: the Missionary jumps and falls like anyone else.
  - **Hospitaller** (healer or tank, WoW Paladin): Knights of St. John, "our lords the sick", Krak des Chevaliers.
  - **Huscarl** (two-handed melee, WoW Warrior): Dane-axe, shield-wall, Maldon, the "Out! Out!" cry at Hastings.
  - **Longhunter** (ranged, WoW Hunter without a pet): long rifle, snares, Over-Mountain Volley (Kings Mountain), Play Possum (Feign Death).
  - **Moonshiner** (Energy, thrown fire and poison): jars of white lightning, sour mash, still-smoke.
  - **Collier** (tank, Fury mostly from blows taken): pick, black-powder charges, Cave-In, the Red Bandana (Blair Mountain).
  - **Fiddler** (Songs: party buffs and arcane damage, WoW has no bard): tunes are public-domain fiddle tunes (Soldier's Joy, Shady Grove, Cluck Old Hen, Bonaparte's Retreat, Sally Goodin).
  - **Wyrd-Reader** (shield-and-foresight healer, WoW Discipline Priest): Anglo-Saxon runes and wyrd.
  - **Anchorite** (holy and shadow caster, WoW Priest): St. Cuthbert, the Desert Fathers, "All shall be well".
  - **Reiver** (hit-and-run melee): Border Reivers, ancestors of many Appalachian settlers; Hot Trod, Blackmail (a leeching bleed), Jeddart Justice.
  - New engine pieces: the `leap` effect (forward or back, no landing damage), `mult`/`bonus` on `ranged`, Fury for every Fury calling (`Calling.furyFromHits`), threat for tanks (`Calling.tank`), attack power per calling (`Calling.attackPower`).
  - Level-60 sets for the ten later callings: see Loot progression.

- **Item budget**: every item's numbers come from its item level, quality and slot (see `ItemDef.java`). The stats written in JSON are only *proportions*, scaled to fit. Armour and weapon damage are computed the same way. Use `"budget": false` to hand-set an item.
- **Random suffixes**: `"suffix": "caster|agile|strength|hybrid|leather|mail|any"` makes the item drop as "... of the Owl/Fox/Ox/..." variants.
- **Procs**: `"proc": {"ppm" or "chance", "type": damage|drain|heal|buff|stun, ...}` on a main-hand weapon.
- **Item sets**: `corinthio/item_sets/*.json`, with 2/4/6/8-piece bonuses shown under "Set:" in the tooltip.
- **Quest "choose one" rewards**: `"rewards": {"choice": [ids]}`. The quest gives the one that best fits your calling (armour you can wear, then the stats you want). The quest window shows which one you will get.

- **Armour**: the classic diminishing formula, scaled to Corinthio's small numbers: reduction = armour ÷ (armour + 20 + 4.25 × attacker level), at most 75%. Against level 60 that is about 10% in cloth, 30% in leather or mail, and 55% in full plate with a shield. Minecraft's own armour is switched off. Creatures have armour too (see below).
- **Gear and items follow the classic game, not Minecraft** (`mixin/ItemUseMixin.java`, `mixin/SlotInsertMixin.java`, `Rpg.checkGear`):
  - A Corinthio item never does its base item's vanilla thing: tridents aren't thrown, shields aren't raised, lanterns and bamboo aren't placed, leads and horse armour do nothing, and maces get no smash. Weapons lose their vanilla mining speeds.
  - Only gear you could equip stays in the armour and hand slots. Vanilla armour, elytra, totems, anything picked up into the weapon slot, a piece you're too low for, or an off-hand item next to a two-hander goes back to the bags (checked twice a second). "Binds when equipped" applies however it got there.
  - "Unique" gear can't be worn twice (two of the same ring) or bought while you have one.
  - The world's anvils, grindstones, enchanting, crafting and smithing tables, looms, stonecutters, furnaces, brewing stands and cauldrons are scenery. Gear is made by professions and repaired by smiths.
  - Corinthio items are never crafting materials. Soulbound items only go in your bags or your ender chest (your bank), never another chest. A soulbound item that spills from full bags can only be picked up by you.
  - Item frames and armour stands don't take your weapon.
  - Creatures drop no vanilla loot or XP orbs; their loot is on their corpse.
  - **The world is fixed**, as in the classic game. Players can't break blocks (block-break speed 0; a click on an ore or herb node starts the gathering cast instead). They can't place, pour, light or till anything (Minecraft's adventure-mode rule). Creatures don't move blocks (mobGriefing off) and fire doesn't spread. Doors, chests, mailboxes and the like still open. Creative-mode ops can still build.
  - **Bags** (`rpg/Bags.java`), as in the classic game:
  - Every character has a 16-slot backpack and four bag slots. A bag is an item with `"bag_slots"`. Right-click it in your bags to put it in the first empty bag slot, or drop it on a bag slot. Right-click a bag slot to take the bag out. Bags can only be moved while empty ("You can only put empty bags inside other bags.").
  - The bag window shows the bag bar, then the backpack and each bag, ten slots to a row, with the free count. The bank, mail and auction windows show every bag slot.
  - Loot, purchases and rewards fill the backpack first, stacking where they can. With every slot full, loot falls at your feet for you alone, and anything that lands outside the bags (a pick-up, `/give`, an old save) goes to your mailbox from "The Postmaster".
  - Bags (`items/bags.json`, `tools/gen_bags.pl`): Tow Sack (6) and Drover's Poke (8) at every general-goods vendor, Peddler's Satchel (10) and Packhorse Pannier (12) in higher towns; tailored Tow-Linen Bag (6), Linsey-Woolsey Bag (8), Worsted Pack (10), Silkweed Bag (12) and Hexweave Bag (14); world drops Tinker's Pack (10, green) and Wayfarer's Knapsack (16, blue); the Bottomless Purse of Usury (18, epic) from the Tallyman in Greed's Vault. At most 88 slots in all.
  - Stacks follow the classic sizes where Minecraft allows: 20 for food, cloth, herbs, ore and trade goods, 5 for draughts. Ammunition stacks to 99, not 200, because Minecraft caps every stack at 99.
  - Contents live in each bag item, so they save and reach the client with the inventory. Minecraft's hotbar slots 1 to 8 and the rest of its inventory are no longer storage.
  - Not done yet: the bank is still 28 plain slots (the classic game has 24 plus six bank bag slots you buy), and there are no special bags (quivers, herb or soul bags).
- **Ammunition**: bows and crossbows fire arrows, guns fire shot. Each shot uses one from your bags, the best you're high enough level for, and adds its damage per second × the weapon's speed. With none: "You have no arrows." Arrows and shot (`items/ammo.json`, five tiers, levels 1–52) are sold by the 99 at every general-goods vendor for that town's level. Wands and thrown weapons need none.- **Damage follows the classic game, not Minecraft** (`rpg/WowDamage.java`, `mixin/LivingDamageMixin.java`). Where the two disagree the classic rule wins:
  - **Creatures hit by level**, not by which Minecraft mob they are or the world's difficulty. A normal creature swings every 2.0 sec for about 5% of a same-level player's health (reference health H(L) = 20 × (1 + 0.12 × (L − 1)), swing H(L) ÷ 20, ±15%). Elites hit ×2 and rares ×1.25. Dungeon and raid creatures use their own multiplier from the instance file: dungeon trash about ×1.3, dungeon bosses ×2–3, raid trash ×4–5, raid bosses ×7.5–9. Ranged attacks, potions and blasts are scaled by the time since that creature last hurt anyone, so no Minecraft mob out-damages the swing timer.
  - **Health by level** for every creature (H(L), elites ×3), whatever its Minecraft model.
  - **Level gaps** count as they do in the classic game, where health grows about elevenfold from level 15 to 60 (ours only triples). A blow across a level gap is scaled so it takes the same share of health it would there. A level-15 creature barely scratches a level-60 player, and a level-60 player cuts through it.
  - **Creature armour**: 2.5 × level (bosses 3.1 × level), by the same formula as players' armour, against physical attacks only. Spells ignore it.
  - **Turned off**: Minecraft's armour points, Protection enchantments, Resistance potions, invulnerability frames against creatures, shield blocks (blocking is the Block roll), sword sweeps, jump-crits and weak half-charged swings (a swing waits for the weapon's timer), knockback from ordinary blows, witches' 85% magic resistance and guardians' thorns.
  - **The world takes a share of your health**:
    - Falls do nothing below 13 blocks and kill at 60.
    - Lava takes 10% a second.
    - Fire takes 2–3% a hit.
    - Drowning takes 5% a second once a minute of breath runs out. A breath bar shows under water.
    - Suffocation is a 1% nudge.
    - Anything else takes its share of a 20-health body.
- **Ability ranks**: an ability gains a rank every 6 levels after it is learned (up to Rank 10). Each rank's base numbers grow as mob health does. The tooltip shows the rank, and level-ups announce "Your [Bogey Fright] has reached Rank 2."
- **Level-ups** report the gains, the classic way: "You have gained 2 hit points and 9 mana." and "Your Intellect increases by 3."
- **Spell pushback**: a hit while you cast or channel delays the cast by 0.5 sec (twice per cast at most) instead of breaking it. Item casts (food, the Pilgrim's Token) still break.
- **Rested** (rested experience): rest areas are Pilgrim's Cross plus the capitals, towns, villages, castles and shrines of factions at least Neutral to you (see Territories). Time away fills a pool, at 5% of a level per 8 hours if you logged out in a rest area and a quarter of that elsewhere. Standing in a rest area fills it at the same rate, up to 1.5 levels. While rested, kills give double experience, and the XP bar turns blue with the rested amount shaded ahead.
- **Test commands** (ops): `/corinthio item <id>`, `/corinthio level <n>`, `/corinthio money <copper>`, `/corinthio hub` (teleport to Pilgrim's Cross), `/corinthio captest` then `/corinthio captest report` (casts every talent capstone at spawned dummies and logs the results) and `/corinthio combattest` (prints the attack-table and armour numbers to the log).

### The catalogue (generated: `catalog_*.json`)

- **Greens** in seven bands (item levels 8, 15, 22, 30, 38, 46, 54), with random suffixes:
  - Cloth: Homespun → Linsey → Hedgeweave → Chapel → Vesperweave → Gloamsilk → Seraphweave (dyed).
  - Leather: Rawhide → Buckskin → Ridgehide → Bark-Tanned → Painterhide → Wampushide → Ravenhide.
  - Mail: Ring-Knit → Riveted → Brigand → Holler-Forged → Thunder-Ring → Wyrmscale → Stormlink.
  - Plate (level 40 and up): Bastion → Saintsteel → Gravewarden.
- **Weapons** climb an Elder Scrolls-style material ladder: Iron → Steel → Silvered (with undead slaying) → Deepforged → Fae-Wrought → Moonglass → Blackthorn. Woods climb Ash → Yew → Witch-Hazel → Rowan → Hawthorn → Elder → Blackthorn. Handgonnes run from the Iron Handgonne to the Blackthorn Blunderbuss. Each band also has jewellery, cloaks, lanterns and shields.
- **Blues**: six named drops per band (the Holler, Knob, Barrow, Hollow, Thornwood, Brimstone and Gravewatch series).
- **Monster-hunter schools** (Witcher-style), level 22 sets of five pieces plus a silvered weapon:
  - School of the Barghest (mail, Templar).
  - School of the Wampus (leather, Footpad).
  - School of the Thunderbird (leather, Wheelwright).
  - Circle of the Whippoorwill (cloth).

  The Contracts give the pieces.
- **Level-60 calling sets** (WoW dungeon-set style, eight pieces): Ascalon's Oath (Templar), Highwayman's Regalia (Footpad), Hedgerow Raiment (Hedge-Witch), Silver Tongue Vestments (Herald), Rootbinder's Garb (Wheelwright).
- **Named epics** from English fable, Arthurian myth and American tall tales (Baldur's Gate and Skyrim-style artifacts):
  - Jack the Giant-Killer's Shoes of Swiftness, Coat of Darkness, Sword of Sharpness and Cap of Knowledge.
  - Gauntlets of Hob-Strength, Saint Michael's Mercy, Matins, the Gloaming and Whistling Iron.
  - The Answer of the Lake and Pridwen.
  - Wayland's Maul, Herne's Yew, Puck's Wand and the Merlin-Thorn Staff.
  - Ol' Betsy, Bunyan's Felling Axe and John Henry's Hammer.
  - The Hand of Glory, a Witch-Bottle and more.
- **Loot progression** (`tools/gen_loot_progression.pl`, the classic-MMO ladder). World kills roll once: grey vendor trash 36%, worn white gear 9%, a green 4.5%, a blue 0.45%, a world epic 0.05%. Beasts drop only grey parts (45%) and their skins. Every roll picks from items within a few levels of the creature.
  - Greys (`catalog_junk.json`): ten bands from 15 to 60, beast parts ("Grizzled Claw") and humanoid pocket trash ("Torn Indenture"), worth more each band.
  - Whites (`catalog_white.json`): a worn copy of every green ("Frayed Linsey Robe", "Rusted Riveted Hauberk"), armour and weapon damage only.
  - World epics bind when equipped, so they can be sold on.
  - Rare and elite creatures add one more green or blue.
  - Dungeon bosses drop blues from their own tables.
  - **Dungeon sets** (Tier 0, blue, item level 60): Greed's Vault bosses drop the five old sets plus one for each later calling: Circuit Rider's Garb (Missionary), Bulwark of Krak (Hospitaller), Hall-Guard's Byrnie (Huscarl), Over-Mountain Man's Mail (Longhunter), Stillkeeper's Leathers (Moonshiner), Deep Seam Harness (Collier), Fair-Day Finery (Fiddler), Runecaster's Weeds (Wyrd-Reader), Anchorhold Sackcloth (Anchorite), Steel Bonnet Jack (Reiver).
  - **Raid sets** (Tier 1, epic, item level 66): one per calling. Each of the Seven Sins in the Sevenfold Temple drops one slot and Silene drops the helm, always one set piece per boss on top of its own table. Silenebane Plate, Garb of the Midnight Road, Witchfire Regalia, Gilded Tongue Regalia, Elderroot Vestments, Raiment of Good Tidings, Plate of the Siege of Acre, Byrnie of Maldon, Kings Mountain Mail, White Lightning Leathers, Red Bandana Harness, Soldier's Joy Finery, Weird Sisters' Weave, Habit of the Showings, Hot Trod Jack. Bonuses at 3, 5 and 8 pieces.
- **Vendors**: Tobias Wren (Weaponsmith and Fletcher, Pilgrim's Cross) sells plain weapons, bows, wands and handgonnes for the first three bands.

### Talents (`corinthio/talents/<calling>.json`, `Talents.java`)
- **Points**: one per level from 10, so 51 at level 60. Open the window with **N** or the micro-menu.
- **Trees and tiers**: three trees per calling, laid out as 7 tiers × 4 columns. Each tier needs 5 more points spent in that tree, and some talents require another talent to be maxed first.
- **Capstone**: at 30 points in a tree, the 1-point tier-7 talent teaches an ability (`"talent": true` in `abilities/talents.json`).
- **Effects** (`per_rank`):
  - `bonus` adds flat stats.
  - `stat_pct` adds percent Strength, Agility, Stamina, Intellect, Spirit or armour.
  - `ability` changes abilities matched by id list, `school` or `all`: damage %, heal %, crit %, cost, cast time and cooldown.
- **The trees** (calling: trees, then their capstones):
  - **Templar**: Dragonslayer, Zeal, Bulwark. Capstones: Ascalon's Stroke, Zeal of the Order, Pridwen's Ward.
  - **Footpad**: Cutthroat, Brawler, Shade. Capstones: Slit Purse, Flurry of Fists, Gone to Ground.
  - **Hedge-witch**: Blight, Hedgecraft, Malice. Capstones: Rot of Ages, Witching Hour, Black Word. The Hedge-Witch serves no patron: it works Rituals (Intellect) and a few Spells (Bogey Fright, Black Word), so none of its magic draws on Conviction.
  - **Herald**: Kindling, Rime, Rhetoric. Capstones: Word of Wildfire, Word of Winter, Word of Command.
  - **Wheelwright**: Root, Ember, Hide. Capstones: Rebirth Draught, Thunderbird's Call, Wolf Spirit.
- **Confession (respec)**: the **Confess** button clears every talent and works only at Pilgrim's Cross (within 40 blocks of the hub). The alms rise each time: 1s, 5s, 10s, 15s, and so on, capped at 50s.
## Towns and the economy (classic-MMO town services: `econ/`)

Every faction town now works like a classic-MMO town. The staff come from a generated file (`npcs/town_staff.json`, made by `gen_staff.ps1`), and each staffer has a `role`, `town`, `site` and `level`.

- **Who stands where:**
  - The five faction seats count as capitals: Three Forks, Valle Crucis, Banner Elk, the Seven Devils and Free Fork. Each gets an innkeeper, banker, auctioneer, armorer, weaponsmith, general goods merchant, all five calling trainers and a hawk master.
  - Other towns get an innkeeper, general goods, an armorer and a hawk master.
  - Villages, settlements and camps get an innkeeper, general goods and a hawk master.
  - Castles, outposts and the large temples get a quartermaster and a hawk master.
  - Pilgrim's Cross gets an innkeeper, a banker, a hawk master, the five trainers and a mailbox, so new characters can train from level 2.
- **Fitting out real buildings (`Towns.java`):**
  - The first time a player comes within about 70 blocks of a town's busiest street, the town is fitted out. The busiest street is where the most shop-sized mapped buildings stand.
  - The nearest whole ground-level buildings (40 to 1500 m²) become the shops. The inn and the auction house want the bigger rooms.
  - Each shop gets:
    - a cleared room with a floor for its trade
    - a door on the side nearest a road, with a landing and steps
    - hanging lanterns
    - a counter with the keeper behind it and a walkway to it
    - wall furnishings: inn smokers, barrels and tables with chairs; bank chests and bars; anvils, blast furnaces and grindstones; bookshelves and lecterns
    - a sign outside
  - The inn also gets a mailbox outside its door.
  - The hawk master gets an outdoor roost (a plank deck with perches and hay).
  - A town with no fitting building gets a market stall: posts, a cloth canopy and a counter.
- **Merchants:**
  - Buy and sell as before. A new **Buyback** tab holds the last 12 things you sold.
  - Armorers and weaponsmiths **repair** (Repair All).
  - Innkeepers and general goods sell food and drink by the town's level: new tiers at 15, 25, 35, 45 and 55, and draughts up to Major.
  - Armorers sell white armour for the town's bands: cloth, leather and mail at item levels 10 to 50, and plate at 42 and 50 (`items/vendor_goods.json`).
- **Durability:**
  - Armour and weapons wear down: a weapon when it lands blows, a random armour piece when you are hit, and every piece loses 10% on death.
  - Broken gear gives no stats.
  - Repair costs the vendor value times the share worn away.
  - The tooltip shows "Durability x / y", and the screen warns when gear is badly worn.
- **Inns:**
  - "Make this inn your home" binds your hearth. The Pilgrim's Token takes you there.
  - Towns are rest areas, as before.
- **Hawk masters (flight paths):**
  - Speaking to one learns that roost.
  - From any roost you can fly to every roost you know. The fare is (5 + 1.5 × level) copper per 1000 blocks.
  - The flight is a fixed route about 30 blocks above the ridgeline, at 32 blocks a second. You cannot steer it, and you take no harm on the way.
- **Trainers:**
  - Every ability above level 1, and every new rank (one every 6 levels), is bought from a trainer of your calling. The cost is 3 × (rank level)² copper.
  - Untrained abilities cannot be cast. They show as "Visit your trainer" in the spellbook.
  - Talent abilities need no trainer.
  - Characters made before trainers existed keep every rank they already had.
- **Bank:** 28 slots, open at any banker.
- **Mail:**
  - Mailboxes stand outside inns and at Pilgrim's Cross.
  - You can send one item and/or money with a subject and a message to any player who has played in this world. Postage is 5c.
  - The auction house also pays out and returns goods by mail.
- **Auction house:**
  - One house is shared by every auctioneer.
  - You list an item from your bags with a starting bid, an optional buyout and a duration of 12, 24 or 48 hours (real time).
  - The deposit is 15% of the vendor price per 12 hours. It is refunded when the item sells.
  - The house takes a 5% cut. Each bid must beat the last by 5%.
  - When you are outbid, your money comes back by mail. Unsold goods come back by mail.
  - Cancelling a lot that has bids costs 5% of the bid.

**Not from the classic game (simplified or added; say if any should change):**
- *Ammo.* There is no ammo slot or quiver: shots come from the best usable ammo in the bags, ammo stacks to 99 not 200, and thrown weapons are not used up.
- *Unique.* Classic "Unique" also stops you looting a second copy; here it only stops buying or wearing two.
- *Travelling traders.* The game keeps about 36 trader lots on the auction house (greens, blues and consumables at 3 to 8 times vendor price). It does this so the house is never empty in a small world.
- *Mail.* Letters arrive instantly and carry one item, not 12. They do not expire yet, although the window shows 30 days.
- *Flight.* You fly with no mount model, and the route is straight, not along set paths.
- *Hearth.* The hearth binds where you stand in the inn.
- *Town buildings.* These are real mapped buildings. The rooms are fitted out at the stand floor only: no upstairs inn rooms yet.

## Town life and quest hubs (`npcs/<town>.json`, `quests/<town>.json`)

Towns are being fleshed out one at a time as WoW-style quest hubs with Skyrim-style townsfolk. WoW gives the structure: a hub of givers, a zone storyline that ends at a named boss and a dungeon, side chains, daily bounties and breadcrumbs on to the next hub. Skyrim gives the people: named residents with their own troubles who mention each other, a local feud where you pick a side, small favours, and a town watch who will tell you where things are.

- **Townsfolk** (`"role": "townsfolk"` with a `town` and `site`) stand out in the street with a bench, barrel, hay bale or woodpile beside them. **The watch** (`"role": "guard"`) stand by a lantern post and answer "Where is the bank?": their greeting is followed by every service in the town, who keeps it, and how many paces in which direction (`QuestService.directions`). Both are placed when the town is fitted out, or added to a town that was fitted out already the next time a player walks into its square (`Towns.standAbout`).
- **Daily routines (`npc/Routine.java`, Skyrim's schedules):** townsfolk who give, take or feature in no quest and keep no shop follow the clock. Quest givers and service staff never move, so players always find them where they left them (WoW's rule).
  - Templates (an NPC's `"routine"`): **worker** (square 6:00, at work 8:00, inn 18:00, home 21:00), **elder** (at their spot 8:00, square 11:00, inn 17:00, home 20:00), **child** (roam the square 7:00, home for dinner 12:00, roam 13:00, home 19:00), **idler** (home 2:00, square 10:00, inn 14:00), **watch_day** (patrol 6:00 to 18:00), **watch_night** (patrol 18:00 to 6:00). The watch default to watch_day. A routine can also be a list of `{"from": hour, "do": work|wander|roam|patrol|home, "place": post|square|inn}`.
  - At home time they walk to their spot and go indoors: they vanish until their next step and can't be spoken to. They don't vanish with a player standing right beside them.
  - Talking to one stops them for 10 seconds. If nobody is within 48 blocks and they are more than 40 away from where they should be, they are already there when you arrive (Skyrim's off-screen movement).
  - `"lines": {"work", "wander", "roam", "inn", "patrol"}` give a different greeting for each part of the day.
  - Three Forks residents: Mattie Edmisten (washerwoman), Lem Hodges (the smith's striker), Zeb Isaacs (whittler; his grandson Ned walks the night watch), Dorcas Shull (goose girl, Granny Liddy's great-granddaughter), Tobe Ward (layabout, mostly at the inn) and Sukey Greene (chandler, the constable's wife). Watchman Silas Hodges walks the day watch and Ned Isaacs the night watch.
  - *Not yet:* they don't sleep in beds, sit or open doors; "indoors" is a vanish at their spot. The inn visit paths toward the innkeeper and stops at the door if it can't get in.
- **Three Forks** (levels 2 to 12, all factions; done):
  - People: Reeve Hiram Councill, Constable Jonas Greene, Tilda Hardin (carter's widow), Ezra Coffey (miller), Asa Moretz (drover), Granny Liddy Shull (herb woman), Parson Eli Critcher, Pip Hartley (errand boy), Wash Hicks (fiddler), and watchmen Silas Hodges and Ned Isaacs. Surnames are old Watauga families.
  - Zone story, "the Tory seal": Tilda's son vanishes on the Wilkes road → footpads on the road (and their stolen parcels) → a letter with a crowned-oak Tory seal → clear the abandoned Triplett homestead and kill Cap'n Jory Riddle → escort Caleb Hardin out → find the mouth of Howard's Hole, where someone is digging (lead-in to the level 14 to 18 dungeon). Breadcrumb on to Eastwatch.
  - The feud, Coffey against Moretz (after Whiterun's Battle-Born and Gray-Mane): carry Ezra's complaint to Asa, then take one side. Asa's side (hog ear-marks, a real Appalachian practice) opens a breadcrumb to Free Fork. Ezra's side (catch the toll-dodging drover's bill) gives Aquillar reputation. The sides exclude each other and the reeve judges both.
  - Favours: Pip's dog Biscuit treed by Ol' Ornery the hog; Granny Liddy's spider silk; Parson Critcher's burying ground, where the dead rise and face the Knob (a defend); Wash Hicks's stolen fiddle.
  - Dailies from the constable's bounty list: wolves on the commons, road thieves.
  - Places were checked on the terrain (`./gradlew runFloraPreview -Pprobe="name@x,z;..."` prints elevation, slope, creeks, buildings and community, and the flattest dry open spot within 120 blocks).
- **Not done yet:** every other town. Hostile-faction players can't hand in at Eastwatch (Aquillar) or Free Fork (Ashen), so those breadcrumbs only work for friendly factions.

## Plants and animals (`world/Flora.java`, `world/CorinthioWorld.java#community`, `Fauna.java`)

The woods follow the natural communities of the North Carolina High Country as Schafale and Weakley classify them
(*Classification of the Natural Communities of North Carolina, Third Approximation*, NC Natural Heritage Program,
1990), with the NC Wildlife Resources Commission spruce-fir account for the high peaks. Each spot is read like a
botanist would read it: elevation (north slopes count about 90 m higher, being cooler), steepness, which way it faces,
whether it lies in a hollow or on a ridge (ground 50 blocks around vs. here), and whether a creek or lake is near.

| Community | Where | Canopy | Under it |
|---|---|---|---|
| Fraser fir | above ~1760 m | Fraser fir, red spruce, mountain ash | ferns and wood sorrel over moss |
| Red spruce-Fraser fir | above ~1620 m, north slopes lower | red spruce, yellow birch, fire cherry | ferns, moss, Catawba rhododendron, hobblebush |
| Northern hardwood | 1250-1620 m, north slopes and coves | beech, yellow birch, yellow buckeye, sugar maple | lush herbs: wood asters, trilliums, spring beauty |
| Beech gap | high south-facing gaps | stunted beech | sedge lawns |
| Boulderfield | steep cold north coves | yellow birch | mossy boulders |
| High elevation red oak | 1250-1620 m, south slopes and ridges | red oak, American chestnut | flame azalea, laurel, blueberry |
| Montane oak | mid slopes below 1250 m | white oak, chestnut, hickory | huckleberry, hay-scented fern |
| Chestnut oak | dry ridges below 1250 m | chestnut oak, chestnut | mountain laurel thickets |
| Pine-oak heath | sharp dry south ridges below 1100 m | pitch and Table Mountain pine | dense laurel |
| Rich cove | sheltered coves | tulip poplar, basswood, buckeye, sugar maple | the richest wildflowers in the mountains |
| Acidic cove | steep narrow coves and stream sides | hemlock, tulip poplar, black birch | rosebay rhododendron hells |
| Hemlock | low north slopes | eastern hemlock, white pine | rhododendron |
| Montane alluvial | flat creek and river bottoms | sycamore, hemlock, river birch | tag alder, golden ragwort |
| Heath and grassy balds, rocky summits | exposed high peaks and ridges | none or stunted spruce | Catawba rhododendron; oat grass and bluets; bare rock |
| Southern Appalachian bog | flat wet valley floors | scattered red maple, white pine | sphagnum, cinnamon fern, pitcher plant, open pools |

Corinthio is set before the chestnut blight and the woolly adelgids, so American chestnut (a giant with a 2x2 trunk)
shares every oak forest, and the hemlocks and firs are whole. Vanilla blocks stand in for native plants: azure bluet
for bluets, pink petals for spring beauty, lily of the valley for the native mountain lily of the valley, poppy for bee
balm and fire pink, oxeye daisy for the wood asters, dandelion for golden ragwort, azalea leaves for rosebay
rhododendron and laurel, flowering azalea leaves for Catawba rhododendron. No Japanese cherry blossom.

Animals (biome spawns plus `Fauna.java`): brown cottontails, red foxes, brook trout (salmon) in the creeks, bats,
frogs, flocks of Carolina parakeets (green parrots) in the low valleys, and free-range hogs and cattle, which settlers
grazed on open range in the woods and balds. Wolves wear gray (timber wolf) or rust (red wolf) coats. Chickens, sheep
and loose livestock no longer spawn in the deep woods. Elk, deer, black bear, cougar, wild turkey, ruffed grouse,
beaver and passenger pigeon were all here in the period (elk gone from NC by about 1800, cougar and wolves by about
1900) but have no vanilla model; they need their own entities.

Check a change offline with `gradlew runFloraPreview`: it renders `build/flora-preview/communities.png` and a side view
of real generated chunks for each community.

## Professions, riding and the wild (`prof/`, `rpg/Wilds.java`)

**Professions** (window: K or the pick on the menu bar):
- Gathering: Mining, Herbalism and Skinning. Crafting: Blacksmithing, Leatherworking, Tailoring and Alchemy. Secondary: Cooking and First Aid.
- You may know two primary professions. Secondary ones are free to add. "Abandon" in the window unlearns one, with its skill and recipes.
- Skill runs 1 to 300 in four ranks bought from profession trainers:
  - Apprentice: cap 75, level 5, 10c
  - Journeyman: cap 150, level 10, 5s
  - Expert: cap 225, level 20, 25s
  - Artisan: cap 300, level 35, 1g
  - Each rank needs your skill within 25 of the last cap.
- Every recipe and node has four thresholds: orange, yellow, green and grey. Orange always gives a point. After that the chance is (grey − skill) / (grey − yellow). Grey gives nothing.
- Trainers stand at Pilgrim's Cross and in all five capitals. They sell the starting tools (Mining Pick, Skinning Knife, Blacksmith's Hammer) and every recipe.
- **Nodes (classic-MMO spawning):**
  - Each 40-block cell may hold one fixed spawn point (about one in three), chosen once for the world and kept. Ore points sit on the steepest natural ground of the cell (hillsides and cliff feet) and favour summits and slopes. Herb points sit on flat grass.
  - Each 320-block area keeps about two in five of its ore points, and two in five of its herb points, filled at a time.
  - Each node that is used up empties its slot for 2½ to 7½ minutes. Then a new node appears at a random empty point in the same area, often not the one just mined.
  - A vein takes one to three strikes before it is used up (a rich vein three to five). Every strike gives ore, a skill-up chance, often grit, and now and then a gem: Creek Agate, Smoky Quartz, Cowee Ruby, Hiddenite or Star Sapphire.
  - A node's tier follows the zone's level, a quarter of the time one tier lower.
  - Rare veins can take a point in place of the usual ore: Silver (skill 75, tin and iron country), Gold (155, iron and cold-iron country) and Rich Star-Iron (255). Silver and gold smelt into bars.
  - Herbs are pooled the same way, with one pick per herb.
  - Anyone can see and take a node. Only players with the matching profession see it sparkle.
- **Skinning:** a slain beast leaves a carcass for a minute. Skill needed: 1 (level ≤ 10), (level − 10) × 10 (≤ 20), level × 5 above.
- **Crafting stations:**
  - Smelting needs a furnace.
  - Smithing needs an anvil and a hammer.
  - Cooking needs a fire, a smoker or a furnace.
  - Gathering and crafting are short casts that moving interrupts.
- **Products:**
  - Bars, sharpening stones and armor kits.
  - Green and blue gear for each tier.
  - Healing tonics and mana cordials.
  - Elixirs that last an hour.
  - Cooked food that leaves you Well Fed (stamina or spirit for 15 minutes).
  - Bandages: an 8-second heal that taking damage interrupts, then 60 seconds of Recently Bandaged.
- Wild kills also drop trade goods: meat from beasts, and cloth from people and the dead.

**Riding:**
- Apprentice Riding (level 40, 2g) allows 60% mounts. Journeyman Riding (level 60, 20g) allows 100% mounts. Both are taught by riding trainers.
- Horse traders sell the mounts:
  - At Pilgrim's Cross: chestnut, gray and mule mounts at 8g, and two swift mounts at 60g.
  - Each faction's stablemaster also sells two mounts of that faction's own, only to those pledged to it.
- Using the reins summons the mount after a 3-second cast. You must be out of combat and outdoors.
- Casting, gathering, crafting, taking a flight or getting off sends the mount away.

**The wild:**
- Creatures live in fixed camps and come back 5 minutes after they die (15 for a rare).
- The land is cut into 56-block cells. About three in five hold a camp, on natural ground.
- Each camp's family is drawn by terrain and zone level:
  - valley: wolves, hogs, spiders, bandits
  - slopes: bears, cultists, the restless dead
  - summit: frost dead, wind haints, behemoths
  - water: river haints, oozes, bog revenants
  - ruins and outlaw camps: weighted to people and the dead
- Low wolves and bears are neutral until struck. Everything else attacks within 12 + (its level − yours) blocks, between 4 and 24.
- A creature pulled 45 blocks from its camp gives up, heals and walks home.
- 3% of camps are led by a named rare, who drops an extra green or blue.
- There are no camps in towns or within 150 blocks of Pilgrim's Cross.
- Random night monsters are switched off in the High Country biomes.

**Not from the classic game (say if any should change):**
- *Kits and stones.* Sharpening stones and armor kits are 30-minute stat buffs, not weapon or armor enchants.
- *Missing professions.* There is no enchanting, engineering, jewelcrafting or fishing.
- *Camps.* Camps are placed by rule over the whole map, not hand-placed. Mobs out of everyone's reach (140 blocks) are cleared.
- *Mounts.* A mount is a real saddled horse, mule, camel or bone-horse ridden with the movement keys. It cannot be hurt.
- *Faction mounts.* These need a pledge, not exalted reputation.
- *Skinning leather.* The leather tier follows the beast's level, with no separate hide drops.
- *Finding nodes.* There is no Find Minerals or Find Herbs tracking on a minimap; nodes sparkle within 48 blocks instead.
- *Silver, gold and gems.* They have no recipes yet besides smelting; for now they are trade goods to sell.

## Groups (`rpg/Party.java`, `client/PartyHud.java`)

- **Forming:** `/invite <player>` sends a clickable invite and a pop-up (Accept or Decline, 60 seconds). Up to five players. The leader can turn the party into a **raid group** of up to 40 with `/party raid`; members fill subgroups of five in join order, `/ra <message>` speaks to the raid, and the frames become a compact grid of subgroups (four across). `/party` lists the group. `/party leave`, `/party kick <name>` and `/party promote <name>` do what they say; the leader passes on when the leader leaves, and a group of one disbands.
- **Talking:** `/p <message>` speaks to the group. `/roll [max]` rolls 1 to 100 (or to max) for all nearby to see.
- **Frames:** each other member has a frame under your own: name, level, health, mana or rage, and greyed out when dead, offline or far away. Click a frame to target that member.
- **Tagging:** the first player to hurt a creature claims it for their group. Others can still fight it but get nothing; its name shows grey and "Tapped" on the target frame. The claim lapses if the creature resets.
- **XP:** every member alive within 100 blocks shares a kill. Base XP is reckoned for the highest-level member, then multiplied by a group bonus (×1.166 for three, ×1.3 for four, ×1.4 for five; none in a raid group) and split in proportion to each member's level. Rested XP applies to each member separately.
- **Quests:** kills count for every member of the killer's group within 100 blocks.
- **Coin** is split evenly among members in range.
- **Loot rules** (leader: `/party loot ffa|rr|group`, `/party threshold uncommon|rare|epic`):
  - Free for All: the killer gets everything.
  - Round Robin: items go to members in turn.
  - Group Loot (the default): round robin below the threshold. At or above it (uncommon by default), every member in range gets a roll window for a minute: Need, Greed or Pass. Need beats Greed; ties go to the higher 1–100 roll; if all pass the killer keeps it. Gathering drops from kills follow the same rules.

**Not from the classic game:** there is no Master Looter or Need-before-Greed; invites are by command, not by clicking a player; groups end when the server stops; quest kills still count in a raid group.

## Dungeons and raids (`rpg/Instances.java`, `rpg/InstanceBuild.java`, `rpg/Encounters.java`, `corinthio/instances/*.json`)

Every dungeon and raid is an **instance**: a private copy built in its own dimension (`saintsandsins:instances`, a dark void), one copy per group, or per player when solo. Each has a stone archway in the world at its map marker; walk through it to go in, and walk back out through the archway behind where you start to leave. Dying inside sends you back to the archway.

| Instance | Where (x, z) | Size | Levels | Bosses |
|---|---|---|---|---|
| Howard's Hole | 6150, −5650 | 5 | 14–18 | Quartermaster Ezra Pell, the Loom-Mother, Benjamin Howard's Shade, the Moon-eyed Watcher |
| The Flood Cellars | 1300, −950 | 5 | 22–26 | Foreman Ruel Shull, the Silt Mother, the Drowned Miller |
| Flat Top Cellars | 6028, 2996 | 5 | 30–34 | Kennelmaster Absalom, Mrs. Bellingham, Sir Francis Varney |
| The Dragaman's Hole | −12000, −2400 | 5 | 36–40 | Will and Tom (fought together), Cinderjaw, Old Fire Dragaman |
| Spearfinger's Ledge | 7197, −8322 | 5 | 42–45 | The Stone-coat, the Liver-Taker, Spearfinger |
| Greed's Vault | −5340, 2416 | 5 | 55–60 | The Tallyman, Mistress Usury, the Wager-Keeper, the Hoard-Warden |
| Uktena's Pool | −5200, −6800 | 10 raid | 50 | The Uktena |
| Silene's Lair | −4300, 7400 | 40 raid | 60 | Silene, Daughter of the Dragon |
| The Sevenfold Temple | −5760, 2400 | 40 raid | 60 | Sloth, Gluttony, Lust, Wrath, Envy, Greed, Pride |

**Lore.**
- *Silene's Lair.* St. George killed the dragon of Silene with Ascalon, but she had laid a clutch. Her daughter grew up in the dark under Grandfather and took her mother's name. She knows the Sons of St. George are looking for her. She takes to the air between 65% and 40% health and burns the floor from above while her whelps come in from the walls. When she lands, the floor erupts.
- *The Sevenfold Temple.* The seven devils the settlers named the ridge for keep their court under Pride's Throne, one hall per Sin:
  - Sloth: anyone who stands still too long falls asleep.
  - Gluttony: calls a banquet and grows with every morsel that reaches him.
  - Lust: slows, fevers and charms the raid, and her admirers keep coming.
  - Wrath: blind. He marks people for obliteration, and the marked must get at least 20 blocks away.
  - Envy: puts on the faces of raid members.
  - Greed: unseen, though she glows. She steals buffs and leaves loaded bets on people.
  - Pride: punishes anyone who turns their back on him, and preaches a Sermon that has to be survived.

**How they work (classic-MMO rules):**
- **Lockouts.** Dungeons reset 30 minutes after the last player leaves. Raid kills save you to that raid until the weekly reset (Tuesday 15:00 UTC); `/raidinfo` lists your saves. You can enter at most 5 new instances an hour.
- **Groups.** Dungeons take a party (up to five) and refuse raid groups. Raids take a raid group (`/party raid`).
- **Threat.** Creatures attack whoever has the most threat. Damage gives 1 threat a point and healing gives half a point, split among everything in the fight. A new target must beat the current one by 10% in melee or 30% at range.
- **Packs and resets.** A pack fights together. Everything evades (heals and walks home) if the group wipes or a creature is dragged more than 90 blocks.
- **Elites and bosses.** Elites (gold frame) give double XP. Bosses show a ?? level, a boss bar, yells and emotes, timed abilities, cast bars ("begins to cast") and a berserk timer.
- **Loot.** Bosses drop bind-on-pickup blues (dungeons) and epics (raids, two per five players) through the group's loot rules. The level-60 calling sets now drop only in Greed's Vault.
- **Flexible raids.** Raid bosses' health scales with the number of players inside.
- **Testing commands.** `/corinthio instance <id>` goes straight in; `/corinthio entrance <id>` goes to the archway. `/resetinstances` resets your dungeons.

**Not from the classic game:**
- Templar threat is ×1.5 (WoW used Defensive Stance).
- Raid health has a floor of one player, so a lone player can solo a raid at 1/40 health. A raid can also be entered solo.
- The weekly reset runs on real time.
- Trash in a saved raid comes back after a server restart.
- The dragons are ravagers standing in for dragon models.
- Quest kills still count in a raid group.
- There is no Master Looter.

## Making a character and the openings (`Creation.java`, `client/CreationScreen.java`, `Prologue.java`, `Scripts.java`, `client/Cine.java`, `client/Skins.java`, `rpg/Race.java`)

A new character goes through five pages, in this order:
1. **A ten-question quiz.** Each answer gives 3 points to one calling and 1 to each of two related callings.
2. **Calling.** The quiz suggestion is marked with *. Click any of the 15 callings to read its page (role, story, resource, armour, weapons, the races that favour it, first abilities), then **Confirm** it. Or retake the quiz.
3. **Faction.**
4. **Race.** Click any of the 15 peoples to read its page, then **Confirm** it. Races that favour your calling are marked with *.
5. **Looks:** skin, face, eyes, hair, hair colour, beard, shirt, trousers, outfit and build, with a Randomise button. The skin is painted in game. Other players see it.

Characters that existed before this change are asked only for race and looks. They do not get an opening.

The opening starts only after Begin on the looks page. Until then the body standing in the world takes no damage and cannot drown, burn or starve. The looks preview always draws the body standing. On arrival after an opening you are lifted out of any water and turned to face open ground.

### The fifteen peoples

Each people favours two callings, and every calling is favoured by exactly two peoples. A favoured pairing adds +3 to the calling's main stat (`Race.FAVOURED_BONUS`). Not a WoW mechanic (WoW used race/class restrictions instead); nothing is locked.

| People | Str/Agi/Sta/Int/Spi | Resists | Racial power | Favoured callings |
|---|---|---|---|---|
| Jewish | 0/0/+1/+1/+2 | shadow | Blessing of Abraham (heal over time) | Herald, Hospitaller |
| Hellenes (Greek) | −1/0/−1/+3/+1 | arcane | Breath of the Muse (mana) | Herald, Anchorite |
| Romans | +2/−1/+2/−1/0 | frost | Testudo (stamina and armour) | Templar, Collier |
| Nephilim (12% taller) | +3/−1/+2/−2/−1 | frost | Men of Renown (area knockback) | Templar, Huscarl |
| Half-Squatch (Appalachian mountain folk, 10% taller) | +2/−1/+3/−2/−1 | nature | Hard Raising (absorb shield) | Moonshiner, Longhunter |
| Anglo-Saxons | +1/0/+1/−1/+1 | fire | Fyrd's Fury (strength and haste) | Huscarl, Wyrd-Reader |
| Britons | −1/0/0/+2/+1 | 4 to every school | Grail Light (cleanse and heal) | Hedge-Witch, Fiddler |
| Edenites (8% shorter) | −1/+3/−1/0/+1 | nature | Peace of the Garden (root) | Wheelwright, Fiddler |
| Leonine (St. Jerome's lion) | +1/+3/0/−2/−1 | shadow | Lion's Spring (sprint) | Missionary, Reiver |
| Nehushtani (the brazen serpent) | 0/0/+2/−1/+2 | nature | Brazen Serpent (cleanse and heal) | Wheelwright, Hedge-Witch |
| Philistines (Sea Peoples of Gath, 6% taller) | +2/−1/+2/0/0 | fire | Champion of Gath (armour and strength) | Collier, Footpad |
| Ethiopians (Aksum) | 0/+2/+1/0/+1 | frost | Highland Runner (break roots, sprint) | Missionary, Anchorite |
| Moors (al-Andalus) | 0/+1/0/+2/0 | fire | Astrolabe (hit and crit) | Hospitaller, Reiver |
| Lumbee (Lumber River) | 0/+2/+1/0/0 | nature | Hold the Ground (area fear) | Moonshiner, Footpad |
| Chinese (Song) | 0/+1/0/+1/+1 | arcane | Fire Lance (area fire) | Longhunter, Wyrd-Reader |

The new real-world peoples have no negative Intellect or Spirit, so no living people reads as "dim".

Half-Squatch are the stereotypical Appalachian mountain folk. Valley towns treat them with a quiet, polite prejudice: in Three Forks, Banner Elk and Valle Crucis, a shopkeeper or trainer greets a Half-Squatch with a slightly cool line one time in three ("Mind the rug", "I'll need the coin before I wrap anything"; `QuestService.valleyManners`). Nothing else changes: prices and services are the same. Their internal id stays `cain` (and Jewish stays `abraham`) so existing characters and scripts still load.

All racial powers are learned at level 1 and have a 2-minute cooldown.

### The openings

Each opening plays in the `saintsandsins:opening` dimension. Its land is rolling meadow hills with trees and flowers (generator `opening_hills`, biome `opening_meadow`), and each set is levelled only as far as it needs and blended back into the hills. Every player gets their own set, and each stage keeps its chunks loaded while it plays. Backspace skips. Characters walk over the ground step by step and never pass through blocks.

The camera ignores walls. Blocks between it and what it looks at, or right around it, are drawn faint and see-through, and a body the camera is inside is not drawn.

New blocks for the sets: onion-dome blocks (gold, green, blue, red, azure), white, ochre and rose plaster, carved trim, and fieldstone bricks (plain and mossy) for the walls of Banner Elk. New props: a real spear, a headsman's axe, a thin white cane, a tower shield (plain, hot and white-hot), a siege bomb, a wyrm claw, a grave cross and a brass horn. The Mishi opening skips only as far as the doors, because the door you choose is your patron.

- **Aquillar.** A Wheel siege at Eastwatch. A townswoman points out the engine on the ridge. Its arm swings, the bomb flies, the wall bursts, the guards are thrown off it and the stones come down across your legs. You wake in the barracks with Sister Maud and cannot remember who you were. That starts the "Who was I?" chain: Warden Osric, then Simon Hern.
- **Ashen.** The same siege, but you stay awake under the rubble. A knight of Eastwatch walks past your plea. Old Mag pulls you out ("Go on. The knights won't miss you.") and sends you to Free Fork, where Tam Ashby and Nell Grey are.
- **Mishi.** Visions, then seven doors, one per god. The doors stand in a ring, each in its sin's colour, and the one you pick swings open. Hooded figures stand round you in a ritual circle and throw powder on a brazier, and your god's face rises from it. Greed shows nothing. Wrath wears black glasses and carries a thin white cane; he does not speak of his blindness. You go to your god's shrine, where its priests give you the "Due of …" quests.
- **Sons of St. George.** A Wheel execution at Thornwatch is stopped by a dragon. Horns sound and the Sons ride in, led by Lord Marshal Wystan with a raised spear. The two lines meet in a real battle: men fall on both sides, the Marshal cuts down the headsman and the magistrate dies fleeing. Archers in five rings loose a chain net that spreads over the dragon and drags it down; its tethers are staked. The Marshal prays behind his tower shield while the fire turns it white-hot, then leaps and drives the spear into its head. He cuts off the head and a claw. Three crosses are raised, he gives thanks, and he apologises to you. General Aelfred then sends you to Corporal Allen for basic training.
- **The Wheel.** A life in short scenes:
  - as a baby while your parents pray to the Elders;
  - at six during a bombardment, sung to sleep in the cellar;
  - in the ruins the next morning;
  - years later on a refugee road to Banner Elk.

  Banner Elk has thick fieldstone walls, domed towers and plaster houses with onion domes. A hooded man with a faint shimmer, whom nobody else sees, walks slowly through the market; you follow him through the stalls and down an alley. He draws you to the High Draconic Temple, where Magister Corvane and Acolyte Hesper are.

### The sky and the light (`client/Sky.java`)

Everywhere with a normal sky, the block clouds are replaced by two drifting sheets of soft cumulus, with sunlit tops and grey-blue bellies, that sink into the haze toward the horizon. Rain thickens them. A warm glow surrounds the sun. Four layers of rounded ridges run round the horizon, each farther one paler and bluer, with valley mist below them, like the Blue Ridge seen from a high place. The Corinthio biomes use a soft blue sky and a blue-grey haze for fog.

Each scene of an opening sets a mood: the hour of the day (on screen only, the server is not touched), how heavy the cloud is, a faint colour wash and a dark edge round the picture. For example:
- the siege is a smoky late afternoon; the barracks are at dusk;
- the Sons battle is under heavy grey cloud, and the low sun breaks through when the dragon falls;
- the Wheel nursery is lamplit evening, the bombardment is night, the ruins are a grey dawn, and the light goes as you follow the hooded man;
- the Mishi visions and doors are in the dark of night with a purple or red cast.

**Close to other games (shape only, no names or lines are taken):**
- The Sons opening follows the shape of a well-known open-world RPG opening: an execution stopped by a dragon.
- The Wheel opening follows a well-known "born, grow up, leave home" opening.
- Both share the execution-scaffold shape with that open-world RPG; nothing else of it is used.

**Not classic-MMO mechanics:**
- the personality quiz;
- cutscenes;
- races that change body size;
- looks you can change later with `/corinthio looks`;
- the see-through camera and the display-entity props (net, spear, shield, rubble);
- the painted sky and the per-scene moods.

**Test commands (op only):**
- `/corinthio prologue [faction]` replays an opening.
- `/corinthio looks` reopens the race and looks pages.

## Roadmap (next phases)

0. Corinthio terrain: done for the High Country (see above). Still to do: landmarks (the Mile High Swinging Bridge, the Blowing Rock itself, Sugar's ski slopes) and faction holdings placed in real towns.
1. Done in this build: callings, abilities, action bar, stats, levels 1–60, gear and loot. Done: item sets, weapon skills, secondary stats, item budget, gear to level 60. Still to do: abilities past level 14, a minimap, the party and raid frames, and more gear above item level 15.
3. Zones: faction capitals (St. George's Abbey, the Ash Fields, the Sevenfold Temple, Aquillar's Hern Keep, the Wheel's Stone Ring) as world-gen structures. Mob camps are done (see above); hand-named camp bosses and set pieces are still to do.
4. Done: dungeons and raids, the Seven as raid bosses, and the Dragon of Silene (see above). Still to do: heroic modes, the Tanawha and Grandfather world bosses, and attunement quests.
5. Faction PvP flags. Done: the group/party UI and loot rolls.
7. Economy, phase 2:
   - town guards who answer "Where is the bank?"
   - repair costs that scale with reputation discounts
   - upstairs inn rooms
6. Done: the Sword in the Stone chains, one per faction. Still to do: more quests between levels 30 and 60, world-placed faction NPCs in the real towns, and what happens to the realm after each ending.

## Adding content

- NPCs: `src/main/resources/data/saintsandsins/corinthio/npcs/*.json`. Give one a `"hub": [dx, dz]` and it stands at Pilgrim's Cross.
- NPCs can also stand out in the wilds: `"at": "lat,lon"` instead of `"hub"`.
- Quests: `src/main/resources/data/saintsandsins/corinthio/quests/*.json` (objectives, rewards, who gives them; `requires`, `excludes`, `faction`, `min_level`, `turn_in`). Objective types:
  - `kill` (target = entity ids joined by `|`),
  - `collect` (target = an item id or `corinthio:<item>`; add `"from": "<entity ids>", "chance": 0.3` to have it drop from those mobs while the quest needs it),
  - `talk` (target = an npc id),
  - `explore` (target = `"lat,lon"`, plus `radius` in blocks).
  - A `kill` objective with `"spawn": {"entity", "name", "at": "lat,lon", "level", "health", "scale", "head", "nbt"}` brings named mobs into the world when a player who needs them comes within 64 blocks; only those count. `head` puts an item on their head (and keeps undead from burning by day); `nbt` adds entity data such as `{variant:\"minecraft:black\"}`.
  - `use` (WoW's "use the item on..."): `"item": "<corinthio item>"` is handed over on accept and taken back on hand-in or abandon. The target is a place (`"xz:x,z"` or `"lat,lon"`, within `radius`) or mobs (entity ids joined by `|`, within `radius`, default 6). Used on a mob, the item takes it: your target if it fits, else the nearest. The item needs `"use": {"type": "quest"}` and is used from the bags.
  - `escort`: `"spawn"` is the one escorted (`"entity": "corinthio:npc"` with a `"skin"` for a person, `health` default 60). They appear when a player on the quest comes within 24 blocks of `spawn.at`, then walk to `target` and wait whenever nobody on the quest is within 24 blocks. `"waves"` (spawns with a `count`) ambush them, spread evenly along the road. Everyone on the quest nearby gets credit on arrival. If they die, the players are told, and a new one appears at the start 15 seconds later.
  - `defend`: stand within `radius` of `target` for `count` seconds. `"waves"` attack every `every` seconds (default 20), taking turns. Leaving the circle or dying starts it over. The tracker shows "0:45 / 1:30".
  - `progress` (WoW's progress bar): `count` is 100 and `"parts": [{"target": "<entity ids>", "value": 5}]` say how much each kill adds. With a `target` place, only kills within `radius` count. The tracker shows a percentage.
  - Quest-only items: `"quest": true` in the item JSON shows "Quest Item" on the tooltip.
- Quest options:
  - `"repeat": "daily"` or `"weekly"`: it can be taken again after the reset (daily at 10:00 UTC, weekly on Tuesday at the same hour). Shown with a blue `!` and "(Daily)" or "(Weekly)" after the title. When each was last done is saved per player.
  - `"breadcrumb": true`: a quest that only sends you on to its `turn_in` NPC, usually with no objectives, so it is ready to hand in as soon as it is taken. It disappears once you have taken or finished any quest that NPC gives.
  - `"starter": "<corinthio item>"`, `"starter_from": "<entity ids>"`, `"starter_chance": 0.05`: the item drops from those mobs for anyone who could take the quest and isn't carrying one. Using it from the bags opens the quest. Leave `giver` empty.
- **Quest sharing**: the quest log's Share Quest button offers the quest to party members in range. Each one is told if a member is already on it, has done it, or can't take it.
- Examples of each are in `quests/field_work.json`: *Fire on Rich Mountain* (use at a place), *Hush the Haints* (use on mobs), *The Pot Must Boil* (defend), *The Pilgrim Road* (escort), *Shadow over Linn Cove* (progress bar), *The Courier's Letter* (item-started), Old Nan's daily and weekly contracts, and a "Nan Coggins Pays in Silver" breadcrumb from each faction's starting area.
- **Dialogue** is separate, in plain text files: `quests/<quest id>.txt` (`[offer]`, `[progress]`, `[complete]`) and `npcs/<npc id>.txt` (`[greeting]`). The built-in text is in `src/main/resources/data/saintsandsins/corinthio/dialogue/`; each game copies it to `<game folder>/corinthio/dialogue/` (the dev client's is `run/corinthio/dialogue/`), where edits win and apply on `/reload`. `#` lines are notes, `$N` is the player's name, a blank line starts a paragraph. Delete a file to get the original back.
- Items: `items/*.json` (keys: id, name, base, quality, ilvl, req, slot, weapon, armor_type, armor, dmg, speed, stats, bonus, bind, unique, flavor, use, use_text, sell, buy, stack, drop, loot). Abilities: `abilities/*.json` (id, name, calling, level, icon, cost, cooldown, cast, range, target, gcd, school, requires, desc, effects). Quests may reward `corinthio:<item id>` or `corinthio:coin`.
- Both can be overridden by a datapack and reloaded with `/reload`. Run `/Corinthio rebuildhub` to respawn the hub NPCs.

### Sons of St. George opening (revised)

You are marched up the scaffold at Thornwatch with one other condemned man. The magistrate charges you with sedition and invasion. The hangman drops the other man through the trap while you watch, and after a moment of silence he comes to you with the second rope. Before the noose is tied a reddish-tan wyrm (all ender dragons are recoloured and drawn 1.5 times as thick) burns the square. You crawl into the one-block gap under the boards. The Sons ride over the north crest in full crusader kit: mail from coif to toe, a white surcoat with the red cross, a great helm. Most ride iron-barded horses; five battle leaders ride diamond barding; Lord Marshal Wystan rides a gold-barded grey at the head of the charge. Forty-five Wheel soldiers hold the square against twenty-two mounted Sons. When the Wheel breaks, its serjeant shouts "RETREAT!" and the survivors run for the woods east and west. Only then do the Sons get down; grooms lead every horse, the Marshal's too, to stand by the Wheel's watchtower. Nobody walks through the scaffold or the tower. The camera follows the Marshal from close in and pulls wide as the battle opens, keeping one side and turning slowly. Once the wyrm is in the net the men keep ten blocks back from its edge. The Marshal plants his tower shield about five blocks out from the net in front of the head and crouches behind it through the fire, then vaults the shield, runs in and climbs onto the head. He spears the wyrm through the neck and takes its head, and only then finds you under the scaffold. He sends you back to camp with Sir Osric, and the game opens at Holy Cross camp: a palisaded field camp the Sons keep for the Aquillar crown on crown land in Valle Crucis, with corner platforms, rows of tents, a drill yard with straw men and horse lines. The crown's flag (blue with a gold mark) flies over the gate beside the Order's red cross on white. The camp is built once per world at the Sons' start point. Wystan plays no part in the tutorial quests; you meet him again only after rising through the Order's ranks.

### Faction start camps

Each faction's new characters arrive at a camp built once per world at the start point. The yard is levelled at the median ground height, with a bank sloping away from it; wet or steep ground is logged. The arrival spot and the two greeters' spots stay clear.

- **Holy Cross camp** (Sons, −1900, −4306): a palisade with a south gate, corner platforms, rows of tents, a drill yard and horse lines.
- **Eastwatch** (Aquillar, 12151, −5101): the crown's toll fort astride the Wilkes road. A stone curtain wall with buttresses and a parapet, gatehouses east and west with toll bars, a keep with chamfered corners, string courses and corbelled battlements in the north-west corner, round towers with slate cones on the other three corners, barracks along the north wall, a toll booth, a well, a stable and a smithy corner.
- **Free Fork** (Ashen, 11877, −6905): an open market with no wall. Shacks patched from four kinds of board under lean-to roofs, stovepipes, stalls under rust-and-black awnings, a forge with a brick chimney, a powder store behind a mud-brick wall, and a scrap heap.
- **The Wheel's waystation** (Banner Elk, −10031, 1303): twelve standing stones laid out as a wheel with gravel spokes, a fieldstone herb-house under slate, a brewing yard and beds of the Elders' herbs.
- **The Seven Devils gate** (Mishi, −5500, 2994): a blackstone court with seven pillars, one capped in each Sin's colour, and an arch over the road into the temple town.
- **The seven shrines** (one per Sin's knob): a blackstone dais under four pillars and a lintel, an altar in the Sin's colour with a soul fire and candles, and the Sin's flag.

Flag colours: the crown blue with gold, the Sons white with a red cross, the Ashen rust with black, the Wheel green and purple, the Mishi black with the Sin's colour.

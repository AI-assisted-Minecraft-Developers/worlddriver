# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## 2026-12-03

- **A walk no longer drowns while it waits for a route.** With no route to follow, the walk let go of every key and
  skipped `navigatorDrowningEscape`, so a body in water sank until it died. The escape now runs on those ticks too.
- **A walk that left its route at the end plans again from where it is.** When a search from the route's end was
  refused because the body was elsewhere, the spent route was kept and the next search started from the same end, so
  every result was refused in turn.
- **A climb out of water no longer starts its foothold one cell short of the bank.** The takeover waited for the next
  route node to be beside the bot, but that node could still be open water: the bot then locked onto a column with
  nothing to place against and hopped there for three seconds (`wd.clientOneHighBankPlaceOut`, ashore at tick 254
  against 150). It now waits, for a few seconds at most, until there is something beside or under the bot to place the
  foothold against, and does not start while the route still swims on along the bank.
- **The game also takes its token from `WORLDDRIVER_TOKEN`.** Only `-Dworlddriver.token` chose it, while the bundled
  clients already read the environment variable; a container, which is usually handed its secrets in the environment,
  had to turn the variable into a JVM argument. The property still wins when both are set.
- **Script round trips dial the address the servers listen on.** `Driver.system.rpcRoundtrip` and `mcpRoundtrip`
  always dialled `127.0.0.1`, so with `worlddriver.rpcHost` or `worlddriver.mcpHost` set to one interface's address
  they could not connect. They dial that address now, and loopback for a wildcard as before.
- **MCP `initialize` answers `2025-06-18` whatever version the client asks for.** A client asking for any other
  version got an "Unsupported protocol version" error, where the specification's negotiation has the server answer a
  version it speaks and the client decide; a client that asks for a newer version and can also speak this one, such as
  the Python SDK's, could not connect at all.
- **A walk to a goal it cannot reach gives up even when it keeps digging.** Every block broken or placed cleared the
  no-progress budget (`navigatorTotalTickBudget`, 60 seconds), and so did pillaring up and climbing out of water, so a
  walk that swam back and forth and dug now and then stayed busy for as long as it was left to. They now only pause the
  budget, and placing at one cell does so for up to a second.
- **`autoShield` no longer takes the weapon out of the hand in a fight.** With the shield on the hotbar it held it in
  the main hand, the fight took the sword back, and every change restarted the attack cooldown, so the bot neither
  blocked nor hit. The shield now goes to the offhand when that is empty; with something else there, the reflex stands
  aside during a fight and takes the main hand only outside one or on a retreat from it.
- **`mc.bot.equip` and `autoEquip` put a shield in an empty offhand.** They equipped armour and a weapon and left the
  shield in the bag; `armorOnly` still does. The reply's `loadout` names the `offHand`.
- **`player.death` also comes with `doImmediateRespawn` on.** It was read off the death screen, which that game rule
  skips, so the event never came and the bot went on after the respawn with what it was doing when it died. Both now
  follow the server's own notice of the death, which carries the message too.
- **A server bot teleported down during its own tick is not hurt.** A mod that did so from a player tick event had the
  whole drop counted as a fall, which killed the bot where a connected player would be unharmed.
- **A walk that ends beside a drop stops there.** The walk ended as soon as the feet were in the goal cell, in the air
  and at a sprint too, so a bot that jumped down onto the last cell of a platform ran on over its edge. A body that
  would come to rest where it falls more than three blocks is now braked before the walk ends; a via point is still run
  through.
- **`autoRetreat` no longer stops beside a mob that is still after an idle bot.** Three seconds without a hit ended the
  retreat of a bot with enough health, wherever the mob was, so a bot with nothing to do stood still until it was hit
  again. It now goes on until no hostile is near, or until ten seconds have passed since both the retreat began and
  the last hit, so a mob that cannot reach the bot does not keep it running; with a task or a fight waiting it goes
  back to that as before.
- **A fight can be kept near a place or an entity.** `mc.bot.combat` takes a `leash` with a route leash's anchor and a
  radius, and `autoFight` the settings `autoFightAnchor` and `autoFightRadius`. Mobs outside are left alone unless they
  are in reach, a chase that leads out is dropped, and the bot walks back to the anchor when the fight is over;
  `autoFight` does so only if the fight began inside and no task is waiting.

## 2026-12-02

- **A tick no bot turned the player leaves the body's yaw to the game.** The camera clamp at the end of every client
  tick set the body's yaw to the head's even when nothing had turned it, so a player who only installed the mod saw
  their body follow the view at once in third person instead of trailing it as in vanilla.
- **The reflexes that act unasked ship off.** `antiSuffocate`, `contactDamageEscape`, `lavaProximityEscape`,
  `autoFloatWhenDrowning`, `autoDrownEscape` and `allowWaterBucketFall` default to false. They run every client tick
  with no process running, so a player who only installed the mod was floated up for air, had their swim taken over,
  walked off cactus and lava, and had their falls caught with a water bucket. A bot meant to look after itself turns
  them on in one `mc.bot.setting` patch (`docs/guide/capabilities.md`). The scene baseline turns them on, as the
  scenes were written against them; course tests and `bench.py` bot runs turn them on, and human runs off.
- **Both transports ask for a token.** The game writes `worlddriver.token` beside its port files, before them,
  readable by its own user only and kept across launches; every `/mcp` request and the `/rpc` upgrade must carry
  `Authorization: Bearer <token>`, or get 401. The sockets bind loopback, but loopback is shared by every process
  on the machine, and a connected client can run any code the game can. `-Dworlddriver.token` chooses the token.
  `rpc.py`, `event_tail.py`, `agent_channel_bridge.py`, `bench.py` and the smoke scripts read the file, or
  `$WORLDDRIVER_TOKEN`; a hand-written client configuration needs the header added (`docs/guide/mcp-clients.md`).

## 2026-11-29

- **Minecraft 26.1.2.** The mod now runs on Minecraft 26.1.2 and Java 25, and no longer nests netty's WebSocket
  codec, which the game ships itself. Where 26.1 changed what the driver can see or do:
  - A client body crafts only in a single-player world: 26.1's client receives recipe displays, not recipes, so the
    body borrows the integrated server's recipes and, connected to a remote server, fails with "no recipe manager".
  - A key binding's category is reported by its translation key (`key.category.minecraft.movement`), not the old
    `key.categories.*` string.
  - An interaction result reports `consume` for a success that swings no hand and `pass` for one handed to the empty
    hand; `success_no_item_used` and `consume_partial` no longer occur.
  - A screenshot waits for the game's asynchronous read-back, up to five seconds, and its PNG is encoded by the JDK,
    so the bytes differ from the game's encoder's for the same pixels.
  - Flying mobs are the ghast and the phantom by name: 26.1 removed the class mods' flying mobs extended.
  - A sword is an item in the `minecraft:swords` tag, so a mod's sword counts only if its mod tags it.
  - Diagonal walking on a client body is about 1.0 of full speed instead of 0.98: 26.1's client scales a diagonal
    input out to the square's edge. A server body keeps 1.21.1's movement.
  - On Fabric, a bot joins a server with modded content again. Fabric API on 26.1 disconnects a client that cannot
    take its registry sync whenever a modded registry is synced, where on 1.21.1 it only skipped that client; a bot's
    registries are the server's own, so its configuration no longer asks. A refusal while a bot's configuration tasks
    are gathered now says so, instead of naming the first task to run afterwards.
  - A bot that joins again comes back from its save: where, in which dimension and facing which way it left, with
    what it carried, its ender pearls and its vehicle. 26.1 reads a joining player's save in a configuration task of
    its own rather than when the player is placed, and a bot skips vanilla's tasks, so the bot now reads its save as
    that task does; a new bot starts at the world's spawn rather than at 0, 0, 0.
  - A bot can be hurt and killed. 26.1 spares a player every damage but an ender pearl's until its client reports
    its world loaded, after joining and after each respawn, and a bot has no client to; the bot now reports it itself
    at both.
  - A server bot whose shield takes a melee hit whole stays put, as a connected player does. 26.1 pushes the blocker a
    second time as the attacker meets the shield, and that push was not undone with the first.
  - A server bot moved into mid-air stops counting as on the ground with its first move, so it cannot jump there. 26.1
    rereads a client's player's ground only from a move with a vertical part, since the client reports its own.
  - A driven squid or glow squid only swims again, so its routes stay under water. 26.1 moved both out from under
    `WaterAnimal`, and the bot took them for mobs that also walk and routed them over the water's surface.
  - The `cross-country` course test checks only that the bot finishes, no longer that it beats the human. Its world
    is generated from the seed, and 26.1 places the seed's trees, flowers and pale moss elsewhere than the 1.21.1
    world the human ran, differently again on each loader: on NeoForge a birch stand the plan went round on Fabric is
    missing, and the route it took instead is 18 blocks longer, a steady 1% over the human's time.
  - A client the bot drives keeps its frame rate. 26.1 drops a client that has had no keyboard or mouse input for a
    minute to 30 frames a second, and after ten minutes to 10, so a long drive slowed the client and its ticks; a tick
    the bot drives now counts as input.
- **A course test times its spans in ticks.** Two sample times subtracted in seconds can land a rounding error past
  the bound, so a 4-tick contact came to a hair over 0.2 s and was scored a bump where the rule makes it a graze; an
  8-tick climb could likewise miss the 0.4 s ladder bound, and a 10-tick slow spell the 0.5 s stall bound. Contacts,
  ladder climbs, stalls and the work window around a stall now compare ticks. `bench.py` gives every such comparison
  the same room, and rescoring every recorded run with it changes none of their counts.
- **A key or keybind click stays down until every end-of-tick listener has seen it.** The release ran inside the
  driver's own end-of-tick listener, which NeoForge calls at high priority, so a mod that polls a binding at the end of
  the tick at normal priority found it already up: SlashBlade's summon key, clicked through `mc.client.input.keybind`,
  never summoned a blade. The release now runs at the start of the following tick, before that tick reads any binding.
- **A click by a walker's ref waits for a frame that draws the screen, not for any frame.** Dynamic FPS draws an
  unfocused window once a second and lets the other frames return from the renderer having drawn nothing; the click
  took the first of those as the frame that put the cursor on the element, so LDLib2's ModularUI, which picks the
  hovered element only while it draws, sent the press to the element hovered before. A screen-route click on a server
  button answered `handled` and the server never heard of it. The wait now counts frames in which the open screen
  drew, and lasts up to 2.5 seconds instead of one.

## 2026-11-28

- **`mc.client.input.click` at coordinates lets a frame draw with the cursor there first.** A screen that finds its
  hovered element as it draws, as LDLib2's ModularUI does, took a click at a new point on the element under the
  cursor's previous place, so every other click on such a screen missed; a click by a walker's ref already waited.
- **`replaceText` on an element a mod's walker listed says why it is refused.** It answered that the ref had left the
  screen while the next tree still listed it; it now says only vanilla text boxes are replaced and typeText reaches it.
- **`mc.client.screen.close` closes the server's menu under a mod's screen too.** A screen opened over a container,
  such as a recipe viewer's, is no container screen itself, so the close cleared it and left the server's menu open;
  the close now goes by whether the player has a server menu open, not by the type of the screen on top.

## 2026-11-27

- **`mc.client.screen.close` closes a container screen on the server too.** It cleared the screen without the close
  packet Esc sends, so the server kept the menu open; once that menu went stale (the player teleported, the block
  cleared) the server's own close shut whatever screen the client had open by then. A container screen now closes
  through the player, as Esc does; the client pool's reset closes screens the same way.

## 2026-11-13

- **A water climb-out's pillar waits until the bank is beside it.** Its stall count runs from the swim-up, so a bot
  that started submerged reached the count while still swimming two cells short of the bank, engaged the pillar in
  open water and spent three seconds trying to place a foothold with nothing to place it against; on NeoForge the
  one-high bank place-out came ashore at tick 253 against 150. The pillar now engages only once the node it would face
  is the bot's own cell or one beside it (`navigatorPillarWaitsBesideTheBank`).
- **A floating dig under a low ceiling sinks until the body can stand.** Off its swim along the flooded passage to the
  dig-ashore course's third bank, the body bobbed under a ceiling too low to stand in, and its pose went between prone
  and crouched with every bob. The server settles the pose a tick behind the client and echoes it back, and on NeoForge
  it held a crouch while the body rose prone, so the eyes met the ceiling: 1 hp in about half the runs with debugging
  on, one error over the human's fewest. The body now sinks, eyes still above the surface, until a standing body fits,
  so the pose changes once on the way down, and treads within 0.15 of the step it digs there instead of 0.5, so the
  swim into the opened step climbs along the face rather than knocking it (`navigatorSinkToStandBeforeBankDig`).
- **A parkour leap takes off sprinting.** A sprint rule could hold the run-up to a leap at a walk, and the jump went
  without the sprint's boost: the parkour course's rising leap over the gap at 1026,150,1000 then met the far face
  below its top and dropped into the gap, about one run in a hundred. A leap that does not drop to a lower landing now
  takes off sprinting, except the ones meant to go at a walk, into a dip or onto a lone pad, and except where danger
  ahead, water, a bridge or a descent brake holds the sprint (`navigatorParkourLeapSprints`).
- **An elytra landing counts a fast sink until it has clearly slowed.** The landing's simulation reset a candidate's
  fall on the first tick it sank slower than half a block, as vanilla does, but the flight slows a tick or two later
  than simulated: every landing predicted about one block of fall, and one still sinking past half a block at contact
  took 1 hp on the hay. The simulated fall now resets only below a 0.45 sink (`elytraTouchdownSinkMargin`).
- **A water climb-out faces the bank it climbs.** When the climb node was the swim-up on the bot's own column, the
  pillar's heading pointed at the middle of the bot's own cell, so a bot floating east of it faced west, pressed itself
  off the foothold it had just placed and lost the column; three of five NeoForge runs of the one-high bank did, and one
  came ashore a tick late. The heading now faces the first route node off that column
  (`navigatorPillarFacesTheBank`).
- **The run from a fusing creeper does not climb.** Lit two or three blocks off at the foot of the cave's stepped
  slope, the run straight away, or turned toward the target, hopped up the steps at a third of a sprint, and the blast
  caught the bot three or four blocks out for 8 to 19 hp in about one bare fight in thirteen. The run now takes the
  heading nearest straight away, up to 100 degrees round, whose first three blocks do not rise under any part of the
  body, so a bot already carried onto a step runs down off it (`combatCreeperRunNoClimb`).
- **A run from a creeper's blast coasts only once its slide carries it out.** The sprint was let go a slide short of
  the blast's edge measured straight out, but a run turned toward the target or along a wall slides partly across the
  edge, and the slow walk after it could leave the bot inside the blast. The coast now starts where the slide's
  outward part reaches the edge; a heading along the edge or back across it is let go a slide short, as before.
- **A crowd brace that has stepped in lets go of jump.** Its step in can press jump for a rise, and once close enough
  it only stopped moving; a client body's jump key stayed down, and the bot hopped in place behind its shield.
- **A server bot's shield stops the push of a hit it blocks.** Vanilla knocks back a player whose shield took the
  whole hit, but never sends that push to the player's client, so a client player stands its ground; a server bot
  moves itself and was shoved back by every blocked zombie hit and arrow, out of the blast it was bracing a crowd for
  and away from the skeleton it was closing on (`serverShieldStopsKnockback`). The block is read from the hit itself,
  so a NeoForge block a mod makes without wearing the shield counts too.
- **A sprint-jump start checks every cell it may come down on.** Its scan of the cells ahead reached as far as a
  pool leap's carry, which stops where the landing tick begins; the body's feet go on most of a block in that tick,
  so the cell it came down on could go unchecked for a hazard, a hole or farmland.
- **The planner sees a dug floor through a cheaper path found later.** Whether the path to a node breaks a block was
  set once, when the node was first reached; a cheaper path found later that broke one left it unset, and the check
  that stops a step onto a block the path has dug away stopped looking at that node.
- **The ring round a fusing creeper no longer defuses it.** The bot walked out of the blast and began to circle at six
  and a half blocks while still moving outward at a block and a half a second, and drifted past seven, where the
  creeper stops swelling and follows it to fuse again away from the zombies; one fight in three lost 40 to 170 ticks
  that way. The ring is now entered and steered by where the body will come to rest
  (`combatCreeperHoldByMomentum`). Arena, sixteen fights each: median 318 ticks to 294, errors unchanged at 2.
- **A zombie in reach no longer pulls the bot out of a fusing creeper's ring.** The ring still lost the fuse in one
  fight in four, always at seven blocks: the body's drift was read from a speed friction had already halved, and a
  zombie in reach handed the feet to the melee, whose steps carried the body out. The drift is now taken over five
  ticks, and near seven blocks the ring keeps the feet while the zombie in reach still takes the swing
  (`combatCreeperHoldOverMelee`). Arena, sixteen fights each: lost fuses 4 to 1, errors median 2 to 1, ticks median
  unchanged (306 against 308).
- **A creeper lit among zombies is braced against where it lit.** Its blast kills a zombie within two and a half blocks
  of it and leaves one past that standing; the zombies stand beside it when it lights, and followed the run out to the
  ring, so half of them lived and the fight spent a median 50 ticks after the blast on them. With two or more melee
  mobs beside it, the bot now braces behind the shield and closes on it (`combatCreeperBraceInCrowd`). Arena, sixteen
  fights: zombies killed by the blast 23 of 46 to 36 of 45, the last zombie down at 130 ticks instead of 157.
- **A swing at an archer out of a sprint lands as a plain hit.** Swung on the tick the sprint stopped, the server still
  had the bot sprinting, and the sprint hit knocked the skeleton past reach; the bot sprinted after it and the next
  swing was a sprint hit again. That swing now waits a tick (`combatPlainArrival`), once per swing at a target, and
  only on a client body, whose swing reaches the server as a packet; a server body's attack reads the sprint as it
  was just cleared. A hold the fight leaves without swinging, for a creeper or a new target, is dropped. Arena,
  sixteen fights, with the creeper brace: sprint hits after the first 51 to 13, the skeletons' part 179 ticks to 147,
  the whole fight median 308 ticks to 287, errors median 1.
- **A zombie on the bot counts toward a creeper's crowd.** A body that had already killed one zombie found the creeper
  lit with one zombie beside it and the others three to four blocks off or on the bot, so the crowd brace did not
  start, the bot ran out to the ring and fought the survivors after the blast. The crowd now counts melee mobs within
  four blocks of the creeper or three of the bot (`combatCreeperBraceCountsAttackers`). Combat race, server body: the
  brace taken in 20 of 20 arena fights; no cave fight braced on either body.
- **The straight chase sprint-jumps only once the sprint is up to speed.** Jumped from a standstill after a swing or a
  knockback, the body flew at 0.15 blocks a tick where three ticks on the ground bring the sprint to 0.28
  (`combatSprintJumpAtSpeed`). The speed is the body's motion toward the target, so a knockback away from it does not
  count: a server body's level loop resets its last position before the fight's tick runs. Combat race, twenty arena
  fights per body: server 293.5 ticks against the client's 274.5, ratio 1.07, errors 1.5 against 2.
- **A crowd brace holds only while it can block.** It is decided for the creeper it lit for, not for whichever
  creeper is fusing next; it is dropped once the shield is gone, so a bot without one runs from the blast rather than
  step into it; and its step toward the creeper goes through the same footing check as the melee's steps, so it no
  longer walks into a rise or off a ledge.
- **A swing from a fusing creeper's ring is made with the weapon.** The ring now takes the weapon back into the hand
  first and lets the cooldown start over, as the melee does; and where the shield was lowered for the whole swing, it
  now meets a shot while the cooldown fills.
- **A run from a creeper's blast turns toward the target.** In the cave wave with two creepers, both lit with nothing
  beside them, and each run went straight away from the skeleton the bot was walking to; that wave took 377 to 410
  ticks in every suite. The run now turns toward the target as far as the fuse still lets the outward part of the
  sprint clear the blast, at most 75 degrees, and with `combatCreeperFleeAll` never closer to another swelling or
  charged creeper (`combatCreeperRunTowardTarget`). Twenty runs per course on both loaders: cave with shield median
  295.5 ticks, wave 4 370, 333, 323, 428; the chance a suite's five-run median misses the human's best is now under
  0.1% for the arena and both caves.
- **A blocked swing no longer lowers the shield before the arrow it was raised for.** Each skeleton's loosed arrow is
  tracked apart, a block ends only the one due first, and only with no zombie in reach whose swing it might have been.
- **A goto's via points are run through, not walked in to.** Each target of a multi-target goto is planned as its own
  path, and the walk-in to a path's last node, meant for where the body stops, dropped the sprint two blocks short of
  every via point too: on the parkour course, at each checkpoint. Only the last target is walked in to now
  (`navigatorSprintThroughWaypoints`); the parkour course went from 416 ticks to 414.
- **The crawl ashore sinks only once the step is open.** The server judges a finished dig at its own rate of that
  moment, and with the eyes just under that rate is five times slower, so a step finished a tick after the sink took
  the eyes under was undone. Sinking for the last ticks of the dig lost that race whenever the body began the sink a
  little low, and in one suite run the bot then sank to the pool floor, could not rise far enough along the face to
  be lifted onto the step, and pressed it for ten seconds. Dig-ashore course: 542 ticks to 549, no errors.
- **A bank under a ceiling is climbed out of prone.** Vanilla mines at a fifth of the speed for a body off the ground,
  and the bot dug all three cells of such a bank treading water, 37 ticks a stone block. It now digs only the step
  from the water, sinking for the last of it so the eyes are under as it opens, swims prone into the one-high notch
  and digs the rest lying on dry ground (`navigatorCrawlAshore`). Only under a ceiling: without one, a lift that left
  the water a hair short of the step's floor stood the body up against the face. The dig-ashore course went from about
  585 ticks to 542, with no more errors.
- **The swim keeps its pace into the water and under the wall.** A swim-down edge counted as a dive for the one tick
  after the body had already sunk to its node; the dive's unsprinted sneak ended vanilla's prone swim, and the swim
  under the wall restarted from two thirds of its speed. Such an edge is now swum on at a sprint
  (`navigatorSwimDownEndsAtDepth`). A bank only a cell above a pool was stepped off, and the body stood in the water,
  too high for its eyes to go under, losing half its speed before it could swim; it is now leapt like a deeper drop
  (`navigatorLeapOffBankIntoPool`). The leap's predicted carry overstated the flight by half a block, counting the
  take-off drive at 0.17 against vanilla's 0.127 and the landing at the end of the tick that comes down where vanilla
  resolves the fall first, and put that leap down on the lip; it now follows vanilla (`navigatorLeapCarryAsVanilla`).
  The swimming course went from 440 ticks to 429.
- **The shield goes up on the walk in only as long as an arrow needs.** Two cues raised it on a bow's draw alone,
  twelve to fifteen ticks before the arrow landed, where the landing cue raises it eight before; and after the arrow
  hit the shield it stayed up four or five ticks more, waiting out the arrow's estimated flight. With the shield up the
  bot gains nothing on a skeleton backing off, so the arena's walks in were about half spent behind it. The draw cues
  now stand aside while the landing cue is on (`combatShieldWalkInByLandingOnly`), and a blocked hit ends the wait
  (`combatShieldLoweredAfterBlock`). The arena's median went from about 331 ticks to about 300 over sixteen runs, with
  median errors from two or three to one and a half.
- **A chase across a cave floor stays on the floor.** The underground penalty spared only cells at or above the
  destination's height, so with a creeper a few blocks up a slope every floor cell below it cost 1600, and the shielded
  cave's chases climbed a one-by-one staircase to the creeper's height and came back down instead of walking the ramp.
  When a search both starts and ends underground, the penalty now spares any foot no lower than the lower of the two
  ends (`deepDarkSparesUndergroundTrip`); going below both is charged as before, and a trip from or to the surface is
  priced as before.
- **A route never steps onto a block it digs out earlier.** Moves read the world as it was before the route, so a
  stair cut that cleared its head cell could plan a later step up onto that cell. On the cross-country cliff that
  dropped the bot three blocks into its own hole in most runs, about 90 ticks each time
  (`pathfinderNoStandOnDugBlock`).
- **A step the route turns on is climbed without a sprint-jump.** The sprint-jump onto a one-block step carries the
  bot about two blocks on; that suits a straight staircase, but where the next node turns off it the bot flew past the
  step and off the far side. It now walks up and jumps from close in there (`navigatorStepUpStopsBeforeTurn`).
  Cross-country went from about 2818 ticks a run to about 2745.
- **Stumbling into a one-block dip beside a straight stretch no longer counts as leaving the route.** The off-path
  check measured a body that had dropped a block against the far end of the stretch, so on cross-country a bot that
  cut a diagonal's corner a little wide re-planned from the dip and took a slower line to the cliff, about 80 ticks
  in one run in thirty. It now measures it against the stretch, and the bot steps back up (`navigatorOffPathLaneDip`).
- **Running from a fusing creeper no longer runs into a second one.** The run led straight away from the creeper that
  was fusing, whatever else stood that way. In the cave wave with two creepers the bot ran within reach of the
  second, set it off, then ran from it back into the first one's blast, and once died of the two. The run now
  takes the heading nearest to straight away that keeps clear of the other creepers (`combatCreeperFleeAll`).
- **The client log records the body's state at the bottom of each dive.** One `[navigator] dive bottom:` line per
  dive gives the sprint and swim flags, pose, speed, and how many ticks ago the server last sent the flags byte
  back. About one swimming run in twenty, only inside full suite runs, sinks harder and slows at that point and loses
  about 20 ticks at the bank; the line is there so the next one shows why.

- **An elytra landing that arrives a little high still comes down on the pad.** The touchdown search dived at 40
  degrees at the steepest. On the elytra course a flight leaving the last ring a tenth of a block higher than usual
  found that dive carrying it just past the pad's far edge and every gentler pitch gliding over it, so it held a
  glide, stopped over the pad five blocks up and sank onto it thirty ticks late. The search now also tries dives of 45
  to 80 degrees (`elytraTouchdownSteepDives`).

- **A server bot places at a player's pace.** Its place click went every tick, so it built the benchmark's hut in a
  third of the client's time. A click now waits out vanilla's four-tick right-click delay since the last one, as a
  client's held use button does (`serverPlaceWaitsForUseDelay`); the navigator's own placing waits on neither body.
- **A server bot digs at a player's speed.** It broke any block in one tick, so on the benchmark's task courses it
  cleared a volume in a tenth of the client's time and planned routes through rock as if digging were free. It now
  digs as a connected player's client does, adding each tick's destroy progress for its tool and footing, and hands
  the start and stop to its own game mode, which times the break as it times a player's; a finished block leaves the
  client's five-tick cooldown. `faithfulBreak` is now on by default; off brings the one-tick break back.
- **A server bot plants what it holds.** Its place click always swapped a building block into the hand first, so a
  farm on a server bot harvested every crop and planted none: the seeds it took in hand were swapped away. A click now
  uses the block item already in the hand unless it is a falling block, as a client's click does
  (`serverPlaceClicksHeldBlock`).
- **A server player bot plans the routes the client's bot plans.** It planned through its own world view, which let
  it pillar where placing was off, never planned a water-bucket fall and kept no penalty on a step it had failed, so on
  the benchmark courses it pillared out of a swim, dug a shaft down through the course instead of the bucket fall, and
  tried one water exit its body could not make for a minute. It now plans through the client bot's view, which reads
  only the level and the player (`serverPlayerPlansWithClientView`).
- **A server player bot plans with the blocks in its bag.** The client bot's view counts building blocks on the hotbar
  only, since the client's place reaches no further; a server bot's place swaps a stack up from the bag, so through
  that view it planned no bridge while carrying a stack outside the hotbar. Its view now counts the whole inventory.
- **A bot walking an upper shelf beside its route keeps the route.** A standing bot may not pass a step-down node
  until it has stepped down, so on cross-country a bot that kept to the shelf above the step-down south of the
  second segment end held that node while walking on beside the route, and three blocks later the off-path check
  planned again from the shelf onto a slower line to the west. A bot within two blocks of the leg after the held node,
  from a block below it to two above (the shelf, or the top of the jump the bot makes into the wall at the shelf's
  end), is now still on its route (`navigatorOffPathBesideNextLeg`), for as long as the walk holds that node back.
- **The cross-country course starts on settled water.** The course's chunks are generated just before the run, and
  a fresh chunk's water only starts flowing once the chunk ticks near the player, so a stream on the slope south of
  the second segment end was still spreading when the third segment was planned, and the plan took a slower line
  whenever the water had not yet reached it. The test now post-processes the course's chunks and runs their fluid
  ticks to a standstill before the clock starts, so every run starts from the same world state. That includes the
  fluid ticks the generator left waiting in each chunk, which the game releases only when the chunk starts ticking.
- **A continuation waits for the chunks around its segment end.** On a client a cell in a chunk not yet received
  reads as air and a search stops at the edge of what has arrived, so the continuation planned just after the
  cross-country start committed to one of two segments depending on how far the chunks had streamed in, and the
  second led on to a slower line. It now waits, up to ten seconds, for the chunks around the segment end that are
  on their way (`navigatorContinuationWaitsForChunks`).
- **A diagonal leap waits for its launch cell.** A diagonal leap jumped on the tick its node came up, with the body
  still on the cell before the launch, so where it took off depended on where that tick fell. On the parkour course
  one such take-off 0.15 blocks further back aimed the jump at a shallower angle, came down a millimetre short of the
  landing's edge and fell into the pit. The jump now waits until the body stands on the launch cell
  (`navigatorLeapFromCellEdge`).
- **A leap is landed only past its launch cell.** A body that came down on the far edge of the cell before a gap
  stood there with its middle over the gap, which counted as having landed the leap across it: the jump was held and
  the body walked off. Landed now needs the block holding the body up to lie past the launch cell
  (`navigatorLandedPastGap`).
- **A jump against a rise lets go of the push into its face.** Taking off at a one-block rise, or in the air beside
  it, the push into the face held the body against it until the jump lifted it over, a bump on the combat courses'
  cave floors each time. While a jump clears the rise, the part of the push that heads into its face is dropped
  (`navigatorRiserFaceHold`).
- **Melee footwork looks as far as the body will drift.** The footing probed a fixed step down the body's middle, so
  a jump for the crit or a step back carried the body into a face it had not looked at, and in the air nothing can
  steer away. It now probes every column the body overlaps out to where its speed carries it, counts a rise or a
  head-high block in melee as a wall, and brakes in the air against a face the jump will not clear
  (`combatFootingDrift`).
- **Melee spacing is judged at the swing.** The back-step and the walk in were judged on where the mobs stood, so a
  zombie walking in was inside its own reach by the time the sword was ready, and the bot jumped for the crit toward
  it. Each mob is now placed where its walk takes it by the next swing, and the crit jump is skipped when the jump's
  drift would end inside a mob's reach or out of the sword's (`combatSwingRoom`).
- **The walk-in shield goes up by when a shot lands.** The shield on the walk in went up at a fixed draw within fixed
  ranges, often only one to four ticks before the arrow landed, and never for a skeleton past eight blocks. It now
  goes up for a shot from within twelve blocks due to land within the shield's raise and the server's lag
  (`combatShieldByLanding`).
- **A client engage looks as far as a server engage before calling the area clear.** On a client the fight read the
  threat watch's 24-block scan, so a creeper or spider 25 to 32 blocks off was left alive and the order ended with
  it there (`combatEngageFullRange`).
- **Melee takes the weapon back into the hand.** After a creeper's blast the routed walk in pillared with the blocks
  the bot had picked up, and the hand stayed on the block slot and then on a dropped potato: the fight went on with
  fists, and every shield raise ate the potato. Melee now re-selects the slot the weapon was in
  (`combatReholdWeapon`).
- **A run from a fusing creeper walks out to the blast's edge.** The sprint is let go a slide short of the edge, and
  a slide that stopped short left the bot standing just inside it for the rest of the fuse, a stall. It now walks
  the rest once the slide is spent (`combatCreeperWalkOut`).
- **An elytra flight that misses a ring flies out before turning back.** Close to a via point the steering aims
  twelve blocks past it, so after a miss the flight turned straight back through the plane at the same height, missed
  again, and circled over the ring until the stall check gave the flight up and it glided down short of the course.
  After a miss it now holds out along the line until 16 blocks before the plane, then lines up again
  (`elytraMissRunUp`).

## 2026-11-11

- **Melee footwork jumps a rise ahead and keeps out of walls.** Walking in on the cooldown, strafing round a target
  or stepping back from a close mob pressed the body against a one-block rise until the next crit jump lifted it,
  or against a wall for the rest of the fight, a bump each time in the cave courses; so did the ring round a fusing
  creeper and the run from its blast. A rise in the step's way is now jumped before the body meets it and stepped
  onto once the feet are over its top, and the part of the step that heads into a wall is left out
  (`combatFootingAware`).
- **A straight chase checks the floor under the whole body.** The line to the target was checked down its middle, so
  the sprint-jumping chase brushed the cave's corners it passed close to. Both of the body's sides must now be clear
  along it, or the chase takes the navigator's route (`combatChaseBodyWidth`).
- **A wader times its bob to a bank.** Wading toward a bank one block up, the bob met the face wherever it happened
  to be, on its way down a knock before the climb-out lifted the body over. The bot now lets go of forward while it
  would reach the face with its feet below the bank's top, never slower than 0.07 blocks a tick
  (`navigatorWadeBankTiming`).
- **No move from one hung-in ladder or vine cell into another beside it.** With nothing to jump or walk from, the
  body rose to the top of its own vine and fell back crossing to the next, or slid down the wall moving along it, a
  dip against the wall that made the climb a bump. The planner climbs one column from its foot instead
  (`pathfinderNoHangingHop`).

## 2026-11-10

- **A mine steps back for a drop it slid one cell past.** The body carried on past the break into the next cell,
  the navigator, which calls a node reached within half a block, reported the one-step walk back done at once, and
  after three such repaths the drop was retired a block away and never swept up. The bot now steps back into the
  pickup cell beside it, as it already did within a pickup cell.
- **A farm chooses at most two stands a tick.** A stand worked out handed over to choosing the next, and a stand
  chosen underfoot to working it, all in one tick; every choice scans the whole box and floods the walk, so a run of
  stands with nothing left to do was one long tick.
- **The rerun with diving allowed starts on the tick after the surface search.** It used to run in the same tick,
  doubling that tick's search time on the render thread.
- **A walk ends as unreachable only from the cell the proof started in.** The gate judged a search that landed after
  the body had moved on, checked the new cell's footing and named it in the error. It now waits for a search from
  where the body stands.
- **The view holds still on a client tick the bot does not drive.** With `cameraFrameLerp`, a tick that returned
  before the camera clamp (the brain paused, the clutch owning the tick) left the last turn to be drawn again across
  every frame of it, and the view jerked back to where that turn began once a tick.
- **A mine no longer counts a drop it gave up on as picked up.** With `mineCollectPickupReach`, a drop of the block
  just broken that the walk to it retired went unseen the next tick, which read as collected and took its cell off
  the final sweep. Retiring it now ends the fetch as left on the ground.
- **A build leaves a stand where every cell left refused its clicks.** It went back to choosing a stand with that one
  still eligible, and the planner, which still counts those cells placeable from it, chose it again for good.
- **A stuck penalty goes when its cell changes.** A cell the navigator failed to move through is priced up for 15 to
  90 s; it is now dropped as soon as the block in that cell changes (`stuckPenaltyForgetsChangedCells`), since it
  described terrain that is gone. A pool's worth of penalties used to outlive the pool: the next scene built a stone
  block in the same place, and a tunnel along the old pool's rim cost 360 a node more than a route over the top.
- **A walk with no path waits only for stuck penalties that could have priced it.** A search that found nothing
  used to be held as penalty-blinded while any stuck penalty anywhere was live, for up to 900 ticks; a backfill run
  after a walk elsewhere had wedged re-searched its unreachable last cell once a tick for its whole idle window. Now
  only a penalty within reach of a cell the search priced holds it (`navigatorNoPathWaitsOnlyForNearPenalties`), for
  the no-path wait and for the futile-search and proven-unreachable gates alike.
- **A tunnel to an underground goal stays at the goal's depth.** Since a client reads the underground penalty's
  surface from its own blocks, a bot tunnelling to a room eight under the top of a stone block climbed one cell above
  the penalty line, crossed over the room and dug back down into it, and autoBackfill then sealed itself in behind
  the side it entered by. The penalty now spares a foot no lower than the search's destination and no deeper under
  its own surface than the destination is under its own (`deepDarkSparesGoalDepth`): every route reaches that depth,
  so charging for it only bent the route, while a cave below the goal or a tunnel under a higher hill is charged as
  before. Overland goals are priced as before.
- **The in-game movement tests the bot-against-a-human benchmark replaces are gone.** Forty-one scenes
  that timed or merely arrived over terrain a benchmark course already crosses — hurdles, stairs, gaps,
  footholds and the long causeway in `BridgeTest`; the leap, the shaft pillar and the stone tunnels on the
  real client; swimming, wading and digging ashore in `ClientWaterTest`, `WaterBankTest` and
  `WaterCrossTest`; the buried-ore, pit and shaft walks in `ProcessTest` and `WorldDriverTest`; the speed and
  yaw gauges in `TerrainTest` and `WorldDriverTest`; the underwater-base dive — went with the ones that only
  reproduced a single old bug or counted a diagnostic firing: `DescentNodeTest`, the water step-down float,
  the three `CoverageTest` probes, and the descend-place lip. So did the melee pack check in
  `42_combat.js`. The courses in `docs/dev/benchmark.md` (`parkour`, `swimming`, `dig-ashore`,
  `dig-and-build`, `cross-country`, `ore-block`, `combat`) measure those behaviours now, and will be brought
  in-game as scenes. What no course has stays: unreachable goals, lethal edges, cost choices, placing out
  of water, reflexes, entity bodies, crafting and portals. `navigatorDescentNodeHold` and
  `navigatorWaterStepDownFloat` lose their only test and remain as debugging switches.

## 2026-11-09

- **An elytra flight goes through rings and lands on a pad.** `mc.bot.elytraFly` takes `via`, cells flown through in
  order before `pos`, so one order flies a whole ring course and lands only at its end. Through each via point the
  flight steers onto the line that halves the turn between the legs before and after it, and keeps a rocket burning
  until the last thirty blocks before the last point, which it crosses up to 1.5 blocks toward the landing's height. The lookahead now re-aims at every simulated tick, so a curve
  through a ring's opening no longer reads as a straight line into its frame, and searches pitch in one-degree steps
  near level. The landing aims at the surface at `pos` and searches each
  pitch followed by a flare for a touchdown on a top face that carries no hurting fall and clears the edge it comes
  over; it lights a rocket when it is slow and low or below `pos`'s level. After touchdown the bot holds sneak until
  its slide stops, which vanilla keeps from carrying it off a raised pad's edge, walks back near `pos`, and only then
  ends the order: before, a touchdown slid three to six blocks and most went off the course's pad. A new order also
  counts a rocket the last one lit as still burning. On the `elytra-rings` course the bot passes all seven rings and
  lands in 11.4 to 11.6 s with no errors; the person's best is 13.0 s. The bench sends one order with the rings as
  `via`, and a run whose body leaves the pad after touching it ends `overshot`, not landed. Behind `elytraViaLinesUp`,
  `elytraViaKeepsBoost`, `elytraLandsOnSurface`, `elytraLandingStops`, `elytraFlareBoosts` and
  `elytraKeepsBurningRocket`.
- **An elytra course for the benchmark.** A course with `"kind": "elytra"` is a route through rings in the air, flown
  from a tower with an elytra and sixteen rockets, ending on a landing pad. A ring is passed when the middle of the
  body crosses its plane inside the opening, which is stricter than a checkpoint's radius. Crossing the next ring's
  plane outside the opening is a miss, and the driver has to turn back for it; the route courses' backtrack rule is
  not used, because a wide turn between rings would count as one. The run ends when the body touches the pad after the
  last ring, and a fall below the course ends it `fell`. Errors are wall contacts in flight, misses and damage; there
  are no stalls in the air. Each sample also records whether the body is gliding and the rockets carried. The bot gets
  one `mc.bot.elytraFly` order per ring, because the verb takes a single target and `goto`'s fly mode drops
  `route.via`. `scripts/bench/courses/elytra-rings.json` has seven rings on the Lab world, with three turns of about
  90°, a climb and a dive. On untimed runs the bot does not finish. Every order ends in the landing flare, so the bot
  slows at each ring. Above a ring it aims over the top bar and hovers there; below one it never fires a rocket and
  sinks under it. At the pad it counts itself landed while still passing over at full speed.
- **A farm plants every crop it harvests.** `mc.bot.farm` clicked a seed onto the farmland once, and gave the cell up
  40 ticks later if that click did not land. A client click waits out the use delay without clicking, and is refused
  when no point of the face shows; on the `farm-wheat` course the first crop was harvested from inside a ripe one,
  whose full-height outline hid the farmland face, and every run replanted 79 of 80. Now the click goes again on every
  tick the use delay allows, and the farm stands beside a crop on a cell holding no ripe crop when there is one.
- **A farm plans where to stand.** It walked beside each crop in turn, about 0.45 s a crop. Now it plans the fewest
  stands that reach every crop, in the order with the shortest walk (four on the 9 × 9 course, where choosing one at a
  time took six to nine), and from each it breaks the ripe crops nearest first and plants each cell once its face
  shows. A ripe crop breaks in one tick and, in survival, leaves no cooldown, so the breaks fill the four ticks the use
  delay holds each seed back. The course takes 18.5 s with no errors over three runs; the human's best is 45.1 s with
  one. Behind `farmPlansStands`.
- **A navigator no longer jumps onto farmland from a flat walk.** With its centre over a hole and its feet on the
  farmland beside it, the body read the hole's cell as its own, took the next node for a step up and jumped, and the
  landing trampled the farmland. The body's cell is now the one above when it rests on a block at that level beside
  the centre, under `navigatorFootAboveLowFloor`. A sprint-jump start also no longer flies over farmland.
- **A farming course for the benchmark.** A course with `"kind": "farm"` is a plot of ripe crops to harvest and
  replant. The bot gets one `mc.bot.farm` order on "Go!", and the person farms by hand with the same kit. The run ends
  when every crop cell holds a crop at age 0, with a split at each quarter, and the human's action bar shows the cells
  replanted. Random ticks are off for every run, so nothing grows and every crop at age 0 was harvested and planted
  again. Errors are stalls, bumps and damage, plus wrong blocks: a block broken that is not the crop, a block placed
  anywhere but a crop cell, and farmland trampled to dirt, which no block event reports and so is read from the plot
  on every sample. Harvesting a crop one planted only costs time. A slow spell with a crop broken or a seed planted
  during it is work, not a stall. `report` shows wrong blocks and cells replanted in their own columns and counts no
  backtracks. `scripts/bench/courses/farm-wheat.json` is a 9 × 9 plot of ripe wheat round a water source on the Lab
  world, 80 crops, with 80 seeds and an iron hoe in the kit, so that the random seed drops never decide a run and a
  trampled cell can be tilled again. On untimed runs the bot replants 79 of the 80 in 38 s: the first seed it plants
  is refused because the ripe wheat it stands in hides the farmland's face, and it never clicks again.
- **A build plans where to stand.** `mc.bot.build` walked beside each block in turn and stood on the first floored
  neighbour of it, which for a wall's upper courses is the top of the wall. On the `build-hut` course the bot hopped
  onto the bottom course (five bumps), could not get onto the two-high one, and timed out at 300 s with 30 of 46
  blocks. Now it walks to the reachable floor cell from which the most remaining blocks can be placed, places every
  block whose support face it sees from there, lowest first and the farthest of a course first, and hops to place
  the top of a wall it cannot see over; a stand that places nothing is passed over until something is placed. The
  course takes 10.3 s with no errors over six runs; the human's best is 44.7 s with two. Behind `buildPlansStands`.
- **A client bot places only through its crosshair.** `placeOn` clicked a computed hit on the face's centre, and the
  server checks only reach, so the bot could place against a face it could not see. Now it aims at a point of that
  face the eye can see and clicks with the game's own crosshair pick, and refuses when the pick is on another block
  or face; `mc.bot.construct`'s bridge leans out over the edge, as a person does, until the face it clicks shows.
  Behind `placeOnlyUnderCrosshair`. A place also waits out vanilla's four-tick right-click delay and starts it again,
  as a held use button does, where it used to be free to place every tick: behind `placeWaitsForUseDelay`. Both are
  on by default; server-side bots have no crosshair and are unchanged.
- **A navigator can fail fast on a goal no walk reaches.** A search that tried every cell it could reach, with no
  budget stop, now proves the goal out of reach, and a navigator whose owner asks for it ends FAILED on such a search
  from the feet. The futile-search guard never caught this, because it restarts each time the bot has moved two
  blocks: on `build-hut` a stand on top of the two-high wall drew about 98 searches of the whole platform over 270 s.
  The build asks for it; a goto still walks the best-effort part of the way. Behind
  `navigatorFailWhenProvenUnreachable`.
- **A navigator no longer digs a cell left over from its last walk.** The navigator holds one dig claim so a slow dig
  keeps its progress across ticks, and only a navigator that ticks releases it. A walk that ended mid-dig kept the
  claim, and the next walk's first dig drove the old cell until the claim stalled out 60 ticks later. On the `ore-block`
  course a drop pickup claimed the hole mouth 1002,150,1503 and ended when the drop reached the bot. The next pickup
  swung at that cell for 3 s, off its path and behind another block, before it opened its own hole mouth. That leg took
  5.2 s against 1.4–2.3 s. A new goal now drops the claim, and a replan keeps it. Over five runs the course took
  24.7–27.0 s with every leg inside the earlier range, and `clear-area` took 46.9–47.0 s with no errors.
- **`mc.bot.clearArea` clears the `clear-area` course in 46.9 s, against the human's best of 52.4 s.** Before, it
  cleared 3 of the 75 blocks in 300 s and broke 5 glass blocks of the frame. On three runs it now clears all 75 with
  no stalls, bumps, damage or wrong blocks.
  - A client bot's dig never advanced. The fill held the dig latch, which breaks nothing on a client player, and never
    drove the block, so each cell ran out its break timeout and was skipped. It now drives the dig the way `mine`
    does. It breaks only the block under the crosshair and aims at a point of the target the eye can see. When the
    crosshair stays on another block for ten ticks, the fill breaks that block if it is a cell of the box, and
    otherwise gives the target up.
  - Each block is broken with the best tool in the hotbar.
  - The walk between cells may break blocks only inside the box, both in its planned route and in the navigator's
    recovery digs (`clearAreaDigsOnlyTheBox`).
  - A clear picks a place to stand rather than a cell. It walks to the stand with the most uncleared cells in reach,
    from which it sees one now. From there it breaks every cell it can, nearest first, so the cells behind come into
    view. It reads the world again for each choice, so a block that falls into a cleared cell is cleared again
    (`clearAreaPlansStands`). The bot used to go cell by cell from the bottom layer up. It walked once per cell and
    left the inner bottom cells with nowhere to stand. On the course it now uses two stands, the floor in front of
    the box and one cell inside it. The next block starts on the tick the last one breaks.
  - While it walks to a stand, vanilla's post-break cooldown counts down (`clearAreaHoldDigOnTheWay`).
- **A client bot breaks only the block under its crosshair.** The dig drive handed the game a computed cell and face,
  and the server checks only reach, so the bot could break a block it was not looking at. On the `ore-block` course
  it broke the ore at 1004,150,1502 from beside it while the crosshair sat on the deepslate above: the ray to the
  ore's centre clips that block. Now a dig tick advances a block only while vanilla's own crosshair pick is on it, and
  passes the face the pick reports; an exact aim goes to a point of the block the eye can see when its centre is
  hidden; the client body's `canBreak` answers whether any such point is in reach, so mine clears what is in the way
  first; and mine stops waiting after ten refused ticks and breaks the block the crosshair is on, if it lies on the
  way, or gives the target up. Behind `digOnlyUnderCrosshair`, on by default. Server-side bots have no crosshair and
  keep their exposure and reach rule. The course time is unchanged: 25.8–27.1 s over three runs.
- **A clearing course for the benchmark.** A course with `"kind": "clear"` is a marked volume of mixed blocks, and
  the run is to break every block in it. The bot gets one `mc.bot.clearArea` order on "Go!", and the person clears by
  hand with the same iron pickaxe, shovel and axe. The run ends when every cell of the volume holds air, with a split
  at each quarter cleared, and the human's action bar shows the cells cleared. Drops do not count. Errors are stalls,
  bumps and damage, plus wrong blocks: a block broken outside the volume, or a block placed anywhere, since the task
  is only breaking. `report` shows wrong blocks and cells cleared in their own columns and counts no backtracks.
  `scripts/bench/courses/clear-area.json` is 75 blocks of dirt, gravel, stone, cobblestone, oak logs and oak planks,
  5 × 3 × 5, inside a glass frame on a floor of polished andesite on the Lab world.
- **A building course for the benchmark.** A course with `"kind": "build"` is a blueprint to build from a kit of
  blocks. The bot gets one `mc.bot.build` order on "Go!", and the person builds by hand from the same kit, looking at a
  full-size copy that setup and every reset build beside the site from the blueprint itself. The run ends when every
  blueprint cell holds its block, with a split at each quarter, and the human's action bar shows the cells built.
  Errors are stalls, bumps and damage, plus wrong blocks: a block placed outside the blueprint or of the wrong kind in
  it, or a block broken that was not placed during the run. Breaking one's own block to fix a mistake costs only time.
  A slow spell with a block placed during it is building, not a stall. `report` shows wrong blocks and cells built in
  their own columns and counts no backtracks. `scripts/bench/courses/build-hut.json` is a hut 5 × 3 × 5 on the Lab
  world: 32 cobblestone, 12 oak plank corner blocks and 2 glass windows, with a door gap and no roof. On untimed runs
  the bot builds the two lower layers in 22 s and then never places the top one.
- **The benchmark reads the block events once more when a run ends.** It read them every half second, and a run ends
  on the sample that sees the task done, so the blocks placed or broken in the last half second were not recorded. On
  a building run those include the last blocks, so a wrong block placed then would not have counted. Recordings made
  before this report as they did.
- **Mining picks up each drop as it goes.** On the `ore-block` course `mc.bot.mine` broke all ten ores in 22 s and
  then ran out of its 12-second sweep with four to six drops on the ground: it broke everything before collecting
  anything, and a drop lying in a one-high hole was out of its reach. Each change is behind its own setting:
  - after each block that counts, mine fetches that block's drop before going on (`mineCollectAsYouGo`);
  - a drop is walked to with a goal of every cell from which vanilla's pickup box (the player's box inflated by 1,
    0.5, 1) reaches it, and counts as reached when that box touches it. The goal used to be the drop's own cell, which
    in a one-high hole is not standable: the navigator moved the goal to a cell outside the hole, arrived there and
    wrote the drop off. Now the planner breaks the block in the hole's mouth and steps in, as a person does
    (`mineCollectPickupReach`);
  - when a drop will land in pickup reach and the next block is broken from the same cell, that block is started on
    the break tick and the drop is taken during the dig (`mineNextBlockInPlace`);
  - an ore in reach behind the lip of a hole has the lip broken from where the bot stands, instead of the bot backing
    off a block to see over it and walking back in for the drop (`minePeelInReach`);
  - vanilla's five-tick cooldown after a break only counts down while the attack is held on a block, so the bot paid
    it standing at every new block; mine now counts it down on the way, as a held button does (`mineHoldDigOnTheWay`);
  - the next block is ranked by the walk to where it is broken from, not by the straight line through the rock
    (`mineNearestByWalk`), and the first of the shortest walk through whole veins that holds the blocks still wanted
    is taken, so the vein out of the way is the one left (`mineRouteByVeins`). With placing forbidden, a stand on a
    pillar is no longer offered under either ranking, since nothing can price it;
  - choosing a block, walking to it and starting its dig no longer take a tick each (`mineNoIdleTicks`).

  The bot now collects all ten in 26–28 s on untimed runs with zero or one bump, against the human's best of 30.2 s.
- **`mc.bot.mine` with `pos` no longer answers `internal_error`.** Its reply carried `radius` 0, outside the reply's
  own range of 1–64, so a finished break was reported as an internal error. The reply now echoes the request's radius,
  as the area mine's does.
- **Combat in a natural cave, with and without a shield.** `cave-combat-shield` and `cave-combat-bare` fight a wave
  of five to seven mobs in a deepslate passage under the Lab world's land, north-east of the built courses. The wave
  is drawn from a weighted pool of zombies, skeletons, creepers, spiders, zombie villagers and witches. It is placed on
  floor cells 8 to 24 blocks' walk from the start, and the cells are listed in the course file. The arena course
  always had the same wave, which a person learns after one run; a random wave does not reward that. The draw depends
  only on the seed, which defaults to one more than the driver's recordings of the course. So bot run i and human run
  i face the same wave. The seed is passed with `run --seed` and recorded with the wave. Both drivers get night vision,
  since a dark cave is hard for a person and makes no difference to the bot. The cleanup removes every other entity
  in the cave's box. A course file can name a `base` course and change only some of its keys. `report` shows each
  run's seed and wave size, and compares as many kill legs as the largest wave has.
- **A mining course for the benchmark.** A course with `"kind": "mine"` is a block of stone with ores in it, and a
  number of ores to collect. The bot gets one `mc.bot.mine` order on "Go!", and the person mines by hand with the same
  iron pickaxe. An ore counts when its drop reaches the inventory, since a broken ore whose drop is left on the ground
  was not collected. The run ends when the target count is there, with a split at each ore, and the human's action bar
  shows the count. Errors are stalls, bumps and damage as on the other courses, plus wrong blocks. A wrong block is a
  block broken that is neither a target ore nor inside the course's work volume, the ore block itself. The bot cannot
  be told about the volume, so both drivers are held to a rule they can both see. `report` shows wrong blocks and ores
  in their own columns and counts no backtracks. `scripts/bench/courses/ore-block.json` asks for ten of twelve coal and
  iron ores in a 9 × 7 × 9 block on the Lab world, six of them behind others. A `build` terrain reset without its own
  commands runs the course's setup again, after teleporting the player to the start so that the rebuild does not bury
  them.

## 2026-11-08

- **A combat course for the benchmark.** A course with `"kind": "combat"` is a closed arena and a fixed wave of mobs
  summoned on "Go!"; the run ends when the last of them dies, with a split at each kill. The bot fights it with one
  `mc.bot.combat` engage order, sent again if it ends with mobs alive, and `report` shows how often. Errors are damage,
  stalls and bumps; backtracks are not counted, since stepping back from a creeper or a skeleton is often right, and
  a slow spell with a mob of the wave within 4 blocks on every sample of it is fighting, not a stall. The order is
  followed through `mc.wait.result`, because `mc.bot.status` reports `busy: false` while a fight runs as a reflex
  chain. `scripts/bench/courses/combat.json` is three zombies, two skeletons and a creeper in a roofed, lit arena on
  the Lab world.
- **Fighting a mixed wave without standing in it.** On the combat course the bot cleared the wave in 11.6–16.6 s but
  took five to ten hits a run, one of them a creeper blast of 8.5–14.7 health, where the human's best took three small
  ones. It locked on the highest-scored mob, a skeleton at the back, ran past the first zombie to reach it, and fought
  the whole pack in the skeleton's corner until the creeper went off beside it. Each change is behind its own setting:
  - an engage fight takes the nearest hostile and moves to one that comes 1.5 blocks nearer than the one it holds
    (`combatNearestFirst`);
  - a creeper fusing within seven blocks is outrun to beyond its six-block blast when the fuse leaves time, stopping
    short of the distance that defuses it so it spends itself on what followed the bot; with no time or no safe way
    out the bot faces it behind the off-hand shield, which blocks a blast from the front (`combatCreeperEscape`);
  - the off-hand shield goes up after each swing while a mob is within striking reach or an arrow is about to hit,
    turned toward the arrow, and comes down two ticks before the sword is ready; the swing waits for it to be down,
    and a window too short for the shield's five ticks to take effect is not opened (`combatShield`);
  - the crit jump came two ticks before a full cooldown, so the swing landed on the way up and was no crit; the bot
    now jumps seven ticks out and holds a ready swing until it is falling (`combatCritOnTheFall`);
  - a mob closer than 2.2 blocks makes the bot step back along a heading clear of walls and drops, so it hits from
    its sword's reach while outside a zombie's (`combatKeepSpacing`);
  - the step back is taken from the middle of the mobs within four blocks, and a raised shield with no shot to face
    turns to that middle, so a second zombie is not left at the bot's side (`combatKeepPackInFront`);
  - a skeleton in sight that has drawn its bow eight ticks counts as a shot to block, and on the walk in the shield
    goes up for a shot from ahead, but only within four blocks of the shooter or for an arrow about to land from
    within eight: raised for every shot from across the room, the walk at a fifth of the speed took ten seconds to
    reach a skeleton that kept shooting; of two skeletons drawing, the shield faces the one furthest into its draw,
    which looses first. The draw ends on the tick the bow looses, before the client sees the arrow, so a shield
    following the draw came down just as its arrow arrived and vanilla's four-tick right-click delay kept it down;
    a raised shield now stays up, and a ready swing waits, until a loosed arrow's flight has passed
    (`combatShieldAgainstDraw`);
  - clear of a fusing creeper's blast, the bot strafes round it rather than standing out the fuse
    (`combatCreeperCircle`), and sidesteps round a lone target as round a swarm, checking for a wall first
    (`combatOrbitLoneTarget`): standing still counted as a stall whenever the mob was knocked past four blocks;
  - the route to a target ends within the reach's whole blocks of its block, which left the bot a block outside sword
    reach of a skeleton at the wall, never re-goaled, for six seconds; a fight whose navigator stopped short now walks
    the rest straight in (`combatWalkInPastArrival`);
  - in melee the swing is planned against the draw of the skeleton being fought and of any within eight blocks in
    sight: at eleven ticks or less the bot lowers, swings and has the shield back before the loose at twenty, and
    past that it keeps the shield up and swings once the arrow has landed (`combatSwingBetweenShots`); held for
    every bow in sight, a skeleton across the arena kept a ready sword waiting for up to eighty ticks a run; a skeleton's draw is not interrupted by a hit or by
    closing in, so the forty ticks it idles between shots are where the sword does its work;
  - walking in, the shield also goes up for a skeleton within eight blocks whose draw has passed thirteen ticks, and
    comes down once that arrow has landed (`combatShieldLateDraw`); an arrow the shield turned, which bounces off
    slowly and drops at the bot's feet, no longer reads as one about to land and holds the shield up after the block;
  - running from a fusing creeper, the sprint ends most of a block short of the blast's edge and the bot coasts the
    rest, and the ring it then circles sits just outside the blast and turns in hard near seven blocks: the slide
    used to carry it past seven, the creeper stopped swelling, followed and fused again away from the pack, and
    those runs took 15 to 22 seconds where one fuse took 13 to 18;
  - the straight chase compares the floor the bot and its target stand over rather than their feet, so a sprint
    jump, a knockback hop or a skeleton hopping at the wall no longer hands the tick to the navigator, which
    re-planned from scratch each time and took half the walk in;
  - the straight chase sprint-jumps while the target is more than four and a half blocks off and the shield is down
    (`combatSprintJumpChase`);
  - in melee the sidestep goes to the side that puts a zombie between the bot and the most skeletons
    (`combatTakeCover`);
  - an engage fight leaves a creeper for last (`combatCreeperLast`), and the melee footwork does not back away from
    one that has not started to swell (`combatCreeperBait`): it fuses among the mobs the bot is fighting, the escape
    takes the bot out, and the blast kills or maims the rest, as the human's best runs used it;
  - in melee, a target farther than 2.6 blocks is walked toward while the cooldown fills (`combatPressIn`);
  - walking in on a target in sight on open flat floor within 16 blocks, the bot sprints straight at it instead of
    following a path re-planned at every block the target moves (`combatDirectChase`).
  `mc.bot.status` counts the hits the shield took (`combat.blocked`, from its wear). Each hit that gets through logs a
  `[combat] hurt` line with its source, bearing, the fight's phase, the shield's state and the furthest bow draw seen
  in the second before; each kill logs the swings
  it took and the ticks spent so far in each phase, and a fusing creeper logs how many mobs stand beside it.
  The heading search that `PanicChain` used for its creeper sprint moved into `StepAway`, shared with the fight.
- **Benchmark runs start in survival.** A dev client joins under a new name each launch, and a new player gets the Lab
  world's default game mode, creative, in which no mob targets it. `run` now sets `gamemode survival` first.
- **Tunnelling, pillaring and bridging like a person on the dig-and-build course.** The bot took 36.5–36.7 s with
  2–3 errors against the human's best of 25.9 s and fewest of 3; it now takes 21.7–22.0 s with 1 error on every run.
  Each fix is behind its own setting; the times in brackets are the whole run with that one setting off (two runs each,
  the rest on):
  - bridging: the lip anchor that holds a bot before it steps down onto a bridge block not yet placed also counted the
    bridge's next place, which is always unplaced and below the foot, so the sneak pin held the bot at the lip of a
    one-block step down onto a block already there for five seconds, until it re-planned a bridge three higher. It
    now waits only for the support of the cell it steps onto (`navigatorDescentAnchorOwnSupport`, 29.8 s and 4 errors);
  - tunnelling: the underground penalty read the inside of a free-standing wall twelve high as twelve deep, so the
    planner pillared up and tunnelled just under the top of the wall. A foot with a shallow surface within four cells
    straight out (a tunnel through a wall or into a hillside) is no longer counted as underground
    (`deepDarkOpenSkyNearby`; with the surface read below, off, the bot climbs over the wall and does not finish in
    three minutes);
  - the underground penalty read the `MOTION_BLOCKING_NO_LEAVES` heightmap, which a client never receives: it sat at
    the world bottom except on columns edited since their chunk loaded, so on a client the penalty was off almost
    everywhere and on wherever blocks had just been set, as on this course built by commands. A client now reads the
    surface from its own blocks under `MOTION_BLOCKING`, past leaves (`deepDarkClientSurface`; no difference on this
    course after a restart, where the wall's column reads low; it turns the penalty back on for client bots in caves);
  - pillaring: a rung cost 150 whatever the bag held, so the planner cut three stairs into a stone wall (about 100
    each, well over a second each to dig) where a person pillars (half a second a rung), and ended in the cut one below
    the top. With a full bag a rung now costs no more than a bridge block, which also spends one block on one place
    (`pathfinderPillarStockedLikeBridge`, 24.2 s).
  The error left is the water-bucket drop, walked off slowly so it falls straight onto the water it places. The
  cross-country course, where the client's underground reading now fires everywhere, went from 136.3 s with 33–34
  errors to 137.2 s with 30–31; parkour, swimming and dig-ashore are unchanged.

- **Swimming like a person on the swimming course.** The bot took 27.4 s with 2 errors against the human's best of
  22.8 s and fewest of 1; it now takes 22.1–22.2 s with 1 error on every run. Each fix is behind its own setting, and
  the times in brackets are the whole run with that one setting off (two runs each, the rest on):
  - into the pool: a planned drop into water with open water past the landing is run off at a sprint instead of
    dropped straight down (`navigatorSprintIntoPool`, 22.3 s); the bot sprint-jumps off the top stair into the pool,
    as early as the arc still clears the lip, where it used to walk off the lip and lose its ground speed in the air
    (`navigatorLeapIntoPool`, 23.3 s); the landing of a drop counts as reached once the body is over it, though the
    fall carried the feet under it (`navigatorSplashLandingReached`, no difference on this course now that the leap
    passes its landing in the air); a body plunging in from a fall no longer starts the surface cruise, whose dip
    sneaked it on down to the floor (`navigatorNoDipOnPlunge`, 22.2 s);
  - rising under water: vanilla only keeps sprint for a swimmer whose eyes are under, and the bot trod up to surface
    and bank nodes unsprinted at half a person's speed; it now sprint-swims up, and lets go of the jump once its rise
    will carry it to the surface, where holding it shot the body out of the water and back to the floor
    (`navigatorSprintSwimUp`, 25.7 s and 3 errors); a surface node counts as reached by a swimmer passing up under
    it, where the bot turned back to it (`navigatorSwimRiseReached`, 24.2 s and 3 errors); it looks up toward the bank
    top it rises to, where vanilla's swim takes its rise from (`navigatorSwimRiseLookUp`, 22.9 s);
  - banks: rising to a bank out of deep water, the swimmer lets go of the jump while the rise it has will put its feet
    over the top at the face, and presses again when it would not, so it tops out on the face instead of breaking the
    surface short and falling back against it (`navigatorBankBreachTiming`, 22.5 s);
  - shallow water and land: wading one-deep water the bot holds the jump and bobs, which runs faster than vanilla lets
    a body walk the floor with its eyes out (`navigatorWadeBob`, 22.9 s); a slow sprinting bot on a straight level run
    sprint-jumps up to speed, off the start and out of the water (`navigatorSprintJumpStart`, 23.3 s), and only
    within a second of either: jumped anywhere, it put the body's side into trunks beside its one-cell flight check
    and added two or three bumps to every cross-country run (36–37 errors against the person's 35; 33–34 now); the
    riser lead jump no longer fires at a stair flight two cells out (`navigatorHalfStepNoLead`, 22.2 s).
  The one error left is the goal bank: the run ends at the goal while the body is still climbing, so its brush with
  the face cannot count as a graze. On the dig-ashore course, `navigatorSwimRiseReached` off takes 47.5 s instead of
  29.3 s and `navigatorSprintSwimUp` off 33 s; `navigatorSprintJumpStart` costs it 0.5 s (28.9 s off); the rest
  make no difference there.
- **Digging out of the water like a person on the dig-ashore course.** The bot took 32.1–32.9 s with 14 errors, nearly
  all knocks against the banks it dug: it dug each one pressing into the face with the jump held, so the body bobbed
  against it the whole dig. Now it starts on a bank while still swimming at it, stops half a block short and treads
  water while it mines, climbs out from the top of its bob once the bank is open, and counts the dig as progress, so
  its end no longer reads as a wedge that re-planned round the open bank and dug a second way out. Five runs took
  29.2–29.4 s with 2 or 3 errors, against the human's 31.5 s and 3; with the setting off, 31.8 s and 22–23 errors
  (`navigatorTreadWhileDigging`).
- **Out of a pool under a ceiling the way a person gets out.** On the dig-ashore benchmark course the last pool has a
  stone ceiling one cell above the water against a bank solid to the top, and the bot took 51 s to leave it, digging
  all over the ceiling; it now takes about 13.5 s and breaks four blocks (the ceiling over its head, two cells of bank,
  one step), and the whole course breaks 8 or 9 instead of 20. Three
  planner faults, each behind its own setting:
  - planned from the shore, the water-escape breaks were refused more than six blocks from where the search began,
    so the only finite exit was a tunnel at water level, which flooded; with breaking allowed they are now priced
    like any other break (`pathfinderEscapeBreakOutsideBubble`);
  - a swimUpBreak rose out of the top water cell into the air above it, where the floating body has no floor, and the
    jump onto the bank planned from there peaked a third of a block short; it now only rises into water
    (`pathfinderSwimUpBreakStaysInWater`);
  - a swimAshore or swimAshoreClimb under a ceiling left the ceiling over the water in place, and the body pressed
    against the dug bank with its head on it; the cell two above the one it leaves is now opened too
    (`pathfinderSwimAshoreHeadRoom`).
  An exact aim at a block straight overhead also keeps its yaw instead of following a drifting body round, which
  spun the camera nearly five turns while it dug the ceiling (`aimOverheadKeepsYaw`). The swimming course is
  unchanged at 27.5 s.
- **A goto dives under a wall when there is no other way on.** Diving from the surface stays opt-in
  (`route.mode dive`), because an unplanned dive once ratcheted the bot deeper on every replan. But a search without
  the opt-in that runs out of cells short of the goal, having touched water, now reruns once with diving allowed, and
  the navigator walks that segment as a dive when the rerun reaches the goal or ends at least three blocks closer; the
  segments after it use the caller's own profile again. On the swimming benchmark course a stone wall fills the pool
  from the surface down to two cells above the floor, and the bot used to back off the wall 27 times until it gave up.
  A search that stops on its node or time budget, or that finds a surface route, is unchanged
  (`pathfinderDiveWhenNoSurfaceRoute`).
- **Sprint-swimming keeps going over a shallow floor.** The surface cruise dips the feet two cells under the surface
  to start the swimming pose, and then asked for water under the feet as well, so in a pool three deep it dropped
  itself the tick after it began and the bot treaded water at 1.7 blocks a second. An engaged cruise now goes on while
  the feet are in water (`navigatorCruiseOverShallowFloor`). The thirty-block swim on the swimming course went from
  19.7 s to 11.3 s, and the course from 38.4 s to 27.5 s.
- **The navigator, measured against a person on the parkour course.** The parkour benchmark course (gaps, a jump up
  and down, diagonal jumps between pillars, stairs, a ladder over a wall, a vine) took the bot from failing outright to
  21.1 s against the human's best of 22.1 s, with no fall and no block placed or broken. What it fixed, each behind its own setting:
  - ladders and vines: a climb stopped a block short of a wall's top (`navigatorVineClimbToNode`), the pointer and the
    wedge detector misread a climb (`navigatorConsumeOnClimbable`, `navigatorArcWedgeSparesClimb`), a walk-off at
    walking pace overshot the ladder column (`navigatorCatchClimbableLanding`), a slide went to the bottom when a
    harmless drop sideways was quicker (`navigatorVineStepOff`), and the body drifted out of a one-wide vine
    (`navigatorVineCentreClimb`). The water clutch no longer pours down a ladder column, which flooded the course and
    washed the vine away (`clutchSparesClimbableFall`);
  - drops and leaps: every fall4 read as falling off the path at its own lip, replanned and charged its landing
    (`navigatorFellOffSparesPlannedDrop`); a long leap read as off the path in mid-air and turned back
    (`navigatorOffPathRidesLeap`); a straight leap jumped where the bot first stood on its cell, not at the lip
    (`navigatorLeapFromLip`); a leap aimed at its landing rather than the camera trend (`navigatorLaunchDrivesLanding`);
    a short drop onto open floor is run off, not braked, and a landing flown past no longer pulls the body and the
    camera back (`navigatorRunOffShortDrop`); a leap onto a one-cell pillar settles first and goes unsprinted
    (`navigatorPadLeapUnsprinted`);
  - stairs and bottom slabs are walked up on vanilla's step-up instead of jumped (`navigatorWalkUpHalfSteps`).
  The cross-country course is unchanged at 136.3 s.
- **The benchmark counts climbing as progress.** Going up or down a ladder or a vine, or pillaring, moves the body up
  without moving it sideways, and on a ladder the body presses the wall the whole way; neither is a stall or a bump
  now. A human run is put back on the start line after pressing sneak, so steps walked before it are no head start.
  A course can carry `setup` commands that build it and `botSettings` that hold for the bot's runs only.
- **The bot's camera no longer ghosts.** The local player's view is not interpolated between ticks, so a camera the
  bot turned a few degrees every tick jumped twenty times a second and showed a doubled image. The turn is now drawn
  across the tick's frames and eased in, trailing a few degrees behind (`cameraFrameLerp`). Only the drawing changes, not the
  rotation the body moves by; an earlier attempt that smoothed the real yaw changed the route timing and cost 4–14 s
  on the cross-country course.
- **The navigator, measured against a person on the cross-country course.** The benchmark found four places where the
  bot walked the planned route worse than it could:
  - a body on a dirt path read the cell below its node and pillared back up to it, 3 s every run
    (`navigatorFootAboveLowFloor`);
  - on a flat walk the lane-keep strafe overshot every few ticks and the body zigzagged ±10° about its heading; it is
    now proportional on all dry ground (`navigatorProportionalLaneKeep`);
  - a jump taken from a node's own row for the riser after it was held on that node, so the aim chased a node behind
    the body, turned it a full circle and jumped again; an airborne body above a node's row by more than a jump from
    below reaches may now spend it (`navigatorConsumeNodeJumpedFrom`);
  - the riser lead gave up when the cell first met was the riser's neighbour on the same ledge, and the late jump met
    the face (`navigatorRiserLeadRow`).
  The course went from 154–158 s to 136–137 s against the human best of 142.6 s.
- **The benchmark counts grazes apart from bumps.** A contact of 0.2 s or less followed within 1 s by standing at
  least 0.9 higher is the face of a step climbed anyway; a staircase gives a person about forty of those as well as the
  bot, and they lose no time. They are reported in their own column and are not errors. A human run now waits for the
  player to press sneak before its countdown.
- **A course benchmark for bot against human.** `scripts/bench/bench.py` runs a course from `scripts/bench/courses/`
  with the bot or with a person at the keyboard, with the same kit, start and clock. A 3-2-1 countdown starts the
  clock for both. A compass in the off hand points at the next checkpoint. Each checkpoint has a beacon whose beam turns
  from white to red when it is next and to lime once passed. The terrain is reset from snapshots between runs.
  `report` counts each run's stalls, wall bumps, backtracks and hits taken. A course passes only when every bot run
  finishes faster than the human's best run and with no more errors than the human's cleanest run;
  `docs/dev/benchmark.md` has the method. It replaces the skill's `route_record.py`, whose block-by-block revert left
  residue on the route.
- **`mc.client.player` reports wall contact.** `body.horizontalCollision` is set when the client player's last move
  was cut short sideways, so a recording can count the bumps a route takes instead of inferring them from speed.

## 2026-11-07

- **`mc.script.eval` can reach Java.** Its scope gets the `Java` global script tests already had: `Java.type(name)`,
  also `Java.loadClass(name)`, answers a class by its binary name, and an unknown name is an error the script can
  catch. The docs said an eval had the whole JVM, but this Rhino has no `Packages` or `java` global, so it reached no
  class at all; a test reading a client mod's screen through the client's driver had no way in. Every script scope
  now gets the global from the same place, and a class is loaded without running its static setup, so one that cannot
  be set up on this side fails when used, saying why, instead of reading as a name that does not exist. With the
  sandbox off, the default, a script can now call any Java on the client and on the server alike: anyone who can reach
  either side's RPC or MCP port can run Java in that game, as the transports
  guide already warns. With `-Dworlddriver.sandbox=on` an eval gets no `Java` global, since the class filter is a
  denylist and would leave most classes reachable by name; hosted scripts keep theirs.

- **A client's action bar can be read.** `mc.client.chat.history` with `actionBar: true` reads the lines the client
  showed above the hotbar, newest first, kind `action_bar`: the server's `/title … actionbar` and overlay system
  messages, and a line a client mod sets itself, all kept where the GUI sets them. A test that clicks a confirm button
  no longer has to read the line before it fades. They are kept apart from the chat, with their own seq and the last
  512, so an action bar a mod sets every tick pushes no chat out and the chat's readers never see it; the client reset
  clears them too. A blank line, how a mod clears the bar, is not kept, nor the same line set again while it is still
  shown, so a HUD mod setting its line every frame cannot push out the line a test waits for. The `client.actionBar` event is now drawn from
  the same lines instead of a GUI field read by name, which the Fabric production jar's names did not match, so it
  fires there too and also for a line replaced within a tick. It fires when the text changes, or when the same text is
  set again after vanilla's 60 ticks of display, not for a mod setting the same line every tick; after a pause it
  reports only the newest eight lines, not the backlog. The history
  now reads its lines and `nextSeq` in one step: read apart, a line arriving between them was skipped by a poller.
- **A background wait's `wait.done` is in the event log before its result can be read.** It was emitted after the
  result was kept, so a caller that saw `mc.wait.result` answer could still find no `wait.done` for it (the validation
  suite's `49_events` failed that way in CI). The permit is also released first, so one that starts another wait on
  seeing the event is not refused as busy.
- **A bot keeps the custom payloads mods send it.** A bot's inbox held only the lines a client would show, so a
  test could not see an update a mod pushed to a player, such as a fresh snapshot after the player's rank changed.
  It now also keeps each `ClientboundCustomPayloadPacket`'s payload, the object the mod sent (never encoded, as
  nothing reads a wire), bundles read into: `Inbox.payloads(Class)` in the order sent, and `clearPayloads()`.
  It keeps the last 256 on each channel, the payload's `type()`, so a mod that syncs every tick pushes out only its
  own. It keeps them only once `Inbox.keepPayloads(true)` is called, which StageWright does when a test run starts:
  a game no test run started keeps none. `Inbox.clear()` is now `clearMessages()`, with `clear()` kept as a
  deprecated alias. On NeoForge such a payload never reached the bot's connection: the bot negotiated no channels,
  so it was dropped one step earlier to keep NeoForge from refusing it; it is now handed to the connection there
  instead. A mod that asks first whether the player has its channel (NeoForge's `hasChannel`, Fabric's
  `ServerPlayNetworking.canSend`) still sends a bot nothing, since the bot negotiated none. Verified on both loaders by a scene that sends a bot a mod's payload, alone and in a
  bundle, and reads both back through StageWright's `Bot.payloads`.

## 2026-11-06

- **A bot goes through the mods' configuration tasks before it joins.** A client spends a configuration phase
  between login and play, where mods register tasks (NeoForge's `RegisterConfigurationTasksEvent`, Fabric's
  configure events); a bot joined by `placeNewPlayer` directly and skipped it. LuckPerms loads a player's user in
  such a task, so a bot had none: a mod asking LuckPerms for the user at login threw out of the bot's join, and
  every command check refused the bot. The tasks now run on a configuration listener over the bot's connection,
  through vanilla's own queue, and the join waits for each, running the server's queued work meanwhile, where an
  asynchronous task hands back its result. Left out are vanilla's and the loaders' own tasks, which negotiate
  registries, packs, configs and channels with a client a bot does not have; a mod's task that never ends for a
  bot is given up after 10 s with a warning naming it; a task that tells the bot to go fails the join with its
  reason. Verified on both loaders by a test task finishing asynchronously as LuckPerms's does, which a bot had
  been through at its login event, and which fails with the join call taken out.
- **`mc.wait.worldReady` waits out the receiving-level screen.** It answered ready as soon as the client had a
  level and a player, which a dimension change gives the client while that screen is still up, and the bot's
  refusal for exactly that state ("the world is still loading — wait for it (mc.wait.worldReady)") named a wait
  that did not wait for it. It now also waits until no level-loading screen is open. The client tests' rig waits,
  after moving the player, until the client is in that dimension and the world is ready; the client dig test
  failed in CI when its first walk was refused with the client still on that screen.
- **A `const` in a labelled loop holds each pass's value too, and finding them prints nothing.** The rewrite
  missed a `const` in the body of a labelled loop (`outer: for (…) { const v = …; }`): the engine's parser
  reads every offset in such a body short by the label's, so the keyword was not where the tree said and the
  `const` was left alone, which on the loop's second pass threw `redeclaration of var v`. The offset is now
  corrected by each labelled loop around it whose affected part holds it: the body of a `for`, the condition and
  body of a `while` or `do`; and a `const` is taken only where the corrected offset finds one. The walk also asked
  each jump for the loop or try it leads to, links that hold for one kind of jump only, and the engine printed
  a failed assertion for every other one, sixty in a third party's server log for one script file; it no
  longer asks. Verified by unit tests over labelled `for…of` and `while`, nested labels and a label in a
  function, a string placed where the uncorrected offset lands, which stays as written, and a script of
  `switch`, `continue`, `try…finally` and `break` to a label whose stderr is read.
- **A loop's `const` is no longer seen after the loop.** A consequence of the 2026-11-05 change, stated here
  because it can break a script: the old function-scoped `const` stayed visible after its loop, holding its
  first value, so `for (const id of ids) { const last = f(id); } return last;` returned the first answer. Now
  `last` is a block-scoped `let`, gone after the loop as in standard JavaScript, and that script throws
  `ReferenceError: last is not defined`. Declare it before the loop with `let` and assign it inside.
- **The client query test waits for the client to have the chunks around the player.** It read them at its
  start, and the player stands where the test before left it; with StageWright's client lock running the
  client tests one at a time, it came right after a test that moved the player and failed every run.

## 2026-11-05

- **A `const` inside a loop holds each pass's value.** The script engine's `const` is old Rhino's, scoped to
  the function and assigned once, so a `const` a loop's body declared kept the first pass's value and later
  assignments were dropped without an error (a `const` in the loop's head, `for (const id in …)`, was fresh
  on each pass): a third party's check looping over mod ids with `const v = modVersion(t, id)` read the first
  mod's version for every mod. Every script (StageWright's script
  tests, `mc.script.eval`, the script directory) now has such a `const` turned into a `let` of the same width
  before it compiles, so lines and columns stay where they were written; `let` is block scoped and fresh on
  each pass. Verified by unit tests over `for`, `for…of`, `for…in`, `while`, a function and an arrow test body,
  a body `const` in each, which the engine alone reads as `[va, va, va]`; the in-game check is `jupiter-handles.js`.
- **A bot keeps what the server says to it.** Its connection threw every packet away, and the bot's player
  dropped `displayClientMessage` before it reached one, so a test could not tell which message a mod showed a
  player. The connection now keeps the chat, system and action bar lines a client would show, the last 256, in
  an inbox the bot's player hands out (`BotBody.inbox()`); a respawn keeps it, a reconnect starts a new one.
  StageWright's `bot.messages()` reads it. Green on both loaders: `JupiterBotMessagesTest` in `wd.scenes`,
  which finds nothing of its own lines without the change.
- **A rotation the server teleports the client's player to is kept.** The camera clamp, which limits how far
  the bot turns the view each client tick, took any change since the last tick for the bot's turn, so a
  server `teleportTo` with a new yaw and pitch was clamped back to one step from the old heading, and with no
  target left to go on to, stayed there; the client then sent that rotation to the server as its own. A third
  party teleporting its player to 180/28 for a screenshot read -30/20 on both sides, and only some runs, those
  where the teleport came before the clamp had a heading to start from, kept it. The clamp now takes what the
  rotation is at the start of the tick as its baseline, so it limits only the bot's own turn; a verb's exact
  aim between ticks is kept the same way. Verified on both loaders under `dedicatedServerWithClient` with a
  test that teleports the player from 0/0 to 180/28, which read -30.0 without the change. Green against
  the third party: its screenshot test that waits for 180/28 after the teleport passed five runs in a row,
  where it had failed both of its last two runs alone before.
- **A mod can list the elements inside a widget of its own in `screen.tree`.** The tree followed vanilla's
  children only, so a screen built with a UI library that keeps its own element tree inside one widget, as
  LDLib2's ModularUI does, read as that one widget and nothing in it could be clicked by ref; a third party
  could only click by coordinates read off a screenshot. `ScreenTrees.register(widgetClass, walker)` lists
  such a widget's elements, each with its box, label, value and state, as nodes under it with refs of their
  own. A click on one lands at its box through the screen, as a human's would, and `typeText` focuses it with
  such a click first. Before either, the cursor is put on the element and a frame drawn: LDLib2 learns which
  element is hovered only while it draws and sends a click to that one, so a move and a click in the same
  task went to the element hovered before, as a third party found clicking by coordinates. Verified on both
  loaders under `dedicatedServerWithClient` with a testmod widget that dispatches clicks to the element it
  last drew hovered, which the click without the frame missed.

## 2026-11-04

- **A bot that disconnects fires Fabric's disconnect event**, as a client does. A bot's connection replaces
  `Connection.handleDisconnection`, where Fabric fires `ServerPlayConnectionEvents.DISCONNECT`, so a kicked
  bot left on Fabric with no mod told; NeoForge's logout event, posted from `PlayerList.remove`, always came.
  `Roster.disconnect` lets a bot go that way, its connection closed as a client's is, rather than discarded,
  so a test can disconnect one and spawn its name again to reconnect it from its save.

## 2026-11-03

- **A bot's player can be hurt and die, as Carpet's fake player can.** The player a server bot drives,
  `JoinedPlayers.JoinedBody` until now and `BotBody` from here, refused every damage source, could not die
  and could not harm another player, because the scenes and the journey rig of the time assumed a player that
  could not. It now takes damage, starves, drowns and dies as any player does, and drops what it carries;
  game mode and `abilities.invulnerable` are what make it invulnerable, as for any player. A dead bot stays on
  the player list, its task failed as a client bot's fails at death, until it is respawned
  (`ServerPlayerBody.respawn`, or `mc.test.bots` with `op: "respawn"`); the respawn is vanilla's, and the bot
  drives the player that replaces the dead one. Unlike Carpet's, a dead bot does not leave the game. Scenes
  that ask whether a fight can be won now make their bot invulnerable.

- **A bot is updated every server tick, with or without a driver.** A bot no driver stepped stood still and
  aged nothing; the end of each server tick, after the drivers, now runs its update for any tick its driver
  did not (not the level's entity loop, which runs before the drivers and so let a brain read a player a tick
  ahead of its decision: a buried bot crawled out before its anti-suffocation reflex saw it), so it heals,
  starves, burns and falls as any player does. A driven bot's timing is unchanged, its driver's step being
  that tick's update, and a parked bot is still moved only by the steps it is given.

- **A bot keeps the knockback another player's hit gives it**, which `Player.attack` put back for a player
  whose client would apply it; it **respawns on the next server task when it first leaves the End** through
  the exit portal, having no client to watch the credits (Carpet's respawns only from a change of dimension,
  which that first exit never reaches, and stays outside every level); and **a kick or a second login under
  its name makes it leave the game**, where it used to stay while a second player with its UUID joined
  beside it. It leaves on the next server task, as Carpet's does and as a real client's departure arrives
  later from its connection: leaving at once took it off the player list inside the shutdown's walk of that
  list, and the player after each bot was never disconnected. A server that stops tells it to go as it tells
  a client; as with a client, the departure is processed only if the stop still runs server tasks. A kick and
  a removal of the same bot take it off the list once. An idle timeout does not apply to a bot, which runs no
  packet listener tick.
- **A respawned bot starts its new life holding nothing**, as a client's keys are up after the death screen,
  and plans with the new player's inventory and game mode rather than the dead one's.
- **A bot whose end-of-tick update throws is logged once and no longer updated that way**, as a crashed
  driver is dropped, instead of a stack trace every tick.

## 2026-11-01

- **On a client, `player:<its own name>` is the client's own player.** A test harness names the player it joined by
  that ref (StageWright's `Player.ref()`), and a client method taking a `bot` refused it as an unknown server bot. A
  client now reads it as `self`, unless a bot is registered under that name.

## 2026-10-30

- **A script indexes fastutil's primitive maps in their own types.** A key or value a script wrote by
  index or by name reached the map as the script's own `Integer` or `Double`, which a map of `long` keys
  or `int` values refuses, so `longMap[5]` read nothing and `object2IntMap.a = 3` threw. A key or value is
  now converted to the primitive the map's own `put` takes; any other map gets what it got before.

- **A script can call `put` on fastutil's primitive maps.** Such a map
  offers a primitive `put(int, V)`, a deprecated boxed `put(Integer, V)` and the compiler's bridge
  `put(Object, Object)`, and the script engine found no overload better than the others, so
  `map.put(3, 'x')` threw as ambiguous. Scripts no longer see a bridge whose target they can reach, nor a
  deprecated overload that only boxes a primitive one; a bridge that is the only way to a public method of
  a non-public class stays.

- **A bot is one player whichever dimension it is in.** The bots' players were kept per dimension, filed
  under the dimension they were asked for, so a bot restored from its save in the Nether, or moved
  there by a portal or a teleport, was filed under the overworld, and asking for it in its real
  dimension joined a second player with its name. They are now kept by name across the server.

- **A script can call methods on a map whose keys are not strings.** The script engine looked every
  property name up as a key of a Java map before it looked for a method, and a typed map such as
  fastutil's `Int2ObjectMap` refuses a text key with an error, so `map.size()` or
  `map.int2ObjectEntrySet()` threw. A name the map cannot hold as a key is now looked up as a method or
  field; a map that can hold it still answers its entry first, as before.

- **`mc.system.version` answers the mod's real version.** It answered a fixed `0.1.0-dev` on every
  build, and the MCP handshake's server version with it. Both now answer the version the mod loader
  lists for WorldDriver, the one in `fabric.mod.json` or `neoforge.mods.toml`, which the build fills
  in: `0.1.0-snapshot+1.21.1` for a local build, `0.1.0-alpha.<n>+1.21.1` for a numbered one.

- **Goal and error text prints positions as numbers.** A goal's text (`mc.bot.goto`'s `goal`, a process's
  `goal` in `mc.bot.status`) and the reasons a walk, a mine or a sleep gives printed a block position
  through the game's own `toString`, which names the class, so a Fabric production game answered
  `Block[target=class_2338{x=6, y=64, z=-3}]`. Positions now read `6 64 -3` on every build, as in
  `Block[target=6 64 -3]`. A goal made of several goals lists them instead of printing an array's hash.

- **Code inside the game can wait longer for a busy server thread.** A call that needs the server
  thread gave up after 8 seconds with `not_executed` whoever made it, so a test harness whose calls
  queued behind a server thread generating chunks for several tests failed calls that would have run a
  few seconds later. `ApiRegistry.withThreadWait(ms)` answers a view of the registry whose calls,
  generated typed callers included, wait up to `ms` for the thread to start them, and
  `CallContext.withThreadWait(ms)` does the same for one call. The call's deadline still bounds the
  wait. The MCP, WebSocket RPC and `mc.script.eval` transports keep the 8 second limit.

- **A bot spawned again by name comes back where it was.** `mc.bot.roster spawn` with no `pos` used to put
  a returning name at the world spawn, so a bot kept across a restart, or removed and spawned again, got
  its bag and health back but not its place. Now, with no `pos`, a name this world has saved data for
  stands where that save left it and in that dimension; only a name with nothing saved starts at the
  world spawn. A `pos` still moves it there, and a `dimension` other than the saved one is honoured as
  before, at the world spawn when no `pos` comes with it. `remove` already saved the player on its way
  out, as a disconnect does, so a remove and spawn within one game returns it to the same spot.
- **A bot that changes dimension stays on the player list.** The game moves a player between dimensions
  by removing it from one level and adding it to the other, and the bot's player treated that removal as
  leaving the game: a bot that went through a portal or was teleported to another dimension dropped off
  the player list, was saved where it stood before the move, and saved nothing when it really left. It
  now stays on the list, as a connected player does.
- **`mc.world.block` reads any dimension.** It took no dimension and always read the overworld, so a test
  could not check a block it had placed in the Nether. The new optional `dimension` names the level, and
  omitted it is still `minecraft:overworld`, as for `mc.world.snapshot`; an unknown one is
  `invalid_params` at `/dimension`.
- **Scripts run through `Scripting` can reach Java.** Script tests (StageWright's JavaScript tests run on
  this interface, not on `mc.script.eval`) get a `Java` global: `Java.type(name)`, also spelled
  `Java.loadClass(name)`, answers a class by its binary name, with its static members and `new`, and an
  unknown name is an error the script can catch. A Minecraft class goes by the running game's name, which
  in a Fabric production game is the intermediary one. A Java object other than a plain value used to be
  refused at the boundary; it now reaches the script as a Java object and comes back as the same object,
  so a Java step can return a game object and a script can pass it to the next. The script class filter
  applies to `Java.type` as it does to `mc.script.eval`, and stays off unless `-Dworlddriver.sandbox=on`.

## 2026-10-29

- **A script can catch what a Java function it was handed throws.** Such an exception left the engine
  raw, so the script ran only its `finally` blocks and never its `catch`; it now reaches `catch` as a
  script error carrying the Java message, and the Java caller still receives the original exception
  when the script does not catch it. A Java `Error`, such as a failed assertion, stays uncatchable.
- **`mc.action.runCommand` runs as the server, not as a player, unless it is given `as`.** It used to
  run as the first player in the server's list, which with a bot online was that bot. A permission mod
  such as LuckPerms then judged every command by the bot's permissions and refused to parse them, and
  `@s` and `@p` meant whichever bot happened to be first, which under tests running side by side was
  another test's. The command now runs as the server's own source: operator level, at the overworld
  spawn, its output still answered in `feedback`. The new optional `as` (`player:<name>`, a bot or a
  joined player) runs it as that player instead, for a command that needs `@s` or the player's
  dimension. A caller that relied on `@s` being the player must now pass `as` or write the name.
- **A bot spawned with a name is that name in the game.** `mc.bot.roster spawn` (and so every StageWright
  bot) used to join a player called `agent-body-N`, numbered per process, and keep the asked-for name
  only as a label: `/data get entity sw_bot_1` found nothing, selectors by the bot's name failed, and a
  bot could not be recognised after a restart. The player now has the asked-for name and the UUID an
  offline-mode server gives that name, so the same name is the same player every time. A name already
  on the server is refused like a taken bot name. Only an unnamed `/worlddriver server` still joins as
  `agent-body-N`.
  - **What the join loads.** Joining reads what the world saved for that UUID, as it does for any
    player, and a bot's player is saved when it leaves. A name never used in the world joins fresh,
    with an empty bag and the server's default game mode; a name used before comes back with its bag,
    health, game mode and effects, which is what a bot kept across a restart needs. The position is
    always the one the spawn asked for. This was already true of `agent-body-N` across restarts, since
    the numbering starts again at 1; the testmod's `SceneBot` and StageWright reset bag, game mode,
    health and food after each join for that reason.
  - **A bot lands in the dimension it was spawned in.** The join puts a player in the dimension its
    saved data names, or in the overworld when there is none, so a bot spawned in the Nether, or
    under a name last saved in another dimension, stood at the right coordinates in the wrong
    dimension. It is now moved to the dimension asked for.
- **A bot still burning after escaping lava walks into water.** The lava reflex used to hand control back
  as soon as the bot was clear of the lava, with the bot still alight for up to fifteen seconds. Now,
  while the bot burns, it walks into water within `lavaEscapeWaterRadius` blocks (a new setting,
  default 8) and stands in it until the fire is out, then hands back. With no water that close, or
  with the setting at 0, it hands back as before.
- **The NeoForge client loads on every NeoForge 21.1 release again.** On releases before 21.1.80 the
  client failed to load, because the driver's client entry listened for a mod-bus event and
  game-bus events from one class and those loaders register a class on a single bus. The entry is
  now two classes, one per bus.
- **The build uses Fabric Loom for Fabric and ModDevGradle for NeoForge and the shared modules**,
  instead of Architectury's Gradle plugin. Each loader now compiles the shared code into its own jar.
  What gets installed is the same mod, with three visible differences in the jars:
  - The Fabric jar no longer carries a mixin refmap file; the newer Loom writes the remapped names
    into the mixin classes themselves.
  - The NeoForge jar nests netty-codec-http under `META-INF/jarjar/` instead of `META-INF/jars/`.
  - The access transformer moved from `neoforge/` to `common/src/main/resources/META-INF/`, so
    both loader jars carry it; Fabric ignores it.
  The published coordinates are unchanged, including the `dev` jars, which are in Mojang names.
  See `docs/dev/build.md`.
- **WorldDriver no longer needs the Architectury API mod.** Install it with Fabric API on
  Fabric, and on its own on NeoForge.
- **The driver hears server and client events through each loader's own callbacks** instead
  of through Architectury API's events. What it reports is the same, with three differences on Fabric:
  - **The driver starts its RPC and MCP servers earlier on a Fabric server**: when the server
    begins starting, before it loads its worlds, rather than once the worlds are loaded. NeoForge
    is unchanged. Nothing it starts needs a world, and it still comes before every
    server-started handler.
  - **`block.break` is no longer reported for a break the game refuses on Fabric**, such as a
    player in adventure mode breaking a block its tool may not break, or a command block without
    permission. NeoForge never reported those, so the two loaders now agree.
  - **`block.place` is reported on Fabric only once the block is actually placed, and only on
    the server.** It used to be reported just before the placement, also for one that then
    failed, and also from a client's own prediction of its placement.
- **A server bot raises a shield held in its offhand.** Its body started every item use with the main hand,
  so `autoShield` with an empty or weapon main hand pressed use on nothing and the shield stayed down. The
  use now goes to the offhand when the main hand holds nothing usable and the offhand does, as the client's
  use key does.
- **`autoEquip` puts armour on during a fight a server bot was ordered into.** It ran only while the combat
  chain was engaged, and an ordered `mc.bot.combat` on any bot but the client's own player runs as a held
  process instead, so only an automatic fight equipped those bots.
- **Removed settings that were off by default and that no test, scene or run ever turned on**, with
  the code only they reached. Nothing changes at the defaults; `mc.bot.setting` now refuses these keys.
  Navigator: `navigatorVerticalResync`, `navigatorLevelRiserJump`, `navigatorPadRamBreak`,
  `navigatorDescentFlipHold`, `navigatorStepUpCrestReach`, `navigatorAscentRamJitterImmune`,
  `navigatorArcLengthShadow`, `navigatorArcProgressWedge`, `navigatorFellBelowAlign`,
  `navigatorTraverseBreakOvershootResync`, `navigatorFloatingBankFollow`, `navigatorCruiseHop`,
  `navigatorDryWedgeFootY`, `navigatorWallCornerNodeAim`, `navigatorOvershootReaim`,
  `navigatorDiagDownCenter`, `navigatorCarrotHColShrink`, `navigatorChainMount`,
  `navigatorCommitTailPlatform`. Pathfinder: `pathfinderGoalField` with `goalFieldCellSize`,
  `goalFieldRadius` and `goalFieldVerticalRadius` (the coarse goal-distance heuristic),
  `pathfinderForbidParkourOverWaterGap`, and `riskBias` with `riskBias.scale` (the learned risk-cost
  table and its bundled `stuckrisk-table.bin`). Reflexes: `autoBunker` with `bunkerHpThreshold`,
  `bunkerTriggerRadius` and `bunkerMinHostiles` (the emergency bunker chain, so `mc.bot.status` no longer lists a `bunker` chain; `mc.bot.bunker`, the
  dusk shelter and `bunkerDepth` stay), and `duskUrgentDryRun` with its `duskSecure.urgentDryRun`
  event, the trial switch from before `duskUrgent` defaulted on.
- **`mc.client.input.typeText`, `replaceText` and `slider` take a `ref` from `screen.tree` and
  `returnTree`**, like `click`. `typeText` focuses the named box before typing; a ref that is gone, or
  names something other than a text box or slider, is refused as `no_target`.
- **The swim reflex no longer steers a drowning bot at a bank with lava or fire in its foot or head
  cell.** The shore scan asked about a hazard only in the block below, so lava over stone counted as
  a bank. A pond whose only bank is such a cell now has no shore, and the bot keeps rising instead.
- **Build, backfill and fill share one support rule for a placed block**, vanilla's `isSolid()`, which
  they each carried as a copy. No behaviour changes. A unit table now pins it: leaves, dirt path and
  pressure plates hold a block; a lily pad, carpet, buttons, flowers and torches do not.
- **Placing a crafting table or furnace no longer clicks the top of a lily pad.** The candidate scan took
  any non-air, non-replaceable block as support, and a live run's click on a pad placed nothing. It now
  uses the same support rule as build and fill, so carpet, buttons, flowers and torches are refused as
  well; pressure plates still count.
- **No leap launches under fire or powder snow two above the launch foot.** Three leaping moves refused
  a hazard there; the flat parkour leaps (2, 3 and 4 blocks, both diagonals) and parkour-place asked only
  that the cell be passable, which fire and powder snow are.
- **Every leap longer than 2 blocks needs two cells of run-up behind the launch**, as the 3-block leap
  already did: the 4-block leap, the 3-block diagonal and the distance-3 rising and falling leaps planned
  from a 1-cell pad at the sprint-jump price. All four are behind `allowParkour4`, which is off by default.
  The 2-block leaps keep their rules, since a 2-block gap is inside a standing jump.
- **A smelt fails when the bot is beyond reach of its furnace**, vanilla's container reach (interaction
  range plus 4), and leaves the furnace's contents where they are. The wait never read distance, and a
  collect had taken the ingots from sixty blocks away.
- **The stand pickers behind `goto block:`, fill, farm and mine refuse a hazard in the floor, foot or
  head cell**, as the planner does. A magma floor or a lava, fire or berry-bush foot cell used to be
  chosen as a stand the planner would never expand, so the goto burned its node budget instead of failing.
- **A running process no longer shows the previous run's verdict in `mc.bot.status`.** Only goto (intent)
  and bunker cleared `goalReached`, `endReason` and `finalDist` when they started, so a second mine, or a
  replay, sleep or mineCell after a goto, reported the last run's ending for its whole run; a replay left
  the previous goto's verdict in place after it ended too. Every process now starts its slot through one
  call that clears them.
- **A finished descend leaves `slots.escape` empty, as escape does.** Its goal, target, start time and
  path length used to linger after it ended.
- **A server-side bot swings its arm when it digs, places a block or uses one**, as a player does:
  every dig tick, and every place or block use that a player's client would swing for. Other
  players, and the adopted player's own client, now see it. Attacks and item uses already swung.
- **A creative bot that takes a block or item out of its bag for a build, fill, farm or tower now does it
  through the body's own swap.** It used `Inventory.pickSlot`, which moved the hand without telling the
  other side, so the server and the adopted player's client could hold different slots.
- **`mc.bot.status` names the phase of a process a chain holds, in `reflexes.chains.<name>.detail`.**
  While dusk-securing ran its own bunker, status showed `episode: SECURING` and never the bunker's phase
  (`DIG_DOWN` … `SEALED`), because `activeProcessDetail` describes only the user's task, and stays so.
  The field is optional and present only while a chain holds a process that reports a phase.
- **A server-side bot's dig follows the player's rules for drops and wear.** It breaks through its own
  game mode, as a connected player's break does, instead of `Level#destroyBlock`, which dropped the plain
  harvest whatever was held. A bare-handed or wrong-tool dig of a block that needs a tool now breaks it
  and drops nothing (obsidian by fist, iron ore with a wooden pickaxe), Silk Touch and Fortune apply, and
  tools wear and break. A bot in creative drops nothing, as a player does. Scenes and runs that relied on
  the free harvest bank less than before.

## 2026-10-28

- **The old StageWright scene path is gone from WorldDriver, following StageWright's deletion of it.** Of
  the 396 scenes, the 170 that tested StageWright's own features, duplicated another test or were known
  optional failures are deleted, along with the survival ladder (`wd.journey*`) and its arena scenes, the
  fixture-authoring tooling (markers, `/worlddriver mark|scene|anchor`, `human.*`), the expected-scenes
  manifests and the gate, contract, journey and rehearsal runs. The 226 worth keeping are parked uncompiled
  in `common/src/testmod/legacy/` until they are ported. The server no longer applies the scene flag
  baseline at start under `-Dstagewright.autorun`. CI runs `stagewrightTestNeoforge` instead of the gate.
- **The parked scenes are ported, and `common/src/testmod/legacy/` is gone.** Each family is a JUnit class
  under `bot/stagewright/scenes/`, run in `wd.scenes` (dedicated server) or `wd.clientScenes` (with a joined
  client), on the testmod kit in `bot/stagewright/kit`; the planner-only ones are JVM tests in `:common`. Each
  test pins the scene flag baseline itself. Three scenes once marked flaky passed in every run and are plain
  tests now.
- **The JavaScript validation scripts are StageWright script tests.** Each script under
  `stagewright/tests/validation/` is one test, run in the scenes `wd.validation` (dedicated server) and
  `wd.validationIntegrated` (integrated server); a failed check is reported by name and the checks after it
  still run, and the arena is seeded afresh before every script. The per-script check counts and the named
  skip are dropped: a script that fails to load or throws is reported anyway, and `42_combat`'s melee engage,
  skipped since the integrated world had no arena, now clears a pack on the seeded one. `wd.agentRpcSmoke`, `ValidationSuite`, `/worlddriver test [list|result]`,
  `-Dworlddriver.runValidation` and the api's `ScriptChecks` / `WorldDriver.scripts()` are gone;
  `09_events.js`, which tests the operator scripts' `ScriptEvents`, runs as a unit test.
- **`scripts/check_baseline_coverage.py` is gone.** It read setting defaults as literals and scene writes as
  `XConfig.field = value`, and neither shape exists any more: defaults come from the `*Settings` records and
  tests write settings by key through the kit's `Settings`. So it failed on settings the tests do restore, and its
  other two checks matched nothing. `GameTestBaselineManifestTest` still holds which settings the test baseline
  forces away from the shipped defaults, and why.
- **The lava escape reflex lets a bot handle lava on purpose.** It no longer walks the bot away while it holds
  an empty bucket aimed at a lava source in reach, or a lava bucket aimed at a block in reach. The flow off the
  source being scooped is itself what triggered it, so it turned the bot away mid-scoop and spoiled every cast
  of the portal test's mould. Standing in lava still triggers it.

## 2026-10-27

- **Builds are published as `0.1.0-alpha.<n>+1.21.1`, and a local build is `0.1.0-snapshot+1.21.1`.** The
  `build.<n>` and `build.local` forms were ordered three different ways by Gradle, Fabric and NeoForge;
  NeoForge put every `build.<n>` above the release, so StageWright's range refused WorldDriver `0.1.0`
  itself. StageWright pins and ranges follow: `stagewright_version` names an `alpha` build.

## 2026-10-26

- **`mc.world.snapshot` and `mc.world.restore` can now put a whole test plot back.** A snapshot takes a
  `dimension` (default the overworld) and restores into it, and with `entities: true` it also keeps the
  non-player entities in the box: a restore removes every one there and re-adds the kept ones with their
  own UUIDs, answering `entitiesRemoved` and `entitiesRestored`. A snapshot may hold 64³ cells; every
  other method that takes a box keeps 32768.
- **`player:<name>` names a roster bot on the server, not only a joined player.** A bot spawned with
  `mc.bot.roster` is registered under that ref, but its profile name is `agent-body-<N>`, so looking the
  name up in the player list found no one: `mc.debug.cells side: server` refused every such bot. The
  roster is asked first now, then the player list.
- **`mc.observe.container` and `mc.client.input.slotClick` take `bot: "player:<name>"`.** With it the menu
  open on a player of this server is read (a new `player` source: menu type, container id, state id, slots
  and the cursor stack) and clicked on the server as the client's click packet would, so a test can drive a
  bot's chest without a client. `bot` excludes `pos`, and for a click `returnTree` and `contextId`. A
  `slotClick` done reply's `contextId` is now absent when `bot` was given, since there is no screen.
- **`mc.system.waitTicks` says how the server's ticks went while it waited.** The reply gains `server`
  (`ticks`, `meanMs`, `medianMs`, `maxMs`): the work time of each server tick that ran meanwhile, timed as
  vanilla times them, without the wait for the next tick. It is absent when the game has no server of its
  own or no tick ran, so a performance test can sample a stretch of play without a new method.
- **WorldDriver ships its own relocated Rhino.** The KubeJS Rhino fork used to be nested as a mod, so the
  loader deduplicated it against KubeJS's copy and every mod shared one engine; in a modpack KubeJS's
  changes reached WorldDriver's scripts: replaced methods, a ten-million-instruction limit and Java
  arrays without `length`. The copy is now shaded under `net.magicterra.worlddriver.shadow.rhino`, with
  none of Rhino's mod metadata. Other mods can no longer borrow WorldDriver's Rhino in production, which
  is how StageWright's JS scenes found one: they need KubeJS or their own copy until StageWright's script
  engine is rewritten.
- **Every API family has a generated blocking caller.** Next to `XxxStubApi`, the annotation processor writes
  `XxxBlockingApi.of(registry)`: each method takes its parameters alone and answers the stage's result,
  waiting on the calling thread for at most `CallContext.SERVER_CAP_MS` and throwing the call's `ApiException`.

## 2026-10-25

- **One slow MCP call no longer holds every later one in `agent_channel_bridge.py`.** The bridge
  forwarded `tools/call` on its stdin loop, so a call that waited — a foreground `mc.wait.condition`
  for an enemy's death, say — held the attack sent after it, and with it every other request, until
  the wait's own timeout. A wait for something a later call causes could never succeed that way. Each
  call now runs on its own thread. The mod's transports were already concurrent.
- **The RPC and MCP servers answer even when building the answer fails.** A throw while encoding the
  reply was swallowed by the call's stage and nothing was written, so the caller waited out its own
  timeout; now it gets an `internal` error. This was how a jar republished under a running client
  showed: the first call failed with a class that would not load, the next ones never answered.
- **`route: "raw"` on `mc.client.input.click`, `typeText` and `key`.** The default routes hand input
  straight to the open screen, which skips the loaders' input and screen events, so an overlay that
  listens on those instead of being one of the screen's widgets — JEI's search box, its U and R keys —
  never heard a click, a character or a key, while `click` still answered `handled: true`. `raw` goes
  through vanilla's own mouse and keyboard handlers as a device event would. Nothing answers whether a
  raw input was taken, so `Clicked.handled` is now optional and absent on that route. The defaults are
  unchanged.
- **`mc.client.input.mouseMove` turns the mouse wheel.** `scroll` and `scrollX` are wheel notches,
  delivered through the handler GLFW's own scroll callback calls, so they scroll the screen under the
  cursor or, with none open, step the hotbar, after the player's sensitivity options. `x` and `y` are
  now optional: a scroll without them leaves the cursor where it is, since in the world a moved cursor
  turns the camera. An extension of `mouseMove` rather than a new method, to keep the tool list short.
- **A client joined to a remote server can read its own events.** `mc.observe.cursor` and
  `mc.observe.eventsSince` used to refuse with "not attached to a server" on any JVM without a server, so
  a client joined over the network could not read `player.hurt` or `route.blocked`, which it emits itself.
  They now need a server or the client half; only a JVM with neither still refuses.
- **`mc.debug.cells` reads a dedicated server's view of a joined player.** `side: server` with
  `bot: player:<name>` classifies the cells as this server sees that player; before, `side` was accepted
  for `self` only, which on a dedicated server names no one. `side: client` is still self's alone.
- **The `wd.client*` scenes run on the dedicated server with a client.** They drive the joined client
  through its own driver over RPC instead of needing it in the server's JVM, so they no longer skip
  there. The server run names the client's port file with `-Dworlddriver.test.clientRpcPortFile`.
- **One scene topology per loader.** The dedicated-server topology ran nothing the with-client one
  does not, and the integrated-server one existed for client scenes that now reach a joined client, so
  both are gone; `stagewrightDedicatedServerWithClient<Loader>` is the gate, and CI runs it under
  `xvfb-run`.

## 2026-10-20

- **Contracts are annotated records.** A method's parameters and result are plain Java records whose
  wire type is read off the declaration: `@Doc`, `@Default`, `@Range`, `@Pattern` and the rest, unions as
  sealed interfaces with `@Tag` and `@Variant`, cross-field rules as `SelfChecked.check`. The positional
  `ApiTypes.record` builders, `ApiField.field`, `taggedUnion`, `variant` and `withCheck` are gone, and the
  scalar factories are the schema package's own. The generated declarations are unchanged, except as noted
  below. The artifact generator moved into `:api`.
- **The setting keys are declared in one record per layer.** `api/methods/setting/` holds
  `BotSettings`, `ControlSettings` and the rest, one component per key with its type, prose and default;
  each config field starts from its record's `DEFAULTS`, so a default is written once. `SettingDefs` and
  `SettingDefaults` are gone. A read without keys, the schema and the manual now list the keys layer by
  layer instead of in the old hand-kept order.
- **A build verb's block description no longer leaks.** It was attached to the shared resource-id type,
  so every resource id in the schema carried it.
- **`maxMs` in `mc.debug.*` tops out at 2^62** instead of 2^62 − 1, a bound an annotation can state.
- **Java callers see a few records change.** `mc.observe.cursor` takes a `CursorParams` of its own, the
  client's look is a `ClientLook`, and the client's item rows hold `maxDamage`, `damage` and `durability`
  as components (a constructor still takes a `Wear`). The wire is unchanged.
- **Values on the wire are Gson trees.** `ApiType` reads and writes `JsonElement`, `ApiRegistry.dispatch`
  takes one and `route` takes a `JsonObject`, `JsonValue` wraps a Gson tree (`JsonValue.of(JsonElement)`,
  `json()`), and `ApiType.codec()` goes through `JsonOps`. The hand-rolled `JsonCodec` is gone: requests are
  parsed by Gson, which takes a repeated key as its last value and no longer refuses deep nesting, very long
  number tokens or non-standard string escapes. Both servers listen on the loopback address only, so those
  rules guarded against nothing. A number field whose value is whole is now written as Gson writes it
  (`2.0`, not `2`); integer fields are unchanged.
- **The `protocol` package is gone from the api.** The JSON-RPC frames and the request size limit moved
  to `:common`'s `rpc/`, next to the transports that use them; `invokeJson`, the script entry, moved from
  `ApiRegistry` to `script/ScriptCalls`. `ServerBusyException` is deleted: every refusal already threw
  `ApiException` with `server_busy`, whose code is still `-32005`.

## 2026-10-19

- **The api is a module of its own, published in both mappings.** `worlddriver-api` is now the `:api`
  module, which `:common` depends on and the loader jars bundle. Like the other modules it is published
  as an intermediary jar (Fabric with Loom, `modCompileOnly`) and a `:dev` jar in Mojang names (NeoForge,
  plain compiles), with sources; the generated d.ts, schemas and reference moved out of the jar into an
  `artifacts` zip beside it. A build that compiled against `worlddriver-common:dev` also needs
  `worlddriver-api:dev`.
- **`mc.debug.replay` replays on a server-side bot, and a dedicated server records path archives.**
  `bot` names who replays (default `self`); a server bot is put at the recorded start without a
  teleport packet and runs on the server thread. The path chart and archive recorders are now
  installed wherever the debug methods are, so `pathArchive` writes archives on a dedicated server too.
- **`mc.debug.body` reads self, and which cells stop a rise.** With `bot: 'self'` it reads the client's
  own body over the client's world, on the client thread. `rise` asks which cells stop the bot's box
  from rising that many blocks (`riseBlockers`, lowest first), and the blast reading names the radius
  its stands were surveyed within.
- **A server-side bot can walk a plan the caller gives.** `mc.debug.walkPlan` (hidden) takes the nodes
  and their moves, an optional goal (default: the last node), the foot it starts from (default: the
  first node) and a route profile. `mode: 'replay'` walks it verbatim, with no repath; `'follow'`
  adopts it as a live goto would, recovery on, and `goalReached: false` lets the navigator replace a
  best-effort plan with its own continuation. Read the walk back with `mc.debug.navigator`.
- **`mc.debug.cells` reads self too.** With `bot: 'self'` it classifies the cells as a search self
  starts now would, from the client's own view on the client thread; `side: 'server'` asks the same
  of the owner's server-side player instead, so the two can be compared. Each cell also reports
  `breakCost`, absent when the cell cannot be broken.
- **`mc.observe.threats` reads a driven mob's scan too.** `bot` may name a mob bot (`mob:<name>` or an
  adopted `entity:<uuid>`), not only a server player bot; the answer is that mob's own scan, which
  counts a mob only when it targets this one.
- **`mc.debug.navigator` says when the bot last jumped.** New counter `lastJumpTick`: the game time
  vanilla's jump gate last let a press through, or -1 for a body that has never jumped or is not a
  joined player. It tells a jump that hit a ceiling from one that never fired.
- **`mc.debug.navigator` says how the last walk ended and what stands on the plan's cells.** Two new
  traces: `walkResult` (status, end reason, whether the goal was reached, distance left, whether the
  goal was moved to a standable cell, and why it fell short) once a walk has ended, until the next
  goal clears it, and `planCellAudit`, the blocks at each plan node's feet, head and floor as the
  world has them now.
  They also answer for a task that walks without being a goto, such as `mc.bot.mine`.
- **`mc.debug.cells` says whether a head in the cell suffocates.** Each cell also answers
  `suffocates`, the test the anti-suffocation reflex uses to pick the block it breaks: true for an
  ordinary solid block, false for water and air.
- **Code in the same game can run a directory of scripts and read their checks.**
  `WorldDriver.scripts().run(dir)` runs each script once through a fresh script engine bound to the
  live RPC and MCP servers, as user scripts are, and answers every check their `Test` helper made:
  name, pass or fail, time, and the failure's message.
- **`mc.debug.cells` says what a block is worth as something to place.** Each cell also answers
  `buildBlock` (the block there may be placed as footing), `valuable` (a gathered resource the bot
  never spends as filler) and `throwaway` (its item is filler the bot spends first).
- **`TestContent` moved to `api/game`.** The construction-time service test content implements is
  `net.magicterra.worlddriver.api.game.TestContent` now, and its service file is named after it.
- **`faithfulBreak` is a setting.** Digging at the real speed for the tool on a server bot, instead
  of in one tick, used to be a field only code in the same JVM could flip; it is now
  `mc.bot.setting` key `faithfulBreak`, saved and restored with the others.
- **Routes can keep off ledges and out of a list of cells.** `route.ledge {minDrop, penalty}` charges
  every cell beside a drop deeper than `minDrop` (or a hazard at any depth), for a walk that could
  survive the lip but should not risk it. `route.regions` takes `shape: 'cells'` with up to 4096
  cells, avoided or forbidden one by one, for a rim no box or sphere fits.
- **A tower already at its height is done, not refused.** `mc.bot.construct` with a `targetY` at or
  below the feet used to answer `invalid_world_target`; it now succeeds at once with nothing placed.
  `fromBag` lets a tower with a named `block` fetch it from the backpack as well as the hotbar.
- **`mc.bot.mine` breaks one named cell with `pos`.** Instead of `blocks` to look for, `pos` walks the
  bot within reach unless it is there already and holds the dig on that cell with the best tool;
  it fails when the walk ends out of reach or the block has not given after ten seconds, and
  collects nothing. The result echoes `pos`.
- **Server bots answer what only self used to.** `mc.bot.goto` with `plan: 'preview'` and `planId`
  works for a named server bot, whose brain keeps its previews as the client's keeps self's (a
  waypoint target and `plan: 'score'` stay self's). `mc.bot.status` carries `reflexes` (chains,
  clutch, last search, combat tally) for a server bot. `mc.observe.threats` takes `bot` and answers
  that player bot's own threat scan. `mc.recipe.resolve` and `mc.plan.acquire` take `bot`, whose bag
  and nearby stations they plan against instead of the first player's.
- **A server-side bot's insides can be read through `mc.debug`.** `mc.debug.navigator` answers the plan
  cursor, the last search and every navigator tally, telemetry counter and trace by name, for the
  running task or the last one a caller started; `mc.debug.body` the footing, the hands, the world
  view's dimension and, on request, reach and blast safety; `mc.debug.cells` how the planner's view
  classifies cells, and the pose facts of a node. They are hidden from tool lists. The `mc.debug`
  batch is now published on a dedicated server too; `replay` still reads the client's world.
  `mc.debug.navigator` also reads self's navigator, on the client.
- **`mc.debug.plan` plans for a server bot and takes any goto target.** `goal: {x, z}` became
  `target`, the same union `mc.bot.goto` takes; `bot` names a server bot to plan for in the server's
  world with its own bag; `route` plans as `mc.bot.goto` would with that route; `maxNodes` and
  `maxMs` set the budget for this call. A single plan also answers `edges`, the move, cost, digs and
  placements entering each node. The reply no longer echoes `goal`.
- **`mc.debug.plan` says what the route's conditions did.** Each edge carries `taxes`, what every
  cost modifier added to it; `conditions` holds their totals over the path, `prunedBy` (edges each
  hard constraint refused), `blockedBy` (the route's own constraint that refused the most),
  `sightBudgetExhausted` and `snapshotTruncated`. The probe now gathers nearby entities as the
  bot's own searches do, so a route's mob and sight conditions see the mobs.
- **Three settings accept wider values.** `pathfinder.sliceMs` and `pathfinder.idleSliceMs` may be
  0, `navigator.repathEveryTicks` goes up to 1000000, so a trip can keep its first route, and
  `pathfinder.maxNodes` goes down to 100. The scenes set these through the settings checks now and
  needed them.
- **The API is published on its own.** `net.magicterra:worlddriver-api` holds only the `api` and
  `protocol` classes and the generated declarations and schemas, so another mod compiles against
  the contracts without the rest of the driver; `check` fails if a class in it reaches outside.
- **Code in the game finds the driver through `api/game/WorldDriver`.** `registry()`, `host()`,
  `rpcPort()` and `mcpPort()` moved there from `WorldDriverCommon`, which no longer has them, and
  `whenReady` runs a callback once the driver is up, for a mod whose setup runs before it.
- **Another mod can add a body task.** `BodyTasks.register("<modid>.<verb>", …)` in `api/game`
  publishes a method that starts the mod's own `TaskStep` on a bot and answers as the `mc.bot.*`
  tasks do: accepted as an action, superseded by the next task, cancellable, and read back through
  `mc.wait.result`, whose result union now grows with each registered task. `docs/dev/java-api.md`
  shows how.
- **Bots can be spawned, adopted and removed through the API.** `mc.bot.roster` with `op: 'spawn'`
  joins a server-side player as `player:<name>`, `adopt` takes a mob over by its `entityId`, and
  `remove` lets a bot go, which used to need the `/worlddriver` commands. The commands now go
  through the same code. An unknown bot in `mc.bot.status` and `mc.bot.cancel` now carries
  `unready: unknown_bot`, as it does in the task verbs.
- **Another mod can register how to drive a mob of its own.** `EntityDrivers.register(type, …)` in
  `api/game` takes an `EntityDriver` that turns the bot's per-tick input into the creature's motion,
  for a mob whose own movement ignores input and used to fail every goto as `unresponsive`. A driver
  may also bring a `Mover`, which then takes a goto to a cell whole and reports `travel: mover`.
  `docs/dev/java-api.md` shows how.
- **Several free-text fields are closed word lists now.** `mc.bot.cancel`'s `process` accepts only
  `all`, a process kind or a chain name (`ProcessName` in the declarations), so a misspelled name is
  refused instead of cancelling nothing. A `bot_unavailable` refusal carries `unready` (`dead`,
  `paused`, `loading`, `unknown_bot`, …) when the driver can tell what stops the bot, so a program
  no longer has to read `message`. `mc.bot.status`'s `clutch` is one of `idle`, `lip`, `falling`.
  `mc.debug.pathChart`'s `outcome` is lower-case (`running`, `success`, `no_path`, …) where it was
  upper-case. The `goal` texts in the status and goto replies are described as display-only.
- **A saved settings file that names no setting says so.** `worlddriver_bot.properties` lines whose
  key is no longer a setting, such as a `walker…` name from before the rename, used to be skipped in
  silence; the load now logs one warning listing them.
- **Each setting answers to one name, and the schema states its default.** A setting with a dotted
  wire name used to answer to its field's name as well, so `pathfinder.maxNodes` could also be
  written as `pathfinderMaxNodes`; only the wire name is accepted now, and a read without `keys`
  no longer lists the field names. The 21 dropped names are the fields `SettingsRegistry.HAND`
  binds under another key (`navigatorRepathEveryTicks`, `dangerPenaltyPerCell`, `riskBiasScale`,
  `axisHeight`, …). Each key's schema now carries `default`, read from the field the build ships,
  and the descriptions no longer state defaults, which is how many of them once drifted from the
  code.
- **Every event type the driver emits has a declared payload, and three payloads changed shape.**
  `chat.message` was one `"name: text"` string and is now `{player, text}`; `block.fill` was
  `"type@from->to"` and is now `{block, from, to}`; `world.restore` was `"id@N blocks"` and is now
  `{id, cells}`. `screen.autoClosed`'s `blockedTicks` is an integer. The types and shapes are in the
  generated `events.json`, the API reference and `WorldDriver.Events` in the declarations. An event
  whose text a player typed or a server sent (`chat.message`, `client.message`, `client.actionBar`,
  `client.title`) carries `untrusted: true`, and the channel bridge marks it from that instead of
  from the type's name. `mc.events` may still emit any type, but one of the driver's own types must
  carry that type's payload, and a watcher's `emitAs` may not name a built-in type other than
  `condition.met`. A `setblock` through `mc.action.runCommand` reports the block's full id
  (`minecraft:stone`) where it used to echo the command's text (`stone`).
- **The walker is now the navigator, everywhere its name shows.** Every `walker…` setting is now
  `navigator…` (`walkerDebug` is `navigatorDebug`, `walker.repathEveryTicks` is
  `navigator.repathEveryTicks`), and the old names are not accepted. A saved
  `worlddriver_bot.properties` that sets one of the old names needs the new name instead. The
  game log's `[walker]` lines are `[navigator]` lines, the Gradle property `-PwalkerDebug` is
  `-PnavigatorDebug`, and the scenes `wd.walkerTerminalReportMatrix` and
  `wd.serverWalkerDeepslateNoTool` are `wd.navigatorTerminalReportMatrix` and
  `wd.serverNavigatorDeepslateNoTool`. The class was renamed because it no longer only walks: it
  searches, digs, builds, and hands a swimming or flying body to another way of moving.
- **No tool reads the game log any more.** The replay-corpus harness (`scripts/pmcs/`), the
  single-replay tracker, `forensic.py`, `accept_cycle.py`, `wjourney.py` and the check that pinned
  the `[navigator]` and `[expect]` line formats for them are deleted. Each recovered bot state by
  matching those lines, so any change to a log line could silently empty its results; a program
  that needs the bot's state reads it through the API, and the log lines are free to change.

## 2026-10-18

- **The `walkerStickyDig` setting is gone.** It switched on an older dig hold that took over the
  whole tick, off by default and replaced long ago by `walkerDigAimPriority`, which stays.
- **`mc.bot.status` reports the bot's own last search in `lastPath`.** It used to be the last
  search any bot in the game had finished, so with a client bot and a server bot both walking, each
  could show the other's. The walker counters the test scenes read are kept per player the same way.
- **One bot's escalated search no longer reaches other searches.** A walker stuck behind a steep
  barrier widens its own searches for a while; it also used to switch on the same widening for
  every search started without a bot, such as a route preview, until it lapsed.
- **A walk now ends as reached, gave up or failed.** A walk that stopped short of its goal (a
  give-up after churning, at a chunk frontier, or at the end of a best-effort route) used to end
  the same way as one that arrived, and each caller had to test the goal again to tell them apart.
  `/worlddriver server status` prints `status=` instead of `step=`, with `MOVING`,
  `REACHED`, `GAVE_UP` or `FAILED`, and a bare goto that fails now says why.
- **A replayed route that cannot go on ends the replay.** When a replay's route was refused at the
  start, or the walker threw it away mid-way (a stalled pillar, a dig that would drown the bot, a
  pin at a lip), the bot used to stand still until the caller's time ran out. A replay never plans a
  new route, so it now ends there as gave up, and the reason names what dropped the route.
- **A refused search result is no longer treated as adopted.** When a fresh route turned out not to
  start near the bot, the walker kept the old route as before, but also widened its next searches as
  if it had committed to the refused one; and a stop-gap route refused while the bot had none could
  crash the tick. Refusals are now counted in the walker's tallies and the first few are logged.
- **A walk replans as soon as a block on its route ahead changes.** When something is built across
  the route, a bridge ahead is broken or a door shuts, the walker used to find out only on reaching
  it. It now hears about the change, as vanilla mob navigation does, and plans again from where it
  stands. Changes within the bot's own reach are left alone, since those are usually the bot's own
  digging and building. Such replans are counted in the walker's tallies as `blockReplans`.
- **The tick that ends a walk no longer raises an edge pin.** The walker's last-word guards against
  stepping off a lethal edge (sneak held, jump cancelled) also ran on the tick that reported arrival
  or failure. The caller stops ticking the walker there, so a pin raised on that tick stayed held
  with nothing left to release it. They now run only on ticks that keep walking, and the final tick
  lets go of a pin still held.
- **A bot no longer drifts off its heading while it aims a dig.** The walker worked out which way
  to push, then turned the head toward the next block to dig in the same tick, and the push turned
  with the head. A tick's movement is now held until the tick is decided and then given along the
  bearing it was meant for, whichever way the head ended up facing. The cross-country route times the same
  before and after (median 156 s against 157 s over six runs each, every run starting from the same
  untouched world).
- **A bot digging itself out of deep water is no longer given up on for searching too often.** A
  walk that keeps searching without getting closer is ended, except while the bot is digging, when
  standing still is expected. For the dig a bot does to climb out of deep water that exception never
  applied: the walker forgot the dig before it asked. The same mistake kept an optional fallback,
  pillaring up when no dig is swinging, from ever seeing a dig.

## 2026-10-17

- **At most 32 scripts run at once.** `mc.script.eval`, `mc.skill` and `mc.bot.playbook` past that
  are refused as `server_busy` before they start, instead of each opening one more thread for as
  long as it runs; a slot comes back when a script ends or is stopped.
- **A key click, a keybind click and a screenshot no longer hold a thread while they wait**
  for the client's next tick or its next frame, and neither do `mc.wait.worldReady` between probes
  or `mc.debug.replay` while the blocks are restored. A screenshot's image is now encoded off the
  client thread, so a large capture no longer costs the game a frame. Replies are unchanged.
- **Breaking: `mc.client.screen.tree` nodes no longer have an `id`, and `parent` is now the holder's
  `ref`.** The `id` was only a node's place in `nodes`, which the list order already gives. A
  `ContainerSlots` node now has a `ref` too, so every node has one. An object a mod lists under two
  holders appears once, under the first.
- **`mc.client.input.click` can name its target by `ref`.** Every node of `mc.client.screen.tree`
  now has a `ref` that stays the same across reads for as long as that widget, list row or slot
  exists, and is never handed to another. A click by `ref` aims at the centre of where the widget is
  at the moment of the click, so one that moved since the read is still hit. A ref whose widget is
  gone, hidden or scrolled out of view is refused as `no_target` instead of clicking whatever is now
  at that spot. Coordinates still work; `x` and `y` are now optional, and a click takes one or the
  other.
- **New parameter `returnTree`** on `click`, `slotClick`, `key` and `keybind`. The reply then says
  `treeChanged`, and when it is true carries the screen's tree as it was right after the input. A
  screen the server opens in reply, and the items it puts in a container afterwards, are not in it.

## 2026-10-16

- **Breaking: the parameter that names which bot a verb drives is now `bot`, not `body`.** Every
  wire name that meant "the addressed bot" changed with it, and the old names are gone, not aliased:
  a request that still sends `body` is rejected as an unknown field.
  - The parameter on `goto`, `cancel`, `status`, every process verb and the hand verbs: `body` → `bot`.
  - An action's snapshot: `body` → `bot`. `mc.bot.status`: `bodies` → `bots`, and `status.body` → `status.bot`.
  - Refusal reason `body_unavailable` → `bot_unavailable`; cancel reason `body_removed` → `bot_removed`;
    the readiness reason `unknown_body` → `unknown_bot`.
  - The reference may now also be `mob:<name>` or `entity:<uuid>`. The TypeScript alias is `BotRef`.
  - Java: `Responses.BODY_REF` is `BOT_REF`, `BodyStatus` and `BodySummary` are `BotStatus` and
    `BotSummary`, `BotApi.bodyStatus()` is `botStatus()`, and `ActionRegistry.cancelBody` is `cancelBot`.
- **Any vanilla mob can be driven as a bot.** An order that names a loaded mob as `entity:<uuid>`
  takes it over under that id, and `/worlddriver mob <entity> <name>` takes it over as `mob:<name>`.
  Taken over, the mob's own behaviour is off, it stops despawning, and it runs the bot's reflexes,
  idle or not, until `/worlddriver mob release <bot>` hands it back or the entity is gone. It walks,
  swims and climbs at the pace it chases at in vanilla, never plans a parkour gap, and moves one tick
  after an order. It has no hands: `mine`, `clearArea`, the build verbs and the hand verbs are refused
  as `unsupported_capability`. No new method was added; the `bot` parameter reaches it. It steps out
  of cactus and away from lava like a player, and treats as a threat only a mob that is hunting it
  or has just hit it; auto-fight and the dusk shelter leave it alone.
- **Water mobs can be driven too.** A fish, dolphin, guardian, squid or tadpole swims in three
  dimensions, diving under what is in its way, and never plans a step out of the water: an order to a
  place on land fails as `no route closer to the goal through water`, and one that leaves it out of the
  water for two seconds fails as `out of water`. An axolotl, turtle, frog or drowned walks and swims.
  How a mob moves is read from its navigation, so a modded mob that reuses a vanilla navigation is
  treated the same way.
- **Flying mobs can be driven too.** A parrot, bee, allay, bat, vex, phantom, blaze or ghast flies in
  three dimensions through air only, up over what is in its way and down to a goal on the ground; a
  parrot, a bee, an allay or a blaze never lands to walk. It moves at about its own pace, slower where
  its own is too fast to follow a path (a vex, a phantom), and while it has no order it holds its spot
  in the air until it is released. A flyer that ends up in water for two seconds fails as `fell into
  water`. A mob that only swims or flies is now planned with its whole body, so a ghast or an elder
  guardian is never sent through a hole it does not fit. A wither and an ender dragon are refused: a
  wither's other heads shoot and it breaks blocks by itself, and an ender dragon never runs the step
  the input goes through.
- **A mob that does not respond to input ends its order as `unresponsive`** after two seconds of held
  input that moved it nowhere and was not blocked by a wall, instead of running to the caller's
  deadline. A mod's mob that moves by code of its own is the usual case.
- **New setting `undrivableMobs`:** entity type ids, such as `minecraft:wolf`, that orders and
  `/worlddriver mob` refuse to take over. A mob with no AI is always refused, since it never runs the
  step the input goes through.
- **A server bot now has the same reflexes as the client's bot, switched on by the same settings.**
  Each `/worlddriver server` bot runs its own `BotBrain`, the decision stack the client's bot runs:
  eating, healing, shield, totem, gear and tool choice, swimming up, the water-bucket clutch, breaking
  out of a block that buries its head, stepping out of cactus and away from lava, and the survival and
  combat chains that interrupt its task. Before, a server bot only ran the task it was given.
- **An idle server bot keeps living until it is removed.** Once its task ended, a server bot used to
  stop dead: no physics, wherever it was, in mid-air too, with its keys still held until the next task.
  It now falls, floats and reacts like any player, and lets go of the keys it pressed when a task ends,
  as the client's bot does. A scene that relied on the old freeze to finish a jump onto a ledge now runs
  on the walker setting the product ships with, which holds the last step until the bot is standing.
- **The server's bot list drops a bot whose player is gone or whose tick throws,** and its count of
  active bots counts the ones with a task, not every registered one. An action running on a bot whose
  player is gone ends as `bot_removed`, where it used to stay running until the caller's deadline.
- **On the client, `threat.appeared` now comes before `player.hurt` in the same tick.** The threat scan
  moved into the bot's own tick, which runs before the hurt detector. Server bots do not publish these
  events yet: the event stream has no field saying which bot an event belongs to.
- **Java callers:** `BotApiImpl` is split into `BotBrain` (the per-bot stack, in `bot/`) and
  `ClientBot` (the client's half, in `application/client/`). `ClientEventDetector`,
  `InteractionCommands` and `AutoRespawn` moved to `application/client/`, `ReplayInstaller` to
  `debug/`. `ClientThreatScanner` is replaced by one `ThreatWatch` per bot.

## 2026-10-15

- **The mod's internals are re-layered; code built against the old names must be rebuilt.** Nothing on
  the wire changed: every method, parameter, reply and generated file is the same, except that the
  settings in the generated reference are now grouped by the layer that reads them. What moved is the
  Java surface other mods link against:
  - `bot/` is a stack — `arbitration/`, `behavior/`, `control/`, `planning/`, `rules/`, `world/`, each
    using only the ones after it — over a `game/` layer that every caller shares: `observe/` reads,
    `edit/` writes as an operator (fills, snapshots, commands), `body/` drives one entity, `ui/` holds
    what the client's screens and input share. `docs/dev/bot-layering.md` has the table, and
    `scripts/check_architecture.py` enforces it.
  - `BotConfig` is split into one settings class per layer (`GameConfig`, `WorldConfig`, `RulesConfig`,
    `PlanningConfig`, `ControlConfig`, `BehaviorConfig`, `ArbitrationConfig`); `BotConfig` keeps the
    facade's own and still lists, saves and pins them all. Setting names are unchanged, and an
    existing settings file loads as before. `SettingsRegistry` and `SettingsDocs` moved to `config/`.
  - A body's optional parts are one interface each: `Hands` became `Equipment`, `Attack` and
    `BlockInteraction`; `Containers` became `Menus`; `Bag` is new. `BodyCapabilities` is replaced by
    `Locomotion`, read off the entity's attributes, and each move names the way of moving it belongs
    to, so the pathfinder merges the move lists of the modes the entity has (`MoveCatalog`).
  - The addressable server bot is one type, `Bot`, which was `BodyHost` plus `BodyDriver`.
    `ServerWorldDriver` and `ServerBodyHost` became `PlayerBot`; `BodyRegistry` is `BotRegistry`,
    `ServerAvatarManager` is `BotTicker`, `ServerAvatarCommand` is `BotCommand`, `BodyReady` is
    `Readiness`, and `JoinedPlayerBodies` with `ServerAvatarBodies` is `JoinedPlayers`.

## 2026-10-11

- **A typed call no longer has to name a `CallContext`.** `XxxApi.of(registry)` now answers the
  generated `XxxStubApi`, which adds to each method an overload without the context:
  `QueryApi.of(registry).query(q)`. Leaving it out calls with `CallContext.standalone()`, made fresh
  for each call, which is what almost every caller passed by hand. The two-argument form remains for
  a call that belongs to another one. Code that stored the caller as `XxxApi` still compiles but sees
  only the two-argument methods; declare it as `XxxStubApi` or `var`. See `docs/dev/java-api.md`.

## 2026-10-08

- **The Java API is reorganised; code built against the old names must be rebuilt.** Nothing on the
  wire changed: every method name, parameter, reply and generated TypeScript file is byte-identical.
  What moved is the Java surface other mods link against:
  - `api/contract` is now `api/schema`, and `ApiTypes` holds only the factories; each type it builds
    has its own file.
  - The runtime is split by purpose: `api/registry` (the registry, batches, handlers, `@Spec`, the
    event feed), `api/call` (what one call carries: `CallContext`, `RunContext`, cancellation, timers,
    wait permits) and `api/thread` (the game-thread hops and the server-thread guard).
  - `DriverApi` is gone. Its calls (`route`, `dispatch`, `invokeJson`, `await`, `methods`, `spec`)
    are on `ApiRegistry`, reached through `WorldDriverCommon.registry()`. The hooks the loaders and
    event sources drive (attaching a server, emitting an event) are on `DriverHost`, reached through
    `WorldDriverCommon.host()`.
  - Event listeners receive the event as the wire sees it (`EventContracts.Event`), and register
    through `EventFeed`.
  - The method contracts live in one package per family under `api/methods`, each next to its
    interface; the interfaces end in `Api` (`SettingsApi`, `BotTaskApi`, …), the annotation on their
    methods is `@Spec`, and the implementations end in `Service`.

  The layers and what each may depend on are in `docs/dev/api-layers.md`; `scripts/check_architecture.py`
  enforces them.

## 2026-10-07

- **Java code calls methods through typed interfaces.** An interface such as `SettingsApi` gives each
  method a Java name, with the contract's records as parameters and result; an annotation processor
  checks it against the method's spec while `:common` compiles and generates its caller and registry
  entries, so a mismatch fails the build rather than the game. The caller goes through the registry
  like any request: the same parameter checks and the same handler. It answers a stage and never
  holds its thread, so like `dispatch` it may be made on a game thread, and a hop to the other game
  thread is queued rather than refused; only waiting on the stage there is wrong. Every reply union
  is sealed, and the common requests have parameter factories. See `docs/dev/java-api.md`.
- **A parameter built in Java with an unknown settings key is refused by name.** It is
  `invalid_params` with an `unknown_field` issue at `/values/<key>`, as the same request over the
  wire is; before, the typed path failed while encoding it, as `capability_unavailable`.
- **The JSON writer takes only value trees.** It used to encode any object it was handed: records by
  their components, enums by name, arrays, public fields, `BlockPos` through an adapter. A domain
  value reached the wire in whatever shape reflection gave it, outside any contract. Now a value goes
  out through its contract or as a tree its owner built, and anything else is an error at the call
  that produced it. NaN and Infinity are refused too; they used to be written as `null`, which hid
  whatever computed them. An event's payload is a JSON value from the moment it is emitted.
- **JSON is read and written by Gson's streaming reader and writer** instead of a hand-written codec,
  with the same strictness: repeated keys, unescaped control characters and undefined escapes are
  refused, numbers keep every digit, nesting stops at 64. A number token Gson cannot lex (over 1024
  characters, or an integer of 66+ digits it misreads as a leading zero) is now a parse error rather
  than an invalid value at its own path; no field holds a number that long either way.
- **An id nothing is registered under is refused, not read as air.** The block and item registries
  answer air for an unknown id, so `mc.hand.holdItem` with a typo went looking for air, and a replay
  archive naming a block this game lacks restored air over the terrain. The first is now
  `invalid_params` at `/item`, the second an unreadable archive.
- **`mc.bot.holdItem` with `minecraft:air` empties the hand, on every body.** It selects an empty
  hotbar slot and is refused, in the same words everywhere, when there is none. The client used to
  refuse air as "not in the inventory" while a server body moved whatever it held into the bag.
- **Every `mc.client.*` read and write hops to the client thread the way the bot's verbs do**: within
  8 seconds (`-Dworlddriver.clientThreadTimeoutMs`), and a task that missed its turn is withdrawn
  and reported as safe to retry, or as already running, instead of a bare error after 30 seconds
  with the task still queued. `mc.client.chat.send` with `awaitReplyMs` polls the chat log without
  holding a thread or a wait slot, and stops at the caller's deadline.
- **`follow` and a route's `leash.entity` read an entity selector the way `sight.of` does**: a bare
  type such as `zombie` now matches `minecraft:zombie`, not only an entity named "zombie". Digits
  past the int range name no entity rather than failing the lookup.
- **A server body pulls an item up from the bag into an empty hotbar slot first**, as the client
  always has, instead of displacing what it held; only a full hotbar swaps into the held slot.
- **goto, clearArea and construct share one `Direction` type** (the TypeScript `GotoDirection` is now
  `Direction`) and one rule for which way a turning word points. goto's `direction` target still
  follows the body's exact heading; a heading, a tunnel and a bridge snap to the nearest compass
  direction.

## 2026-10-06

- **Every method is a typed contract, and every caller sees the same one.** Each method's params and
  reply are declared once, as Java records with their wire types, in a method registry; MCP
  `tools/list`, the WebSocket RPC, the script wrappers, a generated `driver-api.d.ts`, JSON Schemas
  and the reference all come from those declarations. The hand-written MCP catalog, the untyped
  route table, `addRoute`, `ToolCatalog.registerVerb`/`registerExtra` and the separate parameter
  validator are gone. A mod adds methods by publishing an `ApiBatch` under its own id
  (`<modid>.<verb>`); `mc.*` stays the driver's and `mc.test.*` StageWright's, which now publishes
  its harness verbs as one hidden typed batch. A batch published after an MCP session started is
  announced with `notifications/tools/list_changed`.
- **Params are decoded strictly.** An unknown field, a wrong type, a value out of range or a
  duplicate JSON key is refused before anything runs, as `invalid_params` with one issue per problem:
  `{path, code, message}`, `path` a JSON Pointer such as `/target/pos/x`. Nothing is coerced or
  dropped silently any more.
- **Errors are JSON-RPC error objects.** `{code, message, data}`, where `data` carries the API code
  (`invalid_params`, `method_not_found`, `capability_unavailable`, `server_busy`, `action_not_found`,
  `context_changed`, `not_executed`, `outcome_unknown`, `internal_error`), the issues, and whether the
  call may have taken effect. The old string errors and `{ok:false}` replies are gone; a bot verb whose
  body cannot act answers `{outcome:"refused", reason, message}` rather than failing.
- **Bot tasks are actions.** A body-task verb answers `{actionId, state}` at once (or after `awaitMs`,
  default 0) and the action ends `succeeded`, `failed`, `cancelled` or `superseded`, read with
  `mc.wait.result{kind:"action"}` or cancelled with `mc.bot.cancel`. Every executor writes the ending,
  including a world closing, a body leaving, a test reset and a dropped connection.
- **Script runs own their actions.** `mc.script.eval`, skills and playbooks each run as one run whose
  actions are refused to anyone else and cancelled when the run stops. A timed-out script is stopped,
  and encoding its result has its own budget. A script calls the same methods with the same params as
  any other caller: the prelude's helpers that reshaped params (`Driver.bot.patchSettings`,
  `readSettings`, `pause`, the waypoint and auto-toggle shortcuts, `Driver.observe.area`,
  `Driver.action.placeBlock`, `Driver.client.screen.openInventory`) are gone.
- **Replies changed shape across the surface**, now that each is declared:
  - The event stream:
    - Event seqs and cursors are decimal strings, since a 64-bit seq does not survive a JavaScript number.
    - `eventsSince` answers `{events, cursor}`.
    - Waits are tagged on `outcome`.
    - `wait.condition` and `events` watches accept only pollable targets.
  - `observe.player` answers `{player?}`, grouped into `body`, `vitals`, `equipment` and `inventory`.
  - `mc.query` answers `{q, blocks|entities}`.
  - `observe.boss` answers `{crystals, boss?}`, the boss tagged on `type`.
  - The world and recipe writes lost `ok`.
  - Settings are read and written through `mc.bot.setting{op:"read"|"patch"|"apply"}`. `read` and
    `patch` carry one `values` object, `{autoEat: true, …}`, each member typed by its key, and a bad
    value is reported at `/values/<key>`. `apply` takes `{control, value}`.
  - Client screen writes:
    - They answer `{outcome:"done", …, contextId}` and take a `contextId` back, refused with `context_changed` when the screen changed in between.
    - `screen.tree` is a flat node list.
  - Output never carries JSON `null`: an absent value is an omitted field. The reference in
    `.agents/skills/worlddriver-rpc/references/methods.md` lists every shape.
- **Only the local player is `self`, and only MCP 2025-06-18 is served.**

## 2026-10-03

- **The route contract and its implementation have separate packages.** `api/DriverApi` remains
  the validated entry point; `application/DriverApplication` assembles world, bot and recipe
  handlers. Shared JSON, request limits and busy errors live in a pure-JDK `protocol` package.
  Debug tool registration moves to `integration/debug`, while recorders and analysis remain with
  bot debug code. Internal Java packages move without forwarding aliases.
- **Core behaviour receives its event emitter rather than looking up the global API.** Intent
  processes and the dusk scheduler use injected `RouteEvents.Emitter` services. Wire conversion
  normalizes coordinates and nested events before each transport encodes them.
- **Extension registration follows the current API instance.** Paired tool schemas are keyed by
  method name and invalidate catalog caches instead of accumulating suppliers across repeated
  registrations. Source and jar checks enforce production/test and transport/application
  boundaries; WorldDriver production artifacts still contain no StageWright classes.
- **Candidate pairs can be checked before publication.** PR CI builds the StageWright branch with
  the same name when it exists, pins its discovered commit, and uses that candidate for the
  NeoForge dedicated-server scene gate. Other builds retain their configured published dependency.
  Both candidates passed six Fabric/NeoForge runtime topologies, scene coverage and 32 external
  contract tests locally; optional vine climbing and sealed-shelter failures remain.
- **Forensic log parsing accepts both loader timestamp formats.** Date and millisecond prefixes
  in NeoForge logs no longer hide walker, key and expectation records; time windows still compare
  hours, minutes and seconds. The producer log format is unchanged.
- **Scripts can name the Java class of an object they hold.** This Rhino never exposes the
  methods only `java.lang.Object` declares, so `obj.getClass()` is undefined in every script.
  The prelude now has `javaClassName(v)`, which returns the class name as a string, or null for
  a JS value. A Minecraft class's name is the loader's runtime one, an intermediary name such as
  `net.minecraft.class_1657` in a Fabric production game.
- **A bot joins on NeoForge alongside a mod that sends its own payload at login.** NeoForge
  refuses a mod's payload on a channel the client did not negotiate, and a bot has no client to
  negotiate one, so with a mod such as L2Core (Youkai's Homecoming) installed every bot creation
  threw `Payload <id> may not be sent to the client!`. A bot's connection already threw every
  packet away; its custom payloads are now dropped before NeoForge's check, on both loaders. The
  bot still claims no mod channels, so a mod that checks for its channel before sending sends a
  bot nothing, as before.
- **Mining, and going to a block, stop scanning once they find the nearest usable block.** The
  candidate offsets are already ordered by distance, so the full scan after finding one only
  read the rest of the world for nothing: up to 50,000 cells after every break while mining, up
  to 200,000 for a goto to a block. When no block in range is usable the scan still runs to its
  end, since only then is that known.

## 2026-09-30

- **A walking bot stops brushing the steps beside its path and jumps lone steps cleanly.** Two
  changes to how it walks over uneven ground. On a level stretch, a raised block beside the path used
  to count as a step the bot would jump, so the heading was allowed to run straight into it; nothing
  jumps a block that is not on the path, and the bot rubbed its side along it, on the cross-country course at
  1536,72,-198, 1560,65,-127 and 1445,69,-330 every run. Now only the block the path itself climbs next counts as a
  step there, set by `walkerAvoidLoneRisers`; when the path climbs within its next two nodes every step
  still counts, because walking round the cliff staircase's side steps cost 2 s a run, and that leaves
  1526,74,-223 and 1544,72,-163 just before a climb still rubbed. Separately, the early jump at a lone step
  was timed to leave no room at all, and a launch 0.75 of a block from the step that travels 0.75 in
  its first two airborne ticks touched the step's face; it now keeps a tenth of a block in hand,
  `walkerRiserLeadMargin`. Over six cross-country runs alternating both on and off in one client, step contacts
  went from 86 to 76 a run, rubbing along a raised block from 14 to 9, late jumps at a lone step from
  10 to 5, leaf contacts from about 2 to none, the birches at 1481,65,-283 and 1488,66,-275 stopped,
  and the mean time was 138.5 s against 140.0 s. Most of the remaining step contacts are on the
  cliff's one-block staircase, where a running jump reaches the next step's face before its feet
  clear the top; launching those jumps without the sprint's push cut about 12 contacts but cost
  0.8 s on the cliff every run, and was dropped.

- **Sprint-jumping across open level ground, behind a switch that is off by default.** With
  `walkerCruiseHop` on, a bot sprinting along a straight, level stretch with nothing overhead jumps
  as a player crossing open ground does; each jump adds a fifth of a block per tick along its
  facing. Over six cross-country runs it took 135.4 s against 140.8 s with the same tree contacts.

- **A walking bot follows a straightened leg to its end instead of cutting for the leg after.**
  The walker locates the bot on its path to steer by, but only looked at the legs past the node the
  bot was walking to, never the leg it was on. With a node every block that is off by under a block;
  on a leg straightened to 15 blocks the bot read as far off the path the whole way, and steering
  back to the path aimed it at the end of the next leg, across the corner the long leg went round.
  On the cross-country course that walked it into the birch at 1418,64,-409 every run. The leg the bot is on is now
  included, set by `walkerProjectCurrentLeg`. Over six cross-country runs alternating it on and off in one
  client, trunk contacts went from 20 to 14, the birches at 1554,66,-143, 1427,65,-398 and
  1418,64,-409 and three unidentified contacts stopped, and the mean time was 139.7 s against 139.8 s.
  Sweeping the trend heading's room all the way to its centroid, and past risers, was tried at the
  same time and cost 3 s a run.

## 2026-09-29

- **A walking bot's trend heading keeps a margin from trunks and walls.** The check that the
  heading averaged over the next few nodes has room for the body swept exactly the body's width, so
  a heading that put the body's side flush against a trunk counted as clear. It now sweeps 0.4
  blocks either side of the centre, as the path straightening already did, set by
  `walkerHeadingClearHalfWidth`. Over twelve cross-country runs alternating 0.4 and 0.3 in one client, the
  median time went from 141.1 s to 139.8 s. The same margin on the check that turns a heading
  away from a wall left the bot stuck in a one-wide doorway and at the foot of a wall rising
  from water, so that check still sweeps the body's own width.
- **A bot that has to turn sharply onto a step up turns before it jumps.** Whether it faced the step
  was judged against its smoothed heading, which lags a sharp turn along with the body, so on the
  turn's first tick it read as facing the step. On the cross-country course the bot stood in a notch at 1387,76,-510
  facing west, jumped at a diagonal step 90° to its right, flew off the notch, and climbed back, about 2.5 s
  a run. It is now also judged against the heading it is turning to, set by `walkerStepUpRawHeading`.
  Over twelve cross-country runs alternating it on and off in one client, the fall went from every run to none,
  and the median time from 142.4 s to 140.9 s.
- **The planner avoids a step down that would put the bot's head into a block just past the
  landing.** The body moves on about a cell before it has dropped, so a block there at the launch
  head height, often a tree's leaves, stopped it for about 0.3 s. Such a step now costs 6 more,
  set by `pathfinderHeadStrikeTax`. Over twelve cross-country runs alternating the tax on and off in one
  client, leaf contacts fell from 27 to 4 per six runs and the median time from 148.8 s to 142.1 s.
- **A walking bot steers round tree trunks and holes on its heading instead of into them.** When
  the path's heading would put the bot against a trunk or wall, or over a hole the path does not
  step into, it aims at the nearest point on the path it can walk straight to. If there is no such
  point, it aims at the corner node or one of the next two nodes. The camera's trend heading no
  longer overrides that choice. On the cross-country route, trunk contacts fell from about 80 to 36 per six
  runs, and the median time went from 142.3 s to 140.0 s. Leaf contacts rose from about 26 to about
  41 per six runs, because the path round a trunk often passes under the crown.
- **The bot no longer circles a node at the end of a planned stretch or turns its camera the long
  way round.** It moves on to the next stretch once it stands at the last node. A camera snap onto
  a block being dug turns through the short angle, which before could draw as a 600° spin. On the cross-country course
  the lap at the foot of the cliff happened in almost every run before, and it no longer happens.
- **A bot that skirts a node while walking the next leg of the path counts the node as passed.**
  Before, when the direct line from its feet to the next node crossed a small hole, the node stayed
  current until the bot was judged off its path. It then planned again from where it stood, and on
  the cross-country course that once sent it up a different cliff face and cost 8 s.
- **Straightening a path keeps the last step before a parkour jump.** Before, the straightened line ran
  up to the take-off cell, so the bot could arrive at an angle to the jump and fall short.
- **A bot whose path was dropped no longer crashes the walk with a `NullPointerException`.** The
  checks for having fallen below the route now require a current path node.
- **The planner avoids a diagonal step up past an open drop at the take-off.** Such a step now costs
  more than a walk plus a straight step up. Before, a bot on a one-block-wide strip drifted toward
  the open side while running at the corner, ended with its feet on the strip's edge, and could not
  jump from there.
- **A long path search no longer halves the client's frame rate.** On a client with a frame-rate
  cap, the search now runs in the part of each frame the cap would otherwise spend waiting, instead
  of taking up to 30 ms of the frame each game tick. On the cross-country course at a 120 fps cap, the two large
  searches had held the client at 60-65 fps for as long as they ran; they no longer lower it. Each tick still
  makes up whatever of its old slice the frames since the last tick did not spend, so a client that
  only just meets its cap, with little to spare in a frame, does not search slower than before. An
  uncapped client and a dedicated server search as before.
- **A search from the bot's feet, and one continuing a path the bot is about to finish, gets the
  large time slice while the bot walks.** Before, both got the thin slice meant for a search the
  bot can walk while it runs. A search from the feet replaces the path when it lands, so the bot
  spent it walking a stale plan: a 19,000-node cliff search took 11 s, and the bot walked the stub
  path into a pit. A thin-sliced continuation left the bot standing about 4 s at the end of its path.
- **The next stretch of a long walk is planned only once the bot is within 48 blocks of the current
  stretch's end** (`walkerContinuationMaxLead`, 0 turns the wait off). Planned from farther back,
  the search ran out past the chunks the bot had loaded, and where it ended depended on which chunk
  row had loaded by then: on the cross-country course that sometimes chose a branch 8-10 s slower.
- **A best-effort stretch whose end sinks four or more blocks below its highest node is cut back to
  that node** (`walkerCommitTailPeak`). A search that ran out of budget spent its last nodes going
  down off a ridge toward the goal, and the next search then started at the bottom of a pit whose
  far wall was a cliff, 14 blocks below the ridge. `mc.debug.plan` applies the same cut and
  reports it as `sunkTailCut`.
- **`mc.debug.plan` reports what a planned route is made of.** Each result now has `nodes`, the
  route's nodes, `moves`, the count `n` and summed `cost` per move name, and the numbers of blocks
  the route breaks (`breaks`) and places (`places`). The RPC skill adds `route_record.py`, which
  records a bot or human run of a fixed route and compares runs slice by slice.
- **The planner prefers two straight steps over a flat diagonal step past a drop of two or more
  blocks**, and straightening a path no longer pulls those two steps back into the diagonal. A
  sprinting bot drifts a few tenths toward the open corner: on one route three runs fell four blocks
  down a one-wide shaft beside such a diagonal.
- **Stepping out of knee-deep water onto a bank one block up is priced as a plain step.** It was
  taxed like a climb out of deep water, so the planner dug through the bank's sand lip instead.
- **A diagonal two-block leap over a gap with water under it costs more.** Four of 17 such leaps on
  the cross-country course landed in the water, and the swim back out took about 3 s.
- **The planner offers a climb-out that fills the cell under a floating bot only where that cell has
  a face to place against.** A bank solid only at the risen height left the cell ringed by water,
  and the bot waited about 20 s on a placement it could not make.
- **A pillar step can cost less when the bot carries plenty of blocks.** The new settings
  `pathfinderPillarCostStocked` and `pathfinderPillarStockBlocks` slide the price from
  `pathfinderPillarCost` with no blocks to `pathfinderPillarCostStocked` at the stock count
  (default 64). Both prices default to 150, so nothing changes unless they are set; on a 34-level
  hill the climb took 53 s at 150 and 41 s at 20.
- **A walking bot jumps a one-block step at the last moment that still clears it, and sprints into
  the jump** (`walkerRiserLeadJump`, `walkerRiserLeadExact`). Before, it walked the approach and
  jumped close to the step. Only the block under the step's own node counts, so a block beside it
  that the bot's velocity happens to meet is not jumped at.
- **Sprint is kept through a diagonal step up** (`walkerDiagAscentSprint`) **and on the last node of
  a best-effort stretch**, which has the next stretch after it.
- **The deep-water brake drops sprint only for water the bot is moving toward.** It checked a ring
  round the feet, so a bot walking past a pond or stream walked the whole way unsprinted: on the cross-country course
  that was 195 ticks a run, about 3 s of the route.
- **A short leap over a one-deep dip walks down into the dip and jumps out of it, and a leap that
  has landed does not hop again.** Sprinted, the leap flew past into the pit behind; unsprinted it
  fell short into the dip on some starts, about 2 s either way. A leap that landed short of its node
  hopped a second time, and on some starts over into the pit behind.
- **A jump cut short no longer leaves the bot standing still for eight ticks.** Minecraft refuses a
  new jump for 10 ticks after each take-off unless the jump key is let go. The bot held the key, so
  a hop cut short by a ceiling or a step landed and then stood for the rest of those ticks. The bot
  now lets go of the key for one tick when that delay would hold it, on the client and on
  server-side bots. A moving bot with any part of its body under a block two above its feet waits
  one more grounded tick before a step jump, which before rose 0.2 and landed back.
- **A bot walking into a flight of steps takes it one step at a time** (`walkerCarrotStopAtRise`).
  The aim point and the trend heading stop at the first step up, the trend heading also at a block
  the path still has to break, and in the air a jump aims at its own node until it lands. Before, the line straight
  up the flight passed the walkability check: the bot aimed 45° off a three-step flight, fell into
  the pit beside it and pillared out, 5 s.
- **A lone step up is aimed at a point 1.5 blocks past it along the path.** Aimed at its centre,
  the bearing swung 20-30° a tick as the bot closed in: over the cross-country course's first hundred blocks the bot
  turned 3400-5900° of heading against a human's 2060°.
- **The aim point is checked from where the bot stands, with a margin round its body.** Past a
  corner the line to it could cross a pit the path walks round. With no clear line even to the
  current node, the aim now falls back to that node; before, it fell back to the bot itself, kept
  the old heading, and the bot rammed a corner for 38 ticks.
- **On a dry descent the trend heading steers only where the body has room along it**
  (`walkerTrendNeedsRoom`); otherwise the bot heads for its node. Before, the trend could cut a
  corner, and the bot slid along a raised bank for 10 ticks.
- **The path heading stops at a block the path still has to break, and the bot is never placed on
  a stretch of path two rows above its feet.** Before, a wading bot followed the leg beyond an undug
  bank exit 8 blocks away from the bank, and a path that climbs back over its own column spent two
  climb nodes at once. A bot scraping along a face with its node more than 60° off turns to the
  node after 4 ticks instead of waiting for a stall.
- **A bot walking down one-block steps keeps to the line of the path** (`walkerDescentLaneKeep`),
  **and its descent heading follows the path faster** (`walkerDescentYawAlpha`, 0.5 where it was a
  fixed 0.08). The heading lagged beside a one-wide stair, and the bot walked off a 5-block ridge in
  most runs. A bot pressed against a block beside a straightened path also steers back onto it.
- **On a one-wide step cut into a wall, the bot corrects sideways in proportion to how far off it
  is.** Full left or right overshot by about 0.4 each way, and every jump clipped the neighbouring
  column, for about 10 s.
- **Pillar recovery looks for a ceiling over the whole body, ends once the bot stands on the new
  block, and never places into a filled cell.** Before, a bot straddling two columns bumped every
  jump on the neighbour's block for about 15 s, and the recovery kept jumping and placing into the
  full cell for about 12 ticks in every run.
- **Cliff-climb recoveries stay on the stair.** The step-up back-off retreats only over floor;
  before, it walked the bot backwards off a one-wide stair and fell 3 blocks, about 12 s each time.
  A bot pressed against a step and stalled jumps while up to 0.35 off centre instead of waiting for
  0.2, which wedged it for 12 s. The wall dig never digs the block the next node stands on, which
  had turned a step into a pillar the bot fell off, for four minutes.
- **An airborne bot is planned from the cell it will land in** (`walkerSearchFromLanding`). A plan
  started at the top of a jump could open with a pillar step into the cell the body already filled,
  and the bot jumped for 4 s without placing once.
- **Cutting steps up a cliff, the bot starts digging the next one while still in the air**
  (`walkerPreDigNextBreak`), and a new dig starts the way a click does. Minecraft leaves a 5-tick
  delay after every broken block, and only holding the dig counts it down, so each cut waited it out
  after landing: 9 ticks for a grass block that takes 3, five cuts a run on the cross-country course's cliff. The click
  still waits out that delay, as a held button does; skipping it would break an instant-break block,
  or any block in creative, every tick.
- **A bot that lands a step up at the edge of its node counts the node as reached.** A diagonal step
  up that landed 0.08 past the node's block read as short, and the bot took the next jump from
  beside it and walked back, about 1 s a run. One that landed on a corner of the block jumped at the
  node it already stood on, twice; standing on the node's row now counts however little of the
  block is underfoot (`walkerCornerFootingConsume`).
- **A bot that reaches a lower row early on a descent skips ahead to the node on that row**
  (`walkerDropAheadResync`). It jumped back up to the node above and dropped again, about 1.5 s on
  every cross-country run. A node in a one-deep dip that the bot stepped over is no longer held until the stall
  check gives up on it.
- **A bot that falls past a node on the way down no longer climbs back up to it.** After an 11-block
  cliff drop left a fall node 3 blocks above, the bot started building a pillar back up to it.
- **Straightening a path also turns flat staircases of straight steps into diagonals where the body
  fits** (`walkerDiagonalStringPull`, now on). On such a level stretch the bot counts as off its path
  by its distance from the path's line, not from the next node, which had re-planned 224 times in
  one 200 s route, each a slowdown.
- **A bot going round the same loop is caught as stuck however wide the loop is.** A loop wider
  than the progress threshold looked like progress whenever the check window closed at its far end,
  and the escape count went back to zero every other window.

## 2026-09-28

- **The version names its build, and StageWright comes from a public Nexus.** The version is
  `0.1.0-build.<build number>+1.21.1`, the build number being CI's run number, in place of
  `0.1.0+1.21.1`; a build without `BUILD_NUMBER` is `0.1.0-build.local+1.21.1`, and one whose
  `BUILD_NUMBER` is not a whole number without leading zeros stops. Only a numbered build can be
  published to `https://nexus.gardel.top/repository/maven-releases`. StageWright now comes from
  there too, at the one version set by `stagewright_version`, which replaces
  `stagewright_plugin_version` as well. Before, both projects had to be built from source and
  published to `mavenLocal` in a fixed order.
- **CI checks every pull request and every push to `master`, and publishes `master` to the Nexus.**
  It builds the project, runs the unit tests and runs the scene suite on a NeoForge dedicated
  server, and a push to `master` that passes is published. A `master` run still waiting for an
  earlier one when a newer push arrives is cancelled, and its push is not published under a number
  of its own.
- **Run artifacts are read from each run directory's `stagewright/` folder, and the client
  topologies are marked `client = true`.** This follows StageWright, which now writes a run's
  results, heartbeat and endpoint descriptor there: the companion client's results, the journey and
  rehearsal runs' stale-file sweep and a held run's `TESTKIT_ENDPOINT`
  (`<run>/stagewright/stagewright-endpoint.json`) moved with it. The Gradle plugin no longer starts
  an Xvfb, and on Linux refuses to start a client topology's run or any companion client without a
  display; on a headless host any client needs `xvfb-run` or an image that provides a display.

## 2026-09-24

- **Messages and descriptions call the controlled player "the bot", not "the body", and a walk or
  task by its name, not "leg".** Error text changes accordingly, for example `no bot named 'x';
  mc.bot.status lists the bots` and `waypoint is only accepted with body=self`, and so do the MCP
  tool and setting descriptions and the `scene.run` report lines (`task 0 goto arrived at …`).
  Parameter names, JSON keys and evidence keys are unchanged: `body`, `bodies`, `userTaskLeg`,
  `legs`, `body.*` and `leg.*` still mean what they did.
- **Messages, comments and test output are in English.** Error text a caller can read, such as
  the smelt failures in `lastError` ("timed out opening the furnace", "partially completed: smelted
  only 3/8 (the ingredient ran out)"), log lines, and the evidence StageWright scenes record were
  partly in Chinese; they are now English. Code that matched the old Chinese wording has to match
  the English text instead.
- **The "BOT in control" badge follows the game language.** Its two lines come from the mod's
  language files, English and Simplified Chinese, instead of being fixed Chinese text.
- **`mc.client.screen.tree` reports a widget's translation key.** A node whose label is
  translated also carries `key` (for example `deathScreen.respawn`), which is the same in every
  language, so a script can find a vanilla button without one label per locale.

## 2026-09-23

- **`lastProcessEnd.error` says whether the last user task did what it was asked.** It was null
  for every ending the process reached by itself, so a goto that gave up short of its goal, a
  build that skipped blocks and a follow that lost its target all read as successes. Each process
  now reports its own verdict: `error` is null only when the task was done, and otherwise names
  the give-up, the exception or the cancel. A goto whose leg to a `route.via` waypoint gives up
  now ends there instead of walking on to the next one. The auto-backfill no longer counts as a
  user task, so it cannot overwrite the ending of the one before it, and a named body's status
  (`player:…`, `npc:…`) now carries its own `lastProcessEnd`. The per-slot `lastError` keeps its
  success summaries and now also names the give-ups it used to leave blank: an elytra flight whose
  wing closed short of its target, and a smelt that ran out of ingredient before the batch was
  done. The `skipped` count of a fill or a farm now includes the cells it could not reach or
  break, not only those it could not place; a farm counts harvested crops it could not replant
  apart, as `unplanted`, and an explore reports the chunks it could not reach as `missed`.
  `BotApi.userTaskLeg()` carries the same `error`.
- **A straight walk to a goal beyond the planner's horizon no longer churns at its start.** Each
  segment of such a walk is a best-effort partial that string-pulling reduces to two nodes, the
  start and a tail up to 48 blocks ahead. The walker consumed that tail on distance alone, before
  the bot had moved, so the walk swapped in a quick-start stub, rejected the continuation searched
  from the old tail and searched again, advancing a fraction of a block per round until it gave
  up with "no route progress". A 140-block `mc.bot.goto` over flat ground failed this way, and so
  did a one-wide causeway between two bodies of water. The tail is now consumed only once the bot
  is past it along the segment, or has stopped closing on it (`walkerTailConsumeDirectional`,
  now on by default). A tail reached by climbing or swimming straight up has no direction to be
  past, so it is still consumed once the bot is far from it.
- **A chase keeps its running search when the quarry moves.** `mc.bot.follow` and the combat
  approach re-aim the walker whenever their target changes block, and each re-aim dropped the
  full search in flight. A target that changes block faster than a search lands, like a mob
  pacing in a pen, left a chase that never landed one: the body stood still and the futile-search
  guard never counted anything. A search already running from the feet now lands and is judged.
- **`mc.bot.follow` gives up on a quarry it cannot get closer to.** A target pacing in a pen the
  body cannot enter sent the walker circling the pen, and a body that keeps moving never trips the
  walker's futile-search guard, so the follow ran until cancelled. It now ends `unreachable` after
  `giveUpTicks` (default 600, 30 s; 0 = never) in which it neither reaches the standoff nor gets a
  block closer than its closest approach. A quarry that outruns the bot for that long ends it too.

## 2026-09-22

- **`autoBackfill` refills only the cells the bot itself broke.** The client tick recorded the
  foot cell every tick, so the bot went back and plugged natural air it had merely walked through
  (a cave, a cliff edge, a tunnel someone else dug) with cobblestone. A cell is now recorded when
  one of the bot's own dig drives turns it from a block into air, as Baritone's `BackfillProcess`
  does; a human's break, a cell that was already air and a break made with the switch off record
  nothing.
- **A backfill never digs its way to a place to stand.** Reaching the stand for a cell deeper in a
  tunnel meant digging through the cell it had just filled, and that dig is one of the bot's own
  breaks, so the next pick filled it again and the bot traded the same cells for as long as it
  stayed idle. A cell whose stand cannot be reached without digging is now given up like any other
  unreachable one.
- **`mc.query` block scans answer the same on a client with no server attached.** The client
  fallback defaulted `in_radius` to 4 and clamped it at 16, ignored `select`, and read a chunk the
  client had not received as air, so the same call that the server refuses came back as an empty
  or oversized array. It now defaults to 0, rejects a radius above 15, validates and applies
  `select` with the server's keys, and refuses a cube touching an unloaded chunk with the same
  `UnloadedAreaException`. `mc.client.blocks` reports those chunks as `unloaded`.
- **The RPC skill no longer calls `mc.script.eval` sandboxed or server-threaded.** Its method
  reference said a snippet had no file, network or reflection access, so an agent following it
  would pass untrusted source through. Scripts have full JVM access unless the game runs with
  `-Dworlddriver.sandbox=on`, and they run on a worker thread, from which client verbs work. The
  reference also named the wrong skill directory; it is `config/worlddriver/scripts/skills/`.
- **The RPC skill's method reference lists every registered verb.** `mc.bot.holdItem`, the prelude
  to `useItem`, and the client's `mc.debug.pathChart`, `plan` and `replay` had no entry, so an
  agent told to read the reference first never learned they existed. The reference and `SKILL.md`
  also disagreed on the total (72 against 73); both now say what is registered where instead of a
  number that goes stale.
- **`DriverApi.seedTestArea` is no longer in the published jar.** It clears blocks and discards
  every non-player entity within twenty blocks of the test origin, and since the validation suite
  moved to the testmod nothing in the shipped jar called it; any in-JVM caller, a script included,
  still could. It is now `TestArena.seed(api, server)` in the testmod, which is why
  `DriverApi.clearEvents()` is public: the seed empties the event buffer when it is done.
- **Every published jar carries the licence text.** The shipped, `-sources` and `-dev` jars of
  all three modules now hold `META-INF/COPYING` and `META-INF/COPYING.LESSER`. None did, and the
  LGPL, through the GPL sections it incorporates, requires the text to go with the object code.
- **Every published POM declares the licence and where the source is.** Each module's POM now has
  `<licenses>` (`LGPL-3.0-only`, with the text's URL), `<url>` and `<scm>` pointing at the GitHub
  repository, plus a name and description. It had only coordinates, so licence scanners reported
  the artifacts as unknown and nothing said where the Corresponding Source was.
- **The Fabric jar's metadata comes from `gradle.properties`, and both loaders bound their
  dependencies by the pinned versions.** `fabric.mod.json` hardcoded its licence, authors and a
  description that had already drifted from the NeoForge jar's; all three are now expanded from
  the same properties `neoforge.mods.toml` uses. Fabric declared Minecraft `>=1.21`, which admits
  1.21.0, and now declares `minecraft_version_range` translated to `>=1.21.1 <1.22`. Architectury is
  `[13.0.8,14)` on both loaders (was open-ended, `[13.0.8,)` and `>=13.0.8`), derived from
  `architectury_api_version` so a bump raises the floor a pack must meet instead of leaving it to a
  `NoSuchMethodError`; Fabric Loader is `>=0.16.14`, the pinned `fabric_loader_version`, not `>=0.16`.
- **Both loaders' mod metadata links to the source repository.** `fabric.mod.json` has
  `contact.homepage` and `contact.sources`, and `neoforge.mods.toml` has `displayURL`, all expanded
  from `mod_source_url`. Neither jar said where its source was, and the mod list is where a player
  looks for that.
- **The Fabric and NeoForge `-sources` jars hold `:common`'s sources.** Each loader's binary jar
  bundles `:common`, which is nearly all of the driver, but its sources jar held only the two
  loader entry classes, so it was not the source of the jar published beside it. The Fabric one is
  remapped to intermediary names, like its binary.
- **A call that would wait on the server thread fails at once when made from it.** User scripts
  and `ScriptEvents` callbacks run on the server thread, and `Driver.invokeRpc`, `Driver.invokeMcp`,
  `awaitMs` and a foreground `mc.wait.*` all wait for work only that thread can do, so the game
  froze for the 8 s hop timeout per call (or the whole wait budget) and the error named the timeout.
  They now throw an `IllegalStateException` naming the call and the server thread before anything
  starts; `mc.system.waitTicks` shares the same check, and `background: true` waits are unaffected.
- **A timed-out client-thread call says whether it can still happen, as a server-thread one does.**
  The client bot's verbs hop onto the client thread, and a hop that waited past
  `worlddriver.clientThreadTimeoutMs` reported a failure while the task stayed queued and ran once
  the client caught up, so a retried order ran twice. The hop now uses the server hop's state
  machine: a task the client had not started is withdrawn and reported as `-32001`, one already
  running as `-32002`.
- **A server-side body's cancelled `sleep` or replay no longer leaves `goto.active` stuck true.**
  `ServerWorldDriver` and the testmod's NPC host still reset the slot named after the process's kind,
  which misses the goto slot those two borrow, and on a superseded, finished or goto-replaced process
  they reset nothing at all. Both now hold their process through `HeldProcess`, which releases the
  slots the process switched on at attach, the same `SlotClaim` the client's user-task chain uses, at
  every ending. `gotoGoal` now cancels a held process as `mine` already did, so it hears
  `onCancelled`.
- **`mc.bot.farm` caps the cells it scans, Y included.** Only the XZ area was capped at 4096, and the
  process rescans every cell of the box on the tick thread after each harvest, so a 64x64 field from
  y=-64 to y=320 meant 1.5 million block reads per crop, and a Y span of two billion never finished.
  The box's volume now shares `clearArea`'s 4096 cap, and a bigger box, or a Y outside the world's
  build height, is an invalid-params error (`-32602` over RPC) instead of an `ok:false` reply. The
  reply adds `volume`.
- **`mc.bot.setting` no longer offers the four per-tick flags as settings.** `fleeActive`,
  `walkerDigActive`, `walkerCruiseActive` and `pathfinderBoxedEscalate` are state the bot rewrites
  every tick, but the reflective scan put them in the schema and the snapshot and accepted writes to
  them as `applied`, for a value gone a tick later. Fields marked `@RuntimeState` are now off the
  surface, so a write to one is refused as an unknown key, and the same mark is what keeps them out
  of the saved config, replacing a hand-kept name list.
- **`mc.bot.setting` rejects a number outside the key's documented range.** The ranges were written
  twice, once in the schema text and once in the write path, and the two had drifted: the goal-field,
  depth, descend, bridge and thin-obstacle keys clamped to a lower bound and took anything above
  it, `lowHealthCareful` took 999, and all of them reported `applied`. The range is now read from
  the key's row in `SettingsDocs`, which is also its schema description, and a value outside it lands
  in `rejected` as `<key> out of range [min,max]` and changes nothing. The sixteen ranged keys that
  had no row got one, the goal-field and depth keys got the ranges `methods.md` already listed, and
  an aliased field's own name (`walkerRepathEveryTicks`) is held to its alias's range.
- **`autoTotem` no longer hides an offhand shield from `autoShield`.** It swapped the first totem it
  found, backpack before hotbar, into the offhand, and the swap drops the offhand's item into the
  totem's old slot. `autoShield` only looks at the offhand and the hotbar, so with both reflexes on a
  shield could land in the backpack and the bot stopped blocking for the rest of the session. A
  hotbar totem is now taken first, and with a shield in the offhand a backpack totem is parked on the
  hotbar for one tick so the shield lands there instead.
- **`mc.bot.follow` gives up on a target it cannot reach.** It replaced the walker's goal each time
  the target changed block and every 30 ticks anyway, which threw away the path and zeroed the
  futile-search counter, so a follow toward an entity across water or up a pillar ran a full search
  every tick and never ended. The same entity in a new cell now re-aims the pursuit and keeps the
  counter; only a different entity starts over, and the follow ends `unreachable` after five failed
  replans.
- **`/worlddriver test` is no longer in the published jar.** Any player could run it: it seeded
  the arena at the test origin, which clears blocks and discards every non-player entity within
  twenty blocks, then ran sixty scripts that summon mobs and issue commands at operator level.
  The command, its `list` and `result` children, the `-Dworlddriver.runValidation` startup hook
  and the scripts themselves now ship with the testmod, where the command requires permission
  level 2 and refuses a second run while one is in flight.
- **`/worlddriver port`, `mcp` and `reload` require permission level 2.** The first two told any
  player where the unauthenticated control endpoints listen, and `reload` let one re-run the
  operator's scripts. The gate sits on each subcommand rather than on the `worlddriver` root,
  because Brigadier keeps the requirement of whichever same-named literal registered first. On a
  single-player world they now need cheats allowed; the port files still name the endpoints.
- **A chain that gives up can now leave the bid for a while.** `ProcessScheduler.bail(chain,
  reason, cooldownTicks)` forces that chain's bid to 0 for the cooldown, so the next chain down the
  ladder gets the body instead of the same chain re-bidding its band next tick. A standing bail is
  logged on the `[scheduler]` line and shown in `mc.bot.status` as `chains.<name>.bail`
  (`{reason, ticksLeft}`); cancelling every episode, or dying, lifts all of them.
- **Cancelling `mc.bot.sleep` or a replay no longer leaves `goto.active` stuck true.** Both report
  into the goto slot under their own kinds, and the user-task chain looked the slot up by kind, found
  none, and reset nothing. It now switches off the slots a process switched on at attach, at every
  ending. Until some later goto reused the slot, status had reported the bot as walking, the mouse
  and focus takeover stayed engaged, and the screen watchdog closed any container the player opened.
- **The bunker reflex hands the body to retreat when it will not dig.** Cornered at a shoreline, over
  a hazard, or over a floor it cannot break, `autoBunker` gave up and then re-bid 300 on the next
  tick, so retreat and combat never ran and the bot stood still in front of the mobs. It now bails
  out of the bid for 200 ticks (`BunkerChain.BAIL_COOLDOWN_TICKS`).
- **Dusk shelter no longer restarts a failed dig every tick.** With `autoSecureAtDusk` on, a bot
  exposed at night beside water had its bunker process end `unsafe-site` on the first tick, and the
  chain bid 90 again on the next, above the user task, emitting `duskSecure.triggered` every tick
  all night. A shelter that ends without enclosing the bot now bails for 600 ticks
  (`DuskSecureChain.BAIL_COOLDOWN_TICKS`) and starts its debounce over.
- **`autoBackfill` starts a process only when there is a cell to fill.** The tick records the
  current foot cell every tick, so the tracker was never empty, and the auto-start gated on its
  size started a backfill on every idle tick that found only the foot cell, which it always skips,
  and ended at once. The gate now runs the process's own candidate scan.
- **A user task that ends on its first tick no longer clears the human's movement keys.** Such a
  process (nothing to backfill, no bed in range) never drove the body, yet its ending, the handover
  to idle after it, and the idle release on the next tick each cleared the seven movement keybinds
  the human shares with the bot. Only a process that has run across a tick boundary releases them.
- **`autoTool` stands aside while any chain drives, not only while the user task is empty.** The
  bunker reflex, and the processes dusk shelter and retreat drive, pick their own hotbar slots with
  the user slot empty, and the picker swapped away from them.
- **A web page can no longer drive the game through either transport.** The WebSocket handshake
  checked no `Origin` at all, and WebSockets are outside CORS, so any page the user opened could
  connect to `/rpc` and call `mc.script.eval`. The MCP check let the literal `Origin: null` through,
  which is what a sandboxed iframe sends, and accepted a `text/plain` POST, which a browser sends
  without a preflight. Both transports now share one policy: no `Origin` or a loopback `http(s)`
  origin passes, everything else is 403, and an MCP POST that is not `application/json` is 415.
- **A timed-out server-thread call says whether it can still happen.** A verb whose task waited
  past `worlddriver.serverThreadTimeoutMs` reported a failure while the task stayed queued and ran
  later, so a caller that retried a `give` got it twice. A task the server thread had not started
  is now withdrawn and reported as `-32001` (never ran, safe to retry); one already running is
  `-32002` (may still apply, observe before retrying).
- **Every transport bounds its connections.** Requests ran on unbounded thread pools and event
  pushes queued without limit behind a reader that stopped. RPC now allows 16 requests per
  connection and 64 overall, MCP 32 requests and 8 event streams, and 32 background waits run at
  once; past a cap a request is refused with `-32005`. A WebSocket subscriber whose queue passes
  16 MiB is closed so it can replay from its cursor, and a peer silent for four minutes, pongs
  included, is closed as half-open. The in-JVM `RpcClient` now answers pings.
- **RPC framing and errors match the MCP side.** A missing or non-string `method` is `-32600`
  instead of an internal `-32603`, a request without an `id` is answered with `id: null` instead of
  `0`, fragmented messages are reassembled before parsing, and a failed bind no longer leaks its
  event-loop threads. On MCP, every message without an `id` is acknowledged with 202 and not run.
- **Integers cross the wire exactly.** Every number was encoded through `double`, so a `long` above
  2^53, a world seed for one, lost its low bits on all three transports.
- **`mc.wait.result` and `mc.events watch` fail loudly.** An unknown, consumed or evicted `waitId`
  answered `pending: true` forever; it is now an error. A watcher naming a route that does not exist
  was accepted and then failed silently every second; it is now refused when it is registered.
- **The event `seq` never goes backwards.** It was assigned outside the ring's lock, so two emitters
  could append out of order and a reader that advanced its cursor missed the earlier event for good;
  and leaving a world or reseeding the test area reset it to 0, which blinded every saved cursor.
- **`mc.query` block scans are bounded and never load chunks.** `in_radius` was clamped at 64, a
  2.1-million-cell scan in one server tick that loaded or generated every chunk it touched. It is
  now at most 15, the 32,768-cell budget `mc.action.fill` uses; a larger radius is rejected, and so
  is a cube reaching into an unloaded chunk. The client-side fallback for `q: 'entities'` returns
  the same flat array as the server and honours `type`, `is_living` and `select`.

## 2026-09-20

- **Relicensed from MIT to LGPL-3.0-only.** What this changes for a consumer: a mod that
  calls `DriverApi`, or drives the game over MCP / WebSocket RPC / a Rhino script, is a user
  of the library and not a derived work of it — it keeps whatever license it likes. A
  modified copy of the driver's own sources is a derived work and ships under the same terms.
  The text is `COPYING.LESSER` (the additional permissions) over `COPYING` (the GPL-3.0 text
  they modify), the two-file layout the LGPL itself prescribes. `mod_license` follows in
  `gradle.properties`, so both loaders' jar metadata declares it.
- **A `gradle.properties` edit can no longer stop at the toml.** NeoForge's
  `processResources` expanded six root properties into `neoforge.mods.toml` while declaring
  only `version` as a task input, so Gradle called the task up-to-date across a change to any
  of the other five and the jar kept shipping the previous metadata. Found by the relicense
  above: the fabric jar said LGPL, the neoforge one still said MIT.
- **The documentation no longer says that scripting runs sandboxed, because it does not.**
  `ScriptClassFilter` still exists, but it has been opt-in since scripting was settled as a
  first-party capability — an endpoint able to evaluate a script already owns the process — and
  nothing in the build passes `-Dworlddriver.sandbox=on`. The README, its Chinese translation,
  the contributor guide, the agent conventions and the `mc.script.eval` tool description had all
  gone on describing the filter as an unconditional barrier. No behaviour changed here. The
  correction matters because that false statement was the basis on which a reader would decide
  whether it is safe to move the RPC bind address off loopback; the honest answer is that it is
  not, unless the filter is switched on deliberately.
- **The documentation is reorganised by audience.** `docs/guide/` for someone driving an
  installed mod, `docs/dev/` for someone working in this repository, `docs/design/` for why the
  live code is shaped as it is, and `docs/archive/` for records that describe the past and say
  so. The one-off implementation plans are deleted; the design documents that still explain live
  code were rewritten and renamed for the decision they explain rather than the date they were
  written. Every document is in English, with `README-zh_CN.md` as the only translation.

## 2026-09-18

- **`mc.system.version` can now tell two builds apart.** Its `version` field is pinned in
  `gradle.properties` and stays put across every recompile, so a driver asking "is the fix in
  the game yet" got the same answer before and after — and correctly refused to treat it as
  evidence. The reply now also carries `loadedFrom`, `builtAt` and `sizeBytes`, read from the
  file the JVM actually loaded the class bytes out of. Measured rather than stamped in by
  gradle on purpose: a build-time stamp agrees with the build in exactly the case worth
  catching, when a cache serves the game something older than gradle last produced.
- **A capture now waits for a frame of its own, and says which frame it is.** Reporting
  `windowActive` and `fps` was not enough: a driver read `fps:15` as "the frame is live" and got
  the frame from before the screen it had just opened — the capture reads the render target, which
  holds the LAST frame drawn, and at 15 fps that is up to 66 ms and several round-trips old. The
  capture now blocks off-thread until `GameRenderer.render` completes once more, and the reply
  carries `frame` (monotonic; two captures with the same number are the same image) and
  `frameWaited`. Counted at the renderer rather than the window's buffer swap, which vanilla runs
  even on ticks that drew nothing.
- **`mc.client.input.key` separates "the key went out" from "something took it".** `pressed` and
  `released` carried the recipient's return value on the screen route and a hardcoded `true` on
  the keybind route — one name for two quantities. Worse, vanilla screens do not consume key
  releases, so a perfectly delivered click reported `released:false` every time: a field that
  could only ever take one value on that route, read by a driver as a release that never fired.
  Delivery keeps `pressed`/`released`; consumption moves to `pressHandled`/`releaseHandled`,
  present only on the screen route, because the keybind paths are never told.
- **Both key verbs say which screen the keystroke left standing.** A screen nobody knows is open
  eats the next keystroke: it comes back `via:"screen", pressed:false`, which reads exactly like a
  broken verb — a driver lost four readings to a chat screen that appeared between two calls and
  nearly reported two of them as bugs. `screenAfter` is in every reply now, measured on the tick
  the release lands (the press is what opens a screen, so the press's own reading is too early),
  and it names the screen or says `none`.
- **`mc.client.screenshot` says whether the frame it returns is a live one.** A window nothing is
  presenting keeps its last frame, and the capture of it is the right size, plausible, and minutes
  old: three shots seven seconds apart of a rainy world came back byte-identical, and were nearly
  taken for evidence that the world had stopped. The reply now carries `windowActive` and `fps` —
  measurements, not a verdict, since a still world and a stale frame look the same in one image.
- **`mc.client.screen.info` reports whether the window is focused and the mouse grabbed.** A mod's
  key handler commonly refuses to act unless both are true — the measured one refuses every
  keystroke that arrives while the window is in the background. On a shared desktop that is the
  normal state, so a driver whose keystrokes vanish was reading `hasScreen` and `overlayActive`,
  finding them right, and retrying something no retry fixes. Both are now in the cheap probe that
  every caller already makes first.
- **A driven keybind's click is counted by the driver, not left to vanilla.** Vanilla counts a
  click inside `keyPress` before the key event fires, so letting it do the counting looked right —
  and a real `ALT+Y` binding came back with none pending: the lookup vanilla counts through is
  indexed by modifier, and clearing the binding's modifier for the event does not reindex it. The
  mod measured is event-driven and opened anyway; one that polls `consumeClick()` would have seen
  nothing at all. The click is now in place before any handler runs, and given back if vanilla
  managed to add its own.
- **`mc.client.input.keybind` also sends the key as a raw event, with the binding's modifier
  cleared for it.** Driving the mapping reaches only the mods that poll it. The other family
  subscribes to the loader's key-input event and re-tests the mapping inside it, so with no event
  nothing of theirs runs — measured on Yes Steve Model, whose handler is
  `km.matches(key, scanCode) && km.getKeyModifier().equals(KeyModifier.getActiveModifier())`, and
  whose GUI stayed shut for a driven mapping even on a binding with no modifier at all. The event
  is now sent too, and because that second half reads the physical keyboard, the binding's own
  modifier is cleared for the event's duration and restored after: the comparison becomes NONE
  against NONE. `rawEvent` says what became of it, and the reply carries `windowActive` and
  `mouseGrabbed`, the two gates such a handler puts in front of itself. Read back on the pack it
  was designed against: naming that mod's `ALT+Y` binding opened its GUI, with `rawEvent` reporting
  the modifier cleared. Of that mod's two gates only `windowActive` decided anything — the same
  binding opened with the mouse ungrabbed, so nothing here needs to take the cursor off the human.
- **`mc.client.input.keybind` drives a key mapping by name, which is the only way to reach a
  modified binding.** A mod pack binds GUIs to `ALT+Y` and the like, and no sequence of synthesized
  keys opens one: the modifier half of that match asks `Screen.hasAltDown()`, which reads the real
  keyboard through `glfwGetKey`, where a driver's key press has never been. This verb skips the
  question — it marks the mapping down and counts a click on it, which is what `consumeClick()`
  hands the mod that owns the binding — and it reaches a binding whose key the human rebound, which
  a caller cannot know. With no `name` it lists every mapping with its id, title, bound key and
  whether it is down; with one it takes a mapping id or a substring of an id or title.
- **`mc.client.input.key` accepts the modifier keys by name and a `modifiers` list.** `LEFT_ALT`,
  `ALT`, `LEFT_CONTROL`, `CTRL`, `SHIFT`, `SUPER` and the rest were answered with "unknown key
  name". They are keys and now press like keys, and `modifiers: ["alt"]` sets the bits a screen
  reads for its own shortcuts. Neither reaches a modified key binding, for the reason above — the
  tool descriptions say so rather than leaving the caller to find out.
- **`mc.client.input.key`'s click releases on the next client tick, and says where each half went.**
  A click used to press and release inside one client task, which is not what a keystroke is: the
  press can open or close a screen, and the release was still aimed at whatever had been open before
  it — so `{key:"ESCAPE"}` under an open screen closed that screen, handed the release to it after it
  was gone, and answered `ok:true, pressed:true, released:false` with no pause menu. The release now
  runs on the next tick, routed again from what is open then, and the reply carries `route`, `via`,
  and `releaseVia` when the press moved the screen out from under it. A client that stops ticking
  gets `releaseNote` instead of a silent `released:false`.
- **`mc.client.input.key` takes `route`, so the caller picks the recipient.** `auto` (default) is
  unchanged — the open screen, else the keybinds, which is how vanilla routes a real keystroke — but
  `keybind` reaches the keybinds even while a screen is open (a screen that swallows `E` as a typed
  character can no longer eat it) and `screen` refuses with `no_screen` rather than firing a keybind
  by surprise. Until now `via` only reported the choice after the fact, so a caller had to read
  `mc.client.screen.info` first and race the answer.
- **`mc.client.screen.tree` reports what state it can actually see: focus, and a list's chosen
  row.** Every widget now carries `focused`, and the row an `AbstractSelectionList` considers
  selected carries `selected`. The limit is worth stating because it cost a driver a wrong verdict:
  the tree is structure, not paint. A widget that draws its own selection — a mod's model cards,
  picked out by a coloured border — leaves the tree byte-identical before and after the click that
  chose it, and the only way to read that selection is a screenshot.
- **`mc.client.screen.tree` walks into a list's rows and can name them.** A row of an
  `AbstractSelectionList` got its bounding box and a label guessed from four getter names, and
  nothing else — so a key-binds screen came back as a stack of nameless `Entry` nodes with no way
  to tell one binding's row from another's, and no click target inside them. Every such row holds
  its widgets as children, which are now walked like any other node, and a row whose text comes
  straight from a private `Component` field (vanilla's key-binds rows, and the modded screens built
  from them) is labelled from that field — by type, skipping statics, since a shared button title
  would otherwise label every row "Reset".
- **One widget that throws no longer blanks `mc.client.screen.tree`.** A modded creative inventory
  answered the whole call with an empty object while `screen.info` still described the screen, so a
  single node was taking the tree down with it — which node was never established, and the same
  screen on the same pack has since come back whole with no node reporting an error, so the
  original cause is still unknown. What the change is worth stands either way: each child, and each
  container slot, is judged on its own, so a node that throws carries `error` (the root carries
  `slotsError` for the slot list) and costs its own subtree instead of the answer.

## 2026-09-15

- **The `mc.bot.*` verbs that drive a body address one by name.** A new `body` param takes `self`, the
  default and unchanged, or an id from the new `bodies` list in `mc.bot.status`: `player:<name>` for a
  body spawned by `/worlddriver server spawn <name>`, `npc:<name>` for one the testmod registers. It is
  on `goto`, `cancel`, `status`, the fifteen verbs that start a process, and `lookAt`, `holdItem`,
  `useItem` and `attackEntity`; `equip`, `setting`, `waypoint` and `playbook` do not declare it, so
  schema validation rejects it there. Another body runs one process on the server tick with no
  reflexes, so `goto` refuses the goal forms that live on the client (waypoints, `plan`, `planId`)
  and `route.requireTool` unless the body is a player, and `combat`'s `force` has no frail gate to
  lift. `route.mode` fly is `elytraFly`'s order for the goal's cell there as on `self`; on both, the
  walk it falls back to without a usable elytra now answers `slot: goto`, where `self` said `elytra`
  and an `awaitMs` returned before the walk had begun. A process verb reads its params through `VerbOrders`, which the client's verbs
  now use too, so the two bodies cannot read one order differently. The hand verbs do on the server
  what a click's packets get done there: out of reach is refused where the client's click is silently
  ignored, a use on an entity names the open `menu` where the client names its `screen`, and an NPC
  answers them with `no_hands`. An id nothing is registered under answers `unknown_body`; an NPC whose
  chunk unloads or that dies mid-task ends it with `chunk_unloaded` or `dead` in the slot. On a
  dedicated server there is no client bot, and `mc.bot.status` used to throw there; it now answers with
  `bodies`. `/worlddriver server clear` forgets the named bodies along with their drivers, and
  `ServerAvatarManager` ticks any `BodyDriver`. Covered by `66_body_routes.js` on every transport and
  by `wd.bodyRoutesWalkAPlayerAndAnNpcByName` and `wd.bodyRoutesStartProcessesByName`.
- **A hand-built scene can run on an NPC.** `body: npc` or `npc:<name>` in the fixture,
  `/worlddriver scene run <name> npc`, or `body` on `worlddriver.scene.run` puts a driven piglin through
  the legs on any topology; a fixture that gives `hand` or `equip` is refused on it. Every committed
  fixture that gives nothing to hold also runs as `<name>.npc`, judged by its markers but not by the
  `expect` numbers, which were accepted from a player's run: `human.flatStep.npc`.
- **A hand-built scene judges the real player where it stopped, under its own config.** `FixtureRunner`
  applied a fixture's `config` before adopting the real player, and adopting it pins the test baseline
  again, so on an integrated server no `config` key ever reached that player's walker. It also judged a
  leg the tick the walker ended, from the server's copy of a body whose client is a move packet or more
  ahead: `human.flatStep`'s walker ended `arrived` in the goal cell while the server still had the
  player at x=…27.95, a cell short of the `stand` marker, and the scene was red on both integrated gates.
  The config now goes on after the helm, a leg on the real player is judged ten ticks after it ends, and
  the leg's line gives where the server had the body as it ended and after, the walker's own end reason
  and the config read back. `human.flatStep` turns `walkerHoldLastNodeUntilStanding` on, as shipped;
  under the test baseline's off, a player body ends a cell short of an exact goal. Both integrated gates
  pass it: the server had the player at x=…28.23 as the leg ended and at …28.56 ten ticks later.
- **The validation scripts leave no diamonds on the test pad.** `33_world_snapshot.js` ended with its
  restored chest still holding five diamonds, and `61_world_block.js` cleared a chest of its own the
  same way. On a server a client had joined, the real player `wd.agentRpcSmoke` stands on the pad made
  the "Diamonds!" advancement there on every gate, and `43_recipe` and `47_plan` read those diamonds
  out of its bag. Both scripts now empty the chest before removing it; on both loaders' with-client
  gates the advancement no longer comes before `wd.fullInventoryVisible`, which stages diamonds itself.
- **Integrated NeoForge no longer loses client-body scenes to ENV_FAIL.** Each run lost 2 to 13 in
  PREP. A scene that adopts the real player sends it back where it came from when it ends, the chunks
  there reload ahead of the next arena, and StageWright's stall test watched only the arena. It now
  counts the whole level's chunk progress; two runs since had none, their longest PREP 670 ticks.
- **The testmod has an NPC body: a driven piglin the walker drives like a player.**
  `worlddriver:driven_piglin` is a piglin whose move, jump and look controls and whose brain stand
  down while a driver holds it. The driver's step runs its tick through `pump()`, the way `JoinedBody`
  is ticked, so the mob's own AI never writes over the input fields the walker sets. `LivingBody` wraps
  it as a `Body` with no hands and no menus. `LevelWorldView.forBody` plans for a body that is not a
  player by pricing every break as impossible and counting no placeable blocks. Five `wd.npc*`
  terrain scenes walk it down stairs, over a gap, across open water, out onto a flush bank and up a
  ladder. On a dedicated server a server player body then walks the same course. Both arrive on all
  five courses, on both loaders; the tick differences are recorded in `docs/dev/fake-player-parity.md` §12.
- **Every process that needs hands refuses a handless body with `no_hands`.** Tower, mine, combat,
  craft and smelt read `asPlayer()` before they asked for hands, so a body that is not a player was
  told `player vanished` (tower, mine) or dropped without a word (combat). Craft and smelt did refuse
  it, but returned before the FAIL branch that publishes an error, so `lastError` stayed empty and the
  slot stayed active. All five now check the entity first, then hands, and count a body that is not a
  player as having none, since the work comes out of a player's inventory. The refusal on the NPC
  body is `wd.npcRefusesWorkThatNeedsHands`.
- **The ladder ticks its body while it waits.** A `JoinedBody` advances only when
  `ServerPlayerBody.step()` pumps it, and between legs no driver is registered to do that, so on the
  headless ladder a meal never finished and health never came back while the rig waited. The hand
  physics hid this: food never drained, so `JourneyFeed` never had to eat. The first headless ladder
  on the vanilla pump stopped at the portal-kit rung, whose opening bite held the use key for 60
  ticks on a body nobody ticked. `JourneyRig.await` now steps the body itself, walking inputs
  released, whenever no driver is registered and the body is not an adopted real player;
  `ServerAvatarManager.isRegistered` is new for that check.

## 2026-09-14

- **A server body opens a station only the way a player does.** `ServerPlayerBody.useBlock` no
  longer builds a crafting table's or furnace's menu by hand when vanilla's `openMenu` declines. That
  fallback dates from the fake players, whose `openMenu` returned empty. On joined bodies it did not
  fire once across both loaders' dedicated gates, sixteen menu scenes included. What it could still
  catch were the refusals vanilla means, a sneaking body holding a block or a blocked chest, and
  there it handed the body a menu no player could open. `JoinedBody`'s `openMenu` override, which
  only called `super`, went with it.
- **The server body is ticked by vanilla.** `ServerPlayerBody.step()` no longer integrates movement
  by hand. It hands the tick's input to `JoinedBody.pump`, which runs `ServerPlayer.tick()` and
  `doTick()` the way a connected player is ticked, then the tail of `handleMovePlayer`: fall
  distance, known movement, the upward fall-distance reset, and `ChunkMap.move`. The packet
  handler's movement statistics are left out on purpose: `ServerPlayer.travel` already counts them
  inside `doTick()`, and counting twice would double the food that swimming and sprinting cost. The half of
  `LocalPlayer.aiStep` that a server never runs is ported onto the body: the sneak and item-use
  input scales, the push out of a block, the sprint stop rules with the client's minor-collision
  test, and the sink while sneaking in water. Gone with the hand physics are the `soleOnSolid` jump
  gate and its `[avatar] 起跳闸分歧` lines, the mirror of `Player.tick` (item use, equipment
  attributes, the attack ticker, cooldowns, pickups, the menu broadcast), and the direct
  `setSpeed`/`travel` calls. What the body gains is what that mirror never had: food and natural
  regeneration, pose, `invulnerableTime` and `takeXpDelay` counting down, the `noJumpDelay`
  cooldown, fall distance, and entity pushing. Hunger drains on EASY; the body still cannot be hurt.
  `step()` now refuses a player the server did not join, because that player's connection already
  ticks it. `wd.flushJumpIgnoresOnGround` became `wd.jumpWaitsForOnGround` and asserts the
  opposite. `wd.serverTowersWithoutOnGround` is deleted: holding `onGround` false now refuses every
  jump, by design. `wd.serverLowHpEdgePin` holds food at 17 so regeneration cannot lift the body out
  of the low-health walk it measures. Five more had been staged on the hand physics and are
  restaged. The two `wd.pillarLedger*` scenes turn foothold-first back on: under the pinned
  baseline the bank dig goes before the pillar, and the pumped body rides the bank high enough for
  that dig to be feasible, so it dug out before the takeover the scenes measure could engage.
  `wd.physicsParity` judges the +1 step by the body standing on it, since a vanilla
  sprint-jump carries past the row and off the floor inside the old 30 ticks;
  `wd.waterStepDownFloat` loses the lily pad whose collision box now drops the body into the
  swimming pose that slides under the head-wall; `wd.journeyJudgesTheLastStepAfterTheDropLands`
  poses the body with its head clear of the block above the stairwell, which the ported push-out
  answered by shoving it onto the lip; and the census's jump-exhaustion probe settles for two steps,
  because after a `setPos` the first `move()` finds no floor and vanilla's jump gate reads that.
- **Server bodies always join; the fake players and `-Dworlddriver.realPlayerBodies` are gone.**
  `ServerAvatarBodies` now mints only `JoinedBody`, a player placed through
  `PlayerList.placeNewPlayer`. Every gate, ladder and rehearsal run already set that switch, so what
  they measure is unchanged. What changes is every other launch. A `/worlddriver server` agent got
  NeoForge's `FakePlayer`, and another mod minting a body through the seam got that or Fabric's
  `AvatarFakePlayer`. Neither was in `level.players()` or recorded statistics, and the NeoForge one
  earned no advancements. Deleted with them: `AvatarFakePlayer`, `AvatarNetHandler`,
  `FabricAvatarBodies`, NeoForge's `FakePlayerFactory` body factory, `ServerAvatarBodies.install`
  with its `BodyFactory` interface, and the three `neoforge.sim` shims. `/worlddriver server` moved
  into common and now exists on Fabric too. `wd.bodyParityCensus` records its `factory` column as
  unavailable.
- **`wd.agentRpcSmoke` cancels the bot tasks its scripts leave behind.** The validation suite
  starts real processes on the client and most scripts never cancel them, so on the integrated
  topology the user chain kept bidding 50 for minutes after the scene passed. `AutoSwim`'s
  in-process backstop only stands down when the scheduler is idle, and it swam the body of
  `wd.drownEscapeClientStaysDownDisarmed` to the surface — a staging failure, reproduced with just
  those two scenes on this tree and on the tree before the body abstraction began, so the order
  of the suite, not the refactor, was the cause. The scene now registers `mc.bot.cancel` as a
  cleanup on topologies that have a bot.
- **A craft that lost its table steps back onto ground before handing on.** The lost-table branch
  of `JourneyStation.reclaimTableIfLeftStanding` walks to the drop, and a table that sank ended
  that walk afloat: on one Fabric dedicated run of `wd.journeyCraftStepsAsideForRoom` two legs
  came up short of a drop sinking past y=217 and the third left the body in water, which the end
  check rejected. The fetch now finishes through `makeRoomForAStation`, which hands a body already
  on usable ground straight on. Whether the table is lost, and where its drop lands, varies from
  run to run, which is why the same tree passed on NeoForge and on a Fabric rerun.
- **`Avatar` is `Body`, and the body types have their own package.** The interface the walker,
  the processes and the scheduler drive is `net.magicterra.worlddriver.bot.body.Body`; `Hands`,
  `Containers` and `BodyCapabilities` moved beside it unchanged, the client implementation is
  `bot.body.ClientPlayerBody` and the server one `bot.sim.ServerPlayerBody` (the NeoForge
  subclass follows). Nothing behavioural changed; this is the rename the split below was
  waiting for, done once every signature had settled so a third-party implementation moves in
  one step. It breaks that extension surface: any class that implemented `Avatar` or held a
  `ClientPlayerAvatar`/`ServerPlayerAvatar` must re-import. The names that were never the
  interface keep theirs — `AvatarInput`, `AvatarFakePlayer`, `AvatarNetHandler`,
  `ServerAvatarBodies`, `ServerAvatarManager`, `ServerAvatarCommand` behind `/worlddriver server`
  and the scene names that say "avatar" — as do the line-anchored audits under `docs/`, which
  read against the commit they cite.
- **The scheduler and its chains receive the body, not the client.** `ProcessScheduler.tick`,
  `Chain.priority` and `Chain.tick` take an `Avatar`; the client tick chain builds one
  `ClientPlayerAvatar` per tick and the chains hand it straight to the process they hold, so
  the `BotProcess.tick(Minecraft, …)` bridge and the `Walker.tick(Minecraft, …)` bridge, which
  nothing else called, are gone and `BotProcess` has one method. The chains still read the
  local player and the client-only helpers through `Minecraft`, so each downcasts at the top
  of both methods with `Chain.clientOf(body)`, which answers null for a body that is not the
  client's — the same null the headless matrix scenes have always passed. Whether the reflex
  layer should run over a server body stays open; this is the seam it will land on.
- **`BotInput` is retired; the reflexes drive a `ClientPlayerAvatar`.** The static facade over
  the client body's own input (`forward`, `driveForward`, `halt`, `driveToward`, `jump`,
  `sneak`, `sprint`) said the same things `Avatar.commandMove/commandForward/commandJump/
  commandSneak` already say, minus two: sprint, now `Avatar.commandSprint` (client sets the
  flag, server sets it on the joined player), and the no-camera nudge toward a point, now the
  default `Avatar.commandToward`. The precedence rule the facade documented — `commandMove`
  outranks a same-tick `commandForward`, so a reflex that must override a running process
  drives the former — moved to `Avatar.commandMove`'s javadoc. `ClientPlayerAvatar`'s command
  methods are now no-ops over a missing player, as the facade's were. `LookController.apply`
  takes a `LivingEntity`, and the `mc.bot.attackEntity` verb swings through
  `Hands.attackEntity` instead of carrying its own copy of the `BlastFooting` guard.
- **`Avatar` keeps locomotion and the look; hands and menus are optional parts.** The methods
  only a body with an inventory can answer — hold, place, break, swing, use — now live on
  `Hands`, and the recipe book, container clicks and closing on `Containers`, each reached
  through an `Optional` on the avatar. A process that needs them takes them at the top of its
  tick and, when they are absent, stamps its slot's `lastError` with the one word `no_hands`
  (`BodyReady.Reason.NO_HANDS`) and finishes; a caller that never asks cannot compile a call to
  them. The walker cannot refuse an order, so for a handless body it drives `WalkerNoHands`,
  whose readings close its own dig and place gates. `BlastFooting`'s swing guard stays a default
  method on `Hands`, for the reason it had on `Avatar`. Both player avatars implement all three
  interfaces, so a caller holding a concrete `ClientPlayerAvatar` or `ServerPlayerAvatar` is
  unchanged; `Avatar`-typed callers in the processes, the walker, `HeldItem`, `PlaceNearby`,
  `TowerProcess.ensureHoldingPlaceable` and the journey rig (`JourneyRig.hands()`) moved. No
  body without hands exists yet, so nothing observable changes until the first non-player body.
- **`Avatar.player()` is now `entity()` plus an optional `asPlayer()`.** The walker and every
  process read the body through a `Player` reference, though what they read — position, ground
  contact, water, velocity, bounding box, health, pose setters — lives on `LivingEntity`, and only
  the inventory, hotbar, container menus, abilities and the attack cooldown are a player's. The
  first step of the body abstraction makes that split visible at each call site: `entity()` is
  the body and `asPlayer()` is null for one that is not a player. The walker package, the shaft
  and placement verbs, `BotUtil`'s aiming and reach helpers, `ElytraController` and `EntityFind`
  now take a `LivingEntity`; `blockReachToCentre` gives a non-player body the attribute's
  vanilla default rather than a lookup that would throw. Combat, craft, smelt, mine, tower and
  the held-item scan keep asking for a player and fail through their existing null guards, until
  the hands/containers split gives them a refusal to report. This changes the signature a
  third-party `Avatar` implementation overrides.
- **The bot no longer presses the attack or use key.** Digging latched `mc.options.keyAttack`
  and item use (bow draw, shield, heal, eat) latched `mc.options.keyUse`, both of which are one
  global boolean shared with the human at the keyboard: a mouse-button release cleared the bot's
  hold mid-action, a leaked hold left the human's right-click stuck, and vanilla's own per-tick
  `continueAttack` — which a driven client reaches with the key down but the mouse never grabbed —
  called `stopDestroyBlock()` every tick and zeroed the progress the bot's direct drive had just
  added. The two now go through `ClientIntents` and the mod's first mixin, `MinecraftMixin`:
  every destroy drive asserts a dig and vanilla's next two attack passes stand aside (two, so a
  walker phase that skips one drive does not lose the break — one pass did, on the stone-bank
  climb-out), so the drive is the whole dig and a released hold aborts on the very next pass, as
  a released key did; the use hold widens vanilla's two `keyUse.isDown()` reads in `handleKeybinds` to
  "down or the bot holds use", so start, hold-repeat and release stay vanilla's code. The
  shield > heal > eat arbitration, `CombatChain#releaseUseKey` and `releaseKeys()` keep their
  shape on the new latch. `AntiSuffocate`'s raycast-miss fallback to a direct drive and the
  walker's sticky-dig "direct" latch are gone — there is nothing left to fall back from.
  `mc.test.input.heldKeys` still reports `attack`, now the dig latch. The mixin config
  `worlddriver-common.mixins.json` is registered in both loader manifests.
  `SharedKeybindQuarantineTest` refuses any code outside the mixin naming either keybind and
  checks the registration; `ClientBreakSitePairingTest` is retired with the key it paired;
  `UseKeyOwnershipTest` and `SchedulerClientCallSurfaceTest` follow the latch (the scheduler no
  longer touches `KeyMapping` or `Options`).

## 2026-09-11

- **Body verbs check the body before they accept the order.** Every `mc.bot.*` verb that drives
  the player checked one thing — that a `LocalPlayer` exists — and reported `started: true`
  otherwise. A player dead on its death screen, a paused singleplayer world, a player in a bed,
  a level still loading or a chunk the client had not received all passed that check; the
  process ran against a body that could not move and the caller learned nothing until its own
  timeout (the lab world's first six scene runs went exactly that way, on a player that had died
  on joining). `BodyReady` is now the one list of things that stop a body from acting, judged on
  the client thread in the order a person would fix them, and `DriverApi` puts it in front of
  every body verb (`status`, `cancel`, `setting`, `waypoint` and `playbook` stay open), so every
  transport answers the same `{ok:false, error, reason}` with `reason` one of `no_player`,
  `loading`, `dead`, `paused`, `sleeping`, `chunk_unloaded` and an `error` that says what to do.
  `mc.client.input.key` with neither a screen nor a player answers the same shape instead of
  `ok: true` for a key that reached nothing. A scene run on `body: self` fails at once when the
  client's player is dead — the helm used to heal and teleport the corpse and run the legs
  anyway. `wd.clientBodyRefusedWhileDead` kills the real player, sees the refusal, respawns it
  and sees the same order accepted; `BodyReadyTest` walks every branch of the decision.
- **A leg superseded by the next one no longer reports the next one finished.** `runProcess`
  publishes the new leg busy from the caller's thread before its install runs on the client; the
  client's per-tick close-out then saw the previous process (the last scene's one-tick
  `HoldStill`) gone from the chain and published busy=false under the old seq, over the new
  leg. Back-to-back scene runs on the real player read "ended at tick 0" for a walk that had not
  started (`lab.stairsDown` right after `lab.stairsUp`). The close-out now leaves a newer
  published leg alone. The scene runner also gives the client ten ticks after the adoption
  teleport before the first leg, the settle the client helm's own scenes already take.
- **`scene run <name>` no longer places terrain at your feet when the anchor is missing.** With
  the parkour scene's markers gone, `run lab.parkour` placed the file's terrain at the player's
  feet — over the stairs scene next door — and ran there. A name with no anchor in this world is
  now refused (place it, or pass `pos`); `place` keeps its feet fallback, since writing terrain
  is what it is for. Runs log how many markers they lift and restore.
- **`-Dworlddriver.pauseOnLostFocus=false` for an unattended client.** Vanilla pauses a
  singleplayer world the tick its window loses focus, and a client driven from outside never has
  focus: closing the menu over RPC had it reopen next tick, and the lab's scene runs sat on a
  frozen server until their budget ran out. `FocusPolicy` lifts the pause only while a process
  drives, which is after the scene runner's first tick. With the property the client's option is
  forced off at startup (`labClient` sets it); a scene run on `body: self` now also fails at once
  when the integrated server is paused instead of waiting out its budget.
- **A persistent lab world: `:fabric:runLabClient`.** Every client run so far was a StageWright
  topology whose provisioning wipes `saves/` on launch, so a hand-built scene lived exactly one
  session. `labClient` is a plain loom run (testmod on, ports pinned to 39800/39801, `run-lab`,
  gitignored) that only asks the client director to open a world named `Lab`; nothing
  provisions it, so the world keeps its scenes. `docs/guide/human-verification.md` says how to
  turn it superflat.

## 2026-09-06

- **Marker blocks have real faces.** The testmod's nine `worlddriver:marker_<role>` items and
  the block's nine `role` states used one white half-transparent texture tinted by a client
  colour handler, which rendered as untextured purple-black on the client and as no icon in the
  creative tab. Each role now has its own opaque 16×16 face in the command-/structure-block
  style — dark frame, grey dot lattice, coloured corner studs and a role glyph (crosshair,
  play, ring, cross, drop-arrow, eye, diamond, check, corner bracket) — drawn by
  `scripts/gen_marker_textures.py`, one block model per role, and `blockstates/marker.json`
  switching on `role`. The tint handler and the translucent render layer are gone with the
  client half of `MarkerContent`. The items also all answered to the block's name ("Scene
  marker") because `BlockItem` reports the block's key; `MarkerItem` now reports its own, and
  its tooltip says what the role means, how many a scene takes, what the label is for and how
  to set it. Pick-block returns the item of the role you look at instead of the last-registered
  one, and `/worlddriver mark` aimed at an existing marker rewrites it in place rather than
  placing a second one beside it — the only way a tab-placed marker gets its label.
- **A marker can stand in water or lava, and the origin can be the start.** A marker put into a
  pool used to vanish: the crosshair looks through fluids so it landed on the floor, and when it
  did land in the water the block, having no collision, was washed away by the neighbours' flow
  a tick later; `FixtureIO.remove` then turned a marker cell into air before a run and `save`
  skipped it in the structure, so a forbid marker on a lake was a hole in the lake. The block
  now carries a `fluid` property (`none|water|lava`) set from the source it displaced, answers
  `getFluidState` with it, refuses the neighbours' flow (`LiquidBlockContainer`), gives it to a
  bucket (`BucketPickup`), glows when it holds lava, comes out as that fluid, and is saved as
  it. The item and the command both aim with fluids solid and put the marker into the first
  fluid cell hit. Separately, one cell holds one marker, so a start at the origin was impossible:
  the origin marker is now optional and the start cell is the origin when it is absent;
  `place` puts no origin marker down when the start is at `[0,0,0]`.
- **Scenes are found in the world by name, like a structure block.** Several hand-built scenes in
  one world could not be told apart: `here` and `save` scanned ±8 chunks around the player and
  mixed every scene's markers ("need exactly 2 corner markers, found 6"), a run removed the
  markers it scanned and never put them back, and `run <name>` / `place <name>` only ever put
  the file's terrain at the player's feet. Now a scene is the smallest corner box around a point
  (`FixtureBuilder.select`), so boxes only have to not overlap; the anchor marker (origin, or the
  start standing in for it) carries the scene's name in its label — written by `save` — and
  `MarkerBlockEntity` keeps a live index of loaded markers so `run <name>`, `place <name>` and
  `save <name>` find the scene by that label wherever the caller stands. `run <name>` at an
  anchor uses the world's markers for positions and the file for `hand`/`equip`/`config`/
  `expect` and the legs' verb and budget; `place <name>` resets terrain and markers at the
  anchor; the file remembers `placedAt` so the box's chunks can be loaded first. A run lifts only
  its own box's markers and puts them back through the scene's cleanup, however the run ends.
  The chat commands pass the feet as `around`, never as `pos`, so the anchor wins.
- **An anchor has a screen and draws its box, like a structure block.** Right-clicking the
  anchor marker opens `AnchorScreen`: scene name, the box as two corners offset from the
  anchor, the start facing, and detect / save / place / run. The screen sends only chat
  commands — a new `/worlddriver anchor …` that is one `worlddriver.mark` call with the box in
  `args`, then the scene verbs — so it adds no packet and no behaviour of its own. The box lives
  in the anchor entity's args (`box`, six ints); `FixtureBuilder.declaredBox` prefers it over
  corner markers, `select` considers it a candidate box, `save` and `place` write it, and
  `MarkerAnchorRenderer` draws the anchor cell and the box as line frames through walls from
  96 cells. `MarkerBlockEntity` now pushes label and args to clients when they change, since a
  relabel changes no block state and nothing else would tell the renderer.
- **A `planId` goto starts on the previewed route.** The scheduler calls a chain's
  `onResume()` on every handover, including `idle -> user` for a process that has never
  ticked; `UserTaskChain` forwarded it, and `IntentProcess.onResume` → `Walker.forceRepath`
  dropped the adopted route before its first tick (`foot-search kickoff: pathNull=true
  step=0/0`, found by `wd.clientRoutePreviewAdopted` on the client topology). `UserTaskChain`
  now forwards `onResume` only after an `onInterrupt` — a first activation has no stale path
  to drop. The foot-search kickoff logs which trigger fired under `walkerDebug`, since every
  trigger looked the same from outside. What adoption cannot yet buy: the walker's off-path
  test measures the distance to the tracked NODE, `adoptPath` string-pulls a flat run into one
  long edge, so a lane longer than three cells is re-searched from the foot on its first tick
  and every tick after (the same edge comes back, so the walk goes on at one A* per tick).
  Measuring to the edge instead was tried and broke `wd.entityLeash*` and `wd.pillarLedger*`,
  which lean on that cadence; it stays on the node, the scene records the search count instead
  of gating on it, and the item is in `TODO.md`. Verified: the four `wd.clientRoute*` scenes
  green on `integratedServerFabric`.
- **A hand-built scene runs, is judged, and joins the suite.** `FixtureRunner` is one body for
  two homes: the suite drives it through StageWright's `ctx.advance()`, an in-place run
  (`/worlddriver scene run here|<name>`, `worlddriver.scene.run`) through the testmod's own
  server-tick subscription, with a `SceneContext` it builds itself. The body is chosen by the
  topology, never by the file — a dedicated server mints a headless one, an integrated server
  adopts the real player — so what a tester watched is what the gate later judges. Every exit
  the context has (done, soft-violation drain, step timeout, skip, exception) settles the run
  and runs its cleanups, or the config pin stays open into the next thing on the server. A
  run appends a line to `<name>.verdicts.jsonl`; `worlddriver.scene.verdict` appends the
  human judgement over the same numbers, and `worlddriver.scene.accept` writes the newest
  judged pass plus 20 % into the fixture's `expect`. `HumanScenes` registers the fixtures
  named in `scenes/index.txt` (an index, not a directory scan: a classpath directory cannot be
  listed portably), and the local `config/worlddriver/scenes/` only under a hold or
  `-Dworlddriver.localScenes`, because an uncommitted `human.*` scene would fail the gate's
  UNDECLARED check. The first fixture, `human.flatStep`, is in both manifests; its `expect`
  was set by hand a little wider than `accept` would have (a segmented walk's search count
  moved from 11 to 14 between two runs of the same terrain).
- **The walker counts its own searches, recovery hops and digs.** `Walker.tallies()` — three
  monotonic per-instance counters read by difference, the way `lastStats` is. Instance
  fields on purpose: `lastStats`, `strideGuardSkips` and `futileGateBuckets` are JVM-wide
  statics, and with two bodies in one process nothing says whose they are. `IntentProcess`
  and `MineProcess` expose their walker so a scene that handed a process to either helm
  reads the counts of the body that ran it. The dig door moved to `WalkerDig` for the file
  budget; the seven call sites are unchanged.
- **`mc.bot.goto` and `mc.bot.follow` take one `route` object; the old top-level route fields are
  gone.** `avoid`, `preferY`, `leash`, `hugShore`, `forbidParkour`, `capability`, `yFloor`, `yCeil`,
  `leashHard`, `column`, `forbidWater`, `forbidDig`, `requireTool` and `dive` were fourteen names
  in two vocabularies (a soft one and a hard one) for what is one decision per condition, and a
  caller could not say "along this line", "through these points", "not in a mob's line of sight"
  or "not through a crowd" at all. The route object names each condition once — `mode`, `break`,
  `place`, `parkour`, `risk`, `yRange`, `hug`, `leash`, `regions`, `mobs`, `sight`, `corridor`,
  `requireTool`, and `via` on a goto — with `hard`/`mode` deciding prune-or-price per condition.
  A hard cut, not an alias layer: the schema is what every LLM client reads each turn, and two
  ways to say one thing is the token tax the catalog rules exist to avoid. `RouteParams.parse`
  is the one parser, so a goto and a follow build the same profile from the same text, and a bad
  field answers `route.<field>: …`. The goal fields (`pos`, `block`, `entity`, `near`, `goalMode`,
  …) stay top-level: a goal is what, a route is how.
- **A search knows the entities around it.** `SearchScope`, gathered once per search from the
  body's level (both bodies, through the Walker's scope source), holds a `ThreatSnapshot` and a
  line-of-sight over the start–goal box inflated by the components' scan radius and capped per
  axis at the `snapshotBoxMax` setting (a capped scope reports `snapshotTruncated`). Components
  that need it implement `SearchAware` and are told when a search begins, so a time-sliced
  search prices the same mobs from its first slice to its last. `MobCluster` (`route.mobs`)
  replaces the per-mob berth `ClientWorldView.dangerCost` applied from its own client-only
  snapshot — the server body avoids mobs now too, nothing is priced twice — and adds the
  cluster threshold the ramp could not express. `SightExposure` (`route.sight`) prices or prunes
  cells an observer sees, with rays cached per cell and a per-search budget
  (`sightRaysPerSearch`) that, when spent, reruns the search without the condition rather than
  pricing the rest as exposed; the result says `sightBudgetExhausted`.
- **A goto walks its `route.via` points as legs of one intent.** `Intent` carries a goal list;
  `IntentProcess` advances to the next leg on arrival, so a caller's "go around the lake this
  way" is one call and one slot, not a chain of awaits. A goto with `route.mode:["fly"]` is
  delegated whole to `mc.bot.elytraFly`, and its reply carries `slot:"elytra"`: `awaitMs` now
  polls the slot a reply names before the route table's literal, or the await would return at
  once against a goto slot that never became active.
- **`seedTestArea` waits for the arena's chunks to become entity-ticking before it seeds.** The
  blocking chunk loads it already did only schedule the promotion that makes a chunk's entity
  sections visible: `ChunkHolder.scheduleFullChunkPromotion` hands the visibility change to the
  main-thread executor with `thenRunAsync`, so it cannot run inside the task that loaded the
  chunks. The seed then added its two props to a section `getEntities` does not iterate and its
  own assertion reported "holds 0 of its 2 props" on every dedicated-server run, on both loaders,
  while topologies where something had promoted those chunks in an earlier tick passed by
  accident. The seed now pumps the chunk source's own task queue (what a blocking chunk load
  itself spins on) until the origin reports entity-ticking, bounded at ten seconds. Not the
  server's queue: `MinecraftServer` only reaches the chunk sources while a task is executing or
  the tick still has time, and a scene runs from the tick loop after the loads have spent it.
- **The testmod registers a marker block for hand-built scenes.** `worlddriver:marker` with a
  `role` block-state property (origin, start, goal, forbid, stand, watch, via, pass, corner), a
  block entity for a label and arguments, one item per role in a creative tab of their own. The
  block has no collision, does not block motion and is replaceable, so a marker in the wrong place
  cannot change what the body can do; `wd.markerBlockNeverBlocksMotion` walks the real Walker
  through a wall of them. One white half-transparent texture, tinted per role at render time,
  rather than a texture per role. The repository's first registry content, through Architectury's
  `DeferredRegister`; the published jar has none of it.
- **The testmod gets a construction-time entry.** `TestContent` is a one-method service the
  loader entries run through `WorldDriverCommon.installTestContent()` during mod construction,
  which is the only window `DeferredRegister` accepts on both loaders. `SceneProvider` is
  discovered at server start, too late to register a block. The published jar has no
  implementation, so the loop is empty there. The interface lives in the driver's root package,
  not beside its implementations: NeoForge's dev launch puts main and testmod in two JPMS
  modules, and a package present in both is a split package that stops the server from booting.
- **The two loaders' event handlers are one set in `common`.** `WorldDriverEvents` (server
  lifecycle, tick, commands, the six external events) and `WorldDriverClientEvents` (client tick,
  client stopping, HUD) subscribe through Architectury's events; the loader entries keep only what
  has no cross-loader form (body factories, the NeoForge server-avatar command, the client chat
  tap's canceled variants). Three reports moved in time with the merge: `block.break` is now
  before the break on Fabric too, `block.place` exists on Fabric (player block-item placements),
  and `entity.death` fires as the death is decided. `docs/dev/loader-glue.md` has the table.
- **Architectury API 13.0.8 is a required mod on both loaders.** The driver had only the
  Architectury build plugins, so the repository's first custom block (the testmod's marker block,
  designed 2026-09-05) had no `DeferredRegister` to register through, and every event the driver
  listens to was subscribed twice, once per loader. It is declared in `fabric.mod.json` and
  `neoforge.mods.toml`, not nested: a player installs it alongside, as with Fabric API.
- **The in-game command root is `/worlddriver`; `/agentserver` is `/worlddriver server`.** `/agent`
  was the AgentDriver-era name and a two-syllable root that another mod in a large pack can claim
  too; the mod id is unique per game by construction. The NeoForge server-avatar command registers
  its own `worlddriver` literal and Brigadier merges it under the same root, which is also how the
  testmod's scene commands will join it. The old names are not kept.

- **Look before walking: `mc.bot.goto` with `plan: true`, `planId`, and `plan: "score"`.** A
  preview is a search that does NOT go through the user task chain — `setProcess` cancels the
  running process first, so a preview started that way would cut short the walk it was meant
  to inform. `PreviewSearch` runs it beside the walk on the client tick with its own thin slice
  (`pathfinder.previewSliceMs`), one at a time, and answers not with cells but with the route's
  risk in segments: where the seeing observers, the nearest mob or the regions change, a new
  segment starts, so "31 safe cells, then 21 in skeleton 1203's sight" replaces 87
  coordinates. The raw A* result is cached under the `planId` (60 s, last 8) and a goto with
  that id hands it to the walker through `WalkerPlanAdoption` before the process starts, so no
  search precedes the first step; the walker's own gate (nearest prefix node within four cells
  on dry ground) is the only distance rule, and a refused plan falls back to a normal search
  and says why. `plan: "score"` prices the caller's own corridor line with the same
  components and no search.
- **Three route events close the loop: `route.blocked`, `route.detour`, `route.exposed`.**
  Judged by `RouteEvents` once per finished deep search of an intent that declared any route
  condition; a plain goto raises nothing, as before. `route.blocked` attributes a best-effort
  search over the caller's OWN hard constraints (`Result.blockedBy`) — when a goal is walled
  in, the biggest pruner is usually `NoWater` or the capability filter, which the caller did not
  ask for — and says `budget` when the node or time budget ran out, `terrain` when nothing
  declared pruned and the budget held (the spec listed two reasons; reporting `budget` for a
  goal the terrain walls in would be a lie). `route.detour` fires past `detourAlarmRatio` (3)
  with the heaviest tax from `Search.taxTotals`; `route.exposed` names an observer the
  previous plan was not seen by, the memory living on the intent. Debounced per (event,
  culprit) by `routeEventCooldownTicks` (100). The walker keeps its last deep search's result
  and search on `WalkerTallies` for this.
- **`mc.observe.scene` overlays `sight` and `mobDensity`.** Per standable cell of the hazard
  grid, how many observers see it and how many hostiles stand within the cluster radius,
  computed at observation time by the planner's own `SightExposure` and `MobCluster` over a
  fresh `SearchScope.gather` — one judgement for the map and the route, not one snapshot (no
  search is running when a scene is observed). An optional `route` on the call takes the goto's
  `sight` / `mobs` keys; the default is the `risk: safe` preset. Rows align with the ASCII map;
  the ray budget for a grid is the larger of `sightRaysPerSearch` and eight per cell, and cells
  past it read `?`.
- **The tangent aim gets a cross-track term (`walkerTangentPursuit`).** `walkerTangentAim`
  drives the body at the path's tangent ahead of its projection, and a tangent carries no
  information about how far off the path the body is: from 1.4 blocks off it walked twenty
  cells parallel to the route it was given, in the open, while the route ran in a wall's
  shadow (`wd.routeStaysOutOfSkeletonSight`, the first scene that judged the body's line and
  not only its arrival). `PathProjection` now also yields the bearing to the path's point 2.5
  blocks ahead; past 0.6 blocks of cross-track error the aim uses it, and on the path the two
  bearings coincide, so the tuned cruise is unchanged there. The same off-path case also drops
  the trend camera: on a dry flat walk its far-node centroid overwrote the tangent and, under
  tangent mode, WAS the drive (the measured −93° was that centroid), so without this the
  pursuit bearing never reached the body. Scoped to a level stretch with a segment ahead (dry,
  the current and next node at the foot's Y, not the last node): the perp-only first cut walked
  the body off the doorway in `wd.serverStepsDownAPlanItSpentInOneTick` and lost an ore in
  `wd.serverMineHarvestBuried` — a step down and a plan's last node keep their tuned handling,
  and a buoyant body rides off its nodes legitimately.
- **Route selection has scenes on both layers.** `wd.route*` run the parser and the
  constraints on a headless body on every topology (mob cluster gap choice, skeleton sight
  with a walked leg counted by `ThreatScanner`, blocked attribution, corridor distance, rejoin
  from inside a cluster); `wd.clientRoute*` drive the verb on the real player where the client
  half exists (preview adopted and refused, preview beside a walk, the blocked event, the old
  field refused by the schema). Unit tests cover the segment cutting, the polyline cells, the
  three events' gating and debounce, and the overlay grids over a fake line of sight.

## 2026-09-05

- **A joined body that has left the player list is dropped from the body cache.** Scenes mint
  bodies under unique names, so the per-level cache in `JoinedPlayerBodies` never overwrote a
  departed one and was the last reference to every `ServerPlayer` the suite had ever placed —
  255 of them, with advancements, stats and inventory, after 300 dedicated-server scenes. The
  2 GB server heap ran out around scene 290 in two of three gate runs (`VERDICT: DEAD`, the
  arenas after it never reached entity-ticking). The cache now sweeps removed bodies before
  each lookup.

## 2026-09-04

- **The attack key is released two ticks after a walker dig stops driving it.** It used to stay
  down until the whole process ended: with the window focused vanilla mined whatever the crosshair
  crossed while the body walked on, and `breakingEdge` (which reads the key) gave every later
  break edge the 300-tick wedge leash and the anti-stuck exemption even when its approach was what
  had wedged. Holds set by AntiSuffocate or a process are untouched.
- **A full-cube block answers passability and footing without a shape join.** With
  `collisionAwarePathing` every cell asked `Shapes.joinIsNotEmpty` against the body column, and
  inside rock every cell is a full cube: a Render thread sampled mid-search sat in the index
  mergers under `isPassable`/`canStandOn`. `CellRules` returns for `Shapes.block()` first. On the
  real client the 40-cell tunnel went from 5.5 to 33 expanded nodes per millisecond.
- **A fresh plan is cut at the first leading edge the current world no longer admits.** A sliced
  search runs for seconds while the body keeps digging the plan it has; the 6000-node search came
  back with a staircase whose first riser stood on a cell the quick-start stub had dug out
  meanwhile, and the body spent fifty seconds hopping, ramming and re-searching one cell further
  back each time. `PathSmoothing.dropStalePrefix` re-evaluates the first twelve dry edges with the
  moves that made them; a stale first edge discards the result and the body keeps what it has.
- **The orbit break fires after 90° of same-direction winding, not 180°.** At the trend camera's
  ~5°/tick that was 36 ticks of circling; the far tunnel showed three full laps around a node four
  cells out before any break. One corner is at most 90°.
- **A node whose next node is stacked on it is passed only from on the column.** The
  step-pointer's overshoot re-sync read "passed" for a node 25 cells ahead whenever the next node
  shared its column (pillarUp, downBreak, swimUp: the next node is never strictly closer, and
  `overshot` only meant "far", not "beyond"). The break actuator then dug the column's block from
  8 cells out. `wd.clientTunnelsFarThroughStone` (40 cells of stone, the goal eight blocks under
  the slab's top) reproduces the orbit at the goal column that followed.
- **A break cell beyond mining reach is walked to, not dug at.** The client accepts any cell,
  breaks it locally at full progress, and the server refuses it by distance and sends it back;
  the next plan stepped down through the phantom air and the body orbited the column. The generic
  break actuator now falls through to the walk while its first solid break cell is out of reach.
- **The block-state cache is emptied at every search slice, not every search.** A sliced search
  from a tunnel spans tens to hundreds of ticks while the body digs and places; the cells it dug
  stayed solid and the cells it placed stayed air in the search's eyes until the next search.

- **Open water is crossed in vanilla's prone sprint-swim.** The walker used to tread every
  surface crossing at ~2 blocks/s: the held surface jump keeps the eyes out, and vanilla accepts
  a sprint in water only while the eyes are under. Under `walkerSurfaceSprintSwim` (default ON)
  a body with a surface node ahead over deep water sneaks under until the SWIMMING pose appears,
  keeps sinking three ticks and hovers until the twelfth so the server's echo of the shared-flags
  byte (its swim bit still off when it applies START_SPRINTING) cannot knock the pose off, then
  pulses the jump up to the waterline and cruises at ~0.19 block/tick with the eyes out. The
  cruise owns the sprint, suppresses the surface and step-up jumps, and the drowning backstop and
  the climb-out takeover yield to it. Under the cruise the step pointer and the off-path test read
  distance horizontally, since the body rides one to two cells under its nodes on purpose; the
  vertical gates had left the pointer one node behind, and the backward drive's negative impulse
  cost the sprint every two blocks. String-pulled water edges are capped at two cells, the water
  bee-line runs before the quick start. On the planner side `pathfinderDeepWaterPriced` (default
  ON) stops `HazardField` charging deep water its lethal penalty, and `waterDangerPenalty` drops
  from 12 to 3 to match the cruise. `wd.clientOpenWaterCross` (a 52-block lake) lands in 348
  ticks against 550 before; `docs/design/water-and-swimming.md` has the mechanism and the failure ladder.

- **Only the surface water cell is a lateral path node.** `canStandAt` used to accept water at
  any depth as a floor, so every submerged cell was a node A* could walk between, and four
  buoyancy predicates, eight taxes and dozens of per-move guards existed to keep it from planning
  what a floating body cannot do. Under `pathfinderSurfaceWaterNodes` (default ON) a cell with
  water over its head is reached only on a swimUp/swimDown chain; the exit out of water is the
  new `climbOutPlace` edge, legal only where the walker's climb-out takeover can really place a
  foothold (one-deep water, a floor beside, or a bank to press against) and only with a block in
  hand. `swimUp` no longer rises into the air cell above the surface, `pillarUp` no longer starts
  from water, and a dive goal is no longer snapped to the nearest standable cell. A search that
  opted into `DIVE` keeps the legacy model, since its purpose is to swim the body through with its
  head under. The executor is unchanged. Four dedicated-server scenes had staged the legacy
  fiction as their premise (a block-less swim up a +2 bank, a craft on a pool floor, a submerged
  crossing as the bug to reproduce) and were restaged. `docs/design/water-and-swimming.md` has the rules and
  the before/after table.

- **A body circling its node on dry land now turns onto it.** Under tangent drive the body
  follows the trend camera's slow heading EMA, and a heading error near 90° rotates the bearing
  exactly as fast as the EMA converges: `wd.clientGotoStartsMidAirOverWater` spent 390 ticks a
  cell away from a goal it had already reached, yaw winding from 52 to 2453. `walkerOrbitBreaksAimLag`
  (default ON) switches the EMA to the cruise alpha once twelve moving ticks have shown an error
  between 45° and 170° and the body's own yaw has wound 180° the same way; only a direction change
  or a standstill resets the count, a tick whose error dips as the raw bearing sweeps past the node
  does not (an earlier draft reset there and never fired on a 929-tick trench orbit). The
  per-repath ±180° flip stays damped as before, and a corridor detour whose trend centroid points
  elsewhere (`wd.bridgeStepTwoBypassNoPlace`) turns once at its corner and never winds.

- **The server planner and the client planner now read the same cell rules.** `ClientWorldView`,
  `LevelWorldView` and `ServerWorldView` each carried their own passability, footing and break
  pricing; `wd.clientWorldViewParity` measured 67 disagreements over 50 terrains before the
  change. All three now delegate to `CellRules`. What moved: a block that needs no tool is priced
  as vanilla prices it (dirt, logs, leaves and sand were ten times too dear on the client); the
  best tool is taken from the whole inventory, which is where both executors take it from; soul
  sand, mud, farmland, dirt path, honey and bottom slabs are floors on both sides while fences,
  walls and stairs are floors on neither; pressure plates and closed bottom trapdoors are
  passable on both. The dedicated-server suite therefore validates routes the shipped client
  would plan. `docs/design/world-view-parity.md` has the rules and the measurement.

- **A floating body holding a block places its foothold before it digs the bank.** The water
  climb-out used to send a body over deep water to the bank dig first, on the belief that a
  buoyant bob can never lift its feet clear of the surface fill cell, and only fell back to the
  pillar takeover once the dig had been given up. On the real client the belief is false: a body
  pressed into the bank rides vanilla's collision boost to feet ≈ +1.8 and the takeover places
  within six ticks of engaging. `wd.clientOneHighBankPlaceOut` measured the old order spending
  sixteen seconds on a hopeless bare-hand stone dig before that. `walkerFootholdBeforeBankDig`
  (default ON) lets the pillar go first whenever a block is in hand; the pillar's own futility
  bail still hands a bank the place cannot land on to the dig.

- **A pillar rung no longer pre-lists ceiling neighbours the body is walled off from.** The
  head-sweep that prices a breakable cell beside the rising head (a canopy gap the off-centre body
  clips) listed the cell whether or not the body could be off-centre toward it. In a one-wide
  shaft all four are walls, so one rung cost 150 plus four bare-hand stone breaks and A* preferred
  a staircase of dug notches and bridge placements; `wd.clientPillarOutOfShaft` never left the
  shaft. A side whose wall stands beside the foot or the head is skipped: the box cannot drift
  into a wall.

- **A last node that is the goal cell is spent only once the foot stands in it.** Spending it
  from 0.67 away or from the air ended the leg「path-consumed goalReached=false」with the body
  standing in the goal cell a few ticks later; half the client water scenes read that way, and
  the ladder acts on the field. `walkerHoldLastNodeUntilStanding` (default ON) holds the pointer
  on the node so the drive keeps closing onto the cell and the arrival check fires for real,
  for at most 30 ticks; a cell the body genuinely cannot stand in still ends the leg the old way.

- **An unclimbed +1 node is never spent while the next node sits straight over the body.** Both
  step-advance gates admit a +1 current node because a jump reaches a +1 beside the body, and
  could not tell that from a +1 the body has not climbed whose successor is over its head, which
  nothing reaches without a block under the feet. `wd.clientThreeHighBankPlaceOut` measured it:
  the current node was a +1 step-up beside the body and the next was the goal one block straight
  up; `within` read the step-up as reached at 0.449 horizontal and 1.0 vertical with the body
  still below it, and the pointer sat on a bridge placement whose support cell was the body's own
  foot cell, for 400 ticks.

- **A body just under the surface plans from the surface cell.** The surface search-start lift
  applied only while the eyes were above water, so a body that had just dropped into a pool
  planned from one cell under and every such plan began with a dig it would never make.
  `wd.clientFlushBankClimbOutEmptyHanded` planned a bare-hand break of the stone pool wall from
  one cell under, wedged three times on it, and only then repathed from the surface to the plain
  step-up. The lift now also applies to a submerged body within two cells of the surface; a
  diver's route is still planned from where the diver is.

- **The last path node is aimed at directly and approached at a walk.** Every earlier node is
  spent by crossing its plane, so the bob-immune path tangent that carries the body past it is
  the right heading; the last node is spent only by closing to within ~0.67 of its centre, and a
  sprinting body still on the previous segment's heading passes wider than that.
  `wd.clientGotoStartsMidAir` measured a diagonal approach at yaw 91° off the node bearing, a
  nearest pass of 0.8, and then 400 ticks of unstuck bursts and repaths around a goal the body
  had already reached. `walkerFinalNodeDirectAim` (default ON) drops the tangent on the last
  node and the sprint over its final two blocks.

- **The water pillar takeover tops out only on a rung with a flush exit beside it.** The rise
  test alone read「topped out」on a 1×1 rung one course under the rim whenever the latched
  climb node sat in the pool wall; A* then asked for a diagonal step-up off that rung and the
  body walked off it back into the pool. `wd.clientOneHighBankPlaceOut` measured a second
  climb-out and 500 ticks. `walkerPillarTopsOutAtFlushExit` (default ON) keeps the column going
  until a dry cell beside the rung can be stepped onto flush or down.

- **The water climb-out intent is read against the surface cell, not the bobbing foot.** The
  climb context armed on `cwp.y > foot.y`, which is true at the bottom of a bob and false at its
  top; a body pressed into a bank rides the collision boost through a two-and-a-half-block bob
  whose top outlasts the intent's twelve-tick sticky window, so the context was left and its
  stall counter zeroed once per cycle and the takeover never engaged.
  `wd.clientTwoHighBankPlaceOut` bobbed 180 ticks at the wall with no event in the log. With
  `walkerClimbIntentFromSurface` (default ON) a dry waypoint beside the body at or above its
  column's surface cell is a climb-out on every tick of the bob. The per-tick debug trace now
  prints the climb context's inputs on every wet tick, so the next such stall names its gate.

- **The water pillar takeover fills the column's surface cell, not whatever cell the bob is in.**
  The fill target was the foot cell whenever the locked column's foot-level cell was not water,
  which is every tick the collision boost lifts the body into the air above the surface, so the
  target climbed with the body (cell 221 wanted feet at 221.9) and dropped back with it, and the
  one tick where the surface cell was both the target and cleared was skipped by the rise
  itself. `wd.clientOneHighBankPlaceOut` measured 130 ticks of that cycle with no block placed.
  The takeover now reaches down to the water under the foot and pins the target to the surface
  cell; a body grounded on its fresh rung still fills its own foot cell.

- **A floating body may plan a step-up onto a flush bank.** `StepUp` refused every source cell
  that was floating water, so the only way A* could leave a pool whose rim sits level with the
  surface was to dig the rim down, which a floating body does at a fraction of its grounded
  speed. Vanilla boosts a swimming body that collides with a block (`LivingEntity.travel`,
  +0.3 up), and `wd.clientFlushBankClimbOut` measured the real client mounting the bank with it.
  The move is allowed from the SURFACE cell only, onto a dry cell with dry head room; submerged
  ascents stay forbidden. Paired with it, the walker no longer consumes the final node while the
  body is still airborne over it with water behind: `WalkerTickProgress` waits for a sole on solid
  before reporting arrival, so a leg that ends in the last hop of the step-up lands before it
  says『arrived』.

- **Any JVM flag can be handed to every loom game JVM, gates included.** `-PworlddriverVmArgs="…"`
  splits on whitespace and adds each token to every `loom.runs` entry, the way the JDWP hook does.
  The occasion was a client that never opened its window on a Wayland desktop: LWJGL's bundled
  GLFW spins forever in `waitForVisibilityNotify` under Xwayland, and the fix is a patched
  `libglfw.so` selected with `-Dorg.lwjgl.glfw.libname=…` — a flag the run configurations had no
  way to take. Written up in `docs/dev/running-the-client.md`.

- **Every loom game JVM can be started with a JDWP agent, StageWright gates included.**
  Setting the project property `worlddriverJdwp` (`-PworlddriverJdwp=5005`, or the env var
  `ORG_GRADLE_PROJECT_worlddriverJdwp`) adds `-agentlib:jdwp=…,server=y,suspend=n` to every
  `loom.runs` entry. StageWright copies the run's `jvmArguments` into the game processes it
  launches, so the same switch reaches `runClient`, the `journey*`/`rehearsal*` tasks and the
  dedicated-server gates. Off by default; `0` lets the OS pick the port, which the two-process
  topologies need. It is a Gradle property rather than `JAVA_TOOL_OPTIONS` because that variable
  also hits the Gradle daemon (port clash) and never reaches a game forked by a daemon that was
  already running — the coverage hook measured that as 0% on 2026-07-19. Attaching, the
  dedicated-server watchdog, and the two debugger front-ends are written up in
  `docs/dev/debugging.md`.

- **Afloat in one-deep water the pillar takeover places its first rung beside the body.** In a
  flowing layer higher than 0.4 the jump key swims rather than jumps (LivingEntity.aiStep: in
  water and not grounded → jumpInLiquid), so the body hovers between y+0.24 and y+0.96 and vanilla
  refuses a block that meets its box; `wd.clientFlowingTrenchPlaceOut` measured fifty ticks of
  「cleared」at .95 and no rung, then 646 ticks to the bank through the dig fallback. A neighbour
  cell at foot level is clear of the body's box (chosen with a 0.1 clearance margin — a click on a
  cell the body already overlaps by 0.09 never lands), its floor is the click support, and once it
  is solid the forward press rides the collision boost onto it; standing dry the ordinary
  ground-jump pillar continues under the body's own centre. The keys turn anticipatory from that
  point — a key read this tick is the state set last tick — so a body landing on its rung does
  not jump again with the swim's momentum still in it, and the climb intent is allowed to flicker
  until a flush exit, the ceiling or futility ends the mode. `walkerShallowWaterSideFoothold`
  (default ON); the scene now reaches the bank in ~235 ticks.

- **A flush exit has to lead somewhere.** The top-out test accepted any dry standable neighbour,
  so two side footholds a tick apart read as shore one course up and the takeover let go three
  courses under the bank. An exit cell now needs a dry standable neighbour of its own beyond the
  body, and a rung this climb-out placed itself never counts.

- **Topping out of a water climb-out resets the aim's low-pass state.** The takeover pins the
  heading for the whole climb while the EMA keeps smoothing toward nodes the body never faced, so
  the first dry walk started up to 180° off; on dry land the tangent drive follows the camera EMA
  (α 0.08), which closed on a node bearing that rotated as fast as it turned, and the body orbited
  the node a block out for four hundred ticks (`wd.clientFlowingChannelPlaceOut`: yaw wound from
  69 to -817). `walkerClimbOutResyncsAim` (default ON).

## 2026-08-29

- **A ladder that did not finish reported success, and the rung it dropped left no trace.**
  ladder-22 passed rungs 1–13, entered rung 14, walked the corridor's first leg for four minutes,
  and then the suite logged `suite over (finished=false, connected=false) — closing client`. The
  build printed BUILD SUCCESSFUL and exited 0. The archive holds no `wd.journey14BlazeRod` row at
  all — not a FAIL, not a timeout, nothing — so every reader keyed on that scene reports 「这一趟没
  走到走廊」, which is indistinguishable from a run that never got there. Two separate defects sit
  behind one line: the suite knows it is unfinished (`finished=false`) and does not redden the
  build, and the client dropped its connection partway through rung 14. Until the first is fixed a
  green ladder is not evidence the ladder ran, and until the second is, the corridor work below has
  never had one complete pass to be judged on. Per-rung wall-clock for the record: rung 12 at
  649 766 ms and rung 11 at 518 423 ms account for 27 of the run's 42 minutes.

- **Leg 5's waypoint is reachable, and 「the column has no floor」 was never a claim that it isn't.**
  The corridor's fifth leg has been read as unwalkable because `wp5 74,41,97` audits as 「本格空且
  脚下也空」. That row is about a COLUMN; the goal is `Goal.Near(74,41,97, radius=2)`, a SPHERE — two
  different quantities, and the ladder log settles which one decides. Over that leg the pathfinder
  ran **117 searches**, and one of them came back `reached=true steps=36 end=74,41,95`. The goal was
  satisfied. `74,41,95` is a standable cell two blocks from the waypoint, measured rather than
  surveyed, and it is available to a re-bake now.

  What actually defeats the leg is COST, and the two budgets in the log answer different questions.
  **113 of the 117 searches ran at `maxNodes=600 maxMs=80` and every one hit the node cap** — but
  that is `BotConfig.pathfinderQuickNodes`, the PROGRESSIVE QUICK-START STUB, a deliberately
  frame-sized best-effort search that runs while the real re-plan time-slices behind it and is
  superseded by `adoptPath` when that lands. A stub returning `end=none` on hard terrain is the stub
  working, not a budget being wrong, and reading 113-of-113 as 「the inline budget is off by two
  orders of magnitude」 mislabels the quantity. What it measures is that the terrain is hard.

  **The defect-relevant number is the other four.** The full searches (`maxNodes=100000`, and
  `maxMs=Long.MAX_VALUE/2`, i.e. no clock at all) ran 3.9–5.1 s; **three of the four hit the 100 000
  cap and the fourth reached at 88 646 expansions.** The corridor's hardest leg needs 89 % of the
  entire node budget, so it fails most times it is asked — that is the open-sky fan-out this file's
  probe javadoc already describes, arriving one leg earlier than anyone had looked.

  ⚠️ Two things this does NOT establish. The longest path leg 5's heartbeats show the walker holding
  is eighteen nodes and the 36-node one never appears — but heartbeats sample every 200 ticks, so a
  short-lived plan can fall between them, and `adoptPath` is explicitly built to fast-forward a plan
  whose start the body has left. 「The successful plan was discarded」 is a hypothesis with one
  sample and a documented mechanism against it. What is a distribution, and stands: three of four
  full searches cannot solve this leg.

- **The audit says where to aim instead, not just that the waypoint is broken.** Six of the
  seventeen corridor waypoints report 「本格空且脚下也空」, and that row is a claim about a COLUMN —
  it was being read as 「无论寻路怎么改都走不到」, which is a claim about a neighbourhood nobody had
  looked at. Each broken waypoint now also gets its nearest standable cell, its true 3D distance,
  and the name of the block under it. A cube of half-width 8 is scanned and candidates are ranked by
  3D distance, which reconciles the two shapes with an arithmetic fact rather than a hope: **when
  the winner lands at `d ≤ 8`, the sphere of radius `d` is entirely inside the scanned cube, so
  「最近」 is literally true**; past that the row demotes itself to 「扫过的格里最近的」. The floor is
  named and asked about lava separately, because a netherrack ledge with lava lapping at it is
  standable and lethal, and 「可站」 alone would send a re-bake at it.

- **The fire verdict's argument was right by luck, and now is not.** 「Whichever leg owns the blows,
  some census precedes them」 reads like an argument and is false in the direction that matters: had
  `66,43,66` belonged to leg 2, leg 3's census would have been written *after* it, and leg 2's own
  box (`x 31–63`) does not reach x=66 — that blow would have had no census at all. The attribution
  now comes from two independent fields. **Position:** `wp2.at` is `61,43,66` and `wp2.track.direct`
  reaches no further east than `57,43,55`, so leg 2 was never at x=66; leg 3 runs `61,43,66 →
  71,43,69`. **The clock:** `death.blow`'s `@N` is a segment tick and `hp.trace`'s write order runs
  `t161 → t28 → t12`, resetting twice, so those three blows are in three different segments. That
  fixes `t28` on leg 3 and `t12/t52/t114` on leg 4, and each leg's census is written from `.from`,
  which is the previous leg's arrival. The verdict is unchanged; only now it is earned.

- **The corridor's fire is lit after the leg is planned, not before.** The census added yesterday
  got its first ladder run, and it answers the question it was built for: **(b)**. That run took
  four `inFire` blows at `66,43,66`, `70,43,69` twice and `71,43,69`; every cell a 0.6-wide box at
  those positions can overlap lies inside leg 3's census box (`x 60–72 / y 42–44 / z 65–70`) or
  leg 4's (`x 69–73 / y 41–44 / z 67–86`), and **both rows were written before their leg moved and
  both read `0 个火格`**, over 234 and 400 scanned cells. So the repair is a replan trigger. Taxing
  the cells beside fire — what family (a) would have asked for — would have been aimed at a world
  that was not there.

  Two things the answer does not carry. It does not name the igniter: `inFire` in the Nether can
  only come from `BlockTags.FIRE` (lava is `lava`, magma is `hotFloor`), so the damage type settles
  *what* hurt the body and says nothing about *who* lit it — a ghast and fire spreading over
  netherrack are both still open. And it does not explain the rung: that run still failed rung 14,
  by walking leg 5 for 2 403 ticks and dying of accumulated fall damage. Fire cost it four of
  twenty points.

  **The field that looks like the fire signal is not it.** All four blows appear in `hp.trace` as
  `身处=air` with no `着火` stamp — centre in air, box in the fire, never set alight. `身处` answers
  「which block is the body's centre in」; only the damage TYPE answers 「did fire hurt it」. A reader
  keyed on `身处=fire` (which is how the earlier death read) sees none of them.

- **`death.blow` says when it is showing you a subset.** It keeps the most recent eight and dropped
  the rest without a word. The run above had nine drops in `hp.trace` and eight rows here, and the
  one that fell off the front was `−8.0→12.0@161`, **the largest single hit of the run** — the one
  that began the decline the other eight finished. The end that gets dropped is the oldest, which
  is where an initiating hit lives, so the new 「更早还有 N 次没列出」 clause is the pointer that
  sends a reader to `hp.trace`. Same discipline the fire census already followed.

- **The waypoint audit counts its own table instead of spelling the number.** Its headline said
  「十八个」 while the table had held seventeen since a waypoint was deleted on 2026-08-22, so for six
  days the row disagreed with the rows beneath it and with every leg's 「第 N/17 個」. A hard-coded
  count in an evidence row is a snapshot of what its author believed; the array is the measurement.

- **A drowning body stands up before it digs its way out.**
  `DrownEscapeChain`'s vertical arm held jump on every tick and broke the lid in the same tick, so
  the body hovered instead of resting on whatever it stood over. Vanilla's `Player#getDestroySpeed`
  divides the rate by 5 off the ground and by 5 again with the eyes in water, and this arm was
  paying both. Measured on the real client body, integrated topology, in
  `wd.drownEscapeClientBreaksTheLidWhenOpenWaterIsWalledOff`:
  one dirt lid cost **380 ticks** at `盖.着地率 = 3/380`, with
  the floor right there: `盖.脚下 = stone`, body parked at y=208.235 over a floor whose top is
  y=208.0. **0.235 blocks of hover**, and bare-hand dirt is ~15 ticks, so 15 × 25 = 375.

  The air budget is what made that fatal rather than merely slow. Latching at
  `drownEscapeAirThreshold` (100) buys roughly 300 ticks of life — 100 air, then 20 HP at 2 damage
  per 20 ticks — so a 380-tick escape loses the race it exists to win. Releasing the jump while a
  break is in progress drops the body those 0.235 blocks, `onGround` becomes true, and the same dig
  costs a fifth.

  The walker had been pricing digs this way the whole time. `WalkerTickClimb`'s hopelessness gate
  normalises stance with「off-ground ÷5 always undone (the bot can always ground — ashore or on the
  basin floor)」, and its own note records the field measurement behind it: the same stone bank cell
  is 150t dug grounded ashore yet 750–3750t sampled mid-bob. One subsystem priced digs assuming the
  body can ground; the other never grounded.

  Guarded on the cell under the feet, and the guard is geometry rather than caution. `RISE_PROBE` is
  half a block and it lifts the body's own box, so in a two-tall pocket a grounded body still finds
  the lid and the release costs nothing. Over deeper water the body would sink out of that reach,
  lose the lid, and oscillate with the break progress reset every cycle — so there the jump stays
  held. `wd.drownEscapeClientKeepsFloatingWhenThePocketIsDeep` is that negative arm's control: its
  dig time must not move while its shallow twin's falls to about a fifth.

## 2026-08-28

- **A drowning body is steered only at open water it can actually swim to.**
  `DrownEscapeChain`'s lateral arm picked its target by scanning Chebyshev rings for a column that
  can surface — a question about the DESTINATION, with nothing anywhere asking whether the body
  could get there. It killed the real ladder of 2026-08-26 at rung 9. The body sat in a 1×1 pocket
  at 81,59,82 under a dirt lid; the scan chose 81,59,80, which genuinely surfaces; 81,59,81, the
  one cell between them, is stone. The picked column was not even standable — its head cell
  81,60,80 is stone as well — so「can it surface there」had been answered for a body that could
  never have stood there.

  ```
  [drownEscape] CAPPED lid — lateral swim to open water dir=0,-2 pos=81,59,82 air=100 水平速度=0.0000
  … the same row for 532 ticks, position unchanged to the digit, air falling to −19
  hp.trace  掉血 10 次、回血 0 次，10 次全部 @81,59,82 脚下=water 身处=water
  ```

  That row exists because the same arm did the same thing on 2026-08-23 and the log said only
  `PREEMPT`; the field added then was horizontal speed, precisely because「held forward and did not
  move」and「was never asked」read identically without it. This run answered it: asked, and did not
  move.

  A false positive here does not merely fail to help. `dir == null` is what sends the body to the
  lid-break, the arm this class documents as always-escapable — so naming an unreachable target
  withholds the fallback as well. The scan is now a four-way breadth-first search over the body's
  own level, through cells the BODY fits in (foot and head, water or passable, non-hazard), bounded
  by the same radius, returning the FIRST STEP of a route rather than the bearing of a destination.
  No diagonals: a 0.6-wide body does not fit through the gap between two solid cells, so a diagonal
  step is a direction no body can travel. Unreachable-but-breathable is now its own logged outcome,
  naming the column, so the next reader of a drowning death does not have to open the region file
  to learn which of the two dead ends it was.

  ⚠️ What this does **not** claim: that the body would have survived. That race has since been
  measured on a live body and the escape **loses it**.
  `wd.drownEscapeClientBreaksTheLidWhenOpenWaterIsWalledOff` stages the death's own geometry — 1×1
  pocket, dirt lid, a breathable column two cells away with stone in between — and the body does
  turn to the lid and does break it, in **379 ticks**.
  From the moment this reflex arms (`drownEscapeAirThreshold` = 100) a body has about 290: 100 ticks
  of air, then 19 hit points at 2 per 20 ticks. So the same body in the same pocket still dies; what
  changed is the manner, from pressed motionless against rock to digging and running out of breath.
  Closing that gap is a separate change — the entry threshold is deliberately far below the idle
  float's 240 so a planned dive is not preempted, and it can only be raised for a body that is
  capped with no lateral route, which is precisely the case this release taught the scan to name.

  The scene pins air below the threshold for its whole run, so its 379 is a DIG time and never a
  survival result; the arithmetic against 290 is recorded beside it as a value, not asserted.

## 2026-08-27

- **A corridor leg now records the fire that was there before it moved.** Rung fourteen burnt off ten
  of its eighteen hit points and the archive cannot say why, because the two explanations left call
  for opposite repairs and no column separates them. The planner is not one of them: `isHazardState`
  answers true for the `#minecraft:fire` tag, every real `WorldView` delegates to it, and
  `canStandAt` refuses a hazard foot cell — so a body whose `blockPosition` was a fire block either
  left its plan or met fire that postdated it. A ghast fireball places fire blocks, which folds
  「a ghast did it」into the second family rather than adding a third.

  `JourneyFireCensus` is that column. It is read on the server thread before the settle, so it
  describes the world the search planned against, and it prints the CELLS: a coordinate can be
  compared against a burn coordinate and a yes/no cannot. The detour re-ask takes a second census,
  and because it starts where the detour left the body the two boxes overlap rather than coincide —
  a cell inside both, absent from the first and present in the second, is dated after the plan.

  It scans a box, not a route, and says so in the row. No pad makes a box into a path, so an empty
  census means「no fire in this neighbourhood when the plan was made」and never「the body met no
  fire」. Its gate is four arms, because the failure that matters is silence: an instrument that
  always came back empty would pass three of them and would answer, every time, the family whose
  repair is a replan trigger.

  Poisoning it published its own arithmetic error. The positive control asserts the number of cells
  looked at, the pre-registered value was 7×3×3, and the census answered 81 — the pad grows the long
  axis on both ends too. The instrument was right; the expectation was not, which is what a control
  carrying a NUMBER rather than a `> 0` is for.

- **The real ladder reached the Nether — thirteen rungs, ten frame cells of ten, no staging.** The
  three runs before it all stalled at eleven with the ring eight cells cast. What moved is the top
  pair's aim, and the mould site is picked per run, so the comparison is only readable because one
  of those stalled runs happened to draw the same one — both began at `4,56,20`:

  ```
  8/10, red   cast8.here.noAim      2 候选（5,60,20 / 4,59,20）
              cast8.raiseVeto       验得过 0
              cast8.raiseOffTheFlight  只有楼梯那一柱 2,20 …别无选择 —— 抬升多半会被冲下来
              → 塔在水里 → raisedY = 59/59（不是同一柱）→ picks 落进 0,60,20

  10/10,green cast8.here.noAim      4 候选（多出侧邻 4,60,21、4,60,19）
              cast8.raiseVeto       验得过 1
              cast8.raiseOffTheFlight  楼梯那一柱 2,20 也验得过…改用 3,20（落脚 3, 59, 20）
              → 台阶垒在水外 → raisedY = 60/59（同一柱）→ stand.3 否决计数 {}
  ```

  More than one commit separates the two, so this is a same-site comparison with the mechanism
  visible end to end, not a single-variable experiment.

  The two extra candidates are the side neighbours the pour gained when its two candidate tables
  merged into `JourneyPour.aimCandidates`; until now that widening had a gate and no run that
  exercised it. `POUR_ROW_SLACK` also earned its keep for the first time on a real climb: the body
  finished a row high (`60/59`), which the bound allows, and the stand it then found had an empty
  veto census.

  Rung fourteen died in the Nether and its evidence is complete: the route crossed fire
  (`t21 −1.0→13.0 @71, 43, 70 … 身处=fire 着火160t`), seven hit points burned off with
  `回血 0 次` because `death.food = 6/20` is below the 18 that natural regeneration needs, and a
  piglin took the last four.

  The hunger half of that is not a missing call. Rung six hunted one cow for five raw beef, and
  rung ten ate all five to clear the gravel (`gravel.feed.bite0` … `bite4`, `饱食 7→20`, the last
  trace ending `手里=minecraft:air`). Nothing between there and the Nether restocks, so by rung
  thirteen the body is already reading `饱食 9/20 ⚠️ <18，自然回血不会发生` with an empty larder —
  the ladder spends its whole food supply four rungs before the one that needs it.

  `death.leg` is worth reading beside `hp.trace`, because it says so itself:
  `fortress.wp5.band（写它时是本段第 173 tick）；死在本段第 8 tick —— 写它的 tick 比这个大，就说明
  最后一条证据属于上一段`. The fire was taken on an earlier leg than the blow that finished it,
  and the row that carries the death is not the row that explains it.

- **The rung walks up the staircase it just built.** `JourneyRamp#lay` finished by issuing one
  `Goal.Block` at the TOP of the flight, and out of a hollow alcove A* is free to answer a cell
  three rows up by going over the rim instead of up the steps. Measured twice on the same shape.
  2026-08-25, `wet.8`: five placements in, the flight complete, and the `goto 3,60,20` that followed
  walked WEST out of the alcove and finished on the surface at `-5,65,20`, 9.85 blocks off — the
  fold rule that came out of that run fixed the PLANNER and never touched this leg. 2026-08-27, the
  real ladder's rung 12, cell nine of ten:

  ```
  cast8.lift.flight     = 3 级：2, 56, 18 → 3, 57, 18 → 3, 58, 19（壁龛地板 y=56，身体 1, 57, 19）
  cast8.lift.laid       = 3/3 级垫好了（身体 1, 57, 19，停在 FINISHED）
  cast8.lift.rampedY    = 57/59（停在 1, 57, 19，要的落脚格 3, 59, 19，不是同一柱）
  cast8.liftTower       = 楼梯到 y=57 就修不上去了，交给塔兜底
  cast8.lift#11.verdict = 没垒成 —— 落在 0,19 而不是指定柱 1,19；脚下 air 不是地板
  ```

  Every course went in and the body moved zero cells. Everything after that row is downstream of it:
  the tower it escalated to drifted into `0,19` and deadlocked on two mutually inverse column
  rewrites, and the pour that inherited the height fired three times from four cells outside the
  alcove — all three correctly refused by the pour's own ray gate, and the ring stopped at nine
  cells of ten. The single `walkTo(landing)` still runs first and is still what normally arrives
  (`cast7.ramp.rampedY = 58/58（… 同一柱）` on that same run); only when it does not does the rung
  now walk the courses one at a time, each of which is a single step from the one below it and so
  has no room to leave the alcove. It stops at the first course it cannot reach and says which.

- **Every aim row now says whether the body had landed.** A ray from an airborne eye is not the ray
  that was verified, and no other field in those rows could see it. Ladder-18's rung 12 died on
  exactly that: `recover6` aimed with eye y=60.48 while `blockPosition()` reported `3,58,19` —
  60.48 − 1.62 = 58.86, most of a block above the row it thought it was on and still falling — and
  the extra 0.86 put the frame cell `4,60,19` on the line to the water in `4,59,19`, which from a
  resting eye at 59.62 is not on the line at all. The row that already existed,「settle 这两 tick
  里眼睛挪了 0.25 格」, cannot answer it: eleven of that run's twelve aims drifted 0.10–0.30 too and
  every one of them ended on an integer row. **Drift is not the discriminator; where the feet ended
  is.** `eyeNow` now prints the feet's y, whether it is on an integer row, and `onGround` — the pair
  deliberately, because they disagree: `onGround` describes the last `move()` and lies in both
  directions, while an integer feet-y is geometry and says nothing about support over a slab.
  Gated by two more checks on `wd.journeyScoopPrintsTheHandItFiredWith`; poisoned, exactly those two
  went red.

- **The scoop's use now prints the hand it fired with and the ray it fired.** The pour has had
  `atUse` all along — both bodies' selected slot, both eyes, and the ray in BOTH fluid modes, taken
  at the instant of the use — and it is what makes a pour that did nothing debuggable. The scoop had
  none of it. So ladder-18's `recover6.miss.3 = minecraft:water_bucket 0→0 … 射线停在 4, 59, 19
  Block{minecraft:water}` had three authors and no row separated them: the acting hand was not the
  bucket (`recover6.hand = minecraft:cobblestone`, `hand#2` the bucket, one settle apart), the cell
  was water but not a source, or `BucketItem`'s own `SOURCE_ONLY` clip is not the ray this file's
  instrument fires. `spendTheBucket` now calls the same `JourneyHands.handsAtUse` the pour calls,
  and `.miss.*` prints the target cell's source flag and fluid level **as the use packet goes out**
  beside the one three ticks later. The pair is the point: a fill that WORKED also removes the
  source it took, so the old「现在是 …」reading gave success and failure the same answer. The row
  says `发包` ("packet sent") rather than `开火` ("fired") because that is when it is sampled — the
  server runs `BucketItem.use`
  a round trip later and water re-ticks every five, and a row that named a moment nobody sampled
  would invite arithmetic on it.
  The gate is `wd.journeyScoopPrintsTheHandItFiredWith`, and it drives the production entry
  `JourneyFill.fillFrom` rather than a hand-rolled use — its neighbour
  `wd.journeyScoopsPastItsOwnObsidian` calls `handsAtUse` itself, which is exactly why it stayed
  green over this hole. Poisoned: RED with three failed checks and `实到 null`, while the two that
  watch the path itself stayed green — the fill still ran and still filled.

- **The step aside picks the nearest stand that is not the body's own cell, and picks it the same
  way every run.** `stepAsideFor` used to take the plain nearest stand and hand back null when it
  turned out to be the cell the body already stood in — throwing away every other legal stand in the
  corridor. In the alcove the bottom step has two neighbours exactly one cell away, and the body
  occupies one of them, so which one `builderStand` called「nearest」 was decided by `Set` iteration
  order. The corridor arrives as `Set.copyOf(...)`, whose `SetN` iteration order is salted once per
  JVM: the same code, the same world and the same staged body gave a different answer per run.
  `wd.rampSeesABodyOnlyPartlyInTheCell` measured it as a coin flip — nine archived runs, five red,
  with `staged=` and `要垫的是` (the support cell it meant to lay) byte-identical in all nine.

  Two halves, because「set iteration order decides behaviour」is one defect: the body's cell is now
  struck out of the search rather than vetoed after it wins, and ties are broken by `compareTo`
  instead of by whichever cell the iterator reached first. The second half is what makes a ladder run
  comparable with the one before it — this path used to stand somewhere else each time.

  The arena stopped rolling the same dice: it seals the neighbours tied with the body's cell, so the
  old nearest-then-veto is now certain to fail. Poisoned, the arm goes red at C with `aside=null`
  and the liveness row reading `不排除自身格时最近的是 257696, 220, 99998` — the body's own cell.
  Restored, `aside=257697, 220, 99998`.

- **「The body is in the way」 is now asked of the body's box, not of its cell name.**
  `JourneyRamp.layWhereItStands` classified with `support.equals(body)`, and a player's box is
  0.6 wide against a 1.0 cell — so a body a fifth of a cell off centre is inside the cell next door
  while `blockPosition()` still names the one it came from. Vanilla's `isUnobstructed` refuses the
  placement either way; the loop then called it `REFUSED`, and `stepAsideFor` spends its one
  step-aside on `BODY_IN_THE_WAY` and nothing else. The remedy was present, correct, covered by its
  own scene — and unreachable from the case it was written for.

  Measured on the third client rehearsal, 2026-08-26, at the tenth and last cell of the ring, with
  the same run's cell six as the control:

  ```
  water9.ramp.step.0 = 3, 56, 18 垫不上（… 但身体自己的碰撞箱压在这一格里 …
                       身体精确位置 2.88/56.00/18.78），身体 2, 56, 18
  water9.ramp.laid   = 0/4 级垫好了（身体 2, 56, 18，停在 REFUSED 3, 56, 18）
  cast6.ramp.laid    = 0/2 级垫好了（身体 2, 56, 17，停在 BODY_IN_THE_WAY 2, 56, 17）
  ```

  Cell six laid nothing, was named `BODY_IN_THE_WAY`, got its step aside and passed. Cell nine laid
  nothing over an obstruction 0.18 of a block outside its own cell, got nothing, and the ring ended
  9/10. The box question was already in this file — `whyNotLaid` has asked it since it was written —
  but it asked it in an evidence STRING, downstream of a decision already made.

  `wd.rampSeesABodyOnlyPartlyInTheCell` stages exactly that straddle and its control moves the same
  body back to its own centre, where the same course lays: the refusal is a property of where the
  body stands, not of the world.

- **A lift now walks the body back down the staircase before planning one.** `JourneyPour`'s
  `liftInPlace` handed `JourneyRamp.buildTo` a landing whenever the body's own column could not fire
  the pour, and `buildTo` plans its flight from the alcove FLOOR — then walks the body to stand
  beside the bottom step. That walk asks for a coordinate, and from the surface it does not arrive.
  Both client rehearsals of 2026-08-26 died that way, one at ring cell 8 and one at cell 9:

  ```
  cast9.lift.stand      1,64,22 → 2,56,20（现在不在足迹上）
  cast9.lift.standShort 没走到 2,56,20，停在 -2,65,23      ← further away than it started
  cast9.lift.laid       0/3 级垫好了（… 停在 OUT_OF_REACH 2,56,22）
  cast9.picks.1         1,65,26 oak_log face=south → 落进 1,65,27   ← the ray hits the body's own feet
  ```

  Not a budget: `standShort.probe.head` prints a solid field of `+`, so headroom is not the refusal.
  The descent has a NAMED route — the same distinction `JourneyStairwell.goUpToThePool`'s javadoc
  draws for the ascent — and the raise side already takes it: in the same run, `raiseRowTooHigh` sent
  its body through `returnToTheForge` and got it back to `raiseRowRetry.returnedY = 57`.

  The bound is the pour's own `POUR_ROW_SLACK`, and three measured cells separate on it cleanly:
  cell 8 of run 1 (+5, failed), cell 9 of run 2 (+5, failed), and cell 8 of run 2 (−3, **passed**,
  and must not be disturbed). That passing cell is also what retired three long-standing suspects —
  `here.noAim`, `raiseVeto 验得过 0` and `ceilingTax` all appear in it byte for byte, on the same
  body, in the same run, so none of them is a cause.

- **A rung now says whether the head ever went under, how low the air got, and who held the channel
  while it did.** `JourneyDrownWatch` latches those three per tick and `JourneyRig` writes them as
  `water.drown` on every heartbeat and again at `reach`. The question it answers —「did a drowning
  reflex ever drive?」— had been asked of `BotApiImpl.armedReflexes()`, which enumerates six COMBAT
  flags and says nothing about drowning at all; its silence was read as an answer. Registration was
  never the doubt (`DrownEscapeChain` is registered in the very scheduler the rig drives through);
  OCCUPANCY was, and the two want opposite fixes.

  Latched per tick rather than sampled per heartbeat because the heartbeat is 200 ticks and the
  window is the 100 between `drownEscapeAirThreshold` and an empty bar — a 200-tick sampler over a
  100-tick window misses more often than it catches, and the miss reads exactly like「the reflex
  never held」. The channel is polled at 5 Hz, the rate `mc.bot.status` is already answered at over
  RPC. The row is written even when the body never went under, because「从没没过顶」is the positive
  control that separates「the instrument ran and saw nothing」from「the instrument was not in this
  build」 — a confusion that had just cost rung 12's post-mortem its only discriminating field.

  Its own class rather than four more fields on `JourneyRig`, which sits at the 3000-line budget the
  gate only lets shrink; paying for an instrument with the readability of unrelated code is the
  trade that budget exists to refuse.

- **The ascent out of the stairwell now tells its start cell, with the same function the descent's
  end is told by.** `JourneyStairwell.goUpToThePool`'s `.up` row printed only「here → stair top」.
  The two ends of one staircase were reporting to different standards: `walkTheFlight`'s `flightEnd`
  LIFTS the down route's last waypoint off the stair foot when that cell cannot be stood on
  (「楼梯底站不了：… 身处 water …」), while the ascent simply begins wherever the body is — and on
  the fatal shape of `lava2.upStopped` that is the very same flooded cell, `2,56,20`. Whether
  starting there is what stops the climb is not decided by this; what is decided is that the two
  ends can now be compared.

- **Every portal-ring cell now marks its own start, so a run that dies mid-ring says which cell it
  never began.** `JourneyPortalRung.castCell` writes `frame.roll.{i}` at the head of cell `i`'s
  chain — the lowest absent index is the answer, and it is written ten times or fewer, never zero.
  Every other per-cell row (`cast{i}.*`, `recover{i}.*`, `tools.{i}`) is produced by a step that has
  to succeed far enough to produce it, so a dead run used to leave a ragged key set and the reader
  had to infer the distance from which rows happened to be missing — three different key shapes for
  one question. `frame.cast` answers the same question only at the END, and a run that never reaches
  the end never writes it.

  First outing, on the real ladder: `frame.roll.0`–`.8` present, `.9` absent, and the rung's own
  verdict named `4, 60, 19` — which is exactly the cell `frame.roll.8` had recorded starting on.

## 2026-08-26

- **A pour is now judged by the cell the fluid lands in, not by the block the ray hits.**
  `JourneyCast.pourInto`'s line guard compared `hit.getBlockPos()` against the bed under the target
  and nothing else, while the comment fifteen lines above it stated the assumption it never
  checked —「the fluid goes into the cell in front of the face it hit — which is the water cell
  above」. Vanilla `BucketItem.use` empties every non-water fluid at
  `blockpos.relative(direction)`, so the hit FACE is half the answer and the guard only ever read
  the other half.

  Measured on the real ladder: rung 11 stood at `3,60,63` — two rows BELOW its target `3,62,63`,
  which `Goal.Near(water, 2)` admits because it measures in 3D — read
  `cast.picks = 3,61,62 dirt face=south`, was waved through, spent the run's only bucket, and cast
  obsidian at `3,61,63`. `obsidian.anywhere` recorded that cell byte for byte while the assertion
  read the chosen one and found water, so the rung reported「casts obsidian in the chosen cell
  (false)」 — the failure mode this very method's javadoc names as the worst one. The passing control
  differs in exactly one row: `face=up`.

  Three changes, and the second is the one that matters. `JourneyFill.bucketPourLandsIn` is a new
  pour-side predicate returning the landing cell; its javadoc says why it must NOT be merged with
  `bucketLineLandsOn` (filling takes fluid out of the hit block, so the face is irrelevant there
  and comparing the block is right). The re-pick guard in `approachAndPour` now asks the pour's
  question instead of the fill's — it was calling `bucketLineLandsOn`, which is what approved
  `3,62,62` in the first place, so leaving it would have kept it choosing exactly the cells the
  new final guard must refuse. And `pourInto` gets the hard check adjacent to the use, because
  `approachAndPour` falls through to a pour once its retries run out.

  A mismatch routes to a WALK, never to the clearing branch: when the ray lands on the bed with
  the wrong face the block in the way IS the floor holding up the target water, and mining it
  would drain the pool being poured into. The bed therefore joins `bed.below()` in the
  never-clear set, and the retry tightens `Goal.Near` from radius 2 to radius 1 — which is not a
  guess but the geometry: radius 1 admits feet no lower than the bed's own row, hence an eye above
  the bed's top face, hence an `up` hit. A retry at the same radius settles in the same cell.

- **The raise that walks to a pour column now pays a toll for leaving the alcove.**
  `JourneyPour.raiseTo` hands `walkToColumn` a `CostModifier` charging `JourneyTerrain.LIP_TAX`
  (300, against 10 for a plain walk edge) for every step above the alcove's own ceiling —
  `JourneyRamp.floorOf(forgeCorridor) + JourneyForge.ALCOVE_HEIGHT`, which is y=63 for rung 12.
  Nothing is forbidden: it is a tax for the reason `JourneyTerrain#avoidTheRim` already argues at
  length, that a constraint turns「expensive」into「no path」and the recoveries downstream are
  written for a body that arrived badly, not for one that never arrived.

  The occasion is that `Goal.XZ` ignores Y, so the surface cell of the target column belongs to
  that column and — seen from a shaft floor twelve rows down — is its cheapest cell. The body was
  taking it: three separate bodies ended a raise on grass. Measured over four runs of
  `runRehearsalIntegratedServer` on the real client player, counting raises that ended above the
  ceiling: **2 of 4 without the tax (`cast7 = 64`, `cast8 = 65`, both net +7/+8 and both followed
  by a `raiseRowRetry`), 1 of 14 with it.** The legs the tax is not attached to did not move —
  `lava.arrivedY = 66（起 63，净升 3），脚下=grass_block` is byte-identical across all four runs.

  Two runs of the three taxed ones died (drowning at `2,56,18`, lava at `-15,61,14`) where the
  single control run did not, and that comparison is **not** attributable either way: one control
  run cannot carry a rate, and the lava death's chain crosses legs — the fire was lit 1519 ticks
  into one leg and the body died 38 ticks into the next. That is what `death.leg` (below) exists to
  answer next time.

- **A death now records which leg it happened in.** `JourneyRig#bodyDied` writes `death.leg`: the
  last row `evidence` was deliberately asked to write, plus the leg tick it was written at.
  `death.driving` only ever answered the verb (`goto`), never the occasion. The per-tick heartbeat
  rows (`futileGate`, `walkerCensus`, `body.vitals`) write into the map directly rather than through
  `evidence`, so they cannot overwrite the leg's own tag every 200 ticks. A write tick larger than
  the death tick is the tell that the last deliberate row belongs to the previous leg.

- **A body falling into the stairwell's terminal cell now waits out the fall instead of being
  declared arrived the moment its feet cross the row.** `JourneyStairwell.finishTheFlight` used to
  end the leg on `down(got, ends)` alone — a pure block-row test — and the `SETTLED_SLACK` check
  beside it now also asks how far the body still is above that row's FLOOR. Nothing else about the
  leg changed: the wait it enables (20 ticks of `HoldStill`) already existed immediately below, and
  the row it records, `flightLastStepSettled`, now prints the height as a value (`0.92 → 0.00`)
  rather than only the cell, because「the fall finished」and「the body was resting on something up
  there」had been leaving the same log.

  The reason is what the next verb did with that early return. Eight rung-12 rehearsals measured it
  byte-identically: `down` went true at `1,57,20` while `landing` an instant later read
  `1.53/57.92/20.51, onGround=false` — 0.92 of a block still to fall. The pour that follows picked
  its aim from THAT eye (y=59.54), which clears the backing's top edge by 0.01 of a block, and fired
  0.69 lower (y=58.85), by which point the same ray enters the backing's WEST face and the lava
  lands one cell short. The one run that ever hit on its first shot got there by accident: its walk
  ran out of budget, so `got` stayed at `ends.above()` and it took the wait branch.

  Deliberately a position and not `onGround`: that flag describes the previous `move()`, an
  objection the code twelve lines down already makes and which a coordinate does not inherit.
  Backtested three for three — first-shot hit at cell 2 in all three, and the rung now reaches cell
  8 or 9 instead of dying at cell 2.

- **The journey heartbeat now names the leg's goal and its progress along the plan.** The row
  `[journey] 心跳 <stage> <driving> …` gained one field between `driving` and the tick counter:
  `目标=<target|goal> 路=<pathStep>/<pathLen>`, read out of the driving half's process slot (so a
  real-player helm reports the CLIENT's walker, not the server's copy). Anything grepping that row
  by column position needs re-anchoring; grepping by the labels does not.

  The reason is an ambiguity the previous row could not resolve. Two heartbeats ten seconds apart
  prove the body MOVED; they cannot say whether it moved along a plan or away from one. Rung 12's
  post-mortem turned on exactly that: a leg whose sampled path was 57 blocks for 9 blocks of net
  displacement reads identically as「the long way around the lava rim」— which `cast8.rimTax`
  prices deliberately, at 300 per rim cell against 10 for a normal step, so a 30-cell detour is the
  cheaper route — and as「the plan keeps being replaced」. Three separate readings were fitted to
  that one ambiguity in a single sitting before anyone checked whether the heartbeat could decide
  it. `pathStep`/`pathLen` decides it: climbing toward `pathLen` is the detour, resetting is churn.

  No behaviour change — one slot read and a string concatenation on a row that already fired every
  200 ticks. The fields are the ones `ProcessSlot.snapshot()` already published; nothing new is
  recorded and no main-source class changed.

- **The unaimed recovery hop is now gated on where its arc comes down, not on a ring around where
  it launches.** Both consumers of the old guard — the stuck-wiggle jump and the unstuck
  displacement burst — ask `WalkerGeometry.hopSuppressed`, which walks the drive bearing out to
  four blocks in half-block steps and holds the jump only if one of those columns is a lethal drop.
  `lethalDropWithinHopRange`, the Chebyshev-≤2 boolean it replaces, is deleted.

  The old radius was 2 against an arc measured at **3.47** blocks, so it had a hole exactly one
  ring wide — and a rung-12 ladder body rode a ring-3 hop into a lava lake through it. Widening the
  radius was tried on paper and rejected by measurement: at ring 2 that gate already held through a
  three-minute deterministic stall, sixteen consecutive suppressions repeating the same coordinates
  every ~30 s, so a wider ring relocates the hole into the stall instead of closing it. Re-centring
  the probe on the landing point closes both, and it has no half-angle to tune.

  A cone on the bearing was the other candidate and it was measured against the WRONG ANGLE first:
  the row that reported「92% of suppressed hops point away from the hazard」prints `p.getYRot()`,
  the CAMERA, while the hop is pushed along `driveTargetYaw` — two channels this walker decouples
  on purpose (`WalkerConstants`: *camera = aimYaw, movement = driveTargetYaw*). Printing both
  showed them within 2° at the median over 208 stalled samples, so the earlier distribution was
  approximately right by luck; the gate reads the drive channel regardless.

  **Backtested A/B**, same command both arms (`-Prehearse=PORTAL_LIT -PforgeAway=east
  -PshaftColumn=-8,20`), both PASS: fired/held goes **77 / 131 → 183 / 5**, the longest run of
  consecutive holds **37 → 1**, and the cell that ate 87 holds now takes 5. 146 of the released
  hops are ones the ring would have held (123 at ring 2, 23 at ring 1) and the deterministic stall
  is gone; zero deaths in either arm. ⚠️ The treatment arm also ran LONGER — 16214 ticks against
  14478 / 14609 / 15019 — which is one sample against three and is recorded, not explained.

  **What is not measured is the death side**: the control run produced no
  firing hop pointed at a lethal cell, so the kill it is meant to prevent rests on two independent
  reconstructions rather than a reading, and the row the gate prints stays so the next real
  occasion files its own evidence. The probe also reads the bearing at LAUNCH while the walker
  keeps steering through the arc, so a released hop can still be steered into the cell it was
  cleared of; that limitation is in the javadoc, not worked around.

  The burst path was fixed in the same commit rather than left for later — it is the second
  consumer of the identical guard, and it now logs its decision, which it never did: one rehearsal
  produced 216 rows from the wiggle path and zero from this one, so its first firing would have had
  nothing to attribute it to.

- **A bite that lasts two ticks out of thirty-two is now finished rather than abandoned.** With the
  hand fixed, the next run held the right item and the bar still did not move:

  ```
  还在吃了 2 tick；翻回 false 前最后一次读到 useItemRemaining=31；
  那一刻手里=minecraft:beef、正在用的是=minecraft:beef
  ```

  Hand and use agree, so the `updatingUsingItem` mismatch branch is out; a bite that ends two ticks
  in with everything correct is ended from outside this file. The suspect is the client:
  `isUsingItem` rides on synced entity flags, so a `LocalPlayer` whose use key was never pressed
  sees itself using an item and releases it on its next tick — and this repo's own `AutoEat` eats
  by HOLDING `keyUse` down, which is only necessary if letting go ends the bite. That is
  corroboration, not proof: nothing has yet watched the packet arrive, and the measurement that
  would settle it is an arena scene starting a bite on both bodies, since a joined body has no
  client to send one.

  Rather than hold a key — the one route this repo does not take — a bite that the trace shows was
  CUT SHORT (`remaining > 0`, so the clock had not run out) is completed with
  `ItemStack.finishUsingItem`, the same call `LivingEntity.completeUsingItem` makes. A bite that
  ran its clock out and still fed nothing is a different disease and is deliberately left alone;
  the trigger is the reading, not「the bar did not move」. The row says
  「这一口是服务端补完的，不是自己走完的」, because those are not the same claim.

  Measured on the next real ladder run: six bites, `4 → 7 → 10 → 13 → 16 → 19 → 20`, and the body
  left the rung at full health because crossing 18 let natural regeneration run for the first time
  on that climb. **Every one of the six was cut short** — `useItemRemaining` 30 or 31 out of 32,
  the hand correct each time — so the cut is deterministic, not intermittent, and the sample for
  the client hypothesis went from one to six. It is still corroboration and not proof; nothing has
  watched the packet. And because all six were completed BY HAND, that climb exercised the
  engine's eating path exactly zero times, which is the argument for driving the next one through
  `Avatar#commandUseItem` and leaving this as a recorded fallback.

- **The brake row named the wrong cell, and the hop log ran out before the stall that mattered.**
  Two walker instruments, both corrected after a rung-12 body walked into a lava lake and the
  post-mortem's first pass read the evidence backwards.

  `announceLavaBrake` printed `foot` under the words「creeping past lava at …」— wording that reads
  as the HAZARD's position and is the BODY's. The body died at `-11,63,19` and the row said「lava
  at -11,63,19」, so it was read as「the brake saw lava ahead」when it in fact said「the body is
  already standing in it」. Those point at opposite defects. It now names both cells, plus speed
  and sprint: sneak still creeps ~0.9 b/s so「braked」is not「stopped」, and sprint is gated on
  `!hazardAhead`, so the question「was it carrying sprint momentum?」was unanswerable — the word
  "sprint" appeared zero times in a full ladder log.

  `WIGGLE_EVENTS` went 4 → 16. The budget is per Walker INSTANCE (an instance field, no reset,
  one `new Walker(…)` per process), and a single stall episode burns it: that run spent all four
  inside thirteen seconds and printed `序=5+/4` for the hops between the last logged position and
  the corpse. Measured on the very next rehearsal: one stall printed sixteen consecutive suppressed
  hops and still hit `序=17+/16` — the old cap would have shown a quarter of it.

- **The raise search prints its own vetoes.** `raiseColumn` built a reason map for every candidate
  column it rejected and threw it away, so the only rows a reader had were the winner and the
  *stand* search's veto map — a different question over a different candidate set (`standToPour`
  scans the target's own row for somewhere to pour from; this scans `wantY` for somewhere to raise
  to). A remedy for rung 12 was about to be aimed at cells the stand search had named. It now
  reports `raiseVeto` on every call, in both directions, with the flight column counted separately
  because「only the stairs verified」is an empty candidate set wearing a 1.

- **The body ate the bucket.** `JourneyFeed` held the food, called `startUsingItem` on the next
  line, and the bar never moved — twice, on two runs, with every branch the leg has a name for
  ruled out: food was found, the hold returned true, the flag took, the wait returned. The trace
  added for exactly this said what none of those could:

  ```
  还在吃了 1 tick；useItemRemaining=0；那一刻手里=minecraft:bucket、正在用的是=minecraft:bucket；
  此刻服务端选中槽 4，手里=minecraft:beef
  ```

  Nothing in the middle failed. The item being used was the **bucket** the portal-kit rung had
  crafted a moment earlier — use duration zero, so the flag cleared on the next tick and the food
  was never touched. `holdBoth` returned true and was telling the truth: it reports what it SENT.
  The client's swap click had not reached the server, and `startUsingItem` is a direct server call
  that reads the hand as it is right now. `JourneyHands.holdBoth`'s own javadoc records the same
  shape from rung 12's `water6` and names the ordering that saves the bucket pours — the click
  arrives before the use packet, on the same connection — but that guarantee belongs to actions
  sent over the connection, not to a direct call. The bite now waits for the server's hand to
  actually be the food, and says `feed.holdLate<N>` and skips rather than eating something else.

  Two mistakes worth keeping. The four states pre-registered for the trace were all wrong, and so
  was the fix drafted for three of them (routing through the client's `useItem` would have let the
  client release a 32-tick use on the next tick, which is a different old defect). What saved it
  is that the trace prints the item's ID instead of a same/different boolean: the two IDs matched
  each other, and the answer was in the value they matched on.

- **The drain waits as long as it says it does.** Every sentence `drainTheAlcove` prints quotes
  `DRAIN_LEGS * DRAIN_TICKS` = 200 ticks, and the hold underneath them was `DRAIN_TICKS / 2` — so
  a drain that timed out reported twice the wait it had taken, and 「等了 200 tick 仍有流体」was
  false by a factor of two. The hold is now the full leg.

  The bill arrived on the portal rung of 2026-08-26. Eight frame cells cast cleanly:
  `water0..7` poured, `cast0..7` turned them to obsidian, `recover0..7` all took the source back,
  and `drain.0` through `drain.6` each reported 「壁龛已排干」. Then `drain.7` timed out with
  `2,56,20` still flowing, and its upstream scan answered the question the timeout raises:
  「壁龛与楼梯底周围 8 格内没有水源块」— nothing was feeding it, the water was simply still on
  its way out. The rung took that as permission to continue, poured the ninth source one row
  higher at `4,61,20`, and the flow from it pinned the stair foot for good: the unstick tower
  read `washedOffFed = 水在动（流速²=1.00000），但上游有源在喂 —— 它不会自己退`, the body never
  got back to the pour row, and the rung failed at `4,60,20` from the surface at `0,65,20`.

  A wait is the entire remedy when the upstream scan finds no source, and this one was never as
  long as it claimed. Whether 200 is enough is a separate question the next run answers; what is
  fixed here is that the number in the evidence row is now the number that was waited.

- **The ladder eats.** Rung 9 mines iron down a shaft it digs itself, and on 2026-08-26 it fell
  three times on the way (−4, −7, −3, every `hp.trace` row reading `身处=air`), banked its three
  ingots and passed: its assertion asks for ingots, not for a body able to continue. Rung 10 then
  aborted on its first tick without breaking a single block, because `MineProcess` refuses to mine
  at or below `MINE_HP_CRITICAL` = 4 and the body arrived at exactly 4.0 — so it reported
  「10% 掉率，靠量不靠运气」about a die it never rolled. The run after it fell only twice, arrived
  at 9.0, and rung 10 passed. One fall is the whole difference, and nothing in either run spends
  the five raw beef rung 6 banks.

  `JourneyFeed` eats before the gravel rung's walk — before the walk rather than before the dig,
  because the walk and the shaft cost health too and a body that starts them at 4 has nothing to
  spend. It asserts nothing: an empty bag, a hold that will not take, a `startUsingItem` that does
  not stick, a bite that feeds nothing, a regen that times out — each writes its own evidence row
  and the rung continues in exactly the state it would have been in. That is deliberate for the
  first run, because whether a client-driven `ServerPlayer` can be made to eat from the server side
  is still an open question, and an instrument that failed the rung would answer it by killing the
  run. `BotConfig.autoHeal` was not the answer: it would arm a preemption for all twenty rungs at
  once, and it works by holding a key down in a tick.

  A second row now travels with every rung: `body.vitals` reports 「entered at X, now Y」 plus
  hunger, so a rung that starts low reads as a complaint about its predecessor rather than as its
  own failure. It found something on its first run — hunger falls below 18 at rung 6 and never
  comes back, so from rung 6 onward the body cannot regenerate at all, whatever it is carrying.

- **Folding a hand-written floor into a shared helper is not free when the caller holds a client
  type.** Twelve inline copies of `new BlockPos((int) Math.floor(e.getX()), …)` were folded into
  the `BotUtil.blockPosOf(Entity)` that already existed, on the stated grounds that the copies were
  byte-identical and the fold therefore changed nothing. Three of those call sites held a
  `LocalPlayer` — `RetreatChain#fleeFrom`, and BotApiImpl's waypoint and runAway handlers — and
  handing one to an `Entity` parameter makes the bytecode verifier prove `LocalPlayer <: Entity`,
  which loads the class. On the dedicated-server gate `wd.retreatGateMatrix` and `wd.cancelRouting`
  went from PASS to `Cannot load class net.minecraft.client.player.LocalPlayer in environment type
  SERVER`. The hand-written floor never did that: `p.getX()` is an invokevirtual resolved lazily
  against the local's own type, and on a server that line never runs.

  Byte-identical is a claim about the expression, not about the bytecode a widening call site
  emits, and nothing about it shows up at compile time. The fix keeps the fold rather than reverting
  it: a `blockPosOf(double, double, double)` overload that asks the verifier nothing about the
  holder's class, taken by those three call sites. One authority for "which cell the body is in"
  still stands, and the gate is back to 298 executed with a pass set identical to the baseline's.

- **A rung that times out while still standing now says which guard refused to move it.**
  The futile-search gate has reported every rung's searches for a while, and rung 6's timeout of
  this date shows what that alone cannot settle: 8040 ticks, 5788 searches, one single goal cell
  the whole time, and the gate excusing 5787 of them under「搜索到达了目标」. That exclusion is by
  design — `SearchGovernors#deadZoneRepeats` has documented the shape since rung 20 hit it in
  August: the cap is gated on `!res.goalReached()`, so it cannot see a search that SUCCEEDS while
  the executor refuses the edge it produced. Naming which of the three refusers it was (the footing
  guard, the stride floor-guard, the recovery hop) needs the executor's counters, and every home
  those had missed this rung: `death.strideGuard` writes only when the body dies,
  `body.leftTheWorld` only when it falls out of the world, and `JourneyFlight`'s per-leg deltas
  only on the `walkToColumn` path — while rung 6 hands an `IntentProcess` straight to `drive` and
  ends in TIMEOUT. Driven directly, timed out, still standing: no executor-side row existed at all,
  so a body could be pinned for an entire budget with the ledger silent about who pinned it.

  `WalkerCensus` fills that intersection, written from the same two choke points as the futile
  census so every rung has one on every outcome. Fires plus skips is the tick count the stride
  guard ran over — its own doc promises one bucket per tick — so the row can tell a guard that
  ran and allowed everything from a guard that was never asked, which is the distinction that
  decides whether the next round instruments this guard or the other two. Nothing branches on any
  of it; behaviour is unchanged, and the rung is no closer to passing than it was.

- **A climb no longer spends its whole cap on two writes that undo each other.**
  `JourneyShaft#ascendByTowering` corrects a tower that has drifted off its column by walking back
  to it. When that walk cannot move the body at all, `driftKept` adopts the column the body is
  standing in — precisely because the old one is unreachable — and the flight check on the next line
  rejects the adopted column for being a staircase column and names another. When the column it
  names is the one the walk has just failed to reach, the two writes are inverses: the course ends
  in the state it began in, and the next course asks the identical question.

  Measured, rung 12's client rehearsal of 2026-08-26: `cast8#2.climb.0` through `.39`, byte for
  byte the same — body pinned at `1,57,19`, `driftGoto` timing out toward `2,56,18`, `driftKept`
  naming `1,19`, `driftOffTheFlight` naming `2,18` — forty courses, which is `MAX_CLIMB_STEPS`
  exactly. The cap was the only thing that ended it. The file's own javadoc had already named the
  shape it was written to prevent, *forty identical no-op legs*, without anyone noticing the loop
  above it could produce them.

  A course whose walk moved the body nothing, and whose flight check points back at the column that
  walk just failed to reach, now records `driftLoop` and stops the tower through the exit
  `driftOntoTheFlight` already uses — the walker fallback. Bounded by the shape and not by a
  counter, because only this shape is a loop: a body that moved has changed the question even
  without arriving, and a flight naming a third column has changed it too. Both keep the old
  behaviour.

  The exit taken is the one the exhausted cap already took, so this was expected to buy budget and a
  truthful ledger rather than a different outcome: thirty-nine courses back, and rows that no longer
  report climbing while the body stands still. The rehearsal that followed disagreed with the second
  half — rung 12 poured its ten blocks and lit the portal, with `driftLoop` firing once at
  `cast7#1.climb.1` and no climb in the run reaching course 40. That is not an attribution: the
  rehearsal's baseline is one green in three, and the loop that fired was not the one measured above
  (`cast8` never entered it this time). What the run establishes is that the loop ends, not that the
  rung is fixed.

- **A pour's row retry now asks a different question from the one that sent it back.**
  When `JourneyPour#raiseTo` found the body more than `POUR_ROW_SLACK` rows above `wantY`, it walked
  a full `returnToTheForge` and then called itself again — with the same column, the same
  `walkToColumn`, and the same `Goal.XZ`. `Goal.XZ.ignoresY()`, so the surface belongs to the target
  column too and, from a shaft floor, is that column's cheapest cell. The descent worked; the second
  ascent went straight back up.

  Measured, rung 12's client rehearsal of 2026-08-26: `raiseRowRetry.returnedY = 57` with a landing
  of `1.83/57.00/19.52`, onGround and out of the water — then
  `raiseTo.arrivedY = 64（起 57，净升 7）` on `grass_block`, six rows above a `wantY` of 58, reported
  as an arrival because the leg judges 「距 2,20 一格，容差 5」 with Y discarded. The gate that caught
  it also predicted the consequence in words —「下面这一浇多半会被射线闸拦下，失败记在浇上而不是记在
  这一排上」— and the run failed exactly there. **The gate was right; its remedy was the part that
  could not work.**

  The retry — only the retry, and only when pouring — now walks a
  `Goal.Near(col at wantY, POUR_ROW_SLACK)` under `NoBreak`. `Near` and not `Block`:
  `Walker#snapGoalToStandable` pulls an unstandable `Goal.Block` to the nearest standable cell, which
  when the column is occupied is the surface — the same defect rebuilt inside the goal. The radius is
  `POUR_ROW_SLACK` so this leg and the `over` check downstream are one bar in one place. First
  attempts are untouched: a long 3D route from wherever the rung left the body is unmeasured. The
  scoop side is untouched too, because its own remedy — `buildTo` with `exactRow` — would never get
  its turn again if this ran ahead of it.

  Next rehearsal: the retry fired twice and landed low both times — `cast7` at `2,57,20`, **1.00**
  from its target, and `cast8` at `1,57,19` — with `raiseRowGaveUp` and `raiseStuck` both at zero,
  one each before. The cast frontier moved from `cast7` to `cast8`.

- **A body that can already swing at a cell no longer walks off to find somewhere to stand.**
  `JourneyPortalRung#standBehind` decided that with `withinDigReach` alone — `DIG_ARRIVE = 2`, a
  cell-centre distance whose javadoc is explicit about where the number comes from: it matches the
  `Goal.Near(cell, 2)` that `mineCellOrGiveUp` walks. That is the EXECUTOR's radius. What decides
  whether a swing lands is `Avatar#canBreak`, an eye-distance test against
  `blockInteractionRange() + 0.5` = 5.0. Asking only the tighter of the two sends a body that could
  already break the block off to build a staircase for it.

  Measured, rung 12's client rehearsal of 2026-08-26, and the three rows are consecutive in one
  run. The stand for the ninth cell was refused at `2,58,20` for being `3.00` from `4,60,19` — an
  eye distance of roughly 2.4, comfortably inside canBreak. The ramp that followed then skipped its
  own flight, because the body was by then six rows up in a different column
  (`cell.8.ramp.flightSkipped = -1,65,19 已经到了落点那一排或更高（高 6 排）`), so every later swing
  came from the surface: `0,65,19` / `4,64,19` / `3,65,18`, eye distances 7.36 / 5.13 / 6.61 against
  a ceiling of 5.00, all `canBreak=false`, and the cell never opened. The nearest miss was **0.13
  blocks**. Walking is what turned 2.4 into 5.13.

  The carve had already found and fixed the same disease on its own path — that run's
  `forge.swung = 67/67 格是就地挥开的（canBreak 已经为真，不用走过去）`, and `mineCellOrGiveUp`
  opens with `breakItWhereItStands` for exactly this reason (its comment records a run where
  `forge.swung=64/67` beside `forge.carved=64/67`, i.e. THE WALKING LEG OPENED ZERO CELLS). The
  stand in front of it was still on the pre-fix version. It now asks `canBreak` after the existing
  short-circuit and before the litter clearing, records `<tag>.swingFromHere` when that is what
  let it through, and asks the SERVER avatar — the one `breakItWhereItStands` itself asks — so the
  gate and the swing it green-lights cannot disagree. The original short-circuit is untouched, so
  the change can only let more through, never less; when canBreak refuses, the body falls through
  to precisely the stand-finding it did before.

  Cashed the same day. The next rehearsal recorded `swingFromHere` eighteen times, and every one is
  followed by an `opened.N` row showing that cell went to air: `4,57,19` at 2.24, `4,56,20` at 2.24,
  `4,57,18` at 2.45, `4,58,18` at 3.00, `4,57,21` at 3.61 — every distance past `DIG_ARRIVE`, every
  swing landing. Old code sent each of those off to build a staircase instead. `mineCell.4,60,19`,
  the row the previous run died on, does not appear at all, and the rung's failure moved forward out
  of the carve and into the pour. Note what the bill actually is: not that the rung passed — it did
  not, and the rehearsal baseline is one green in three — but that the green-light and the opening
  are paired eighteen times over. A fix whose passing carries its own counter-evidence.

- **An evidence row now says what a dig already did, instead of what to do next.**
  `JourneyRig#sayIfStillThere` takes a `how` string and appends it to a row that already carries
  every measurement a reader needs — block, fluid, body position, `canBreak`, exposure, eye distance
  against its ceiling, cell distance. The client path passed 「走到 2 格内再挥（NoBreak）」, which
  parses as advice for a next step; it is in fact the name of what the call had just done
  (`startLeg(Goal.Near(target, 2) + NoBreak)`, then `breakItWhereItStands`). So the row read as a
  suggestion, and 「格心距 4.00 格」 three clauses earlier — its direct contradiction, and the whole
  finding above — went unexamined for an entire rehearsal. It now reads
  「已走过 Goal.Near(2)+NoBreak 再就地挥，仍没开」, and the parameter's javadoc says why the tense is
  part of the contract: an imperative in an evidence row is read as a TODO, a past-tense one as a
  record, and only a record invites the reader to check it against the numbers beside it.

- **A lift that skips its flight now has to be in the right column, not merely high enough.**
  `JourneyRamp#buildTo`'s `>=` arm returned "already there" for any body at or above the landing's
  row. A lift is asked for precisely when the body's own column cannot fire the pour, so the one
  caller that most needed the walk was the one the arm answered with nothing. Ladder9, cell eight:
  `liftInPlace` recorded `liftSideways = 0,65,15 高度够了（y=60）但这一柱验不过这一浇 —— 平移到
  验得过的那一柱，不是往上垒`, chose `3,60,20`, and `buildTo` compared `65 >= 60` and returned
  without building or walking. No `.ramp.*` row exists for that lift at all; the sideways move never
  happened, and `liftedY = 65/60` recorded the non-move as a lift that finished. From three columns
  out and five rows up the only line to the backing is the steep one `POUR_ROW_SLACK` was already
  written for, so the pour picked the body's own footing instead: `picks.1 = 4,63,20 grass_block
  face=up → 落进 4,64,20`.

  The row bound already existed on the other path — `raiseTo` has refused a body more than
  `POUR_ROW_SLACK` rows high since `3ce54dd4`, and ladder9 shows it firing once
  (`raiseRowTooHigh … 高 6 排（容许 1）… 走回模腔重来一次`). It simply never reached this occasion:
  the flow that failed goes through `lift`, not `raiseTo`. `buildTo` now takes `rowSlack` and
  `sameColumn`, and `JourneyPour`'s lift passes `POUR_ROW_SLACK` and `true` — so a body high or
  sideways falls through to the staircase it asked for. `JourneyPortalRung#standBehind` deliberately
  does NOT pass them: it follows the call with a `walkToStand` onto that same landing, so for it
  "high enough, wrong column" is a walk rather than a flight, and pinning the column would make it
  build stairs it does not need. `buildTo`'s javadoc claimed a pour「is genuinely served from any row
  high enough」; that is true of one row and false of five, which `POUR_ROW_SLACK`'s own javadoc had
  already said — the two accounts now agree.

  Also, `liftedY` names the column it ended in. A body at the right height in the wrong column has
  not been lifted, it has been left, and that row is what the caller reads as「抬升成功了」.

  Verified on a `runRehearsalIntegratedServer` rehearsal of `PORTAL_LIT` — a real `LocalPlayer`,
  because the two body kinds walk different sub-cell tracks and this change is entirely about which
  cell a body is in. `water8.lift.flightNotSkipped` fired, `flightSkipped` disappeared from that tag,
  and the two callers that do NOT pass the bounds (`cell.7.ramp`, `cast7.ramp`) went on skipping —
  so the bound reached the occasion it was written for and nowhere else. What follows it is a
  different defect, now visible for the first time: the flight gets built and the body does not end
  up on it (`lift.flight=4 级` → `lift.laid=4/4 级垫好了` → `lift.standShort=没走到` →
  `liftedY=64/60`). Before this change the rung never built a single course.

- **A pour is now gated on the ray the client will fire, not on the server body's own.** Rung 12's
  gate rayed `rig.player()` — the `ServerPlayer` — while `useItemInHand()` runs on the client avatar.
  Both bodies are aimed at the same cell and each aim is exact for the body it was written on, so the
  two rays agree wherever they cross open cell interiors. They stop agreeing at a boundary: ladder5
  measured the bodies 0.06 blocks apart picking different FACES (client `4,56,21 west`, server
  `4,56,22 up`). The gate cleared the server's, the client fired its own, and the lava went into a
  cell nobody had checked — after which the rung reported the honest-looking「第 4 格没浇成黑曜石」
  while the real defect was three steps upstream. Displacement being small does not make the
  difference small; where a ray grazes a cell boundary the answer is discrete.

  Both halves of a real player's state are client-authoritative — `handleMovePlayer` overwrites the
  server's POSITION every tick just as `handleUseItem` adopts the packet's ANGLES — so by the tick a
  use is processed the server's eye has already followed the client's. There is no third "server eye
  + client angles" line to predict; an intermediate fix built on one was written, measured against
  this run's own outcome, and removed. Behaviour change: the rung now refuses a pour it cannot land
  and says where the ray would have gone, instead of spending the bucket and failing later on a
  symptom. Verified on ladder9 — the failure moved from「第 N 格没浇成黑曜石」to「浇不到指定格」.

- **The pour re-asks where it lands with nothing but the use after it.** Not a fix — an invariant
  assertion. `regripBeforeUse` returns immediately when the hand already holds the bucket, and
  everything else between the gate and the use reads fields or writes evidence, so nothing there
  ticks the server; `handTrace`'s contract already depended on that being true and nothing checked
  it. It now records `.atUseGate`, and a refusal there with no `.handSlipped` would mean the no-tick
  claim is false and every reading between the two points needs re-dating. Sixteen samples on
  ladder9: no refusal, no `handSlipped` — the claim holds.

## 2026-08-25

- **Nothing else may take the hand while a bucket is being emptied.** Re-gripping immediately before
  the use was as close as a caller could get and it was still not close enough: the pour recorded
  `cast.handSlipped`, re-took the bucket, logged `cast.atUse` with `lava_bucket` on *both* bodies —
  and then the server ticks either side of the use read `槽4 = lava_bucket` at `gameTime=28476` and
  `槽4 = cobblestone ×29` at `28477`. The slot index never moved, so what changed was the slot's
  contents: `BotInteract.ensureHoldingPillarBlock` ends in a real SWAP click that pulls a pillar
  block out of the main inventory into the selected slot and pushes the bucket back into the bag —
  which is also why a failed pour reads `lava_bucket.after = 1` beside a cell that is still water.
  All five sites that can take the hand that way short-circuit on `BotConfig.allowPlace` first, so
  both pours now hold placement off for the dozen ticks they need and restore it on every exit,
  including a scene cleanup for the one path that has no return. Guarding the *window* rather than
  re-taking the bucket after the fact is the difference between making the swap unlikely and making
  it unreachable.

- **Every leg that walks beside the lava crater now pays for its rim, not just the first one.** The
  tax existed, was measured, and rode exactly one of five legs — the approach that found the lake.
  The walk to the fill station and all four flights between the stairwell and the alcove passed an
  empty bias list, and those are the legs that run *after* the lake has been opened up. A ladder
  died on the second of them: five blocks from the fill station to the stairwell mouth, nine blocks
  north along the crater instead, `lava −4.0×3；onFire −1.0×2`. That the return crosses the lake's
  own rim was already written down — in the javadoc of the recovery that fires after it goes wrong.
  The tax is now recomputed per leg rather than snapshotted at the approach, because the rim moves
  outward while the rung works: every fill takes a source out and every cleared aim line breaks a
  block that was holding the lake in.

- **A rung's walk home now leaves the body on the ground, not on top of what it built to get there.**
  The bed rung ended `home.arrivedY = 78（起 62，净升 16），脚下=cobblestone` and **passed**: the
  walk's goal is a column, `Goal.XZ` has no y term, and three blocks of horizontal error is inside
  the tolerance at any altitude. Both halves of that cost the next rung. The tower *was* the missing
  cobblestone — the furnace rung opened holding 7 where the stone rung banks 20 — and standing on it
  put `MineProcess`'s `mineSearchVerticalRadius=8` scan band entirely above the terrain, so a top-up
  that asked for one stone found no candidate and aborted in a single tick. `walkHome` already asked
  「is the body under something」, but only on the strand branch and only downward; the arrival path
  now reads the elevation in both directions and records it every time. Above, it mines the tower
  back — which returns the blocks the walker spent; below, it climbs out. The reference is the home
  column's heightmap rather than the body's own, because once a tower exists it *is* terrain and the
  body's column reports the tower top.

- **A craft that had to remake its table no longer gets blamed on the remake.** `attempting` names
  what a rung would be failing for from here on, and `ensureCraftingTable` sets it on three of its
  four branches — so a rung whose table came back printed 「FAILED —— 补做工作台：地上也没有，
  只能再买一张」 over `craftingTable=1`, blaming the one leg that had worked while the terminal
  cause sat three rows lower. `craftKeepingTheTable` restates the note before the craft, which fixes
  it for every craft on the ladder rather than for the rung that noticed.

- **The furnace top-up reports what it achieved.** Its row read 「补料 N 块」— perfect tense, written
  before the mine ran — and printed that over `furnace.topUp.after=7` with `stagingCalls=0`: two
  independent readings saying nothing was added. The row is now a shortfall, and what the mine did
  is recorded after it (`.mined`, `.error`, and the miner's own reason, whose absence was why 「跑完」
  could not be told from 「found nothing」). When the cheap surface attempt comes back short the rung
  now runs the stone rung's proven shape on the surveyed column instead of walking into a craft that
  must fail; its quota is the shortfall plus the shaft's depth plus a margin, because paying the
  climb out of the furnace's share is what stranded an earlier run at the bottom of its own hole.

- **A hold that both bodies perform is a swap performed twice, and a swap is its own inverse.**
  `JourneyHands.holdBoth` called `holdItem` once per body. On the client that ends in
  `swapFromMainInv`, which exchanges the two stacks locally *and* sends a `SWAP` container click; on
  the server `ServerPlayerAvatar.holdItem` exchanges the same two stacks directly and sends nothing,
  because "contents only, so it rides broadcastChanges". When the item was already on the hotbar both
  halves wrote the same index and the duplication was harmless — which is why every pour that ran
  from slot 0 succeeded and the single one that ran from slot 3 did not, 24 legs against 1. Off the
  hotbar the server's pair was exchanged twice, once directly and once when the click packet landed,
  so the hand went back to what it had been and `handleUseItem` read a stone pickaxe while both
  bodies had just reported holding a bucket. `holdBoth` now branches on the same condition the client
  itself uses (`hotbarSlotOf(acting, item) < 0`): on the inventory-swap path the client's click is
  the only author and the server half only reads; on the hotbar path both still write, because
  `inv.selected = s` is idempotent. The pour afterwards traces `lava_bucket ×1 → bucket ×1` where it
  used to trace `→ cobblestone ×28` — emptied, not replaced.

- **A seat that can see no water moves instead of spending its one use.** The twelfth rung's opening
  scoop asked `shallowWaterNear`, which ranks sources by `distSqr` and never asks whether the eye can
  see them. From the low seat the empty-bucket ray stopped on `-5,62,55 grass_block 面=up（1.05 格）`
  — native terrain, one block short — and the rung burned its single `use` on it. Which seat the body
  lands in is decided a rung earlier and came up two-and-two across four ladder runs (`y=63` works,
  `y=62` does not), so this was never going to be found by running again. `visibleSourceNear` already
  existed and already used vanilla's own clip; the scoop now calls it, and when it answers null the
  rung relocates once (`SCOOP_RESEATS = 1`) to a stand `standToFill` picks for seeing rather than for
  being near. Re-entry after a relocation aims at the body's current cell rather than re-approaching,
  because `Goal.Near(water,2)` would otherwise walk the body straight back off the seat the single
  relocation just bought. Two arena scenes hold both halves down, one for the relocation and one for
  keeping the seat, and they had to be staged with two pools: with a single pool every stand
  `standToFill` can return is within `distSqr 6` of it, so the re-approach has nothing to undo and
  the assertion degenerates.

- **A cell that a placer would accept must be able to hold a block, not merely fail to be air.**
  `placerWouldFindRoom` screened candidate cells with "not air and not replaceable", which a lily pad
  passes and whose top face holds nothing. The furnace rung then reported "no room for the table"
  three ticks in while its own log line said `placeNearby: click failed cell=67,64,59 (air)
  below=67,63,59 (lily_pad)` — the criterion said yes, the click could only ever fail, and the rung
  blamed the wrong thing. Both that predicate and `groundWithRoomNear` now ask
  `isFaceSturdy(lvl, below, UP)`, which is the question the click itself asks, moved to before the
  walk instead of after it. The repair that had been written for the old reading was deleted rather
  than kept: `JourneyStation.makeRoomForAStation` was already doing the same job and doing more of it.

- **Whether a block landed is judged after the round trip, not in the tick that sent the packet.**
  `JourneyStairs.placeInto` called `placeOn` and then read `ServerLevel` on the next line. For a
  server-side body that is correct; for the `LocalPlayer` the ladder actually drives, `placeOn` is a
  prediction plus a packet, so the read was taken before the server could possibly have processed it
  and the answer was always "still not solid". Nine ramp attempts in one run each reported `0/N` laid
  while the log showed the first face succeeding and the stack shrinking by one every time. A new
  `Stop.PENDING` waits four ticks and re-asks the same step once; the old signature is kept and
  delegates with `settled=true`, so the three scene call sites that drive a server-side body are
  byte-identical. In the run after, the staircase reached `y=55/56/57/58` where every previous run
  had only ever placed at `y=56`.

- **A client-only call made from the server thread is now marshalled to the client thread.**
  `BotInteract.clientUseItemOn` says "must be called from the client thread" in its own javadoc, and
  scene-driven placement reached it from the server tick: 33 `[place]` rows in one run carried
  `[Server thread]`, and the path from there runs `BlockItem.place → ClientLevel.playSound →
  SoundEngine.play → HashMap.put` while the render thread iterates that same map. It cost a
  forty-five-minute ladder run to a `ConcurrentModificationException`. The gate sits on
  `clientUseItemOn` itself and posts to `mc.execute` without waiting — waiting would block the server
  thread on the render thread's queue and `PLACE_ROUND_TRIP` was sized for exactly this extra hop.
  The enqueue path prints `[placeEnqueue]` rather than a `[place]` row with a fabricated result,
  because the verification criterion is the thread tag on `[place]` rows and a fake one would corrupt
  the ruler. That `mc.execute` really queues was checked with `javap -c` rather than assumed: it is
  the one assumption whose failure would make the whole change a silent no-op.

- **Pathfinding is budgeted per tick, not per search.** Three ceilings all measured a single
  `advance()` or a single search — `sliceLimit`, `HEARTBEAT_NANOS`, `CEILING_MS` — and the pathology
  was hundreds of individually cheap searches inside one server tick, which is what the walker does
  when it steps thousands of times per tick and re-asks each time. Sixty-seven seconds of A* passed
  every gate and got the JVM killed by the watchdog with no verdict and no results file. A
  cross-search, per-tick accounting now rides in `advance()`'s `finally` (every exit path, including
  the throwing one) keyed off `WorldView.tickMarker()`, which defaults to "no clock, accounting off"
  rather than inventing a tick. The hard ceiling is 20 s: above `CEILING_MS`'s existing 8 s promise
  that one search may legitimately run that long, and far below the 60 s watchdog — forty times the
  measured healthy maximum of 500 ms. The check sits beside the slice deadline rather than beside
  `CEILING_MS`, which lives below `if (cur.closed) continue` where the pathological loop never
  reaches it. Both directions were measured: at 200 ms it fires and the run degrades to a red scene
  with a results file instead of a dead JVM; at the shipping 20 s it is silent.

- **The futile-search gate survives a goal that is merely moving.** `Walker.setGoal` resets
  `searchGov`, and `CombatProcess.approach` re-issues the goal every time the quarry changes cell, so
  a slowly sinking blaze reset the counter every second search and a cap of five was never reachable
  — measured at 240 searches against a cap that latched at one. `setGoal` could not be changed: two
  call sites depend on it clearing everything. A `retargetGoal` keeps the six fields that describe
  "how this chase is going" while the goal itself moves, the cap now latches on the foot cell so a
  body that has not moved starts no further searches at all, and `CombatProcess` decides which door
  to use by quarry identity (`lastQuarryId`) rather than by cell — otherwise a latch set on an
  unreachable blaze would silently freeze the body against the next, reachable one. 240 → 6 searches,
  first terminal at `t=89`, and a fifth arm asserts the latch does not outlive a real `setGoal`.

- **A staircase may not fold back into its own headroom.** `JourneyRamp.walkDown` chose each step's
  direction without asking what the cell above the previous step would become, so a N,N,S flight put
  `support(2)` exactly on `stand(0).above()`: the body could not stand on its own first step, and A*
  routing west out of the alcove was the only correct answer available to it. The invariant reduces
  to one local rule — the collision is possible if and only if `d(k-1) == d(k).getOpposite()` — so
  the direction is banned at the moment the child step chooses, which is both sufficient and
  non-rejecting (three directions remain). Refusing after the fact would discard whole subtrees and
  call solvable alcoves unsolvable. `whyNoFlight` now derives its "only the fold-back was left"
  branch by re-planning with the ban lifted, rather than letting that read as "no wall to hug".

- **A flight ends on the lowest dry step, and that last step is now actually walked.** The mould's
  own pour runs down the staircase, so the bottom step is wet on every return leg; the walk's
  terminal waypoint was unconditionally the bottom, and the acceptance test is `y <= floorY + 1`.
  `JourneyStairs` now picks the lowest step whose own cell and headroom are both fluid-free, which on
  a dry staircase is the bottom and costs nothing. On its own that was a net regression — the body
  stopped one step above and `LEG_ARRIVED = 1.5` called it arrival — so `finishTheFlight` adds a
  short `Goal.Block` leg to the new terminal, silent when the body is already on that row or below.
  `LEG_ARRIVED` itself was left alone: its javadoc refuses the narrowing, and every caller of the
  shared walking code would feel it.

- **The body turns to face the step before the leg starts.** With the walk reduced to a 0.30-block
  aim vector, `YAW_DEADZONE_SQ = 0.25` holds the body's *current* yaw — the deadzone is right, and
  its javadoc names this exact manoeuvre — and the current yaw was ninety degrees off, so three ticks
  of forward drive pushed into a wall while `within` (`|dy| 1.0 < 1.2`) spent the pointer. The fix is
  not to touch the deadzone but to make the held yaw the correct one: `JourneyHands.aimBoth` before
  the leg. It aims both bodies because a server-side rotation does not survive the next packet from a
  real client. `end=path-consumed` became `end=arrived` and the 0.10 blocks of overhang the body was
  balanced on were crossed in the first tick. It is a no-op on the client body, whose pre-leg yaw is
  already correct — the same symptom on the two body kinds has two different mechanisms, and one
  green does not migrate.

- **The last step is judged after the drop lands.** `finishTheFlight` read `down()` in the tick the
  leg's callback fired, and the body was still falling into the terminal cell — `onGround=true`
  alongside `脚底实心=0.0000`, one tick short. A narrow branch (entered only when the body sits
  exactly on the terminal's headroom cell) waits 20 ticks and re-reads before writing the verdict,
  and records whether the wait changed the answer. Eleven consecutive `returnedY = 57` where the
  previous run had `58` followed by a recovery tower that burned the rung's whole budget.

- **Towering stops when something is feeding the water instead of retrying into it.** The washed-off
  branch retried eight times on the premise that flowing water is transient. Measured, the flow was
  constant across 23 samples and the source was the rung's own pour, so the retries were the same
  question asked eight times. It now takes the evidence it always claimed to want
  (`JourneyForge.sourcesAround`, the same instrument another scene had been printing for a while) and
  hands the climb to the fallback leg immediately when a live source is named.

- **Two more legs inside the mould may not dig their way there.** Three legs in this family already
  carried `NoBreak` and each said why in its own comment; the pour's own approach leg
  (`Goal.Block`, 1200-tick budget) and the tower's enter-the-column leg (`Goal.XZ`, 800) did not. The
  first walked under the staircase to reach its foot and ate one support per cell; the second, with
  `Goal.XZ` ignoring y, found that sinking a shaft straight down was the cheapest way to reach a
  column and took the steps' supports with it. Staircase faults went 3/11 → 1/11 → 0/11 across the
  two additions with the diagonal `[dig]` rows going to zero, and the cost side measured as nothing:
  pours stayed at eight successes and the approach legs still arrived in one attempt. The constraint
  is passed at the one call site rather than inside the 22-caller `walkToColumn` helper, because
  digging is legitimate for the legs that march across the surface.

- **A table left on the ground is fetched instead of counted.** The lost-table branch already
  searched 32 blocks, already printed how many drops it had found, and then ran on — while
  `collectByHand` sat in the same family with a `PICKUP_RADIUS` that is also 32. Four consecutive
  ladder runs each bought a second table. The branch now collects when `onGround > 0`, and the pickup
  legs went from one to `MAX_PICKUP_LEGS` because the empty-handed case had been measured as "walked
  to the drop cell, stood 30 ticks, got nothing" with 29 free slots — a leg that had run out of
  budget rather than a bag that was full, which the row could not previously tell apart because
  `rig.settle` calls its callback identically either way.

## 2026-08-24

- **The ladder now runs on the configuration the driver ships, and the wood rung passes on it.**
  `JourneyRig` pinned the arena baseline plus one measured flag because the shipping table had been
  measured and was worse — 6 logs / 13 899 ticks / FAIL against 13 logs / 2 914 ticks / PASS, with
  the trunk tax named as the cause. With the tax scoped (previous entry) the same pin on
  `applyCompiledDefaults()` gives **12 logs / 5 974 ticks / PASS, first tree 7 (was 4),
  `stagingCalls=0`** — same seed, same vehicle, same configuration table. Not one variable, though:
  the tree also gained throwaway-first spending and the swamp climb-out repair in between, and both
  touch this rung. The attribution rests on the two readings only the tax moves — first tree 4 → 7
  (reaching a trunk's fifth log is purely approach pricing) and the retire rows for 「never got
  closer, actually unreachable」 falling 49 → 19 — not on the run-level delta. That 19 has no floor
  to compare against yet, so it is recorded as a number, not as a verdict on whether a second cause
  remains.
  `pathfinderBreakCostMultiplier` is deliberately untouched — one variable at a time.

- **The bed rung is gating.** It was the only rung below `JourneyLedger.FLOOR` still shipping
  `gating=false`, with FURNACE, IRON and PORTAL_KIT above it already true — so a bed regression was
  the one regression under the floor that could not turn a run red. It has been green for eight
  consecutive ladder runs. This does not change the reported height: that walks `criticalPath()`,
  which excludes BED on purpose, because a bed is not progress toward the dragon.

- **The trunk tax is waived for the leg that goes to fetch a log, and only for that leg.**
  `pathfinderLogBreakTax` ships at 3.0 so A* stops routing through forests it is merely passing,
  which is right everywhere except the one job whose whole purpose is to chew through a tree:
  reaching the fifth log of a trunk means breaking the four under it, and at 3× those paths price
  out. Measured on the wood rung, same seed and vehicle, with the tax as the differing setting —
  13 logs / 2 914 ticks at 1.0 against 6 logs / 13 899 ticks at 3.0. Those are two separate runs
  rather than a same-day A/B, so what names the tax is the 49 rows naming the mechanism, not the
  tick counts. (Those rows printed as `[mine] no
  approach to stand`; `86f59fde` renamed them the next day, so a current run says the same thing as
  `[mine] blacklist <pos>（<why>）` — grepping the old wording now returns zero and reads as a fix.)
  The waiver is derived from `MineProcess`'s current target rather than latched beside it, so it
  lapses on the same line that aims somewhere else; the leaf-clearing and overburden sub-goals get
  the right answer for free. Travel still pays 3×, which is what globally restoring the tax to 1.0
  would have thrown away. The state machine is covered by three scenes; the multiplication itself is
  not, and cannot be here — see the next entry but one.

- **The server rig cancels the process it is replacing.** `ServerWorldDriver.runProcess` and
  `mine()` dropped the outgoing process's reference and nothing else, while the client's
  `UserTaskChain.setProcess` has always cancelled it first. That asymmetry was invisible for as long
  as no process owned anything outside itself, and one now does: a scene handed the driver a new
  order mid-trunk would have leaked the trunk-tax waiver into every scene after it — nothing failing,
  prices merely changing. Both entry points now go through the same door.

- **Recorded, not changed: the two world views price breaking differently, and one of them not at
  all.** `ClientWorldView` applies the floating tax, the wrong-tool ×3, the trunk tax and the dig
  multiplier; `LevelWorldView` — which is what the server body plans through — applies none of the
  four, and `ServerWorldView.breakCost` returns infinity. So on a dedicated server every one of those
  prices is inert, and a scene asking "will A* choose to dig through here" is asking about a cost
  table that topology never consults. That is why the waiver's scenes test its state machine and
  leave the arithmetic to the live ladder. Tracked as J33.

- **The water climb-out gets its own crest gate back, because the unified one was unsatisfiable
  there.** Four sites asked "have the feet risen clear of this cell so vanilla will accept a block
  in it", two with `+0.9` and two with `+1.0`, and the two constants were folded into one
  `feetClearOf` at `+1.0` on the reading that `[+0.9, +1.0)` is a band vanilla always refuses. Both
  halves of that reading were wrong. `isUnobstructed` tests the collision shape of the state being
  **placed**, not the cell it goes into, and the block this takeover carries is mud —
  `MudBlock.SHAPE = Block.box(0,0,0,16,14,16)`, 0.875 tall, as are soul sand, farmland and dirt
  path — so a body at `cell.y + 0.95` clears it by 0.075 and the placement lands. Worse, on the
  locked column the fill cell IS the body's own foot cell, where `p.getY() >= floor(p.getY()) + 1.0`
  is a contradiction: the gate was not tightened, it was welded shut, for every body and every held
  item. `crestClearOf` (`+0.9`) is back at that one site. `feetClearOf` keeps `+1.0` and now has
  exactly one caller, `WalkerTickClimb:1037`; the other two of the four never moved and spell the
  same bound inline (`WalkerTickClimb:1066`, `WalkerTickDrive:246`). All three fill the OLD feet
  cell after a jump, which is reachable at the bob crest and is the right boundary for the full
  cubes they hold. The debug line's `need=` prints the bound it actually used.

- **`wd.waterLowBank` was the whole mechanism in eight ticks, and nobody had read it.** The
  regression surface of the unification was exactly one scene, and the two runs are line-identical
  through it except for one field: `cleared=true(p.y=206.98 need=206.9)` against
  `cleared=false(p.y=206.98 need=207.0)`. What follows the `true` is the climb-out working — the
  cell turns solid, `soleOnSolid` reads a full footprint, the ground-jump gate fires `+0.42`, and
  the body arrives one cell higher to do it again, three times, out of the water. Three successive
  commits had explained that as「the clicks are all refused and the body walks out on the forward
  press」and built a comment, a ledger clause and a scene assertion on top of it.

- **`wd.pillarLedgerClearsOnARealPlace` can now stage what it asserts.** It pinned the body at
  `surface + 1.05` holding cobblestone, which lifts the feet out of the water: `colFoot` stops being
  water, the fill cell degenerates to the foot cell one row up, and the gate starts asking for
  `surface + 2.0` — a height the pin itself forbids. It could only ever fail. Now it pins inside the
  band (`surface + 0.95`, feet still in water) and holds mud, so the click lands legally. Two guards
  came with it, because a bare zero does not name its own cause: the counter must have been non-zero
  **on** the fill tick (or the assertion is `0 == 0`), and the takeover must still be engaged when
  the zero is read (every bail path zeroes the same counter). The read itself moved one tick later,
  which is where it always belonged — `climboutPlaceTick` reads the ledger before it clicks, so the
  landing is only visible to the next tick. `Walker.pillarEngaged()` exists for that second guard.

## 2026-08-22

- **`ServerPlayerAvatar` publishes the selected slot instead of writing it in secret.** Every place
  this avatar moved the hand — `holdPlaceable` (twice), `selectTool`, `setSelectedSlot`, `holdItem`
  — assigned `inv.selected` and sent nothing, on the reasoning that "this body's connection swallows
  packets anyway". True of a headless `AvatarFakePlayer`; false of an adopted real player, which has
  a live connection and a client that goes on believing its own slot. `carryTo` now sends a
  `ClientboundSetCarriedItemPacket` whenever the value actually changes, which is the same path
  vanilla's own middle-click takes (`handlePickItem`), and `grep "selected\s*=" bot/sim/` is down to
  the two lines inside `carryTo` itself. Headless behaviour is unchanged three ways over: the packet
  dies in `AvatarNetHandler.send` for bodies A and B and in `SilentConnection` for body C
  (`isTerminal()` is false, so the `close()` branch is never taken); `fp.connection` is non-null on
  all four bodies today; and the packet class carries no `@Environment(CLIENT)` — `PlayerList`, a
  pure server class, constructs it twice. The published slot is not free: a divergence that used to
  be permanent becomes an echo window of at most one round trip, mitigated by not sending when the
  value has not moved. Two comments that asserted the old reasoning were removed rather than left to
  send the next reader back down the same path.
- **A corpse is no longer offered as a sheep worth killing.** `JourneyRig.woolNearby` filtered lambs
  and sheared sheep — both of which drop no wool — and never asked whether the sheep was alive, even
  though its own first line promises "every sheep near the body that **would really drop wool**". A
  sheep at zero health stays in the level while its death animation runs, stays unsheared and stays
  an adult, so it kept counting as a candidate. The bed rung then reported `flock = 6 只可剪`
  unchanged across five consecutive rounds that each claimed a kill, banked nothing in any of them,
  and failed the rung with `2 × white` after ten. Corpses are now excluded from the candidate list
  and counted separately by `deadSheepNearby`, because how many are lying around is itself the
  reading that separates "the flock is thin" from "the same body is being killed again".
- **The killing blow is sampled every tick instead of asked for after the death.** The IRON rung
  ended with `death.cause = Player118 died`, naming no killer, while the same log said
  `Player118 drowned` on the line **above** it. The row was not asking the wrong question — it calls
  `getCombatTracker().getDeathMessage()`, which is what vanilla itself prints from. It came back
  generic because `CombatTracker.recheckStatus()` clears every entry the moment `!mob.isAlive()`,
  and that runs inside the same server tick as the death: by the time a per-tick poll sees health at
  zero, the record it wants has been emptied by the event it is reacting to. `getLastDamageSource()`
  expires on its own 40-tick timer for the same reason. `JourneyRig.rememberTheBlow` now compares
  health every tick and names the source at the tick it drops, keeping the last eight, so `fall
  −3.0→17.0@2711` and eight rows of `starve −1.0` stop reading as the same corpse at the bottom of
  the same shaft.
- **A hand is held on both bodies now, because only one of them was ever told.** On
  `runJourneyIntegratedServer` the ladder's body is an adopted real `ServerPlayer` with a live
  client, and its selected hotbar slot has **two authors that cannot see each other**.
  `ServerPlayerAvatar.selectTool` — the engine's `MineProcess` path, which this ladder still steers
  for `d.mine` — writes `inv.selected` on the server and sends no packet; its comment says "this
  body's connection swallows them anyway", which is true of a headless `AvatarFakePlayer` and false
  here. `BotInteract.ensureHolding` then opens with `if (inv.getSelected().getItem() == item) return
  true;`, correct for a real player whose selected slot only ever moves from the client, and wrong
  for a body a second helm steers. So a mine between two uses moved the server's hand, the next hold
  saw the client's hand already right and sent nothing, and the server ran the **wrong item's**
  `use`. A pickaxe's `use` returns `PASS`: no exception, no chat, no sound, no log line — byte-
  identical to every other way a use can do nothing. Measured on rung 12: exactly **one** use ever
  took effect server-side (the first, before any mining), and every one after it was silent.
  `WorldDriverJourneyScenes.holdBoth` is the twin of `aimBoth`, one field over — each body resolves
  the slot **by item within its own inventory**, so it stays correct even after two inventories have
  diverged, and it returns the CLIENT's answer because the client is the body that runs `useItem`.
- **What it cost to find, and the three readings that could not say it.** The pour had
  `.hand` (the SERVER, before the selection packet has flown), `.result` (the CLIENT's own return
  value — and `sidedSuccess` makes `SUCCESS` mean only "the client ran it") and `.spent` (the SERVER
  after a round trip): three readings, two bodies, three moments, no two describing the same thing.
  Two prettier mechanisms died to `javap -c` first — the server re-raying with a stale angle
  (`ServerboundUseItemPacket` **carries** yRot/xRot and `handleUseItem` adopts them at bytecode 123,
  before `useItem` at 141) and the slot packet losing a race to the use packet
  (`ensureHasSentCarriedItem()` is at offset 15, ahead of `startPrediction`). Both exclusions are now
  in the javadoc so the next reader cannot re-walk them. What actually named the defect was the
  **stock table** — `waterFill` succeeded, `water0.spent = water_bucket 1→1`, `lava0 lava_bucket
  0→0`, server stock `空=0 水=1 岩浆=0` — plus the run's own prediction gate exonerating the ray
  (`lava0.aimsAt#3 = -9,63,18 minecraft:lava 源块=true` at 3.5 m).
- **`handsAtUse` is the repo's first reading of two bodies at one moment.** One row, at the instant
  of the use: both bodies' slot, item, eye to the centimetre, angle, and where each one's ray stops
  in **both** fluid modes (an empty bucket clips `SOURCE_ONLY`, a full one `NONE`, and the two differ
  exactly where this rung lives). It exists because a pour that does nothing has two causes vanilla
  logs identically — wrong item in hand, or `getPlayerPOVHitResult` returning `MISS` inside the 4.5-
  block cap — and neither speaks. Post-fix it reads 16 rows with **zero divergence**, and rung 12's
  ten pours went from 0 spent to 16 of 16 (`ticks 5312 → 14525`). `aimedAt` was widened from
  `ServerPlayer` to `Player` to make it; `Player` is also the widest type safe to name in code that
  also runs headless, which is why `Avatar.player()` is declared to return it.
- **The engine-side half is filed, not fixed here.** `ServerPlayerAvatar.selectTool` / `holdItem` /
  `setSelectedSlot` all write `inv.selected` without a `ClientboundSetCarriedItemPacket`. Correct for
  a headless body, a silent two-way divergence source for an adopted one. The ladder is covered by
  `holdBoth`; any caller going through the engine helm still steps in it.
- **The same defect had a second, costlier victim: placing.** Every hold in the journey package went
  through the client alone, while `placeInto` → `placeOn` → `gameMode.useItemOn` and `TowerProcess`
  are all decided by the **server's** hand. Rung 12's ninth cell died on it in a way that read as a
  terrain problem: the tower stopped on DRY ground (`climb.2 = 3,56,19 above=air onGround=true
  water=false`) with `stalled=null`, `state onGround=true inWater=false y=56.00` and `stock
  minecraft:cobblestone ×137` — **the server count never moving**, the `spent 1→1` signature one verb
  over. A pickaxe's `useOn` against a block face does nothing, silently; the client's builder saw no
  error because its own prediction had placed the block. `JourneyShaft` then ends the whole tower
  after one course with no Y gain, so a wrong hand cost the entire raise, and the pinned climb fell
  through to a `Goal.YLevel` fallback that is **column-blind by construction** and walked the body
  four cells off the column the pour's ray was computed for (`endedIn=-1,19`, ray pinned to `3,19`).
  That fallback's own justification (`JourneyShaft` climbPinned) rests on the alcove being flooded —
  "a tower cannot START in water" — and this run measured `water=false`: a remedy admitted for one
  occasion firing on an occasion where its premise does not hold. All nine single-body holds now go
  through `holdBoth`.
- **Rung 12 lights the portal.** `wd.rehearse12PortalLit` PASS at 20487 ticks: `frame.cast = 10/10`
  with `0` cells lost, `frame.obsidian = 10/10`, portal lit 6 cells, and the two raises that failed
  the run before now land (`water9.raisedY = 60/60`, `cast9.raisedY = 59/59`) with `spent 1→0` on
  each. Zero `holdBoth.*` rows — the two inventories never diverged. Four of the nine converted call
  sites live outside rung 12 (`JourneyEndRungs`, `JourneyShelter`, `JourneyStairs`), so this
  rehearsal cannot speak for them; the full ladder is what does.
- **The last unscripted rung has steps, and the flock is chosen by colour rather than by distance.**
  `wd.journey07Bed` was the ladder's only remaining `unscripted(...)` placeholder. It printed
  `NOT_SCRIPTED` and — because that path records PASS with `skipped=true` — **counted as a pass in
  every summary that did not read the flag**, which is how a ladder with a hole in it kept reporting
  a clean rung 7. It now hunts sheep and crafts a bed. The difficulty is not the hunting: a bed wants
  three wool of ONE colour and a sheep drops a single wool of whatever colour it happens to be, so
  killing the three nearest sheep yields white + brown + black and crafts nothing — the same shape as
  the plank-variant trap the craft resolver taught this ladder once already. The target is therefore
  picked on colour first and distance second, greedily toward whichever colour the bag is nearest
  three of, and `CombatProcess` is handed that individual's **entity id** rather than
  `"minecraft:sheep"`, so the sheep that dies is the sheep that was chosen. `JourneyRig.woolNearby`
  filters out lambs and already-sheared sheep, both of which are sheep and neither of which drops
  wool. The rung stays off the critical path (`JourneyStage.requires()` skips it, `criticalPath()`
  excludes it), so a failure still blocks nothing — but "no sheep within 176 blocks, only
  `[chicken, cow, frog, pig]`" is a measured statement about the world, where `NOT_SCRIPTED` was a
  statement about us. **Half the rung is deliberately not done**: `JourneyStage.BED` describes a bed
  "slept in, spawn point moved", and sleeping needs the bed placed (the only placement verb,
  `PlaceNearby`, is package-private) and needs it to be night (forcing night is staging, and this
  ladder's `stagingCalls` must stay 0). The rung records `bed.dayTime` so that half can be decided
  from a reading rather than a guess. `walkHome` grew a key prefix in the same change — two rungs
  chase animals now, and a bed rung recording `food.strandedAt` would name the right cell under the
  wrong rung.
- **A scene gets its body from one place, and that place asks whether minting one is legal here.**
  `SceneBody` replaces 165 direct calls to `ServerWorldDriver.createIsolated` and
  `ServerPlayerAvatar.createUnique`, six of which had been copied into per-file `body(ctx, foot)`
  helpers. The rule it carries is the 2026-08-20 body-selection instruction — `JoinedBody` on the
  dedicated test server *only*, a real client's `LocalPlayer` where there is one — and the word that
  decides the shape is *only*: it divides by TOPOLOGY, not by what a scene is testing. On an
  integrated server the seam refuses and records a skip naming where the coverage lives; everywhere
  else it is the same four lines the call sites already wrote. **Covering only the driver factory
  would have been a lie**: `createUnique` is the other half, 92 of the 165 sites take it, and both
  bottom out in `ServerAvatarBodies.unique`, so a half-gate would have halved the bodies and reported
  the rule as enforced. Three factories (`mint` / `managed` / `bare`), deliberately not merged —
  merging would have added an `unregister` where there was none or emptied an inventory a scene had
  just filled, and the dedicated arm has to stay byte-identical because it is what every skipped
  scene's coverage is handed to. Verified: `stagewrightDedicatedServerFabric` before and after are
  the same 306 scenes with the same 302/3/1 and the same 25 skips, and **not one scene changed its
  conclusion**.
- **The integrated gate holds until a player is really there.** Both loaders' `stagewrightIntegratedServer`
  were missing `stagewright.awaitPlayer`, so the suite armed at `SERVER_STARTED` — before the local
  player is placed. A body-source rule that asked 「is a human here」 would then answer differently
  part-way through one run: scenes that got in early mint, later ones skip, and the split is decided
  by boot speed. Fixed on both sides — the predicate now asks only about the shape of the JVM (a
  client hosting its own world, with the client half of the driver loaded), which is settled before
  the first scene, and the run configuration guarantees the client is actually there.
- **The comment that denied a seam its own run had exercised.** `fabric/build.gradle` told the reader
  all three ladder topologies drive the ladder's own avatar and that driving the human client's player
  「does not exist」. `journeyIntegratedServer` has adopted the real player for some time, and a run of
  it recorded `journey.body=real:ServerPlayer Player452` against the headless arm's `joined` — that
  pair is how the deep-water jump gate was found. Rewritten to say which topology does which, and why
  `realPlayerBodies` stays on regardless.
- **Both portal directions now share one crossing driver.** `JourneyPortalEntry.crossThrough(ctx, rig,
  portal, Crossing)` is what rung 13 already was, with the only two direction-specific things — which
  world the body is leaving, and what happens once it is out — lifted into a parameter. Rung 17's walk
  home had a second, eight-line implementation of the same wait, and it carried the same defect rung 13
  had already diagnosed and fixed: `settle` unregisters the driver the moment its process reports
  finished, an `IntentProcess` already at its goal finishes on tick one, and vanilla notices a portal
  only through a one-tick flag that nothing but a `move()` re-arms. Measured — the body stood INSIDE
  `nether_portal` at `105,93,7` for the whole 1600-tick wait and was never taken. Rung 17 also inherits
  what it never had: the doorway survey, digging a blocked doorstep open, walking a drifted body back
  in, the two failure messages that distinguish 「could not reach the door」 from 「stood in it and was
  not sent」, and the `portal.ticked` reading that separates those two causes.
- **The End-portal wait keeps its undriven shape, with the reason written down.** It is safe only
  because `EndPortalBlock`'s transition time is zero, so the flag is armed and consumed inside the
  walk's own last tick. That is a constant this code does not control, not a pattern to copy.
- **The walk home finishes in 3D, over five tries.** `march()` judges arrival with `flatDistance` and
  steers with `Goal.XZ` — right for a surface trek to an XZ target, wrong for the one target in rung 17
  that is a specific CELL, since the portal confirmation is a 3D radius. The body stopped 6 blocks away
  flat and 52 below, and the old message blamed a destroyed portal that was standing. The first repair
  was one `Goal.Near` settle, and one settle turned out not to be enough: two rehearsals from a
  byte-identical body position went opposite ways (`121,75,10`, up 34, found the door; `100,23,20`,
  down 18, did not), because the walker's per-tick search budget is spent against a wall-clock slice
  and so the route it holds when a settle ends is not a function of the world alone. It is now five
  legs that scan for the door after each one — the radius is 24 and the successful run found it from
  24.3 away, so a body passing through range mid-climb used to throw that away — and a leg that ends no
  closer with the door overhead pillars up with `TowerProcess` instead of asking the pathfinder the
  same refused question again.
- **The staged return doorway sits at the body's own level.** `netherStandNear` took a `want` position
  and silently discarded its y, scanning each column down from 100 and returning the highest standable
  cell; `buildTheDoorwayAndBankIt` passes the body's own y precisely so the doorway matches what rung
  13 would have left behind, and got a shelf 52 blocks up. That is not a harder test, it is a different
  one — the real ladder's banked cell is where the body walked out, at the body's level by
  construction. The y is now searched outward from the requested one, every other property of the
  answer unchanged, and the staging fails loudly if the doorway still lands more than 24 blocks off.
- **The staged doorway's pocket has a floor.** The clear that opens room around the frame ran from
  `dy=-1`, taking the ground out from under the whole pocket, and only a 4×1 strip was put back — so
  the frame stood on a ledge over a void, a shape no nether portal has. The body walked in on the
  surrounding rock, landed on top of the frame, and could not get off it; the walker's `stride
  floor-guard` and `footing guard` refused every step, correctly, while A* kept returning routes
  through those cells — 816 identical searches from one cell to one goal. The fixture had reproduced
  the class of defect the scene exists to look for.
- **A portal is two doorways, and staging only the far one staged a different world.** With the
  crossing itself finally working, the body left the Nether, arrived `@minecraft:overworld` — and
  stood at `825,10,83` underground in an aquifer, bobbing between two y values while the march burned
  4238 searches on one leg on the `swimUp` branch. Nether y is **not** part of the 8:1 rule; only x
  and z are. So a doorway staged at nether y=33 asks vanilla for an overworld exit at y=33, and with
  no existing portal inside `PortalForcer`'s horizontal search radius to land on, it carves a fresh
  one right there. The real ladder never meets that, because rung 12 lights its portal on the SURFACE
  and rung 13 walks through it — the nether doorway a run banks is the far end of a *pair*.
  `raiseAPortal(level, foot)` is now one implementation used twice, and `raiseTheOverworldHalf` puts
  the near end on the heightmap at the scaled coordinate. Failures there say STAGING, because a body
  that cannot leave the Nether for want of this half reads exactly like rung 17 failing to walk home.
- **Rung 17 passes for the first time.** `wd.rehearse17Stronghold` PASS in 26 261 ticks: out of the
  Nether at `832,64,56` — the 8:1 point exactly, drift 0 — then 28 march legs over 2353 blocks, a
  114-step shaft from y=94 down to y=26, and the portal room with all 12 frames found and the nearest
  2 blocks away. Two `no route progress after 5 consecutive searches` wedges en route; the sidestep
  recovery cleared both. The return now asserts that landing point rather than only the dimension,
  mirroring rung 13 but multiplying by 8 where that one divides, with the forcer's own 128-block
  horizontal search radius as the tolerance.
- **`portal.ticked` is written when the crossing WORKS, not only when it fails.** It sat on two
  failure paths, so the first run that actually crossed produced no row for it at all and the
  question 「how did this one get through」 had to be answered from heartbeats.
- **The heartbeat counted per leg, so the phases that need it most were the silent ones.** The gate
  was `waited % 200 == 0` against a counter that restarts every leg. Rung 17's descent is
  `digDownTo`, and every step of it is `settle(new HoldStill(40), 60, …)` — 114 legs, none longer
  than 60 ticks, so not one ever reached 200 and the counter went back to zero at each. Measured
  result: **5.7 minutes of complete silence from a run that was working**, and separating that from a
  wedge cost a thread dump and two CPU samples (Server thread parked in `waitUntilNextTick`, 5% of a
  24-core box, no application thread busy). The counter is now rig-level and accumulates across legs.
  A phase built from many short legs is not a quiet phase — it is one whose clock keeps being reset.
- **The march's sidestep asked the same question twelve times.** A leg that goes nowhere steps
  sideways rather than re-asking the pathfinder what it just refused — but the offset was a fixed
  perpendicular computed from the body's position and the goal, and **both of those are unchanged
  precisely when the body has not moved**. So every retry produced the identical target. Rung 17,
  measured: legs 37–48 all sat at `-1076,67,1260` and all stepped to `-1085,1238`, twelve times,
  with the identical `best dist=970` refusal, until the march ran out of legs **99 blocks short of
  the stronghold**. The method's own javadoc claimed the sidestep 「asks a question it has not
  already answered」 — true of the first one, false of the eleven after it. The offset now turns with
  the consecutive-wedge count (90°, −90°, ±135°, ±45°, widening each cycle). The first attempt is
  arithmetically identical to what it always was, so a body that used to escape on its first
  sidestep still does, on the same cell by the same route; only the retries differ.
- **Known and unfixed: the futile-search guard cannot see an unexecutable plan.** Two independent
  reasons it stayed silent through those 816 searches. It counts only searches where
  `!res.goalReached()`, and A* *did* reach the goal — the terrain was connected, the drive layer just
  refused it. And its `moved` test is `distSqr > 4`, which the body's two-block oscillation cleared
  every time, resetting the counter. The guard measures whether A* is succeeding, not whether the body
  is getting anywhere. Recorded rather than repaired; nothing ran away this time only because the
  enclosing settle was 409 ticks.
- **`wd.serverEarnsAnEnderPearl` asks for 2 kills, not 4.** Nine runs of the same code scored
  `6,6,6,4,4,4,3,1,3`: the old threshold sat inside the natural spread of the quantity it measured and
  went red about one run in three. The comment beside it already said the systematic break it wanted to
  catch 「would show up as 0 or 1」, which `>= 2` catches and `>= 4` over-claimed. The slowness that used
  to be judged is now only recorded (`fights.slow`), and the first run with that row showed the real
  shape: `80,77,4000,73,79,4000` — bimodal, not slow. A fight resolves in four seconds or never.
- **The server planner counted the hotbar; the executor it drives reaches the whole inventory.**
  `LevelWorldView.placeableBlockCount()` scanned slots 0..8, while `ServerPlayerAvatar.holdPlaceable()`
  has for some time swapped a stack up from slots 9..35 when the hotbar has none. A* was therefore
  stricter than the body it plans for. Two consumers turn that gap into a dead leg: `BridgePlace.eval`
  emits no bridge edge at all when `canPlace()` is false, and `WalkerTickSearch`'s block budget throws
  away a path A* has ALREADY FOUND and re-searches with placing OFF whenever the plan's place edges
  outnumber the count. Over a gap, place-off leaves only walking. Now it counts every slot.
- **Deliberately not mirrored on the client.** `BotInteract.ensureHoldingPlaceableAny` really does stop
  at slot 8 in survival — a real client cannot move a bag stack to the hotbar without working the
  inventory menu — so widening `ClientWorldView` would promise placements that body cannot make. Each
  planner counts its own executor's reach.
- **Two probes, one variable.** `wd.serverPlansABridgeFromTheHotbar` / `…FromTheBackpack` put the same
  64 cobblestone in slot 0 vs slot 20 over the same 4-cell void gap. The backpack arm asserts three
  things, and the first is not decoration: the hotbar really is empty (without it, staging that left a
  stack in slot 0 would make the other two clauses true for the wrong reason), the planner's own count
  is 64, and the body actually bridges across.
- **What this is NOT.** It was found while autopsying a rung-14 corridor death (`fortress.wp8`,
  `failed:no path (expanded=100000)` with 205 placeable blocks carried), and it is **not established as
  that death's cause**: the wp7 leg minutes earlier planned and executed 15 bridge edges, and the
  block-budget consumer's unconditional log line appears zero times in a run whose walker channel was
  live (2021 `[walker]` lines). The corridor cause stays open.
- **`rods.perKill` / the pearl equivalent stopped going negative.** They differenced two ground TOTALS,
  and `dropsNearby` inflates around the BODY — so a rod dropped at one fight simply leaves the window
  once the body walks to the next, and the row printed `…,0,1,0,-1,…` for things coming into existence.
  `JourneyRig.dropStacks` returns entity id → count and `gained()` sums only the positive per-id
  differences, so a new stack contributes its count, a merged stack contributes its growth, and one
  that drifted out contributes nothing.

## 2026-08-21

- **The integrated topology's body was driven through two authorities that never agreed.** The
  ladder adopts the client's real player there, and drove it two ways at once: the per-tick legs
  through the client's own chain (really `LocalPlayer`), and 36 single-shot actuations —
  `holdItem`, `aimAtBlock`, `useItemInHand`, `useBlock` — through a `ServerPlayerAvatar` wrapped
  around the `ServerPlayer`. Vanilla lets the CLIENT own the selected slot (it travels up as
  `ServerboundSetCarriedItemPacket`) and the rotation (up every tick in `MovePlayerPacket.Rot`), so
  those writes landed on a copy nobody was steering.
- **It was measured before it was fixed, and the measurement refuted both standing hypotheses.**
  `wd.actuatorSplitOnAnAdoptedBody` recorded server slot 4 against client 0, and server aim
  (-55.32, 29.55) against client (283.23, 0.00) — **identical ten ticks later**. Not the race
  everyone assumed, and not a write that survived unopposed: the two sides simply held unrelated
  values. Measuring first was deliberate — rerouting and re-running the ladder could not have told
  a working fix from a fix that changed nothing, because both render as green.
- **The ladder could never have caught this.** `runJourneyServer` is headless: no client exists,
  `realPlayerHelm` is false, both halves are the server, and a server cannot disagree with itself.
  Rungs 1-13 are green on a topology where the defect is unreachable. A defect's absence from a
  suite is a fact about the suite's topology, not about the defect.
- **The fix is choosing the right avatar, not writing new actuators.** `ClientPlayerAvatar` already
  did all of it correctly, including the `ServerboundSetCarriedItemPacket` whose absence the ruler
  measured. `BotApi.clientAvatar()` hands it out from the client side — it cannot be constructed in
  `JourneyRig`, because merely NAMING a `net.minecraft.client` type from code that also runs
  headless forces the JVM to resolve it there (StageWright's `DriverFeed` records that exact
  `NoClassDefFoundError`, whose symptom is a server running a whole suite with no player). Built
  fresh per call: it binds `mc.player`, which dies on respawn and dimension change.
- **33 call sites moved, 10 stayed, 2 were split — "all 36" would have created defects.** The
  client's `breakHold` only presses a keybind, so routing `breakItWhereItStands` there turns every
  in-place dig into a silent no-op; `canBreak` is `default -> true` on the client, so routing it
  yields an always-true predicate, which is worse than deleting the check; `placeTally` is not on
  the interface at all. Two sites mixed aiming with breaking on one avatar and now use one of each.
- **A0's acceptance is a second scene, never an edit to the first.**
  `wd.actuatorSplitOnAnAdoptedBody` stays a ruler for the raw divergence, so a future revert
  re-reports it; `wd.actuatorSplitThroughTheClientAvatar` exercises the fixed path. Its assertions
  are on the CLIENT's own values, **not** on the two sides agreeing — agreement is a symmetric
  predicate, equally satisfied by both sides being wrong together. The aim half is asserted as well,
  against a requirement recomputed from geometry; rerouting eight `aimAtBlock` sites with nothing
  but `ctx.record` rows watching them would have left that half able to regress silently.
- **A constant target is an assumption wearing a guard's uniform.** Both criteria have the shape
  「the client ends up at the target value」, which passes with the actuator contributing nothing
  whenever the client already sat there. The first version hardcoded slot 4 and one aim cell, with a
  comment arguing 4 was safe *because it is not 0* — testimony on behalf of a guard that did not
  exist. Both targets are now derived from the pre-write reading: the slot as `(clientSlot + 4) % 9`,
  and the aim cell as the candidate maximising the SMALLER of its two angular gaps, so one axis
  cannot be carried by the other. Measured: the hardcoded cell sat 5.21° from the body's own facing
  against a 5.00° tolerance, leaving yaw no range and pitch doing both jobs; derived, it scores 34.41°.
- **A negative control instead of a ritual that would have rotted.** The aim criterion is only
  evidence if it can fail, and on a healthy tree it never does. Rather than hand-reverting a live
  call site once to watch it go red, the ruler evaluates the twin's *shared* predicate against the
  server path's own reading on every run and records whether it came out false — `有效` ("valid")
  on both runs
  so far. It is `ctx.record`, not `ctx.check`: the ruler has no verdict by design, and asserting
  there would amount to requiring that the defect continue to exist.
- **A chooser must record its input, not just its choice.** The aim cell depends on the body's
  current facing, which varies between runs, so a prediction that misses is ambiguous between a
  broken chooser and a changed input. `aim.选格依据` prints both on one line, and earned it
  immediately: the validating run started at −43.82° rather than the −48.79° the prediction assumed,
  chose a different cell, and recomputing against the recorded input reproduced that cell exactly.
- **The proof is the reversed asymmetry, not the equal numbers.** Same run, same body: the ruler
  reads server 4 / client 0, the fixed path reads server 0 / client 4, converging to 4/4 within ten
  ticks. A false fix that wrote both sides would show 4/4 immediately, with no interval where the
  client leads — so that intermediate state is the packet going up, and it distinguishes two
  mechanisms that share a final state.
- **A green here means the mechanism is right, not that the threading is safe.** Both `thread.*`
  rows read `Server thread`: these calls write client state across a thread boundary, and such
  writes mostly do not throw, so this can be agreement that happens to hold. The coherent fix —
  originating single-shot actions from the client tick chain — is **not built**, and
  `BotApi.clientAvatar()` states it as an open defect rather than as a rule no caller obeys.
- **A test that stages one side and asks the other measures nothing.** The acceptance scene's first
  version put a stone into the SERVER's inventory and called the client's `holdItem`, which searches
  the CLIENT's — so it failed with a symptom identical to the real defect. Reading its numbers would
  have concluded the fix did not work and sent someone to repair working code. Its probe is now
  `setSelectedSlot`, which is independent of inventory contents and exercises the very packet under
  test.
- **Which build produced a reading is now readable, not recalled.** The invalid run records
  `slot.holdItem返回`; the corrected one records `slot.动作`. Changing an assertion's method changes
  its evidence key, so a stale-bytecode run identifies itself instead of looking like a verdict.
- **The gates run on the joined body.** All six now set `-Dworlddriver.realPlayerBodies=true`.
  Predicted and confirmed: NeoForge's `wd.serverAvatarEarnsAdvancement` disappeared, because
  `PlayerAdvancements.award` has an `instanceof FakePlayer` branch that earns nothing. One new red
  on both loaders, `wd.crystalBlastOnThePillar` — and it is the scene losing its isolation rather
  than a driver regression: `body.inLevelEntityIndex` flipped false->true, so `Explosion.explode`
  now finds the body and launches it 5 blocks sideways off obsidian that never broke. The scene
  asserts footing and is being failed by ballistics; its own class note predicted this in advance.

## 2026-08-20

- **The integrated ladder climbs on the client's real player.** Validating on an integrated server
  is only meaningful if a real player is the one carrying the run out,
  and until now all three topologies spawned an invulnerable fake body beside the real player and
  drove that instead — so the whole validation set this comparison exists to reveal (`fallDistance`
  pinned at 0, `isInvulnerableTo` refusing every source, a death that is a no-op, an advancement
  never awarded) was missing on the client topologies too. `JourneyRig.spawnBody()` now ADOPTS the
  player that is already there on `runJourneyIntegratedServer`.
- **How the same rung code drives either body: the helm, not the verbs.** Rewriting 25 000 lines of
  rungs into `mc.bot.*` verb calls was never on. `BotProcess.tick(Minecraft,…)` already
  default-bridges to `tick(Avatar,…)` over a `ClientPlayerAvatar`, so ONE process object drives a
  client `LocalPlayer` and a headless `FakePlayer`. A rung still builds a `TowerProcess` and hands
  it to `rig.drive`; only who advances it changes.
- **Four sibling paths that each engaged the helm became one.** `drive`, `settle`, `mineBlock` and
  `mineCellOrGiveUp` each called `ServerAvatarManager.register` for themselves. Under the real-player
  helm that would step `ServerPlayerAvatar`'s manual physics on a client-controlled body, which the
  client contradicts with its own movement packet every tick and vanilla resolves by rubber-banding.
  Routing all four through `startLeg` makes it structurally unreachable rather than conventionally
  avoided — the shape this repo keeps paying for is an invariant with siblings that ignore it.
- **`mc.execute`, never `onClient`.** The scene body runs on the server thread of a server the client
  is ticking against, and both `DriverApi.awaitMs` and `BotUtil.onClient` block the caller until the
  client answers. Starts are fire-and-forget; completion is polled from the scene's own await
  predicate, which is the only code that already runs on every tick of a leg.
- **One leg reading, not two.** `BotApi.userTaskLeg()` publishes `{seq, busy, kind, error}` as a
  single immutable snapshot. Two independently-volatile fields do not compose into an atomic pair:
  a poll landing between them reads `busy=false` beside the PREVIOUS leg's ending, so 「这一腿刚跑完」
  and「上一腿早跑完、这一腿还没装上」render identically. `busy` goes false only on the client thread
  and only once the process object that was installed has really left the chain, so the window
  between enqueued and installed can never be read as finished.
- **A third evidence key, because the integrated topology changes two variables at once.**
  `journey.steer` (`serverTick/ServerAvatarManager` vs `clientUserTask/ClientPlayerAvatar`) is
  recorded beside `journey.topology` and `journey.body` on every exit path. Without it a divergence
  is explained equally well by「假人的 gap」or by「客户端链和服务端链本来就不同」, and two arms are
  only readable when they differ in ONE variable. The fourth arm that would separate them does not
  exist yet.
- **The joining topology keeps the fake body on purpose.** Its client bot is in the other PROCESS,
  and a `BotProcess` object cannot cross a socket. `journey.body` says so rather than leaving it to
  be inferred.
- **The ladder's searches are bounded by nodes, not by the wall clock.** `pathfinderMaxMs` was 4000;
  it is now `Long.MAX_VALUE/2` with an explicit `pathfinderMaxNodes = 100_000`, the shape 58 scene
  sites already use, for the reason `PathFinder`'s own comment gives: a millisecond cap makes the
  same search answer differently depending on how busy the box is. Measured before changing it —
  `STOP cause=` appears zero times across three ladder logs against 496 `search-begin` lines — so
  this bound never once fired and this is hardening, **not** a fix for anything observed, and
  emphatically not a claim that the ladder became reproducible.
- **Readings that stated what was once true now ask.** The out-of-world report hardcoded
  「这具身体 isInvulnerableTo 恒为 true，会一直掉下去」; an adopted real body dies instead, which is a
  different diagnosis and must not print as the same one.

- **The ladder runs under all three topologies now, and every rung says which one it climbed in.**
  `wd.journey*` had exactly one run configuration, and it was the one with no client in the JVM at
  all — so a defect that lives on the client side could not be observed by it, only inferred from
  its absence. That is how `ServerPlayerAvatar.commandUseItem(false)` shipped calling
  `stopUsingItem()` (clears a flag) where `releaseUsingItem()` routes to `ItemStack.releaseUsing`: a
  fully drawn bow「fired」and produced no arrow, silently, past 222 green scenes and four rounds of
  wrong fixes. `journeyIntegratedServer` (a real client hosts the world, one JVM) and
  `journeyDedicatedServerWithClient` + `journeyJoiningClient` (a real client joins over a socket, two
  JVMs, its own port 25701) are the same ladder in their own run directories — own directories
  because a playthrough leaves its trees felled and its shafts dug, so two of them sharing one would
  each measure the other.

  Smoke-tested to rung 2 on both: the integrated run reads
  `journey.topology = integratedServer（真玩家 1：…@minecraft:overworld；mc.bot.* 在本 JVM=true）`,
  the joining run reads `dedicatedServerWithClient（…；mc.bot.* 在本 JVM=false）`, and
  `JoinedPlayerBodies.placeNewPlayer` — which had never once run against an `IntegratedPlayerList` —
  puts `agent-body-1` in the player list on both.

- **What a topology varies, and what it does not.** All three climb on the body
  `JourneyRig.spawnBody()` builds; none of them drives the human client's player. So the fake-player
  gaps — `fallDistance` pinned at 0, `isInvulnerableTo` refusing every source, an advancement that is
  never awarded — are properties of the BODY and are present in all three, and a difference between
  two runs is never explained by them. Driving the real player is unbuilt work rather than a switch:
  this rig hands a `BotProcess` OBJECT to `ServerAvatarManager` while the client side takes verbs and
  polls `status()`; `breakItWhereItStands` is server-only by construction (`Avatar.breakHold` on a
  client sets a keybind and breaks nothing without a multi-tick `continueDestroy`); and `awaitMs` /
  `mc.wait.*` sleep the CALLING thread, which from a scene body is the server thread the client
  process is waiting on. `JourneyRig`'s class note carried a sentence claiming the ladder already ran
  over `mc.bot.*` on the integrated topology; it never has, and that sentence is now what is true.

- **`journey.topology` and `journey.body` on every rung row, including a BLOCKED skip.** A results
  row that does not name its run cannot be compared with the same row from another run, which is the
  only reason to have three. Both are **read off the running game** — `isDedicatedServer()`,
  `BotHooks.isAvailable()`, and the players who are not the driver's own `JoinedBody` — rather than
  echoed back from the `-D` that asked for them, because a launch that did not do what it promised is
  exactly the case these rows exist to catch (a companion client that dies in architectury's
  transformer leaves the server waiting for a player with no timeout, and its own log looks fine).
  `bodyIsInvulnerable()` stopped being a literal `return true` for the same reason: both bodies do
  override `isInvulnerableTo`, so the value is unchanged, but a hardcoded row cannot report the day
  somebody drops the override for a survival-fidelity run.

- **`-Dworlddriver.realPlayerBodies=true` stays on for the client topologies, and it is not a copied
  line.** `ServerLevel.players()` is per level and the human client never leaves the overworld: rungs
  14–15 ask the NETHER's list (`BaseSpawner.isNearPlayer`) and 19–20 ask the END's
  (`EndDragonFight.tick`). Dropping the flag on a run that has a real player would produce no blazes
  and no dragon, silently, in a run that looks better resourced than the headless one.

- **The port-pinning guard is a rule about the family now, not a list of names.**
  `runConfigs.configureEach` in `fabric/build.gradle` excluded the self-driving runs by enumerating
  them, and the enumeration silently stopped covering the ladder the moment it grew a second and
  third topology — the new names matched no clause, fell through, and would have had their ephemeral
  agent ports overwritten with the pinned 39800/39801 pair. On the two-process topology that is two
  JVMs binding one port; everywhere else it is a headless run fighting a live dev client. A guard
  whose failure mode is「a config added later is quietly not covered」cannot be a list.

- **The ladder's own provisioning caught up with the framework's.** It deleted `world/` and nothing
  else, which was survivable while there was one ladder and nobody diffed its output. It now also
  deletes `saves/` (a client keeps its world there, so the integrated topology would otherwise reuse
  a played one forever), the stale results and heartbeat files (a run that dies before writing a
  header leaves the previous run's complete, plausible file exactly where a reader expects this
  one), and seeds `options.txt` with `pauseOnLostFocus:false` — vanilla singleplayer pauses when the
  window loses focus, which on a desktop stops the integrated server dead and reports a step timeout
  on whatever leg was in flight when somebody alt-tabbed.

- **A flight that laid nothing because the body was standing on its own bottom step, and a rule that
  answered two findings with one sentence.** `JourneyRamp.lay` stopped when a pass laid nothing new,
  on the grounds that「walking changes nothing when the block that refused is the one the next stand
  rests on」. That is true of a REFUSED placement and false of a body standing in the cell, and the
  ladder run of 2026-08-20 printed both an hour apart:

  ```
  cell.9.ramp.step.2   = 3, 58, 20 垫不上（… 六邻没有能贴的实心面），身体 0, 58, 19
  cell.9.ramp.step.2#2 = 3, 58, 20 垫不上（… 六邻没有能贴的实心面），身体 2, 56, 20
  cast9.ramp.flight    = 3 级：2, 56, 20 → 3, 57, 20 → 2, 58, 20（… 身体 2, 56, 20）
  cast9.ramp.laid      = 0/3 级垫好了（身体 2, 56, 20）
  ```

  The first pair is the same cell refused from two stands nine blocks apart — `#2` is the rig's own
  duplicate-key marker — and the rule earning its keep. The second is `flight.get(0).below()` being
  the cell the body was standing in, where one cell sideways is the whole answer. `Stop` now names
  why a pass stopped and `stepAsideFor` spends one step-aside on `BODY_IN_THE_WAY` and none on the
  other three; the step-aside is handed back only by a pass that makes progress, so a body that
  cannot get off the flight asks twice and stops.

- **The loop can be driven by a scene now, which is why the fix is measured rather than argued.**
  The walk-and-place loop needed a `JourneyRig` for four services and only two of them were real:
  the other two are a level and a body, which any scene has, and the placement comes off the
  `Avatar` interface (`JourneyStairs.placeInto` grew an `Avatar` overload). `layWhereItStands` and
  `stepAsideFor` are therefore ordinary static functions, and `wd.rampStepsAsideWhenTheBodyIsInItsOwnStep`
  calls them over a staged alcove with a real body and real cobblestone. What is left in `lay` is
  the `walkTo` and the recursion, and those two lines are covered by reading the diff — the scene's
  own javadoc says so, and substitutes putting the body in the cell the decision named.

- **The planner is not where this belongs, enumerated against the run's own geometry.** Refusing to
  plan a course into the body's cell — the walkable twin of the sight-line reservation — has no
  second answer here. From the landing `2,59,20` the descent has three continuations and with
  `2,56,20` forbidden all three die: `2,58,19` needs `2,57,19`, the descent staircase's head room;
  `3,58,20` continues only into `2,57,20` (whose support IS the body's cell), `3,57,19` and
  `3,57,21`, both already cobblestone from earlier cells' flights; `2,58,21` continues into the same
  three. A reservation there would have moved the failure one leg earlier.

- **The pinned tower's drift into the flooded floor row is a consequence of the empty flight, not a
  second defect.** `wd.rampFootholdRisesWithTheFlightItLaid` measures `JourneyShaft.footholdInColumn`
  on the landing's column before and after the production loop runs: before, the column's only cell
  with anything solid under it is the alcove floor row, and that row is under water — which is what
  `climb.12.afloat = 2, 56, 18 浮在水里，8 次都没落地` reports and what a tower cannot start from.
  After the flight, the same call returns a dry cell three rows up, and it is a step of the flight.
  The column had one foothold because the staircase that would have given it three was never built.

- **`approach` says where it went.** Cast nine printed the body at `2, 56, 20` twice — once at
  `buildTo` entry and once in `.laid` — so `approach` either found nowhere to walk to or walked and
  did not arrive, and the run could not say which, because it wrote no row at all. `.stand` and
  `.standShort` are unconditional for that reason. No arena in this repo can see a failed walk, so
  if the WALK is the remaining blocker only the ladder will say so.

- **The fourth rung-12 family — a finished ring cell in the way of an uncast one — is neither an
  ordering problem nor the ring's shape, and the hundred「occupied stands」are the alcove's own
  rock.** Established rather than argued, because the fix each reading points at is a different fix.
  The run after the borrowed-step take-back landed shows cast 8 pouring (`cast8.clear3 = 1 格要清 …`,
  `cast8.result = CONSUME`) and cast 9 — `4,60,20`, the last cell — dying on the FIRED ray:

  ```
  cast9.picks.1 = 4, 60, 19 Block{minecraft:obsidian} face=up → 落进 4, 61, 19
                  （想浇 4, 60, 20，瞄 5, 60, 20，身体 3, 60, 19）
  ```

  The blocker is real and is this rung's own obsidian. The body, however, is at `z=19` and the target
  at `z=20`: the shot is a diagonal from the NEXT RANK, and a diagonal is the only shape that can
  reach a neighbour's cell at all.

- **Ordering cannot help, and one staging per cell proves it for all 3 628 800 orders.**
  `wd.pourLineRingOrderCannotShadowAPour` stages each ring cell with all nine others already
  obsidian — the worst shadow any order can produce, and every order casts a subset of those nine.
  All ten keep columns in their own rank, and all ten keep one at the row `standLevelWith` verifies
  (`target.y - 1`; the bottom pair's verified row is under the alcove floor and is excluded by the
  geometry, not by taste). The shadow is a property of the RANK *and the ROW*: the arm's row-by-row
  control reads `y221:1 y222:0 y223:0 y224:0 y225:1` for the neighbouring rank, with `y223` the row
  the raise asks for. Its first draft swept the rows together, and its own rig check caught that.

- **`落脚格被占=100` is the scan reaching outside the excavation.**
  `wd.pourLineOccupiedStandsAreOutsideTheAlcove` splits the vote against the carved volume:
  `101 = 100 outside + 1 inside`, and the one inside is a registered flight step. The arena
  reproduces the run's 100 exactly — the scan is four cells back and two either side of a mould
  pushed two out of a five-wide alcove, so most of it is the rock the alcove was cut into. Single
  digits of scaffolding cannot explain a hundred, so this is **not** another instance of「a
  recovery's placements become the next step's obstacle」 and the no-go list is the wrong place to
  extend. That arm's exact-sum criterion also caught the arena being one row too shallow: 20 outside
  candidates had no floor staged under them and were refused as `脚下不实心` instead — a
  「mostly rock」criterion would have passed over it.

- **No production change.** What is left is the DELIVERY, and the run names it:
  `cast9.ramp.laid = 0/3 级垫好了（身体 2, 56, 20）` — a flight that laid nothing because the body was
  standing on its own bottom support, whose refusal `JourneyRamp.lay` treats as「walking changes
  nothing」— then `cast9.raisedY = 59/59（停在 3,17，指定柱 2,20，不是同一柱）`. The column the ray
  chose was right; nothing got the body into it. That lives inside a walk-and-place loop that needs a
  `JourneyRig` to drive, so it is written down rather than fixed blind.


- **The step-advance log is budgeted per LEG now, not per walker, and it says whether it is
  complete.** A walker outlives a whole rung, so the old 8-line budget was spent in the opening
  seconds of the 5 209-tick crossing and the four wedged hops — 900 ticks each, 61 to 76 walk edges
  apiece — produced not one advance line between them. That is exactly the log that would say
  whether the pointer advanced through nodes the body never walked. Sixty-four per leg: it covers
  the 61 edges the worst measured hop walked, and 24 hops x 64 x ~300 chars is about 460 KB for a
  whole crossing — still a log a human opens, which an uncapped one over a wedged hop would not be.

  <p>The leg boundary is `JourneyFlight`'s constructor, which is where the `guardForcedRepaths`
  delta is already taken and the only place a `JourneyFlight` is built. One definition of「leg」,
  not a second one. `Walker.legEpoch` gates a log budget and nothing else — no decision the bot
  makes can observe it — which is what makes a static safe here where `lastTickTrace`'s note says
  one would not be.

  <p>And the leg reports its own budget usage (`步进记了 N 条（记满了…／…是完整的）`), because a
  reader cannot otherwise tell「this hop advanced 61 times and all 61 are here」from「this hop
  advanced 300 times and you have the first 64」. Same lesson the landing allowance taught from the
  other side one commit ago.

- **A leg now measures whether its plan points BACKWARDS**, per grounded tick: the node's distance
  to the leg's goal minus the body's own (`计划最往回指`). The forced-repath line names the discarded
  plan's last node, but only when a discard happens — and「the plans themselves route backwards」is
  precisely the branch where none does. This needs no plan end node and no plumbing: it is computed
  from the goal the leg already holds. A leg that walks 61 edges to a net −8 either shows a positive
  worst here or it does not, and that is the whole question.

- **Written down beside the guard: it is also an unplanned bridge-builder.** 491 fires, 142 blocks
  plugged, a 127-block dirt causeway across a lava sea that no plan asked for, and a crossing that
  then shuttled along the bridge it had made. Recorded in `strideFloorGuard`'s own javadoc and
  **deliberately not acted on** — the backfill may be load-bearing, since without it the body may
  have no route across a lava sea at all, and that is a decision the next run's readings should make,
  not a paragraph.

- **Rung 14's shuttle: the box is a lava sea, and the only ground in it is the causeway the body
  built itself.** Read out of that run's own region files rather than inferred — 18 458 lava cells
  against 2 543 netherrack in `x∈[62,100] z∈[76,112] y∈[20,50]`, and **127 dirt cells** running
  diagonally from `(74,86)` to `(96,110)`. Dirt does not generate in nether wastes: that causeway is
  the body's. It was not planned either — the plans walked one `bridgePlace` edge per hop, while the
  **stride floor-guard fired 491 times in that crossing and plugged 142 blocks**, on 184 distinct
  cells of which only 5 ever reached the 12-fire plug dwell. The crossing bridged 30 blocks of lava
  sea one safety backfill at a time, reached the tip, and walked back down its own bridge.

- **Which of the two possible causes it is cannot be decided from that run, and saying so is the
  finding.** A leg that walks 61–76 edges to a net −8..−28 has either been given plans that route
  backwards or has had good plans taken away from it under its feet. Both fit every row: `goto.N =
  end=null err=null` on all four wedged hops (no error, no verdict, the hop's tick budget cut it),
  `离计划最远 9.12/10.34 格` while grounded with `move=walk` (a one-cell edge whose node is ten cells
  away), and search counts that do not separate them (hop 9 wedged on 42 searches, hop 2 was healthy
  on 34). The waypoint-standability theory died on the same table: hop 2 aimed at a column with
  7/169 standable neighbours and walked 42/48, hop 6 aimed at 134/169 and wedged.

- **The reason it cannot be decided is that the walker's plan-discard was silent.** `guardPinStreak
  >= 30 → path = null` logged nothing and was counted nowhere, and with `GUARD_PIN_HOLD = 8` a fire
  every eight ticks keeps that streak alive — the crossing had fires in 132 of its 187 seconds, up
  to 19 in one second. So it now says so, once per event, naming the streak length, the plan it is
  throwing away (remaining nodes and last node), the body, and **how many DISTINCT stride cells the
  streak covered**. That last number is the one that separates the two situations the counter was
  built for: a livelock is one cell (the run that motivated it was 567 pins at one cell), a rim walk
  is many. `JourneyFlight` reports the per-leg delta beside the moves the leg walked.

  <p>**Nothing branches on it.** Whether the streak should reset when the cell moves is a behaviour
  question this run cannot answer — `wd.serverKeepsWalkingAtALavaRim` already records that the
  escape hatch is reached in one approach shape and not the other. Instrument first.

- **`wd.guardRepathSeparatesARimWalkFromALivelock`** stages one lava trench and drives it twice, the
  only variable being whether the body is allowed to travel along the shore. Both arms must force a
  repath — that is the control, and an arm where either does not fails as THE RIG — and the line must
  then report 1 cell for the body held against one lip and more for the body walking the rim.
  Sabotage-verified: with the distinct-cell count pinned to 1 the arm fails. The first cut aimed the
  travelling arm at 150°, which is mostly −z; the body walked backwards off the arena, pinned on one
  cell, and the rim reported the livelock's own answer.

- **The landing allowance did not cost the next ladder run anything: it never ran.** The run after it
  went 286 blocks short against the previous run's 141, and the allowance is not why.
  `settleToGround` writes a `fortress.landing.<hop>` row unconditionally on entry, before its settle,
  and **the results file contains none** — zero in nine hops, so every hop ended grounded, the
  predicate declined and no `HoldStill` ever ran. Zero ticks spent, zero trajectories changed. The
  row was added for exactly this: a wait that costs nothing is indistinguishable from a wait that
  never happened unless it says which.

- **The two runs cannot be compared, and the divergence is visible at hop 2.** Same seed, same
  arrival cell, hop 1 ending at the same place — then, at the same lip, one tick apart:

  | | run A (no allowance) | run B (allowance) |
  |---|---|---|
  | `ground.2.0` | `t=105 (50.325, 53.0000, 50.994) 速度 (0.091, -0.078, 0.065)` | `t=106 (50.321, 53.0000, 51.005) 速度 (0.093, -0.078, 0.062)` |
  | plan in hand | `50,47,50[fall3]（第 2/19 步）` | `49,53,50[walk]（第 1/21 步）` |
  | fall | 8 blocks | 3, then 7 |

  Four thousandths of a block apart, and a **different plan** — 19 steps against 21. `PathFinder`
  budgets itself in wall-clock (`advance(sliceMs)` stops on `System.nanoTime()`, the search on
  `spentMs > maxMs`), so how many nodes A\* expands per tick is a property of the machine that hour.
  A fixed seed does not make this rung reproducible, and n=1 per version cannot rank two versions of
  anything downstream of a plan.

- **The new run died of something else entirely: a shuttle, not a stop.** Terminating condition
  moved from `hazardBlockingARetry` to `MAX_WEDGED_HOPS` (`连着 4 段没比纪录（263 格）更近`). Hops 1–3
  were the healthiest this crossing has walked — 128 blocks in 1 230 ticks, **9.6 tick/block against
  the previous run's 11.4** — and then hops 4, 6, 8 and 9 each burned their full 900 ticks inside one
  box (x∈[69,96], z∈[77,108], y≈43), walking 61–76 edges while 9–10 blocks off the node they were
  steered at, cornering on block edges for up to 23% of their grounded ticks. The 37.7 tick/block
  headline is that shuttle, not the walking.

- **`surroundings` — the row every wedged hop prints — could not tell a body standing from a body
  falling.** It asks the cell under the body's CENTRE, and a player is 0.6 wide:

  ```
  fortress.around.8 = 脚下=air …… onGround=true 落速=-0.08 血=20 脚下到实心=>16
  ```

  That reads as a body over a void. It was a body standing, cornered on a neighbour with its own
  column open sixteen down — recoverable only from a different row of a different hop (hop 9's
  flight, `y 43→43`). A body one tick past a lip prints the same three readings for the opposite
  reason, because `onGround` is a tick stale there. `wd.crossingRowSeparatesAPerchFromMidAir` stages
  both over one shaft and measured the rows **byte-identical** while their soles read `0.1500/0.36`
  and `0.0000/0.36`. The row now carries the sole and its per-cell row, through
  `WalkerGeometry.soleOnSolid`/`soleRow` — the repo's single enumeration, so this row and the guards
  that steer on it cannot disagree about what standing means. `JourneyFlight` learned this for the
  recorder already; the crossing's own snapshot never got it.

  <p>The arena's own shaft is 18 blocks deep and that is squeezed, not chosen: deeper than the row's
  16-cell probe so both bodies read `>16`, shallower than what the walker refuses. The first cut made
  it bottomless, `strideFloorGuard` correctly killed the momentum and sneak-pinned the body on a
  0.0001-wide sliver of the lip for all 160 ticks, and the arm reported a rig failure over a guard
  doing its job.

- **Rung 14's Nether crossing stopped 141 blocks short because a hop's verdict was taken from a body
  one tick above the floor.** The crossing itself is healthy — 11.4 tick/block, 1% of its ticks
  without a plan, 2 968 of a 21 600-tick hop budget spent — and it quit on this:

  ```
  fortress.crossing = 6 段，还差 141 格 …… 第 6 段之后停手：身体还在下坠
                      （179, 43, 198，落速 -0.38 格/tick，脚下到实心 0 格）
  ```

  `脚下到实心 0`: the body was a hair above netherrack, mid-landing, and would have been standing on
  it on the next tick. `hazardBlockingARetry` is right that a walk order cannot act on a falling body
  — its own note says "its position is not where the next plan will start from" — but the reading was
  taken from a body it never let finish falling. Eighteen of twenty-four hops and 16 200 hop ticks
  went unspent over one tick of patience, against 141 blocks the same leg's own pace prices at
  ~1 600 ticks. `oneHop` now wraps its whole continuation in `settleToGround`: when the leg ends with
  the body still falling it gets `LANDING_TICKS = 26` under `HoldStill` first, and only then is the
  hop judged, its distance measured and the next hop started — all four want the same settled body.
  Twenty-six ticks is arithmetic, not caution: vanilla gravity covers 23.4 blocks in 26 ticks and
  `survivableFall(20) = 22` is the deepest dry drop this body walks away from, so anything past the
  allowance is a genuine chasm and the verdict is right to stop on it. A hop that ends on the ground
  pays nothing — the predicate is asked first and the settle skipped.

- **The walker is NOT the defect here, and the measurement says so twice.** Both falls on that leg
  launched from a tick whose sole read `0.0000/0.36` while `onGround` still read true — vanilla's own
  ground sweep disagreed with the flag on the same tick, so it was genuinely a tick stale. But
  nothing in the walker steers on it: `footingGuard` and `strideFloorGuard` both open on
  `WalkerGeometry.soleOnSolid`, which was 0 on that tick, and both were silent for the reason the
  evidence row spells out — **the drops were 4 and 8 blocks** against a lethal line of 22, and the
  row's own re-derivation of the lethal-edge brake off the level ends `→ 不该响`. Teaching either
  guard to refuse those strides is the failure `wd.serverWalksOffASurvivableLedge` was committed to
  catch: a guard that pins at every lip turns a Nether crossing, which is nothing but lips, into a
  wall. The new arena reproduces the launch tick verbatim (`脚底实心 0.0000/0.36，onGround=true，
  vanilla 自己那一问=没有`) and records `守卫钉住 0 tick` beside it.

- **Two arms, one variable: how far it is to the floor.** `wd.crossingWaitsOutASurvivableDrop` walks
  a body off a four-block lip with the guards at their live values and judges the same fall twice —
  once at the instant the leg would have ended (`脚下到实心 0 格，还在下坠`, the control, which fails
  the arm as THE RIG if it comes back clean) and once after the allowance, where it must clear.
  `wd.crossingStillStopsForALongFall` drops the same body thirty-nine blocks: the allowance expires
  with it ten blocks up and the verdict must STILL stop the crossing, so「the verdict now clears」
  cannot be satisfied by deleting the branch. Sabotage-verified: with `LANDING_TICKS = 0` — the
  pre-fix crossing exactly — the first arm fails all three checks and the second stays green.

- **Rung 13 failed again on the next ladder run, faster and one cell east, and neither half of the
  first fix was wrong — both were too narrow.** The 15:20 run lit the portal, surveyed the doorway
  and derived `站 3,57,20 迈进 4,57,20（门洞第 0 排），现在就能走进去`, then spent all three legs
  standing on `3,58,20`, one row directly above that doorstep:

  ```
  portal.walk.1 = XZ 目标 3,57,20：2,58,20 → 3,58,20（挪了 1 格，13 tick） end=arrived
  portal.walk.2 = 3D 目标 3,57,20：3,58,20 → 3,58,20（挪了 0 格，11 tick） end=path-consumed
  portal.walk.3 = XZ 目标 3,57,20：3,58,20 → 3,58,20（挪了 0 格，11 tick） end=arrived
  ```

  **The doorstep was not stale.** Read out of `run-journey`'s own region file rather than inferred:
  `3,57,20` is air over cobblestone at `3,56,20` — standable, correctly derived — and `3,58,20` is
  air whose own floor is air. The body was legitimately perched on the north lip of the cobblestone
  at `3,57,21`, `脚底实心 0.0563`. Nothing invisible was left behind by rung 12.

- **`Goal.XZ` ignores Y by construction, so half the retry legs asked a question the body had already
  answered.** `XZ(3,20,0).reached(3,58,20)` is TRUE — the column matches and the row is not part of
  the question — which is why `walk.1` and `walk.3` both report `arrived` with the body never on the
  doorstep. `walk.3` is a pure no-op that reports success, and because it moved zero cells it also
  fed the two-still-legs terminator that ended the rung. **A descent to a specific cell has to be a
  3D goal**, so `JourneyPortalEntry.legGoal` now converts the flat turn to `Goal.Block` when the body
  is already standing in the target column, and keeps `Goal.XZ` for a body outside it. The
  alternation is still an alternation — the point of it is to change the question on a retry, and
  deleting it would have passed every clause that only checks the descent.

- **`step == 1` was a POINTER index standing in for「the body has not walked this plan」, and the next
  run walked straight through it.** A\* answered `Goal.Block(3,57,20)` from `3,58,20` with a TWO-node
  plan — `[3,58,21 → 3,57,20]`, sideways onto the standable cell beside the body and then down — and
  the walker spent both nodes in ONE tick, at the same body coordinates to three decimals:

  ```
  步进 序=1 因=passed 旧步=1 新步=2 w=3,58,21 nx=3,57,20 身体=(3.700,58.000,20.794) 脚底实心=0.0563
  步进 序=2 因=within 旧步=2 新步=3 w=3,57,20 nx=无(末节点) 身体=(3.700,58.000,20.794) |w.y-p.y|=1.000
  ```

  `旧步=2` on the deciding line, so no index test can see it. The reading is the **row**: the body has
  not gone down under this plan while its foot row is still at or above the row the plan was searched
  from, and walking a plan's flat nodes is not taking its descent. An intermediate cut,
  `foot.equals(path.get(0))`, released one step too early for exactly that reason and is recorded in
  the guard's javadoc next to the arena trace that killed it.

- **Widening the scope re-opened a deadlock this guard already documents, and the cost was measured
  before anything was tuned.** A temporary per-firing probe over a filtered gate run counted every
  final-node hold and printed the stall clock and the sole at each:

  | | holds | stall clock | sole | body |
  |---|---|---|---|---|
  | `wd.serverMineHarvest` | 100 | 0 → 27, a smooth ramp | 0.0015..0.0041 | `y=222.000` at **all 100** |
  | the two descent arenas | 9 | **0 on 8 of 9**, max 13 | 0.0180..0.2631 | shuffling onto the lip, then dropping |

  Identical shape, opposite meaning. mineHarvest is the stride-floor-guard deadlock already in the
  javadoc — the guard refuses the very stride the hold insists on — re-entered once per plan and now
  sat in for 27 ticks instead of released; the scene went from 113 ticks and green to 191 and
  `broke 2/4`. The arenas are the opposite: the stall clock RESETS on eight of nine holds, meaning the
  body got closer to the node on that very tick. So the final-node branch does not reuse
  `TAIL_HOLD_STALL_TICKS` (30) but requires `noStepProgressTicks == 0` — **a hold may extend an
  approach that is working, and may not outlive one that has stopped.** Over the same run that keeps
  8 of 9 arena holds and 12 of 100 mineHarvest ones. `wd.serverMineHarvest` is the standing witness:
  64 archived gate runs at 104..125 ticks, and every widening without this term put it at 190+.

- **`wd.serverStepsDownAPlanItSpentInOneTick`, `withRequired(false)`.** A second verbatim 6×7×7 copy
  of the same rung's doorway, from the 15:20 run, at the ladder's exact stance (`+0.700, +0.794`,
  `脚底实心 0.0564`) — the geometry that produces the TWO-node plan, which the 13:44 copy does not.
  Both arms differ only in `walkerDescentNodeHold`:

  | arm | ticks | moved | minY | holds | on the doorstep |
  |---|---|---|---|---|---|
  | control (hold OFF) | 60 | **0.00 blocks** | 211.00 — never descended | 0 | no |
  | subject (hold ON) | 19 | 0.30 blocks | 210.92 | 3 | **yes** |

  Under `step == 1` the subject arm read `60 tick，走了 0.00 格` and went red — that run is the proof
  the criterion can fail. Both descent arenas also now record the plan tick by tick and the last
  search's `PathStats`, because these arenas emit no `[walker]` line into the run's log at all, so
  「the plan was two nodes and both were spent at once」had to be recorded in the scene or it was not
  recorded anywhere.

- **`wd.portalEntryWontAskForAColumnItStandsIn`, `withRequired(false)`.** The smallest world in which
  the `Goal.XZ` blindness is real: a doorstep, a perch, and a body on the perch's lip one row above.
  The control drives the goal the old alternation issued and requires it NOT to arrive — measured,
  `XZ 目标 …,241,…：…,242,… → …,242,…（1 tick） end=arrived`, a success reported from one row up
  without moving. The subject requires `legGoal` to hand back a `Goal.Block` and that goal to land the
  body on the doorstep (45 ticks), and a fourth clause requires a flat turn from OUTSIDE the column to
  still be `Goal.XZ`, so the fix cannot be a deletion wearing a fix's clothes. The stance is checked
  too: at the cell centre the body has no support and falls onto the doorstep by gravity, which would
  pass every clause while measuring nothing.

- **Rung 13 could not walk the last cell into the portal it had lit, because the walker spends the
  LAST node of a plan that steps down.** The run of 2026-08-20 13:44 got the geometry right — it
  surveyed the doorway, declined the one open row a 1.8-tall body does not fit through, priced the
  ways in, took the one that cost a single cobblestone (`3,59,19`), mined it and re-derived the
  doorstep from the world afterwards. Then it could not move:

  ```
  portal.walk.2 = 3D 目标 3,58,19：3,59,18 → 3,59,18（挪了 0 格，花了 11 tick） end=path-consumed
  portal.walk.3 = XZ 目标 3,58,19：3,59,18 → 3,59,18（挪了 0 格，花了 11 tick） end=path-consumed
  ```

  The walker printed the cause on the tick it happened, both times:

  ```
  步进 序=1/8 因=within 旧步=1 新步=2 w=3,58,19 nx=无(末节点) 身体=(3.463,59.000,18.939)
       cur2=0.316 |w.y-p.y|=1.000 onGround=true 脚底实心=0.2168
  ```

  A* answered `Goal.Block(3,58,19)` with the one-step plan `[3,59,18 → 3,58,19]` — its only node both
  first and last. `within` (`cur2 < REACH_DIST_SQ = 0.45 && |dyNode| < 1.2`, no ground test) accepted
  it while the body stood a full block above it, the pointer reached `path.size()`, and the segment
  ended `path-consumed` **on the tick the plan was adopted**, goal unreached, body where it started.
  Re-asking gets the identical plan, which is what the rung's two-still-legs terminator said out loud
  — that part is the design working: the message named the mechanism instead of blaming the transfer
  timer, and pointed at `portal.walk.*` rather than at `Entity.handlePortal`.

  This is the same defect `wd.serverStepsDownAPerchItPlanned` closed three commits earlier, at the one
  node that fix scoped out. `WalkerTickProgress#unwalkedDescentConsume` now covers the final node too,
  under two clauses that were bought rather than argued (each was removed and the gate re-run):
  `goal.reached(w) && !goal.reached(foot)` — spending it would report an arrival that has not
  happened — and `step == 1`, the one-step plan, where zero movement is guaranteed by construction.

- **Both scoping clauses cost a scene when they were left out, and the gate said which.** Holding
  every final node below the feet wedged `wd.serverFightsAFlyingBlaze` into a **60-second server
  tick** and a watchdog crash (`java.lang.Error: Watchdog` in `PathFinder$Search.advance`): that
  scene pumps ~3 000 walker ticks inside ONE server tick, so a held node that never resolves is a
  pathfinder search per iteration. Adding only the arrival clause cleared the blaze but left
  `wd.serverMineHarvest` red at `broke 2/4` across two runs — with a probe showing the hold never
  fired inside that scene at all and **299 times inside `wd.descent`**, whose knock-on is what moved
  the sweep. `step == 1` cuts the blast radius to the shape the ladder reports and both go green
  (`wd.serverMineHarvest` 115 ticks). A longer plan whose tail is a step down still ends one cell
  short — but the caller re-plans from where it stopped, and that re-plan IS a one-step plan.

- **It is rung 12's geometry and the walker's defect, and neither half is optional.** Rung 13 passed
  on the two ladder runs before this one (06:41, 10:26) and never walked on either: that casting had
  left the middle row's front open (`3,58,19 = air 站得住`) and the body was already standing ON the
  doorstep when the rung started, so `stepFrom` answered immediately — those runs' evidence has no
  `portal.walk.*` row at all. The 13:44 pour left five more cobblestone cells in the alcove
  (`3,57,19 3,57,20 3,58,20 3,59,19 3,59,20`) and the body two cells west of them, so the walk to a
  doorstep one row DOWN ran for the first time. Rung 12's change is what exposed it; the defect is
  the walker's and older than both.

- **`wd.serverStepsDownTheLastNodeOfItsPlan`, `withRequired(false)`.** A verbatim 6×7×7 copy of that
  doorway read out of the run's own region file — the mined cell already air, the portal lit and
  checked (six `nether_portal` cells still standing, so the arm cannot walk a body up to six cells of
  air), the body at the ladder's exact stance. `+0.463, +0.939` off the cell corner is load-bearing:
  it is what makes `cur2` exactly `0.316`, and the cell centre makes it `1.0`, where `within` never
  fires and the arena reproduces nothing. Driven twice with `walkerDescentNodeHold` as the only
  difference:

  | arm | ticks | moved | minY | end | holds | on the doorstep |
  |---|---|---|---|---|---|---|
  | control (hold OFF = the ladder's build) | 60 | **0.00 blocks** | 212.00 — never descended | `path-consumed` | 0 | no |
  | subject (hold ON) | 4 | 0.76 blocks | 211.92 | — | 3 | **yes** |

  The control's row is the ladder's two legs byte for byte. The rig hard-fails if the control walks
  in, if the two arms' hold counts are not `0 → >0`, or if the stance drifts off `脚底实心 0.2168`;
  the subject is judged on **standing on the doorstep cell**, not on having moved, and a third check
  requires the control to have ended for the ladder's own reason (`end=path-consumed`) rather than a
  timeout. Pre-fix, both arms read `走了 0.00 格 … end=path-consumed` and checks A and B were red —
  that run is the proof the criterion can fail.

- **Rung 12's third failure family: the scoop's own staircase stood in the cell the cast had to stand
  in — and in the line it had to shoot down.** Cast 8 of an `east` mould based at `4,56,19` pours
  `4,60,19`, and its two halves want the same cell for opposite things. `standBehind` laid a step at
  `3,58,19` *for that cell*, so the body could stand in `3,59,19` and shoot the backing along the
  axis. The WET half of the same cast fills the notch one row higher (`4,61,19`), so its flight had to
  reach `3,60,19` — and the only support for that landing is `3,59,19`. The lava half came back to
  find its own stand solid:

  ```
  cell.8.step       = 3, 58, 19 垫一格给 4, 60, 19 用 → 站得住了（cobblestone）
  wet.8.ramp.flight = 4 级：2, 56, 17 → 3, 57, 17 → 3, 58, 18 → 3, 59, 19
  cast8.picks.1     = 3, 59, 19 cobblestone face=west → 落进 2, 59, 19（想浇 4, 60, 19）
  cast8.clear3      = 浇线上没有可清的方块（3, 59, 19=cobblestone(壁龛内) …）
  ```

  The last row is the one that made it unrecoverable: `clearPourLine` exempted the blocker because
  `JourneyRamp.isStep` said the rung had placed it deliberately. **The rung built the obstacle and
  then excused it.** Membership of the step set is now an exemption from a SWEEP rather than a title
  deed — `JourneySight.blockersOnTheLine` hands a step back to the pour whose line it is standing in,
  unless the body is resting on it (all four corners of the footprint, not `blockPosition()`).

- **The reservation is redeemed, not enforced, and that is arithmetic rather than taste.** The
  sight-line no-go list (`JourneySight.onALineToCome` — cells a ring cell not yet cast has to shoot
  through) is the counterpart of `JourneyStairs.needsOpen`, which keeps cells WALKABLE. `JourneyRamp`
  now plans in two passes and prefers a route that keeps those lines clear, and says
  `ramp.borrowed.N` when it has to take one anyway. It always has to here: the wet cell is one row
  above the frame cell, so its landing's support *is* the frame cell's stand. Forbidding the fill
  would move the failure one leg earlier — measured in `wd.pourLineHasNoOtherWayUp`, where the strict
  pass finds no flight and the permissive one finds exactly one, resting on the reserved cell.

- **`4, 60, 18` in `cast8.stand.1` was never the stand's own reading.** The veto map is a HISTOGRAM
  over all 140 candidate feet, so a row prints one stand beside the reasons *every* candidate was
  refused for. `4,60,18` is the mould's uncarved frame corner and only feet at `z=18` name it —
  measured per candidate in `wd.pourLineBlockedByTheStepTheScoopLeft`, which walks
  `JourneyPour.standCandidates` and attributes each vote to the cell that cast it. The stand's own
  veto names `3,59,19`, at the target's z.

- **Three scenes, one staged alcove, `withRequired(false)`.** `wd.pourLineBlockedByTheStepTheScoopLeft`
  (the blocked shot and the vote attribution), `wd.pourLineTakesBackTheStepItBorrowed` (the take-back,
  with a body standing on the step as the control that must be refused), `wd.pourLineHasNoOtherWayUp`
  (why a refusal is not the fix). All three are staged at the instant the lava half walks back in —
  eight ring cells cast, the flight standing — because two of this family's three instances were
  caused by the PREVIOUS leg, and a single-leg fixture is blind to them. `JourneySight` and the pour's
  stand-choosing layer take a `ServerPlayer` instead of a `JourneyRig` so an arena can ask the
  production question at all.

- **The Nether crossing's 41% no-plan burn was a step pointer spending a descent the body never made.**
  Rung 14 (2026-08-19) reported `全程无计划 3551 tick` = 41% of the run, and that reading is not spread
  over the crossing: **3,517 of those 3,551 ticks are four consecutive hops standing at one
  coordinate**, `159,53,187`, and the other nine hops contribute 34 ticks between them (0.2–2.8%
  each). The hops the summary blamed were not it — hop 4 burned its whole 900-tick budget to travel
  4 blocks while holding a plan on **898 of them**. Two different failures, and only the second is a
  planning failure.

  At that coordinate the body had finished a dug descent perched on a cell whose OWN floor is air,
  held up by `0.125` of `0.36` of sole on the corner of `158,52,187`, with the column at `158,·,188`
  ending in the lava lake at `y=50`. `Walker.footingGuard` sneak-pinned it, correctly. A* answered
  with the three-node way out — `[158,53,187 → 159,52,187 → 159,51,188]`, every cell standable — and
  the walker spent all three in ONE tick without moving a block:

  ```
  步进 序=2/8 因=within 旧步=2 新步=3 w=159,52,187 nx=159,51,188 身体=(159.092,53.000,187.700)
       cur2=0.207 |w.y-p.y|=1.000 onGround=true 脚底实心=0.1250
  ```

  `|w.y-p.y|=1.000` is printed on the line that advanced. `within`'s vertical clause is
  `|dyNode| < 1.2`, so a waypoint a full block under the feet reads as reached — the sibling
  `WalkerTickProgress#airborneClimbConsume`'s javadoc named as still suspect when it fixed the
  climbing direction and left this one. The pointer descended; the body did not; the plan was gone.
  `WalkerTickProgress#unwalkedDescentConsume` now refuses that consume at the same single advance
  outlet, so the two directions cannot drift apart.

  **Holding the pointer is also what releases the pin.** `footingGuard`'s planned-descent exemption
  asks `path.get(step).getY() < foot.getY()`, which is true exactly while the node is held and false
  the moment it is spent — so the old behaviour re-engaged the sneak over the very step the route
  meant to take. The two mechanisms only compose in this order.

- **Everything after that was downstream, and it is written down because none of it fired.** With the
  plan spent, `path == null` makes every tick a safety repath: `latest.log` carries ~3,500
  `[pathfinder] search-begin` lines from the same start, twenty a second, for 2,700 ticks. Both
  governors that exist for this are switched off by the same condition. `walkerFutileSearchCap` (5)
  is exempted whenever `world.hasStuckPenalties()`; a body that is not moving trips the anti-churn
  every `CHURN_WINDOW = 400` ticks and each firing re-charges penalties that live `15 s × strength`
  — so **the「wait for the penalties to decay」hold is waiting for something the waiting prevents**.
  That leaves `NO_PATH_WAIT_CAP`, which is `900`, **exactly the crossing's own per-hop tick budget**,
  so it cannot be reached inside a hop. All four hops ended `end=null err=null`: no arrival, no
  error, no signal the crossing could act on. Left as it is deliberately — changing a number without
  a measurement that names what it should become is how numbers here have been mis-tuned before —
  but the coincidence is now on the record and in `wd.serverStepsDownAPerchItPlanned`'s `ledger` row.

- **Two arms, and the arena is a copy rather than a drawing.** `wd.serverStepsDownAPerchItPlanned`
  stages a verbatim 17×17×13 block copy of that pocket read out of the run's own region file, with
  the body at the ladder's exact stance (`+0.092, +0.700` off the cell corner — that offset IS the
  0.125 sole), and drives it twice with `walkerDescentNodeHold` as the only difference:

  | arm | ticks with no plan | moved | minY | holds |
  |---|---|---|---|---|
  | control (hold OFF) | **260/260 tick** | 0.89 blocks | 213 — never descended | 0 |
  | subject (hold ON) | 10/260 tick | 7.98 blocks | 211 | 20 |

  The control's 100% and the subject's 3.8% bracket the ladder's own two populations — its wedged
  hops ran 94–100% and its healthy ones 0.2–2.8%. The rig hard-fails if the control walks out.
  `wd.serverStillWalksDownAStaircase` is the other half: the same switch over an ordinary descent,
  where both arms must agree (35 ticks, 8/8 treads, both) AND the hold must be shown to have run
  (4 holds) — without that last clause two identical tick counts read the same whether the hold is
  cheap or dead code.

  **Two tidyings of the copy each destroyed the defect before it was believed.** Re-placing the 32
  FLOWING lava cells as sources built a 34-source lake the ladder never had and drowned the subject
  at tick 44; copying only the two genuine sources instead left a lava-free pocket that the CONTROL
  walked 19.61 blocks out of with a plan on 252/260 ticks. The lava is the wall that makes the pocket
  a pocket. The one deliberate deviation is that the box's faces are sealed, because the ladder's
  cave carries on past where the copy ends and this suite shares one world.

- **The hold is scoped by two terms and each was bought with a red gate.** Unbounded, it deadlocked
  against a guard refusing the same step: `wd.serverMineHarvest` went red at `100011,222,100000` with
  the stride floor-guard printing `bottomless stride … plug FAILED` while the hold insisted on that
  stride, and the sweep ended `broke 2/4`. Applied to a path's LAST node, it replaced the walker's
  arrival handling with a drive at a node the body was already at and carried it one cell past onto
  bottomless ground — same scene, same `2/4`. So: mid-path nodes only (`nx != null`, the scoping
  `airborneClimbConsume` already had), released after `TAIL_HOLD_STALL_TICKS` of stalled step
  progress (the file's existing stall window rather than a new number; the two arenas need ~1 tick
  per tread and 20 ticks per 260-tick drive).


- **A pin is not a reason to skip the flight check once a drift has already changed the column.**
  `JourneyShaft`'s drift correction used to read `climbPinned ? back : towerColumnClearOfTheFlight(...)`,
  so a pinned climb skipped the check in the one place the column is not the caller's any more. Rung 12
  of 2026-08-19 died on exactly that: the raise was pinned to column `2,19` (itself a stair column,
  which `climbFrom` records and deliberately leaves alone because it came out of the pour's ray),
  course one drifted to `1,58,19`, `driftWedged`, and `driftKeptPinned` adopted column `1,19` — a
  DIFFERENT stair column that nothing ever put through the chooser. Two dirt went into `1,58,19` and
  `1,59,19`, the body finished standing on the second, and all three ascent legs died. The new
  `towerColumnAfterDrift` runs the check whenever the drift moved the column, pinned or not, and keeps
  the record-only behaviour for a pin the drift has not touched — the two are one boolean apart, which
  is what lets a scene use the old one as the control for the new one.

  The tread audit was NOT the place for this and the same run proves it: `lava9.up` ran on that trip
  and mended the two treads it could see. The one it could not is the block under the body's own feet
  — a body cannot mine what it is standing on — and that audit runs once and never re-asks.

- **Two more arms on the staged flight, both `withRequired(false)`**, so the drift-adopt decision has
  coverage that costs a fraction of a second instead of a forty-minute ladder run.
  `wd.unwedgePinnedDriftRefusesTheStaircase` (stairwell cut through rock: the answer must stay null
  even for a pinned climb) and `wd.unwedgePinnedDriftTowersBesideTheStaircase` (a ledge exists, so it
  must be found and built on — without it,「the pin now refuses」would be satisfied by a chooser that
  had simply been switched off). Both take their CONTROL from the production chooser itself with
  `driftMoved=false`, drive a tower from whatever it hands back, and hard-fail the rig unless the
  flight comes back broken. Measured pre-fix: `subject.chosen=236196,223,100000` (the step) beside
  `subject.unpinned=null` — the unpinned path already refused, and only the pinned one did not.

  The ledge arm drives its tower from `subject.chosen` rather than from the ledge the scene staged.
  That is not tidiness: the pre-fix reproduction handed back the STEP and still reported
  `subject.after = 0 fault(s): 7 级都完好`, because the drive had been given the right cell by the
  test instead of by the code.

## 2026-08-19

- **The stride guard's lava break did NOT cost rung 12, and the four ladder runs say so without
  another playthrough.** The run after that fix regressed `wd.journey12PortalLit`, on the rung that
  works a lava lake's rim — the shape the fix's own caveat named. The guard logs every fire
  unconditionally, so the question is answerable off the logs: it fired **83 times in that run, all
  of them inside rung 12, and every one on two cells of the lake's rim** (`-10,64,16` ×75 and
  `-9,64,17` ×8). The previous run — same world, same rung, **PASS** — logged **zero** fires in that
  rung and its 43 fires all afterwards, in the Nether at `y=43`. So the fix is exactly what changed
  the guard's behaviour there.

  It is not what changed the verdict. The rung failed at `lava9.up` with the body on `1,60,19` —
  ten blocks and three minutes away from the last pin, which stopped at 08:22:32 while the failure
  landed at 08:25:28 — and the pins cost the leg they happened on **nothing measurable**: every
  `lava*.up` goto ran its full 600 ticks and ended at `-7,64,16` in the passing pre-fix run too
  (`身体=-8,64,16` at 200, `-7,64,16` at 400, cast after cast, in both runs). The prior FAIL of this
  rung, `走不回模腔：停在 -1, 59, 19`, is the same family and predates the fix by two runs with zero
  guard fires in the whole log.

  What did it: **`recover8.rise` towered up the staircase's own column.** The raise is
  ray-**pinned** to column `2,19`, and `offTheFlight` records rather than moves a pinned column —
  `⚠ 这一柱正是 2, 56, 19 那一级所在的柱 —— 只记下来`. Course 1 then drifted to `1,58,19`, could not
  walk back (`driftWedged`), and `driftKeptPinned` adopted column **`1,19`** — a *different* column,
  chosen by a drift, never once put to `towerColumnClearOfTheFlight`, and also a stair column. Two
  dirt went in at `1,58,19` and `1,59,19` and the body finished standing on them. `lava9.up`'s audit
  then mended the two blocked treads it could see (`1,57,19`, `2,56,19`) and not the block under the
  body's own feet, and all three ascent legs died. The pin's stated reason for not moving —「换了柱
  就等于换了射线」— is void the moment a drift changes the column anyway; that is where the flight
  check belongs and does not run. Open, not fixed here.

- **Two more arms for the same guard, asking what its refusal COSTS**, both `withRequired(false)`.
  `wd.serverStopsAtALavaShore` drives a body AT a lake and requires it to be stopped; there,
  stopping is the answer. `wd.serverKeepsWalkingAtALavaRim` walks a body PAST one — the ladder's own
  reading, a lateral drift toward the lake while the route runs along the rim — and requires three
  things, the third being the caveat's: it must not go in, the pin must be what held it, and **it
  must keep travelling along the rim afterwards**, measured from the first pinned tick because the
  four-cell run-up would otherwise carry a plain「walked N cells」clause on its own. Measured:
  control `36 tick，沿岸走了 8.32 格 … 脚下=lava，泡在岩浆里`; subject `200 tick … 沿岸走了 15.70
  格，第一次被钉住之后又走了 11.08 格，钉住 181 tick`. **Pinned for 181 of 200 ticks and eleven
  cells further along the rim** — the pin refuses the sideways step, not the journey.
  `wd.serverKeepsWalkingAtADryRim` is the same trench filled with stone, where the guard must stay
  silent: control and subject byte-identical at `67 tick … 钉住 0 tick`.

  Clause 3's failure is a property of the guard rather than of the arena, so the control arm cannot
  produce it and it was attacked directly instead: the bottomless branch's
  `setDeltaMovement(0, dy, 0)` was made unconditional — the strongest stop that guard can express —
  and the gate re-run. **It did not go red**: post-pin travel fell 11.08 → 7.53, still four times the
  bar, because zeroing the momentum costs one tick and vanilla's `maybeBackOffFromEdge` refuses only
  the component of a move that would leave the floor. The line was put back and the arm's javadoc
  carries the number rather than the assumption it replaced.

  The `streak` row is unconditional in both arms and it corrects the caveat's other half: the escape
  hatch `guardPinStreak >= 30` is reachable **or not depending on the approach**, not on the guard. A
  body pressing steadily at a rim pins every tick and sails past it (181 here, so the path really was
  dropped and re-searched). Rung 12's rim produced **bursts of five** — the pin decelerates the body
  under the guard's own `h ≥ 0.03`, the fires stop, the 8-tick hold tail expires and the streak
  resets at ~13. So「a sustained pin forces a repath and the crossing routes around」held in the
  arena and never once fired on the ladder.

- **The stride floor-guard could not see lava, so the Nether crossing walked into it four times.**
  Its fall scan stopped at the first cell that is not `isPassable` — and lava is passable, being
  neither solid nor water, so the scan descended straight through a lake and stopped on the bed
  underneath. Measured on rung 14's fatal cell: the lava starts 13 rows under the stride cell and
  the netherrack bed sits **exactly 23** rows under it, which is the loop's own reach at full health
  (`ceil(20)+3`). It found a floor on the last index it looks at and reported the stride safe.
  `WalkerGeometry.dropAdjacentExceeds` learned this in round52 and has carried the `isHazard` line
  since; this guard never got it, and now does.

  All three brakes were off on that tick and only one of them was wrong. `WalkerTickDrive`'s
  `edgeBrake` and `Walker.footingGuard` both released for a **planned descent** — the node they were
  steering at (`77,41,83[diagDown]`) sits one below the foot — which is deliberate and load-bearing
  (a pin held across a step the route means to take deadlocks the descent; `wd.descent`,
  `wd.bridgeDescend` and `wd.descentYaw` named that cost in one run). The stride guard is the one
  with no such release: its exemption demands the descending node be in the stride column exactly,
  and that plan was heading the other way. It was reached, it asked, and it got the wrong answer.

- **Two arms in a sealed arena for it**, both `withRequired(false)`, one headland, and the bay's fill
  as the only variable. `wd.serverStopsAtALavaShore` walks a body off a shelf into an eleven-block
  bay — a drop that is *survivable dry*, so the lava is the only lethal thing in the arena — and each
  arm drives that shelf twice with `walkerStrideFloorGuard` as the only difference between the
  drives. Before the fix, control and subject were byte-identical: `1 fault(s): 42 tick, 最低
  y=219.00, 沿台面走了 11.06 格, 钉住 0 tick, 脚下=lava`. After: `subject.after = 0 fault(s): 240
  tick, y=231.00, 走了 6.79 格, 钉住 219 tick`. `wd.serverWalksOffASurvivableLedge` is the same bay
  filled with stone and requires the guard to stay out of the way — control and subject identical at
  41 ticks and 0 pinned ticks, before and after — because a fix that pinned at every lip would pass
  the first arm and make ridge walking crawl.

  `lethalEdgeBrake` is off in both arms and that is the isolation rather than a shortcut: with it on,
  `footingGuard` pins this body as its sole thins and neither arm ever reaches the bay, so the scene
  would be measuring the guard that was already working.

- **The Nether crossing writes down its own arithmetic now** (`<what>.budget`, `<what>.pace`).
  A crossing that stops short gets accused of running out of budget, and that has now been wrong
  once: rung 14's 402-block leg needs ~10 hops of net 42 against a ceiling of `MAX_HOPS = 24`, and
  ~3 300 ticks against `24 × 900 = 21 600` and a rung budget of 360 000 — 2.4× the hops it needs.
  It stopped after three because the body was in lava and `hazardBlockingARetry` correctly refused a
  fourth hop. `pace` gives `全程无计划` the denominator it never had (67 of 1517 ticks is 4%, a
  rounding error; the same 67 out of 900 would be a re-planning problem), so the next reader chooses
  between "give it more budget" and "it cannot plan here" from a number instead of a hop line.

- **`wd.serverDrawsABow` stopped losing its own arrow.** A full draw leaves the string at 3 blocks
  per tick and the count ran ten server ticks later inside a 24-block box, so a working release
  reported `flew=0` beside `probe.flew=1` whenever the arrow flew straight — which is most of the
  time it is working. The box is now three times the arrow's reach.

- **The three `phase=JUMPING` rows of 2026-08-19 are now a sealed arena.** `vein2.exit#3.climb.1`,
  `crystal.0.climb` and the podium march all reported `stuck (no Y gain in 60t: placed=0,
  holding=64, phase=JUMPING, apexFeetY=<start>)` over a body that was on the ground, not in water,
  and holding a stack — a shape no caller can produce on purpose. Two new arms, both
  `withRequired(false)`, and in each the CONTROL is the arm carrying the fault:
  `wd.serverTowersUnderALowCeiling` puts stone at feet+2 (the cell a whole block of rise needs) and
  `wd.serverTowersUnderTheNeighboursCeiling` puts one stone cell over the column BESIDE the body,
  where `blockPosition().above(2)` reads air. Measured before any fix: `control.after = 1 fault(s)`,
  61 ticks of a 400-tick budget, `placed=0`, `spent=0`, `placeTally calls=0`, and an apex of `+0.20`
  — the jump fired and was clipped — against `subject.after = 0 fault(s)`, 4 of 4 courses, whose
  only difference is 0.45 of a block in x.

- **A tower whose jump does not clear a whole block no longer ends the order.** `TowerProcess` left
  its `JUMPING` phase on `p.getY() >= jumpFromY + 1.0` and on nothing else, and released the jump key
  on that phase's first tick — so a single short arc was a one-way door: the process spent every
  remaining tick of its caller's budget face-down over a cell it had already decided not to fill.
  `JUMPING` now returns to `READY` once the body is footed again and the rise never happened, and the
  stuck message carries `shortJumps` so「tried fifteen arcs」and「wedged on the first」stop printing
  alike. That wedge is what turned rung 12 into rung 9: the exit tower gained nothing, the walker
  fallback left the body three blocks DEEPER and in another column, and the rung after it failed for
  want of a free cell to stand a crafting table in.

- **And it asks, before jumping, whether the body can rise at all — with the body's own box.** New
  `WalkerGeometry.pillarRiseBlockers`: the cells a 0.6-wide body would have to lift itself through,
  decided by vanilla's own collision test and then NAMED. `blockPosition().above(2)` answers about
  one column, and a body standing within 0.3 of a cell boundary also lifts a corner of itself through
  the neighbour's — `wd.serverTowersUnderTheNeighboursCeiling`'s two runs differ by 0.45 of a block in
  x and by nothing else, and gain 0 of 4 courses versus 4 of 4. The verdict is now
  `blocked overhead (placed=0, feetY=221, 升不满一格：<cell>=<block>)` on the FIRST tick instead of a
  phase name sixty ticks later — cells, because this process places and never breaks, so the only
  thing it can do about a lid is name it for the caller that can mine it.

- **The mine exit clears what the body has to rise through, not what its coordinate names.**
  `JourneyShaft.ascendByTowering` opened `at.above(2)` before each course, which is exactly the shape
  that produces the wedge above: it clears the body's own column, the body gains its block and comes
  back down a fraction of a cell over, and the next course jumps into rock its own check has just
  reported clear. That is why `vein2.exit#3` stalled on course ONE, after course zero had gained. The
  course row's `above=` now lists every blocking cell, and the same predicate the builder refuses on
  decides what gets mined — a caller mining a different set from the one the process will refuse
  takes a course off the budget and changes nothing.

- **A climb that ends lower than it started says so, and tries once more.** `gained=-3/20` reads as a
  fraction like any other and went past every reader between `vein2.exit#3` and the rung that failed
  two legs later. The walker fallback is the only part of a climb that can move the body DOWN
  (`Goal.YLevel` is column-blind, so a route to it may descend first, and a failed search keeps
  whatever the partial path gave it); it now latches the height it was handed and, when it ends below
  it, records `fallbackWentDown` and re-enters the scripted ascent from where the body actually is. A
  genuinely different attempt rather than the same question twice: a different column, and a builder
  that now refuses the ceiling by name. `recordExit` additionally writes `<climb>.lost` whenever the
  gain is negative — one meaning, its own key, greppable across runs.

- **Rung 13 now walks into the portal by a row a body actually fits through, and opens one cell of
  the wall when no row is open.** The ladder lit its portal and then failed with
  `站在传送门里 1200 tick 没被送走`, over evidence that said the opposite: `stand.in =
  Block{minecraft:air}`, eight byte-identical legs, and a scene total of 451 ticks against a message
  quoting a 1200-tick budget. Three separate things were wrong. (1) The goal was the portal's bottom
  cell — the only one the pathfinder can accept, since every other cell's floor is another portal
  block — and rung 12's casting slag walls the alcove in front of it, with `allowBreak` off on this
  rung's baseline. (2) The one row whose front was open is the TOP row, and a body is 1.8 tall in a
  3-tall doorway, so standing there puts its head in the frame: measured as sixty ticks of held
  forward moving the body to `z = cellZ − 0.3` and stopping with `dm.z = 0.000`. (3) Every retry
  asked the identical question. The rung now costs each row by what would have to be mined to reach
  it, refuses the frame itself (mining obsidian to get in would put the portal out), opens the one
  cobblestone in front of the row it fits through, walks to that doorstep with the goal SHAPE
  alternating between `Goal.XZ` and `Goal.Block`, and pushes the last block by hand — the pathfinder
  can never make that move, because its destination has no floor.

- **The two portal failures are now two messages.** 「站进去了没被送走」and「一次都没站进过传送门方块」
  want opposite fixes — `Entity.handlePortal`, or the geometry in front of the door — so they are
  separate branches decided by whether the body was ever in a portal cell, and every tick count in
  either is summed from the level's own clock as the legs run rather than quoted from a budget. New
  evidence rows carry the whole doorway (`portal.doorway`: each cell, whether a body fits in it, and
  every approach cell with the reason it is not standable), the row chosen and what it costs
  (`portal.doorstep`), the walk legs with their goal shape and how far the body actually moved
  (`portal.walk.*`), and `portal.ticked` — the body's own `tickCount` delta across the hold, which is
  what lets the transfer branch say「the timer did not run」out loud instead of leaving「nobody was
  ticking it」open.

- The self-built server avatar now releases a held item through `LivingEntity.releaseUsingItem()`
  instead of `stopUsingItem()`. Only the former calls `ItemStack.releaseUsing`, which is where a bow
  spawns its arrow; the latter just clears `useItem` and the in-use flag. A bow drawn to full and
  "released" the old way was indistinguishable from one that fired — draw timer climbing, ammo
  untouched, no exception, and no projectile. Rung 20 spent four rounds of fixes on the draw, the
  aim and the ammo because of it. With the release routed correctly the End fight went 200 → 0 HP
  on 246 arrows and 0 melee swings, killing the dragon for the first time.
- The crystal sweep's unwedge tower now targets the island band absolutely instead of eight blocks
  above wherever the body stopped. The old form escalated across sweeps (103 → 111 → 119) and a
  tower only goes up, so each re-sweep started structurally further from a y=80 crystal than the
  one before it.

## [Unreleased]

### Added
- **The portal doorway is now a scene instead of a forty-minute ladder run.**
  `wd.portalEntryDigsIntoTheRowItFits` and `wd.portalEntryWillNotMineItsOwnFrame` stage the same lit
  portal walled into a hillside and differ in one thing: what the wall in front of it is made of.
  The first is rung 12's own output — slag over the bottom two rows, the top row open and too short
  for a body — and requires the subject to decline the open row, name the middle row and the single
  cell in its way, open it, walk there and end up inside a `nether_portal` cell. The second surrounds
  the doorway with the frame's own obsidian, where the cheapest thing to remove is always the portal
  itself, and requires the refusal. Each arm carries a control: the first drives the pre-fix goal
  (`Goal.Block` on the bottom cell) and requires the body to come back OUTSIDE the portal —
  `control.after = 1 fault(s)` before `subject.after = 0 fault(s)` — and the second stages two cells
  of that wall as stone and requires a way in to be found, so「obsidian means null」is a reading and
  not a constant. The arms also record the body to three decimals across the push: `z = cellZ − 0.3`
  with `dm.z = 0.000` is what「the head is in the frame」looks like, and no cell-resolution reading
  can tell it from「did not move at all」.

- **A body on a cut staircase, asked to unwedge, is now a scene rather than a forty-minute ladder
  run.** `wd.unwedgeRefusesTheStaircaseColumn` and `wd.unwedgeTowersBesideTheStaircase` stage the
  same seven-cell flight and differ in one thing — whether there is a standable cell beside the step
  the body is on. The first is the ladder's own geometry (stairwell cut through rock, nowhere to step
  aside to) and requires the refusal; the second adds a ledge and requires the tower to move there,
  climb its four courses, spend its four blocks, and leave every cell of the flight passable. Each arm
  first drives the pre-fix behaviour and **requires the flight to come back broken**: `faults()
  .isEmpty()` is satisfied by a tower that never reached the staircase, so an arm that cannot break it
  on purpose has not earned the right to report that it kept it intact.

- **The ground-jump gate now reports where it disagrees with `onGround`.** Swapping a predicate is
  only visible where the old and new answers differ, and a suite that reports PASS/FAIL cannot show
  that: 253 scenes moved one colour, and the one that moved (`wd.buriedOre`) was in no category
  anybody had named, because its riser is *dug at runtime* — nothing about that arena says "this
  scene jumps". So `ServerPlayerAvatar` logs the first disagreement per body per direction
  (`起跳闸分歧 站着却报没站` for a jump that now fires, `悬空却报站着` for one that no longer does),
  with the sole area, the exact y and the fall speed. Membership of the affected class becomes a
  measurement — a scene is in it iff one of those lines falls inside its window, whether or not its
  colour moved — instead of a guess from arena names.

- **Every jump request now names the call site that made it.** `Walker.avatarJump` became an instance
  method so it can latch, because the jump expression in `WalkerTickDrive` that three rounds of
  analysis treated as *the* source of jumps is one of eleven places that set the request —
  `WalkerTickClimb` alone has eight, and only five sites of the eleven label themselves with
  `jumpTag`. Eliminating branches inside one of eleven and naming the survivor was never a
  measurement, and it was wrong every time. The source is therefore taken from the stack rather than
  from a hand-kept list: a file and line cannot fall out of date when a twelfth site appears, and a
  site that never labelled itself still names itself. Printed with the waypoint and `wp.y − foot.y`
  beside it, since a level platform can still hold a waypoint above the feet — the path's next node
  is not the neighbouring cell. One line per event, capped per walker; the stack walk happens only on
  the lines actually emitted. The drive's label chain also ends in `其它` instead of a bare `"swim"`:
  a chain whose last arm is a real branch name silently relabels every unmatched case as that branch
  and can never report that the labels have fallen behind the expression.

- **The stuck-wiggle recovery hop now reports the two numbers its own safety gate turns on.** That
  gate suppresses the hop when a lethal drop sits within Chebyshev 2 of the foot, while the hop's
  own javadoc prices the arc it is guarding against at "~3 blocks" — so the guard's reach and the
  throw it guards against were never comparable, and neither number was ever printed. The boolean is
  now a ring distance thresholded at the radius (`WalkerGeometry.nearestLethalHopRing`, the gate's
  own per-column test lifted verbatim so the two cannot disagree about what a lethal drop is), and
  entering the stuck window logs the radius and the measured ring side by side, once per event
  rather than once per tick. Behaviour is term-for-term unchanged; the scan still runs only inside
  the window. It matters because rung 20's takeoff samples put the body airborne with an impulse
  seven ticks earlier, and eliminating every jump term that needs a riser or water leaves this hop
  as the only one that can fire on a flat dry level walk — an elimination that is reasoning until
  something measures it, and the rehearsal log has no per-tick walker lines to measure it with.

- **A server body now says when it breaks the block it is standing on.** Asked with the same
  predicate the ground gate uses, before and after the destroy, so there is no second notion of
  "standing" to keep in sync: sole area `> 0` then `0` means the block that vanished was the one
  carrying this body. It earns a line because `wd.buriedOre` regressed on exactly that, and the
  evidence otherwise stops one step short: the disagreement reading pinned the tick
  (`悬空却报站着 t=260 脚底实心=0.0000 y=223.0000 落速=-0.0784` — flush at a block boundary, falling
  at precisely one tick of gravity from rest, so it *had* been resting on that support the tick
  before) but could not name which break took it. Deliberately a report and not a guard: a body may
  dig its own floor on purpose, and a silent "skip that break" would be one more fallback that
  ignores the invariant instead of surfacing it.

- **`Avatar#dbgLastJumpTick()`**, and the parkour takeoff latch now prints the absolute game tick
  beside each sample. The latch lives in the drive tail, which a dozen branches return before
  reaching, so its samples are not consecutive ticks and the phrase "N ticks before takeoff" had no
  meaning without the tick. The new field answers the question the first End-rung reading raised and
  could not settle: a takeoff sample that says the body was already airborne cannot say whether the
  body *jumped itself* off the platform (an impulse a few ticks earlier, so the parkour edge became
  current mid-arc) or simply walked off the lip (no impulse at all). `dbgLastJumpTick` is the tick an
  impulse was **emitted**, not one where a jump was asked for — the walker holds jump for runs of
  ticks and the body's own gate decides which of them become an impulse, and that difference is
  exactly the reading.

### Fixed

**The journey's unwedge tower no longer builds in the staircase's own column.** Rung 12's recovery
pillared from wherever the body was standing, and on 2026-08-19 the body was standing on step seven
of the flight it had just cut: `cast8.returnStuck2#9.column = 0,19`, `climb.0 = 0,58,19`, and the
next audit read `2/11 级坏了：0, 58, 19 挡住 …=cobblestone，1, 57, 19 挡住 1, 58, 19=cobblestone`.
`TowerProcess` fills the cell the body jumped FROM, so a climb started in a flight column walls that
flight up course after course without ever choosing a cell — and the mend could not break back
through them (`敲不开（身体 -1, 59, 19）`), so the rung died with `走不回模腔：停在 -1, 59, 19`. Every
climb now picks its column through `JourneyShaft.towerColumnClearOfTheFlight` and records the answer
unconditionally (`<climb>.offTheFlight`), at **both** entry points and again where the drift
correction adopts a column — an invariant one entry enforces is not enforced, which this class has
already paid for twice over the column and the pin. The chooser is three-valued: the body's own
column when no flight runs through it, the nearest standable off-flight column when one exists, and
**null**, meaning *do not tower here at all*. Null is the ladder's common case rather than its rare
one — a flight cut into rock has wall on both sides — so a fallback that towered anyway would be a
rule bypassed on every run; those climbs now walk the flight instead, placing and breaking nothing.

**Rung 12 now says when the foot of its own staircase is under water, and waits for it.** The alcove's
floor row is the flight's bottom row, so a cast source floods the corridor and runs down the stairs:
`cast8.landing = … 楼梯底 2, 56, 19=water（流动），其上 2, 57, 19=water（流动）`. That reading was buried
mid-format-string in a row about the body, and `drainTheAlcove` certified `壁龛已排干` beside it,
because the bottom step is not a corridor cell. The flood now has its own row on every return
(`cast*.stairFoot`) and the drain waits on the stairwell's three foot cells as well as on the corridor
(`drain.N.stairFoot`). Recording and waiting, deliberately, not repairing: a pick does not remove
water, and the one verb that does — a placement — would fill the bottom step, which is the same
broken stair the tower had just caused.

**The void rule now covers every move that crosses a corner or a gap, not the subset each patch was
written against.** Three times in two days the same shape leaked back: the leap gate went to
`Parkour2/2Diagonal/3` while `Parkour3Diagonal/4/Ascend/Descend` stayed open; the corner gate went
to `Diagonal` while `DiagonalAscend/Descend` stayed open. Each time rung 20 resumed leaving the
world from whichever cells the closed members never covered — island rims at
`-15,60,36 / -16,61,34 / -18,61,36 / -35,62,-6`, tower tops at `-33,82,26 / -35,82,26`. With the
families closed, `wd.serverWidensAThinFooting` and `wd.serverWidensFromTheBackpack` — written RED by
design, with a second clause specifically so that standing perfectly still could not score full
marks — are **GREEN**. Also braked two carriers of residual momentum that no input release reaches:
the stride guard over a bottomless column, and `TowerProcess` at the tick it asks for its jump
(「under SETTLE_SPEED」is not zero, and the remainder rides the whole arc).



**A leap over a bottomless gap is now refused outright when the body could bridge instead.** The
cost model cannot express this preference: `parkour3` is 32 and the bridge chain that replaces it is
80+80+10 = 170, so a price change would have to put a placed block under 11 — below `walk` itself,
and 80 is exactly what killed「深谷凌空架桥」when it was raised from 30. The two mistakes are also
not symmetric. Misjudging a leap over a 3-deep pit costs a climb out; misjudging one over the void
ends the run, because this body's `isInvulnerableTo` is permanently true — it does not die and
respawn, it falls forever, and every order after that is issued to a body in the void. Rung 20 has
ended that way repeatedly (`身体掉出世界 y=-65, 位置 -61,-65,16, 已砸碎 5/10 座`). The rule applies
only while `allowPlace` is on: with placement off the leap is still the best move available, and a
guard that leaves a body with no move at all is not an improvement.



**A 1-cell pad over the void planned a leap priced at the sprint-jump maximum.** `Move.hasRunway`
looked under the launch foot and nothing else, modelling no momentum at all, so A* chained a
`parkour3` from a standing start it could not physically cover. `wd.parkourVoidRunwayGate` has been
red by design since it was written, with two arms over the identical gap differing only in run-up
length and both planning the identical move; it is **GREEN** now. Only the 3-block leap asks the new
direction-aware form — a 2-block gap is inside a standing jump, and a guard that refuses what works
replaces a route with a worse one rather than a safer one. Rung 20 had been paying for this by
walking off ledges into the void: 8/10 crystals smashed and then `身体掉出世界 y=-67`.



**`holdPlaceable` stopped at slot 8, so a body with a full bag was "out of blocks".** The server
avatar's scan looked at the hand and hotbar slots 0..8 and gave up, while the tool selector directly
below it in the same class has always swapped up from the bag. Two arms of `wd.serverWidens*` differ
by exactly one variable and nothing else: 64 cobblestone in slot 0 → the footing remedy spends a
block and the sole one tick later goes **0.168 → 0.360**; the same stack in slot 20 → **zero** blocks
spent, sole 0.168 → 0.184, body off the ledge. With the bag in scope the backpack arm reads
identically to the hotbar arm. This is why rung 20 logged five footing pins and not one `垫脚`
(a footing block actually placed): the
body walks its End legs with the haul wherever picking it up put it. No other scene changed colour.



**`Walker.widenFooting` was never observed to fire, and the arena was why.** The remedy only spends
a block over a column that is bottomless all the way to `BOTTOMLESS_SCAN_FLOOR` (-70), and rightly
so — over an ordinary drop a thin sole is a graze, and paying a block per ridge walk eats a bridging
contract. The first cut of `wd.serverWidensAThinFooting` put a catch floor 30 cells under the ledge
for tidiness, so the column read as ordinary ground and the remedy declined. With a genuine shaft
under the footprint the same arm reads **1 cobblestone spent** and the sole one tick later goes
**0.168 → 0.360** instead of 0.168 → 0.184. The arm was measuring its own arena, not the subject.



**The footing guard asked `onGround()` before it asked the world.** Its first line returned on
`!p.onGround()`, which is `verticalCollisionBelow` — a report on the last `move()`, not on what is
under the body. The guard's worst ticks are precisely the ones with no informative last move (after
a placement, after a jump, after a reposition), and the very next line already read the sole from
the world, so the flag contributed no fact and only false negatives. Replaced with a single sole
read: a zero sole still returns, because a body with nothing under it is falling and sneak is a
refusal to step further out, not a rescue. **Unverified as a remedy**: the arena built for this cell
(`wd.serverWidensAThinFooting`) reads byte-identically before and after — 18 ticks, same exit
coordinates, `widen=0` — so something else is keeping the guard out of this path, and this change is
recorded as removing a known-bad read rather than as a fix. No other scene changed colour.


- **A tower begun at the end of a walk no longer walks off the column it is filling.** `TowerProcess`
  jumps, waits for the feet to clear the cell, then fills it — and `Avatar.releaseInputs` clears
  forward/sneak/jump but touches neither the velocity already in the body nor the sprint FLAG. A body
  that arrives walking therefore crossed a cell boundary inside its own course, so the fill landed in
  a column it was no longer over and the next course started from a cell with nothing under it.
  Measured by `wd.serverTowersAfterAWalk`, whose ONLY difference from the green
  `wd.serverTowersTwelveCourses` is that the body arrives walking: it spent 3 blocks, put 0 of them in
  the target column, drifted 4 cells and fell 39. Journey rung 20 had been paying the same bill in the
  open — one climb spent 13 cobblestone for 5 blocks of height with 933 still in the bag, another
  ended at y=-17 while its target was y=81. Three changes, each independently insufficient: a course
  waits for horizontal speed to fall under 0.05 (ground friction takes a walk's 0.156 there in four
  ticks; a 20-tick backstop keeps a body something else is pushing from hanging); the column is
  latched with `jumpFromY` at the jump instead of recomputed from the body's current x/z, which had
  the two halves of one coordinate describing two different moments; and the sprint flag is cleared
  before the jump, because vanilla adds +0.2 along the yaw on top of the 0.42 whenever
  `isSprinting()` and a tower is a purely vertical move. Cleared inside the process rather than in
  `releaseInputs`, which is a default on every avatar and which the Walker rewrites every tick anyway.
  After: `climbed 8, drift 0,0, spent 8, 8 solid` with the body still arriving at `h=0.1563`.

- **A tower asks its own sole whether it may start a course, not `onGround`.** `onGround` is
  `verticalCollisionBelow` — it describes the last `move()` and is wrong in both directions.
  `ServerPlayerAvatar`'s jump gate abandoned it for `WalkerGeometry.soleOnSolid` for exactly that
  reason, and `wd.flushJumpIgnoresOnGround` already pinned that a body can be flush on stone with
  `onGround` false; `TowerProcess` was the last reader of it, which made a tower refuse to start on a
  footing the engine was perfectly happy to jump from. Measured by `wd.serverTowersWithoutOnGround`,
  which forces the flag false every tick: before, 60 ticks and zero blocks; after, four courses and
  four blocks, with the sole never leaving the stone in either case.

- **A tower that was never needed no longer reports the same thing as a tower that built.** Both said
  `done (placed=N)`, so four consecutive climbs on journey rung 20 printed「到顶」while placing
  nothing — the body was already above its target every time, and the rows that said so were
  indistinguishable from rows describing a climb. The tower had therefore never once been exercised in
  the shape that rung uses it, and no reading could have said so. It now answers
  `not needed (feetY=… already ≥ targetY=…)`. `BotApiImpl` already refuses this argument outright
  ("target Y must be > current feet Y"); the constructor cannot, because the starting feet are not
  known until the first tick.

- **A stuck tower reports what it knows instead of guessing it ran out of blocks.**
  `stuck (no Y gain in 60t — out of blocks?)` was printed while the body held a full stack — on rung
  20, while holding 933 cobblestone — and a guess written into a product message gets read as a
  measurement by whoever finds it next. It now carries `placed`, the held count, the phase and the
  apex, which separate the three real causes: nothing to place, a jump that never cleared its own cell
  (the phase stays `JUMPING`), and a body being carried off its own column.

- **A body in mid-air could spend a path node on a climb it had not made, and nothing could report
  it.** Every one of the nine step-advance gates answers "has the body reached this node?" with a
  horizontal test and a vertical test taken at the body's *current* y — and mid-jump, the current y
  is a claim about the apex, not about where the body will be standing. `wd.buriedOre` advanced four
  consecutive nodes while airborne, the third of them reading

  ```
  序=3 因=within 旧步=3 新步=4 w=106659,223,99999 nx=106660,224,100000
       身体精确=(106659.527,223.252,100000.151) cur2=0.425  (< REACH_DIST_SQ=0.45)
       |w.y-p.y|=0.252 |nx.y-p.y|=0.748 onGround=false 脚底实心=0.0000
  ```

  The advance was `within`, whose vertical clause is `|dyNode| < 1.2` and which has no ground test of
  any kind. The body landed back at y=222, leaving the pointer at a node two blocks above its feet —
  a `+2` that `StepUp2`'s own gate states A* never plans — and it jumped at that node for the rest of
  the scene.

  The refusal sits at the single `step++`, so `within`, `passed`, the tail consume and the arc
  projection are all covered by one predicate that cannot drift out of step with them: don't consume
  a node whose successor is *higher* while the sole is off solid ground. Dry land only — a buoyant
  body reads no footing for the whole of every water crossing, so the same guard applied there would
  freeze surface swimming outright rather than occasionally. Footing is `soleOnSolid < FOOTING_MIN`,
  the predicate the ground-jump gate and the footing guard already use, rather than `!onGround()`,
  which describes the previous `move()` and is wrong in both directions.

  Part of the effect is to *move* the failure, which is the point. The walker now keeps driving the
  body at a cell the arena's own audit calls standable, and if it truly cannot get there
  `noStepProgressTicks` accumulates and the wedge/repath machinery takes over. The old behaviour was
  a silent chase of an unreachable target — silent precisely because every counter that could have
  complained was watching a pointer that kept advancing. Two siblings are left standing and remain
  suspect: `within`'s `|dyNode| < 1.2`, and `stepUpCrestReach`'s `|dyNode| < 0.5`, which is the one
  relaxed-advance gate with no `nx` reachability clause at all.

- **A run-up made a leap over void *less* likely to clear it, because the lip switched off the
  sprint.** The lethal-edge sprint brake asks `lethalDropAdjacent(world, p, foot)` — does any of the
  *foot cell's* eight horizontal neighbours drop further than `survivableFall` — and its only
  exemption was `parkourAscend`, i.e. `parkourEdge && wp.y > foot.y`, rising leaps. A flat leap is
  identically false there, and `lethalNear` is only ever true over a drop, so the one class of jump
  that cannot be finished without momentum was the one class that never got any. Which cell the body
  launched from decided it: two scenes with the same geometry and different run-up lengths split
  cleanly, `wd.parkourVoidShortRunway` taking off one cell *behind* the lip (all eight neighbours on
  the pad, `h 0.1232 → 0.2475`, the impulse fires) and `wd.parkourVoidLongRunway` taking off *on* it
  (`h 0.1563 → 0.1400`, x0.896 air decay, no impulse, into the gap). More runway means a fuller
  approach means the body ends up standing on the lip, so the run-up was not a second-order help —
  it was the thing that broke the leap.

  The exemption is now keyed on `parkourEdge`. Narrowed to the leap rather than loosened to a
  blanket `!lethalNear`, because the non-parkour half of that predicate is load-bearing: a plain
  walk-off lip must still lose its sprint, which is what `wd.bridgeLethalGapStop` exists to hold.
  The dynamic sneak brake gets the same exclusion — on the lip, `edgeBrake` held shift through the
  takeoff and `ServerPlayerAvatar`'s `pendingSneak ? 0.3f : 1f` then served the leap 30% of its
  steering, so restoring sprint alone would have been half a fix. Both execution arms of the
  parkour-void family are promoted to required; the planner arm (`wd.parkourVoidRunwayGate`) stays
  optional, since nothing here touches the run-up modelling it measures.

- **The ground gate's fall-speed term refused a body that was standing, and shipped with nothing
  able to say so.** The gate was `soleOnSolid > 0 && deltaMovement.y <= 0`; the second term was added
  for buoyancy — a body carried *up* through a block boundary is touching the floor, not standing on
  it, and must keep its 0.04 bob rather than take a 0.42 jump. The motive is right and `dy` is the
  wrong quantity for it. `LivingEntity.handleRelativeFrictionAndCalculateMovement` rewrites the
  post-move vertical component to `+0.2` whenever `(horizontalCollision || jumping)` and the body is
  on a climbable, and `ServerPlayerAvatar` mirrors `fp.jumping = pendingJump` every tick — so merely
  *asking* for a jump arms the rewrite, a body standing on rock in a ladder cell reads `dy > 0`
  forever, and after its first jump it can never jump again. The term conflated "the world is lifting
  me" with "I am on a ladder holding jump", and only the first was ever meant.

  It is deleted rather than replaced, because the flush-contact test already carries the motive:
  `soleOnSolid` reads the row `floor(minY − 1e-7)`, the row the sole *sits on*, so a body held up by
  water is flush with nothing and answers 0. The only way a body in water answers `> 0` is by resting
  on the bottom — which is the shallow-water ground jump this branch has always promised.

  Both halves are now pinned by arenas built to fail in opposite directions.
  `wd.climbableGroundJump` stands a body on rock beside a ladder (untouched) and inside one (armed),
  and requires more than one jump from each while the ask is held. `wd.buoyantJumpStaysABob` floats a
  body over five blocks of water — every rise must stay bob-sized, so widening the support test or
  adding a "can't tell, call it standing" fallback turns it red — and rests another on the bottom of
  a one-deep pool, which must still make a 0.42, so refusing all jumps in water turns *that* red. The
  discriminator needs no internal state: a single-tick rise above 0.3 can only be the ground jump.

- **A server-driven body asked the wrong question about whether it was standing, so a planned leap
  went unjumped.** `ServerPlayerAvatar.step()` gated its ground jump — vanilla's `+0.42` plus the
  whole sprint forward boost — on `fp.onGround()`. Decompiled from the 1.21.1 named jar,
  `Entity.move` ends in

  ```java
  this.verticalCollisionBelow = this.verticalCollision && pos.y < 0.0;
  this.setOnGroundWithMovement(this.verticalCollisionBelow, vec3);
  ```

  so `onGround()` is not an independent reading at all: it *is* `verticalCollisionBelow`, i.e. "the
  move I asked for last was downward and something clipped it". That is a claim about the previous
  move, not about where the body is, and it is wrong in both directions. It is **false about a body
  that is standing** when the body landed flush (the requested drop fitted, leaving nothing to clip)
  or was set into place instead of moved — and for a driven body, `Entity.move` and
  `ServerGamePacketListenerImpl` are the only writers of that field in the whole game, so nothing
  else was going to correct it. It is **true about a body that is not**, on the tick a fall is
  clipped at the start and the horizontal half then carries the body off the lip; that one was
  already measured beside a nether lava lake as `实心接触面积 0.0000/0.36` with `onGround` true.

  Both directions cost a leap. The false one refused the impulse on rung 20's planned `parkour3`,
  which `Parkour3` prices as a *sprint-jump maximum*, so the body walked off the platform edge at
  0.216/tick into the two-cell gap the plan meant it to clear, landed outside
  `EndDragonFight.validPlayer`'s 192 blocks, and the fight was never created. The true one fired
  `+0.42` off a lip into lava.

  The gate now asks the world instead of the bookkeeping: `WalkerGeometry.soleOnSolid > 0` — how
  much of the body's own 0.6-wide sole overlaps a solid block in the row its box sits on — plus
  vanilla's own other term, `deltaMovement.y <= 0`, so a body being carried *up* through a block
  boundary (buoyancy at a surface, a slime bounce) is still touching rather than standing. That is
  the same reading `Walker#footingGuard` already steers by, so the executor and the guard cannot
  drift apart; no new notion of "standing" was introduced, and `WalkerGeometry` became public for
  exactly that reason. `ClientPlayerAvatar` is untouched — it writes the real input and vanilla's
  own `aiStep` runs the gate there.

  Two scenes now hold the gate from both sides, because 222 of them watched only jumps that were
  supposed to happen: `wd.airborneJumpInert` (jump held for ten airborne ticks, y must never rise —
  this one passes before and after) and `wd.flushJumpIgnoresOnGround` (sole flush on stone with
  `setOnGround(false)` forced, the jump must still fire).

- **Rung 12 chose where to pour from an eye no body ever has, and the cell it cost was decided long
  before the bucket was spent.** `standToAimAt` weighed each candidate by clipping from the exact
  centre of the cell, at a height guessed by adding a whole block when the cell holds fluid. A real
  body is at neither: its box is 0.6 wide, so its centre rests anywhere in `[0.2, 0.8]` of its own
  cell — the walker leaves it wherever the last path edge ended, which `JourneyRamp#approach` had
  already measured from the other side — and one block of water floats it about a third of a block,
  not a whole one. Measured on the south rehearsal of 2026-08-17, cell eight:

  ```
  cast8.stand.3 = -10, 56, 32 瞄 -9, 60, 35（背板近面） 否决计数 {…}
  cast8.picks.3 = -9, 58, 33 Block{minecraft:cobblestone} face=west → 落进 -10, 58, 33
                  （…，身体 -10, 56, 32，眼睛 -9.15/57.98/32.57 …）
  ```

  The eye it was chosen for is `-9.50/58.62/32.50`; the eye that fired is `-9.15/57.98/32.57`. The
  shot is a diagonal (`dx=1, dz=3`), so a third of a block of x is a whole column of crossings.
  Traced against the block states that same run recorded, the centre eye crosses
  `(-10,58,32) (-10,58,33) (-10,59,33) (-9,59,34) (-9,60,34) (-9,60,35)` and reaches the backing,
  while the eye offset to `x=0.8` crosses `… (-9,58,33) (-9,59,33) …` — cell for cell the list the
  measured eye produced, and `-9,58,33` is the cobblestone `.picks` stopped on. Both archived
  refusals of that cell (`.picks.2` stopped on `-9,59,33`) are reproducible from the archive alone.

  The `.picks` gate caught the bad shot, as it is built to. What it could not catch is that
  `standLevelWith` asks this same chooser whether a raise is needed at all and skips the raise on a
  yes — so a maybe there costs the cell, not an approach. The whole south failure hung off that one
  answer: raise skipped, walk to a floating cell out of column, three refused picks, `liftInPlace`,
  an UNPINNED tower from a body that never lands (`climb.0 … onGround=false`, eight tries), and
  `liftedY = 58/59` for the ray gate to correctly refuse. The east arm, which has no such spot at
  that cell, raises instead and pours it 5 times in 5.

  So a stand is graded rather than accepted (`JourneySight.pourGrade`): the existing clip is re-asked
  from the four corners of the body's own footprint and, in fluid, at both heights a floating body
  can sit at. `ANYWHERE` is a verified stand; `CENTRE_ONLY` stays usable as a place to WALK to — the
  `.picks` gate is what spends the bucket, and refusing it outright would leave a body with nowhere
  to go — but it is no answer to「要不要垒台阶」. This widens nothing: it asks the same question more
  times, and an axis-aligned shot, which is the shape of every successful cast in this rung, is
  unaffected by construction, because sliding the eye along its own axis does not change which cells
  the line crosses. It is a new file because `JourneyPortalRung.java` stood at exactly the 3000-line
  budget.

  **That grade alone made the rung raise for cells that needed no raise, and a raise is not free.**
  Measured immediately, south run 2 of the new tree: casts 0–7 all `CONSUME` — the cell that had been
  the deterministic wall now pours — and the run died climbing home,
  `走不上楼梯：停在 -7, 59, 32 … 楼梯自检：1/12 级坏了：-9, 56, 32 挡住 -9, 57, 32=Block{minecraft:cobblestone}`.
  On the PRE-change tree that cell had never raised at all: it poured off the alcove floor through the
  real-ray short-circuit, `cast7.fromHere.3 = -9, 56, 32 就地瞄 -11, 59, 35，流体会落进 -11, 59, 34（不走了）`
  → `CONSUME`. The order was the defect and the stricter grade is what made it bite:
  `placeFluid` → `mendBacking` → `standLevelWith` (predict where the body COULD stand) → and only then
  `aimThatLandsIn` (fire the real ray from where the body IS). The authoritative test ran after the
  decision it was supposed to make.
  `standLevelWith` now asks the real ray first, so a raise is conditional on the pour being impossible
  from here rather than on any prediction about elsewhere. Checked against the archive before it was
  run: the old `cast7` has a `fromHere` row, so it stops raising; the old `cast8` has none at all and
  three refused picks, so it still raises, which is the change that made that cell pour.

### Changed
- **`JourneyPortalRung` split along the pour/scoop seam; `JourneyPour` is the pour half.** Pure
  relocation, done before the measuring runs rather than after, because a file at exactly its budget
  schedules its own next edit at the most expensive moment available: this rung's verdicts are read as
  distributions, a distribution is void the moment the tree changes, and a split after five runs would
  have voided five. Before: 3000/3000 lines, zero headroom. After: **2454 for `JourneyPortalRung`,
  577 for `JourneyPour`** — 546 lines of headroom, deliberately not shaved closer, since splitting to
  2900 would only re-arm the same trap.

  The seam already existed: `JourneyFill` is the scoop half and was split out first, and the two ask
  opposite questions of the same geometry (`Fluid.NONE` against the target's backing, against
  `Fluid.SOURCE_ONLY` into the target's own fluid). No new abstraction was invented to make the count
  work. Nothing changed in the move — the only edits are the qualifications a second file forces
  (`JourneyPortalRung.forgeCorridor`, `JourneyPortalRung.POUR_LINE`, the members the rung still calls
  becoming package-private) and one continuation line's indentation.

  **How to verify a split is a pure move, and it is not "I read the diff".** Undo the qualifications
  the split forced, re-insert the moved block at the offset it came from, and diff the reconstruction
  against the parent commit: a pure move reconstitutes the old file exactly, so every surviving hunk
  must be one you can name. Here that was seven — three forced by the split, four being the two
  deliberate behaviour edits above — and no unaccounted hunk. Reading the diff of a 545-line move
  cannot distinguish "moved" from "moved and quietly altered"; this can, and it costs one script.
  It also catches what eyes do not: the `PourSpot`-returning `standToPour` overload kept its `private`
  through the move and failed at compile time, which is the same slip one line further along a
  `void` signature would have hidden.

### Known, measured, not fixed
- **`JourneyStairs.needsOpen` is honoured by the ramp and bypassed by the tower behind it.**
  `JourneyRamp.fillable` refuses to lay a step into the descent flight; `JourneyShaft.climbOut*` →
  `TowerProcess`, which runs when that refusal ends the flight, places under itself and has never
  heard of a staircase. So the fallback does the thing the rule just refused:
  `cast7.ramp.noFlight = … -9, 57, 32 是下井楼梯 -9, 56, 32 那一级的头顶格，不能堵`, and the tower that
  took over filled precisely `-9,57,32`. Both south runs of the first post-change tree hit it; one
  survived because the audit's mend landed before the ascent and one did not, which is luck rather
  than safety. Recorded rather than repaired: the same decision point had already been edited twice
  in that session, and a third edit would have voided the distribution being measured. The general
  shape — a guard only the polite path consults — is written onto `needsOpen` itself.
- **Rung 12's staircase could hold two steps in one column, and the repair that answered it was what
  broke the staircase.** `digStairsDown` measured each course from `blockPosition()`. A step is opened
  by removing the floor of the cell the body is about to occupy, so the reading taken right after is
  often of a body one row ABOVE that step, falling into it — and a course measured from up there is
  one row too high, while the course after it, taken once the body has landed, puts its step in the
  same column. Both arms of 2026-08-17's handover carry exactly that pair, and they are the only two
  flights in this rung's whole archive that do (21 archived FAILs cut a staircase; the other 19 read
  `N 级都完好` at cut time):

  ```
  stair.3 = -8, 66, 19 → -6, 64, 19（一次挖两级）   ← the step is cut at y=64
  stair.4 = -6, 65, 19 → -5, 64, 19                 ← read from its HEAD ROOM, one row high
  stair.5 = -6, 64, 19 → -5, 63, 19                 ← same column as the step above it
  ```

  A flight shaped like that is a contradiction no world state satisfies: `JourneyStairs.faults` wants
  the upper step's support solid and the lower step's own cell open, and they are one cell. So the
  audit could never fall silent, and every leg spent a mend flipping that cell — measured on the south
  geometry, **18 audits and 16 mends**, alternating `cast*.stairsMend.0 = … → 垫上了` against
  `lava*.stairsMend.0 = … → 敲开了`. On east the fill is what ended the run:
  `cast6.returnStopped = 停在 -5, 64, 19 … 脚下 cobblestone` is the body standing on the cobblestone
  its own repair had just dropped into the staircase, facing a two-block drop where a step used to be.
  Physically the flight was fine — column x=-5 was a four-tall air shaft on native rock — until the
  mend filled it.

  The course is therefore anchored to the flight (`JourneyStairs.courseFrom`): when the body is
  directly over the flight's own deepest step, that step is where the next course starts. It widens
  no judgement — the cell it names is the one the body is falling into — and it says so when it fires
  (`stair.N.fromStep`). **Anchoring the LAST course is wrong**, though, and that cost two runs to
  learn: it aims below the target row, and the first attempt at handling that instead declared the
  anchored cell the bottom and waited for the body to drop into it. The body never dropped — it was
  standing on a step that had not opened — and the wait had no escape, so the run spent its whole
  40 000-tick budget with no `stairs.bottom` at all (`TIMEOUT 40001t`, last row
  `stair.9.waited = -9, 57, 31 还没迈下去`). Declaring the bottom from the anchored cell is also what
  put `stairs.bottom = -9, 56, 31` against `forge.landedY = 57`, an alcove hollowed one row above its
  own staircase, twice; the second of those runs then failed on the first waypoint of the first
  ascent, `第 0/3 段：想到 -9, 56, 31，停在 -9, 61, 32`. Both are answered by the same two lines: the
  bottom is the BODY's cell, always, and the anchor is dropped once it would reach the target row —
  which lets the last course be cut exactly as before (`-9, 57, 31 → -9, 56, 32`, one cell along the
  other axis), the course every healthy south run in the archive got to the floor by.

  Measured, ten pinned rehearsals: the east arm (`-PshaftColumn=-8,19`) is **5 PASS in 5**, each
  `frame.cast = 10/10`, `portal.cells = 6/6`, ten `recover*.result = CONSUME`, against 0 in 3 on the
  parent tree and 1 in 5 historically. `stairs.asCut` reads `N 级都完好` in every run, no flight
  carries a stacked column, and **`stairs.audit` reports 21–23 checks and 0 mends** where the handed-
  over south run reported 16.
- **The alcove's raise built into cells the descent flight needs open, and the flight's own audit then
  took the raise out from under the body.** `JourneyRamp.fillable` asked `JourneyStairs.cells
  .contains(c)`, and `cells` holds one cell per step — but `digStairsDown` cuts THREE (the step, its
  head room, and the clearance a climb jumps through) and `faults` audits all three. The alcove's
  floor row IS the flight's bottom step's row, so a raise out of the alcove starts beside that step
  and rises straight through its clearance. Measured on the south geometry: the raise laid
  `wet.8.ramp.flight = -7,56,32 → -8,57,32 → -9,58,32 → -9,59,33`, whose third block is
  `stairs.bottom(-9,56,32).above(2)`; the next audit read it as a broken stair, which it genuinely
  was, and mended it the only way a blocked cell can be mended —
  `lava8.stairsMend.1 = -9, 56, 32 起跳格 -9, 58, 32=cobblestone → 敲开了`. The run ended with the body
  in the flooded mould, `lava8.upStopped = 停在 -9, 58, 34 … 脚下/身处/头顶 都是 water`.

  `JourneyStairs.needsOpen` now answers for all three cells and `flightCell` names which one, so a
  refusal reads `2, 58, 19 是下井楼梯 2, 56, 19 那一级的起跳格（爬上去要从这里穿过），不能堵` instead of
  a sentence about the alcove's walls.

  *What it cost, said plainly:* across the nine rehearsals that finished, `buildTo` was called **61
  times and refused 11 before laying a block — 7 of those 11 are this new rule**, so the old kind of
  refusal is down to 4/61 (7%) from 12/22 (55%) in the archive. **27 of 61 landed on the exact row AND
  column (44%); 38 of 61 landed on the exact row (62%).** The east arm passes with the refusal in it
  (`cast8.ramp.noFlight` fires in all five). The south geometry does not: the lava cast for cell eight
  asks for a landing at `-9,59,32`, whose support is that same clearance cell, and the tower fallback
  cannot start in the flooded alcove
  (`cast8.lift#1.climb.8.afloat = -10, 56, 32 浮在水里，8 次都没落地`), so it stops one row short
  (`cast8.liftedY = 58/59`) and the pour's ray gate correctly refuses. Two runs, the same rows.
  **The refusal is right and the landing is what should move** — a legal column one rank over is built
  successfully in the same run (`cell.8.ramp.rampedY = 59/59（同一柱）`).
  said why named the wrong thing twice over.** The raise that puts the body level with the mould's
  top rows is `JourneyRamp.buildTo`, and reading the archive rather than running anything says it
  was mostly not raising at all. Over the four distinct ladder runs in `fabric/run-journey/logs` that
  carry its rows, it was called **22 times, refused 12 of them before laying a single block, and all
  12 refusals were the same sentence** — the landing's own support with six air neighbours:

  ```
  water8.ramp.noFlight = 6, 60, 19 修不出楼梯：这一格自己的垫脚 6, 59, 19 垫不了：
                         6, 59, 19 六邻没有能贴的实心面（放方块要贴着一个面点）：
                         down=air up=air north=air south=air west=air east=air
  ```

  A refusal there is not a fallback: the two things behind it are the scripted tower, which stalls on
  this geometry, and the walker's Y-level goal, which on the same run left the body seven columns out
  of the one the aim was computed for (`water8#3.endedIn = 0,19（起塔柱是 6,19 —— 不是同一柱）`). So
  the pour or the scoop that followed fired a ray nobody had verified, and the failure surfaced as a
  frame the rung would not break or a bucket that would not fill. **5 of those 22 calls landed on the
  row AND the column asked for.**

  What the test missed is that a flight is laid bottom-up and one cell of it is always face-adjacent
  to the course below. The steps are not — `support(i+1) - support(i)` is a diagonal by construction,
  which is why a staircase alone can never hold itself up in a hollow box — but the block directly
  UNDER a step lies in the previous step's own row, one cell along it. So the flight now hands itself
  the face it needs: lay that shoulder against the step below, then lay the step against the
  shoulder. Only the bottom course still borrows a face from the world, and its support rests on the
  rock under the alcove, so it always has one. Two blocks a course out of the ninety-odd cobblestone
  the rung already carries; both are registered as steps, because a shoulder is as much floor as the
  step on top of it and `tidyTheAlcove` would otherwise sweep it. A shoulder that would land in a
  cell the flight itself walks through is refused — the planner picks each course's direction
  independently, so a flight that folds back on itself would otherwise seal its own staircase from
  underneath.

  Measured on the final tree, three pinned rehearsals (`-PshaftColumn=-8,19` ×1, `-9,21` ×2):
  **12 `buildTo` calls, 0 refused, 8 landed on the exact row and column — 23% → 67%.** The
  top-two-row landings the archive had never once reached now get built:
  `wet.8.ramp.laid = 4/4 级垫好了`, `wet.8.ramp.rampedY = 60/60（同一柱）`, and the south geometry's
  PASS is the first in this rung's archive where the flight, rather than a floor-level spot, carried
  cells nine and ten (`frame.cast = 10/10`, `portal.cells = 6/6`, ten `recover*` CONSUME).
- **A flight's builder was standing on the flight.** With the shoulder in, the next thing to fail was
  the placement itself, and the row that reported it had been asserting a mechanism it never
  measured: `.step.N` printed 「六邻没有能贴的实心面」 unconditionally whenever the body held a
  cobblestone and the cell stayed air. The archive already contained its own refutation —
  `cell.6.ramp.step.1 = -8,57,37 垫不上（…六邻没有能贴的实心面？），身体 -8,57,37`, about a cell the
  body was **standing in**. Nine of the ten archived `.step.N` rows name a cell face-adjacent to the
  body at its own feet row.

  So the row now asks the world. It separates "no face at all" from "a face, and the body's own box
  in the cell", and on the first run that carried it the answer came back in one line:

  ```
  cell.6.ramp.step.1 = 6, 57, 18 垫不上（现在是 air，贴得到实心面（但身体自己的碰撞箱压在这一格里
                       —— vanilla 的 isUnobstructed 会拒，身体精确位置 6.60/57.00/17.78）），身体 6, 57, 17
  ```

  A player's box is 0.6 wide, so 0.28 off centre is enough, and the walker leaves a body wherever the
  last edge ended rather than in the middle of a cell. `approach` had been asked to keep the body out
  of the bottom step only; it now keeps it off the whole footprint — steps, shoulders, stands and
  head room — and `lay` steps aside to such a cell instead of climbing onto the course below when a
  cell it needs is blocked. One variable, measured against a baseline that had become deterministic
  (two runs, 8104 and 8096 ticks, the same cell and the same reason):
  `cell.6.ramp` went from `57/58，laid 1/2` to **`58/58（同一柱），laid 2/2`**, and the run carried
  cells 0–6 instead of dying on cell 7 — 8104 → 26748 ticks.

  *The rung's red has moved rather than gone, and the round's own bar was not met.* The east arm
  (`-PshaftColumn=-8,19`) is **0 PASS in 3**, so the ≥3 it was asked for is not close; what it now
  dies on is the walk back to the alcove — `cast6.returnStopped = 想到 -1, 60, 19，停在 -5, 64, 19`,
  after the body's own `returnStuck` pillar broke a stair that the mend then had to knock back out.
  The south geometry (`-9,21`) is **1 PASS in 2** against **1 PASS in 1** on the parent commit, which
  is too few runs either way to say whether it moved. Neither death is the flight.

  *Negative result worth not re-deriving, from the control run:* **on south the rung passed while the
  flight refused 7 of its 9 calls.** The cells it refused for — nine and ten, both ranks — were served
  from the alcove floor by `standToPour` / `fillFrom`, exactly as the one archived east PASS had
  served them. So "the flight refuses" was never by itself the thing that decided this rung, and the
  first read of the changed tree's south FAIL as a regression was wrong: the repeat passed. A refusal
  rate is a property of the flight, not a verdict on the rung.
- **Rung 12's opening walk had never once arrived, and a destination could not fix it — the ROUTE
  had to be priced.** The leg was `walkToColumn(lava.x, lava.z)`: the lake's own centre column, a
  cell no body can occupy. Every archived rehearsal that carries the end-reason row says so, **six
  runs of six**, and `ARRIVED_WITHIN` passed each wreck off as an arrival because it happened to
  stop inside five blocks of a goal it never reached:

  ```
  east FAIL 10608t  end=failed:no progress for 1200 ticks   停在 -13, 66, 21   ← pinned on the rim
  east FAIL   206t  end=failed:no path (expanded=1)         停在 -12, 63, 20   ← in the pool
  ```

  Both of that arm's upstream deaths are downstream of that one line. The first is the crater's lip:
  `[walker] footing guard: sole 0.0000 < 0.18 at -13,66,21 beside a lethal drop → sneak-pin`, after
  which vanilla refuses every horizontal move and the three legs of `stepOntoDiggableColumn` are
  three identical questions from one cell. The second needs no guard to explain it — `expanded=1` is
  a start node the pathfinder judges lethal, at the lava's own row — and that run died 206 ticks in
  with the back-off itself unable to move (`shaft.backOff.2 = -12, 63, 20（想退到 -16,24，只退到这里）`).

  *Negative result, measured, and the reason the fix is where it is:* **naming a bank cell instead
  of the pool is inert.** `JourneyTerrain.bankStandNear` picks the closest cell to the pool that is
  standable, dry and off the rim by `onThePoolsLip` (the loading station's own rule, moved here from
  `JourneyFill` so both callers share it) — a real reading, which vetoed 37 of 289 columns and
  answered `lava.bank = -8, 66, 19`. The leg then walked the body onto the rim anyway
  (`footing guard` at `-14,66,21`, `-13,66,20`, `-13,66,21`, three consecutive steps of one planned
  route) and **failed harder than before**: FAIL 3826t, `lava.goto.1/2/3 = end=failed:no progress
  for 1200 ticks`, because the new destination sits 5.39 blocks from the wreck instead of 4.47, so
  `ARRIVED_WITHIN` no longer hid it and `walkToColumn`'s wedge recovery took over — aiming at
  `lava.viaMidpoint = -10,20`, which is the pool. A destination cannot steer a path, and the
  midpoint remedy is wrong at a lake for the reason `stepOntoDiggableColumn` already had written
  down and `walkToColumn` never got.

  So the rim is priced instead. `JourneyTerrain.poolsLipCells` precomputes every cell around the
  pool that `onThePoolsLip` refuses, once, on the server thread, and the approach carries it as a
  `CostModifier` — 300 per rim cell against a plain walk edge's 10, so thirty blocks of detour is
  cheaper than one step onto the rim. A tax and not a `Constraint` on purpose: it leaves the route
  available when it is the only one. `Intent` has taken a bias list since it was written and nothing
  in this suite had ever passed one; `walkToColumn` now threads it onto the midpoint leg as well,
  because an unbiased recovery from a biased leg walks into exactly what the leg was told to avoid.

  Measured, one variable on top of the destination that had just been measured alone:

  ```
  lava.rimTax  = 613 格坑沿每踏一格加价 300（普通走一格是 10，即绕 30 格也比踏上去便宜）
  lava.gotoEnd.1 = end=arrived err=null（判为到达：停在 -8, 66, 19，距 -8,19 0 格，容差 5）
  lava.arrivedDistance = 0    lava.walkAttempts = 1    footing-guard lines on the leg: 0
  ```

  The first `end=arrived` in this rung's archive, in one attempt, from eleven searches.
- **The staircase's first step could be refused forever, and the row that said so could not say
  why.** With the approach fixed the body now arrives at the shaft column exactly, and the flight
  then wedged on its own first step in **two of three** runs: eighty legs of
  `stair.N = -8, 66, 19 → -7, 65, 19` / `stair.N.waited = -8, 66, 19 还没迈下去`, byte-identical,
  ending 「楼梯挖不到底：试了 80 级仍停在 -8, 66, 19」. One sentence, at least four worlds: the cells
  were never cut, the step has no floor, a route exists and the body cannot walk it, or the body is
  still falling. `stair.wedged` now prints the walker's own end reason beside the four cells that
  decide whether the step exists, once rather than eighty times, and it answered on the first run
  that carried it:

  ```
  stair.wedged = -8, 66, 19 连着 3 腿一格没挪（精确 -7.00/66.00/19.35）；想去 -7, 65, 19；
                 end=path-consumed err=null；台阶四格：脚下 -7, 64, 19=dirt，落脚 -7, 65, 19=air，
                 头 -7, 66, 19=air，起跳 -7, 67, 19=air；canBreak(落脚)=true，allowBreak=true
  ```

  The step exists, is cut, and is standable. The body is **half a block short of it and one row up**,
  at `x = -7.00` — the exact face of the block still holding it — and the walker calls that arrived
  and consumes the path: `wd.serverWalkerArrivedShort` in miniature, a goal one cell across and one
  down being swallowed by the walker's own arrival tolerance. So the remedy changes the question
  rather than the tolerance: a step already refused three times is cut **together with the one below
  it** and the walk aims at the second, two across and two down, which no tolerance can call reached
  from here. Both steps are still cut, so the flight the return legs walk is the same flight; the
  body simply does not stop on the first of them. Measured: `stair.0/1/2` refused,
  `stair.3 = -8, 66, 19 → -6, 64, 19（上一级被拒了三次，这一腿一次挖两级、直接瞄第二级）`, and the
  flight then reached `forge.landedY = 56`.
- **The carve left the body on the surface and the casting started from there.** Every other phase of
  rung 12 that can leave the alcove ends by walking back into it — `returnToTheForge` runs after
  every fetch trip — and the carve, which leaves it most reliably of all, did not. It leaves because
  the alcove's ceiling is two blocks under the grass, so for the handful of cells `breakItWhereItStands`
  cannot swing at, `MineProcess`'s cheapest route is up the staircase and down from outside;
  `carve.stuck`'s own key gives it away, measuring each cell against「the row the body's feet ended
  on」and reading `y=64` for an alcove whose floor is `y=56`. Three east runs, the same two rows and
  no others:

  ```
  FAIL 8055t / 10608t / 8169t   forge.carved=66/67   forge.swung=63..64/67   carve.stuck={-2=1}
                                cell.0.standMissed=想站 3, 56, 19，停在 2, 65, 19
  ```

  The cast's own walk cannot answer it — `walkToStand` gets 300 ticks and `NoBreak` to cross nine
  rows of rock it would have to go round by the stairs — so it reported a stand missed by 9.22
  blocks and the dig then reported `canBreak=false` at 12 m, three readings none of which names the
  body being outside. The transition now walks home through the same leg, with the same audit and
  the same pillar-out recovery, that the fetch trips have always used; a body still in the alcove
  returns from its first line without moving. Measured on the run that carried all three of this
  round's fixes: `forge.return = -8, 66, 19 → 楼梯口 … → 楼梯底 6, 56, 19`, which also mended a step
  on the way (`forge.stairsBroken = 1/16 级坏了`), then `forge.returnedY = 56` and
  `cast0.result = CONSUME`. That run cast and recovered **eight cells** and poured a ninth
  (`cast0..cast8 = CONSUME`, `recover0..recover7 = CONSUME`) before dying at `recover8` on a water
  fill — a failure this arm had never lived long enough to reach.
- **A loading station may no longer sit on the lava lake's lip.**
  `pinTheFillStation` ranked candidates by how many sources a bucket could see from them and said
  nothing about whether a body could stand there — which matters because the station is walked to
  **ten times**. On the `south` rehearsal geometry it chose `-14, 65, 21`, a cell in a notch whose
  east side is open air down to the lake, and two consecutive runs died on that one cell in two
  different ways:

  ```
  run A  FAIL 12595t  trip 7  06:39:49 search-begin start=-9, 66, 21 goal=-14,65,21
                              06:39:55 [walker] footing guard: sole 0.0938 at -12,66,21
                              06:39:58 search-begin start=-13, 62, 19          ← in the lake
                              …sank to -15,59,19; ascendByTowering cannot pillar out of lava
                              (climb.0 above=lava … stuck (no Y gain)) holding 128 cobblestone
  run B  FAIL 17410t  trip 8  lava8.aimsAt … 眼睛 -13.70/63.62/22.84           ← filled from y=62
                              cast8.returnStuck3#1.gained = 4/4                ← pillared back out
                              cast8.returnStopped 停在 -14, 66, 21 …脚下 air    ← and wedged there
  ```

  **Read the distribution off ONE run, not off the pair**: run A's log carries eleven
  `[walker] footing guard … at -12/-13/-14,66,21 beside a lethal drop` lines and *two* falls — the
  sixth trip fell as well and happened to land on the lava's own surface at `y=63`, where it could
  climb out. A stand the rung visits ten times and falls off twice is not a stand that was unlucky.
  Run B's death is the plainer statement of the same fact: the body ends up in the cell **above** the
  station with nothing under its feet, `soleOnSolid` at zero, and vanilla's `maybeBackOffFromEdge`
  then shrinks every horizontal move to nothing — pinned on the doorstep of the stand it was pinned
  to.

  So a candidate is refused when the lake is one sideways step from it: `onThePoolsLip` is the
  hazard half of the walker's own `lethalDropAdjacent` (any of the eight horizontal neighbours whose
  foot cell and the cell below it are both open, whose column then falls to lava within eight),
  asked at the cell **and at the cell above it** — because the body arrives there first and run B
  never got any further. A preference and not a rule, the two-pass shape `standToFill` already uses,
  so a bank with no clear stand is no worse off than before; the `station` row now names which pass
  answered. `STATION_REACH` goes 5 → 8 in the same breath and only in company with it: at five,
  every candidate that could see a source on this geometry was on the lip, so the rule would have
  had nowhere to go.

  Measured, one variable, `south` rehearsal: `station = -17, 65, 15：够得着 2 格源块，距楼梯口 10 格；
  脚边一步之内没有通向岩浆的空洞（严格判据）；否决计数 {…脚边就是通向岩浆的空洞=4…}`, then
  `forge.carved = 67/67`, ten `recover*.result = CONSUME`, `frame.cast = 10/10`,
  `frame.obsidian = 10/10`, `portal.cells = 6/6`, **PASS 18608t**, `staging.calls = 12`. Ten trips,
  no fall, no `returnStuck`.

  Two things the run says that are worth not re-deriving. **`stationSees` is not a budget**: it read
  `1` on trip 1 and `0` from trip 2 onward and all ten fills still took, because `visibleSourceNear`
  re-asks from wherever the body actually stands and `clearedLine` opens new sightlines — the same
  way the archived `east` PASS finished ten casts from a station that never saw more than one. And
  **the approach is still expensive**: 117 `search-begin … goal=-17,65,15` lines and 47 footing-guard
  pins, because the route to any station on this seed crosses the crater's rim whatever the
  destination. That is a cost, not a failure, and it is why the run takes 18 608 ticks.

  *Negative result, so it is not re-tried:* refusing the **route** rather than the destination was
  implemented first and measured **inert**. A check for lava under the straight line from the
  stairwell mouth (`lavaUnderTheWalk`, scanning down from the interpolated row to the first solid
  cell) turned away four candidates and kept `-14, 65, 21` — the run-B station, whose walk really
  does have `(-12,63,21)` under it in the archived world but not in the pinned one. The lake there is
  not under the walk, it is beside the destination. Reverted; the reading that works is the
  destination's own neighbourhood.

  *And the `east` regression arm is NOT green, on causes upstream of all of this.* Counting every
  archived run of `-PshaftColumn=-8,19`, it is **one green in five**, and the one green is what the
  last handoff called that arm's proof: `FAIL 8055t`, `FAIL 5001t`, `PASS 19807t`, then on this tree
  `FAIL 10608t` and `FAIL 206t`. Both new reds land before the station is ever walked to —
  `forge.carved = 66/67 格开了，1 格没挖动` with `cell.0.standMissed 想站 3, 56, 19，停在 2, 65, 19`,
  and `lava.gotoEnd.1 = end=failed:no path (expanded=1)（判为到达：停在 -12, 63, 20）` with
  `forge.surfaceY = 64（脚下 y=63）`, i.e. the body standing **in** the lake at the lava row after the
  rung's own opening walk. So they say nothing about the station rule, and the station rule cannot
  have caused them: `pinTheFillStation` runs inside `castTheFrame`, after the carve. What they do say
  is that this arm's red was promoted to「假红」on a single green — the same one-sample mistake the
  archive already charges twice — and that the crater lip kills rung 12 in at least three more places
  than the station: the opening walk to the lava, the step onto the dig column (`shaft.backOff.N` now
  observed *failing to move a body that is already in the pool*: `想退到 -16,24，只退到这里`), and the
  carve's own reach.
- **An approach to a dig column no longer re-asks a question the body cannot answer.**
  `stepOntoDiggableColumn` had no wedge handling at all — `walkToColumn` beside it has carried some
  since the iron rung issued ninety searches from one cell — so its three attempts were three
  identical 1 200-tick legs from the same cell. Measured on the `PORTAL_LIT` rehearsal of 2026-08-17
  with the shaft column pinned to the climb's own `-8,19`: three `shaft.stepping.N` rows all reading
  `-13, 66, 21 → -8,19`, 3 600 ticks, and about 110 `[pathfinder] search-begin owner=goto
  start=-13, 66, 21` lines. **The searches were not failing.** They arrived 1.4 s apart, which is
  exactly the cadence of `Walker`'s own `guardPinStreak >= 30 → path = null`: a route was found
  ~150 times over. What the body could not do was walk. `[walker] footing guard: sole 0.0000 < 0.18
  at -13,66,21 beside a lethal drop → sneak-pin` had it held on the lip of the lava lake's crater —
  read out of the archived world save, `-13,65,21` and `-14,65,21` are open air over a cave, with
  the lake's lava two rows under the neighbouring cells — and vanilla's sneak refuses every
  horizontal move that would keep a body off its floor. So the remedy is not more attempts, and the
  direction is the whole of it: `walkToColumn`'s midpoint answer is wrong here, because the midpoint
  of a body on the crater's lip and a column on the far rim is the pool. A leg that moves less than
  `WEDGED_UNDER` now backs the body four blocks AWAY from the pool and re-asks from there
  (`shaft.wedged.N`, `shaft.backOff.N`). Nothing is relaxed — the column asked for does not change,
  and a leg that moves is untouched.

  This unblocked the whole rung on the climb's own geometry, one variable changed:
  `shaft.wedged.2 = -13, 66, 21 这一腿一格没挪`, `shaft.backOff.2 = -17, 66, 24（退到了）`, then
  `shaft.standingOn = -8,19 (选定柱)` and `stairs.top = -8, 66, 19 往 east 下 10 级`. The rehearsal
  then **reached `PORTAL_LIT`** — `forge.face = 4, 56, 19 朝 east`, `forge.carved = 67/67 格全开`,
  `carve.stuck = 无`, ten `recover*.result = CONSUME`, `frame.cast = 10/10`,
  `frame.obsidian = 10/10`, `portal.cells = 6/6`, PASS in 19 807 ticks with `staging.calls = 13`.
  **So the `east` mould's standing red was a shortfall of scenery, not a defect.** With the geometry,
  the cobblestone (111) and the bucket (empty) all matched to the climb's measured values, and an
  approach that actually arrives, the carve that used to stop at 66/67 with the body up on the grass
  finishes. Two rules for any rehearsal follow and are worth stating once: **give what the climb was
  measured carrying at that rung, not a convenient round number**, and **hand tools over in the state
  the climb reaches them in** — a full bucket skips the walk that decides where the body stands when
  the next phase starts.

  The `south` regression arm is RED after this and **not because of it**: that run recorded one
  `shaft.stepping.1` and no `shaft.wedged.*` at all, so the branch never ran and its code path is
  byte-identical to before. It carved 67/67 and then lost the body inside the lake at cast seven
  (`走不回模腔：停在 -15, 59, 19 … 身处 lava 头顶 lava`) from a loading station, `-14, 65, 21`, that
  sits on the crater lip — the same lip, named by `sole 0.1798 < 0.18 at -14,66,21` in the same log.
  The only behaviour still on the tree that differs from that arm's last archived PASS is the empty
  bucket, and one run is not a distribution; both are written down rather than assumed.
- **`walkToColumn` records the walker's own verdict on the ARRIVAL path too.**
  `arrivedDistance=4, walkAttempts=1` is the same two digits for two different worlds: a body that
  walked here and stopped inside the tolerance, and a body the walker gave up on four blocks out.
  The end reason existed the whole time and was written only on the not-arrived branch, so the
  `PORTAL_LIT` rehearsal of 2026-08-17 filed a textbook-looking arrival for a body that had been
  sneak-pinned on a lava crater's lip for 1 200 ticks, and the rung downstream spent every remaining
  tick asking it to walk five more blocks. It now prints either way:
  `lava.gotoEnd.1 = end=failed:no progress for 1200 ticks (best dist=44) …（判为到达：停在
  -13, 66, 21，距 -9,19 4 格，容差 5）`. `ARRIVED_WITHIN` is deliberately unchanged — five blocks of
  slack is right for a caller whose next step is a search — but a caller whose next step needs an
  exact column can now see which kind of arrival it was handed.
- **A nether crossing now judges a hop by how much closer to the goal it got, not by how far the
  body moved.** The hop loop counted a hop as progress whenever its DISPLACEMENT was four blocks or
  more, so the ladder it escalates through — halve the reach, then aim 60° off the straight line —
  only ever fired for a body standing still. A body walking in circles displaces plenty. Measured on
  the `BLAZE_ROD` rung at seed 5471: hops 4–24 of the fortress crossing shuttled between `(87,77)`
  and `(110,116)`, every hop displacing 40+ blocks and passing the test, 21 hops and 18 339 ticks for
  **five blocks** of net progress, and the escalation ladder was not used once.

  This is the second time the same quantity has hidden a wedge here — the first was a whole ATTEMPT
  whose 69 blocks of displacement concealed 1203 ticks of standing still at its end — so both cases
  are now written side by side on the constant that decides it (`PROGRESS_UNDER`).

  The replacement is a **ratchet**: a hop counts only when it gets the crossing closer than the
  crossing has ever been. Plain per-hop net progress is not enough and the archive says so — replayed
  over those 24 recorded hops, the shuttle's gains alternate −48, +41, −49, +47, so a consecutive
  counter resets every second hop and never fires either; only the ratchet does, at hop 11. A
  shuttle is precisely a sequence whose per-hop gains cancel one hop apart, so any criterion with one
  hop of memory is blind to it. The record is not lowered by a hop that gains less than the bar, so
  small gains accumulate instead of each being re-owed; only walking backwards earns nothing. Two
  readings the shuttle was invisible without now ride on every hop line (`纪录`, `净进`) and on the
  crossing summary (`全程最近`), and the give-up message no longer says `一格没挪` ("did not move a
  single cell") about a body that
  may have walked 200 blocks.
- **A driven body now tells the `ChunkMap` it moved, so the level will spawn mobs where it is.**
  A real player's movement arrives as a packet, and `ServerGamePacketListenerImpl.handleMovePlayer`
  ends in `getChunkSource().move(player)`. A body driven by `ServerPlayerAvatar.step()` sends no
  packets, so for a body that JOINED the server (`-Dworlddriver.realPlayerBodies=true`) the chunk
  map kept the section it was PLACED at, for the whole run. Three things read that stale section
  rather than the body's position — its chunk tickets, its entity tracking, and
  `DistanceManager.hasPlayersNearby`, which is the gate `ServerChunkCache.tickChunks` puts in front
  of `NaturalSpawner.spawnForChunk`. That gate is a fixed 8-chunk window, so a body that walked more
  than ~128 blocks from where it joined walked out of the only place the level would spawn anything,
  and nothing said so: mobs kept spawning, back where it came from. Measured on the ladder's nether
  rungs — 107 monsters within 128 blocks while the body was still beside its portal, 2 after it had
  walked to a fortress 360 blocks away, and 0 for 7200 ticks in a warped forest, a biome whose
  monster list is endermen and nothing else. `step()` now calls `move` for a body that is in
  `ServerLevel.players()`; the guard is load-bearing, not defensive, because `ChunkMap.move` ends in
  `DistanceManager.removePlayer`, which dereferences the `playersPerChunk` entry for the section
  being left and a never-placed body has none. A/B on one rehearsal of the `ENDER_PEARL` rung, same
  seed and same start: `ChunkMap 认为这一格近旁有 0 个玩家（它记的身体在区块 [0,0]，差 15 区块）`
  became `1 个玩家（差 0 区块）`, and the monsters within 128 blocks of the body went from 66 —
  spawned in the sliver where the stale window still overlapped the live 128-block disc — to a
  saturated 106–109. **Backtested, not live**: the rung this was for has not once executed under it
  on a real ladder, and the two ladder runs that carried it stopped at rungs 11 and 12 on older
  walking failures. Those two stops were chased rather than assumed, and neither is this change's:
  every rung of both runs ran at 20.00 ticks/s including the two that failed, which is not what a
  chunk-churn cost looks like; the body joins at chunk (3,3) — logged, not assumed — and rungs 2–12
  never work further than 5 chunks from the spawn chunk, so their whole working set sits inside both
  the old spawn-pinned ticket bubble and the new body-following one, and the loaded/ticking state of
  every cell they touch is identical either way; and rung 12 re-run alone as `-Prehearse=PORTAL_LIT`
  under this change is a row-for-row match with the archived pre-change control
  (`frame.cast=10/10`, `portal.cells=6/6`, ten `recover*.result=CONSUME`). See `TODO.md`.

### Changed
- **The enderman rung walks at a warped forest's INTERIOR, not at its nearest edge.** It used to ask
  `findClosestBiome3d`, which by construction returns a cell on the biome's boundary, and walk there
  with an 8-block tolerance — so "walked to it" and "standing in it" were never the same claim. The
  run that carried it out arrived and reported `warped.arrivedBiome = minecraft:nether_wastes（停在
  130, 41, -229）` against a sample point at `136, 41, -233`. What replaces it is the quantity vanilla
  actually consults: a spawn attempt picks a random cell in a chunk with its y drawn uniformly from
  the floor to the surface (`NaturalSpawner.getRandomPosWithin`) and reads the biome AT THAT CELL to
  choose the mob list, so the deciding number is not which biome is under the boots but what share of
  the spawnable VOLUME nearby is warped forest — a biome whose monster list is endermen and nothing
  else, against `nether_wastes` where an enderman is weight 1 against a zombified piglin's 100. A new
  `WarpedGrid` samples that share off `getUncachedNoiseBiome` (no chunk loads; a 432-block survey
  measured 9 ms) on a 16-block grid, eight heights per column, and the walk aims at the column where
  the share within the hunt's own 48-block radius is highest. Both shares are then printed from
  wherever the body ends up — 48 blocks because that is what the hunt can see, 128 because that is the
  window whose biomes decide who fills the level's shared 70-monster cap. Measured at seed 5471 from
  the nether entry at `8, 41, 7`: the nearest warped column is 272 blocks out, and the densest is at
  `168, ?, -281`, 329 blocks out, where the 48-block share is **100%** against **0%** where the body
  stands. **Backtested, not live**: no run has yet stood in that forest — the crossing to it fell into
  lava on its first hop, which is the crossing's own long-standing account and not this change's.
- **The survey radius is 384 rather than 256, because 256 could not see this seed's only forest.**
  The 256-block square around the nether entry contains no warped column at all; the nearest is at
  272. At the old radius this rung could only ever report "hunt where you stand", which is what every
  run of it did. `MAX_HOPS × NETHER_HOP` is 1152 blocks of reach and the crossing has been watched
  carry a body 272 blocks to that forest once, so the binding constraint was the survey, not the legs.

- **A survey that found nothing worth walking to no longer reports finding nothing.** The first
  version of the row above printed "not one warped column was sampled within 256" whenever no column
  QUALIFIED as a target — and the first run carrying it printed exactly that over a survey that had
  sampled this seed's warped forest, 272 blocks out at the rim, outside the candidate margin. Those
  are different worlds with opposite next moves (widen the radius / change the plan), and the row
  could not tell them apart. The grid now samples `candidateRadius + neighbourhoodRadius` and ranks
  only the inner region, so no candidate is scored on a truncated neighbourhood and none is silently
  excluded; the miss reports how far the nearest sampled warped column actually was.

### Fixed
- **The nether census named the wrong bound for its own blind spot.** It claimed the 128-block count
  was limited by the rung's 4-chunk pin (`= 64 格`, sixty-four blocks). That pin is a FLOOR, not a
  limit: a body that
  joined the server also holds its view-distance tickets, and the same run whose census quoted a
  64-block horizon counted 106 monsters inside 128. A reader who believed the row would have gone
  looking for a truncated count instead of a full one. It now asks whether the chunk on the census's
  own rim is loaded and prints the answer — measured `装着` on the run that followed.

### Added
- **A census of zero now says WHICH spawn gate is shut.** `JourneyNetherRungs.spawnGate`, appended
  to every `census(...)` the two nether rungs print, asks `ServerChunkCache.tickChunks`'s own three
  conditions in its order: `level.isNaturalSpawningAllowed(chunk)` (the chunk is entity-ticking),
  `chunkMap.getPlayersCloseForSpawning(chunk)` (the public twin of `anyPlayerCloseEnoughForSpawning`),
  and the category cap with its arithmetic spelled out (`70 × spawnableChunks / 289`). Beside the
  second it prints the chunk the `ChunkMap` has on file for the body against the chunk the body is
  standing in, because that drift is the only one of the three inputs a WALK can break by itself.
  Before it, `enderman.found=0/6` was the one sentence four different worlds printed — nothing
  spawns, the wrong biome, the cap is full elsewhere, they spawned outside the search radius — and
  the biome row beside it could only speak for one of them. The first run carrying it separated
  them in one line.
- **A fall now says what the body was standing on when it left the ground.** `JourneyFlight` records,
  for the tick before each fall, the sole's actual contact area with solid ground (enumerated the way
  vanilla's collision does — outward by 1e-7, not the old footprint's inward 1e-4, which discards
  exactly the sliver a body walking off a ledge is held by), vanilla's own "is there anything within
  0.0784 below me" question asked again, the vertical velocity that separates a JUMP from a walk-off,
  a 5×5 map of the support row marking which open cells end in lava, and the walker's lethal-edge
  predicate recomputed off the level. Three rounds of this crossing had each guessed at one of those;
  the first run carrying it split four falls into three different mechanisms in one reading.
- **`BotState.ProcessSlot.driveTag` / `jumpTag`.** `Walker` already kept both as telemetry and nothing
  outside it could read them — the journey's crossing runs its own `IntentProcess` walker, not the
  driver's. `driveTag` is null when a tick returned early from `tickInner`, which is what separates
  "the edge guard said no" from "the edge guard never ran"; one nether fall was measured to be the
  second, while the crossing was digging its way along.
- **A walk now says WHICH CELL it is steering at, not only how far along the plan it is.**
  `BotState.ProcessSlot` gained `pathNode` / `pathMove` beside `pathLen` / `pathStep`, published by
  `IntentProcess` from the same tick, and `Walker.pathMove()` names the edge that enters the node
  (`walk`, `stepDown`, `fall4`, `parkour3`, …). Every earlier reading of a body that left the ground
  was about the cell under its FEET, and two opposite failures write identical feet: a next node
  genuinely across a gap (the planner is at fault) and a fine node the body slid past (the executor
  is). The journey's `JourneyFlight` snapshots it at the launch tick — not at the landing tick, which
  is a different plan — and it named the nether crossing's killer on the first run that carried it:
  `计划下一格 16, 53, 22[parkour3] … 距身体 2.90 格` followed by `落进岩浆 14, 29, 23，坠 24 格`.
  Deliberately not in `snapshot()`: it is a debugging reading for in-process consumers, and every
  `mc.bot.status` poll ships every slot to an LLM client.
- **`JourneyFlight` counts the ticks a leg had no plan at all.** The reading that separates "the
  nether is hard terrain" from "the walker never answered": the crossing's second and third attempts
  spent `1203/1582` and `1203/1203` ticks with nothing to steer at, and the server log carries 2402
  `search-begin` lines from the single cell `66,43,67` — one full A* budget per tick for two minutes.
  Nothing in the old evidence could distinguish that from a slow walk.

### Changed
- **A `PORTAL_LIT` rehearsal hands the bucket over EMPTY, like a climb's.** It used to hand the water
  already in it, reasoning that rung 12's walk to water re-tests a rung-10 capability at rung 12's
  expense. That is sound about cost and wrong about fidelity: the climb fills its own bucket here
  (`waterFill.hand = minecraft:bucket`, `waterFill.result = CONSUME`), and **where that trip leaves
  the body is what decides where it is standing when the carve begins** — the exact quantity under
  investigation, since the rehearsal's carve fails with the body up on the surface while the climb's
  on identical geometry carved 67/67. A staging shortcut may skip a walk; it may not skip a walk that
  decides the thing being measured. Measured: the fill itself works (`water_bucket = 1`,
  `waterFill.cellAfter = air`) and the trip does move the return point — `lava.arrivedDistance` went
  from 1 to 4 — which is the confirmation that this variable was worth aligning. That same run was
  then **blocked upstream and measured nothing about the carve**: from four blocks out the body could
  not reach the pinned column within `MAX_WALK_ATTEMPTS` (`站不到可下挖的柱子上：想去 -8,19，停在
  -13, 66, 21`), because `-PshaftColumn` deliberately refuses to adopt any other column. The two
  staging levers now interact, and that is the next thing to resolve; a rehearsal that stops there has
  learnt nothing about digging and must not be read as if it had.
- **A `PORTAL_LIT` rehearsal hands over the climb's measured cobblestone, not a convenient stack.**
  It was 64 because a stack is easy to type; the real ladder of 2026-08-16 reached this rung holding
  **111** (`cobblestone.before = 111`). The gap matters because a rehearsal stages the preconditions
  while a climb arrives carrying eleven rungs of residue, and inventory is the commonest thing left
  out of that sentence — this repo has already been fooled by it once, when a rehearsal carried
  cobblestone and a climb carried dirt, `tidyTheAlcove` matched only `Blocks.COBBLESTONE`, and the dig
  sealed its own foothold. `rehearsal.gave` now prints the figure alongside the climb's row it was
  matched to, and names the two differences that remain deliberate (the bucket is handed over full;
  there are two pickaxes) rather than leaving them to be rediscovered. **Measured on the change
  itself, with the shaft column pinned to the climb's own `-8,19` so the geometry is identical: it
  makes no difference to the failure under investigation** — `forge.carved = 66/67`, the same stuck
  cell `2,62,17`, the same `cell.0` unopened, the same 8055 ticks, on both 64 and 111. So the
  cobblestone is exonerated; recorded because an exoneration nobody wrote down gets re-tested.

### Fixed
- **A rehearsal can pin the shaft COLUMN, which is what reproduces a ladder's mould.** Staging a side
  can turn a mould but cannot reproduce one, and the reason is arithmetic: the climb of 2026-08-16 cut
  its `east` mould from the column `-8,19`, which is `dx=+1, dz=0` from the pool — **r=1** — while
  `pickDigColumn` rings outward from **r=2**. The column a ladder actually used is one that search can
  never propose; the climb reached it by `stepOntoDiggableColumn` adopting whatever it was standing on
  after `walkToColumn(lava)` stopped one block out (`lava.arrivedDistance = 1`). Asking for the east
  side instead returns `-7,17`, the nearest east column on the r≥2 ring, and a geometry the ladder
  never visits. `-PshaftColumn=x,z` pins it: `pickDigColumn` is bypassed and the adopt short-circuit
  accepts only that column. Verified — `-PshaftColumn=-8,19` reproduces the climb's mould to the
  block: same pool (`lavaLake -9,63,19`, 72 sources), `forge.away = east`,
  `forge.face = 4,56,19 朝 east`. That geometry had until now appeared only by luck, roughly one climb
  in three, twenty-seven minutes a draw.

  This also corrects a wrong inference recorded here earlier: the climb's `east` mould did **not**
  come from a second pool. The disproof was in the same evidence map, one line from the reading that
  prompted it — both runs name `lavaLake -9, 63, 19（勘测到 72 格源块）`.
- **A rehearsal's staged forge orientation now actually turns the mould.** `-PforgeAway=<side>`
  stood the body on that side of the lava lake and its evidence row promised
  「楼梯与模腔都会朝这边」. It could not keep that promise, and four directed rehearsals on
  2026-08-16 disproved it four times for four: `east`, `south`, `west` and `north` staged four
  different `rehearsal.stand` values and every one of them came back
  `shaft.standingOn = -9,21` with `forge.away = south`. The reason is structural — rung 12 opens with
  `walkToColumn(lava)`, which discards the staged stand, and `JourneyTerrain.pickDigColumn` then rings
  outward from the pool in a fixed scan order and returns the first qualifying column, which for a
  given pool is the same column every run. (The real ladder's mould varies only because rung 11 spends
  a pool, so rung 12 gets a different one.) So the side is now applied where the orientation is
  actually decided: `pickDigColumn` takes an optional preferred side, keeps only columns whose
  `awayFrom` matches — the rung's own rule, not a second copy of it — and falls through to the
  unrestricted scan, counting why, when that side offers none. A null preference iterates exactly as
  before, and the ladder's own `recon` clears the static, so a climb is unaffected by construction
  rather than by which gradle task ran. This is what makes "one directed six-minute run per
  orientation" a real substitute for "climb the ladder ten times and hope"; without it the lever had
  been staging nothing but the walk to the pool since it was written.

### Changed
- **The portal rung's water recover now requires the row its column was verified for, not merely
  "high enough".** `raiseColumn` verifies a scoop column by putting the eye at exactly `wantY`
  (`scoopSeesFrom`'s eye is `foot.getY() + eyeHeight`, and `foot` is on that row), but the walk to
  that column is a `Goal.XZ`, which has no opinion about the row at all — and `JourneyRamp.buildTo`
  then returned immediately on `here.getY() >= landing.getY()`. So a walk that delivered the body one
  row high skipped the flight entirely, the landing never got its floor, and the scoop fired a line
  nobody had checked. Measured on the real ladder of 2026-08-16, cell six of an `east` mould:
  `recover6.rise.raiseTo.arrivedDistance = 0` (the column was hit exactly),
  `recover6.rise.raisedY = 59/58`, and **no `.ramp.*` row exists in that run at all**. From one row
  up, the line into the water at `4,59,19` enters the frame cell `4,60,19`; `JourneyFill` rightly
  refuses to break a frame, so the run reported `frameStuck` and the frame took the blame for a row
  the body should not have been on. The landing was free and merely floorless — `standToFill` vetoed
  13 candidates as `脚下不实心` against 17 as `落脚格被占` — which is exactly the work the flight
  exists to do. `buildTo` gains an `exactRow` flag: pours keep `>=` (a pour aims at a backing and is
  genuinely served from any row high enough), scoops require equality. `raisedY` now names which side
  of the row it ended on, because one row high and one row low read alike and want opposite repairs.
  **No widening of the frame rule**, deliberately: this rung has three times shown that tolerating an
  upstream error just moves the failure. **`compiled`, plus one `-Prehearse=PORTAL_LIT` with no
  regression on a `south` mould (10/10 cast, 6/6 cells, ten `recover*` CONSUME)** — that rehearsal's
  two `.rise` rows were both the *too low* kind, so the new branch has not yet executed anywhere, and
  `east` moulds are drawn at random.

  **Now `backtested`, and the honest reading is that the branch runs and does not yet do what it
  claims.** The rehearsal of 2026-08-17 reproduced the climb's `east` mould and reached cell six, so
  the branch executed for the first time: `recover6.rise = … 高度已经够了 —— 差的是柱`,
  `recover6.rise.raiseTo.arrivedDistance = 0`, and the flight the old `>=` skipped now exists —
  `recover6.rise.ramp.flight = 2 级：3, 56, 20 → 3, 57, 19`, `ramp.laid = 2/2 级垫好了`. But
  `ramp.rampedY = 59/58` and `raisedY = 59/58（停在 3,20，指定柱 3,19，不是同一柱 … 比要站的排高
  1 排）`: the ramp built its steps and the body still ended one row high and one column over, so the
  scoop was NOT fired from the row its column was verified for. What saved the cell is the fill's own
  re-choice — `recover6.fromHere = 3, 59, 20 已经看得见源块 4, 59, 19（够得着）` → `CONSUME` — which
  is the third time on record that `raiseColumn`'s answer is a hint rather than a contract. So of the
  five things this change was to be judged on, four hold (`.ramp.*` present, ten `recover*` CONSUME,
  `frame.cast = 10/10`, `portal.cells = 6/6`) and the fifth — the raise landing on the verified row —
  does not. The rung is green over it, which is why it is written down.
- **The portal rung's water recover no longer accepts a height as an answer about a sightline.**
  `riseToTakeItBack` held two gates: the `SOURCE_ONLY` clip the bucket runs, and
  `if (here.getY() >= wantY) return;`. The second is what lost the real ladder of 2026-08-16 on its
  sixth cell — and the archived results file dates it without another run, because both gates were
  silent and only one of them can have fired. `recover0..5` each printed `.fromHere`, the row
  `JourneyFill.fillFrom` prints when the identical clip finds a source in reach; `recover6` printed
  `.spot` instead, the not-in-reach branch, from a call made in the same tick through `then.run()`
  with nothing in between that could move the body. So the clip had already answered *null* and the
  raise was skipped on height alone; no `.rise` row exists anywhere in that run. What the height gate
  could not see is that the body was in the wrong COLUMN: cell six casts `4,59,18` and its water sits
  beside it at `4,59,19`, the pour left the body at `3,58,18` — `wantY` exactly, one column north —
  and from there the line is a diagonal that has to squeeze past the cell the cast had just turned to
  obsidian (`recover6.aimsAt = 4,59,18 Block{minecraft:obsidian} 源块=false（想瞄 4,59,19）`, with
  `standToFill` refuting that same cell from its centre as `射线停在 Block{minecraft:obsidian}=1`).
  The raise now runs for its column whether or not the row is already right, and `.rise` names which
  of the two states it is in rather than describing only the shorter one.

  **Backtested on 2026-08-16, and the verdict is: the branch executes and is not enough to save an
  `east` mould.** Every earlier run drew the `-9,56,38 朝 south` geometry, which does not produce the
  wrong-column state at all, so this branch had never once run. The ladder of 2026-08-16 drew
  `forge.face = 4,56,19 朝 east` and it did: `recover6.rise = 3,58,18 看不见 4,59,19 里的水（脚在
  y=58，要站的排 y=58，高度已经够了 —— 差的是柱）`, followed by `recover6.rise.raisedY = 59/58（停在
  3,19，指定柱 3,19，同一柱）` — it moved to the right column and rose. The cell was still not
  collected, on a **new** cause the height gate had been hiding: from the right column the body now
  stands one row too HIGH, eyes at `y=61.29` looking down at `pitch=65.78` into water at `y=59`, and
  the frame cell `4,60,19` (dirt) sits on that line — `recover6.frameOnLine.3`, and the frame is not
  allowed to be broken, so `recover6.frameStuck.3 = 门框挡着 4,59,19，而且没有别的落脚点看得见它`.
  So `east` moulds have now lost the portal rung on both sides of this change. Not `live`.
- **A body grounded on almost nothing beside a lethal drop is now pinned, whatever branch actuated
  the tick.** New `Walker.footingGuard`, in the single-exit wrapper beside `strideFloorGuard`: sole on
  solid under `FOOTING_MIN` (0.18 of 0.36) plus a lethal drop in the eight neighbours holds vanilla
  sneak, cancels the jump and drops sprint. The lethal-edge gate in the drive could not do this job
  for two measured reasons — it probes only FORWARD (on the tick before an eleven-block drop into
  lava, `gapAhead` was false because the cell toward the waypoint was netherrack, `offCentre` was
  0.17, and the sole was on 0.0000 of 0.36), and it lives in the drive tail that dozens of branches
  return before reaching. Planned descents are exempt, and that is not a nicety: without it the suite
  reported `wd.descent` crouch-deadlocked, `wd.bridgeDescend` wedged and `wd.descentYaw` thrashing to
  2463°, all in one run.
- **The nether rungs price the diagonal ascent out of their routes.** `pathfinderDiagAscendPenalty` is
  set to 100 for the two nether rungs (restored by `generousPathfinding`'s pin, so the six gates never
  see it). A `diagUp` launches ACROSS the open corner between two shelves and its cost says nothing
  about what is under that corner; unlike a cardinal `stepUp` it has no alignment gate before it
  jumps. Measured: the crossing's reproducing fall was a `diagUp` jump from a cell holding 0.118 of
  one sole, with sneak already held. A price and not a ban — where the diagonal is the only way up it
  is still legal, merely dear.
- **The blaze rung stops counting corpses.** `blazesNear` filters `isAlive`. A killed mob stays in the
  world for its twenty-tick death animation, so every round after the first was handed the previous
  round's corpse and booked a kill in 0 ticks: one run reported `blaze.killed=8 只` with
  `rods.perKill=0,0,0,0,0,0,0,0` beside it, against a single real 54-tick fight. Eight kills and no
  drops reads as the `killed_by_player` gate; one kill and no drops is a blaze's ordinary 50/50.
  Re-measured with the filter in: seven fights of 52–57 ticks each — no more 0-tick ones — and two
  rods off seven kills, so that gate was never the problem.
- **The nether crossing walks in bounded hops instead of aiming at one distant goal.** A 397-block
  `Goal.XZ` is not a question this pathfinder answers; three attempts at it walked 15, 69 and 0
  blocks. The retry that was supposed to catch that measured the whole ATTEMPT — attempt 2 moved 69
  blocks and then stood still for 1203 ticks, so it passed the "did it move" test and attempt 3
  re-asked the identical question from the identical cell. A hop is short enough that "did this hop
  move" is the same question, and a wedged hop changes the question rather than repeating it: half
  the reach first, then 60° off the straight line. Measured on the same seed and start: 3072 ticks
  for ~110 blocks with a 2400-search wedge, against 1029 ticks for 103 blocks with `无计划` ticks of
  3, 2 and 12. Rung 15's walk to a warped forest is the same crossing and takes the same route.
- **The nether crossing does not leap.** Its hops carry a `CapabilityProfile` forbidding
  `Capability.PARKOUR`. A leap's cost does not include what is under the gap: over rock a missed
  `parkour3` costs a few hearts, over a lava chasm it costs the run, and the stride floor-guard is
  explicitly disarmed on a parkour tick because a leap's landing is supposed to be the plan.
  Measured — the crossing died fifteen blocks in on a `parkour3` whose landing cell was real ground.
  Bridging is untouched (`BridgePlace` is not a `PARKOUR` move and the rung arrives with 128 blocks),
  and the scope is the crossing only: an approach to a spawner three blocks away has no chasm to leap.
  **Not the general fix for a fall, and the record says so**: the run after it fell again on a plain
  `walk` edge to a cell 0.97 blocks away standing on netherrack. What all four measured falls share
  is not the move — it is `上一 tick 就已经没有支撑格了 … onGround 却还报 true`.
- **A pour now decides its aim with the ray that will fire it, and decides it after the settle it
  fires from.** Two separate splits between prediction and execution, both closed:

  `aimThatLandsIn` used to answer with a segment clip (`eye → block centre`, in doubles) while the
  bucket fires a ray re-derived from the float yaw/pitch `aimAtBlock` stored. Nominally the same
  line; not bit-for-bit. It now stores the angle and re-checks with the same `aimedAt` the `.picks`
  gate runs, tries the next candidate when they disagree, and records `.aimForked.N` when they do.

  And `placeFluid` aimed, then settled two ticks, then read `.picks` — the order `JourneyFill.scoop`
  was fixed out of on 2026-08-16 and the pour never was. Measured, single-bucket rehearsal
  2026-08-17 cell ten: `cast9.fromHere.3 = -9,57,36 就地瞄 -10,60,39，流体会落进 -10,60,38` and then
  `cast9.picks.3 = …身体 -9,56,36` — a whole block of eye height between the decision and the shot.
  Same geometry A/B: the run before poured nine cells and died on the tenth's ray gate; the run after
  poured **all ten** (`frame.cast=9/10（浇成过 10 格，浇成之后又丢了 1 格）`).
- **A pinned climb adopts the column it can actually reach, instead of stopping.** The refusal was
  audited before it was changed, and it prevented nothing on record: the pour's own `.picks` gate —
  "do not spend the bucket unless this ray lands in the target" — predates it by three days, so no
  bucket was ever spent from a drifted column; `raisedY` and `endedIn` already report the column, so
  the misdescribing row it was written against is impossible either way; and the guard that keeps a
  tower out of the mould is the unconditional drift correction, not the pin. What it did cost is
  measured: with the climbs finally tagged apart, one rung's six climbs read `3/3, 1/1, 2/2, 2/3,
  3/3` unpinned against `-1/2` pinned — the pinned one ended a block **below** where it started,
  because the correction descends into the column's only foothold and the refusal then forbids the
  tower that would have paid it back. Reproduced on the real ladder the same day
  (`recover8.rise#8.gained=-1/2`). An adopted column is now recorded as `driftKeptPinned`. The one
  refusal kept at the time was the column-blind `Goal.YLevel` fallback — see the next entry for the
  measurement that took that one too.
- **A pinned climb takes the walker fallback as well, without digging.** Keeping that last refusal
  rested on "it costs nothing to a climb that has a tower", and this rung's raise is the one climb in
  the ladder with no tower to fall back on: the recover runs while the cast's own source is still in
  the frame, so the alcove floor is flowing water and `TowerProcess`'s READY phase never sees
  `onGround`. Measured, single-bucket rehearsal, cell nine: `recover8.rise#3.climb.10.afloat =
  -11,56,36 …脚下 0 格内有实底（-11,55,36 granite），水深 1 格，身体 y=56.00`, then `pinnedShort`,
  then `gained=0/4` — and the rung died in the fill that followed
  (`recover8.frameStuck.3 = 门框挡着 -9,61,38，而且没有别的落脚点看得见它`). The **unpinned** lifts of
  the same run hit the identical puddle at the identical cell and got out of it on this very
  fallback (`cast6.lift#6` / `cast8.lift#7`: `afloat` → `walkerFallback=true` → `toY=58`,
  `gained` 2/2 and 2/3), so the fallback is not a worse way up here, it is the only one that works in
  water. By the time the refusal fires there is also no column left to defend: the correction has
  already adopted twice (`endedIn=-11,36（就是那一柱）` against an aim computed for `-9,36`).
  The fallback carries `NoBreak`, for the same reason the recover's fill leg does — the only thing
  tall enough to be in a walker's way down there is the frame the rung is building. Same geometry
  A/B on one bucket: before, `recover8.rise gained=0/4` and `装不到 minecraft:water_bucket`; after,
  `pinnedFallback=true`, `gained=4/4`, `recover8.result=CONSUME`, `frame.cast=10/10（丢了 0 格）`,
  `portal.cells=6/6`, three rehearsals out of three.

  On the real ladder, with no staging at all (`staging.calls=0`), that carried rung 12 to PASS and
  the body walked through its own portal: **the climb reached rung 13 (NETHER) for the first time**,
  which is what finally put rung 14 on the clock. It is not yet reliable — rung 12 is 1 of 2 on the
  ladder, and the run that failed did so in a cell whose lift never went near this code
  (`cast6.lift#5.climb.1.stalled = stuck (no Y gain in 60t — out of blocks?)` on dry ground,
  `onGround=true`, holding 124 cobblestone, with no `pinnedFallback` or `afloat` row anywhere in the
  run). See `TODO.md` for that one and for where the nether walk stops.
- **The water recover's walk may no longer mine.** Its source sits inside the frame the rung is
  building, so from floor level the only thing between the eye and it is the frame — and that walk
  ran with `allowBreak` on. Measured: `recover8.spot = 没找到能看见源块的落脚点，退回
  Near(-9,61,38,2)` and then `frame.lost.1 = -9,60,38 浇成黑曜石之后又没了：现在是 water，丢在
  「recover8 从 -9,61,38 收水」这一步里；身体 -9,59,38 距 1.0 格` — the body standing directly under
  the cell it had just broken, on a run where every one of the ten cells had cast. The lava fetch
  keeps its digging: it crosses open ground to a lake nowhere near the mould.

### Added
- **A climb that gives up afloat now says why it never landed.** `HoldStill` releases the inputs and
  nothing else, so gravity keeps running and eight sixty-tick legs are ample for a body to sink —
  which means「浮在水里，8 次都没落地」fitted three different worlds (no floor under the feet, water
  deep enough to buoy the body, or a body that is resting while `onGround` reads false) and could not
  pick between them. The row now carries the first solid floor under the feet, how deep the fluid
  reaches above it, and the body's sub-cell `y`. Its first run answered the question outright:
  `脚下 0 格内有实底（-11,55,36 granite），水深 1 格，身体 y=56.00，头 air 脚 water` — standing on
  rock, integer `y`, one block of water, and `onGround()` still false. The eight retries were eight
  retries against a condition that never changes.
- **Every climb records under its caller's name, and every pour approach under its own number.** The
  climb rows were bare `climb.<course>.*` / `exit.*` keys and one casting cell runs three climbs, so
  a ten-cell rung kept one `climb.0.driftInto` out of a dozen — and duly printed a self-contradicting
  pair from two different climbs. The pour had the same defect one level up: `.fromHere` from
  approach three sat beside `.stand` and `.picks` from approach one, which reads as "the
  short-circuit fired and the walk happened anyway". Keys are now `<caller>#<n>.climb.<course>.*` and
  `<tag>.<approach>`. The ordinal is not redundant with the caller — `liftInPlace` climbs twice under
  one tag.
- **A rehearsal can now flood a shaft on purpose, and rung 11 can be rehearsed at all.**
  `-Prehearse=OBSIDIAN` stages the rung's own starting conditions (an empty bucket, two stone
  pickaxes, the body a few blocks from the lava column at the surface — `JourneyRoute.firstLava` is
  already baked, so no survey is paid for), and `-PwetShaft=true` floods a lens around the descent
  once it is four blocks down. Same two locks as `breakAStair`: off unless asked for, refused when
  no rung is being rehearsed, and counted into `JourneyLedger.staged`.

  It exists because the failure it reproduces is random. The obsidian rung's descent floods on some
  climbs and not others — the same seed and the same column `-4,56` read `below=dirt` on one ladder
  run and `below=water` on the next — so a remedy for it could only be verified by being unlucky, at
  twenty-five minutes a try.

  **Sizing the lens is itself the finding.** Three cells in one column did nothing; three wide and
  four deep did nothing either. A body in water SINKS, and the descent's settle is 60 ticks, which
  is long enough to fall nine blocks: with a four-deep pocket the run recorded `shaft.4 = -4,59,56`
  and then `shaft.5 = -4,50,56 below=-4,49,56 stone` — the body crossed the whole pocket inside one
  leg and came to rest on its dry floor, so the pass that followed saw a solid support and the
  guard's first condition was never met. Twenty deep is what holds the body in the state the guard
  is written for, and it is also why the natural failure is random: the same race, decided by where
  the groundwater's floor happens to sit.
- **Rung 12 re-reads its frame after every step that can move a block, so a cell that stops being
  obsidian names the instruction that took it.** The rehearsal of 2026-08-15 recorded `CONSUME` for
  all ten casts and not one `cast.missed.*` — every cell WAS obsidian at the instant it was poured —
  and then finished `frame.cast=6/10`. Four cells disappeared *after* being cast, and the only
  reading that existed was the final count, which can date a loss to "somewhere in ten round trips"
  and no closer. Only one of the four had left any trace at all.

  `auditFrame` checks every cell already cast after each of the two reopens, the tidy, the water
  pour, the climb up, the load, the climb down, the pre-pour reopen, the recover and the drain, and
  reports the first loss ONCE as `frame.lost.N` — naming the step it vanished inside, the last step
  it was still whole after, and where the body was standing with what in its hand. `frame.cast`
  now carries both numbers (`10/10（浇成过 10 格，浇成之后又丢了 0 格）`), because "four are
  missing" and "four never cast" want opposite work.

  It named a mechanism on its first reproduction, a single-bucket rehearsal that cast all ten and
  finished 9/10:

  ```
  frame.lost.1 = -9,60,38 浇成黑曜石之后又没了：现在是 air，丢在「wet.9 挖开水位格 -10,61,38」
                 这一步里（上一次它还在，是「cell.9 挖开门框格 -10,60,38」之后）；
                 身体 -10,57,38 距 3.2 格，手上 minecraft:cobblestone；已浇 9 格，现存 8 格
  ```

  The step that lost it is a dig of the NOTCH, the cell it cost is the top-left ring cell two rows
  below it, and `-10,57,38` is not a corridor cell at all — it is an interior cell of the portal's
  own doorway.

### Fixed
- **Rung 12 builds a staircase inside its own mould, and the real ladder lit its first portal.**
  The alcove is a box cut out of rock, so every cell above its bottom row has air underneath, and
  three separate places in the rung had been saying so about the same geometry —
  `standBehind`'s `.noStand`, the pour's stand search and the fill's — all ending in
  「垫不了：… 撑不住 —— 一块砖会悬空」. One brick reaches the frame's bottom three rows and nothing
  above them.

  The tool that already existed for gaining height does not work here. Measured twice, verbatim, on
  two real ladder runs, with the body on dry land, standing, holding the blocks:

  ```
  cast6.lift#7.climb.1        = -9,57,36 above=air onGround=true water=false
  cast6.lift#7.climb.1.stalled= stuck (no Y gain in 60t — out of blocks?)
  cast6.lift#7.climb.1.stock  = minecraft:cobblestone ×130
  cast6.lift#7.gained         = 1/2 block(s)
  ```

  Sixty ticks, six jump-and-place cycles, stock unmoved. The one course that run did gain was the
  one the body spent IN WATER, where buoyancy lifts a body whether or not a block goes under it —
  which is also why the single-bucket rehearsal had been passing 10/10 over this the whole time: its
  alcove floods a cast earlier and the body floats a row higher than the ladder's does.

  So `JourneyRamp` plans a flight down from the landing over the corridor's own floor plan, lays each
  step by hand through `useItemOn` (the call `JourneyStairs.placeInto` already uses, measured working
  in this alcove), reads every placement back off the world, and the body WALKS up ordinary +1 steps
  — no jump, nothing that needs `onGround` to be trustworthy on this body. Every cell is checked
  before a block is spent: inside the corridor, feet and head clear, a solid face to click against
  (the descent flight cuts a notch through the back wall, so that is a real refusal, not a
  formality), never a cell of the descent flight, and never a fluid source — burying one loses the
  water bucket the next cell needs.

  The landing is chosen by the ray rather than by proximity. `liftInPlace` used to pillar straight up
  wherever the body was, which puts the eye in the BODY's column: the ladder of 2026-08-16 lifted in
  `x=-9` for a target in `x=-8` and the diagonal grazed the corner of the obsidian it had cast two
  rows below (`picks=-8,58,38 obsidian → 落进 -9,58,38`). It now prefers the cell one back and one
  down from the target — the only geometry that makes the backing shot horizontal — and falls back to
  `raiseColumn`. The tower is still run behind the flight, because it is what carries this rung
  through its own flood.

  `raiseColumn` additionally requires the landing to be a cell a body can occupy. It asked only
  whether the eye there would see the backing, which is true of a cell full of cobblestone, and by
  the ninth cast some of them are: the raise for the notch one row up rests its top step in exactly
  the cell the ring cell below it wants to stand in.

  `tidyTheAlcove`, `clearPourLine` and `litterAt` all skip the steps. Each exists to remove blocks
  that arrived by accident — the columns `MineProcess` pillars up — and a step is the opposite of
  that: it is the floor the next pour stands on.

  Real ladder, seed 5471: `rung.PORTAL_LIT = REACHED`, `frame.cast=10/10（丢 0 格）`,
  `portal.cells=6/6`, `journey.stagingCalls=0`. The two rehearsals that bracket it (control on the
  reverted tree, then this one) both read 10/10, so the rehearsal is not what this fixed — it never
  reproduced the failure.
- **The Nether rung walks to a portal cell it can stand in.** `nearestBlock` answers "nearest", and
  nearest is not standable: a portal block has no collision, so the floor of every cell but the
  lowest is another portal block. Which cell is nearest depends on where the previous rung left the
  body, and rung 12 now finishes three rows up on the staircase it built. Measured on the ladder run
  that first lit the portal: `portal.found=-9,58,36`, `stand.at=-9,58,35`, `stand.in=air`, then eight
  legs of「走进去」each ending in the same cell one block short — while the failure message blamed the
  teleport timer. The goal is now the bottom of the portal's column, whose floor is the frame's own
  obsidian row.
- **The shaft's「这根柱子不干燥，换一根」now actually changes columns.** It printed that sentence and
  then called `ctx.fail` for as long as it existed — a diagnostic that names a remedy nothing
  performs, which is worse than one that names nothing, because it ends the search. Two ladder runs
  died on that row before anyone checked whether anything ever swapped.

  `descendByMining` takes an `onWetColumn` callback; rung 11 wires it to climb out, ban the drowned
  column and sink the shaft somewhere else, twice at most. The ban list is needed on both halves of
  the choice: `whyNotDiggable` deliberately does not look at the MIDDLE of a column (requiring the
  whole thing dry rejected 280 candidates out of 280 around this seed's pool — that is what an
  aquifer is), so without it `pickDigColumn` rings outward from the same centre and returns the same
  column, and `stepOntoDiggableColumn` re-adopts it as「就近合格柱」.

  Rungs whose column is a surveyed constant pass no callback, and their failure message no longer
  names a swap they cannot make.

  Verified point-blank rather than by climbing (`-Prehearse=OBSIDIAN -PwetShaft=true`):

  ```
  shaft.sabotage   = -4, 59, 56 周围 3×3、y=38..60 共 207 格灌成水了
  shaft.reColumn.1 = -4, 47, 56 这一柱中段有水，身体浮起来了（脚下 water）—— 爬回 y=63 换第 2 根柱子重挖
  shaft.column     = -10,51 (岩浆柱偏 4 格)     shaft.landedY = 27     cast.cellAfter = obsidian
  ```
- **A climb's drift correction asks a question the walker can answer, and asks it more than once.**
  Three separate defects in one branch, all found in one rehearsal of rung 12's cell eight:

  1. It walked to `Goal.Block(climbColX, at.getY(), climbColZ)` — the cell level with the body,
     which is only the right cell on flat ground. The portal rung's raise pins a corridor column
     inside a HOLLOW alcove, where that cell is air over air and no route to it exists. The
     correction now aims at the highest cell in the column a body could actually stand in.
  2. That goal is a `Goal.Block`, not a `Goal.XZ`. `Goal.XZ` reports `ignoresY`, and the
     pathfinder's own contract applies its descend-tax to exactly those goals — while here
     descending IS the move.
  3. It took ONE attempt. The walker's own verdict was `end=path-consumed err=null（想去 -9,56,37，
     停在 -9,57,38）`: not "no route" but a partial path walked and reported done, which is
     `wd.serverWalkerArrivedShort` and which everywhere else in this suite is answered by asking
     again from where the body now is. Three attempts, and a leg that moved the body zero cells ends
     the retry immediately (`driftWedged`) rather than asking an identical question a third time.

  It also stops the correction breaking blocks: the casting phase runs with `allowBreak` on, and a
  reposition that mines is how a cast frame cell gets eaten (`frame.lost.1`, twice). Walking inside
  a room the rung just hollowed out needs no digging.

  The row this was hiding behind: `recover8.rise.raisedY=58/60（停在 -9,38，指定柱 -9,37）` read as
  a raise that fell short. It was a raise that **never placed a single block** — the correction
  failed on course zero and `pinnedLost` ended the climb before the tower ran once.
- **A bucket now aims from where the body is when it uses the bucket, not from where it was two
  ticks earlier.** `Avatar.aimAtBlock` stores a yaw/pitch computed from the current eye; everything
  that fires the ray — `aimedAt` for the prediction, `Item.getPlayerPOVHitResult` inside
  `BucketItem.use` — re-derives a direction from those angles and starts it at the LIVE eye. `scoop`
  aimed and THEN settled two ticks, so any fall in between left the fill firing a ray computed for
  a position the body had left, and neither reading could show it: both print a cell, and a cell is
  a metre wide.

  The order is now `settle(2) → aimAtBlock → predict → use`, all three of the last steps in one
  tick, at no extra tick cost. `topUpBuckets` was reordered the same way; the comment there
  justifying its two ticks with `pick()` was wrong — the bucket never goes through `pick()`, so an
  aim and a use in the same tick see exactly the same rotation.

  Measured as an A/B on identical geometry. The single-bucket rehearsal that had failed twice at the
  same cell reproduced its own starting state word for word — body `-10,58,35`, eye
  `-9.38/60.16/35.64`, the same 0.54-block drop over the settle — and passed:

  ```
  recover9.aimsAt = -10,61,38 Block{minecraft:water} 源块=true 液位=8；眼睛 -9.40/59.62/35.61
                    朝 yaw=1.96 pitch=-33.07；settle 这两 tick 里眼睛挪了 0.54 格（y 60.16→59.62）
  recover9.result = CONSUME
  ```

  Pitch −25.14 → −33.07 (hand-checked as −33.03; the rest is float quantisation), and the ray now
  passes over the obsidian it used to stop on. Four rehearsals on the fix — two single-bucket
  passes at `frame.cast=10/10`/`portal.cells=6/6`, one single-bucket and one four-bucket failure
  elsewhere — landed all twenty fills as `CONSUME` with no `frame.lost.*`, `frameOnLine` or
  `frameStuck` at all.

  `.aimsAt` also carries the settle drift now, so「was there anything to neutralise this run」is
  read rather than assumed.
- **Rung 12's mould digs no longer let the WALK to a cell break anything.** `ServerWorldDriver.mine`
  is a walker goal plus a swing, and the walker plans with `BotConfig.allowBreak` on for the whole
  casting phase — so a cell with no walkable approach gets one dug THROUGH the mould. `standBehind`
  only covered the case where a corridor stand exists; when it reported `.noStand` the dig ran
  anyway, and the route it then took was the one nothing was watching.

  The reopens now go through `digWithoutTunnelling`. That does not disarm the dig: `allowBreak`
  prices the WALK's breaks (`LevelWorldView.breakCost` → infinity) while the target is still broken
  by `avatar.breakHold` once navigation stops, gated only by reach and exposure. A cell with an
  approach still opens; one without now reports `.stillShut` / `dig.*` instead of quietly paying for
  itself with a cast cell.

  **Where this leaves the rung.** One four-bucket rehearsal reached `frame.cast=10/10（…又丢了 0
  格）` with `portal.cells=6/6`; three single-bucket ones are red — one on a gravel column plugging
  the corridor cell a bottom-row dig has to stand in (upstream of all of this), one at 9/10 (the
  `frame.lost.1` above, now fixed), one at `recover9` unable to fill. One run is not a pass rate.
- **Rung 12 puts the eye back on the row the water was poured from before it goes to take the water
  back.** A cast pours water into the interior/notch cell from a row that was verified for it, then
  fetches lava and pours THAT into the frame cell below — and the pour's own walk is free to drop
  the body to whatever cell has a floor, which in a hollow alcove is seven rows down. From there the
  line to the water runs straight through the obsidian that was just cast between them, which is the
  geometry the guard above now refuses to dig its way out of. `riseToTakeItBack` is the other half:
  the same `SOURCE_ONLY` clip the bucket runs is asked first, so on every cell whose recover already
  works it is a no-op and cannot perturb it.

  **It is still not running, and the reading added alongside it says why — measured, not inferred.**
  `eyeNow` prints the continuous eye on both sides of the question, and a single-bucket rehearsal
  answered it: `recover9.fromHere … 眼睛 -9.38/60.16/35.64` and, an instant later,
  `recover9.aimsAt … 眼睛 -9.40/59.62/35.61`. The eye fell 0.54 of a block between the two, so this
  is the BODY MOVING and not float quantisation (which is a 1e-5 effect). The pitch to the target
  centre is −25.09 from the earlier eye and −33.03 from the later one; the stored rotation is
  −25.14, and fired from the later eye it reaches y=60.98 at the frame plane — inside the obsidian
  the aim then reported. `60.16 − 1.62 = 58.54` is not a block floor, so the body was mid-fall when
  it was asked; the two ticks `scoop` must settle (because `pick()` traces from the previous tick's
  rotation) are the two ticks it lands in. `aimAtBlock` stores an ANGLE, not a target, so the angle
  expires the moment the body moves — the third instance of this repo's ray-timing family, and it
  means the fix is a matter of WHEN the question is asked, not which ray answers it.

  **The first version of it did nothing at all, and the reason is this repo's own fourth question
  about a diagnostic.** It raised through `standLevelWith`, whose gate is `standToPour` — so a
  question about a SCOOP was answered by whether a POUR spot exists, the gate said yes, and the run
  printed `recover8.rise = 看不见 -9,61,38 里的水` above a body that never moved (no `.raise`, no
  `.raisedY`). The raise is now `raiseTo(..., pouring=false)` and the column is verified by
  `scoopSeesFrom` (`SOURCE_ONLY`, onto the water itself) rather than by `pourLandsFrom`
  (`Fluid.NONE`, onto the backing or floor). The two disagree exactly where it matters: over a
  freshly cast cell the pour question passes and the scoop question does not.
- **Rung 12's bucket no longer answers a blocked sightline by mining the frame it is casting.** The
  clear-line branch in `JourneyFill.scoop` breaks whatever the ray stops on, and down in the alcove
  the only thing tall enough to block one is the mould itself — measured, `recover9.clearedLine.3 =
  -10,60,38 Block{minecraft:obsidian} 挡在眼睛和 -10,61,38 之间，敲掉它`. **It really did break
  it**: this body's `ServerPlayerAvatar.breakHold` goes to `Level#destroyBlock`, which has no
  tool-level gate at all (its own javadoc says this avatar "harvests obsidian with its fists"), and
  the journey never sets `faithfulBreak` — so a stone pickaxe takes obsidian here in one swing.

  Refused by COORDINATE (`isFrameCell`, the ten ring cells this rung computed itself) rather than by
  block id, which would also protect unrelated obsidian and would stop protecting a cell the moment
  something else got into it. The blocked fill answers by walking to a stand the clip verifies
  (`.stepOut`) or, when there is none, spending the attempt with its full geometry (`.frameStuck`)
  instead of recursing on an unchanged question. Observed doing exactly that:
  `recover9.frameOnLine.3 … 但它是门框格 —— 不敲` and `recover9.frameStuck.3`, with no
  `frame.lost.*` anywhere in the run — the mould survived and the failure landed on the fill, with
  its geometry, instead of silently on the count.

### Changed
- **Rung 12 climbs the staircase only when the bag has no lava left, so the ten round trips become
  `ceil(10 / buckets)`.** The pour is cheap and the commute is where the rung dies — falling into the
  pit the fill itself left in the lake, losing the way back to the stairwell mouth, water in the
  doorway. Ten cells each did their own `goUpToThePool → fillFrom → returnToTheForge`; now
  `castOpenedCell` pours straight from the bag when it can, and `loadBuckets` fills every empty
  bucket in one visit (keeping one empty, because taking the water back needs one and a pour that
  MISSED does not free the lava bucket — without that reserve the recover comes back dry and the next
  cell reports 「开浇前手上没有水桶」 for a failure one cell upstream).

  **This needed nothing to land with it.** With the one bucket the ladder's iron currently buys
  (`IRON_INGOTS_THE_KIT_COSTS = 4` = bucket 3 + flint-and-steel 1), the top-up loop stops before its
  first iteration and the rung walks the same ten trips it always walked. Measured both ways on
  rehearsals of the same rung:

  ```
  -Prehearse=PORTAL_LIT              bucket.before=0  lava0..lava9.loaded = 1 桶  →  10 趟, REACHED 10/10
  -Prehearse=PORTAL_LIT -Pbuckets=4  bucket.before=3  lava0.loaded = 3 桶（空桶只剩 1 个，留着收水）
                                     lava1.fromBag = 2 桶岩浆还在包里 —— 这一格不上楼
                                     lava2.fromBag = 1 桶岩浆还在包里 —— 这一格不上楼
                                     lava3.loaded = 3 桶  →  2 趟浇了 4 格（旧代码要 4 趟）
  ```

  The first bucket still goes through the whole of `fillFrom` and still fails the rung when it comes
  back empty; every bucket after it is attempted only when there is an empty bucket AND
  `visibleSourceNear` already has a source in view, and the first attempt that does not take ends the
  loading without a verdict. Coming home with two when three were possible costs one trip; failing
  over it would cost the run.

  The multi-bucket branch is unreachable on a real climb, so `-Pbuckets=N`
  (`JourneyRehearsal.stagedBuckets`) exists to execute it — rehearsal-only, defaulting to 1, and
  counted into `JourneyLedger.staged` like `breakAStair` and `forgeAway`. Judge it by the trip count,
  not the colour.

### Added
- **A flight recorder for the nether crossing, because every reading of it was a photograph of the
  wreckage.** Rungs 14 and 15 both die the same way and every piece of evidence either had was taken
  after the leg gave up — `fortress.around.1 = 脚下=cave_air 身处=cave_air 头顶=air`, then two
  attempts of `六面全是 lava`. Three completely different bugs print that same line: a floor that
  stopped being a floor, a body that walked off one, and a leg judged finished while the body was
  already in the air. `JourneyFlight` watches the body on every tick of a walk instead — the wait's
  predicate is the only code that runs that often — and records the transition rather than the
  outcome. Three rehearsals of rung 15 separated the three in one round:

  ```
  warped.fell.1.0 = #1 t=56 从 15,41,3 走出了支撑格（上一 tick 踩着 [15,40,3=netherrack]，
                    这一 tick 脚下是 [15,41,3=air 16,41,3=air]）→ 落进岩浆 18,30,0，坠 11 格
                    （最快一 tick 掉 1.19 格），已走 8/272 格，计划第 1/8 步
  warped.flight.1 = 收工那一刻：goalReached=false end=failed:no path (expanded=1) …泡在岩浆里
  ```

  The support block is still there — its POSITIONS are kept from the previous tick and re-read after
  the fall starts, which is what makes "removed" and "walked off" separable — and the walk's own
  verdict arrives 320 ticks later, so the lava is upstream of `expanded=1` rather than downstream of
  it. It happens 8 to 32 blocks into a 272-block leg, not at the 105 blocks a rung-14 log suggested.

  Two things it got wrong first and now does not: it read the single cell under
  `blockPosition()`, which for a 0.6-wide body is frequently not its support, and printed
  `原地离地（脚下 air）` — a line with two causes and no way to tell them apart. It now reads the
  whole bounding-box footprint. And it kept the run-up until the fall LANDED, by which time an
  eleven-block drop had rolled every pre-fall tick out of the ring; it is snapshotted at launch.

### Fixed
- **A fill asked whether the bag held a bucket, not whether THIS use had filled one.** `scoop`'s
  success test was `rig.carrying(id) >= 1`, which is the same claim as "the fill worked" only while
  the body can carry exactly one — and it could, so the two were indistinguishable and the weaker one
  shipped. Carry two and the second fill passes before it is attempted: the first bucket is already
  in the bag, so the test is true whatever `useItemInHand` did, and a fill that missed reports success
  and walks a bucket short to a pour that reports 「浇不出黑曜石」. It now measures the delta, which
  cannot be fooled at any bucket count, and the miss line says `这一次没装上（minecraft:lava_bucket
  1→1）` instead of the now-wrong 「桶里还是空的」. `scoopWater` had the same shape and got the same
  fix; there the short-circuit above it means the count was always 0, so it was correct today and
  would have stopped being correct silently.
- **`fp.fallDistance` is structurally always 0 on this body, so the guard built on it never once
  fired.** `ServerPlayer.checkFallDamage` — the override `Entity.move()` calls — is an empty method
  in 1.21.1; the accumulating one is `doCheckFallDamage`, reached only from the movement-packet path,
  and a FakePlayer has no connection. Measured three times: `最快一 tick 掉 1.14~1.19 格` against a
  `fallDistance` of `0.0` for the same fall. Two consequences, both now corrected. The nether rungs'
  `hazardBlockingARetry` refused a retry for a body "still falling" via
  `!onGround && fallDistance > 2.0f`, which is unreachable — only its lava and water branches ever
  worked, and the note claiming otherwise was wrong. And `surroundings` printed `坠=0.0` about a body
  in free fall, which is the worst kind of evidence row: one that ends an investigation with a
  confident wrong answer. Both now read the body's own vertical velocity, which survives having no
  client.
- **The staircase audit asked three of the four questions the flight is cut for, and certified a
  flight the body could not climb.** `digStairsDown` cuts THREE cells per step and its javadoc says
  why the third exists: "going back UP, the body jumps from a step to the one behind it, and a jump
  needs clearance two above the feet it starts from." The audit written later never asked about that
  cell. The ladder run of 2026-08-15 died on the very first ascent — no cast at all — with
  `走不上楼梯：停在 -9, 56, 36 … 楼梯自检：16 级都完好`, and `-9,56,36` is `stairs.bottom`: the body was
  standing exactly on the bottom step, on a flight the audit had just called perfect.

  Read out of that run's saved world, the bottom step's clearance cell `-9,58,36` holds **dirt** —
  the body's own pillar, part of a whole y=58 slab of it across the alcove mouth (`-10,58,36`,
  `-9,58,36`, `-8,58,36`, `-9,58,37` all dirt), placed while `MineProcess` reached the frame's upper
  rows. `StepUp.valid` refuses a +1 step unless `from.above(2)` is passable, and every flight leg
  walks under `NoBreak`, so `StairUpBreak` — the variant that would have broken through it — was not
  available to route around. A* therefore had no legal move upward out of the bottom step, and the
  four remaining waypoints each burned their 600-tick settle against a question with no answer.

  The audit now reads the clearance cell too, for every step except the top one (nothing is ever
  climbed FROM the top cell, and it is also the one cell of the flight the dig never cut — asking
  about it would report untouched surface rock as a broken stair). A blocked clearance is mended the
  same way a blocked head is: with the pick, at arm's length. `stairs.asCut` and every
  `<tag>.stairsBroken` now distinguish it in words — `起跳格` rather than `挡住`.

  **Measured on the next real climb.** Six ascents, every one of them ending exactly on the
  staircase's top cell — `lava0…lava5.upEnded = -9, 66, 21（楼梯顶 -9, 66, 21）` — and not one leg
  of any ascent fell short, so `upStopped` never fired. Six cells cast (`cast0…cast5.result =
  CONSUME`) against zero on the run before, with `staging.calls=0` and rungs 13–20 correctly
  BLOCKED. The rung now dies further along, on a different bug: `第 7 格没挖开就要浇：-8, 59,
  37=Block{minecraft:granite}`, with `forge.carved = 53/67 格开了，14 格没挖动`. That is the alcove
  carve, not the staircase. One run is not a rate — 6 of 10 is not "stable".

- **`N 级都完好` could not tell a dry staircase from a drowned one.** Every question the audit asks
  is `blocksMotion()`, which is false for a water block, so a flooded flight reports as perfect. In
  the same run the bottom step's foot cell was `water` — the cast's own pour at `-9,57,38` draining
  back through the corridor — while the line said `16 级都完好`. That line is the one the last three
  rounds of work on this rung quoted to rule the staircase out; it was wrong twice over on the run
  that produced it. `stairReport` now appends `N 格泡在流体里：<cells>` when any step's foot or head
  holds a fluid. Deliberately NOT a fault: a pick does not mend water, and the alcove's drainage is
  its own open item — the point is only that the sentence can no longer be read as "dry". It fired
  on the next real climb at the cell it was written for: `cast2.stairsBroken = 1/15 级坏了：-9,66,21
  脚下 -9,65,21=air；2 格泡在流体里：-9,56,34=water，-9,56,35=water`, where `-9,56,35` is that run's
  `stairs.bottom`.

### Changed
- **A flight leg now says where the body actually stopped, not just how high it got.** Both ends of
  the staircase read only the finishing height, so `走不上楼梯：停在 …` read identically whether the
  body never left the alcove or climbed four fifths of the flight and stalled. `walkTheStairs` now
  records the FIRST waypoint it did not reach, with the leg index, the cell asked for, the cell
  reached, the distance between them, and the four cells `StepUp.valid` reads about wherever it
  stopped — what holds it up, what it is standing in, its head room, and the cell it must jump
  through. Surfaces as `<tag>.upStopped` / `<tag>.returnStopped` and in both failure messages.

  It earned itself twice on its first climb, with two readings the old message would have printed
  identically. `cast2.returnStopped = 第 0/4 段：想到 -9,66,21，停在 -9,63,19，差 3.61 格 —— 脚下
  stone，身处 lava，头顶 cave_air，起跳格 -9,65,19=stone（挡着，跳不起来）` — a body submerged in
  lava under a stone ceiling, which the pillar-out recovery then rescued. `cast5.returnStopped =
  第 1/4 段：想到 -9,62,25，停在 -9,66,21，差 5.66 格 —— 脚下 cobblestone，身处 air，头顶 air，
  起跳格 -9,68,21=air` — a body standing at the stairwell mouth with all four cells clear, which is
  a different finding entirely and still open.
- The flight's audit, repair and rehearsal sabotage moved out of `JourneyPortalRung` into
  `JourneyStairs`, which put that file back under the 3000-line source budget. Mechanical move; the
  seam is that the rung cuts and walks the flight while `JourneyStairs` asks whether it is still one.
- **The dig sealed the very cell it had to stand in, and only cobblestone was ever swept up.**
  `MineProcess` reaches a frame cell above head height by pillaring, and it pillars with
  `JourneyShaft.pillarBlock` — whichever of seven spoils the body carries **most** of. Every
  rehearsal is handed `cobblestone×64`, so for thirty runs that was cobblestone and `tidyTheAlcove`
  took it away. A real climb arrives with what eleven rungs left behind: the ladder run of
  2026-08-15 arrived holding **dirt**, and the first frame cell then read
  `dig.cell.0 … canBreak=false … west=Block{minecraft:dirt}(实心)` beside
  `cell.0.noStand = … 7,56,19 被 Block{minecraft:dirt} 占着` — at floor level, in a chamber cut
  through granite, where dirt is not terrain. `7,56,19` is not in `carve.stuck`; it had been carved
  open and then filled by the rung's own pillar. Three retries re-asked the unchanged question and
  the rung died five casts' worth of wall clock later, at a pour.

  A stand now takes back the **one** cell that blocks it — feet or head, either candidate stand —
  identified against the carve's own stuck list rather than by block id, and bounded at two clears.
  Observed doing exactly that on the next rehearsal, at the cell the `noStand` rows had been naming
  for three runs: `cell.0.litter.2 = -9,57,37=Block{minecraft:cobblestone} 挖门框时自己垒进落脚格的`,
  and again at `cell.2.litter.2 = -8,56,37=Block{minecraft:gravel}` — a block no id list would have
  had on it.

  **Confirmed on a real climb.** The next ladder run took the same cell — `cell.0.litter.2 =
  -9,57,37=Block{minecraft:cobblestone}` — cast cell 0, and went on to cast **all ten**:
  `frame.cast=10/10`, `frame.obsidian=10/10`, the first time the ladder has ever filled the mould.
  Eleven rungs climbed, `staging.calls=0`, rungs 13–20 correctly BLOCKED. It died one step later, on
  the doorway, which is a different bug and is below.

  **One cell, not a sweep, and that restriction is measured.** The obvious wider fix — clear every
  corridor cell that is solid and that the carve did not leave solid — was written, and it took the
  rung from a standing 2/2 to **0/2**, twice, by the same mechanism: gravel falls into a seven-tall
  excavation and **plugs the alcove floor**, and those plugs are what the cast's water drains away
  through instead of pooling. Both failures show `tidy.0` removing `-7,56,36=gravel`,
  `-9,56,36=gravel`, `-8,57,36=gravel`, then `drain.6 = 等了 200 tick 仍有流体：-7,56,36 = water`
  where the passing runs read `drain.0…6 = 壁龛已排干`, then the body floating in it
  (`climb.4…10 = -7,56,36 onGround=false water=true`) and the top-row pours failing on their own
  flooded line. `tidyTheAlcove` stays cobblestone-only, with that measurement written beside it.

- **A pick cannot take water out of the doorway, and the doorway clear only had a pick.** A portal
  wants six empty interior cells, and the cast leaves cobblestone slag in some of them — so
  `clearTheDoorway` mines them, which is right for slag and a no-op for a fluid. The first ladder run
  ever to cast all ten cells died exactly there: `portal.slag = 2 格要清：-9,57,38=water
  -10,58,38=granite`, the granite went, six hundred ticks were swung at the water, and
  `portal.doorway = 还堵着：-9,57,38=water`. The water is not condensation — it is the alcove's own,
  arriving through the corridor cell immediately behind that doorway cell, which the same run's
  `drain.9 = 等了 200 tick 仍有流体：-9,57,37 = water` names. The rung's long-standing wet alcove
  stops being a cost here and becomes the failure.

  Three steps now, in an order where each is useless without the one before: **dam** the corridor cell
  behind an interior cell when it holds fluid (a corridor cell is this rung's own spoil heap and
  nothing downstream stands in it), **wait** 120 ticks for what is already inside to run out now that
  nothing replaces it, then **plug** any fluid that is left with a cobblestone so the existing pick
  can take it out as a block. `portal.dam` and `portal.plug.<cell>` say which step acted, and on the
  rehearsal that lit the portal afterwards they said something worth having: the **dam did not take**
  (`-10,57,37(流动)→没堵上，还是 water`, most likely the body standing in the cell it was placing
  into) and the wait plus the plug carried it anyway — `portal.plug.-10,57,38 = 流动
  minecraft:flowing_water → 塞成 cobblestone`, `portal.doorway = 六格都清干净了`,
  `portal.cells=6/6`. A three-step remedy that reports per step is why that is readable at all.

- **The drain gate named a cause its own reading disproves.** `drain.N` has ended with
  `—— 水源没被收回来` ("the source was never picked up") for months, in runs where every one of the
  ten recovers reports `CONSUME`. With the source flag in place the answer arrived on the first run
  that printed it: `drain.6` through `drain.9` all read `（流动，没源就会自己退）` — **flowing water,
  no source anywhere**. Nothing is feeding the alcove; the water is still on its way out after 200
  ticks, in a seven-tall room whose floor the tidy has just unplugged. That is a wait to lengthen or
  a floor to leave alone, and the sentence that sent readers looking for a lost bucket is gone.

- **`drain.N` printed one sentence about two different worlds.** "Waited 200 ticks and there is still
  fluid" is true of flowing water whose source was recovered and of a source that never was, and the
  two want a wait and a bucket respectively. `JourneyForge.firstFluid` now states which:
  `（源块）` or `（流动，没源就会自己退）`. Read by the drain gate, by the mould's own flood check,
  and by the doorway.

- **A tower answered a flood by standing still in it, forty times.** `ascendByTowering` settles when
  the body is not `onGround` and tries again, which is right for a stumble and unbounded for water:
  a swimming body never becomes `onGround`, so the branch recursed on itself for the whole cap and
  every course was a no-op. Measured on the portal rung: `climb.4` through `climb.39`, thirty-six
  identical readings of `-7,56,36 above=air onGround=false water=true`.

  It now spends the washed-off allowance and then says so by name rather than looping —
  `climb.9.afloat = -8,58,36 浮在水里，8 次都没落地 —— 塔要站在地上才垒得起来，爬升到此为止` — after
  which `climbOut`'s walker fallback carried the body out (`exit.walkerFallback=True`) and the run
  finished 10/10. Bounded rather than refused outright, because the allowance is the same phenomenon
  one tick earlier and already carries a measured number.

### Changed
- **Rung 15 hunts endermen where endermen are.** Its javadoc has named the warped forest as the
  densest enderman ground since the first draft, and the rung has always hunted from wherever rung 14
  stopped — a fortress, which is `nether_wastes`. It now surveys for a warped forest with
  `findClosestBiome3d` (6 ms, bounded at 256 blocks because the crossing one rung below has been
  watched fail whole at 399) and walks there. **Neither failing to find one nor failing to reach one
  is a rung failure**: endermen do spawn in `nether_wastes`, the biome only changes the rate, so both
  say so by name and hunt where the body stands.

  Two supports went in with it, and both earned their place on the first run.
  **A dry round now costs a round, not the rung** — one quiet minute used to jump straight to the
  verdict, so "six hunts" meant sixty seconds and 118 000 ticks of budget went unspent; measured,
  `enderman.found` went **0/6 → 2/6** with both found endermen killed (695 and 307 ticks).
  And **`census`** counts what is actually alive at 48 and at 128 blocks, split into endermen and
  everything else, with the pinned chunk radius printed beside it — because `enderman.found=0/6`
  is printed by three different worlds (nothing spawns; plenty spawns but endermen are rare; endermen
  exist outside the 48-block search box, and vanilla spawns 24–128) and it ends the search without
  separating them.

  **It separated them on the first run, decisively:**
  `hunt.1.dry = … 末影人 0 只在 48 格内、0 只在 128 格内；128 格内怪物共 107 只
  {zombified_piglin=62, piglin_brute=17, piglin=28}`. A hundred and seven monsters and not one
  enderman — spawning is healthy and the biome is the whole answer. The rung is still red (two kills
  against a bar of four, and both dropped nothing), and the walk that would fix it did not get
  through: `warped.around.1 = 脚下=lava 身处=lava 头顶=lava … 身体泡在岩浆里` at `14,22,3`, which is
  the same nether crossing that stops rung 14 — one upstream problem, not two bugs.

- **`forge.carved` said `完成` directly above `carve.stuck=12 格挖不动`.** Two rows written by the
  same method one line apart, one of them a caption that the excavation finished and the other a
  measurement that twelve of its cells are still rock. It now reports what it did —
  `63/67 格开了，4 格没挖动 —— 见 carve.stuck，壁龛不是完整的` — and deliberately does **not** fail:
  stuck cells are not uniformly fatal (both 10/10 rehearsals carried four, at the ceiling), and the
  cell that actually killed the ladder run had been carved perfectly and refilled afterwards.

- **`carve.stuck`'s histogram now states what its key is measured from.** The key is height above
  wherever the body finished the carve, which is not the alcove floor and is not the same place
  twice; read without that y, the ladder run's twelve stuck cells sat at "0 and 1", which reads as
  the floor and is in fact the ceiling.

### Added
- **Why the first corridor cell the carve could not open resisted.** `carve.stuck` has counted these
  for several runs and cannot say a word about the cause: a cell the body never reached, a cell it
  stood beside and ran out of budget on, and a cell walled in on all six faces all arrive as the same
  coordinate in the same list, and they want completely different work. The same three readings
  `noteCellDig` uses on the frame now go beside the first one — distance, `canBreak`, and how many of
  the six neighbours are full solid faces — and answered it on the first run that printed it, at both
  sites: `carve.firstStuck = -9,62,36=Block{minecraft:dirt}：身体 -8,59,36，距 3.2 格，canBreak=true，
  六邻实心 5/6，手上 minecraft:cobblestone`. **Not** walled in and **not** out of reach: the 240-tick
  per-cell budget ran out while the body could already have broken it.

- **Staging recipes for rungs 15 and 16, which had never executed a tick.** A rung with no recipe
  can only be reached by a fifty-minute climb that must first get past twelve rungs, so the top of
  the ladder was untestable by construction. `ENDER_PEARL` and `EYE_OF_ENDER` now share
  `crossToTheNether` with `BLAZE_ROD` — same portal arithmetic, different bag — and both ran for
  the first time within minutes of the recipe existing:

  - **16 PASSED**: `末影之眼 ×12（够一套门）` in 93 ticks. Six rods grind to twelve powder, twelve
    powder marry twelve pearls. Not one `ender_eye` is staged, because `eyeOfEnder` short-circuits
    on `already >= 1` and would have reported a pass over a craft it never ran.
  - **15 FAILED, usefully**: `身边 48.0 格内一只末影人都没有，等了也没等到`, with
    `hunt.biome=minecraft:nether_wastes`, `level.players=1`, `doMobSpawning=true`,
    `enderman.found=0/6` after 1200 ticks. The rung's own javadoc says the warped forest is the
    densest enderman ground; the rung never walks to one, it hunts from wherever it is standing.
    That is a gap in the rung, not in the recipe, and it was invisible while the rung could not
    start.

  Neither recipe stages the rung's subject: no enderman is summoned, no warped forest is searched
  for, no eye is handed over. Rungs 17–20 still have no recipe.

### Added
- **Rung 12 finishes. The body carves a mould beside the seed's lava lake, casts ten obsidian into
  it and lights the portal** — twice in a row, on the rehearsal, with the ten casts driven by one
  bucket that comes back full: `frame.cast=10/10`, `frame.obsidian=10/10`,
  `portal.doorway=六格都清干净了`, `portal.cells=6/6`,
  `light.cellAfter=Block{minecraft:nether_portal}`, `bucket.after=0 空 / 1 水`. 11 503 and 14 179
  ticks. The previous best was eight casts and nine cells opened.

  **This is a rehearsal, not a climb** — the rung's precondition is staged (`staging.calls=12`), so
  it says the rung's own work is sound and says nothing about arriving there off eleven real rungs.
  The ladder has not been run since.

  **And two passes are not a rate.** The two runs did not fail in the same places or succeed for the
  same reasons: one lost the backing behind cell eight and needed the mend below to get through
  (`cast8.backingMend … → 补回来了`), the other found that same cell still granite and never called it.
  The variance is in which cells the digging damages, and it is per-run.

### Fixed
- **A raise for a pour may not change columns.** `climbOut` pins the tower to a column and, when the
  body drifts off and cannot walk back, adopts wherever it landed — `driftKept`. That is right for an
  exit, where any column that rises is as good as another, and wrong for a pour, where the column
  **is** the geometry: move one cell sideways and the ray crosses the frame's plane somewhere else,
  so a check that `x=-10` works says nothing about `x=-8`. Measured on the tenth cell:
  `water9.raisedY=60/60` — the height reached exactly — over
  `climb.3.driftKept=-8,58,37 走不回 -9,37，改以这一柱为准`, after which the pour fired the same wrong
  ray from `-7,60,37` three approaches running, which is this file's own "a retry that changes
  nothing" arriving as a consequence rather than as a separate bug.

  Two changes, and the first is the one that matters. The raise column was arithmetic — one cell back
  along `away` — and is now **chosen by the ray**: for each corridor cell at the row below the target,
  run the clip a bucket would run from the eye a body standing there would have, and take the nearest
  that lands the fluid in the target. The body's own column is at distance zero, so a column that
  already works costs no walk at all — and on the next run it verified and was taken:
  `water9.raise = … 在 -9,37 这一柱上垒台阶 … 站上去射线落得进目标格，钉住这一柱`, against the `-10,37`
  the arithmetic would have picked and the body could not reach.

  Second, such a climb refuses to adopt: `climb.1.pinnedLost = -9,56,36 走不回指定柱 -9,37 —— 爬升
  到此为止，不改柱`. It stops, it does not loop, and it is not a failure — the pour's own ray gate
  still decides, and on that run the cell cast anyway (`cast9.result=CONSUME`) off `liftInPlace`. A
  pinned climb also skips the `Goal.YLevel` fallback, which is column-blind by construction.

  `raisedY` now reports the column beside the height, because `60/60` was a true statement about a
  body two cells out of the column its aim had been computed for, and reading the height alone is
  what made a lost raise look like a finished one.

- **A climb entered directly inherited another rung's column.** `climbColX/Z` are static and only
  `climbOut` set them, so the obsidian rung's climb-back-to-the-gallery — which calls
  `ascendByTowering` itself — reached the drift branch carrying whichever column the previous rung's
  exit had left behind, and "corrected" toward a cell nowhere near the body. That entry point now
  establishes its own column and clears the pin.

- **The digging opened the mould's own backing, and nothing re-asked.** `forge.backings=十四格背板
  都还是实心` is a one-off declaration taken right after the carve, and by the ninth cast of the
  2026-08-13 rehearsal two of the fourteen were air — `-9,59,39` and `-9,60,39`, both read out of the
  saved world, both behind the column whose frame cells are dug from a body that pillars up into the
  doorway. Every bucket in this rung is aimed at the block BEHIND the cell it fills, so an air backing
  is not a leak, it is an aim with nothing to stop it: `cast8.stand` rejected both candidates with
  `-9,60,39 不是实心的，弹不出流体`, fell back to a merely standable cell, and `cast8.picks` measured
  the ray reaching `-9,60,40` and dropping the lava into `-9,60,39` — a cell behind the frame. The
  rung's own ray gate refused to spend the bucket, which is why the run reported a pour rather than a
  wall.

  Every pour now audits the block it is about to aim at and rebuilds it out of the cobblestone the
  body carries, at arm's length or not at all (`placeOn` reaches `gameMode.useItemOn`, which has no
  reach gate on this avatar). Measured, and the mend is read off the world rather than off the call:
  `cast8.backingMend = -9,60,39 背板是 air（在 -9,60,38 后面…）→ 补回来了（cobblestone）`, and the
  cast that had never happened then did — `cast8.picks = -9,60,39 cobblestone face=north → 落进
  -9,60,38`, `cast8.result=CONSUME`.

  A per-cast count of the fourteen goes beside it, silent while they are intact. That is what dates
  the loss: `backings.8` never fired and `cast8.backingMend` did, so the backing behind cell eight was
  lost **inside cell eight's own two digs** — not somewhere in ten round trips.

  **The loss is intermittent, and that is the reason to mend rather than to hunt.** Three runs on the
  same seed and the same geometry: one where the backing was gone and the pour could not spend its
  bucket, one where it was gone and the mend carried the cast (`cast8.backingMend … → 补回来了
  （cobblestone）` → `cast8.picks=-9,60,39 cobblestone face=north → 落进 -9,60,38` →
  `cast8.result=CONSUME`), and one where the same cell was still `granite` and the mend was never
  called. The silent run is a real reading rather than a wire that was never connected, which is what
  the per-cast count is for. `backings.9=1/14 … -9,59,39=air` fired in both of the runs that finished:
  the interior cell's backing goes too, and nothing aims at that one.

- **A climb refused a course it did not have to dig for.** `ascendByTowering` asked
  `fluidTouching(ceiling)` before asking whether the ceiling was solid, and `fluidTouching` answers for
  the six NEIGHBOURS as well as the cell — so an EMPTY ceiling beside the rung's own water ended a
  climb that would have broken nothing at all. Measured on the portal rung:
  `climb.0 = -9,57,36 above=Block{minecraft:air}` and, the same leg,
  `climb.0.wouldOpenFluid = -9,59,36 挖开就会放出 -9,59,37 = water`, leaving `cast8.raisedY=58/59` —
  a body one row short of the cell it had to pour into, in a column with nothing but air above it.

  The guard now runs only on the branch that mines, which is what its own note always described. Two
  raises in the next rehearsal went the whole way where they had stalled: `exit.gained=3/3 block(s)`
  and `water9.raisedY=60/60`, against `1/2` and `58/59` before.

- **`noStand` named the one cause it had not tested.** The stand refusal has four clauses and printed
  a single sentence — `… 和 … 都没有地板` — for all of them. `cell.0.noStand` said that about the
  mould's BOTTOM row, and an offline read of that run's saved world says `-9,55,37 = andesite`: a
  perfectly good floor, so the row was false. Naming the clause answered it, twice, on two later runs:
  `cell.0.noStand = … 站不了：-9,56,37 头顶 -9,57,37=Block{minecraft:cobblestone} 被占` — the head cell
  was full of the rung's OWN pillar litter, which `tidyTheAlcove` sweeps up two steps later. Nothing
  to do with floors. The step refusal is split the same way, and it is now the reading that says the
  upper rows want stairs: `垫不了：-8,57,37 脚下 -8,56,37=air 撑不住 —— 一块砖会悬空`.

- **`standMissed` could not tell a failed walk from a rounding artefact.** It reported the body's
  block cell, and a 0.6-wide box resting on a block's edge rounds to the neighbouring cell. With the
  continuous position beside it the reading is unambiguous:
  `cell.5.standMissed = 想站 -11,57,37，停在 -11,57,36 … （精确 -10.54/57.18/36.91，脚下 -11,56,36=air，
  想站那格脚下 -11,56,37=cobblestone）`. The body is at z=36.91 — **standing on the step it just laid**,
  90 mm short of the cell that would satisfy `Near(cell,2)`. The walk did not fail and a second step
  in the near rank would not help; what is 0.09 blocks out is the arrival test, which measures block
  cells while the body has a real position.

- **The portal frame's middle rows had no cell the dig could start from.** `ServerWorldDriver.mine`
  walks to `Goal.Near(cell, 2)`, and the alcove is hollowed floor-to-ceiling, so for a frame cell two
  rows up the nearest corridor cell is the floor at 2.83 blocks — outside the gate, so the dig never
  began and the cell reported itself simply shut. The stand is now chosen rather than assumed: the
  cell behind the frame cell (1.00 away) or the one below that (1.41), whichever already has
  something under it, and failing both a single cobblestone into the lower one's own support — a
  corridor cell resting on the untouched rock under the alcove floor, so the body steps up exactly
  one block onto it. `tidyTheAlcove` already sweeps cobblestone out of the corridor, so the step
  does not survive the cast.

  Bounded on purpose at one block. Rows four and five up would need two or three arranged as STAIRS
  — a stacked column is a wall the body cannot climb — so they keep `mine`'s own goal and are told
  by name how far short they were: `cell.8.noStand = -9,60,38 够不着：身体 -9,56,36 距 4.47 格（>2）
  … 这一格要的是楼梯不是一块砖`.

  Measured, and the measurement is the point. Three steps were placed and **all three were read back
  off the world**, not off the call: `cell.4.step … → 站得住了（cobblestone）`. Asserting the body's
  resulting position then found the next obstacle immediately —
  `cell.5.standMissed = 想站 -11,57,37，停在 -11,57,36，距 -11,58,38 还有 2.24 格`: the step stood,
  the body climbed it, and stopped one rank short. Without that assertion this would have read as a
  step that did not help. Same terminal failure as the baseline (8 casts CONSUME, 9 cells opened),
  so no regression.

- **The dig that opens a portal frame cell tunnelled through the portal.** `ServerWorldDriver.mine`
  is `walker.setGoal(Near(cell, 2))` with breaking on, and a walker asked to get near a cell inside
  a wall will happily mine through the wall — which here is the mould. On the ladder run of
  2026-08-12 it ended at `-10,59,34`, and `-10,59,34` is not a corridor cell: the corridor is the
  two ranks at z∈{32,33}, and that coordinate is an **interior cell of the portal's own doorway**.
  The save shows three of the six interior cells opened and `-9,56,34`, the cell it was sent to
  fetch, still granite. The rung then reported `第 1 格没挖开就要浇` about a hole it had dug in the
  thing it was building.

  The dig now walks to the corridor cell directly behind the frame cell first, under `NoBreak`.
  Measured before and after on the same rehearsal: the body's position moved from inside the
  doorway to `身体 -11,56,36（壁龛内）`.

  **Only when that cell has a floor**, and that clause was bought the expensive way. The first
  version sent the body behind *every* frame cell, including the upper rows — whose behind-cell is
  air over corridor, i.e. mid-air. The rehearsal that had been reaching cast 9 stopped at cell 5.
  Guarded on the support below, it is back to cast 9 (8 casts CONSUME, 9 cells opened, same
  terminal pour-line failure as before the change), with the bottom row — the row the ladder
  actually died on — now dug from the corridor.

- **Two of rung 12's diagnostics were inventing causes they had never measured.** The ladder run of
  2026-08-12 died on the portal mould's first cell and explained itself twice, wrongly:

  - `cell.0.refilled.3/2/1 = -9,56,34 又被 granite 填上了（上面塌下来的）` — printed on every retry
    that found the cell solid, which is *also* what a dig that never opened it looks like. Granite
    is not a `FallingBlock`; nothing fell; the cell had never once been air. `reopen` now carries
    whether it has ever seen the cell open and says `stillShut` when it has not.
  - `dig.cell.0 = … end=collect swept everything it could reach (broke 64/64 …)` — read off
    `botState().mine`, which only a `MineProcess` writes. This dig is not one:
    `ServerWorldDriver.mine(BlockPos)` sets `mineTarget` plus a walker goal and explicitly clears
    `process`. The line was reporting the last MineProcess to have run anywhere, so a cell that had
    never been touched read as a dig that had succeeded sixty-four times. Dropped, and replaced with
    the geometry of *this* dig: where the body stood, whether that was even a cell the rung
    hollowed, and what is in the corridor cell it should have dug from.

  The replacement paid for itself on the first run that used it: `dig.cell.5 = -11,58,38 仍是
  granite：身体 -11,56,36（壁龛内），距 2.2m，canBreak=true，该站的壁龛格 -11,58,37=air` — three
  facts, none of them previously obtainable, and together they name the next cut (see `TODO.md`).

- **The portal rung ate its own staircase, and reported a walker bug.** Rung 12's ladder run of
  2026-08-12 died at four casts with `走不上楼梯：停在 -10, 61, 21，楼梯顶 -9, 66, 21 在 y=66 ——
  楼梯是挖出来了，但走不上去（台阶被堵？跨不上去？）`. Both of the message's guesses were wrong.
  Read off the saved world, twelve of the thirteen steps were perfect and the thirteenth,
  `-9,65,22`, had **lost the block underneath it**: `-9,64,22` was air, so the step was a two-deep
  hole and the ascent fell into it. A missing support is invisible from above — the step cell reads
  air whether or not anything holds it up — which is why five ascents' worth of evidence rows never
  named it.

  Where the block went: seed 5471's lava lake at `-9,63,19` is a **cave** lake, not a surface one.
  Its roof is one block of grass at y=65 with open cavern at y=64 and lava at y=63, and both ferry
  legs of every cast cross it. On the third cast's return the body fell through, landed in the
  cave, dug down (making a 3-deep lava pit at `-10,61..63,19..21` that the lake then filled), and
  dug its way back to daylight through `-9,64,22` — the one cell joining that pocket to the
  stairwell. Positions in the run log trace the whole excursion: `-10,63,19` → `-10,62,19` →
  `-10,62,22` → out at `-8,66,21`, and then `[walker] ascend dead-zone UNREACHABLE move=stepUp
  node=-10,66,22 foot=-10,63,22` ninety times on the next ascent.

  Three changes, all in the rung. The flight is **audited** before every leg (thirteen block reads:
  support solid, foot clear, head clear) and the audit's one line is now in the failure message
  instead of two guesses. A fault is **mended** — cobblestone clicked back under a step through
  `useItemOn`, or the pick through a blocked cell — but only from arm's length, because `placeOn`
  has no reach gate on the server avatar and a repair the body could not walk to is not a repair
  the ladder earned. And the ferry walks now carry `NoBreak`: they cross ground the rung cut with
  its own pick, so a planned dig there is never the answer to anything.

  Verified by making the fault certain rather than by waiting for it —
  `-Prehearse=PORTAL_LIT -PbreakAStair=true` removes `-9,64,22` before the second leg, and the
  rehearsal read `cast0.stairsBroken=1/16 级坏了：-9, 65, 22 脚下 -9, 64, 22=air`,
  `cast0.stairsMend.0=… → 垫上了 … 现在是 cobblestone`, then **nine** clean round trips. The same
  run's first ascent found an unplanted fault nobody had known about: gravel had fallen into the
  stair bottom (`-9,56,36`), and the audit mined it out.

- **`mc.test.reset`'s manifest traced its own code path instead of reporting an effect.** The
  `keys` token was appended unconditionally after `releaseKeys()` returned, so a `releaseKeys()`
  that became a no-op would have kept every assertion on it green forever; `screen` said only that
  `setScreen(null)` had been called on something. They are now `keys:<names>` (absent when nothing
  was down, `→still:<names>` when the release did not take) and `screen:<class>` — read off
  `KeyMapping.isDown()` and `mc.screen` on the same client hop, before and after. Visible
  immediately: `wd.clientResetClearsEntry` now records `resetTokens=[screen:InventoryScreen,
  chat:11]` with **no** keys token, because that scene holds no key down.

- **`wd.clientResetClearsEntry` cleaned up with the verb it exists to break.** Its cleanup was
  `mc.test.reset`, so the run where the reset stops closing screens is exactly the run where the
  cleanup also stops closing them — and the open screen lands on `wd.clientResetReleasesKeys`,
  which needs no screen and has no idea why it is looking at one. Both scenes now clean up by a
  route they assert nothing about (`mc.client.screen.close`, and an explicit key release).

- **Rung 14 spent two of its three walk attempts on a body that was underwater in lava.** The
  nether crossing ends its attempt, records `脚下=lava … 0/4 面是墙`, and re-issues the identical
  walk order — twice. `no path (expanded=1)` there means *submerged*, not entombed, and the
  surroundings line said how many walls there were without ever saying the body was under the
  lava. A retry is now refused, loudly and by name, when the body is in a fluid or still falling;
  the surroundings line calls submersion out as the reason for `expanded=1`, and gained
  `onGround`, fall distance, health and the drop to the first solid block below — the readings the
  still-open half of that diagnosis (a plan that ends airborne over a cave) needs.

- **The planner's tuning lived in process-global statics, so any two bodies in one JVM overwrote
  each other's knobs.** `BotConfig.pfHorizonBlocks()` returned `0` whenever
  `pathfinderBoxedEscalate` was set, and `WalkerTickPrelude` wrote that static on *every* walker
  tick. On the integrated topology the client's Walker runs in the same JVM, so its boxed churn
  silently disabled the horizon for a search the **server** thread was running: `wd.horizon`
  compared `off` against `on=48` and got byte-identical results (`firstExpanded=633` both), i.e. the
  scene measured nothing and still reported a colour. `PathFinder` now takes a `PathTuning` source —
  `escalatedWhen(body's own clock)` for a Walker, `fixed(…)` for scenes that want a fixed override,
  `GLOBAL` only for finders with no body behind them. The `EscalationClock` was **already**
  per-Walker; the static was just a mirror so the planner could see it, so this deletes a channel
  rather than adding a mechanism.

  Two follow-ons worth knowing. `pinnedBaseline()` could never have fixed this: the field is in
  `NON_PERSISTED`, which `persistable()` excludes — **the exclusion that makes a field correct for
  persistence makes it invisible to isolation.** And an intermediate version froze the tuning at
  construction, which fixed isolation and broke *liveness*: escalation is a sticky tick timer and a
  time-sliced search spans ticks, so a search that started while escalated stopped noticing the
  lapse and ground on instead of re-capping — the JVM died under the 60 s watchdog with the Server
  thread RUNNABLE in `Diagonal.clearColumn`. Isolation and liveness are separate properties and the
  obvious fix for one traded away the other; the shipped version reads a per-body *source*, not
  frozen *values*. Two other statics of the same kind (`fleeActive`, `walkerDigActive`) are still
  globals — parallel scene execution stays unsound until they move too.

- **A search could exceed the server's hang watchdog and kill the JVM.** `PathFinder` now enforces
  `CEILING_MS = 8_000` across all of a search's slices, well above any legitimate search and well
  below the 60 s watchdog, and `LOG.warn`s with owner/expanded/goal when it clamps. This is a
  backstop against process death, **not** a policy about search length: the 58 scene sites that set
  `pathfinderMaxMs = Long.MAX_VALUE/2` are correct and were left alone, because `maxNodes` is the
  deterministic bound — a wall-clock cap would make the same scene pass or fail depending on how
  busy the box is. The ceiling has fired zero times across all six topologies.

- **The driver's world view did not follow the body through a dimension change.**
  `ServerWorldDriver` built one `LevelWorldView` in its constructor from the body's creation level
  and handed that same view to every `BotProcess` and to the `Walker` for its whole life. From the
  moment the body stepped through a nether portal, **every pathfind planned across overworld terrain
  at nether coordinates** — and nothing said so: the walker planned, drove, and reported an ordinary
  failure to arrive, indistinguishable from bad terrain or a tight budget. `world()` now rebuilds
  when the body's level changes, and the two `tick()` call sites go through the accessor (they were
  reading the field directly, so fixing only the getter would have changed nothing).

  A cheap way to detect this class of bug: read the 27 cells around the body twice, once through
  `view.isSolid` and once through `level.getBlockState(...).blocksMotion()`. On one level those are
  the same expression and agree 27/27, so a *single* disagreement proves two levels.

- **A finished smelt and a smelt that never happened were byte-identical.**
  `SmeltProcess.collect()` shift-clicked the furnace result slot and then reported DONE
  *unconditionally*. `AbstractFurnaceMenu.quickMoveStack` → `moveItemStackTo(stack, 3, 39, true)`
  returns false and **moves nothing** when all 36 player slots are full, so the process ended with
  `lastError == null` and the ingots still in the block entity. It read as "the mine produced no
  ore". Intermittent for a reason unrelated to smelting: the body stands beside the furnace for 200
  ticks per item with `touchNearbyEntities()` running every tick, so the slot its own ore vacated
  refills from the ground. `collect()` now re-reads the result slot and reports what it could not
  take back; `init()` also stops using one message for both "no furnace in the bag" and "furnace in
  the bag, nowhere to put it".

### Added
- **A rehearsal mode for single rungs** — `./gradlew :fabric:runRehearsalServer -Prehearse=<STAGE>`.
  The journey ladder runs 20 rungs on one persistent body, so testing an upper rung meant replaying
  everything below it and winning a coin toss; measured, about half of runs never reached rung 12,
  and two committed fixes to it went unexecuted across three consecutive runs. A rehearsal stages one
  rung's preconditions and runs it alone in 2–5 minutes.

  Staging is allowed there, so four independent guards stop a green rehearsal from ever reading as a
  green climb: its own scene names (`wd.rehearse*`), its own property/task/runDir, every arrangement
  counted so the row carries `staging.calls=N`, and its own verdict reading
  `REHEARSAL — not a climb`. The real ladder's `staging.calls=0` assertion is byte-unchanged.

- **The journey body now joins the player list** (`-Dworlddriver.realPlayerBodies=true` on
  `runJourneyServer`). Vanilla gates a surprising amount of the endgame on `level.players()`, and a
  `FakePlayer` that never went through `PlayerList.placeNewPlayer` is not in it: `EndDragonFight.tick`
  creates **no dragon** while that list is empty, `BaseSpawner.isNearPlayer` never turns a fortress
  spawner, and nothing spawns naturally. All three fail silently, and the End still builds its
  crystals — so only the dragon looks missing. Verified not to destabilise the eleven rungs below it.

### Added
- **All six topologies re-verified GREEN with the new scenes, and coverage is now stated as a
  matrix rather than a number.** No single topology runs everything, so "all scenes pass" is only
  meaningful as a union — and the union is complete:

  | topology | pass | skipped |
  |---|---|---|
  | dedicatedServerFabric | 225 | 20 (client-only) |
  | dedicatedServerNeoforge | 225 | 19 |
  | integratedServerFabric | 244 | 1 (needs NeoForge `itemhandler`) |
  | **integratedServerNeoforge** | **244** | **0** |
  | dedicatedServerWithClientFabric | 239 | 6 |
  | dedicatedServerWithClientNeoforge | 239 | 5 |

  `integratedServerNeoforge` skips nothing, so every scene in the suite executes and passes
  somewhere. The 20 that skip on a dedicated server are the `mc.client.*` family, which needs an
  integrated server's handlers; all 19 of the 20 that are not loader-gated were checked individually
  as `dedicated=skip / integrated=pass`, because "it skipped" and "it passed" are the same green row
  and only one of them is coverage. Both `dedicatedServerWithClient` runs also judged their
  second-process client probe: `client.damageSourceAcrossTheWire` PASS `[source=outOfWorld, lost=2.0]`.

  **A RED along the way was contamination, not a defect, and is recorded because it cost a
  diagnosis.** An `integratedServerNeoforge` run reported four required failures — three client
  scenes plus one new one. Re-run clean it is GREEN and all four pass. That run was a relaunch of a
  topology an interrupted job had left mid-flight, with orphaned game JVMs (an `architectury` one
  among them) still alive. Reap the strays and re-run before reading a verdict from a log.

- **The three capabilities the pinned probes could not answer now have scenes**, and one of them
  changed the plan.

  **`wd.serverFightsAFlyingBlaze` — melee cannot win under open sky.** 3000 ticks, the blaze taken
  from 20 health to 8 and never finished, hovering 6–8 blocks up against a melee reach of about
  three. The same fight **in a closed room takes 40 ticks** — a 75× difference from changing the
  room rather than the code, which is why no ranged-combat subsystem was written to solve what turns
  out to be a geometry problem. **A ceiling alone was not enough either**: a bare lid over an open
  floor got the blaze to 2 health and still lost it, because the mob drifted out past the lid's edge
  and climbed above it. Walls first, then a ceiling — sideways is how it escapes.

  Only the room is asserted. The open round is recorded, because it was first written as
  `expect(open.dead).isFalse()` and a NeoForge run then finished the open blaze at 2.0 health left:
  an assertion that a fight is NOT won sits on the wrong side of the dice, and one lucky run would
  redden the gate for the one reason that is good news.

  **`wd.serverEarnsAnEnderPearl` — a mob whose defence is to stop being there is still killable.**
  6/6 killed, 4 pearls, inside a closed box so that every teleport lands back in the thing being
  measured. A real stronghold is not a box and the scene says so.

  **`wd.serverBreaksAnEndCrystal` — the verb the dragon fight opens with.** The crystal breaks to a
  melee hit and the body is still standing; that second reading is weak while the avatar is
  invulnerable, and it says so on the row. The 20–40 block pillar is `ascendByTowering`'s problem,
  not this scene's.

- **`wd.serverDamagesTheDragon` — the summit's own question, answered.** A dragon is not hit like a
  mob: `EnderDragon.hurt` refuses every direct hit, damage only lands through an `EnderDragonPart`,
  and only the HEAD takes it undivided. The prediction was that the combat loop would swing at a
  position with no hittable hitbox and report a fight it was winning while the boss bar never moved.

  **It was wrong, and measuring beat predicting.** The existing `CombatProcess` took the dragon from
  `200.0` to `197.3` unchanged, and a hit aimed at the head lands `2.75`. Identical on both loaders.

  **The control in this scene was itself the first bug.** Its manual head-hit step read a flat zero
  — which looked exactly like "a driven body cannot hit a multipart boss" — because it reset
  `hurtTime`, the red-flash timer, and left `invulnerableTime`, the one that actually refuses damage
  for 20 ticks; and because it reset the attack-strength ticker *after* swinging, so every swing
  landed at the bottom of the cooldown curve. Both are fixed and both are written down in the scene,
  because a control that measures the rig reads exactly like a capability that is missing.

  Scoped: the dragon is pinned with no AI, so a red means the attack path cannot reach a multipart
  entity and cannot also mean the body could not catch up. Crystals, perching and the flight pattern
  have no scene yet and the javadoc says so.

- **`wd.serverBuildsAndLightsAPortal` — the whole of N5 from a flat floor.** A bucket, a
  flint-and-steel and a pile of cobblestone go in; a lit nether portal comes out: 42 backing blocks,
  24 wall blocks, ten casts from one bucket, six portal cells. 549 ms, green on both loaders first
  try. The three scenes it builds on all work a wall that was **staged**, and in the field there is
  no two-thick wall waiting beside the lava — so what this adds is the step the rung actually spends
  its blocks on.

  Two shapes worth keeping. **Placement is exact and reach-free**: `ServerPlayerAvatar.useBlock`
  builds its own `BlockHitResult` rather than ray-tracing for one, and vanilla's distance check
  lives on a packet path this body never uses — so the mould is bookkeeping, not navigation. And
  **order is what makes every block placeable**: the backing slab goes up first, bottom-up, each
  block resting on the one below; every solid cell of the front layer is then placed against the
  backing behind it. Building the front layer first strands every cell whose lower neighbour is one
  of the sixteen that must stay air.

- **`wd.serverOpensTheEndPortal` — twelve eyes into the frame, then across.** Inserting an eye is
  `EnderEyeItem.useOn`, the same `useOn`-only shape as the flint-and-steel, so a body reaching for
  `useItemInHand` would get `PASS` and a frame that never fills. Green on both loaders: 12/12 eyes,
  the portal forms, transit takes 2 ticks, and the landing is asserted against
  `ServerLevel.END_SPAWN_POINT` rather than merely against the dimension — drift 0, standing on the
  arrival platform's obsidian.

- **`wd.serverEarnsABlazeRod` — a driven body's kill counts as a PLAYER kill.** The blaze rod is the
  one drop on the road to the dragon that vanilla gates on `killed_by_player`, so a body that hits
  hard enough to kill and does not register as a player clears fortresses and crafts no eyes.

  **The first version of this scene could not tell three explanations apart.** It killed one blaze,
  saw an empty floor, and asserted — but a blaze rod is a uniform 0..1 roll, so "the condition
  failed", "the die came up zero" and "mob loot is off" all produce the same evidence. It now reads
  the `doMobLoot` gamerule outright and kills **twenty-four**, recording the per-kill tally:
  measured 11 rods from 24, which is the roll behaving normally and puts an all-zero run out of
  reach of a gate that runs on every commit.

  Scoped deliberately: the blaze is **pinned** the way `wd.serverCombat`'s zombie is, so a red means
  "the drop does not reach a driven body" and cannot also mean "it flew away". Whether the melee
  loop can reach a blaze that is actually hovering is a separate question with no scene yet, and the
  javadoc says so — a green row that quietly meant "we never fought a flying mob" is the shape of
  coverage this suite exists to refuse.

- **`wd.serverCastsAPortalFrame` — ten obsidian from one bucket, and the route is not the obvious
  one.** A frame is a vertical ring around a 2x3 interior and every one of its ten cells touches that
  interior, so the water goes **into the interior cell adjacent to whatever is being cast** and is
  then **carried to the next one**. That reproduces the proven single-cast geometry for every cell
  and needs no fluid flow at all — the conversion is a neighbour update, not a fluid tick. The single
  bucket falls out of the ordering for free: empty after placing the water so it can fetch lava,
  empty again after pouring the lava so it can take the water back. The reservoir is visited once.

  Three orderings were tried and measured first, each of which failed as a *broken bucket* rather
  than as a wrong plan. Running water down the outside of a one-thick face reached `0/10` — falling
  water spreads where it LANDS, and a pocket in a vertical face has no floor to spread along. Filling
  every cell with lava and dousing at the end left the bucket full after the first miss, so cell two
  reported "no empty bucket" and the fault was two steps upstream. One source in the interior cannot
  reach all ten however long it is given: water does not flow up.

  **The top row is a vanilla rule, not a bug.** `LiquidBlock.shouldSpreadLiquid` looks at
  `{DOWN,NORTH,SOUTH,WEST,EAST}.getOpposite()` around the lava — above and the four sides, never
  below. Water under lava converts nothing, so the top pair casts against a notch cut one block
  higher, and a frame carved into a wall costs **twelve** cells of digging rather than ten. Getting
  it wrong shows up only as two cells of standing lava.

  Two other numbers the ladder now owes: a scoop takes the **source** and leaves air, so ten casts
  need ten distinct lake cells and ten walks; and the body has to stand with the target at **eye
  level**, because a bucket fills the neighbour of the face its ray lands on and a steep ray enters
  the wall a block low — measured, it hit the obsidian just cast there and left the water behind.
  Result: `10/10`, ten water moves, interior dry, bucket home. Green on both loaders, ~330 ms.

- **`wd.serverEntersTheNether` — a driven body walks through the portal it lit.** ROADMAP N6's first
  question, asked in a second here rather than at the bottom of a shaft after an hour of casting.
  The frame is staged, the **lighting is not**: it goes through the same flint-and-steel path
  `wd.serverLightsPortal` proves, so what the body tries to walk into is a portal it built. Transit
  takes 82 ticks, which is a player's own portal wait. Green on both loaders.

### Fixed
- **A driven body changed worlds but not places.** `ServerPlayer.changeDimension` does not move the
  body — it sets the new level and then delivers the destination **through
  `connection.teleport(...)`**, which both loaders' fake players swallowed along with every other
  packet-listener method. The body therefore arrived in the new dimension holding its **old
  coordinates**: an overworld portal at `x=100001` landed at nether `x=100001` instead of `x=12500`,
  87 501 blocks out, at `y=221` against a logical height of 128, standing on air, with the return
  portal correctly built 87 501 blocks away where the body should have been.

  **The dimension assertion passed the whole time.** It would have gone on passing while the fortress
  search, the stronghold and the End all looked at the wrong world. What caught it was computing the
  destination independently — `DimensionType.getTeleportationScale`, 8:1 — and asserting the landing
  rather than the arrival.

  The blast radius is wider than portals: `ServerPlayer.teleportTo` routes through the same call, so
  *no* vanilla mechanism could reposition a driven body, including the End portal and the dragon's
  gateways. The fix is one shared listener, `AvatarNetHandler`, whose `teleport` does what vanilla's
  real listener does in `internalTeleport` (`absMoveTo`) minus the packet there is nobody to send.
  NeoForge's `FakePlayer` is not ours to subclass, but `ServerPlayer.connection` is a public field,
  so the loader shim installs the listener over the stub NeoForge built — the body keeps the
  `FakePlayer` identity mods look for and only the listener changes. Both loaders now land at
  `12499, 118, 12500`: one block of drift, in a real portal, on obsidian, under the roof.

- **`wd.journey11Obsidian` — the obsidian rung is scripted.** Walk to the lava the survey found,
  sink a shaft as deep as that lava is, tunnel the last cells to it, fill the bucket, climb the same
  height back, and pour into standing water. The assertion is on the cell the rung NAMED before the
  pour: obsidian appearing somewhere proves the fluids met, obsidian appearing where the body aimed
  proves the body put it there, and only the second is something a portal can be built on.

  **One block, not the portal's ten, and that is the rung rather than a shortcut.** Obsidian cannot
  be carried — taking it back needs a diamond pickaxe — so a frame is cast in place and where the ten
  cells go is `PORTAL_LIT`'s question. The portal's own plan (carry water DOWN once, leave it as a
  source, shuttle lava with the one bucket) is also written down in the rung, together with why it
  is not what this rung does: water placed at the bottom flows along any opening at its own level,
  and the opening this rung must make is the one to the lava. Water reaching the pool converts the
  very source the bucket was going to draw from, so the two halves race over a tunnel two or three
  cells long — about fifteen ticks. Pouring into water that is already standing at the surface has
  no such race and measures the same four verbs.

  The tunnel to the lava **drives itself and needs no route**: a bucket fills along the ray the body
  is looking down, so whatever that ray hits first IS the obstruction. Aim at the source, ask
  vanilla's own pick what got in the way, mine that, look again. Every block it breaks is on the
  line to the goal, so it cannot wander.

- **`wd.serverCastsObsidian` now places its water from the bucket too, and asserts the source
  survives.** The first version staged the water with `setBlockAndUpdate`, which proved the
  conversion and left *can the body put water where it wants it* unanswered — the one verb of the
  cast the arena had not tested. It now empties a water bucket against a wall so the water lands one
  cell above the mould, fills from lava, pours, and then checks **the water is still a source**.
  That last reading is the whole of the one-bucket claim: a cast that ate its water would need a
  fresh trip to open water for each of the portal's ten blocks, and nothing about the obsidian would
  have said so. Green on both loaders, 161–175 ms.

- **`wd.serverCastsObsidian` — a server-side body can cast obsidian, and N4 needs no new
  engine capability.** Written as a capability probe BEFORE the rung rather than after it, because the rung
  is a descent of tens of blocks to this seed's nearest lava and that is an expensive place to
  discover the body cannot work a bucket. It fills an empty bucket from a lava source, empties it into a chosen
  cell, and asserts water converts that cell to obsidian — the cast, not the crust, because obsidian
  that already exists needs a diamond pickaxe to take. Green on both loaders in 160 ms, promoted to
  required in the run that first saw it green.

  Four wrong answers on the way, each cheap and each worth knowing before writing the rung. **The
  verb is not `useItemOn`** — that is the block-targeted path and a bucket has no `useOn`; buckets do
  their work in `Item.use`, which the driver exposes as `useItemInHand`. **Aim is an input, not
  decoration**: `use` ray-traces from the eyes, so where the body is looking is the whole of the
  targeting. **An aim needs a tick to land** before the use reads it — without one the fill silently
  used the previous aim. And **a mould needs a bottom**: aimed at a cell with air beneath it the ray
  hit nothing and the pour came back `PASS` with the bucket still full, which reads nothing like the
  `CONSUME`-with-empty-target of a pour that landed somewhere else. The probe records both, because
  a miss and a misplacement are different bugs.

- **The journey's floor is IRON.** `JourneyLedger.FLOOR` moves FURNACE → IRON and
  `JourneyStage.IRON` becomes gating, which is the fifth time this ratchet has been raised and the
  first time it took real work to earn. IRON had been green before and failed on the same code the
  next run, so it was deliberately left below the floor on the rule the number exists to enforce —
  *the floor claims a rung works, not that it once worked*. Promoted on three consecutive green runs
  of the same code (`铁锭 ×4 / ×6 / ×6` iron ingots, `stagingCalls=0`). PORTAL_KIT stays frontier:
  green on one of
  those three, and both failures have since been fixed but not yet re-measured.
- **`firstLava` is surveyed.** It had been UNSURVEYED because the survey asked the surface question,
  and a swamp surface truthfully has no lava; that is a correct answer to a question nobody wanted
  asked. `nearestInBand` scans an absolute height band instead and answered identically on two
  consecutive runs — `(84, -14, 47)`, a ~77-block descent, which was written down here and in the
  stage javadoc as ROADMAP N4's bill. *That number did not survive the next widening of the search:
  see the entry under Fixed. The pool is at `(68, 27, -1)` and the descent is thirty-six.*

- **The journey climbs to PORTAL_KIT, and the iron rung works two veins to pay for it.** Seed 5471's
  first iron vein is one ore deep: the rung mined it out and reported `broke 1/8, no reachable
  target` with two ingots banked, which is terrain rather than driver and is not something a bigger
  quota can fix (a wider radius makes it worse — see the drift note below). So the survey now finds a
  SECOND vein at least twelve blocks from the first (`secondIron`, `secondIronDescent`), and the rung
  digs it only when the first came up short of what the kit costs. `PORTAL_KIT` itself dropped from
  two buckets to one. **The reason first given for that was wrong** and is corrected here: "pour
  water over the lava sources and they turn to obsidian where they stand" is true and useless,
  because taking obsidian out of a lava lake needs a diamond pickaxe. A portal is cast, not found —
  a mould, then lava placed into it one bucket at a time. One bucket is still right for a different
  reason: water is carried **once**, placed as a source at the build site where it stays and flows
  over each cell, so the same bucket shuttles lava for all ten frame blocks. Four ingots, not seven.

- **The ladder fells a tree when a craft runs out of wood, instead of pre-paying for a tax nobody
  can size.** The wood bill has been raised twice — 3 → 5 → 8 — and eaten through both times. The
  measurement that ends the argument: a run with **eight logs** (thirty-two planks) reached the stone
  rung holding `planks=3`, `craftingTable=0`, `sticks=2`, `cobblestone=32`, and failed
  `缺 1 个 oak_log`. The recipes it had actually paid for cost **nine** planks. The other twenty went
  on crafting tables that are neither standing within 32 blocks nor lying as drops — simply gone.

  A bill cannot be sized against a tax that varies like that, so this stops trying. A craft that
  fails for want of wood now walks to the nearest trunk of the route's own species, cuts it, and
  tries once — one retry, and only for the one cause a retry can fix, since every other error would
  repeat identically. Same lesson as the wedged walk: **a retry has to change the question.**

  The vanishing table itself is an engine-side finding and is logged as one; `wd.serverCraftTableReclaim`
  passes in an arena, so whatever loses it is not visible at that scale.

- **Every craft now keeps its own table, instead of three of them remembering to.** `CraftProcess`
  places a crafting table and reclaims it only on a best-effort basis, so a craft that walks away
  leaves one standing — four planks, one log, every time the ladder buys another. Three of the
  ladder's crafts had a `reclaimTableIfLeftStanding` backstop written by hand; the planks, the
  sticks, the wooden pickaxe and the flint-and-steel did not.

  Measured: a run holding **six raw iron** smelted none, because the furnace it had to re-craft
  needed a table, the table needed four planks, and there was not one log left —
  `furnace.remadeError=缺 1 个 oak_log`. The wood bill has already been raised twice for this
  (3 → 5 → 8) and raising it is treating the symptom: the recipes are fixed and **the tax is what
  varies**.

  So the guard stopped being something each rung has to remember. `craftKeepingTheTable` is
  ensure-a-table → craft → take it with you, and every craft on the ladder goes through it. The
  reclaim is one block-break at a fixed cost immediately after the craft — the only moment the table
  is certain to be in reach, since thirty seconds later the rung has walked a hundred blocks and the
  32-block search that would find it again is looking in the wrong place. It also records
  `<item>.crafted` and `<item>.craftError` for every craft, which is what turned the last failure
  from *"the craft verb is broken"* into *"it ran out of wood"* in one line.

- **The furnace guard had none of the crafting table's recovery, and no reason attached to its
  failure.** `ensureCarrying` — which the iron rung uses to get a furnace back before smelting — did
  three things the table's guard does not: it *noted* a standing station instead of mining it back,
  it re-crafted through a bare `CraftProcess` with no table guard and no room check, and it recorded
  no error.

  Measured: `furnace.standing=none`, `furnace.remade=true`, `furnace.after=0`, and then
  `smelt.lastError=需要熔炉（背包里没有可放置的熔炉）` — a rung that mined **4 raw iron** and smelted
  none. The re-craft had failed for want of a crafting table, and the only trace of that was a count
  of zero two lines later: an outcome with no reason attached, which reads as *the craft verb is
  broken* rather than *it was never given what it needs*.

  It now mines a standing station back into the bag, re-crafts through `ensureCraftingTable`, records
  `<station>.remadeCount` and `<station>.remadeError`, and reclaims the table afterwards — the same
  shape the table's own guard has had since the tax it charges was measured.

- **`wd.journey11Obsidian` is green in the field.** The ladder's peak is now OBSIDIAN, floor IRON,
  `staging.calls=0`: `fill.hand=minecraft:bucket, fill.result=CONSUME, lava_bucket=1,
  fill.sourceAfter=air` — the source consumed, the bucket full — then `cast.hand=minecraft:lava_bucket,
  cast.result=CONSUME, cast.cellAfter=Block{minecraft:obsidian}, bucket.after=1`. Obsidian in the
  cell the rung named, from lava the body fetched itself, with the bucket back in hand.

  **The floor is now PORTAL_KIT** — ROADMAP N0 through N3, the sixth time this ratchet has moved.
  It had been green six times *before* this and was still held down, which is the point of the rule:
  those greens were not on one code base, and one of the reds was real. The kit costs four ingots,
  the vein loop was written to work three veins, and only two were ever baked. A rung that passes
  because the terrain was generous is not a rung that works — what made it promotable was finding
  that, not running more runs. Four consecutive greens, `铁锭 ×6 / ×6 / ×11 / ×6` iron ingots.

  One bound rides along and is not hidden: every green row on this track carries
  `body.invulnerable=true`. The ladder proves what the driver can DO, never that a body survives it.

- **OBSIDIAN was promoted to gating and demoted one run later, and the round trip is worth more than
  the promotion was.** It had exactly the three consecutive greens the bar asks for — identical code,
  casting at `-6, 62, 55`, `staging.calls=0`, `exit.gained=36/36`. The next run tunnelled into a
  cave, fell from y=27 to **y=14**, and reported *"descended to the lava layer and cannot see a lava
  source"* — true, and reading like a survey problem about a pool the three runs before had walked
  straight up to.

  **Three-of-a-kind cannot see a one-in-four hazard.** The bar is not wrong for the rungs below it;
  it is too small a sample for a rung whose last leg mines horizontally through rock nobody surveyed,
  because that leg can open a floor. The demotion is the ratchet working — the verdict scene went
  red the moment the run fell short of a floor that had just been raised — not a mistake it failed
  to prevent.

  Fixed with `TUNNEL_CLIMB_BACKS`: when no source is in reach and the pool sits more than two blocks
  *above* the body, the tunnel now towers back to the pool's level and resumes instead of reporting
  a missing pool from underneath it. Twice per rung, and the budget is threaded through the tunnel's
  recursion rather than re-defaulted per step — a budget that resets every step is not a budget.

  **This fix is still unexercised in the field.** The three runs after it never fell — `tunnel.fell`
  appears in none of them — which is what a one-in-four hazard does to a three-run sample, and is
  exactly why those greens are not evidence the recovery works.

- **The food rung looks further instead of looking elsewhere, and two wrong premises died to get
  there.** It failed with `[minecraft:cat, minecraft:frog]` within 96 blocks.

  *First premise — "spawn is where the animals are."* A run then found the same cats and frogs within
  96 of the stone rung's endpoint **and** within 96 of spawn. Walking home changed nothing.

  *Second premise — "then survey the herd at spawn on tick one and walk there."* Written, and then
  **refuted by the survey built to support it**: with the chunk pin applied and the load waited out,
  it reports `无` too. This seed has no food animal within 96 blocks of spawn, at tick one or later.
  The runs that eat find their cow 77 blocks from wherever the wood and stone rungs carried the body,
  which is well over 96 from spawn.

  So the thing to change is the radius, not the standpoint: on a miss the rung pins 11 chunks, waits,
  and re-scans at 176 blocks (`prey.wide`), then walks to what it finds. Not the default, because
  pinning 23×23 chunks to answer a question 96 blocks usually answers is a cost every run would pay
  for the benefit of one. The spawn-time survey stays as a recorded measurement — it is the evidence
  that the wide search has to exist — but no longer feeds a landmark nobody reads.

  Two traps on the way, both worth keeping. **It cannot live in recon**, which is where it was first
  written: recon runs before the body exists, and every prey query is about the body's surroundings
  (`nearestPreyTarget` centres on it, `seeAtLeast` pins ITS chunks) whereas recon reads terrain, which
  needs only a level — six runs died on `还没有身体` first. And **a survey that cannot see reports an
  empty world**: scanning on the same line as `seeAtLeast` sees only already-loaded chunks, because
  the ticket applies on an await tick. Widen, *wait*, then look.

- **Two tests of the same condition that disagree are a bug generator.** `makeRoomForAStation` asked
  whether a station could be placed by checking **4 cells** at foot level with one set of predicates;
  `PlaceNearby.place`, the code that actually does the placing, checks **24** (8 offsets × 3 layers)
  with different ones. The helper therefore said "no room" where the placer would have succeeded —
  visible as `station.noGround` in two green runs whose craft worked anyway — and, when it "fixed"
  that, it walked a **fixed compass direction ±4 blocks**, which is a guess: measured, a body went
  from `62,63,64` to `62,63,60`, one unusable cell to another. In a swamp that is the normal case,
  because the body is standing in water and the neighbouring "ground" is more water.

  The furnace rung then failed twice in six runs — `furnaces crafted (0)` with `cobblestone.before=25`
  and `craftingTable=1`, every material in hand and nowhere to put anything. That is a floor rung, so
  the verdict went red both times.

  Three fixes: `placerWouldFindRoom` is a copy of the placer's own 24-cell predicate (one of two
  disagreeing tests is always wrong, and the failure never says which); `groundWithRoomNear` walks to
  a cell that *answers* the question rather than in a direction; and the attempt evidence is indexed
  (`station.steppingOff.N`) because three attempts under one key describe only the last — the same
  defect the pickup keys had.

- **Counting green runs is the wrong promotion criterion.** OBSIDIAN was promoted on three greens and
  regressed the next run; the bar was raised to five on the reasoning that a one-in-four hazard is
  invisible to a three-run window; it was promoted on five and **regressed the next run again**. The
  floor is back at PORTAL_KIT.

  Both regressions were the *same* hazard — the tunnel holing a cave roof — and both times the
  qualifying runs had simply never hit it. `tunnel.fell` appears in none of the three, and in none of
  the five. So the larger sample was never the fix: **a run that does not exercise a known recovery
  is not evidence about that recovery**, and no number of such runs adds up to any. This was written
  down explicitly before the second promotion and then promoted past anyway.

  What a promotion of this rung has to show is therefore not a count but **each known hazard's
  recovery observed working at least once**. The fall recovery has now been seen twice and failed
  both times, the second unambiguously: `climb.0.stalled=stuck (no Y gain in 60t — out of blocks?)`
  beside `climb.0.state=onGround=true inWater=false y=14.00` and `climb.0.stock=cobblestone ×104` —
  solid ground, clear ceiling, block in hand, no gain.

- **After falling into a cave, look for lava instead of climbing back to the surveyed pool.** The
  rung's claim is "fetch lava and cast obsidian", not "use *this* pool", and a body that just fell
  through a cave roof is standing in a cave — which at that depth is where lava is. It now searches
  24 blocks for any source and walks to it (`tunnel.otherPool`), keeping the climb-back only as a
  fallback. Cheaper than towering twelve blocks up a shaft that has already refused twice, and it is
  what a player who fell in would do.

- **`MISS` is not an obstruction.** The blocked-line guard added above did its job on its first
  outing — it refused to pour — but it named the wrong thing, because the evidence beside it was
  `cast.range=12.12, cast.picks=MISS`. Nothing was in the way: **the target was eight blocks past
  the end of a five-block ray.** `Goal.Near` reporting done is not the same as being in reach, and
  out of range a clip returns `MISS`, which reads exactly like an obstruction that cannot be cleared.
  `approachAndPour` now checks the range it actually achieved and walks again (`CAST_APPROACHES=3`,
  `cast.tooFar` recorded) instead of handing an unreachable target to the pour.

- **The food rung failed for the first time in eighteen runs, and the retry it needed had to change
  the question.** `方圆 96 格内没有掉落食物的动物 —— 附近只有 [minecraft:cat, minecraft:frog]`.
  Not a loaded-chunk problem: the rung already pins seven chunks and waits before scanning. Where it
  STARTS is wherever the stone rung left the body — the far end of whatever cobblestone that rung
  had to walk to — so seventeen runs began near cows and the eighteenth began in swamp.

  Re-scanning in place would ask the identical question and get the identical answer, the mistake
  `walkToColumn` already made once. It now walks back to spawn — the one cell this seed has an animal
  claim about — and looks again, and only then is "no animals" a statement about the world.

- **The floor regressed, twice in five runs, and both times for "nowhere to put a station".** IRON is
  gating and PORTAL_KIT is the floor, so `wd.journey99Verdict` correctly went red. Two different
  reports, one situation:

  - `furnace.craftError=需要工作台（背包里有，但脚边没有可放置的空位——先清出一格）`, reached with
    `exit.gained=2/22` — the iron shaft's exit had stalled and left the body at the bottom.
  - `smelt.lastError=需要熔炉（背包里没有可放置的熔炉）` reached with `furnace.carried=true,
    furnace.after=1` — **the furnace plainly in the bag.**

  The second message names the wrong cause. `PlaceNearby.place` holds the item through `holdItem`,
  which searches all 36 slots and found it; what it could not find was a cell to put it in. The body
  was standing on top of the one-wide pillar it had just towered out of the shaft on — air on every
  side, air under every side. Same family as `holdPlaceable`'s "out of blocks?" while carrying 110
  cobblestone, and logged in `TODO.md` as an engine-side diagnostic defect rather than fixed here.

  Two test-side fixes. **The smelt path never asked for room at all** — `makeRoomForAStation` was
  called only from `ensureCraftingTable` — so it now does. And that helper had exactly one remedy,
  walking, which is right for a pillar top and useless at the bottom of a one-wide shaft, where
  every leg ends where it began (`station.noGround` three times). It now falls back to **cutting a
  niche**: a solid side cell over a solid floor becomes an empty supported cell the moment it is
  mined, which is precisely what the driver's own error asks for (`先清出一格`).

  Note this was exposure, not a new bug: `RAW_IRON_TO_MINE = bill + 1` makes the rung work more
  veins, which puts the body in a shaft at craft time more often.

- **A pour down a blocked line is a successful pour into the wrong cell.** The cast aims at the bed
  *under* the water, because the fluid lands in the cell in front of whatever face the ray hits. A
  run chose `-15,62,42`, aimed at `-15,61,42`, and the pick answered **`-15,62,42`** — the water cell
  itself, because it held **seagrass**. Seagrass has no collision but it does have a
  `Block.OUTLINE` shape, and that is the shape a bucket's own clip uses.

  So the pour reported `CONSUME`, the bucket emptied, and obsidian appeared at `-15,62,41`: one cell
  short, cast against the near face of the plant. The rung asserts on the cell it *named*, so it
  correctly went red — but the failure reads as "the cast does not work" when the cast worked
  perfectly, one metre away. Swamp water is full of seagrass; this is terrain the ladder meets every
  run, not an oddity.

  The tunnel has always cleared its own line — *mine whatever the ray hits first, because that IS the
  obstruction* — and the cast, which holds exactly one bucket of lava and gets no second try, never
  did. It now checks the pick against the intended bed **before** spending the bucket, clears what is
  in the way, and re-aims (`CAST_CLEARINGS=2`, `cast.blockedBy` recorded).

  **Clearing was the wrong primary fix, and the next run said so.** It fired twice on the same cell
  and the seagrass was still standing (`cast.cellAfter=seagrass`), so the third attempt poured blind
  and cast one metre short again — at `-15,62,42`, the identical coordinate, because the choice is
  deterministic. The real defect is upstream: **`shallowWaterNear` tested `getFluidState().isSource()`
  and the WATER tag, and never looked at the block.** A waterlogged seagrass answers both exactly like
  open water. It now requires the block itself to be `Blocks.WATER` — a cast target must be a cell a
  ray can *enter*, and "a water source is in it" does not say that. Same shape as the survey bug where
  water was mistaken for a floor.

  The clearing stays as a backstop for genuine mid-line obstructions, but it **no longer pours when it
  runs out**. Spending the run's only lava into whatever the ray happens to hit produces
  `casts obsidian in the chosen cell (false)` with `obsidian.anywhere` sitting one metre away — a
  failure that blames the cast for working perfectly somewhere else. It now stops and names the
  obstruction instead.

- **The exit works once the tower is handed its block.** With the per-course `holdItem`, the next
  run climbed `exit.gained=36/36` from y=27 and cast at the surface — `-6, 62, 55`, on dirt, with the
  `（在地下…）` suffix correctly absent. The same run's iron rung came home with six ingots off three
  veins. Two consecutive full-ladder greens to OBSIDIAN, `staging.calls=0`.

- **A green rung said what it did not do.** The run before that climbed **one block of thirty-six** on the
  way out and passed anyway, because it found water in the cave it was already standing in and cast
  there. The rung's own claim — obsidian, unstaged — was honestly met; the exit it was also supposed
  to exercise never happened. `recordExit` now records `exit.gained=1/36` (a fraction, not a landing
  height — `exit.toY=28` is only a shortfall if you remember `exit.rise` was 36), and the PASS note
  itself says `（在地下 y=27 浇的，没能爬回地面）` when the body never surfaced.

- **`holdPlaceable` searches nine slots; `holdItem` searches thirty-six.** That asymmetry is why the
  exit stalled: `TowerProcess` asks via `holdPlaceable`, which scans only the hotbar, so a body four
  rungs deep — hotbar full of pickaxes, a bucket, flint, food — reported `no placeable block in
  hotbar` while **carrying 110 cobblestone**. The same wrong message had already been mis-read twice
  (once as a mid-air measurement bug, once as a pathfinding limit), because "out of blocks?" is a
  confident guess and the body always had blocks.

  Scripted around rather than widened: each course now `holdItem`s the pillar block before the tower
  asks, so `isSupport(main)` hits immediately. Whether `holdPlaceable` should search the whole
  inventory is a separate decision — a client body would yank items into a human's hand — and is
  logged in `TODO.md`.

- **A surveyed landmark that is never baked is not a landmark.** `JourneyRoute.thirdIron` and
  `thirdIronDescent` sat at `UNSURVEYED` while recon printed real coordinates for them on *every*
  run — `10,58,82` and `10,65,82`, 59 blocks out. The iron rung's vein loop was written to work
  veins until the portal kit's bill is paid; with only two veins baked it could not, so a run whose
  first vein lost its drops (`vein1.raw_iron=0` with `onGround=2`) banked three ingots and the
  failure surfaced a rung later as `缺 1 个 iron_ingot`. Both are baked now and checked by recon's
  staleness guard like every other landmark.

- **Mine one more ore than the bill.** The vein loop stopped at `IRON_INGOTS_THE_KIT_COSTS` raw ore,
  which assumes a furnace load returns its input — and one already had not: `部分完成：只炼出
  5/6（燃料耗尽）`. Mining exactly the bill means arriving one ingot under it whenever the coal runs
  out first, four rungs deep. It now targets `RAW_IRON_TO_MINE = bill + 1`.

- **Two veins overwrote each other's pickup evidence.** `collectByHand` recorded `pickup.walks` /
  `pickup.target` under fixed keys, and evidence entries overwrite by name, so a run that collected
  at two veins kept only the second's. The surviving reading was actively misleading: `vein1.raw_iron
  =0, vein1.raw_iron.onGround=2` — two ingots' worth lying where the body had just been — beside a
  `pickup.target` at the *other* vein, ten blocks away, which says nothing about whether vein 1's
  collect walked anywhere at all. The keys are now caller-tagged (`vein1.pickup.*`) like the shaft
  and climb keys have been from the start, and a `<tag>.pickup.left` reading taken **after** the
  collect stops separates "the walk reached it" from "it despawned while the body was at the next
  vein" — five minutes is a short life for an item and this ladder's mines are long.

- **A use uses the hand, not the bag.** Every bucket step in the obsidian rung — the fill and the
  pour — called `useItemInHand` without first bringing the bucket to the main hand. `useItemInHand`
  uses the *selected hotbar slot*, and by the time the ladder reaches the lava the body has mined a
  36-block shaft, so what is selected is a pickaxe.

  A pickaxe's `use` returns `PASS` and changes nothing. So does a bucket whose ray missed. The rung
  read `fill.result=PASS, lava_bucket=0, fill.sourceAfter=lava` **while the aim was dead on the
  source at 2.5 m** — a targeting failure's exact signature, produced by a targeting success holding
  the wrong item. The fill and the pour now go through `Avatar.holdItem` and record `fill.hand` /
  `cast.hand`, which is what separates the two afterwards.

  `wd.serverCastsObsidian` could not have caught this and now can: its body used to start with the
  bucket already selected and nothing else in the bag. It now starts the way the rung actually
  arrives — **stone pickaxe in hand, bucket behind it** — and asserts each `holdItem` before its use.

- **`Entity.pick` is the wrong instrument for predicting a use, twice over.** The obsidian rung's
  tunnel drives itself by asking what stands between the body and the lava, and it took two
  measurements to get that question asked correctly.

  First, **`pick` interpolates**: `partialTicks = 0.0F` rays from the *previous tick's* position, so
  a body at `-4,27,57` aiming at a pool 3.7 blocks away got back `57,64,56 air` — a surface cell
  sixty blocks off, through a five-block ray.

  Then, with `1.0F`, it was still wrong and now subtly: **`pick` calls `getViewYRot`, which
  `LivingEntity` overrides to return `yHeadRot`**, and `Avatar.aimAtBlock` sets `yRot`/`xRot` only.
  So the ray goes down a direction nobody aimed. Measured: the body at `-4,27,56`, the pool at
  `-6,26,54`, and hits marching *away* — `-4,28,57 → -3,28,57 → -2,27,58` — with the self-driving
  tunnel dutifully mining eight blocks in the wrong direction and then reporting, accurately, that it
  still could not see the lava.

  `Item.getPlayerPOVHitResult` — what `BucketItem` actually uses — reads `getXRot()`/`getYRot()`
  directly, so **the pour was never wrong; only the prediction was**. Both the rung and
  `wd.serverCastsObsidian` now clip exactly that way, which makes them the only readings that can
  honestly claim to say what a use will hit. That `aimAtBlock` leaves the head rotation behind is an
  engine-side finding in its own right and is logged as one rather than fixed from a test.

  **The descent underneath worked on the first try**: 36 blocks from y=63 to `shaft.landedY=27`,
  72 attempts against a cap of 128, on a column recon had chosen for it.

- **The lava survey now produces a plan instead of a coordinate, and recon says so in one second.**
  `nearestInBand` answers "where is the closest lava", which is the wrong question by exactly the
  margin that matters: seed 5471's closest pool sits under the swamp's water table, and **all 280
  columns within eight blocks of it** were rejected for having fluid in the twelve blocks below their
  own surface. A pool you cannot sink a shaft beside is a coordinate. The ore landmarks learned this
  when the nearest iron turned out to be under a pond — `nearestUnderDryGround` exists for it — and
  lava was surveyed without it.

  Recon now enumerates the nearest **distinct** pools (hits within 16 blocks folded together, so a
  lava lake is one candidate and not two hundred) and takes the first one the rung's own column test
  accepts: `(-6, 26, 54)`, 82 blocks out, dig column two cells off. Every rejected pool's tally is
  recorded. The candidate list also contains a pool at **y=63 — the surface** — which the old band
  ceiling of 50 excluded by construction.

  **Where this check runs is half the fix.** The obsidian rung is the last rung, so learning there
  that the terrain will not take a shaft costs a full run of everything below it — twenty-five
  minutes, once per guess. Recon reads the same fact at minute one, and it was that tally which
  identified the *rule* as the broken thing rather than the terrain: 280 candidates, 280 rejections,
  all one reason. A rule nothing can satisfy is not a strict rule.

  The dryness rule itself was rebalanced twice on that evidence and now applies only at the shaft's
  two ends — the mouth, where a floating body never falls into its own hole, and the landing, so the
  shaft ends on ground beside the pool rather than in the water sitting on it. What happens in
  between is the descent's problem, and the descent now reports floating in one line.

- **"Climb back to the surface" was climbing back to wherever the body had been standing.** Every
  mining rung records a `surfaceY` on arrival and climbs out to it afterwards, and that number was
  `player().blockPosition().getY()` — which is the surface only if the rung below left the body on
  the surface, and mining rungs do not.

  Measured, and it is a rung failing two rungs later. The portal kit walked to its gravel column
  **from the bottom of the iron rung's shaft**, read `surfaceY = 43`, dug, and then climbed
  *perfectly* back out: `exit.rise = 4 block(s)`, `exit.toY = 47`, goal met, rung PASS. The real
  surface was around 60. The obsidian rung then began fourteen blocks underground, could not route
  84 blocks to the lava, and reported that as a walking failure — with the walker's own
  `no progress for 1200 ticks` three times over. **A rung that climbs out to a number nobody checked
  has not climbed out.** `surfaceY` now comes from the heightmap, which answers the question that was
  actually being asked and does not care where the body is.

  The obsidian rung additionally climbs to daylight before it sets off, whatever the rung below left
  behind — the fix above removes the cause, and this stops the same shape of mistake being diagnosed
  here a second time.

  This is also the first payoff of the ascent fix in the same release: the climb's own record now
  reads `climb.3.stalled=stuck (no Y gain — out of blocks?)` beside `climb.3.stock=cobblestone ×192`,
  which is what made it obvious that the builder's guess was wrong and the *target* was.

- **The hunt now ends where it began, and says so when it cannot.** The food rung is the only one
  that goes where the TERRAIN says rather than where the route says — it follows an animal, and seed
  5471's swamp puts the nearest cow tens of blocks off in a direction nothing else on the ladder
  uses. Every rung above then started from wherever the chase ended. Measured: the iron rung reported
  "cannot reach the descent point" from `4,65,114`, **88 blocks** away, with the walker's own verdict
  `no route progress after 5 consecutive searches — goal unreachable from here`. That is not the iron
  rung's failure and should not be reported as one.

  It now walks back to world spawn — the anchor every surveyed landmark was measured from, and the
  one place the ladder knows is connected to its own route. **Best-effort and loud**: a body that got
  its food has climbed this rung whether or not it found its way home, so a failed return records
  `food.strandedAt` rather than failing FOOD, which is what lets the next rung's failure be traced to
  this one instead of investigated on its own terms.

- **A shaft column has to be dry, and a floating shaft now says so.** The obsidian rung picks its
  descent column at runtime rather than from a surveyed constant, and the first run that did so got
  everything else right — stepped off the lava's own column when it found itself standing on it,
  landed on a checked column two cells away, scaled its attempt cap to the 34-block descent — and
  then **floated**. The column was under a swamp pond, `supportUnder` answered `minecraft:water`
  122 times running, and the rung reported *"the block broke but the body did not sink"* about a body
  that was swimming.

  Two changes, and the first is the real one. `pickDigColumn` now requires
  `JourneyRoute.dryColumn` — **the ladder's own definition of dry**, the same one every ore landmark
  is surveyed against, rather than a second definition written in a second place — and rings out to
  eight cells because dryness is a far stronger filter than the geometry was. And `descendByMining`
  now distinguishes *"the floor is gone and the body is about to fall"* from *"the body is in a
  fluid"*: the first is worth a settle, the second is worth one line, because no number of settles
  fixes floating. It cost 7 000 ticks to learn nothing.

- **The wood bill is eight logs, and the wood rung will visit up to four trunks to pay it.** Five
  was the bill through the floor with **two** crafting-table remakes costed in — a table (4 planks),
  sticks (2), a wooden pickaxe (3), two replacements (8), seventeen of the twenty planks five logs
  give. A run then felled exactly five, so the top-up leg never fired, needed a **third** remake, and
  died `缺 1 个 oak_log` holding 3 planks. The arithmetic was right and the margin was zero: the
  recipes are fixed and **the table tax is what varies**, so the slack has to be sized against the
  tax rather than against the recipes.

  The top-up also stopped being a single extra tree. It now keeps going until the bill is paid or it
  runs out of trunks: the surveyed second tree first, then the nearest trunk of the **same species**
  at least 8 blocks off — far enough to be a different tree rather than the crown of the one just
  felled, which is still standing, still made of logs, and still out of a non-climbing body's reach.

- **A retry that changes nothing is not a retry — `walkToColumn` now breaks a wedged leg in half.**
  The re-plan this helper does after a short arrival assumes each attempt starts somewhere better,
  which is true when the walker stopped early and false when it is stuck. Measured: the iron rung
  ended a leg at `78,63,96` with its descent column **22 blocks away**, then spent its two remaining
  attempts and four minutes issuing about ninety pathfinder searches *from that same cell*, every one
  burning its 100 000-node budget without finding a route. Three identical questions, three identical
  answers, and the rung reported "cannot reach the descent point" for a body that had never moved.

  An attempt that ends within four blocks of where it began now aims at the **midpoint** first — a
  shorter question the pathfinder may well be able to answer — and then resumes the original leg. It
  is what a player does when a route will not come, and it needs nothing from the engine. The leg
  also records `<what>.goto.N` (the walker's own `endReason`/`lastError`) on every failed attempt,
  because ninety searches left no record of *why* beyond their own search-begin lines, and a wedge
  and a slow crossing read identically without it.

- **The lava search was horizontal, so it answered a depth question with a width answer — and
  ROADMAP N4 paid double for two runs.** `LAVA_SEARCH_RADIUS` bounds dx and dz, never y, so at 48 it
  was reporting "the nearest lava inside a 97-block-wide box" as though it were the nearest lava.
  Measured: at 48 the survey said `(84, -14, 47)`, a 77-block descent, and that number was written
  into the roadmap, the stage javadoc and this changelog as *the seed's terrain*. At 80 it says
  `(68, 27, -1)` — thirty-six blocks down, 61 out in z, never a candidate before. Both answers are
  correct; only one is useful; and **nothing in the first answer hinted the second existed**, which
  is the argument for a search that reaches past the first thing it can find.

  `LAVA_SEARCH_TOP` went 50 → 90 in the same change and moved nothing on this seed, because both
  pools are underground. It was still wrong: 50 sits below this swamp's own y≈63 surface, so a
  surface lava lake could not have been reported however close it was, and a missing answer and an
  excluded one look identical from the outside.

- **A scripted shaft's attempt cap no longer has to guess how deep it is going.** `MAX_SHAFT_BLOCKS`
  (60) and `MAX_CLIMB_STEPS` (40) were sized against the deepest hole the ladder dug at the time —
  eleven blocks — and a cap that does not know its own distance reports *"the block broke but the
  body did not sink"* for a shaft that was merely longer than the number somebody typed. That
  sentence names a driver bug and means a budget, and telling the two apart costs a whole run. Both
  are now floors under a per-block figure: three attempts per block down, two courses per block up.

- **A deep climb was asking for a block it was not carrying.** `ascendByTowering` hard-coded
  `minecraft:cobblestone`, which is right for exactly as long as every shaft stops above y=0. Below
  that the spoil is cobbled deepslate, and `TowerProcess` asked for cobblestone reports **"stuck (no
  Y gain — out of blocks?)"** with a full inventory — a message that names the wrong problem so
  convincingly that the first reading is always "the builder is broken". It now pillars with
  whichever of the shaft's own spoil the body holds most of, re-read every course, because a deep
  climb crosses the boundary where the deepslate runs out and the stone above takes over.


### Fixed
- **One tree is not one tree's worth of wood, and the wood rung was sized against the wrong bill.**
  The assertion asked for three logs because three is what the tool rung costs. It is not what the
  LADDER costs: every 3×3 craft that finds itself without a crafting table buys another one, so the
  real bill through the floor is a table (4 planks), sticks (2), a wooden pickaxe (3) and a
  replacement table per craft. Measured hauls from the single surveyed tree were **4, then 3, then
  2** on consecutive runs — the body cannot climb, so it takes the trunk at eye level and leaves the
  crown — and two runs died of that arithmetic one rung apart, both reporting `缺 1 个 oak_log` while
  holding 33 cobblestone and 2 sticks. Everything the craft needed except the table. So the survey
  now finds a `secondTree` at least twelve blocks from the first, the wood rung walks to it when the
  first came up short, and the assertion states the ladder's bill rather than the next rung's. A
  shortfall now fails at the rung that under-delivered instead of two rungs later.
- **The stone rung crafted without checking it still had a table.** `ensureCraftingTable` was added
  for the furnace and portal rungs and never for this one, which is the first 3×3 craft after the
  wooden pickaxe — the craft that actually finds the table gone. It also now looks for the table
  **standing in the world** before paying four planks for a new one: a failed reclaim does not
  destroy a table, it either drops it or leaves it placed, and those two are indistinguishable from
  the inventory while calling for opposite responses. `craftingTable.standing` / `.recovered` /
  `.remade` say which happened, because "the layer below holds on to what it places" and "the ladder
  quietly re-buys it every rung" are different claims.
- **A survey invented a landmark, and the landmark check was strict about the wrong thing.** Runs on
  one seed and one build surveyed the second tree at 13 m and at 17 m. Baking the nearer answer and
  asking recon whether it still held a log came back `found Block{minecraft:air}` — **there is no
  tree there and never was**. A chunk that is present but not finished reads as terrain without its
  features, so "the search found something" is not evidence about the world; only "a later run can
  still see it" is. Two changes: the survey now forces chunks further than its widest search reaches
  rather than exactly as far, and `secondTree` is checked for **still holding a log** instead of for
  equalling a fresh survey's answer. The second is the one that generalises — what the wood rung
  needs from that constant is a tree, not the nearest tree, and equality against an unstable search
  makes the ladder's first rung a coin flip that nobody reads.
- **The crafting table now travels with the body instead of being re-bought every rung.** Walking
  back to a table left standing was the first version and it only moved the problem one rung along:
  the table stays where the last craft happened, the body walks a hundred blocks to mine iron, and
  the next rung finds `craftingTable.standing=none` and pays four planks again. Measured, that tax is
  what ended a run at PORTAL_KIT holding four iron ingots and `缺 1 个 oak_log`. `ensureCraftingTable`
  now mines the standing table back into the bag — one block-break, which is what a player does with
  their table — and the ladder stopped paying for tables at all: the run after it reported
  `craftingTable=1` at every craft and climbed to `PORTAL_KIT` with a bucket and a flint-and-steel.
- **The food rung searched three times further than it could see.** Entities exist only in loaded
  chunks, and the journey's travelling pin is two chunks — right for a walking body, wrong for a
  searching one. So a 96-block scan from a 32-block pin had two thirds of its radius empty by
  construction, and it did not report that: it reported `方圆 96 格内没有掉落食物的动物`, on a swamp
  that has cows, from a body the rung below had walked away from spawn. The rung now widens the pin
  to cover its own search radius, waits a beat for those chunks to arrive, and narrows it again in
  cleanup — widened per rung rather than for everyone, because every extra chunk is entity ticking
  the other rungs would pay for and none of them need.
- **Seven logs, and the craft was still one log short — they were the wrong species.** A swamp mixes
  oak and birch, so "walk to the second nearest tree" often means walking to the other kind. The run
  then holds a haul that reads as plenty and cannot buy anything, because `CraftProcess`'s resolver
  commits to ONE plank variant rather than treating the recipe's tag as the recipe does: measured,
  `logs=7` with `craft.lastError=缺 1 个 oak_log` and birch in the bag. Two species are two piles for
  planning purposes, and seven logs in two piles buys less than five in one. The survey now looks for
  a second tree **of the first one's kind**, and the wood rung records `logs.kinds` per species — a
  single total read as "plenty of wood" through two failures that were really "plenty of the wrong
  wood". Widening the resolver to the `planks` tag is the real fix and belongs to whoever owns the
  recipe walk; this is the scripted way round it.
- **The iron rung treated an unfillable quota as a fatal error.** The ore sweep ran under `drive`
  with a 14 000-tick budget, so a vein that ran out mid-sweep ended the rung with `await step
  exceeded within=14000 ticks` — the ore mined, the ingots never attempted, and twelve minutes of a
  fourteen-minute run spent walking. The quota is a ceiling (raising it turns the sweep into a walk,
  which is why the answer to a thin vein is a second vein), and what the rung actually requires is
  one raw iron, asserted afterwards. It is a `settle` at 6 000 now, so an exhausted vein costs the
  leg and the second vein and the smelt still get their turn.
- **A cross-country leg now re-plans instead of reporting a walk it did not finish.**
  `IntentProcess` reports its goal reached for a partial path, which inside the collect sweep had
  already cost a fix; over open ground it is worse. Measured on the iron rung: a leg returned cleanly
  with the body **88 blocks** from the column it was sent to, and the rung reported "cannot reach the
  descent point" for what was really "the walker stopped early and nobody asked it to continue".
  Legs now re-plan from wherever they actually stopped, bounded at three tries, and record
  `<what>.walkAttempts` so a leg that quietly needs three every run stays visible.
- **The crafting table is picked up immediately after each craft, not looked for at the next one.**
  Searching for it later is a race the body always wins: once the iron rung began working two and
  three veins, the next craft was a hundred blocks and several shafts away, `craftingTable.standing`
  came back `none`, and the run bought a table it could not afford — `缺 1 个 oak_log` with five iron
  ingots in the bag. Widening the search only moves where it loses. The reclaim now happens where the
  cost is fixed, one block away and one tick after the craft, recorded as
  `craftingTable.tookItAlong`. The run after it climbed to PORTAL_KIT and the iron rung finished in
  4 628 ticks against 10 000–19 000 before, because a rung that is not re-buying a table is not
  walking back for wood either.
- **The iron rung digs until the bill is paid, not a fixed number of veins.** One vein was never
  enough on this seed and two turned out not to be either: a run took `vein1.raw_iron=0` and
  `vein2.raw_iron=3`, smelted three, and PORTAL_KIT failed on `缺 1 个 iron_ingot` holding a bucket
  and six flint it did not need. Veins here run one to three ore, so "how many veins" has no stable
  answer and "enough ore" does. The rung now works surveyed veins in order until it has what the kit
  costs or runs out, recording `iron.veinsWorked`. Two corrections came with it: the third vein must
  be clear of **every** earlier one — avoiding only the second returned `(83,59,75)`, the FIRST
  vein's own coordinate, which would have sunk a second shaft into a hole already mined out — and it
  is searched at 80 blocks rather than 48, because at 48 it was `NOT_FOUND`, which is a fact about
  the search and not about the seed. The first two keep their old radius on purpose: they are baked
  constants recon checks, and widening their search could move them.
- **The flint half was never the problem.** Worth recording because the odds invite the assumption:
  gravel gives flint one time in ten, so a rung that ends with no flint-and-steel looks like a
  probability problem. Measured, it is not — `gravel.collected=65`, `flint=6`. Both failures of that
  rung were iron: the bucket costs three ingots and the flint-and-steel costs the fourth.
- **A station needs ground, not just space — and the ladder's own exit leaves it with neither.**
  Climbing out of a shaft towers a one-wide pillar up the inside of it, so the body finishes standing
  on a column with air on all four sides *and air under all four sides*: plenty of room, nowhere to
  put anything. A first attempt at this checked only that a neighbouring cell was empty, reported
  "already room", and the craft failed anyway with the same `脚边没有可放置的空位` — which promptly
  dropped a run back to WOOD_TOOLS and was caught by the freshly-raised floor within one run of
  raising it. The test is now "empty **with something under it**", and the remedy is to step off the
  pillar rather than to dig, bounded at three short legs and recorded as `station.steppingOff` /
  `station.noGround`.
- **A craft needs somewhere to put its table.** The stone rung crafted at the bottom of the shaft it
  had just dug and failed with `需要工作台（背包里有，但脚边没有可放置的空位——先清出一格）` — a
  table in the bag and no free cell to stand it in, because a one-wide shaft has none. It **passed
  one run and failed the next on identical code**, since whether the last course leaves a usable cell
  depends on how the shaft happened to end; that reads as flakiness and is not. The rung now climbs
  out first and crafts on the grass, which is what a player does and needs nothing from the shaft's
  shape. The station searches are also flat rather than cubic — wide in XZ, a few blocks in Y —
  because a station sits on ground the body left a rung ago: a table standing at x=84 was invisible
  to a radius-6 search, so the furnace rung bought another one and ran the ladder out of wood.
- **The journey's exit from its own shaft was a search, and searches do not climb.** Every mining
  rung now digs (honest mining leaves no other way to reach buried stone), so every mining rung has
  to get back out. That exit was handed to the walker as `Goal.YLevel(surfaceY)` on the strength of
  `wd.serverPillarsOutOfAPit`, which leaves a four-deep arena pit in 46 ticks. In the field it
  bought **one block in 6 000 ticks** — `exit.fromY=54 → exit.toY=55` — and the food rung then spent
  its entire 8 000-tick budget re-searching a route out of the hole from `71,55,74`. The run fell
  back to `STONE_TOOLS`, four rungs below the floor.

  Two things differ between the arena and the field, and only one of them was depth. A rung that
  mines sideways at the bottom of its shaft ends up **under its own ceiling**, and `TowerProcess`
  cannot break — under a roof it jumps into rock and reports `stuck (no Y gain)`, which reads like a
  missing capability and is really a missing step in the plan. The ascent is now spelled out the
  way the descent already was: clear `feet+2` if it is solid, tower one course, repeat, with
  `climb.<n>` evidence per course and the builder's own `lastError` recorded if a course with a
  clear ceiling gains nothing.

  The ceiling was not the last step missing. `TowerProcess` waits for `onGround` before it jumps
  and its stuck counter starts at tick zero, so a body still settling out of the mine that preceded
  it spent all sixty ticks of that patience falling and reported `stuck (no Y gain — out of blocks?)`
  while holding thirty cobblestone. Landing first — the same non-steering `HoldStill` the descent
  uses — is what made the exit work: measured `exit.fromY=57 → exit.toY=63`, six courses, six
  cobblestone, alternating "mine the dirt overhead" and "tower into the gap", where the previous
  build managed `53 → 53`. The walker keeps a recorded fallback for what the tower cannot do, and
  `exit.walkerFallback` says when it was needed, because two ways up with no note of which carried
  the body is how a capability quietly stops being tested.

  The stone rung's quota went 20 → 32 with it. The bill was longer than it looked: a stone pickaxe
  (3) plus one cobblestone per course of the exit (the shaft is nine deep) plus the furnace (8) —
  so a rung that came back with nineteen was paying the exit out of the furnace's share.
  `wd.serverTowersOutOfADeepShaft` pins the shape in an arena: nine deep, one wide, with the
  sideways alcove that puts the roof there.

- **The iron rung now walks onto its own drops instead of asking the sweep twice.** Measured:
  `broke 2/8`, `raw_iron=0`, `raw_iron.onGround=2`, `collect timed out after 240 ticks`, with the
  body five blocks away from ore it had broken itself. The sweep's failure is `MineProcess`'s own
  business and has its own sensor (`wd.serverMineHarvestBuried`); the rung, meanwhile, knows exactly
  what it broke, so it reads the item's position out of the world and walks there — three legs, each
  a best-effort settle, with a beat on the spot afterwards because a fresh drop carries a 10-tick
  pickup delay. `pickup.walks` records how many legs it took, which is the number that says whether
  the sweep is getting better or worse.

- **A 3×3 craft can eat the run's only crafting table.** `CraftProcess` places a table when none is
  in reach and reclaims it on the way out, and the reclaim is best-effort by design — a craft is
  never failed over cleanup. The journey's stone rung crafts at the bottom of its own shaft, so the
  run climbed out with `craftingTable=0`, and the furnace rung then sat on 24 cobblestone and
  crafted nothing while reporting only `furnace=0`. The ladder now re-crafts a table before any 3×3
  craft that needs one (`craftingTable.remade` says when it had to) and the furnace rung records
  `craftingTable` and `craft.lastError`, because "the station, the grid, or the process" are three
  different bugs and the furnace count alone separates none of them.

- **The scripted shaft mistook groundwater for its own floor.** `supportUnder` picked the cell
  holding the body up with `!isAir()`, and water is neither air nor a floor. Measured: the shaft
  broke its centre cell, swamp groundwater filled the hole, and from the third pass on the digger
  answered "the support is the water" for twenty-eight consecutive passes — mining a fluid is a
  no-op — while the corner cell actually carrying the body was never touched. It printed "the block
  broke but the body did not sink", which is true and points at the walker. `blocksMotion()` on both
  the picker and the already-open branch turned the same column from FAIL (thirty passes, zero
  descent) into PASS (603 ticks, 21 cobblestone).

  Why the water got in is a second bug, in the survey: `dryCross` certified the column and its four
  cardinals, which is the footprint `DescendProcess` cuts a staircase through. A scripted shaft is
  not a staircase — a player box is 0.6 wide, so a body near a cell edge is held up by a
  *neighbouring* cell and the digger breaks that one too, making the hole up to 2×2 whose walls are
  the ring a cross never looks at. Widened to 5×5; on seed 5471 that moves `firstStone` from
  `(72,59,74)` to `(83,59,76)`.

- **The collect sweep threw away drops it had never walked to.** `Walker.Step.ARRIVED` does not
  mean the goal was reached — it means the path the walker computed ran out, and when A* cannot
  reach the goal it returns a best-effort partial path. `Goal.Block.reached` is an exact cell
  match, so the two disagree freely: measured, `retired 2 drop(s): 0 unpathable + 2
  arrived-but-short` with the body 4.1 and 6.4 blocks from the items it had just given up on.

  An ARRIVED that is not at the goal cell now re-plans, up to three times, before the drop is
  retired. Re-planning is not superstition here: a mine changes the world while it runs — its own
  shaft opens routes that did not exist when the first search failed. The journey's iron rung left
  four drops on the ground under the old behaviour.

- **The server avatar mined through solid rock, and that is why a playthrough could not gather
  buried ore.** `Level#destroyBlock` has no reach check and no visibility check, so the avatar
  broke whatever it aimed at, at any distance, through any amount of stone. The consequence is not
  cosmetic: an ore mined under an intact floor drops its item into a **sealed 1×1×1 pocket**, and
  nothing can ever collect it.

  That pocket is what `wd.serverMineHarvestBuried` had been failing on all along, and two rounds of
  work went into the wrong files first — the walker, then the collect sweep — because the verdict
  said "the drop was not collected" and nobody had looked at the drop's surroundings. Adding two
  fields to the diagnostic ended it in one run: `above=Block{minecraft:dirt}, openSides=0`.

  `ServerPlayerAvatar.breakHold` now refuses a target that is either walled in on all six faces or
  beyond the player's own `blockInteractionRange`. It deliberately does not raycast — vanilla's
  server does not either; it trusts the client's aim and checks distance — so exposure plus
  distance is the honest server-side form of "a client could have aimed at this".
  `wd.serverBreakNeedsReach` pins the contract with three targets at once (sealed, far, adjacent)
  so a fix cannot trade one for another.

  **Blast radius, stated rather than hidden: two scenes were green because of this bug.**
  `wd.buriedOre` mined through the ore's overburden, and `wd.serverEscapeSealedShelter` carved at
  the exit block three courses above the body instead of at the next block up.

- **The miner now peels its own overburden instead of swinging at what it cannot hit.**
  `MineProcess` aimed at the target it wanted; with the reach gate in place that is a swing that
  can never land, and the no-progress watchdog ends up reporting "no reachable target" about ore
  the bot is standing on top of. `firstBreakableToward` walks the segment from the eye to the
  target and returns the first solid block along it the avatar can actually break, and that block
  becomes a **clearing** target — machinery that already existed for leaves occluding a log, so it
  does not count toward the quota, does not seed COLLECT, and re-SEARCHes on completion so the
  newly exposed block is picked up normally. One block per pass, which is what a player does, and
  which also keeps every drop at the bottom of a hole the body can walk into.

  `wd.buriedOre` is **required again**, and `wd.serverMineHarvestBuried` — optional and red by
  design since it was written, the scene that made the journey's IRON rung a coin flip — is
  **required for the first time**. Its diagnosis changed completely on the way: the drops were never
  at the bottom of a hole the walker refused to enter, they were sealed inside rock the avatar had
  no business mining through.

  A target that is **exposed and still unbreakable** is out of range, and range does not improve by
  standing still — so it is retired immediately instead of after the no-progress watchdog's hundred
  ticks. That distinction is load-bearing in both directions. Without the retirement the journey's
  wood rung went from six logs to **zero**: the reach gate had also revealed that the bot harvested
  canopy logs five blocks above its own head, and waiting a hundred ticks per unreachable log ate
  the whole budget before it ever tried the trunk. Without the *exposure* half of the test, the
  deepest of the three ores in `wd.serverMineHarvestBuried` was retired before the peel could
  uncover it. Buried is temporary; far is not.

  `wd.serverEscapeSealedShelter` stays optional. It runs a different digger, which still aims at
  the exit; teaching that one the same lesson is what promotes it back, and the reason is recorded
  at its registration rather than here.

- **One unreachable break cell pinned the whole sweep, on the branch the skip list did not
  cover.** `findCollectGoal` retires drops the collect walker gave up on, and that guard was on the
  item scan only. Once every visible drop was retired the search fell through to the
  `recentBreaks` fallback, which happily handed back a break cell at the bottom of a hole the body
  cannot enter — forever, because the pop test is "within 1.5 blocks" and it never gets there.
  `wd.serverMineHarvestBuried` spent its entire 240-tick budget walking toward a cell already known
  to be dead, then reported `collect timed out`. It now finishes in 121 ticks with
  `collect swept everything it could reach`, which is the truth.

  The same verdict now names what the sweep was doing when it stopped, split by cause:
  `retired 2 drop(s): 0 unpathable + 2 arrived-but-short`. That distinction is the whole diagnosis
  — "the walker will not path there" and "the walker says it has arrived and the item is four
  blocks away" are opposite bugs in different files, and the drop count alone sent two
  investigations to the wrong one.

- **A `ServerWorldDriver` that had ever run a process could never be given another order.**
  `tick()` branches on `process` before it looks at `mineTarget`, and neither `mine()` nor
  `gotoGoal()` cleared it — only `runProcess` cleared the other side. So on any driver with a
  process in its history, every later `mine`/`gotoGoal` was **silently ignored** and the stale
  process ran again instead.

  Nothing reported an error, which is what made it expensive. The old process reached its
  already-satisfied goal, the driver finished, and the caller read that as the mine completing.
  The journey's iron rung scripted a shaft — break the block below, fall in, repeat — and produced
  twelve legs of `shaft.N.broke=grass_block`: the same untouched ground, twelve times, reported as
  twelve successful mines. Two wrong diagnoses came out of that before the evidence line that
  compares the block *after* the mine to the block before it.

  `wd.serverSelfShaftDescends` is the regression test, and its first version would not have caught
  this: a fresh driver mines before it has ever held a process, which is the one ordering where the
  bug cannot appear. It now mines a second course **after** a process has owned the driver.
  Verified by reverting the fix — the scene fails with `deeper=Block{minecraft:stone}`.

- **`MineProcess` mined, then walked away from the harvest — twice over.** Two independent
  ways COLLECT could end with the drops still on the ground, both of which made a mine report
  success while banking nothing.

  *The pickup delay.* A block broken at arm's length drops its item **at the miner's feet**
  with vanilla's 10-tick pickup delay. `findCollectGoal` skips delayed items (walking to one is
  pointless) and its `recentBreaks` fallback pops the break cell the bot is already standing
  on — so one tick after the break both correctly answer "no goal", and COLLECT read that as
  "nothing left" and finished. Mining one iron ore took 24 ticks and banked nothing: ore gone,
  drop on the floor, no error. COLLECT now stands still while a drop inside 2 blocks is still
  counting down, bounded at 20 ticks so the pathological case (nothing is ticking the entity,
  as in every scene that spins its avatar inside one server tick) cannot hang.

  *The short quota.* Asking for four ores where the vein holds two returned straight out of
  SEARCH — `st.mine.reset(); return true` — so COLLECT never ran at all and both drops were
  abandoned. "I got nothing" where the truth was "I got two". The quota now decides how long to
  keep looking and never who owns the harvest; the short-quota `lastError` still reaches the
  caller, because `reset()` preserves it.

  *The arrival that was not one.* The sweep walked to a goal looser than vanilla's pickup reach
  and then stood on it. Measured: `lastStep=ARRIVED`, a drop **1.6 blocks away**, and the whole
  240-tick collect budget burned without touching it — the magnet reaches about 1.4 blocks
  (bounding box inflated 1.0), so "adjacent to the drop's cell" is not close enough. The goal is
  the drop's own cell again, which is what a player walks onto.

  *The dead goal that shadowed the live ones.* `findCollectGoal` returns the NEAREST drop and the
  walker's verdict was discarded, so one unreachable drop was re-pathed every tick until the cap
  while every reachable drop behind it went uncollected. `Walker.Step.FAILED`, and "ARRIVED but
  the item is still lying there", now both retire that drop and let the next one through.

  **Why nothing caught any of them:** every mine scene asserted that the target block stopped
  being there. `wd.serverMineHarvest` is the new sensor that owns the other half — PASS means
  items that did not exist before are in the inventory. It runs over **real server ticks** rather
  than an in-body `tickAll()` spin (a drop cannot count down its delay in a level that is not
  ticking), it starts the pickaxe in the bag with dirt in the hotbar so `holdPlaceable` grabs the
  dirt exactly as it does in the field, and it asks for four ores where three exist and spread
  over a circuit, so the short quota, the delay and the sweep are all on its path.

  `wd.serverMineHarvestBuried` is the same circuit with two of the three ores under the floor,
  and it is **optional and red**: a drop that falls to the bottom of a hole the avatar dug from
  arm's length is still not retrievable. It is shipped red rather than softened because softening
  it would encode the cliff as the requirement — the mistake `wd.serverSmeltStationOpens` was
  renamed for.

- **`MineProcess` states a terminal verdict.** `BunkerProcess` and `IntentProcess` already stamp
  `goalReached` / `endReason` at every terminal exit, for the reason gap#68-R2 names: a run that
  ends `active:false` with no `lastError` is indistinguishable from one that succeeded. Mine was
  the outlier and is the verb where it hurts most, because breaking a block and acquiring it are
  two different events and only the first was ever reported. The verdict now carries the count
  that was missing — `collect timed out after 240 ticks (broke 3/4, left 2 drop(s) on the
  ground)` — which is one line saying what previously took three playthrough runs to establish.

- **The server avatar can earn advancements — on Fabric.** Two halves were missing and both
  looked free. A body that was never placed through `PlayerList` has an `inventoryMenu` with no
  listeners at all, so `ServerPlayerAvatar` now calls vanilla's own `initInventoryMenu()`; and a
  real `ServerPlayer` calls `containerMenu.broadcastChanges()` once per tick from `doTick`, which
  this avatar's `Player`-shaped tick never did. Neither is about packets — the connection
  discards those — but `ServerPlayer`'s `ContainerListener` fires
  `CriteriaTriggers.INVENTORY_CHANGED` from `slotChanged`, and that trigger is what awards
  `story/root`, `story/mine_stone`, `story/upgrade_tools` and `story/smelt_iron`. Without it a
  server-driven agent could craft a table, mine cobblestone, upgrade its pickaxe and smelt iron
  and earn **nothing**. Surfaced by the journey ladder, which records an advancement per rung and
  reported `not-earned` for every one.

  **`wd.serverAvatarEarnsAdvancement` is green on Fabric and red on NeoForge**, from the same
  common constructor and the same common tick over NeoForge's own `FakePlayer`. The divergence is
  not yet explained and is shipped as a named optional row rather than an assertion nobody sees,
  because a driver whose job is to report a modpack's progression to an agent must not silently
  award nothing on one loader. The scene drives a `LookProcess` for a few ticks purely because a
  registered driver with nothing to do is not ticked at all — which is itself worth knowing: the
  inventory broadcast rides the body's tick, so an item handed to an idle body earns nothing until
  something next runs.

- **A server-side agent could not acquire anything it mined.** Two independent gaps stacked,
  and either alone was enough to make gathering impossible. `ServerPlayerAvatar.breakHold`
  called `Level#destroyBlock(pos, false, fp)` at both call sites — an unexplained literal,
  almost certainly left from when the avatar only ever dug *through* terrain to open a path —
  so a broken block produced no `ItemEntity` at all. And `mirrorPlayerTick()` never ran the
  entity-touch loop from `Player.aiStep`, which is the only route by which
  `ItemEntity.playerTouch` hands a stack to a player, so even a drop that existed could not be
  picked up. Both are now faithful: blocks drop their harvest, and the touch loop is mirrored
  including vanilla's own rate limit on experience orbs (one random orb per tick, the rest
  touched immediately).

  **How this survived 222 green scenes:** none of them ever asserted that an item reached an
  inventory. The one named for it, `wd.serverCombatCollectDrops`, passes when the bot ends
  within two blocks of a drop — `pickedUp || distToDrop <= 2.0` — so it measured that the bot
  walks back to where a drop would be, never that it collects one. The gap surfaced the first
  time something asked directly: the wood rung of the new journey ladder felled its tree,
  watched `MineProcess` meet its quota and enter COLLECT, and ended with zero logs.

  **Blast radius, stated because it is behavioural and not merely cosmetic:** every arena
  where the avatar digs now spawns item entities, and the avatar may finish a scene holding
  what it dug. `holdPlaceable()` selects the first placeable in the hotbar, so a bot that has
  just picked up the dirt it tunnelled through can now *place* where it previously had nothing
  to place. This is what the client path has always done; scenes written against the old
  silent-break avatar are the ones that move.

- **The server avatar picks a tool again.** `ServerPlayerAvatar.selectTool` was a no-op —
  "arena breaks with hand/held; best-tool optional" — and until blocks started dropping their
  harvest it genuinely was optional, because nothing the avatar broke produced anything. It now
  ranks by the client's own rule (correct-for-drops beats fast; equal correctness, faster
  wins), searches the bag as well as the hotbar, and swaps a winner into the selected slot.

  This entry first claimed the fix was load-bearing for *drops*, on the reasoning that
  `Level#destroyBlock` gates them on `canHarvestBlock`. It does not: it passes
  `Block.dropResources` a literal `ItemStack.EMPTY` and never looks at the hand. What
  `selectTool` decides here is break *speed*. The empty bag that prompted the work was a
  `MineProcess` collection bug (below), and the wrong diagnosis is recorded rather than quietly
  edited out because it cost a round of engine changes aimed at the wrong file.
  `BotInteract.selectBestToolFor` could not be reused — it takes a `Minecraft` and lives on the
  client side of the seam — so the ranking is reimplemented, minus its Efficiency lookup, which
  only reorders tools that are already correct.

- **A server-side agent can now use a station: crafting tables and furnaces open.**
  `ServerPlayerAvatar.useBlock` installs the menu the block would have opened when vanilla's own
  route declines to — which it always did, because a fake player's `openMenu` returns
  `OptionalInt.empty()`. `CraftingTableBlock` reaches its menu *only* through `openMenu`, so a
  right-click on a table did nothing and `CraftProcess` sat in `OPEN_WAIT` until it timed out.
  Both this method's comment and `CraftProcess`'s called that a "capability cliff" and left it,
  which meant **the server agent could craft only what fits the 2×2 inventory grid** — and
  every rung of a playthrough above planks (pickaxes, furnace, buckets, flint and steel) is
  3×3.

  Deliberately placed in `ServerPlayerAvatar` (common) rather than by un-overriding
  `AvatarFakePlayer.openMenu`: that class is the *Fabric* body, while NeoForge injects its own
  `FakePlayer` through `ServerAvatarBodies`. Fixing it there would have fixed one loader and
  left the other timing out. Vanilla's `initMenu` is skipped — it attaches a slot listener and
  a synchronizer, both of which exist to send packets to a screen this body does not have, and
  both are private on `ServerPlayer`. Everything that matters is server-side and untouched:
  `CraftingMenu.slotsChanged` still recomputes the result, `clicked` still moves stacks, and
  closing still returns what was left in the grid.

  Two scenes had encoded the cliff as the requirement and are inverted with it:
  `wd.serverCraftTableReclaim` used the guaranteed craft failure as its vehicle for
  reclaim-on-failure and now asserts reclaim on the success path (plus that a pickaxe was
  actually made); `wd.serverSmeltCliff` → **`wd.serverSmeltStationOpens`**, which now asserts
  the furnace opens and takes its load rather than that the process degrades gracefully. Both
  loaders' dedicated gates are GREEN after all three fixes, with the only non-canary failure
  still the known optional sensor `wd.vineOverWaterClimb`.

### Added
- **A server-agent body that JOINS the server, behind `-Dworlddriver.realPlayerBodies=true`.**
  Every gap the playthrough ladder found in the headless agent had one shape: vanilla does the
  thing inside a method a fake player never runs, and the fix was to hand-copy one more piece of
  `Player.tick()` into `ServerPlayerAvatar.mirrorPlayerTick()`. That list only grows, because it
  is a re-implementation maintained by discovering what is missing.

  A `FakePlayer` is a `ServerPlayer` that was never *placed*. `PlayerList.placeNewPlayer` is what
  attaches the inventory-menu listener that fires `INVENTORY_CHANGED`, loads the profile's
  `PlayerAdvancements` and points it at the body, puts it in `ServerLevel.players()` so the level
  keeps ticking and mobs can see it, registers it with the `ChunkMap` so it loads what it walks
  into, and fires the loader's login event that modpack mods hook. None of that is reachable by
  copying methods. `JoinedPlayerBodies` installs into the existing `ServerAvatarBodies` seam, so
  the 222 dogfood scenes and the journey ladder become an A/B harness rather than an argument.

  Measured on seed 5471, same ladder, same rung (`FURNACE`), zero staging both runs:

  | ladder evidence | fake body | joined body |
  |---|---|---|
  | `advancement.root` at WOOD_TOOLS | not-earned | **earned** |
  | `advancement.mine_stone` at STONE_TOOLS | not-earned | **earned** |
  | `advancement.upgrade_tools` at STONE_TOOLS | not-earned | **earned** |

  The hand-copied `initInventoryMenu()` was enough to make a synthetic scene
  (`wd.serverAvatarEarnsAdvancement`) pass and did nothing for the actual playthrough. Joining
  fixes it everywhere with no per-criterion work — which is the argument for the whole approach.

  It also closes the loader divergence that entry left open. `wd.serverAvatarEarnsAdvancement` was
  green on Fabric and red on NeoForge off the same `:common` constructor and the same `:common`
  tick — NeoForge's own `FakePlayer` simply would not report a criterion. Joined, it passes on both.
  The explanation is the same one line: a body that was placed does not need either loader's fake
  player to behave.

  The NeoForge join needed one thing Fabric's did not. Vanilla's path never touches
  `Connection.channel()` — every reach for the wire goes through `send`, which this class swallows —
  but NeoForge stores the connection type as a **channel attribute**, so `placeNewPlayer` died on
  `channel().attr(...)` and took the whole armed suite down to 76 executed scenes. There is no
  setter for that field and `channel()` is NeoForge's accessor rather than a vanilla method, so it
  cannot be overridden from `:common`; the connection instead registers itself on an
  `EmbeddedChannel`, whose `channelActive` is what assigns the field. The channel's tail discards
  and completes each write, because `EmbeddedChannel`'s default is to queue outbound messages
  forever — a silent leak in place of a loud crash.

  Both gates GREEN armed, with coverage identical to the unarmed baseline: Fabric 208 executed /
  20 skipped, NeoForge 209 / 19.

  One trap worth recording because it nearly got reported as a win. Scenes already dispose their
  bodies with `fp.discard()`, which is enough for a fake player and not enough for a placed one:
  `PlayerList` keeps its own list, so the first armed run logged 79 joins and 0 departures. Those
  corpses satisfied `ctx.player()`, and thirteen scenes that should have skipped ran against one —
  reading, at a glance, as "joining bought 13 scenes of coverage". It bought none; `JoinedBody`
  now leaves the player list when it is discarded, and the suite reports exactly the coverage it
  did before (208 executed / 20 skipped, GREEN).

  Off by default, and deliberately half-finished: `JoinedBody.tick()` is still a no-op because
  `ServerPlayerAvatar.step()` integrates locomotion by hand and vanilla's `aiStep` would integrate
  it a second time. The second half is teaching the driver to write inputs (`xxa`/`zza`/`jumping`)
  instead of positions. Until then a joined body has vanilla's wiring but not vanilla's tick, and
  anything derived per-tick inside `Player.tick()` — the attack-strength ticker, for one — stays
  frozen.

- **`wd.journey*` — the playthrough ladder: worlddriver asking whether its own API can finish
  the game.** Twenty rungs from an empty inventory at world spawn to a dead ender dragon, run
  as one continuous chain over one body in one world. Every other scene family asks whether a
  verb works; this one asks the question they add up to and none of them answered.

  Four rules make its results mean something. **One run**: stages are chapters sharing state
  through `JourneyLedger`, not independent tests, so `IRON` means ore this body mined with a
  pickaxe it crafted from wood it cut. **Nothing staged**: no give, no setblock, no fill, no
  teleport — and the claim is measured (`JourneyLedger.stagingCalls()`), not asserted. **Every
  step scripted** against landmarks surveyed from the fixed seed 5471 (`JourneyRoute`), so a
  failure names the driver failing to execute a correct plan rather than a planner failing to
  find one. **The frontier fails freely**: rungs ahead of the engine ship optional, and
  `JourneyLedger.FLOOR` is the single number the verdict scene ratchets against.

  Off by default — a playthrough is hours where the gates are minutes — behind
  `-Dworlddriver.journey=true` and `:fabric:runJourneyServer`, which provisions its own run
  directory, forces the seed, and **deletes the world first** (a playthrough plays the world,
  so run 2 would otherwise begin with run 1's tree already felled). `wd.journeyArmed`
  registers in every run, including the six gates, so a family that silently stopped
  registering shows up as a changed rung count in five minutes rather than hiding behind a
  journey nobody ran.

  Current height on seed 5471 (spawn is a swamp): **`FURNACE`** — recon, spawn, wood, wooden
  tools, stone tools, a hunted cow and a crafted furnace, all in one unbroken run with zero
  staging calls. The floor was ratcheted three times getting there (`WOOD_TOOLS` →
  `STONE_TOOLS` → `FOOD`), each time in the change that first ran that rung green.

  **A prerequisite is not an order.** Every rung blocks everything above it, so a rung in the
  middle of the list asserts that nothing above it can happen first — which is false for `BED`.
  A bed is a durability keystone (it moves the spawn point so a death does not undo the run) and
  nothing on the road to the dragon needs one; on this track it is doubly irrelevant because the
  body cannot die. It mattered because of terrain: seed 5471's swamp holds cows and frogs but no
  sheep, so wool means a long walk. Left in the line, "could not find a sheep" would have blocked
  iron, the portal and the whole nether. `JourneyStage.requires()` and `criticalPath()` make it a
  side rung — skipped without blocking, and not counted toward the height.

  **A surveyed coordinate is not yet a plan.** Three rungs were written as "go to where the
  resource is", and all three were wrong in the same way. `Goal.Near(target, 3)` judges 3D
  distance, so aimed at a log five blocks up it tells a bot standing at the foot of the tree it
  is four blocks short and sends it climbing, and aimed at an ore seven blocks down it reports
  "could not reach the iron" about a bot standing on top of it. Wood passed for as long as the
  pathfinder happened to pillar in time and then, unchanged, spent 1304 ticks ending nine blocks
  off. Navigation now approaches the **column** (`Goal.XZ`) on all three, and reaching up or down
  is left to the verb whose job it is.

  The iron rung needed the same correction one level further out. Seed 5471's *nearest* iron is
  under a swamp pond, and no amount of driver is going to sink a shaft through standing water —
  `DescendProcess` inspected its four cardinals and its own column, found every one wet, and
  refused, which is the correct behaviour and makes the coordinate the bug. Surveying a dry
  descent column separately then produced a point 18 blocks away, trading a flooded shaft for a
  long blind tunnel. `JourneyRoute.nearestUnderDryGround` asks the two questions together — the
  nearest ore whose own column *and its four cardinals* are dry the whole way down, which is the
  footprint a staircase occupies — and answers with an ore 26 blocks out that the shaft lands on.
  A survey that only records where things are produces plans nothing can execute.

  **`IRON` has been climbed — and is deliberately not the floor.** A run took the ore, smelted it
  and finished holding two ingots, with nothing staged. The next run of the same code failed it.
  The cause is known and has a sensor: this seed's iron is four blocks under its surface, and a
  drop at the bottom of a hole the avatar dug is not retrievable yet
  (`wd.serverMineHarvestBuried`), so the rung turns on where the drop happens to land. `FLOOR` is
  therefore `FURNACE`. A floor is a claim that a rung WORKS, not that it once worked; ratcheting
  onto a coin flip would make every later red row unreadable.

  The explicit descent step is gone with it. `DescendProcess` was the right verb on paper — its
  own javadoc argues a veteran digs a staircase rather than asking A* to price a shaft — and on
  this ground it walked the body nineteen cells sideways for one block down and reported "no safe
  descent stride (all cardinals + own column wet/hazard/unbreakable)". A staircase needs somewhere
  to step INTO and a swamp does not have it. The rung passed in spite of that step, not because of
  it; the limitation is recorded and the plan no longer depends on it.

  `wd.journey01Recon` doubles as the staleness guard — it re-derives every baked coordinate and
  fails when one moves, because a stale survey does not report itself, it reports "the bot could
  not gather wood".
- **Scenes run in a world StageWright holds still, and the two rigs that used to hold it
  still for themselves stopped doing so.** The suite pins `dayTime` to a frozen midnight and
  turns off `doDaylightCycle`, `doWeatherCycle` and `doMobSpawning`, announcing the list at
  suite start and in the results header. This suite finishes inside `dayTime`≈130 — sunrise,
  exactly where sky brightness crosses the threshold vanilla dice-rolls against to decide
  whether a sun-sensitive mob ignites — which is why `wd.serverCombat`,
  `wd.serverCombatCollectDrops` and
  `SimProbes.probeSwing` had each independently grown a defence against the sun. The first two
  now say nothing about time at all; `probeSwing` keeps its fire resistance because a caller
  that legitimately asks for `Clock.NOON` must not get a different number out of it.
  `pack.runsAtTheFrozenNight` / `pack.runsAtTheClockItAsked` assert the pin and the override
  from inside a scene rather than trusting the header that announces them.
- **`BotConfig.keepTickingUnfocused` (default true) — a driving bot no longer gets paused
  by an alt-tab.** Vanilla singleplayer pauses on lost focus; for a bot mid-task that stops
  the world partway through a goto/mine, and the `PauseScreen` it opens then sits
  *underneath* every later screen assertion. The second effect is the expensive one: one
  focus slip during a T1 run turned the 1-failure baseline into 5 unrelated-looking
  failures (`10_client` "screen should be null after close" — the pause menu was behind the
  inventory; `12_use_item`; and both mob scenes, because a paused world advances no ticks).
  Nothing in those messages mentions focus.

  Scoped like the `MouseYield` handshake it sits beside: applied only while a process owns
  the tick, with the human's own `options.pauseOnLostFocus` handed back on the falling edge
  and on client shutdown (Minecraft saves `options.txt` on close, so a force-quit mid-drive
  would otherwise persist the override into their real settings). Only the *automatic*
  focus-loss pause is suppressed — an Esc menu the human opened is never touched.
  `scripts/stagewright/t{1,2}.py` also seed `pauseOnLostFocus:false`, since the client-face
  validation scripts drive the client with no process running and the mod-side setting does
  not cover them.

### Changed
- **BREAKING (module layout): StageWright now depends on WorldDriver, not the reverse — and
  the driver's jars no longer contain it.** `:common` had
  `implementation project(':stagewright-common')` in its **main** source set, so both shipped
  jars carried 25 StageWright entries: the harness, the scene API, a JSONL results writer.
  Every other oddity in that seam was downstream of it — the bundling meant a worlddriver-only
  install had nothing to arm the harness, so the loader entrypoints forwarded server lifecycle
  in ("UNCONDITIONAL", by their own comment); but `stagewright-{fabric,neoforge}` already
  registered those same events themselves, so both paths fired and `StageWrightCommon` grew an
  `if (armed) warn` guard; and `stagewright-common` needed `ToolCatalog`, which would have been
  a cycle, so `StageWrightVerbHook` was invented to invert it.

  Reverted at the root instead. `stagewright-common` now depends on worlddriver's `:common`;
  worlddriver depends on StageWright only from its `testmod` source set, which keeps the Gradle
  task graph acyclic without needing a separate `stagewright-api` artifact.

  - Both worlddriver jars now contain **zero** stagewright entries.
  - `StageWrightVerbHook` and its `META-INF/services` file are **deleted** — StageWright calls
    `ToolCatalog.registerVerb` directly.
  - `TestRunVerb` / `TestResetVerb` / `TestInputVerbs` move from
    `net.magicterra.worlddriver.bot.stagewright` (a package in the driver's production tree,
    named after its test framework) to `net.magicterra.stagewright.verbs`. That package is now
    absent from worlddriver's main entirely, retiring the JPMS split-package hazard that forced
    the scenes into a `.scene` sub-package.
  - `WorldDriverCommon.ensureRpcUp` no longer registers `mc.test.*`. **A server without
    StageWright installed has no `mc.test.*` surface at all** — a stronger gate than the
    system property it replaces.
  - Dev runs get `modLocalRuntime project(':stagewright-<loader>')` so `dogfoodServer` /
    `stagewrightClient` / `t2Server` boot with both mods side by side, as a production install
    would. Never published, never bundled — the build-graph equivalent of `testImplementation`.

- **The StageWright orchestrators moved out of this repo; `scripts/stagewright/` now holds
  shims.** Every documented gate command is unchanged — `python scripts/stagewright/t0.py
  --loader fabric …` still works — but `t0`/`t1`/`t2`/`instrument`/`instrument_client`/`pool`
  are ~25-line delegations to a StageWright checkout, expected as a sibling directory
  (`../stagewright`, override with `STAGEWRIGHT_HOME`). What stays here is consumer data: the
  per-loader `expected-scenes-*.txt` manifests.

  The orchestrators used to derive the repo root from their own `__file__`, which after the
  move would resolve to StageWright's tree and silently drive the wrong build. They now take
  `--project-root` (falling back to `$STAGEWRIGHT_PROJECT_ROOT`, then the cwd), and the shims
  pin it to this repo so a gate can never be aimed at whatever directory you were standing in.

  Two gate defects surfaced while proving this, both of which had been reporting success
  without checking anything:
  - t0's "shipped per-loader manifests agree" compared two manifests via a helper that
    returns an empty list for a *missing* file, so `not []` passed. It is now tri-state and
    reports SKIP when the manifests are absent — which is what StageWright standing alone
    now correctly says, and worlddriver still says PASS.
  - t1/t2 resolved `TESTKIT_DIR` once at import from the pre-`--project-root` value, so
    `--project-root` moved the run dirs but left the world-template cache behind — the
    dirty-world failure mode, arriving silently. Resolved lazily now.

- **BREAKING (build): StageWright is no longer a subproject of this build — it is a
  published dependency.** `settings.gradle` no longer includes `stagewright-{api,common,
  fabric,neoforge,junit}`, `stagewright/` is deleted from this repo, and the framework
  arrives as artifacts:

  | consumed as | coordinate | why that face |
  |---|---|---|
  | testmod compile | `net.magicterra:mc_stagewright-api:<ver>:dev` | named mappings; not a `mod*` configuration, so loom must not remap it |
  | dev-run classpath | `net.magicterra:mc_stagewright-<loader>:<ver>` | a `mod*` configuration, so loom remaps intermediary → named |
  | gradle tasks | plugin `net.magicterra.stagewright:<plugin-ver>` | was `includeBuild('stagewright/gradle-plugin')` |

  Versions are `stagewright_version` / `stagewright_plugin_version` in `gradle.properties`.
  The two are separate because the plugin carries no Minecraft classpath and does not move
  with the Minecraft version.

  **Bootstrap order matters and is not discoverable from an error message.** The
  dependency runs both ways — `stagewright-common` compiles against `worlddriver-common`,
  and this repo's testmod compiles against `mc_stagewright-api` — so a fresh clone must:
  publish `worlddriver-common` first (this repo's **main** source set has never needed
  StageWright, which is what makes the cycle only apparent), then publish StageWright, then
  build here. The sequence is written out at the top of `../stagewright/build.gradle`.
  Skipping the first step fails on an unresolved `worlddriver-common:<ver>:dev`.

  Both shipped jars still contain **zero** StageWright entries, and `modLocalRuntime` is
  still never published and never bundled — only its source changed, from a project
  reference to a coordinate.

### Removed
- **BREAKING (RPC): the YAML GameTest harness is retired — `mc.test.yaml` is gone.**
  It was the driver's *second* in-game test system, living alongside StageWright's
  Scene suite, and the reason it existed had already expired: its own javadoc said
  "the same `YamlTestInterpreter` also backs the `@GameTestGenerator` hook", but
  `@GameTest` was retired in P4-final. Meanwhile it squatted on the `mc.test.*`
  namespace granted to the StageWright runtime — `ToolCatalog` carried an explicit
  "grandfathered" carve-out for it, which is a deferred conflict, not a resolved one.
  Confirmed with the owner that it had no consumers.

  Removed: `test/yaml/{YamlTestInterpreter,YamlTestLoader,YamlTestSpec,AssertKind}`,
  the `mc.test.yaml` route + hidden `ToolSchema`, `data/worlddriver/gametests/`
  (`index.txt` + `smoke_place_observe.yaml`), the `34_yaml_gametest.js` validation
  script, and `docs/yaml-gametest.md`.

  Consequences worth knowing:
  - **`snakeyaml` is gone from both shipped jars** — the harness was its only
    consumer, so the Jar-in-Jar nesting, the `forgeRuntimeLibrary`/`include` wiring
    and `snakeyaml_version` all went with it. Verified: 0 yaml entries in either jar.
  - **`ToolCatalog.HIDDEN_TOOLS` is now empty**, and that is a state rather than a
    leftover: the driver owns no hidden verb any more. Every live hidden verb
    (`mc.test.run` / `mc.test.reset` / `mc.test.input.*`) belongs to StageWright and
    arrives via `registerVerb(..., .asHidden())`. The list stays as the declaration
    site for a driver-owned one, because `baselineNames()` folds it in — an entry
    there is protected from `registerVerb` shadowing, an EXTRA-registered one is not.
  - **`mc.test.*` now has exactly one claimant.** The grandfather clause is deleted
    from `ToolCatalog`, `stagewright/README.md` and `instrument-contract-v0.md`.
  - `ToolCatalogHiddenTest` was deleted with its sole subject. It is not lost
    coverage: `instrument.py`'s check ⑤ pins the same two halves (out of
    `tools/list`; still declared + routable + schema-validated) on `mc.test.run`,
    over the live transport rather than a unit-level list.
  - `64_schema_validation.js`'s "additionalProperties(true) accepts unknown keys"
    sub-test was retargeted from `mc.test.yaml` to `mc.bot.playbook`, which is a
    better subject: its openness is load-bearing product behaviour (the params
    object is injected into the playbook script as the `PLAYBOOK` global), not
    harness laxity.
  - `wd.agentRpcSmoke`'s coverage-drift constants dropped by the script's 5 checks:
    dedicated 147→142 (observed), integrated 259→254 (derived — the script was
    unconditional and pure server-side, so it contributed 5 on both topologies;
    the integrated count check is unreachable while `44_craft` fails first).
  - `DriverApi.seedTestArea` keeps its dy=12 clear ceiling. It was raised to +12 for
    this harness's cells, but the mechanism it fixes (a persistent world means one
    stray block poisons the "cell is air" precondition forever) is a property of the
    world, not of the harness, so the headroom outlives the verb that motivated it.

  Gates: build, source-budget, t0 fabric, t0 neoforge, t2, `instrument --loader
  neoforge` all GREEN. t1 RED with exactly the unchanged pre-existing baseline
  (`wd.vineOverWaterClimb`; `wd.agentRpcSmoke` via `44_craft`).

### Changed
- **Internal: the `Agent*` class names were carrying three unrelated meanings.**
  Follow-up to the WorldDriver rename below. `Agent` meant the API façade in
  `api/`/`model/`, the controlled server-side body in `bot/sim/`+`bot/movement/`,
  and the Rhino layer in `script/` — so a single replacement would have produced
  things like `ServerWorldDriverManager`. Split by meaning instead:

  | Was | Is |
  |---|---|
  | `AgentApi`, `ClientAgentApi(Impl)`, `AgentEvent` | `DriverApi`, `ClientDriverApi(Impl)`, `DriverEvent` |
  | `ServerAgentManager`, `ServerAgentBodies`, `FabricAgentBodies`, `ServerAgentCommand` | `Server*`/`Fabric*` + `Avatar…` (joins the existing `ServerPlayerAvatar` vocabulary) |
  | `AgentFakePlayer`, `AgentInput` | `AvatarFakePlayer`, `AvatarInput` |
  | `AgentScriptManager`, `AgentContextFactory`, `AgentClassFilter`, `AgentEvents`, `AgentTest` | `ScriptManager`, `ScriptContextFactory`, `ScriptClassFilter`, `ScriptEvents`, `ScriptTest` |

  `ScriptTest` is bound into the Rhino scope under its new name, so every
  validation script calls `ScriptTest.run(...)` now. No JSON field or RPC method
  name changed — this is class names only.
- **BREAKING (scripts): the Rhino global `Agent` is now `Driver`.** Every in-game
  script and every `mc.script.eval` payload that said `Agent.invoke(...)`,
  `Agent.bot.*`, `Agent.observe.*` … must say `Driver.*`. The definition lives in
  the canonical `prelude.js` and all 60+ bundled validation scripts follow it.
  `Agent` was the last place the old positioning survived in a public surface: the
  scripts calling it are not agents, they are callers of the driver — same reason
  `AgentApi` became `DriverApi`.

  The bundled scripts also moved from `data/worlddriver/scripts/agent_validation/`
  to `.../scripts/validation/`.

  Note that `Agent` remains the right word for the *consumer* — the L2 LLM layer
  in the design docs, and `gpt-player`'s own `Agent` class, are untouched.
- **BREAKING (naming): the mod is now `WorldDriver` and the test framework is
  `StageWright`.** The old names described the consumers, not this layer. This mod
  is not an agent and not a test tool — it is to Minecraft roughly what chromedriver
  is to Chrome: a control surface driven by an LLM agent, by StageWright, or by a
  hand-written script. Every identifier that carried the old product name moved:

  | Was | Is |
  |---|---|
  | `mod_id`/`archives_name` `agent_driver` | `worlddriver` |
  | `net.magicterra.agent.**` | `net.magicterra.worlddriver.**` |
  | `net.magicterra.testkit.**` | `net.magicterra.stagewright.**` |
  | `AgentDriver*` / `Testkit*` classes | `WorldDriver*` / `StageWright*` |
  | `-Dagent.*` (16 properties, incl. `mcpPort`/`rpcPort`) | `-Dworlddriver.*` |
  | `-Dtestkit.autorun` / `testkit.endpoint` | `-Dstagewright.*` |
  | `<loader>/run/agent-{mcp,rpc}.port` | `worlddriver-{mcp,rpc}.port` |
  | scene prefix `ad.*` | `wd.*` (all 164) |
  | data namespace `data/agent_driver/` | `data/worlddriver/` |
  | gradle plugin id `net.magicterra.mc-testkit` | `net.magicterra.stagewright` |
  | DSL block `testkit { }`, `-Ptestkit.loader` | `stagewright { }`, `-Pstagewright.loader` |
  | tasks `testkitServer/Client/E2E` | `stagewrightServer/Client/E2E` |
  | `mc-testkit/`, `scripts/testkit/`, `docs/testkit/` | `stagewright/`, `scripts/stagewright/`, `docs/stagewright/` |
  | results file `testkit-results.jsonl` | `stagewright-results.jsonl` |
  | subpackage `…worlddriver.bot.testkit` | `…worlddriver.bot.stagewright` |
  | plan docs `2026-07-*-testkit-*.md` | `2026-07-*-stagewright-*.md` |

  **Existing worlds are unaffected** — this mod registers nothing into vanilla
  registries (no blocks, items or entities), so no save data references `agent_driver`.

  The orchestration contract's results filename moved with everything else. It is
  the one name an out-of-tree consumer reads off disk, so it would normally be held
  back — but every consumer is in-house, so a coordinated break was cheaper than
  carrying a second vocabulary forever. Pass `--results <path>` explicitly if you
  have a runner pinned to the old name.

  Downstream: `-Dagent.mcpPort`/`-Dagent.rpcPort` are gone, so any launcher, IDE
  run config or script that pinned the ports must switch to `-Dworlddriver.*`;
  readers of the port files must switch to `worlddriver-rpc.port`, and readers of
  the results file to `stagewright-results.jsonl`.
- **BREAKING (wire): an event's `data` is now a value, not always a string.**
  `DriverEvent.data` was declared `String`, so the 20 structured emitters all
  pre-encoded with `JsonCodec.encode(map)` and the payload shipped as JSON escaped
  inside a JSON string (`"data":"{\"phase\":\"sunset\"}"`). That made the field an
  undiscriminated union — a scalar payload (`block.place` → a block id) and a
  document (`time.phase` → `{phase, dayTime}`) were both just strings, and nothing
  on the wire said which. Emitters now pass the value and the codec encodes it
  once: structured events carry an object, scalar events keep their bare string.
  Affects `mc.observe.eventsSince`, `mc.wait.event`, and the push notifications on
  both transports. **If you `JSON.parse` an event's `data`, remove that call.**

  This was not cosmetic. `gpt-player` detected nightfall with
  `isinstance(e["data"], dict)`, which the escaped string made permanently false —
  its dusk interrupt never fired, the failure its own comment calls "the #1
  historical killer". That consumer now works unchanged; the one that compares
  `data == "minecraft:player"` (a scalar payload) is unaffected.

### Fixed
- **The driver's test arena had no chunk ticket, so its entities existed only while somebody
  stood next to it.** `seedTestArea()` builds at the absolute origin `0,200,0`, which is not
  any scene's arena — `StageWrightHarness` force-loads a window around each *scene* origin
  (hard rule #11) and that window never covers this one. Block writes load the chunk they
  touch on demand, so the terrain was always right; `Level#getEntities` only sees loaded
  entity sections, so the animals and the summoned props were silently not there. What the
  suite reported was `the two seeded props are there, got 0 non-player rows of 0` and
  `exactly the 2 tagged stands, got 0` — i.e. it accused the entity query and
  `execute if entity` of bugs they did not have.

  Both NeoForge client topologies hit it, at opposite ends of the same suite and therefore on
  different checks each run, which is what made it read as flakiness: `05_query` failed before
  the player's teleport onto the pad had promoted the chunk, and `58_query_type` failed after
  `40_scheduler`'s goto had walked them 137,000 blocks away from it. Fabric passed on identical
  code by timing alone.

  `seedTestArea` now takes a non-persistent region ticket around the origin (ENTITY_TICKING out
  to ±2 chunks, covering both the ±20 clear box and the suite's ±16 query radius), drives the
  load to completion before it writes, and **reads its own props back before returning** —
  throwing if the arena it just reported seeding does not hold them. Every earlier way this
  could fail was silent: both `EntityType#create` calls are null-guarded and `addFreshEntity`
  can decline, and none of that reaches the person reading a test report.

  `58_command_result_query_type.js` now asserts its two `summon`s succeeded. A check that
  ignores the return value of its own fixture can only ever describe the symptom.
- **`wd.gearScope` failed at random because its target was on fire.** The scene reported
  "rig broken: a bare-handed swing dealt no damage at all" on roughly one run in three,
  which read as a driver regression and is not one. Arenas only began ticking entities on
  2026-08-05 and the harness does not pin world time, so the probe's zombie — NoAI, under
  open sky — ignites on a per-tick dice roll (`Zombie#aiStep` → `isSunBurnTick`). That is
  the whole of the intermittency. One fire tick then refuses the entire measurement: inside
  i-frames vanilla only lets a hit through when it *exceeds* `lastHurt`, and a bare fist's
  1.0 does not exceed a fire tick's 1.0, so `probeSwing` returned a flat 0.

  The target now carries fire resistance, which keeps the burn out of the damage math
  without touching melee (`FIRE_RESISTANCE` is read by `isInvulnerableTo`, never by
  `actuallyHurt`), and its i-frames are zeroed at the instant of the swing so residue from
  *any* source cannot refuse it. The avatar had this protection all along via
  `grantWaterEffects`; only the target went without.

  A/B'd against the failing state injected deterministically, so the "before" leg fails
  every run instead of one in three. Before: `bareHand=0.0`, `ironSword=4.92` — the sword
  showing the same rule from the other side, `6.0` less `lastHurt`. After, same injection:
  `bareHand=0.94000053`, `ironSword=5.9040003`, the exact values this scene has always
  recorded. With the injection removed the new diagnostic never fires, so the burn is not
  merely survived — it no longer happens.

- **The walker could not break a single block on a client. Every dig site now drives the
  destroy directly.** The seven break sites under `bot/movement/` did `breakHold(true)` and
  waited for vanilla's `continueAttack → continueDestroyBlock` pipeline, which is gated on
  `mouseHandler.isMouseGrabbed()` — never true for a driven client. The processes were fixed
  for this a day earlier; the walker was not, and its one direct drive sat behind
  `StickyDig`'s ray-miss latch, which only arms after the crosshair has *wandered off* the
  target. A dig aimed correctly therefore never reached it: the bot stood against the block
  holding an attack key that did nothing, forever.

  Measured, same rig both ways — a goal cell sealed inside a solid dirt shell so the only
  route in is through one block. Before: `goto` awaited its full 60 s, `completed=false`,
  both door cells still dirt, bot parked at x=15.26 against the wall. After: arrived in
  4.6 s, the two door cells air, bot at x=18.34 inside. Neighbouring shell cells untouched —
  it digs the doorway it needs, not a hole.

  `Walker.avatarDig` is now the only way these sites break: it holds the key *and* drives the
  destroy, so the pair cannot be half-written at a new site. `StickyDig.direct` no longer
  decides *whether* to drive — only whether to release the key, which is what it was really
  for. `Avatar#continueDestroy` gained a same-cell-same-tick guard, because two walker phases
  can now aim at one cell in a tick and each call advances vanilla's break by a tick's worth.

  No server-side behaviour changed at all: `ServerPlayerAvatar` inherits `continueDestroy` as
  a no-op, which is exactly why all 180 `wd.server*` scenes passed throughout and could not
  have caught this. Both t0 gates re-run GREEN, byte-identical outcomes.

- **26 `.pyc` files were tracked, so `git status` was never clean.** `.gitignore`
  had covered `scripts/**/__pycache__/` for a long time, but it was added *after*
  the bytecode had been committed and an ignore rule does nothing for a tracked
  file. The cache spanned three interpreter generations (`cpython-312` from the
  Linux host, `313`/`314` from a Windows checkout), so merely running the pmcs
  scripts under a different Python rewrote them and they showed up as modified —
  build output presenting itself as work (hard rule #5). Untracked with
  `git rm --cached` (files left on disk) and the two `scripts/`-scoped globs
  replaced by repo-wide `__pycache__/` + `*.py[cod]`, which also covers
  `path-replay/` without relying on its nested `.gitignore`.
- **`rpc.py` waited out its timeout on errors the server had already explained.**
  `RpcServer` answers a request too malformed to carry an id with
  `{"id": null, "error": "parse: …", "code": -32700}`, and its class doc states the
  demux rule: the `id` **key** is on every response and absent from every
  notification. `call()` matched with `msg.get("id") != rid`, so an id-less error
  failed that test, hit the `continue`, and blocked on `recv()` until `--timeout`
  — the tool reported a timeout while the server had sent the exact reason. It now
  skips frames with no `id` key (notifications), accepts `id: null` as its own
  (exactly one request is ever in flight on this client), and appends the JSON-RPC
  `code` to the error line. `event_tail.py` goes through the same `call()`.
- **A comment claimed a use-key ownership that does not exist.** `BotApiImpl`'s
  `processOwnsUseKey` said "the only process contender is BuildProcess (PLACING) — it
  owns the key then". Six process kinds answer `"builder"` (Build/Bridge/Tower/
  Backfill/BboxFill/Farm), and none of them presses `keyUse` — they place through
  `gameMode.useItemOn` directly, as the same comment says two lines earlier. The flag
  suppresses the ambient reflexes so their `keyUse` cannot fire a second use-action on
  the tick a builder places; renamed `builderSuppressesAmbients` to say that. Behavior
  unchanged.
- **`:common:test` was writing runtime logs into the source tree.** The test JVM
  runs with the module directory as its working directory (the source-scanning
  tests need that), so log4j2 — configured by Minecraft's own config off the test
  classpath — created `common/logs/latest.log` plus a rolled `.log.gz` per run.
  `.gitignore`'s `*.log` covered the former and not the archives, so they piled up
  untracked and un-ignored, one per test run, inside `common/` (hard rule #5). A
  console-only `common/src/test/resources/log4j2-test.xml` now takes precedence
  over the game's config, so nothing is written at all; `logs/` is also ignored in
  case another working directory produces one.
- **A malformed `mc.events.subscribe` filter failed OPEN.** `types` was read with
  `instanceof List`, so `{"types":"chat.message"}` simply did not match, the set
  stayed empty, empty meant "no filter" — and the caller was subscribed to **every**
  event while its ack said `types:[]`, which reads like the opposite. A non-string
  entry was dropped just as quietly. Both now return `-32602`. The ack also carries
  `allTypes`, because an empty `types` cannot say on its own whether it means "all"
  or "none", and that ambiguity is what the silent path led into. Event type names
  stay unvalidated on purpose — scripts mint their own via `mc.events{op:'emit'}`
  and watcher `emitAs`, so the set is open-world and a typo still yields silence.
- **The WebSocket transport silently dropped requests over 64 KiB.** `McpServer`
  capped a POST body at 8 MiB and documented it; `RpcServer` never set a frame size
  and inherited Netty's 64 KiB default, so the same `DriverApi` call succeeded on one
  transport and killed the connection on the other at 128× less payload — with no
  JSON error, because a frame that never assembles carries no id to answer. Both
  limits now come from `TransportLimits.MAX_REQUEST_BYTES` (8 MiB, override with
  `-Dworlddriver.maxRequestBytes=N`, replacing the MCP-only `agent.mcp.maxBodyBytes`).
  `RpcClient` gets the same ceiling on inbound frames, where it matters just as
  much: responses are the big direction (`mc.client.screenshot` returns base64
  image bytes) and the 64 KiB default would have turned an oversized reply into a
  call timeout.
- **One stalled MCP SSE client no longer freezes the whole event system.**
  `McpServer.onEvent` wrote each SSE socket inline, on DriverApi's *single*
  event-dispatch thread — the one every listener shares. A client whose TCP receive
  window had filled parked that thread inside `os.write`, taking down every other
  SSE subscriber, **the WebSocket push channel**, and letting the dispatch queue
  (unbounded) grow for as long as the stall lasted. The WebSocket transport never
  had this problem because Netty's `writeAndFlush` is async; the MCP side had no
  equivalent. Each subscriber now has a bounded outbox drained by the HTTP worker
  thread that was already parked on that connection — so the writes moved off the
  shared thread without adding one. Overflow closes the stream instead of silently
  discarding frames: a consumer that misses events cannot tell that it did, whereas
  EOF is loud and recoverable via `mc.observe.eventsSince{cursor}` replay.
  (Unchanged: a client that wedges and never closes its TCP connection still holds
  its own HTTP worker thread — now only its own.)
- **`mutedEvents` is applied once, in `DriverApi`, instead of once per transport.**
  `RpcServer.onEvent` and `McpServer.onEvent` each carried their own copy of the
  same `BotConfig.mutedEvents.contains(...)` line — a policy decision living in two
  transport handlers, which AGENTS.md hard rule #1 exists to prevent, and the shape
  where a third transport is muted only if its author remembers to be. The check
  now runs on the dispatch thread before any listener is called, so the timing is
  unchanged, and muting still suppresses the push only: the event is appended to
  the replay ring first, so `mc.observe.eventsSince` returns it exactly as before.
- **`logging/setLevel` no longer stores a value nothing reads.** The MCP server
  deliberately does not gate driver events on the client's severity minimum (a
  client defaulting to `warning` would silently drop every info/notice event, which
  `onEvent` documents) — but it still recorded the level into a field that was
  written and never read, and the class doc claimed the filter was "honored",
  contradicting the two comments that said it was not. The request is still
  accepted and acknowledged per spec; the dead field and the `EventNotifications
  .rank()` helper that existed only to feed it are gone, and the doc now states the
  actual behavior.

- **WebSocket RPC: a pushed event could be returned as a call's response.** Every
  frame the socket receives shares one queue, and `RpcClient` took whichever
  arrived next as its answer. On a connection that had run `mc.events.subscribe`,
  one pushed `notifications/message` was therefore returned in place of the
  response — no `result` key, so the call quietly yielded `null` — and the real
  response stayed queued, shifting **every subsequent call on that connection by
  one frame**. The client now demultiplexes the way the transport's own class doc
  specifies (a frame with a `method` is a notification; a frame with an `id` is a
  response), matches responses by id, and drops stale ones. In-repo the only
  caller (`RpcBridge`) never subscribes, so nothing shipped was mis-answering;
  `gpt-player/driver.py` and the worlddriver-rpc skill's `rpc.py` already
  correlated by id.
- **WebSocket RPC error frames now always carry `id`, plus a JSON-RPC `code`.**
  The two malformed-input paths (`request must be JSON object`, `parse: …`)
  omitted the `id` key entirely, contradicting the demultiplexing rule the same
  class documents and leaving an id-correlating client to wait out its timeout
  instead of seeing the error; a frame whose id *had* been read lost it too. `id`
  is now always present (explicitly `null` when unknowable) and `code` carries the
  JSON-RPC 2.0 reserved code `McpServer` already emits for the same failure, so
  the two transports finally agree on classification. `error` stays a bare string
  — `gpt-player` and `rpc.py` both read it as one, and reshaping it into MCP's
  `{code, message}` object would break them for nothing.

### Added
- **The `keyUse` acquirer set is pinned.** `keyUse` is the one shared input
  `releaseKeys()` deliberately does not clear — the idle release runs after the
  shield/heal/eat reflexes set it, so a blanket clear would undo them every tick.
  What replaces it is a hand-rolled arbitration (shield > heal > eat, losers release)
  that nothing enforces membership in. A fifth acquirer skipping it either gets
  clobbered mid-action or leaks, leaving the bot walking with right-click held —
  placing blocks, eating its food, drawing a bow it never fires;
  `CombatChain#releaseUseKey` exists because that leak already happened once on the
  combat preempt path. `UseKeyOwnershipTest` fails on a new acquirer file and on
  `keyUse` being added to the blanket release, each verified by injection.
- **Every `mc.bot.setting` key is now checked to have a reader.** `SettingsRegistry`
  already kept the key set, the snapshot, the schema and the docs agreeing about
  which of the 218 knobs exist — nothing asked whether a knob does anything. Since a
  new `BotConfig` field surfaces on the settings API automatically, a flag whose read
  site never landed (or whose behavior was later refactored away, leaving the knob)
  is accepted, echoed back as set, and changes nothing: success signalled all the way
  to the caller. `SettingsConsumerTest` takes the key set from
  `reflectivePrimitiveFields()` — the same enumerator the live surface is built from,
  not a re-parse — and fails on any key nothing reads. All 218 are consumed today;
  verified discriminating by adding an unread knob and by deleting the single reader
  of a real one (`walkerChainMount`).
- **The `WalkerTickCtx` handoff contract is now enforced by a test.** Nine phases
  hand 31 fields to each other through a per-tick struct, in an order only
  `Walker#tickInner` knows; the rule "a phase writes its own product group and
  reads only what earlier phases produced" lived in a javadoc and a hand-derived
  census in `docs/dev/movement-tick-phases.md`. `WalkerTickDataflowTest` re-derives
  that census from source on every test run — reading the phase order out of
  `tickInner` rather than hardcoding it — and fails on a read-before-write, on a
  ctx field with no producer or no later consumer, and on the phase files and the
  driver's call list disagreeing. Read-before-write is the one worth a gate: a
  phase reading a later phase's product gets the zero value on every tick, with no
  exception and no log. The pipeline is clean today; this keeps it that way.
- **Pathfinder cost attribution** (`-Dworlddriver.pathfinderTaxLog=true`). Up to ten cost
  modifiers are summed into every A* edge, several pricing overlapping situations,
  and the search reported one opaque `finalCost` — so when a route surprised you,
  nothing said which tax produced it. Each search now logs a per-tax breakdown in
  two columns: what the taxes charged **during the search** (what shaped the
  decision) and what the **winning path** actually paid; the gap between them is
  the avoidance a tax achieved. Registration goes through one `tax(name, modifier)`
  helper so a new tax cannot be added without a name. The hot loop's arithmetic,
  order and values are unchanged, and the counters sit behind a `static final` flag
  the JIT folds away when off.

  The first run over the 165-scene suite (925 searches) found something the obvious
  version of this instrument would have missed: `submerged`, `vineOverWater` and
  `climbOut` charge thousands of cost units during the search and **zero** on the
  winning path — which is a correctly working avoidance tax, not a dead one.
  Measuring only the final path, as the first cut did, called four of them dead.
  `descendTax` and `padCellTax` by contrast charge nothing at all in any search:
  their inner conditions never hold anywhere in the suite, so two tunable constants
  (`pathfinderDescendCost=40`, `pathfinderLilyPadCellCost=20`), each added for a
  cited live incident, have no test coverage at all.
- **`common/src/test` — a JUnit 5 source set for game-free code**, wired into
  `build`. 27 tests over the transports, all of them covering behavior that could
  previously only be reached through a full dogfood boot — which is why every bug
  in this section survived every existing gate.
- **`scripts/check_scene_arena.py` — scene footprints must fit their forced-chunk
  window.** `StageWrightHarness` force-loads `(2r+1)²` chunks around each scene origin
  (`Scene.withChunkRadius`, default 1 → usable `dx,dz ∈ [-16r, 16r+15]`); building
  terrain outside it still succeeds, so the scene passes most of the time and
  fails when it doesn't, reading as a bot bug. The relation was maintained purely
  by hand in javadoc. Source-only gate: interval-evaluates each body's origin
  offsets across all four terrain idioms in the corpus and reports UNRESOLVED —
  never OK — when it cannot attribute a body's block writes. 164/164 scenes fit.
- **`mc.world.block` — read-only single-cell inspection** `{pos, type, state?,
  light:{block,sky}, blockEntity?}`: blockstate property map (`lit`/`facing`/`half`
  as `/setblock`-style strings), light levels (previously unreadable through any
  surface), and opt-in block-entity SNBT. The verify half of a build→verify loop
  (docs/archive/feedback/2026-06-08 asked for exactly this; every verification used to be
  an `execute if block … run setblock <scratch>` hack). Also exposed to scripts as
  `Agent.world.block/snapshot/restore`.
- **`mc.query` entities rows gain `uuid`, `id`, and `effects`**
  (`[{id, amplifier, durationTicks}]`, living entities only) — the MobEffect-read
  gap external consumers ranked as their single biggest blocker for testing
  effect-based mechanics (docs/archive/feedback/2026-06-04 #4); `filter.is_living`
  drops item/XP-orb rows that polluted health-delta assertions (#6).
- **`mc.query` blocks rows gain `state`** — the blockstate property map, omitted
  for property-less states; the client-MCP fallback rows carry it too
  (docs/archive/feedback/2026-06-08 #2).
- **Server-side `mc.observe.player` now returns `effects`** — the client snapshot
  grew it first, but headless dedicated servers (the main external-consumer
  scenario) read the player through the server path, which still lacked it.
- **Guard scripts 58–61** for all of the above plus the runCommand-outcome and
  entities-`filter.type` fixes (both had shipped without tests), including a
  per-variant stairs place→query sweep closing the 2026-06-07 "query is blind to
  stairs" report (not reproducible on today's scan code; the sweep keeps it closed).
- **Guard script 62 — `in_radius` membership sweep** closing the 2026-06-04 §C
  "radius query silently missed an entity 1 block away" report the same way: a
  pinned armor-stand ring (same cell, the reported dz=+1 shape, axis/diagonal/
  vertical extremes, out-of-range ring, r=0) pins the block-symmetric AABB-slab
  semantics. Green on today's scan code — no static geometric hole; the leading
  suspect for the original miss is a death race (server had removed the mob
  while its death animation still showed it standing). The sweep keeps the
  geometry closed. Each block is hermetic (review follow-up): defensive
  pre-kill, own summons, kill in a `finally` — a failed assertion can't leak
  pinned stands into later suites, and the r=0 case no longer depends on the
  r=3 block's leftovers.
- `mc.bot.useItem` third mode `entityId` — right-click an entity (vanilla
  `interactAt`→`interact` parity): mount boats/saddled horses (empty hand),
  open villager trade UI, shear/milk/feed/tame/leash. New optional `sneak`
  param for sneak-gated interactions. Returns `riding`/`screen` so one call
  confirms whether a mount/UI landed. No new tools (Hard Rule #6).
- **`mc.bot.lookAt` and `mc.observe.player` lag documentation** — lookAt updates
  reach the SERVER entity one tick after the call returns; observe.player().look
  reads pre-lookAt angles until the next tick. Tool descriptions now document this
  timing and recommend `waitTicks(1)` before asserting (docs/archive/feedback/2026-07-10 §3).

### Fixed
- **descentYawArena "flakiness" convicted and cured — it was a rig defect, not a
  thinning walker margin.** Sixty days of archived gametest logs showed the yaw
  totals were byte-identical across days per suite build (1935°×3, 1893°×3,
  2386°×2, 729°×2): the run is deterministic, and the "flaky" spread came from
  which un-restored BotConfig flags earlier batches leaked into it. Worse, since
  07-02 the bot never ARRIVED — it sprinted off the 19×19 built strip into the
  void (terminal y=-60), the loop then measured 400+ ticks of mid-air/void-floor
  anti-stuck spin instead of descent thrash, and the `reached` check (no lower y
  bound) still passed runs that were falling when x/z crossed the corner. Fix
  (rig hardening): NE run-out plateau (dx/dz clamped to span+8) so overshoot
  lands and walks back; `BotConfig.applyGameTestBaseline()` re-applied at arena
  start to kill inter-batch flag leaks; `reached` gains `y >= goalSurf-1`.
  Post-fix: deterministic ARRIVED@~299t, 993° (byte-identical ×3 solo runs), and
  `AGENT_GT_ONLY` solo runs now terminate in ~17s (the old "solo hangs" was the
  void-floor bot grinding 100k-node searches). Ceilings re-documented against
  the deterministic baseline (yaw 1200 vs 993; backSteps 90 vs 67). Same disease
  family (void fall + vacuous reached) still lives in descentOvershootResync /
  riverSheerBank / vineOverWater — the hardening template applies, tracked as a
  follow-up. Review follow-up: the baseline re-pin itself was a leak — it flips
  ~37 flags but the finally restored only this arena's five keys, so a `/test`
  run on an integrated server left the live bot with the legacy-OFF baseline
  (violating `applyGameTestBaseline`'s "live clients never call this"
  invariant). The arena now snapshots EVERY mutable config key
  (`BotConfig.snapshotAll()`) and restores them all in the finally
  (`restoreAll`) — the reusable rig template for the other arenas.
- **seeded query-prop cow/sheep are now NoAI** — the wandering cow stepped one
  block between 06_rpc_parity's two snapshots (in-JVM vs TCP, 15 ms apart) and
  failed the row-equality assert. They are props for entity-query assertions,
  not livestock.
- **`mc.client.overlays` TutorialSteps reflection is now robust** — the lookup used
  a bare class name (`Class.forName("TutorialSteps")`) and threw in every runtime,
  not just mojmap dev. Replaced with a direct import + field write so both vanilla
  and intermediary runtimes succeed (docs/archive/feedback/2026-07-10 §2).
- **`DriverApi.route()` validates params against the MCP schema — single source of
  truth** — wrong-argument errors now name missing required fields and unexpected
  keys instead of silently consuming them or returning a generic message. `{command:…}`
  (missing required `cmd`) now fails with `invalid params for mc.action.runCommand:
  missing required 'cmd' (string); unexpected key 'command'` on every transport
  (RPC, MCP, in-JVM scripts). `SchemaValidator` unmarshals JSON against the same
  `ToolSchema` the catalog advertises, so advertisement and enforcement cannot
  drift (docs/archive/feedback/2026-07-10 §4).
- **chat readback is now usable: `mc.client.chat.history` / `chat.send awaitReplyMs`
  read a packet-level buffer (`ClientChatLog`) instead of reflecting on the GUI's
  `ChatComponent.allMessages`** (docs/archive/feedback/2026-06-08 "chat is not a usable
  readback channel"). The GUI list is newest-first, hard-capped at 100 and
  re-indexes on every arrival, so the old code returned the *oldest* buffered
  line as the "reply" (on a busy server: some other mod's broadcast), went
  permanently blind once 100 lines had ever arrived (size stops changing, so
  "new message" checks never fire), and swallowed every reflection failure into
  an empty result (on Fabric-intermediary runtimes the field fallback even
  grabbed `recentChat` — the *sent*-message history). The new buffer is fed by
  the platform chat-received hooks (Fabric `ClientReceiveMessageEvents.CHAT/GAME`,
  NeoForge `ClientChatReceivedEvent`; action-bar overlay excluded), keeps a
  monotonic `seq` over the last 512 lines, tags each row `kind:"system"|"player"`
  (command feedback = system) for correlation, and `awaitReplyMs` now returns
  only lines that arrived *after* the send, with a ~150ms settle window so
  multi-line feedback batches into `reply`/`replyExtra`. The `client.message`
  event stream drains the same buffer (rows gain `kind`) instead of doing its
  own GUI reflection. Guarded by the `clientChatLogSemantics` gametest.
- **Chat readback review round (found by an 8-angle code review of the above,
  all fixed before merge):**
  - *Self-echo returned as the "reply"* — since 1.19 signed chat the server
    echoes your own plain-chat line back as a packet, so `awaitReplyMs`
    returned the message the bot itself just sent and dropped the real answer.
    Entries now carry a `self` flag (sender == local player), reply correlation
    skips self lines entirely, history keeps them (rows gain `self`).
  - *Loader kind divergence on disguised chat* — console//command-block `/say`
    and proxy-relayed unsigned chat was `kind:"player"` on Fabric but
    `"system"` on NeoForge. Classification now lives in ONE common funnel
    (`ClientChat.recordReceived`): "player" iff the line carries a real sender
    profile, so both loaders file disguised chat as "system".
  - *Chat-filter-mod blind spot* — lines other client mods cancel (typical
    cancel-and-redisplay chat managers) never reached the log on either loader.
    NeoForge now subscribes with `receiveCanceled=true`, Fabric additionally
    registers `CHAT_CANCELED`/`GAME_CANCELED`: the readback channel records
    what the server delivered, not what survived other mods' filters.
  - *Capture boundary documented* — lines added client-locally without a packet
    (Fabric client-command feedback, vanilla chat-validation errors, mods
    calling `ChatComponent.addMessage` directly) render on screen but never
    cross the packet layer; the old GUI scrape saw them, the packet log cannot.
    Tool descriptions + methods.md now state this instead of implying "the
    scrollback".
  - *Tick-safety regression* — the rewrite dropped the old drain's
    catch-everything guard while `BotApiImpl.clientTick` still promised
    "never breaks the tick"; an encode/emit throw would have escaped into the
    vanilla tick loop with movement keys latched. The drain is re-guarded, the
    cursor advances before the emit (drop one line, never wedge), and
    `record()` normalizes a null kind to "system" so the event `Map.of` can't
    NPE.
  - *Test isolation* — `clientChatLogSemantics` cleared and flooded the
    process-global live log (a dev-client `/test run` shares the JVM with real
    chat history, the `client.message` drain and in-flight `awaitReplyMs`).
    The buffer core is now an instance class (`ClientChatLog.Buffer`) with a
    static facade for the live session; the gametest runs on a private
    instance and `clearForTest()` is gone.
  - *Hot-path cost* — `since()` was an O(cap) scan + list alloc under the
    global lock every client tick (and every 50ms awaitReply poll) even when
    nothing new arrived; all pollers now probe `nextSeq()` first (O(1)) and
    `chatHistory` builds rows newest-first straight off the tail instead of
    materializing up to 512 rows to trim to `limit`.
- **Chat readback / rig-template review round 2 (a second 8-angle review of the
  above two features, all fixed):**
  - *NIL_UUID normalization pulled INTO the funnel* — the "one classifier"
    still left disguised chat's NIL_UUID→system translation at the NeoForge
    call site; a loader handing a NIL sender down the player path
    (proxy-relayed/unsigned chat edges) would have re-opened the kind drift
    and let `awaitReplyMs` return it as a real reply. `recordReceived` now
    normalizes null AND NIL_UUID to "system" itself, and the action-bar
    overlay exclusion moved in with it — capture policy has one home, the
    loader taps only translate event shapes.
  - *`since()` O(cap)→O(k)* — the seq is contiguous and the deque ordered, so
    `since()` now walks back from the newest entry and stops at the first
    `seq < sinceSeq` instead of scanning all 512 retained lines under the
    global lock (chat floods queued `record()` behind the per-tick drain);
    `chatHistory` gets a `tail(cap, sinceSeq)` slice that never materializes
    the entries the cap discards (covered by new `clientChatLogSemantics`
    assertions).
  - *`client.message` rows = history rows* — the event drain hand-rolled a
    `{text,kind}` subset, so event consumers couldn't reconcile against
    `chat.history` seqs or skip the bot's own echo. The row encode is now
    `ClientChatLog.Entry.row()` (`{seq,kind,text,self}`), shared by history,
    awaitReply and the event stream; javadoc states the chat seq and the
    `eventsSince` cursor are separate sequences.
  - *Rig template unlosable* — the snapshot→`applyGameTestBaseline`→restore
    triple lived as loose arena code, one missed `finally` away from
    re-leaking the legacy-OFF baseline as the other void-fall arenas copy it.
    Now `BotConfig.pinnedBaseline()` returns the restore as an AutoCloseable
    (`try (var pin = …)`); descentYawArena uses it and reproduces the
    deterministic baseline byte-identically (ARRIVED, 993°, backSteps=67).
    `snapshotAll`/`restoreAll`/`save`/`load` also share ONE
    `persistableFields()` enumeration so the persisted set and the snapshot
    set can't drift.
  - *Misc* — `chatHistory` takes `sinceSeq` as long end-to-end (the returned
    `nextSeq` is long; the int boundary silently truncated the contract);
    Fabric registers one method per event family for normal+CANCELED so the
    pairs can't drift; new tests use `AgentGameTestSupport.gtSkip()` instead
    of the copied `AGENT_GT_ONLY` guard line (double `getenv`, typo→false
    green, and an FQN the conventions ban).
- **Walker stall-clock water starvation (REGRESSION §94)** — `STUCK_PROGRESS_EPS`
  0.02→0.05 (the C40-J1 dry wall-creep fix, 07-03) made every water node
  approach's slow rounding manoeuvre (~0.02-0.05 blk/tick lateral) read as "no
  progress"; the tripped reCentre/wiggle recovery pinned the bot on obstacle
  corners (waterFarAimBankCornerArena deterministic dGoal=6.33 pin, convicted by
  git-bisect → 1de8da4, single-variable verified). Fix: medium split — dry keeps
  0.05, water uses new `STUCK_PROGRESS_EPS_WATER=0.02`.
- **`mc.query` select rejects unknown keys** (`isError` naming the bad key and the
  allowed set) instead of silently dropping them — callers were misled into
  "field not supported" detours (docs/archive/feedback/2026-06-04 #3).
- **`mc.action.runCommand` setblock fast-path no longer throws "invalid block id"
  on `[state]`/`{nbt}` syntax or trailing keep|destroy|replace modes** — those
  now fall through to Brigadier (caught by the new guard scripts: the fast-path
  ate `setblock … oak_stairs[facing=south,half=top]`).
- **Pinned RPC/MCP ports fall back to an ephemeral port when already bound**
  (WARN + `run/agent-{rpc,mcp}.port` records the real port) instead of dying with
  a mid-log BindException — two instances now coexist by default
  (docs/archive/feedback/2026-06-04 port-conflict UX).
- **Published POM/metadata no longer leak the Jar-in-Jar'd Rhino as a consumable
  dependency** (naive consumers got a second Rhino on the classpath —
  docs/archive/feedback/2026-06-04 #2; module metadata is disabled so the cleaned POM is
  the single source of truth).
- **`agentRpcSmoke` runs in its own GameTest batch** — sharing a batch with
  wall-clock-hungry walker/pathfinder arenas starved its 8s `onServerThread`
  deadline into 46 false FAILs.
- **`mc.query` entities gains `filter.type`** (exact entity id; bare path → `minecraft:`),
  mirroring the blocks branch — the docs promised it for both, only blocks had it.
- **`mc.action.runCommand` now returns the command's own outcome** — `success`/`value`
  from the Brigadier result callback (`execute if entity` → match count) and
  `feedback[]` with the collected chat output (`data get` → NBT text) instead of
  suppressing it. `ok:true, success:false` = dispatched but the command failed
  (e.g. selector matched nothing). Unblocks headless assertion of entity NBT /
  MobEffects that `mc.query` can't project.
- **`mc.bot.goto` gains `hugShore` (shoreline-affinity bias) — walking along the shoreline is a
  far goto point plus `hugShore` plus `forbidWater`.**
- **Bias-aware string-pull**: the path smoother no longer straightens a bow the
  per-intent bias paid for — protects ALL bias citizens (hugShore, avoid, preferY,
  leash), found via a ShorelineHug bank-hug collapsed straight across the taxed dry
  interior (the dangerCost-smoother lesson, replayed for the intent layer's bias
  channel and fixed the same way).
- **`mc.bot.goto` leash/leashHard accept `entity:'name-or-type'` — a DYNAMIC anchor
  re-solved as the entity moves (lead-the-way scenarios); `mc.bot.follow` accepts the goto
  bias/constraint args (compose "follow A but forbidWater/avoid zones").** The hard
  leash gains rejoin semantics: if the bot falls outside the tether (e.g. the anchor
  teleports away), it is no longer fully pruned — only edges that strictly approach
  the anchor are allowed, so it routes straight back into the radius and resumes
  normal leash behavior.
- **`mc.bot.goto` gains `forbidWater` (never route through water), `forbidDig` (never
  plan a block-breaking edge — per-goto `allowBreak`-off), and `requireTool` (fail fast
  unless the named item is in inventory) via the intent layer's Constraint channel.**
- **`mc.bot.goto` gains hard navigation controls via the intent layer: `forbidParkour`
  (drop parkour moves), `yFloor`/`yCeil` (hard-limit route Y), and `leashHard`
  (firm radius tether — the hard twin of the soft `leash`). Enforced by a per-intent
  `CapabilityProfile` (move-type gate) and `Constraint` edge-prune in the pathfinder.**
- **`mc.bot.goto` now accepts per-navigation cost bias — `avoid` (route around
  zones), `preferY` (stay in a Y band), `leash` (soft-stay near an anchor) — via
  the LLM navigation intent layer's `CostModifier` bias channel. Intent-scoped
  (cleared when the goto ends), unlike the global `avoidPoints` setting.**
- **Path archive / replay / analysis toolchain — deterministic wedge reproduction.**
  Three pieces: (1) `mc.bot.setting{pathArchive:true}` enables per-session recording
  (default **OFF** — heavyweight); on `goto` completion a self-contained JSON archive
  lands in `config/worlddriver/replays/replay-<n>-<epochMs>.json` containing the
  world seed, dimension, each progressive segment's planned path + edges + per-node
  physics facts (pose fit, collision, hazard, fall height, jump feasibility), a sparse
  block envelope (±2 XZ, −1..+2 Y around every node), and the per-tick executed
  trajectory. (2) `mc.debug.replay {file?:<latest>, restoreBlocks?:true,
  fromStep?:0}` — restores the envelope into the world (block type faithful;
  blockstate properties reset to `defaultBlockState`), teleports the bot to
  `header.start`, and re-executes the stored plan through the real Walker with no
  re-planning, recording actual trajectory + per-step deviation in a
  `replay-run-*.json`. (3) `path-replay/analyze.py <archive.json> [--all] [--step N]
  [--replay <run.json>] [--deviation-threshold FLOAT]` — a standalone Python script
  that prints an aligned per-step table (columns: step, pos, move, pose, fit,
  underfoot, fall, jump, break, place, dev, flags) and anomaly tokens: `SUFFOCATE`,
  `CEILING:CROUCH/CRAWL`, `COLLIDE`, `HAZARD(<name>)`, `FALL!`, `JUMP✗`, `DRIFT`.
  See `path-replay/README.md` for usage, column reference, and example output.
- **Claude Code channel bridge (`scripts/agent_channel_bridge.py`) — makes the mod
  consumable as a native Claude Code "channel".** Claude Code's push protocol is
  `notifications/claude/channel` over **stdio** (it spawns the channel server as a
  subprocess), not the generic `notifications/message` the mod emits — so this is a
  dependency-free (Python stdlib) stdio shim. It (1) proxies the mod's tools
  (`tools/list`/`tools/call` over the mod's MCP HTTP) so Claude can drive the bot,
  and (2) forwards live events (threat/hurt/death/chat/…) into the session as
  `notifications/claude/channel`, marking `chat.message` `untrusted` (player-typed
  text is an injection surface). Built for the dev loop: it answers `initialize`
  immediately even with the mod offline, **auto-waits** for the mod's MCP port, and
  **refreshes the tool list** (`notifications/tools/list_changed`) on first connect
  and on every reconnect — a mod restart mid-session just blips offline→online
  (verified live: kill client → `tools/call` returns a graceful error → relaunch →
  auto-reconnect + tool-list refresh + tools work again). Register via
  `scripts/worlddriver-channel.mcp.json.example` and launch with
  `claude --dangerously-load-development-channels server:worlddriver` (custom
  channels need the dev flag during the research preview).
- **Driver→agent event push channel — the driver streams events to the agent in
  real time instead of the agent only polling.** Every event still funnels through
  the single `DriverApi.emit(...)` (ring buffer for `mc.observe.eventsSince` replay,
  unchanged) which now also fans out to live push subscribers off a dedicated
  dispatch thread (the game tick never blocks on a socket). Every event is a
  standard server→client **`notifications/message`** (the MCP logging notification —
  `params.level` mapped from the event type, full event in `params.data`), the shape
  an MCP-aware agent loop already consumes, byte-identical on **both transports**:
  **MCP** — the spec's server→client SSE: after `initialize` (server advertises the
  `logging` capability), the client opens `GET /mcp` with `Accept: text/event-stream`
  and receives the notifications as `data:` lines; `logging/setLevel` sets a minimum
  severity. **WebSocket `/rpc`** — opt in with a `mc.events.subscribe` control frame
  (`{types:[...]}` filter; `unsubscribe` to stop); connections that never subscribe
  (incl. the parity harness) get nothing extra. The `/mcp` POST request/response path
  is unchanged. Event sources: the existing block/death/chat
  hooks now push; new `command.result` (every Brigadier `mc.action.runCommand`),
  and client-tick detectors for `threat.appeared` (a hostile coming into range),
  `player.hurt` and `player.death`. New `mc.events` route — `op:emit` injects a custom event;
  `op:watch`/`unwatch`/`list` register rising-edge condition watchers (poll a route,
  emit `emitAs` the first tick a predicate flips false→true, e.g. health `below` 6).
  Prelude `Agent.events.{emit,watch,unwatch,list}`; catalog tool `mc.events`.
  Validation `49_events.js` (4 sub-tests: emit→replay, emit-rejects-bad, watcher
  rising-edge fires, watch/list/unwatch lifecycle) — suite now **91 GameTest cases,
  all green**. Live push verified in runClient on both transports (MCP `GET /mcp` SSE
  and WebSocket), as identical `notifications/message`, for all six event categories.
  (`AgentGameTest`
  `timeoutTicks` widened to 100000 — the GameTest server time-compresses ticks, so
  the watcher's ~0.5 s real-time wait needs a larger wall-clock budget.)
- **YAML → GameTest transpiler — declarative test cases over the agent routes
  (proposal §4.1 C, Phase 2).** A YAML test (`docs/yaml-gametest.md`) is a list of
  `{name, region, setup, asserts}` cases; `YamlTestInterpreter` runs each as
  `snapshot → setup → asserts → restore` (the `finally` restore is why this layer
  needed the `mc.world.snapshot`/`restore` primitive below — cases never pollute
  each other). Every setup verb (`place`/`place_many`/`fill`/`run_command`/
  `wait_ticks`) and assert (`block_present`/`block_absent`/`entity_present`, with
  `namespace:*` wildcards) dispatches through `DriverApi.route(...)` — the same
  single entry the JS/WS/MCP transports use, so a YAML test exercises the real
  production path with no parallel implementation to drift. Parsing is snakeyaml
  under `SafeConstructor` (the one dependency we shadow-**relocate**, since it's a
  high-collision library, unlike the unrelocated Rhino/netty); files are
  enumerated from `data/worlddriver/gametests/index.txt`. New `mc.test.yaml`
  route (`{inline}` / `{file}` / `{all:true}`) returns
  `{results:[{name,pass,failures}], passed, failed}`. Validation script
  `34_yaml_gametest.js` (5 sub-tests: inline run, region-restore, classpath-file
  load, index manifest, and failure-is-reported) plus a real
  `smoke_place_observe.yaml` — suite is now **65 GameTest cases, all green**.
  **Not** wired as per-case `@GameTestGenerator` tests: a batch's GameTests run
  *concurrently* (StructureUtils spaces them in a grid), and this mod drives the
  world at the **absolute** `ORIGIN` arena rather than GameTestHelper-relative
  coords, so a second `@GameTest` would collide with `agentRpcSmoke`; instead the
  YAML suite runs through `mc.test.yaml` inside the existing serial suite.
  Per-case GameTests wait on spatial isolation (`docs/yaml-gametest.md` §7.1).
  Deferred asserts (`tps`/`no_exception_in_log`/`block_changed_within`) are
  recognised but raise `UnsupportedOperationException` so a test that uses them
  fails loudly rather than silently passing.
- **`mc.world.snapshot` / `mc.world.restore` — deterministic test setup/teardown.**
  `snapshot` captures an axis-aligned box of block states *and* block-entity NBT
  into a JVM-local, named in-memory store (volume capped at 32^3; up to 64
  snapshots, cleared when the server detaches); `restore` puts the region back
  verbatim, including a chest's contents and components. This is the prerequisite
  the GameTest YAML layer (proposal §4.1 C) needs to stash a region, run a test,
  and roll it back. New `WorldApi` handler behind `DriverApi.route(...)`; restore
  emits a `world.restore` event and honors `returnEvents`. Validation script
  `33_world_snapshot.js` covers state restore, block-entity contents round-trip,
  and three-transport metadata parity — suite is now 60 GameTest cases.

### Changed
- **Internal: the pathfinder now accepts a per-intent cost bias (a `CostModifier`
  list) threaded from the `Intent` through the `Walker` into each search, appended
  after the legacy taxes — inert no-op in A4a (empty bias; byte-identical), the
  channel the LLM navigation intent layer's avoid/prefer/leash biases (A4b) ride.**
- **Internal: `mc.bot.goto` (plus the elytra ground-fallback and the replay-replan
  path) now runs on the generic `IntentProcess` (over an `Intent` value type) instead
  of the bespoke `GotoProcess` — no behavior change (A1 groundwork for the LLM
  navigation intent layer).** The old `GotoProcess` is removed; `kind()`
  stays `"goto"` so slots/status are identical; the server Avatar proof
  (`serverProcessArena`) drives the FakePlayer through `IntentProcess` and still
  ARRIVES. The GameTest run gained no new failures vs the pre-A1 tip (the terrain
  arenas drive the `Walker` directly, unaffected by the process-layer change).
- **Internal refactor: the eight per-edge pathfinder cost taxes now flow through a
  composable `CostModifier` stack — no behavior change (A0 groundwork for the LLM
  navigation intent layer).** `PathFinder.Search` seeds a `List<CostModifier>` with
  the legacy taxes (`descendTax, waterCellTax, leafCellTax, padCellTax,
  vineOverWaterTax, padOverWaterTax, climbOutTax, submergedTax`) in their original
  summation order and iterates it in the neighbor loop; `world.dangerCost` /
  `world.directionalCost` stay inline. Byte-identical (left-associative accumulation
  preserved); the GameTest suite's pass/fail set is unchanged vs the base commit.
- **Internal refactor: the five longest source files were split by responsibility
  — no behavior change.** `ToolCatalog` now concatenates per-category catalogs
  (`mcp/catalog/*`) over shared schema builders (`mcp/schema/Schemas`); the tool
  set, order, and count (45) are byte-identical. `ClientDriverApiImpl` became a
  thin facade delegating to `client/internal/*` (screen / input / chat / observe
  / screenshot). The 25 concrete pathfinder moves moved out of `Move` into
  one-class-per-file under `bot/pathfinder/moves/`. `BotApiImpl`'s client-tick
  auto-behaviors moved to `bot/auto/*` (`AutoEat`/`AutoSwim`/`AutoTool`/
  `AutoRespawn`). `DriverApi`'s `system/observe/action/wait` verb groups moved to
  sibling `SystemApi`/`ObserveApi`/`ActionApi`/`WaitApi` handlers (pure helpers in
  `ApiSupport`), while `DriverApi.route(...)` stays the single dispatch point.
  Longest file dropped from 1126 → 836 lines. All 57 GameTest cases (including
  the three-transport parity checks) stay green.

### Fixed
- **String-pulling no longer straightens a path back through danger the planner
  detoured around.** The smoother collapses flat walk/diagonal runs to straight
  segments whenever the line is *walkable* (`losWalkable`) — but it ignored
  `dangerCost`, so a route A* bowed inland to dodge (a cliff edge, a lava graze)
  got yanked straight back onto the hazard, silently undoing the avoidance (the
  raw path's `finalCost` showed the bow; the bot still walked the edge). The
  collapse is now rejected when the straight line carries more `dangerCost` than
  the original (bowed) waypoints, in which case those waypoints are kept. On safe
  ground both sums are zero, so ordinary zigzag staircases still smooth exactly
  as before — no camera-wobble regression. This is what makes the graded
  danger costs below actually reach the bot's feet instead of just the planner.
- **Dig cost is now aligned with Baritone's tick-based scale — the planner no
  longer treats one mining tick as a whole block of walking.** `breakCost`
  returned `10 × ticks`, but `10` is the cost of walking a full cardinal cell
  (vanilla 4.317 b/s → ~4.63 ticks/block, Baritone's `WALK_ONE_BLOCK_COST`), so
  every mining tick was priced ~4.6× too high. A* would take absurd detours to
  avoid breaking even a single thin wall it could have tunnelled. Costs are now
  converted with `COST_PER_TICK = 10/(20/4.317) ≈ 2.158`, putting break time on
  the same footing as travel time. The tool-speed estimate also gained the two
  modifiers vanilla applies (and Baritone counts) that the old code ignored:
  the per-tool **Efficiency enchant** (`+level²+1` once the tool beats bare
  hand) and the player-global **Haste / Mining-Fatigue** multiplier, both
  snapshotted once per search. The situational underwater / not-on-ground ÷5
  penalties are intentionally left out — they reflect the player's *current*
  stance, not where a future break happens, and omitting a slowdown keeps the
  cost admissible. The executor's `selectBestToolFor` now ranks tools by the
  same Efficiency-aware speed, so the tool it switches to matches the one the
  cost assumed. Verified live against the running build (exact to the decimal):
  a stone block costs `12.951` with a diamond pick (`2.158×6` ticks; was `60`),
  `4.317` with Efficiency&nbsp;V (`2.158×2`), and `49.645` with a wooden pick
  (`2.158×23`). The break-vs-detour decision is now tool-sensitive as Baritone
  intends: across one 15-long wall a **diamond** pick tunnels straight through
  (`traverseBreak`) while a **wooden** pick routes around the end — the slow
  tool genuinely makes the detour cheaper. Confirmed in **survival** too (the
  bot mines through a stone wall and reaches the goal at full health), not just
  creative instant-break.
- **Water-bucket (MLG) falls now land on a 1-wide column, not just a wide pwd.**
  A `fallBucket` step-off leaves the launch lip with the walk's residual
  horizontal momentum, and air has no friction, so over a tall drop the body
  coasted a full block sideways — clean off a 1-block-wide landing column. It
  then descended a *neighbouring* column with no floor, so the latch's
  straight-down placement found only the distant world floor and spawned the
  water at the world bottom (the bot survived the fall but ended up stranded at
  y≈-60, the goal unreached). The airborne MLG latch now records the planned
  landing column when it arms and, each falling tick, **bleeds the horizontal
  velocity (×0.5) plus a small clamped spring nudge toward the landing centre**
  — the two settle the body directly over the column it will place water in, so
  "straight down" hits the intended block. The nudge → 0 as the offset → 0, so
  it converges on the centre without ever pushing the bot past. Verified live
  (survival, natural regen off): drops of **10 and 20 blocks onto a strict
  1×1 landing block** both place water on the exact target cell and land at
  **full health** with the bucket scooped back, settling dead-centre (x≈31.5 on
  a block spanning 31–32). Before the fix the same 1-wide drop overshot to the
  void; a forgiving wide landing pad already worked and still does. Complements
  the `smoothLook` yaw-snap fix below (that killed *Z* drift from a lagged pan;
  this kills *forward* drift from launch momentum).
- **`mc.client.screen.info` now surfaces `causeOfDeath` on a DeathScreen.** The
  screen title is just "You Died!"; the real cause ("Player was slain by
  Phantom", "fell from a high place", …) is a separate private `Component` that
  only `screen.tree` exposed. A cheap `screen.info` probe now includes it too,
  so a caller can see *why* the bot died without walking the widget tree.
- **Leap launches (parkour / MLG fall) now snap their heading even when
  `smoothLook` is on.** The smooth camera pan (≤`smoothLookDegPerTick`/tick) is
  cosmetic for walking, but a launch into a jump or a water-bucket fall can't be
  course-corrected mid-air — a lagged smooth-panned heading sent the bot off at
  an angle, drifting sideways off a narrow landing (observed: with `smoothLook`
  on the MLG bot drifted in Z off a 1-wide landing pad, missed the placed water,
  and fell to its death). The walk actuator now hard-snaps the yaw toward the
  target for parkour and `fallBucket*` edges (functional aim, like place/break);
  plain walking still smooth-pans. Verified live: same 15-block MLG drop with
  `smoothLook` on now lands at full health with no Z drift.
- **No more render-thread stutter on big searches (time-sliced A\*).** The
  pathfinder ran to completion synchronously on the client tick, so a hard or
  far/unreachable goal could block the render thread for 50–1500 ms (visible
  frame skips). `PathFinder.Search` is now resumable: the Walker advances it by
  a `pathfinder.sliceMs` (default 6 ms) wall-clock slice per tick, so a big
  search spreads across frames — measured 6–7 ms/tick for a 2856-node search
  that was a single 54 ms block. The algorithm, node budget, and resulting path
  are unchanged (same best-effort backoff), so there's no premature "arrived" or
  quality loss; only the hitch is gone. While the first path computes, the bot
  holds instead of following a stale/empty one.
- **No more left-right camera wobble while pathing.** Three causes fixed:
  (1) the A\* path zigzags as a cardinal/diagonal **staircase**, so aiming at
  each immediate waypoint swung the heading ±10–15° — the path is now
  **string-pulled** (flat walk/diagonal runs collapse to straight segments via
  line-of-sight; vertical/parkour/break/place nodes are preserved), removing the
  staircase at the source and making the bot walk straighter; (2) the aim now
  follows an **interpolated line-of-sight carrot** a fixed distance ahead rather
  than a discrete node, so the bearing moves continuously; (3) a **pure-pursuit
  step re-sync** advances past nodes the player has already passed, so the aim
  can never flip ~180° backward when sprinting toward a far point or after a
  sliced repath starts from a now-stale position. Jump detection switched from a
  waypoint-distance heuristic to the edge's move type (so string-pulled long
  straight runs don't trigger spurious parkour jumps). Measured: a straight goto
  went from 7–9 left↔right reversals (max-step 90–179°) to **0 reversals**, a
  rock-steady heading. New gated `mc.bot.setting{walkerDebug}` traces it.
- **`mc.bot.*` movement no longer spins-and-floats when the player is in
  creative flight.** The Walker is a ground actuator (presses forward/jump,
  relies on gravity + `onGround`); while flying the player floated above the
  ground path, overshot waypoints frictionlessly, never matched a waypoint's Y
  (so the reach check never passed), kept re-aiming (the visible spinning), and
  finally timed out hovering in mid-air. The Walker now ends creative flight at
  the start of movement (`getAbilities().flying = false; onUpdateAbilities()`)
  and waits for the post-flight fall to land before pathing — scoped to a
  one-shot descent so the intentional airborne ticks of jump/parkour/fall are
  untouched, and re-applied each tick so re-toggling flight can't strand the
  bot. Verified live (hovering y=107 → descends → lands → walks to goal). New
  gated diagnostic `mc.bot.setting{walkerDebug:true}` logs the Walker's per-tick
  decisions to the `WorldDriver` logger.
- **`mc.script.eval` / RPC JSON round-trip no longer chokes on non-finite
  numbers.** `JsonCodec.encode` emitted bare `NaN`/`Infinity` (invalid JSON)
  for non-finite doubles, and `decode` couldn't read those tokens back — so a
  result carrying e.g. an unreachable-path cost intermittently failed with
  `eval payload parse error: For input string: ""`. Encode now writes `null`
  for non-finite numbers (matching `JSON.stringify`), decode accepts the
  non-standard `NaN`/`Infinity`/`-Infinity` literals (→ null) that Rhino can
  emit over wrapped Java doubles, and a genuine parser desync now throws a
  positioned `invalid JSON: expected value at N near '…'` instead of a cryptic
  `NumberFormatException`.
- **Bot no longer falls into a gap it was bridging across.** Three interacting
  causes, all found via the `walkerDebug` trace: (1) the slow sneak-crawl of a
  bridge (≈1 block / 15 ticks) left the foot block unchanged for many ticks, so
  the "stuck" counter climbed and tripped the **stuck-wiggle jump**, hopping the
  bot off the 1-wide bridge — the wiggle-jump is now suppressed while bridging
  and the stuck counter is zeroed on bridge/place edges; (2) more fundamentally,
  A\* found it *cheaper* to bridge two blocks then **parkour-leap the rest of the
  gap** (cost 92 < bridging all four = 120) — but you can't sprint-leap off a
  block you just sneak-placed, so the bot jumped from the cramped bridge tip and
  fell. Parkour moves now require a **solid real-world launch floor**
  (`Move.hasRunway`): a planned `toPlace` cell reads as air during the search,
  so A\* never chains a bridge straight into an unexecutable parkour and bridges
  the whole gap instead (this also correctly models "you need runway to
  parkour"); (3) the place actuator now also zeroes the stuck counter so a
  legitimately-slow placement isn't mistaken for being wedged.

### Changed
- **The water-bucket (MLG) clutch is now always-on, not pathing-only.** The
  whole MLG state machine — arming, the airborne place-water-on-the-impact-floor
  latch, and the post-landing scoop — lived inside `Walker.tick`, so it only ran
  while a `goto`/`mine`/etc. process was actively walking the bot. A bot that was
  idle, mining in place, or building took the full fall when knocked off a ledge.
  It's been extracted into a standalone `ClutchController` ticked at the top of
  `clientTick` (the same always-on hook as autoEat/autoSwim/autoTool), so it
  self-rescues regardless of what — if anything — is driving the bot, matching
  Baritone's clutch being a standing behaviour rather than a path step. When the
  clutch owns a descent it takes the keys and `clientTick` returns early, so an
  active process is suspended for the airborne ticks instead of fighting it. The
  planner's planned `fallBucket` falls now arm the same controller
  (`CLUTCH.armPlanned`, recording the planned landing column for drift damping)
  as the Walker steps off the lip; an unplanned damaging fall arms it reactively
  (`armReactive`, ≥ 5-block drop onto a clear MLG floor with a bucket in hand and
  no water already in the column). A planned arm that never leaves the lip (path
  changed before the walk-off) self-clears after 20 grounded ticks so it can't
  hijack a later unrelated jump. New `mc.bot.status.clutch` field
  (`idle`/`lip`/`falling`) for observing it. Verified live in **survival**: an
  **idle** bot tp'd to a 38-block drop arms reactively, places water, and lands
  at full health (the old latch could not — no process was running); and a
  `goto` across a 15-block ledge still emits `fallBucket15` and clutches through
  it (`lip → falling → idle`, full health) — no regression on the planned path.
- **`mc.action.runCommand` no longer enforces a command allow-list.** The verb
  filter (and the `-Dworlddriver.commandAllowList` system property + `DEFAULT_COMMAND_
  ALLOW_LIST` / `commandAllowed` machinery) is removed — any Brigadier verb now
  runs at operator level. The MCP/RPC transports bind to localhost, so this is a
  local/trusted-setup tradeoff; re-add a verb filter in `DriverApi.runCommand` if
  exposing the transports beyond the loopback interface.
- **`mc.bot.follow` watches its target when within range.** On arriving inside
  `radius` the bot now stops and aims at the followed entity (a tracking shot)
  instead of idling at an arbitrary heading; honors `smoothLook` (pans when on,
  snaps when off). While moving, the Walker still owns the heading.

### Added
- **Elytra firework economy — glide-and-boost sawtooth + no-overlap firing.**
  Two changes cut rocket consumption sharply with no loss of safety. (1) **No
  overlap:** a new rocket is lit only once the previous boost is fully spent
  (`boostRemaining <= 0`); the old gate (`FIRE_COOLDOWN`=12 < `BOOST_LIFE`=20)
  let a second rocket fire while the first was still burning, wasting its early
  thrust against the speed cap. (2) **Hysteretic climb band:** instead of topping
  altitude up whenever it sagged 2 blocks below target, the controller now lets
  it sag a full `CLIMB_DEADBAND`=12 blocks and ride the glide (free horizontal
  distance), boosting back up only then and holding the climb until within
  `CLIMB_MARGIN`=2 — a glide-and-boost sawtooth. Terrain avoidance is untouched:
  a climb that bleeds h-speed below `MIN_CRUISE` still triggers a boost, so the
  bot never trades collision-safety for fuel. **Verified live** on the identical
  700-block flight: firework use dropped from **32 → 6 rockets** (≈81% fewer;
  58/64 left), still **0 collisions, hp 20, landed on the goal**.
- **Elytra long-distance flight — plan-as-you-fly, no chunk cache (Baritone
  elytra-alignment milestone E).** The planner/controller only ever saw loaded
  chunks (unloaded reads as air), so a far goal meant either flooding A* or
  flying blind through terrain that hadn't streamed in yet — fine mid-range,
  unsafe long-range. Now the flight commits only to terrain it can actually see,
  and re-planning walks the route forward as chunks load — deliberately WITHOUT a
  persistent chunk cache. Three pieces: (1) **`WorldView.isKnown(pos)`** — a
  sensor distinguishing "known air" from "unloaded (unknown)"; `ClientWorldView`
  returns whether the chunk is loaded, default `true` so the ground pathfinder /
  headless tests are unchanged. (2) **Frontier sub-goal** — when the goal's chunk
  isn't loaded, the flight plans to a point at the loaded frontier along the goal
  bearing (backed off, held at a cruise altitude seeded from launch), not the far
  goal; the 40-tick re-plan marches it forward. It switches to the real goal the
  moment its chunk loads. (3) **Boost governance** — a firework is allowed only
  when the world is known far enough ahead along the heading to react
  (`knownAhead ≥ SAFETY_TICKS · speed`), so the bot can't outrun its vision and
  ram a chunk that pops in; near the frontier this throttles to a glide until
  more loads. **Verified live** (Amplified survival, render distance 12): a
  **700-block** eastbound flight over terrain entirely beyond render distance —
  552 blocks in frontier mode with the sub-goal marching 198→261→…→662 as chunks
  streamed in, altitude held (186–221) by 32 boosts, clean frontier→goal handoff
  at 143 blocks out, **0 collisions, hp 20, touched down on the goal's x,z** and
  stopped. (`elytraDebug` reactive line now also logs `boostOk`/`knownFwd`/`front`.)
- **Elytra flight now honors `smoothLook` (yaw only).** Reactive elytra steering
  set yaw/pitch directly, bypassing the `smoothLook` camera-pan toggle. The
  cruise/landing yaw now routes through `smoothAngle`, so with `smoothLook` on
  the heading pans at most `smoothLookDegPerTick` (default 20°) per tick instead
  of snapping — the visible jerk during a waypoint turn / lateral go-around.
  **Pitch deliberately stays snapped:** it's the physics input the controller's
  collision-avoidance lookahead simulated, so lagging it would desync the
  prediction (this is the exact failure the earlier pitch slew-limit experiment
  caused). During cruise the pitch hysteresis already holds Δpitch to ~0.4°/tick,
  well under the cap, so smoothing it would be a no-op anyway and only ever bite
  on a hard avoidance pull — which must never lag. Verified live in the Amplified
  survival world flying a diagonal through a real ridge (top ≈220): per-tick
  `|Δyaw|` peaked at exactly the 20°/tick cap (target demanded 35° at the
  go-around; applied yaw ramped over 3 ticks) and was a fraction of a degree in
  cruise, with **0 collisions** and full health to a grounded stop. (The
  `elytraDebug` log line now also reports `yawTgt`/`yaw`/`dYaw` for this.)
- **Elytra flight — polish: smooth camera, clearance margin, and a terrain-aware
  landing flare.** Three fixes from live mountain testing: (1) the camera no
  longer bobs up/down — the controller picked a new pitch from the discrete fan
  every tick, flip-flopping between neighbours, so a hysteresis bias toward the
  currently-held pitch keeps it steady (mean Δpitch ≈ 0.4°/tick in cruise) while
  a genuine avoidance need still switches fully in one tick. (2) The lookahead
  scoring now penalises *skimming* terrain within a 2-block clearance margin, not
  just actual collisions, so the bot keeps a buffer over ridges. (3) **Landing now actually
  lands and stops.** Previously "arrival" at a (mid-air) goal just released the
  process while the bot was still fall-flying at cruise speed, so it coasted
  uncontrolled for *hundreds* of blocks into whatever lay ahead — the real cause
  of "it flew into a mountain." The landing/abort-glide now (a) run through the
  same collision-aware lookahead (fireworks off, speed-bleed biased) so the flare
  picks e.g. a hard climb to clear a wall instead of ramming it, and (b) descend
  to the surface beneath the goal and only finish once grounded or low-and-slow,
  so it no longer coasts away. Verified live in an Amplified (tall-mountain)
  survival world: a flight whose goal sat past a 158-block summit chose a −45°
  climb-over at the flare (0 collisions), and a goal over land came to rest on
  the ground at full health. **Known limitation:** a goal over *deep open water*
  has no safe landing — the bot settles onto the surface but then sinks and
  drowns (autoSwim doesn't pull it back up reliably from a fast descent). Land
  goals (the mountain-flight use case) are the supported target; mid-ocean
  landings are out of scope for now.
- **Elytra flight — landing flare + failsafes + clutch synergy + ground
  fallback (the layer that makes it safe to actually use).** The reactive flight
  now ends in a proper landing: on final approach to the goal it flares (noses up
  to bleed horizontal speed) and settles in instead of coasting past — live, a
  flight that used to overshoot the goal by ~120 blocks now stops ~1 block from
  it, bleeding from cruise (~1.7 b/t) to a near-hover (~0.16 b/t) right over the
  target. Two failsafes abort to a gentle glide-down (nose up, no boost) rather
  than risk a kill: **durability** — bail before the elytra's `maxDamage−15`
  break point so a wing can't snap mid-air; and **stall** — no progress toward
  the goal for ~120 ticks (e.g. need to climb but out of fireworks) gives up
  gracefully. **Clutch synergy:** the always-on water-bucket clutch already
  stands down while `isFallFlying()`; when flight ends airborne (wing broke,
  stripped, ran out of room) the process just releases and clientTick's reactive
  clutch arms on the resulting fast fall — live-verified by stripping the elytra
  mid-flight in survival at y=105, after which the bot fell 165 blocks and landed
  at **full health** (clutch placed water, then scooped it). **Ground fallback:**
  `mc.bot.elytraFly{pos, groundFallback:true}` walks to the target via the normal
  pathfinder when there's no usable elytra instead of failing. All four verified
  live (ScriptTest). Aborts surface on the `elytra` slot's `lastError`.
- **Elytra flight — coarse 3D path planner (waypoint corridors around big
  obstacles).** The reactive controller below only sees one horizon ahead, so it
  can climb a ridge but can't decide to fly *around* a barrier too tall to clear
  or longer than its sightline. `ElytraPathfinder` adds the global layer: a
  bounded A* over a coarse air-voxel grid (cells `GRID`=4 apart, a node "free"
  only if a clear box surrounds it, edges kept only when the gap between free
  nodes is clear too) finds a corridor from the current position to the goal,
  then string-pulls it (collapse any run the straight line sees through) to a few
  line-of-sight turn points. Open sky short-circuits to a direct goal with no
  search. The flight follows the waypoints — steering the reactive controller at
  the current one, advancing on proximity or when the next is already in
  sight — and re-plans every 40 ticks so newly loaded terrain refines the route
  (far/unloaded chunks read as free at plan time; the controller's live lookahead
  handles whatever is really there). Status exposes the corridor length and the
  current waypoint index under the `elytra` slot. **Verified live (creative,
  ScriptTest):** against a 120-block-tall, 40-wide wall straddling the straight
  line to the goal, the planner returned a waypoint just past the wall's end and
  the bot flew *around* it at y≈−3 (clearing the z=20 end by ~3 blocks, no climb),
  then collapsed to a direct route once past — where the reactive controller
  alone would have tried to climb the wall. Same `mc.bot.elytraFly{pos}` entry;
  no new params.
- **Elytra flight — reactive sim-lookahead controller (`mc.bot.elytraFly{pos}`).**
  Building on the validated simulator below, `ElytraController` flies the bot to
  a 3D target by *forward simulation* rather than reacting to the current frame:
  each tick it rolls a fan of candidate pitches forward over a ~30-tick horizon
  with `ElytraPhysics` (yaw fixed at the goal bearing), raytraces each predicted
  trajectory against terrain (`WorldView.isSolid`, sampled so a fast tick can't
  tunnel a thin wall), and picks the pitch whose path comes closest to the goal
  without flying into a block — so the bot starts pulling up ~45 blocks before a
  ridge instead of smearing into it. Glide can only lose altitude, so when the
  goal is overhead or horizontal speed bleeds too low the controller lights a
  firework (rate-limited) and simulates that tick's candidates *with the boost
  active*, tracking the rocket's remaining life so subsequent lookaheads stay
  honest. Triggered by `mc.bot.elytraFly{pos:{x,y,z}}` (no fixed `pitch`); the
  fixed-pitch test glide and the always-on clutch's fall-flying skip are
  unchanged. **Verified live (creative, ScriptTest):** from a standing start it
  rocket-climbed +35 and steered 157 blocks to arrive within 3 blocks of a far
  higher goal (99 ticks); and against a 75-block-tall wall straddling the path it
  climbed (pitch −45) to clear the top by ~3 blocks exactly at the wall, then
  dived back to the goal altitude — no crash. Known follow-ups for later
  milestones: the score rejects only actual collisions (no clearance-margin term
  yet, so it skims obstacles) and there's no landing flare yet (the bot coasts
  past the goal on release) — those land in the planner / landing milestones.
- **Elytra flight — foundation: a tick-exact physics simulator, a takeoff +
  firework actuator, and an `mc.bot.elytraFly` verb** (milestone A of aligning
  the bot's movement with Baritone's elytra capability). The new pure simulator
  `bot/elytra/ElytraPhysics` reproduces the MC&nbsp;1.21.1 fall-flying glide
  (`LivingEntity.travel`) and firework boost (`FireworkRocketEntity.tick`)
  bit-for-bit — `glideStep`/`fireworkBoost`/`lookVec`/`stepTick`, no world, no
  side effects — so the upcoming reactive controller can simulate candidate
  pitches forward before committing. `ElytraProcess` (status under a new
  `elytra` slot) is the input layer that drives it: it takes the bot off the
  ground (jump → `tryToStartFallFlying` + `START_FALL_FLYING`) or straight out of
  a fall, holds a heading, and optionally fires rockets for boost. The always-on
  water-bucket clutch now skips while `isFallFlying()` so it can't hijack a glide
  as a "fall". With `mc.bot.setting{elytraDebug:true}` the process validates the
  simulator tick-by-tick against the live client (predicted vs observed
  `deltaMovement`) and logs per-tick + summary error. **Verified live (creative,
  ScriptTest; the fall-flying glide branch is gamemode-independent):** level,
  +30° dive, and −25° climb flights each ran 120 samples at **meanErr = maxErr =
  0.0000 blocks/tick** (every branch — gravity, dive-redirect, climb, steering,
  drag); ground takeoff jumped/deployed and a firework-boosted −12° climb gained
  **+42 blocks** from y=−60 with no takeoff error. Params: `pitch` (MC sign,
  + dives/accelerates), `yaw`/`pos` (heading or aim-at-target with `stopXZDist`),
  `fireworks`+`fireworkEveryTicks`, `ticks` cap. Route `mc.bot.elytraFly`
  (`awaitMs`-pollable). The reactive sim-lookahead controller, 3D LOS planner,
  and landing/failsafe layer build on this in the milestones that follow.
- **Severity-graded danger costs — lava ≫ fire, plus cliff-edge and contact-plant
  avoidance.** The A* soft-danger model (`WorldView.dangerCost`, gated by
  `avoidDanger`) used to add one flat `dangerPenaltyPerCell` for *either* lava or
  fire in the cell's neighbour ring and nothing else — a binary "near a hazard?"
  nudge. It's now graded by how much each hazard actually hurts, closer to how
  Baritone weighs them:
  - **Lava** gets its own, much heavier `pathfinder.lavaDangerPenalty` (default
    `80` vs fire's `30`): lava contact is lethal and keeps burning after you step
    off, so the planner pays a real detour rather than skim one block from it,
    while still threading a lava-lined corridor that is the only route.
  - **Contact plants** (cactus, sweet-berry bush, wither rose, magma block,
    powder snow) — previously only hard-rejected as the cell you'd stand *in* —
    now add a small `pathfinder.contactDangerPenalty` (default `12`) when
    adjacent, so the bot stops hugging them when an equal route exists.
  - **Cliff / void edges** get a new `pathfinder.ledgeDangerPenalty` (default
    `15`, min drop `pathfinder.ledgeDangerMinDrop` = `4`): a stand cell on the lip
    of a tall drop is mildly penalised, so the planner prefers an equal-length
    interior route — "rather detour than graze the edge" — without forcing a
    detour around every ledge or blocking a narrow bridge that is the only way. A
    drop *into water* doesn't count (safe splash).

  All five are live-tunable via `mc.bot.setting` and surfaced in the settings
  snapshot. Verified live with an in-build A/B over a real void: with the ledge
  penalty off the bot walks straight along the cliff edge; switched on, the
  committed path bows one block inland for the whole traverse, touching the edge
  only at the unavoidable start/goal cell. Lava avoidance confirmed too (the bot
  routes around a single lava cell, paying a ~1-block detour instead of the
  +80).
- **Reactive emergency water-bucket clutch — Baritone-style fall failsafe.** The
  MLG latch used to fire only on a *planned* `fallBucket` edge (the planner chose
  to descend a sheer drop). Now, even with no such edge, if the bot is plummeting
  toward a damaging impact and still holds a water bucket, the same latch arms
  itself mid-fall and self-rescues — covering an **unplanned** fall the planner
  never chose: knockback off a ledge, the ground broken out from under it, a tp,
  or a plain `Fall` edge whose drop turns out to hurt. Each airborne tick (during
  an active goto) it checks: falling (Δy < −0.4), a water bucket in the hotbar, a
  full placeable `isMlgFloor` below within 64 blocks, the remaining drop
  > `EMERGENCY_CLUTCH_MIN_DROP` (5 — tall enough to deal real damage, with room
  left to place), and no existing water in the column (so it never fights a
  `FallIntoWater` descent or wastes the bucket when water already breaks the
  fall). When all hold it arms `mlgArmed` over the current column and the existing
  descent-owner places water + scoops on landing. Gated on the same
  `allowWaterBucketFall` capability (the bot may spend its bucket to break a
  fall), so enabling planned MLG falls now also enables the failsafe. Required a
  companion fix: a mid-air foot has no walkable neighbours, so an unplanned fall
  made A\* repath to "no path" and the goto process **terminated** — which stopped
  ticking the Walker and the clutch never ran; the no-path branch now **holds
  (stays airborne, keeps ticking) instead of failing while off the ground**, then
  repaths normally once landed. Verified live (survival, natural regen off): a bot
  walking a floor, tp'd 44 blocks into the air mid-walk, **arms the clutch, places
  water, and lands at full health** with the bucket scooped; negative control —
  same fall with `allowWaterBucketFall` off — dies ("fell from a high place"),
  confirming the clutch is what saves it. **Boundary:** the clutch only runs while
  a goto is active (the Walker ticks only then) — an idle, non-pathing bot knocked
  off a cliff is not yet covered; a fully always-on net would need the MLG state
  machine extracted to a standalone client-tick hook.
- **Parkour descend — Baritone `MovementParkour` lower-landing parity.** A\* can
  now sprint-jump a 2-block cardinal gap and land **one block lower** (a new
  `ParkourDescend` move), closing the last same-gap direction: the catalog could
  already leap a gap flat (`Parkour2/3`) or up (`ParkourAscend`), but a gap whose
  far side sat *lower* had no move (`Parkour2/3` require a same-Y landing, `Fall`
  only drops straight down one horizontal block), forcing a long detour. Drops
  stay ≤3 so there's never fall damage. The reliably-landing case —
  `parkourDescend2d1` (2-gap, 1 down) — is always in the catalog; deeper drops
  (drop ≥2) and the longer dist-3 gap carry the bot horizontally past a 1-wide
  pad before touchdown, so they ride the `allowParkour4` "marginal physics" gate
  (the same tier and honesty as the dist-3 ascend). The move reuses the existing
  parkour actuator (name starts with `parkour`), plus a **landing brake**: a
  descending leap touches down with more forward momentum than a flat one, so
  once airborne and within ~1.2 block of the landing center the Walker cuts
  forward+sprint and holds sneak (ledge-guard) to stop the bot **on** the block
  instead of sliding off the far edge — the arrival and step-advance guards also
  hold while airborne on a `parkourDescend` edge (mirroring parkour-place) so the
  brake owns the touchdown. Verified live: A\* planned `parkourDescend2d1` over a
  2-gap and the bot landed on the 1-wide lower block at full health and stayed
  put (steady 60 ticks); without the brake it overshot and fell to its death. A
  drop-2 gap reports `no path` with `allowParkour4` off and is planned with it on.
- **Parkour ascend — Baritone `MovementParkour` +1-landing parity.** A\* can now
  sprint-jump a 2–3 block cardinal gap and land **one block higher** than the
  launch (a new `ParkourAscend` move), instead of only flat leaps. A 1-block
  ascend is already a `StepUp`, and ascends taller than 3 aren't reachable by
  vanilla sprint-jump physics, so only distances 2–3 are enumerated. Because the
  rising body sweeps a taller box than a flat parkour, each gap column is
  required clear **3 tall** (foot, head, head+1 — a y+2 ceiling clips the apex),
  with no stand-able floor at launch level (else a cheaper Walk/StepUp chain
  wins). Distance-2 is a reliable vanilla leap and is always in the catalog like
  `Parkour2`/`Parkour3`; distance-3 (clearing 3 while rising 1) is at the physics
  edge, so it shares the `allowParkour4` gate with the other marginal long leaps.
  Cost is flat-parkour + 5 (the jump-up overhead, as in `StepUp`): 27 and 37. No
  new config/WorldView surface, and no actuator change — the `parkourAscend` move
  name starts with `parkour`, so the Walker's existing parkour actuator (jump +
  sprint, yaw snapped, aim at the destination) drives it unchanged. Verified
  live: A\* planned `parkourAscend2` over a 2-gap and the bot landed on the +1
  ledge (`finalCost 27`); for a 3-gap, the goto reported `no path` with
  `allowParkour4` off and planned `parkourAscend3` (`finalCost 37`) with it on —
  confirming the move and its gate. The distance-3 +1 leap is beyond plain
  sprint-jump reach (clearing 3 while rising 1 needs jump-boost/Speed), so in the
  unboosted test the bot attempted the planned leap and fell — exactly the
  `allowParkour4` "marginal physics" contract it shares with flat `Parkour4`.
- **Fall into existing water — Baritone fall-/descend-into-water parity.** A\*
  can now step off a ledge and drop further than the 3-block no-water cap when
  the landing cell already holds water (a new `FallIntoWater` move for drops
  4–20). Entering a water block negates *all* fall damage in vanilla regardless
  of height, so — unlike `WaterBucketFall`, which must place and scoop its own
  source — this needs **no bucket and no config gate**: it's a pure, item-free
  movement move always in the catalog, like the dry `Fall` (which already covers
  drops ≤3 into water). `valid()` short-circuits on a single `isWater(to)` read,
  so a dry column pays almost nothing for the ~17 extra enumerated heights; cost
  is `10 + 4·drop` (well under a same-height water-bucket fall, since there's no
  place/scoop overhead). The `fallWater*` move name keys the Walker to step off
  **near-vertically (no sprint, yaw snapped)** — a tall drop's longer airtime
  would otherwise let sprint momentum carry the bot horizontally past the narrow
  water column — without arming the MLG water-placement latch (there's no source
  to place here). Verified live: A\* planned `fallWater10` off a ledge into a
  10-block-deep pool and the bot landed at **full health** (zero fall damage);
  draining the pool makes the same goto report `no path` (dry `Fall` caps at 3
  and `WaterBucketFall` is gated off), proving the water is what enables it.
- **Parkour-place — Baritone `allowParkourPlace` parity.** A\* can now cross a
  2-block gap with a single sprint-jump onto a block placed *mid-air* during the
  leap (a new `ParkourPlace` move, gated behind `mc.bot.setting{allowParkourPlace}`,
  off by default like `allowPlace`), instead of the slow two-step sneak-bridge.
  It only fires when the landing cell has no floor of its own **and** has a
  pre-existing solid neighbour to place against (`WorldView.canParkourPlace()` +
  a new `Move.hasPlaceSupport` gate) — you can't place a floating block over open
  void, and Baritone gates on the same `canPlaceAgainst`; otherwise A\* falls back
  to `BridgePlace`. Cost 42 (parkour + place), so a real walk/bridge wins when it
  exists. The leap is a Walker concern in two phases: **leap** preserves the
  approach run-up (forward+sprint+jump off the lip) and places the landing block
  the instant a support is in reach (synthetic `clientUseItemOn` hit — the
  crosshair stays on the destination, no down-aim needed); **settle** then drops
  sprint and holds sneak so the leap momentum doesn't carry the bot off the fresh
  1-wide block into a gap beyond (sneak's ledge-guard stops it on the block).
  Arrival/step-advance hold while airborne on a `parkourPlace` edge (mirroring the
  pillar case) so the settle brake runs before "arrived". Verified live: A\*
  planned `parkourPlace2` across a 2-gap to a landing with only a *below*-type
  support (void beyond), placed the floor mid-leap, and stopped **on** the block
  at full health; the same goto with `allowParkourPlace` off reports `no path`.
- **Water-bucket (MLG) falls — Baritone `maxFallHeightBucket` parity.** A\* can
  now descend a sheer drop taller than the 3-block no-water cap (a new
  `WaterBucketFall` move for drops 4–20, gated behind
  `mc.bot.setting{allowWaterBucketFall}`, off by default like `allowPlace`)
  by stepping off the ledge, placing a water source on the landing to break the
  fall, then scooping the bucket back. Requires a water bucket in the hotbar;
  the catalog enumerates drops up to 20 and each gates on the live
  `maxWaterBucketFall` cap (default 20) + bucket availability via a new
  `WorldView.canWaterBucketFall()` (cached once per search in `beginSearch`, so
  the ~68 added candidate falls stay cheap). The move is a pure-movement edge —
  the MLG execution is a Walker concern: as the bot steps off the lip it **kills
  sprint** (so it drops near-vertically) and **latches** an MLG-fall state that
  then owns the whole descent, independent of the per-tick A\* path. Each
  airborne tick it looks straight down, finds the real impact floor under its
  *current* column, and the moment that floor is within reach right-clicks the
  water bucket (via `Item.use`, the bucket's POV-raycast placement — *not*
  `useItemOn`, which is a no-op for buckets) to spawn the source it falls into;
  on landing it scoops the source back from its feet cell (`waterBucketScoop`,
  on by default) so the bucket is reusable and the world left clean. The latch
  is essential: A\* relabels the edge to a plain `fall3` as soon as a regular
  landing comes within 3 blocks of the falling body, so dispatching on the edge
  label alone silently stopped placing water mid-fall and the bot ate the full
  drop. The move also only targets a **full, non-waterloggable** landing floor
  (`WorldView.isMlgFloor`): on a trapdoor/slab/stairs the bucket would waterlog
  the block instead of filling the landing cell, and on an end rod / partial
  block there's no flat surface to land on — so A* refuses the MLG there (no
  path → the bot stays safe) rather than diving to its death. Verified live
  (survival, **natural regen disabled** so readings are real,
  with `smoothLook` on): drops of 4 / 10 / 15 / 20 blocks each reached the goal
  at **full health — 0 fall damage** with the water scooped back and none left
  behind; negative test — drop 21 (> `maxWaterBucketFall`) reports `no path` and
  the bot stays safely on top.
- **Diagonal ascend / descend moves — Baritone `MovementDiagonal` Y-delta
  parity.** A\* can now cut the corner of a staircase in a single move
  (`DiagonalAscend` `(±1,+1,±1)` cost 19, `DiagonalDescend` `(±1,−1,±1)` cost
  14) instead of zig-zagging a cardinal `Walk`+`StepUp` / `StepDown`+`Walk`
  pair. Clearance is stricter than a flat diagonal — a rising/falling body
  sweeps the whole corner, so **both** cardinal side columns must be clear (not
  just one). Costs keep the octile heuristic admissible (a (1,1,1) displacement
  credits 14). Executes with no Walker change (ascend jumps because the waypoint
  is higher and aims at it; descend walks off the corner). Verified live: the
  bot climbed a 1-wide diagonal stone staircase end-to-end (y 151→156, five
  ascends — the only physically possible route up it).
- **Chained multi-block bridging — Baritone `allowPlace` traverse parity over
  wide gaps.** `BridgePlace` no longer re-checks the *static* world for a solid
  support under the bot's feet (the same fix `PillarUp` already carries): every
  node A\* reaches has a real-or-placed block beneath it, and that block is a
  horizontal neighbour of the gap floor we place, so the Walker's place actuator
  always finds a face to click. Previously a single bridge could only reach one
  block out from solid ground (bridge #2's support is the block #1 just placed,
  still seen as air during the search); now the bot bridges a whole chasm one
  sneak-placed block at a time. The Walker **sneaks and doesn't sprint** while a
  bridge edge is current/next, so a sprint overshoot can't carry it off the
  1-wide block into the gap. Verified live: bot bridged a 4-wide deep chasm
  (placed all four floor blocks 313–316) and stopped exactly on the far
  platform. Needs `mc.bot.setting{allowPlace}` + a placeable hotbar block
  (creative skips the inventory check).
- **Danger-avoidance cost field in A\* — Baritone avoidance parity.** Beyond the
  existing hard `isHazard` reject (which makes lava/fire impassable), the
  planner now adds a *soft* cost for standing in a cell adjacent to lava/fire
  (`WorldView.dangerCost`, summed over the 12 face-neighbours at foot/head/below
  level × `dangerPenaltyPerCell`, default 30). Routes keep a one-block buffer
  from hazards when a safe alternative exists, yet still thread a lava-lined
  corridor when it's the only way (it's a penalty, not a wall). The penalty is
  added to A*'s `g` per entered cell, so it stays admissible. **On by default**
  (`mc.bot.setting{avoidDanger}`) since it only makes routes safer; tune via
  `pathfinder.dangerPenalty` `[0,1000]`. The headless GameTest view inherits the
  `dangerCost`-returns-0 default, so CI is unaffected. Validation:
  `32_break_place.js` (toggle + range round-trip; live lava-pool routing
  verified over MCP).
- **Mob-proximity avoidance — Baritone `Avoidance` parity.** `avoidMobs`
  (off by default; changes pathing noticeably) makes A* add a distance-ramped
  cost near hostile mobs so routes give creepers/zombies a berth when they can.
  The per-node cost is cheap because hostile mobs are snapshotted **once per
  search** via the new `WorldView.beginSearch()` hook (the entity scan would be
  far too costly per node) and the penalty ramps linearly from
  `pathfinder.mobAvoidPenalty` (40) at the mob to 0 at `pathfinder.mobAvoidRadius`
  (6). Snapshot refreshes on every repath, so it tracks moving mobs. Runs on the
  client tick (entity reads are thread-safe there). Validation: `32_break_place.js`
  (toggle + range round-trip; live zombie-detour verified over MCP).
- **Break-to-move / place-to-move in A\* — Baritone `allowBreak` / `allowPlace`
  parity.** The pathfinder can now reach goals that have no pre-existing
  walkable route: it MINES through obstructing blocks, BRIDGES one-block gaps,
  and PILLARS up to gain height as part of the route, with each action's cost
  folded into A* so a detour is preferred whenever one is cheaper. Four new
  `Move` types — `TraverseBreak` (tunnel through a wall at the same Y),
  `DownBreak` (dig straight down one and drop, with a safe-landing check),
  `BridgePlace` (place a throwaway hotbar block to span a gap, then walk on),
  and `PillarUp` (Baritone `MovementPillar` — place a block underfoot while
  jumping over it to rise one level, breaking the ceiling first if blocked).
  Break cost is tool-aware (best hotbar
  tool vs. block hardness, via the vanilla mining formula); fluids and
  unbreakable blocks are `+∞` (never chosen). The Walker grew a break/place
  actuator: on reaching the cell before an action edge it snap-aims (functional
  aim never smooths), mines `toBreak` / places `toPlace`, then walks on; a
  stall triggers a repath. Both gated behind new
  `mc.bot.setting{allowBreak, allowPlace}`, **off by default** so
  `goto`/`follow`/`explore` stay non-destructive unless opted in (livestream-safe);
  `allowPlace` additionally needs a `BlockItem` in the hotbar (creative exempt).
  The A* `Result` now carries a per-step edge list (break/place actions aligned
  to the path); pure-movement edges carry none, so the all-walk hot path is
  unchanged. The Walker's pillar actuator reuses the `construct mode:"tower"`
  jump→place timing and holds position until grounded on the new block before
  advancing. Validation: `32_break_place.js` (toggle round-trip + transport
  parity; functional tunnel / bridge / pillar verified live over MCP).
- **Camera smoothing for stream/demo** — `mc.bot.setting{smoothLook:true}`
  makes the pathfinding Walker and the `mc.bot.lookAt` verb pan toward their
  target at `smoothLookDegPerTick` (default 20°/tick) instead of snapping. When
  on, `lookAt` runs as a cancellable `look` process (pos-tracking or fixed
  yaw/pitch) that converges over ticks; off (default) keeps the instant,
  process-free behavior. Functional aiming that gates an immediate raycast —
  attack, place, break, build face — always snaps, so smoothing never makes
  those actions miss. Validation: extended `19_setting_survival.js`.
- **Baritone goal-surface parity** — the `Goal` catalog now mirrors every
  `baritone.api.pathing.goals` type, re-expressed in this project's cost units:
  `GetToBlock` (stand beside/above/below a block — chests/furnaces),
  `TwoBlocks` (stand inside at foot or eye level), `Axis` (reach the nearest
  world axis/diagonal at `axisHeight`), `Inverted` (flee a goal), and
  `StrictDirection` (bore one cardinal with no fixed endpoint). Reached via new
  `mc.bot.goto` forms: `axis:true`, `goalMode:"in"/"two"/"adjacent"`,
  `direction+strict:true`, and `invert:true` (no new tools — `goto` absorbs
  them). New tunable `mc.bot.setting{pathfinder.axisHeight}` (Baritone
  `axisHeight`, default 120). Validation: `31_goal_types.js`.
- **Pathfinder A\* aligned to Baritone's method.** The best-effort fallback now
  uses **incremental cost backoff** (track the best node under a spread of
  g-vs-h weightings, commit to the most conservative candidate that travelled
  ≥ `MIN_DIST_PATH` = 5 blocks) instead of naively returning the single
  lowest-h node — successive segment ends give long-distance splicing for free.
  Node repropagation gained a **minimum-improvement** gate (Baritone's
  0.01-tick rule) for when fractional move costs land.
- `LICENSE`, `CONTRIBUTING.md`, `CHANGELOG.md`, and agent-instruction files
  (`AGENTS.md`, `CLAUDE.md`) at the project root.
- **MCP tool catalog expanded** — total now **45 tools** across nine groups
  (was 18 at v0.1.0):
- **`mc.client.chat.history` + `chat.send{awaitReplyMs}` + `mc.client.overlays`
  — fills the "agent can't see what the server said back" gap** (Phase D7).
  `chat.history{limit?, sinceSeq?}` reads the local `ChatComponent.allMessages`
  scrollback (system + player) via cached reflection so command feedback like
  `Gave 64 [Cobblestone] to Player` and advancement toast text are now
  observable. `chat.send` grew an optional `awaitReplyMs:1..30000` — after
  dispatching, it polls the chat tail and folds the next inbound message into
  the response as `{reply:{seq,text,ageTicks}}`, removing the act→sleep→history
  round-trip. `mc.client.overlays{tutorial?:bool=true, toasts?:bool=true}`
  dismisses persistent HUD overlays — sets `Options.tutorialStep=NONE` +
  `Tutorial.setStep(NONE)` so vanilla stops drawing "Move with W,A,S,D" /
  "Look around" / "Use mouse to turn" (which never naturally clear under Xvfb
  since no mouse events fire), and clears the `ToastComponent` queue
  (advancements, recipes). Prelude exposes `Agent.client.chat.send/history`
  and `Agent.client.overlays`.
- **`BackfillProcess` — Baritone analogue auto-fills cells the bot walked through**
  (Phase D8). New `mc.bot.setting` keys: `autoBackfill:bool` (default false),
  `autoBackfillBlock:id` (default `minecraft:cobblestone`),
  `autoBackfillRadius:[1,16]` (default 6). When the setting is on, every
  `clientTick` records the player's foot block to a 512-entry LRU
  `BackfillTracker`. Whenever no other process holds the slot AND the tracker
  has candidates (air cells with a solid neighbor within the radius, not the
  player's own foot/head), the bot auto-starts a `BackfillProcess` that picks
  the nearest candidate, pathfinds adjacent, sneaks, approach-centers, then
  places the configured block — same placement loop as the post-Baritone-study
  `BuildProcess`. Self-terminates when the queue empties. Reuses the
  `builder` status slot. Realistic live test: a 1×2 corridor carved through
  a solid stone mountain, with the bot stepped through in three 2-3-cell
  segments (autoBackfill on between segments). Result: cells (1,67), (4,67),
  (7,67) sealed with cobblestone — exactly the cell directly behind each
  idle-point. Ceiling cells (y=68) intentionally left untracked so the bot
  keeps headroom. The bot can only seal cells reachable from its current
  position; once a cell is sealed, the corridor behind it becomes unreachable
  (same structural limitation Baritone's BackfillProcess has unless the bot
  is continuously mining forward). Prelude exposes
  `Agent.bot.autoBackfill(on, {block,radius})`.
- **`BuildProcess` self-blocking fix — Baritone-aligned sneak + approach-center**.
  Three layered fixes after diagnosing why a 2×2×1 schematic placed only 1/4
  blocks live: (1) `findStandableNear` filters cells whose foot/head AABB
  would intersect the target. (2) `clientUseItemOn` no longer
  `setShiftKeyDown(false)` unconditionally — that was undoing
  `BuildProcess.PLACING`'s sneak right before `MultiPlayerGameMode.useItemOn`
  evaluated `Level.isUnobstructed(state, pos, CollisionContext.of(player))`,
  flipping the player's collision context back to the standing AABB.
  `SleepProcess` (the only legitimate non-sneak caller — bed right-click
  refuses while crouching) now releases shift explicitly. (3) `PLACING` gates
  the click on `horizD < 0.25` from `currentStand` center: `Walker.REACH_DIST_SQ=0.45`
  lets arrival land ~0.4 short of the stand cell, and with the sneaking AABB
  half-width 0.3 that leaves only ~0.19 clearance from the placement target's
  edge — vanilla's collision check rejects. The new gate holds `keyUp` and
  re-aims yaw toward stand-center until clearance is achieved, then sneaks
  and clicks. Live retest: 4/4 placed in 3.2 s where prior code consistently
  placed only the one entry whose target was already adjacent to the player's
  natural arrival cell.
- **`mc.bot.construct{mode:"tower"|"bridge"}` — Baritone pillar + bridge folded
  into one verb** (Hard Rule #6 — one new tool, two Processes internally).
  `mode:"tower"` pillars straight up: each cycle ensures a placeable block in
  hand, presses jump, waits ~3 ticks for the player to clear the destination
  cell, faces down, fires `useItemOn(support, UP)`; player lands on the new
  block; repeat until feet reach `height`/`targetY` (span capped at 256).
  `mode:"bridge"` sneak-walks in a chosen cardinal (forward/back/left/right
  snap to nearest yaw cardinal); on every edge the next-cell-down has no
  support, stops walking, faces the forward face of the current support and
  fires `useItemOn(support, forwardFace)` to extend the bridge; resumes
  walking once the new support is solid (distance capped at 64). Both reuse
  the `builder` status slot. Optional `block:"id"` picks a specific stack;
  default auto-selects the first BlockItem in hotbar. Stops on no-block,
  target reached, or stuck (no Y/XZ gain in 60–80 ticks). Prelude exposes
  `Agent.bot.construct(opts)` plus thin aliases `Agent.bot.tower(opts)` and
  `Agent.bot.bridge(opts)` that pre-fill `mode`. `releaseKeys()` now also
  clears `keyShift` + the logical sneak flag so BridgeProcess cancellation
  doesn't leave the player crouched.
- **`mc.bot.sleep` — Baritone `SleepBehavior` analogue**. Scans loaded chunks
  for the nearest `BlockTags.BEDS` block within `radius` (default 16, max 64),
  pathfinds to a `Goal.Near(bed, 2)`, faces, right-clicks. Pass `pos:{x,y,z}`
  to target a specific bed (skip the scan). Vanilla owns all sleep gating
  (must be night or thunderstorm, no nearby hostile mobs, bed not already
  occupied); rejections surface as `goto.lastError` on the next `mc.bot.status`
  tick. Process completes once `LocalPlayer.isSleeping()` or after a ~2s
  USE-phase timeout. Reuses the `goto` status slot since walking is the
  dominant phase — no `BotState` schema bump.
- **Baritone-aligned bot surface** — `mc.bot.goto` accepts new Baritone-style
  selectors: `block:"id"` (nearest matching block within radius), `entity:"type"`
  / `entityId:N` (track an entity), `direction:"forward|back|north|..."` +
  `distance:N` (Baritone `thisway` / `tunnel`), `waypoint:"name"` (saved
  position). `mc.bot.waypoint` (new tool) saves/lists/gets/deletes named
  in-memory positions. `mc.bot.setting` gains `autoEat` (hold useItem on a food
  item while food≤threshold), `autoRespawn` (auto-click DeathScreen Respawn),
  `autoEatFoodThreshold`, `pathfinder.maxNodes`, `pathfinder.maxMs`. All
  selectors fit existing tools — only `waypoint` justified its own surface.
- **`mc.bot.clearArea` Baritone sel-system parity** — same tool now handles
  `clear` (default), `fill:'id'` (break + place each cell), and
  `replace:{from,to}` (only act on matching cells, leave 'to' behind). Cap
  stays 4096 vol; fill/replace need the block in inventory. One unified
  `BboxFillProcess` replaces the old `ClearAreaProcess`.
- **`mc.bot.setting{blocksToAvoid:[id,...]}`** — Baritone `blocksToAvoid`
  parity. Pathfinder treats these as hazards in addition to the built-in
  set (lava/fire/magma/cactus/sweet-berries/powder-snow/wither-rose). Whole-
  list write; invalid ids reject the entire write.
- **PathFinder `Parkour2` Move** — 2-block cardinal leap at same Y over a
  real gap (no stand-able cell between). Cost 22 so plain walking always
  wins when valid. Walker auto-jumps when next waypoint is ≥1.8 horiz at
  same Y. Baritone `allowParkour` analogue.
- **`mc.bot.setting{autoSwim:true}`** — holds jump while fully submerged so
  the bot rises to the surface rather than drowning. Yields to active
  walker processes that own keyJump.
- **`mc.bot.status.lastPath`** — surfaces the most recent A* result
  ({expanded, ms, goalReached, finalCost, pathLen}) so callers can debug
  pathing failures (low expanded + goalReached=false = unreachable goal).
- **PathFinder `Parkour3` + `Parkour2Diagonal` Moves** — Baritone parkour
  set rounded out: 3-block cardinal leap (sprint-jump max, cost 32) and
  2-block 45° diagonal leap that bridges inside L-corners (cost 33). Same
  gap-requirement as `Parkour2` (no stand-able floor under the air column)
  so a Walk-chain alternative wins when valid. Walker's parkour heuristic
  (`horizD > 1.8` at same Y → hold jump) naturally covers all three sizes.
- **`mc.bot.farm`** — Baritone `farm` analogue. New tool (justified — new
  verb, no existing tool covers harvest-and-replant). Walks a 2D bbox
  (≤4096 XZ cells), scans for mature `wheat` / `carrots` / `potatoes` /
  `beetroots` (detected via `CropBlock.isMaxAge`), breaks each, then holds
  useItem on the farmland with the dropped seed in hand. `replant:false`
  to harvest-only; `crops:[...]` to restrict the set. Status surfaces under
  the `builder` slot (same as `clearArea`/`build`).
- **PathFinder `Parkour4` Move + `setting{allowParkour4:bool}`** — Baritone
  `allowParkour4` analogue. 4-block cardinal leap (cost 42) gated by the
  toggle (default off — leap is at the edge of vanilla sprint+jump physics
  and usually needs jump-boost / Speed to land cleanly). Gate is checked
  inside `Parkour4.valid()`, so A* simply never emits it when the toggle is
  off — no expansion-budget impact.
- **`setting{autoTool:bool}`** — Baritone `autoTool` analogue. When the
  crosshair points at a breakable block and no bot process owns hotbar
  selection, swap to the hotbar slot with the best destroy speed (prefers
  correct-tool-for-drops). Default off so scripted hotbar layouts aren't
  fought tick-to-tick.
- **PathFinder `Parkour3Diagonal` Move** — 3-block 45° diagonal leap (cost
  47), gated behind the same `allowParkour4` toggle as `Parkour4` since
  the horizontal reach (~4.24 blocks) is at the same edge of vanilla
  physics. Conservative validity check sweeps the entire 2×2 corner column
  at foot+head before emitting.
- **`Agent.bot.tunnel(opts)` prelude helper** — Baritone tunnel without a
  new MCP tool. Reads `mc.observe.player`, snaps yaw to nearest cardinal
  (for `forward`/`back`/`left`/`right`), computes the corridor bbox, and
  dispatches `mc.bot.clearArea`. Accepts absolute compass directions too
  (`north`/`south`/`east`/`west`/`up`/`down`). Optional `fill:'id'`
  forwards to clearArea's fill mode for instant-bridge corridors.
- **`mc.bot.build{schematicBase64}` — Sponge .schem (v1/v2/v3) loader**.
  Accepts a base64-encoded `.schem` payload alongside the existing
  procedural `schematic` object (mutually exclusive). NBT decoded with
  `NbtIo` (auto-detects gzip vs raw), Palette→base block id mapping
  strips state suffixes, varint-packed BlockData unpacked in X→Z→Y
  order. BlockEntities and biomes are intentionally dropped — BuildProcess
  only places vanilla block ids. Same 4096-block cap as procedural mode.
  - `mc.observe.player` — snapshot of player pos / look / health / hand /
    hotbar / selectedSlot. Client-MCP fallback also returns `inventory[]`,
    `saturation`, `effects[]`, `time:{dayTime,dayOfWorld,timeOfDay,phase}`,
    and the crosshair `hit` HitResult so the full state is reachable without
    opening any screen.
  - `mc.observe.container` — BlockEntity slot contents at `pos`; omit `pos`
    to read the currently open container menu (player inv / crafting / chest).
  - `mc.action.fill` — fill an axis-aligned box (≤ 32^3) in one server-thread hop.
  - `mc.action.placeMany` — place a heterogeneous list of {pos,type} (≤ 4096).
    Covers the single-block case too (`{blocks:[{pos,type}]}`).
  - `mc.wait.event` / `mc.wait.worldReady` / `mc.wait.condition` — long-poll
    primitives that block the worker thread (never the server thread) up to
    120s, with a generic invoke→field→truthy/equals matcher in `condition`.
  - 13 `mc.bot.*` client-side processes — `goto`, `mine`, `build`, `clearArea`,
    `follow`, `explore`, `runAway`, `lookAt`, `useItem` (pos optional;
    absorbed former `useItemOn`), `attackEntity` (left-click a mob),
    `cancel`, `status`, `setting` (also absorbs former `pause`/`resume` as
    `{paused:true|false}`). Long-running tasks ride an in-mod A* `PathFinder`
    (no baritone, no mineflayer); `useItem` / `lookAt` / `attackEntity` are
    instant.
  - `mc.client.input.slotClick` — Menu.clicked with explicit ClickType
    (pickup / quickMove for shift-click / throw for Q-drop / swap / clone /
    pickupAll); the only way to get shift-click without spoofing GLFW
    modifier state.
- Client-MCP fallback for `mc.query` — `q='entities'` scans `ClientLevel`
  when no server is attached and includes numeric `id` per row (suitable for
  `mc.bot.attackEntity`); `q='blocks'` scans `ClientLevel` too, with radius
  capped at 16.
- `mc.client.screen.tree` includes `causeOfDeath` when the current screen is
  a `DeathScreen` (reflectively read so the client surfaces the kill-cause
  text the player sees on death).
- Validation scripts: `11_script_eval.js`, `12_use_item.js`,
  `13_set_hotbar_slot.js`, `14_type_text_and_key.js`,
  `15_input_slot_click.js`, `16_attack_entity.js`, `17_goto_selectors.js`,
  `18_waypoint.js`, `19_setting_survival.js`, `20_clearArea_modes.js`,
  `21_blocks_to_avoid.js`, `22_phase_c.js`, `23_phase_d.js`,
  `24_phase_d2.js`, `25_phase_d3.js`, `26_schematic_loader.js`. 51 cases
  must pass.

### Fixed
- `mc.bot.build` PLACING phase now drives the real
  `MultiPlayerGameMode.useItemOn` simulation with a synthetic `BlockHitResult`
  instead of bypassing through `server.setBlock`. The earlier bypass was a
  Phase-3 expedient flagged in `BotApiImpl.java`; the synthetic
  `BlockHitResult` sidesteps the stale `Minecraft.hitResult` race that
  motivated the bypass.
- `mc.observe.eventsSince` no longer NPEs when `cursor` is omitted —
  defaults to 0 (return whatever is still in the buffer).
- `mc.bot.mine` adds a COLLECT phase after the quota is met: iterates through
  recent break positions so dropped items get picked up. Without this the
  player walked away with a counter incremented but an empty inventory.
- `PathFinder` expansion budget bumped 20000→100000 — surface-to-tree-canopy
  and other vertical traversals no longer hit "no path (expanded=20000)".

### Changed
- Tool consolidation (back-compat helpers retained in prelude):
  - `mc.bot.useItemOn` folded into `mc.bot.useItem` (pos-mode).
  - `mc.bot.pause` / `mc.bot.resume` folded into
    `mc.bot.setting{paused:bool}`.
  - `mc.action.placeBlock` folded into `mc.action.placeMany` (single entry).
  - `mc.observe.area` folded into `mc.query{q:'blocks', filter:{in_radius,type?}}`
    (client fallback preserved).
  - `mc.client.screen.openInventory` / `openPause` removed — reach them via
    `mc.client.input.key{key:'E'}` / `{key:'ESCAPE'}`, the vanilla keybind path.
- Tool descriptions trimmed ~34% (19570 → 12931 chars) for cheaper schema
  delivery to LLM clients.
- Smoke-test artifacts now land in `fabric/run/smoke/` instead of a top-level
  `smoke-shots/` directory.
- README, `README-zh_CN.md`, and `docs/guide/mcp-clients.md` updated to reflect the
  consolidated 40-tool catalog and the fact that RPC + MCP come up at client
  init (TitleScreen-connectable), not only at `onServerStarting`.

### Removed
- Stray `*-run.log` files at the project root and the committed `smoke-shots/`
  artifacts; they are local-run outputs and should never have been tracked.
- Dead Java for the merged tools — `ClientDriverApi.openInventory` /
  `openPause`, `BotApi.pause` / `resume`, and their impls; routes call only
  the merged surface now.

## [0.1.0] — 2026-05-26

Phase 1 — perceive + act + minimal client driving — complete and verified
end-to-end.

### Added
- **DriverApi**: single source of truth (~900 lines), routes every method
  through `DriverApi.route(method, params)` on the server thread.
- **MCP Streamable HTTP server** on `http://127.0.0.1:<port>/mcp`, exposing
  18 tools across five groups (`mc.system.*`, `mc.observe.*`, `mc.action.*`,
  `mc.query`, `mc.script.eval`, `mc.client.*`).
  - Spec-conformant: `initialize` protocol-version negotiation, Origin header
    validation (loopback allowlist), MCP `image` content blocks for screenshots,
    `text+image` envelope for multimodal vision.
- **WebSocket RPC server** on `ws://127.0.0.1:<port>/rpc`, JSON-NDJSON, same
  DriverApi surface.
- **In-JVM Rhino scripting** (`dev.latvian.mods:rhino:2101.2.7-build.81`)
  - Sandboxed via `ScriptClassFilter`: blocks `Runtime`, `ProcessBuilder`,
    `Thread`, `File`, `Socket`, reflection, JDK internals.
  - `mc.script.eval` adds a wall-clock deadline enforced via Rhino's
    instruction-count observer.
- **Brigadier `/agent` subcommands**: `test`, `test list`, `test result`,
  `port`, `mcp`, `reload`.
- **Validation suite**: 11 `*.js` scripts under
  `common/src/main/resources/data/worlddriver/scripts/agent_validation/`,
  expanded into 36 GameTest cases. Asserts byte-identical results across all
  three transports.
- **Cross-platform parity**: same `common/` sources ship on Fabric (1.21.1) and
  NeoForge (1.21.1) via Architectury.
- **Project-local `.mcp.json`** at the workspace root for zero-config wiring
  into Claude Code, Cursor, Continue, Codex, MCP Inspector.
- **Docs**: `docs/guide/mcp-clients.md` (per-client connection guide),
  `docs/guide/claude-desktop-config.example.json`.

[Unreleased]: https://github.com/AI-assisted-Minecraft-Developers/worlddriver/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/AI-assisted-Minecraft-Developers/worlddriver/releases/tag/v0.1.0

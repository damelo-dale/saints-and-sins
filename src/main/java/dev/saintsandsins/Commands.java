package dev.saintsandsins;

import com.google.gson.JsonObject;
import com.mojang.brigadier.context.CommandContext;
import dev.saintsandsins.CorinthioState.PlayerData;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

final class Commands {
    private Commands() {}

    static void init() {
        CommandRegistrationCallback.EVENT.register((d, reg, env) -> d.register(literal("corinthio")
                .then(literal("faction").executes(Commands::faction))
                .then(literal("rep").executes(Commands::rep))
                .then(literal("reset").requires(s -> s.hasPermissionLevel(2))
                        .then(argument("player", EntityArgumentType.player()).executes(c -> {
                            if (!active(c)) return 0;
                            ServerPlayerEntity p = EntityArgumentType.getPlayer(c, "player");
                            CorinthioState st = CorinthioState.of(c.getSource().getServer());
                            st.players.remove(p.getUuid());
                            st.markDirty();
                            QuestService.sync(p);
                            Net.ui(p, "faction", new JsonObject());
                            c.getSource().sendFeedback(() -> Text.literal("Reset Corinthio progress for " + p.getName().getString()), true);
                            return 1;
                        })))
                .then(literal("rebuildhub").requires(s -> s.hasPermissionLevel(2)).executes(c -> {
                    if (!active(c)) return 0;
                    int n = Hub.respawnNpcs(c.getSource().getServer());
                    c.getSource().getServer().getPlayerManager().getPlayerList().forEach(QuestService::sync);
                    c.getSource().sendFeedback(() -> Text.literal("Placed " + n + " NPCs at Pilgrim's Cross"), true);
                    return n;
                }))
                // testing: /corinthio quest <id> starts a quest at once, whatever its requirements
                .then(literal("item").requires(s -> s.hasPermissionLevel(2))
                        .then(argument("id", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(c -> {
                            ServerPlayerEntity pl = c.getSource().getPlayerOrThrow();
                            dev.saintsandsins.rpg.Rpg.reward(pl, net.minecraft.util.Identifier.of("corinthio", com.mojang.brigadier.arguments.StringArgumentType.getString(c, "id")), 1);
                            return 1; })))
                .then(literal("level").requires(s -> s.hasPermissionLevel(2))
                        .then(argument("n", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 60)).executes(c -> {
                            ServerPlayerEntity pl = c.getSource().getPlayerOrThrow();
                            int n = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "n");
                            var rd = dev.saintsandsins.rpg.Rpg.data(pl);
                            while (rd.level < n) dev.saintsandsins.rpg.Rpg.giveXp(pl, dev.saintsandsins.rpg.RpgData.xpToNext(rd.level) - rd.xp);
                            return 1; })))
                .then(literal("money").requires(s -> s.hasPermissionLevel(2))
                        .then(argument("copper", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0)).executes(c -> {
                            ServerPlayerEntity pl = c.getSource().getPlayerOrThrow();
                            dev.saintsandsins.rpg.Rpg.data(pl).copper += com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "copper");
                            return 1; })))
                .then(literal("captest").requires(s -> s.hasPermissionLevel(2))
                        .executes(c -> { dev.saintsandsins.rpg.Combat.capTest(c.getSource().getPlayerOrThrow(), false); return 1; })
                        .then(literal("report").executes(c -> { dev.saintsandsins.rpg.Combat.capTest(c.getSource().getPlayerOrThrow(), true); return 1; })))
                // testing: /corinthio node teleports you beside the nearest gathering node
                .then(literal("node").requires(s -> s.hasPermissionLevel(2)).executes(c -> {
                    ServerPlayerEntity pl = c.getSource().getPlayerOrThrow();
                    var pos = dev.saintsandsins.prof.Professions.nearestNode(pl, true);
                    if (pos == null) { c.getSource().sendError(net.minecraft.text.Text.literal("No node nearby.")); return 0; }
                    pl.teleport(pl.getServerWorld(), pos.getX() + 2.5, pos.getY(), pos.getZ() + 0.5, 90, 40);
                    return 1; }))
                .then(literal("partytest").requires(s -> s.hasPermissionLevel(2)).executes(c -> {
                    dev.saintsandsins.rpg.Party.test(c.getSource().getPlayerOrThrow()); return 1; }))
                // testing: /corinthio instance <id> goes straight in; /corinthio entrance <id> to the arch in the world
                .then(literal("instance").requires(s -> s.hasPermissionLevel(2))
                        .then(argument("id", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(c -> {
                            String r = dev.saintsandsins.rpg.Instances.testEnter(c.getSource().getPlayerOrThrow(), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "id"));
                            if (!r.isEmpty()) c.getSource().sendError(Text.literal(r));
                            return 1; })))
                .then(literal("entrance").requires(s -> s.hasPermissionLevel(2))
                        .then(argument("id", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(c -> {
                            ServerPlayerEntity pl = c.getSource().getPlayerOrThrow();
                            var pos = dev.saintsandsins.rpg.Instances.entrance(pl, com.mojang.brigadier.arguments.StringArgumentType.getString(c, "id"));
                            if (pos == null) { c.getSource().sendError(Text.literal("No such instance.")); return 0; }
                            var o = pl.getServer().getOverworld();
                            pl.teleport(o, pos.getX() + 4.5, pos.getY(), pos.getZ() + 0.5, 90, 0);
                            return 1; })))
                .then(literal("nodes").requires(s -> s.hasPermissionLevel(2)).executes(c -> {
                    String rep = dev.saintsandsins.prof.Professions.areaReport(c.getSource().getPlayerOrThrow());
                    c.getSource().sendFeedback(() -> net.minecraft.text.Text.literal(rep), false);
                    return 1; }))
                .then(literal("sitecheck").requires(s -> s.hasPermissionLevel(2)).executes(c -> SiteCheck.run(c.getSource())))
                .then(literal("survey").requires(s -> s.hasPermissionLevel(2)).executes(c -> {
                    String s = dev.saintsandsins.world.Regions.survey(dev.saintsandsins.world.CorinthioWorld.get().data);
                    try { java.nio.file.Files.writeString(java.nio.file.Path.of("survey.txt"), s); } catch (Exception e) { /* logged below */ }
                    SaintsAndSins.LOG.info("Survey:\n{}", s);
                    c.getSource().sendFeedback(() -> net.minecraft.text.Text.literal("See survey.txt"), false);
                    return 1;
                }))
                // testing: /corinthio join <faction> [sin] swears you to a faction and sends you to its start
                .then(literal("join").requires(s -> s.hasPermissionLevel(2))
                        .then(argument("faction", com.mojang.brigadier.arguments.StringArgumentType.word())
                                .executes(c -> join(c, null))
                                .then(argument("sin", com.mojang.brigadier.arguments.StringArgumentType.word())
                                        .executes(c -> join(c, com.mojang.brigadier.arguments.StringArgumentType.getString(c, "sin"))))))
                .then(literal("prologue").requires(s -> s.hasPermissionLevel(2))
                        .executes(c -> { Prologue.start(c.getSource().getPlayerOrThrow(), null); return 1; })
                        .then(argument("faction", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(c -> {
                            Faction f = Faction.byId(com.mojang.brigadier.arguments.StringArgumentType.getString(c, "faction"));
                            if (f == null) { c.getSource().sendError(Text.literal("Factions: sons_of_st_george, ashen, mishi, aquillar, wheel")); return 0; }
                            Prologue.start(c.getSource().getPlayerOrThrow(), f);
                            return 1;
                        })))
                .then(literal("looks").requires(s -> s.hasPermissionLevel(2)).executes(c -> { Creation.open(c.getSource().getPlayerOrThrow(), "looks"); return 1; }))
                .then(literal("hub").requires(s -> s.hasPermissionLevel(2)).executes(c -> {
                    ServerPlayerEntity pl = c.getSource().getPlayerOrThrow();
                    var st = CorinthioState.of(pl.getServer());
                    pl.teleport(pl.getServerWorld(), st.hubX + 0.5, st.hubY + 1, st.hubZ + 0.5, pl.getYaw(), pl.getPitch());
                    return 1; }))
                .then(literal("combattest").requires(s -> s.hasPermissionLevel(2)).executes(c -> {
                    var src = c.getSource();
                    for (int lv : new int[]{10, 60}) for (int gap = 0; gap <= 3; gap++) {
                        java.util.EnumMap<dev.saintsandsins.rpg.Combat.Outcome, Integer> m = new java.util.EnumMap<>(dev.saintsandsins.rpg.Combat.Outcome.class);
                        int sm = 0;
                        for (int k = 0; k < 20000; k++) {
                            m.merge(dev.saintsandsins.rpg.Combat.meleeRoll(lv + gap, true, 5 * lv, 0, 5, false), 1, Integer::sum);
                            if (dev.saintsandsins.rpg.Combat.spellMisses(lv, lv + gap, 0)) sm++;
                        }
                        StringBuilder b = new StringBuilder("L" + lv + " vs +" + gap + ":");
                        m.forEach((o, v) -> b.append(" ").append(o.label).append(String.format(" %.1f%%", v / 200.0)));
                        b.append(String.format(" | spell miss %.1f%%", sm / 200.0));
                        String line = b.toString();
                        src.sendFeedback(() -> Text.literal(line), false);
                        dev.saintsandsins.SaintsAndSins.LOG.info("combattest {}", line);
                    }
                    for (int arm : new int[]{30, 120, 340}) {
                        String line = "armor " + arm + " vs L60: " + Math.round(dev.saintsandsins.rpg.Combat.armorReduction(arm, 60) * 1000) / 10.0 + "%";
                        dev.saintsandsins.SaintsAndSins.LOG.info("combattest {}", line);
                    }
                    return 1; }))
                .then(literal("quest").requires(s -> s.hasPermissionLevel(2))
                        .then(argument("id", com.mojang.brigadier.arguments.StringArgumentType.word())
                                .suggests((c, b) -> net.minecraft.command.CommandSource.suggestMatching(Content.QUESTS.keySet(), b))
                                .executes(c -> {
                                    if (!active(c)) return 0;
                                    ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                                    String id = com.mojang.brigadier.arguments.StringArgumentType.getString(c, "id");
                                    Content.Quest q = Content.QUESTS.get(id);
                                    if (q == null) { c.getSource().sendError(Text.literal("No quest " + id)); return 0; }
                                    PlayerData pd = QuestService.data(p);
                                    pd.done.remove(id);
                                    pd.active.put(id, new int[q.objectives().size()]);
                                    CorinthioState.of(p.getServer()).markDirty();
                                    QuestService.sync(p);
                                    c.getSource().sendFeedback(() -> Text.literal("Started " + q.title()), false);
                                    return 1;
                                })))));
    }

    private static boolean active(CommandContext<ServerCommandSource> c) {
        if (Corinthio.isActive(c.getSource().getServer())) return true;
        c.getSource().sendError(Text.literal("This is not a Corinthio world. Create a world with the 'Corinthio' world type."));
        return false;
    }

    private static int faction(CommandContext<ServerCommandSource> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (!active(c)) return 0;
        ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
        PlayerData d = QuestService.data(p);
        if (d.faction == null) { Net.ui(p, "faction", new JsonObject()); return 1; }
        p.sendMessage(Text.literal("You serve ").append(Text.literal(d.faction.displayName).withColor(d.faction.color & 0xFFFFFF))
                .append(d.sin != null ? Text.literal(" (patron: " + d.sin.displayName + ")") : Text.empty()), false);
        return 1;
    }

    private static int join(CommandContext<ServerCommandSource> c, String sinId) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (!active(c)) return 0;
        Faction f = Faction.byId(com.mojang.brigadier.arguments.StringArgumentType.getString(c, "faction"));
        if (f == null) { c.getSource().sendError(Text.literal("Factions: sons_of_st_george, ashen, mishi, aquillar, wheel")); return 0; }
        Sin sin = sinId == null ? null : Sin.byId(sinId);
        if (sinId != null && sin == null) { c.getSource().sendError(Text.literal("Sins: pride, greed, wrath, gluttony, envy, sloth, lust")); return 0; }
        ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
        PlayerData d = QuestService.data(p);
        d.faction = null;   // pickFaction only swears an unsworn character
        QuestService.pickFaction(p, d, f.id, sin != null ? sin.name().toLowerCase(java.util.Locale.ROOT) : "later");
        Prologue.finish(p, f, false);
        return 1;
    }

    private static int rep(CommandContext<ServerCommandSource> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (!active(c)) return 0;
        ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
        PlayerData d = QuestService.data(p);
        for (Faction f : Faction.values()) {
            int r = d.rep[f.ordinal()];
            p.sendMessage(Text.literal(f.displayName).withColor(f.color & 0xFFFFFF)
                    .append(Text.literal(": " + Faction.standing(r) + " (" + r + ")")), false);
        }
        return 1;
    }
}

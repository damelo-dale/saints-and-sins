package dev.saintsandsins.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.saintsandsins.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;

/** What the client knows: whether this is a Corinthio world, the last sync from the server, and camera state. */
public final class ClientState {
    private ClientState() {}

    public static boolean active;
    public static JsonObject sync = new JsonObject();

    /** Camera distance in blocks (smoothed towards targetZoom); below 1 the view goes first person. */
    public static final float DEFAULT_ZOOM = 9f, MAX_ZOOM = 30f;
    public static float zoom = DEFAULT_ZOOM, targetZoom = DEFAULT_ZOOM;
    /** Camera orbit around the character (left-drag), in degrees. */
    public static float freeYaw, freePitch;
    public static int targetId = -1;

    static void reset() {
        active = false;
        Cine.active = false;
        Skins.clear();
        sync = new JsonObject();
        targetId = -1;
        freeYaw = freePitch = 0;
        Controls.reset();
        KeyProfile.restore();
        RpgClient.reset();
    }

    static void onUi(String kind, String json) {
        MinecraftClient c = MinecraftClient.getInstance();
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        switch (kind) {
            case "sync" -> {
                boolean was = active;
                active = o.has("active") && o.get("active").getAsBoolean();
                sync = o;
                if (active && !was) activate(c);
                if (c.currentScreen instanceof QuestLogScreen log) log.refresh();
            }
            case "faction" -> c.setScreen(new FactionScreen());
            case "create" -> c.setScreen(new CreationScreen(o));
            case "cine", "cam", "sub", "card", "fade", "shake", "choice", "cut", "mood" -> Cine.onUi(kind, o);
            case "looks" -> {
                for (var e : o.entrySet()) {
                    var v = e.getValue().getAsJsonObject();
                    var a = v.getAsJsonArray("looks");
                    int[] l = new int[a.size()];
                    for (int i = 0; i < l.length; i++) l[i] = a.get(i).getAsInt();
                    Skins.set(java.util.UUID.fromString(e.getKey()), dev.saintsandsins.rpg.Race.byId(str(v, "race")), l);
                }
            }
            case "dialogue" -> c.setScreen(new DialogueScreen(o));
            case "quest" -> c.setScreen(new QuestScreen(o));
            default -> RpgClient.onUi(kind, o);
        }
    }

    private static void activate(MinecraftClient c) {
        KeyProfile.apply();
        zoom = targetZoom = DEFAULT_ZOOM;
        if (c.options.getPerspective() != Perspective.THIRD_PERSON_BACK) c.options.setPerspective(Perspective.THIRD_PERSON_BACK);
        if (c.currentScreen == null && c.mouse.isCursorLocked()) c.mouse.unlockCursor();
    }

    private static boolean skipHeld;

    static void tick(MinecraftClient c) {
        Music.tick(c);
        if (Cine.active) {
            Cine.tick(c);
            boolean bs = c.currentScreen == null && net.minecraft.client.util.InputUtil.isKeyPressed(c.getWindow().getHandle(), org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE);
            if (bs && !skipHeld) Cine.skip();
            skipHeld = bs;
            for (var k : c.options.allKeys) while (k.wasPressed()) {}
            return;
        }
        if (!active || c.player == null) return;
        if (c.currentScreen == null) {
            while (ClientMod.journal.wasPressed()) c.setScreen(new QuestLogScreen());
            while (ClientMod.character.wasPressed()) WindowsScreen.toggle(WindowsScreen.Panel.CHARACTER);
            while (ClientMod.bags.wasPressed()) WindowsScreen.toggle(WindowsScreen.Panel.BAGS);
            while (ClientMod.spellbook.wasPressed()) WindowsScreen.toggle(WindowsScreen.Panel.SPELLBOOK);
            while (ClientMod.professions.wasPressed()) Hud.micro(c, 5);
            while (ClientMod.talents.wasPressed()) WindowsScreen.toggle(WindowsScreen.Panel.TALENTS);
            while (ClientMod.autorun.wasPressed()) Controls.autorun = !Controls.autorun;
            while (ClientMod.walk.wasPressed()) Controls.walking = !Controls.walking;
            while (ClientMod.targetNearest.wasPressed()) Controls.tabTarget(c);
        }
        Controls.tick(c);
        RpgClient.tick(c);
        if (targetId != -1) {
            Entity t = c.world.getEntityById(targetId);
            if (!(t instanceof LivingEntity le) || !le.isAlive() || t.squaredDistanceTo(c.player) > 60 * 60) { targetId = -1; Controls.autoAttack = false; }
        }
    }

    /** Left-drag orbits the camera without turning the character. */
    public static boolean orbiting() {
        MinecraftClient c = MinecraftClient.getInstance();
        return active && c.currentScreen == null && Controls.leftDown && !Controls.rightDown && !c.options.getPerspective().isFirstPerson();
    }

    public static void zoom(double wheel) {
        MinecraftClient c = MinecraftClient.getInstance();
        float before = targetZoom;
        float step = Math.max(0.75f, targetZoom * 0.15f);
        targetZoom = (float) Math.max(0, Math.min(MAX_ZOOM, targetZoom - wheel * step));
        if (targetZoom < 1f && before >= 1f) { c.options.setPerspective(Perspective.FIRST_PERSON); zoom = 0; }
        else if (targetZoom >= 1f && (before < 1f || c.options.getPerspective().isFirstPerson())) {
            if (targetZoom < 1.5f) targetZoom = 1.5f;
            zoom = 1.5f;
            c.options.setPerspective(Perspective.THIRD_PERSON_BACK);
        }
    }

    public static void send(String action, String a, String b, int entity) {
        if (ClientPlayNetworking.canSend(Net.Act.ID)) ClientPlayNetworking.send(new Net.Act(action, a, b, entity));
    }

    /** "!", "?" (ready), "q" (in progress) or "" for an NPC. */
    public static String marker(String npcId) {
        if (!sync.has("markers")) return "";
        JsonObject m = sync.getAsJsonObject("markers");
        return m.has(npcId) ? m.get(npcId).getAsString() : "";
    }

    public static String str(JsonObject o, String k) { return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : ""; }
}

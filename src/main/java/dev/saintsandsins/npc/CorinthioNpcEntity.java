package dev.saintsandsins.npc;

import net.minecraft.util.math.BlockPos;
import dev.saintsandsins.Content;
import dev.saintsandsins.QuestService;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

/** A quest giver or townsperson. Who it is comes from an NPC definition in the data pack (see {@link Content.Npc}). */
public class CorinthioNpcEntity extends PathAwareEntity {
    private static final TrackedData<String> NPC_ID = DataTracker.registerData(CorinthioNpcEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<String> NAME = DataTracker.registerData(CorinthioNpcEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<String> TITLE = DataTracker.registerData(CorinthioNpcEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<String> SKIN = DataTracker.registerData(CorinthioNpcEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<String> FACTION = DataTracker.registerData(CorinthioNpcEntity.class, TrackedDataHandlerRegistry.STRING);

    // daily routine state (server only; see Routine)
    BlockPos home; String stepKey; BlockPos target; long nextPick, pauseUntil; int patrol;
    private java.util.List<Routine.Step> routine; private Content.Npc routineFor;

    public Content.Npc def() { return Content.NPCS.get(npcId()); }

    @Override
    protected void mobTick() {
        super.mobTick();
        if (age % 20 != 0 || isActor() || npcId().equals("escort")) return;
        Content.Npc d = def();
        if (d != routineFor) { routineFor = d; routine = Routine.of(d); if (routine == null) { setInvisible(false); var sp = getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED); if (sp != null) sp.setBaseValue(0.0); } }
        if (routine != null) Routine.tick(this, routine);
    }

    public CorinthioNpcEntity(EntityType<? extends PathAwareEntity> type, World world) {
        super(type, world);
        setPersistent();
        setInvulnerable(true);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 20.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.0);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(NPC_ID, "");
        b.add(NAME, "");
        b.add(TITLE, "");
        b.add(SKIN, "steve");
        b.add(FACTION, "");
    }

    @Override
    protected void initGoals() {
        goalSelector.add(1, new LookAtEntityGoal(this, PlayerEntity.class, 8.0f));
        goalSelector.add(2, new LookAroundGoal(this));
    }

    public void apply(Content.Npc def) {
        dataTracker.set(NPC_ID, def.id());
        dataTracker.set(NAME, def.name());
        dataTracker.set(TITLE, def.title());
        dataTracker.set(SKIN, def.skin());
        dataTracker.set(FACTION, def.faction() != null ? def.faction().id : "");
    }

    /** A cutscene actor: no quest, no label. */
    public void actor(String id, String name, String skin) {
        dataTracker.set(NPC_ID, id); dataTracker.set(NAME, name); dataTracker.set(TITLE, ""); dataTracker.set(SKIN, skin); dataTracker.set(FACTION, "");
    }
    /** Someone a quest asks you to escort: they can be hurt, and they walk. */
    public void escort(String name, String skin) {
        dataTracker.set(NPC_ID, "escort"); dataTracker.set(NAME, name); dataTracker.set(TITLE, "Escort"); dataTracker.set(SKIN, skin); dataTracker.set(FACTION, "");
    }
    public boolean isActor() { return npcId().startsWith("actor_"); }

    public String npcId() { return dataTracker.get(NPC_ID); }
    public String npcName() { return dataTracker.get(NAME); }
    public String npcTitle() { return dataTracker.get(TITLE); }
    public String skin() { return dataTracker.get(SKIN); }
    public String factionId() { return dataTracker.get(FACTION); }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND) return ActionResult.PASS;
        if (isInvisible()) return ActionResult.PASS;   // indoors for the night
        if (!getWorld().isClient && player instanceof ServerPlayerEntity sp) {
            pauseUntil = getWorld().getTime() + 200;   // stop to talk
            getNavigation().stop();
            Content.Npc def = Content.NPCS.get(npcId());
            if (def != null) apply(def);            // pick up data pack edits
            getLookControl().lookAt(player, 30f, 30f);
            QuestService.interact(sp, this);
        }
        return ActionResult.success(getWorld().isClient);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (source.isOf(DamageTypes.OUT_OF_WORLD) || source.isOf(DamageTypes.GENERIC_KILL)) return super.damage(source, amount);
        if (npcId().equals("escort")) return super.damage(source, amount);
        return false;
    }

    @Override public boolean isPushable() { return false; }
    @Override protected void pushAway(Entity entity) {}
    @Override public boolean canImmediatelyDespawn(double distanceSquared) { return false; }
    @Override public boolean canBeLeashed() { return false; }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putString("NpcId", npcId());
        nbt.putString("NpcName", npcName());
        nbt.putString("NpcTitle", npcTitle());
        nbt.putString("NpcSkin", skin());
        nbt.putString("NpcFaction", factionId());
        if (home != null) nbt.putLong("NpcHome", home.asLong());
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        dataTracker.set(NPC_ID, nbt.getString("NpcId"));
        dataTracker.set(NAME, nbt.getString("NpcName"));
        // a renamed NPC (see tools/assign_staff.pl) takes its current name and look from the data, not the ones saved with it
        var def = dev.saintsandsins.Content.NPCS.get(nbt.getString("NpcId"));
        if (def != null && def.name() != null && !def.name().isEmpty()) dataTracker.set(NAME, def.name());
        dataTracker.set(TITLE, nbt.getString("NpcTitle"));
        dataTracker.set(SKIN, nbt.contains("NpcSkin") ? nbt.getString("NpcSkin") : "steve");
        if (def != null && def.skin() != null && !def.skin().isEmpty()) dataTracker.set(SKIN, def.skin());
        dataTracker.set(FACTION, nbt.getString("NpcFaction"));
        if (nbt.contains("NpcHome")) home = BlockPos.fromLong(nbt.getLong("NpcHome"));
    }
}

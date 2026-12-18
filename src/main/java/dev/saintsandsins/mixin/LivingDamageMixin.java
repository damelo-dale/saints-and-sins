package dev.saintsandsins.mixin;

import dev.saintsandsins.Corinthio;
import dev.saintsandsins.rpg.Combat;
import dev.saintsandsins.rpg.WowDamage;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Corinthio's damage rules (levels, swing timers, weapon rolls, crits, armour, shields, Fury, the world's share of your
 * health) replace Minecraft's for every hit on the server. Minecraft's own armour, enchantments, potions of resistance,
 * witches' magic resistance and shield blocks are switched off for players and levelled creatures.
 */
@Mixin(LivingEntity.class)
public abstract class LivingDamageMixin {
    /** The entity being re-hit with the reworked amount, and that amount (Minecraft's difficulty scaling must not touch it again). */
    private static LivingEntity sas$inner;
    private static float sas$pending;

    @ModifyVariable(method = "damage", at = @At("HEAD"), argsOnly = true)
    private float saintsandsins$pending(float amount) {
        return sas$inner == (Object) this ? sas$pending : amount;
    }

    @Inject(method = "damage", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$rpgDamage(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (sas$inner == self || self.getWorld().isClient() || !Corinthio.isActive(self.getServer())) return;
        if (WowDamage.cancel(self, source)) { cir.setReturnValue(false); return; }
        float out = Combat.modifyDamage(self, source, amount);
        if (out == amount) return;
        if (out <= 0 && !(self instanceof ServerPlayerEntity)) { cir.setReturnValue(false); return; }
        LivingEntity outer = sas$inner;
        float outerPending = sas$pending;
        sas$inner = self;
        sas$pending = Math.max(0, out);
        try { cir.setReturnValue(self.damage(source, sas$pending)); }
        finally { sas$inner = outer; sas$pending = outerPending; }
    }

    @Inject(method = "applyArmorToDamage", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$noMcArmor(DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        if (WowDamage.ours((LivingEntity) (Object) this)) cir.setReturnValue(amount);
    }

    @Inject(method = "modifyAppliedDamage", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$noMcProtection(DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        if (WowDamage.ours((LivingEntity) (Object) this)) cir.setReturnValue(amount);
    }

    @Inject(method = "blockedByShield", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$noShieldBlock(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        if (WowDamage.ours((LivingEntity) (Object) this)) cir.setReturnValue(false);
    }
}